import test from "node:test";
import assert from "node:assert/strict";
import {
  constantTimeTokenMatch, validateTutorRequest, contentOnlyStream,
  estimateInputTokenUpperBound, estimateMaximumCostMicros, calculateActualCostMicros,
  TutorBudgetGuard
} from "../src/index.js";

const token = "0123456789abcdef0123456789abcdef";
const valid = () => ({
  mode: "fast",
  stream: true,
  messages: [
    { role: "system", content: "Tutor system" },
    { role: "user", content: "Explain ciao" }
  ]
});

test("accepts a configured-length bearer token only", () => {
  assert.equal(constantTimeTokenMatch(token, token), true);
  assert.equal(constantTimeTokenMatch("short", token), false);
  assert.equal(constantTimeTokenMatch(token, "different012345678901234567890123"), false);
});

test("accepts valid fast and deep tutor payloads", () => {
  assert.equal(validateTutorRequest(valid()), null);
  const deep = valid(); deep.mode = "deep";
  assert.equal(validateTutorRequest(deep), null);
});

test("rejects unknown mode, non-streaming and role injection", () => {
  const badMode = valid(); badMode.mode = "premium";
  assert.equal(validateTutorRequest(badMode), "invalid_mode");
  const noStream = valid(); noStream.stream = false;
  assert.equal(validateTutorRequest(noStream), "stream_required");
  const injected = valid(); injected.messages[1].role = "system";
  assert.notEqual(validateTutorRequest(injected), null);
});

test("accepts one bounded JPEG data URL and rejects remote image URLs", () => {
  const image = valid();
  image.messages[1].content = [
    { type: "text", text: "Read this sign" },
    { type: "image_url", image_url: { url: "data:image/jpeg;base64,/9j/2Q==", detail: "high" } }
  ];
  assert.equal(validateTutorRequest(image), null);
  image.messages[1].content[1].image_url.url = "https://example.com/image.jpg";
  assert.equal(validateTutorRequest(image), "invalid_user_content");
});

test("rejects missing system message and too many messages", () => {
  const missing = valid();
  missing.messages = [
    { role: "assistant", content: "Earlier assistant turn" },
    { role: "user", content: "Current user turn" }
  ];
  assert.equal(validateTutorRequest(missing), "invalid_message_order");
  const many = valid();
  many.messages = [many.messages[0], ...Array.from({ length: 30 }, () => ({ role: "user", content: "x" }))];
  assert.equal(validateTutorRequest(many), "invalid_messages");
});

test("filters provider reasoning and forwards only visible content deltas", async () => {
  const providerEvents = [
    { choices: [{ delta: { reasoning_content: "private reasoning", content: "Visible answer" } }] },
    { choices: [{ delta: { reasoning_content: "more private reasoning" } }] }
  ].map(event => "data: " + JSON.stringify(event) + "\n\n").join("") + "data: [DONE]\n\n";
  const upstream = new ReadableStream({
    start(controller) {
      controller.enqueue(new TextEncoder().encode(providerEvents));
      controller.close();
    }
  });
  const abortController = new AbortController();
  const response = new Response(contentOnlyStream(upstream, abortController), {
    headers: { "Content-Type": "text/event-stream" }
  });
  const output = await response.text();
  assert.match(output, /Visible answer/);
  assert.doesNotMatch(output, /private reasoning/);
  assert.match(output, /\[DONE\]/);
});

test("preserves safe URL citations while filtering hidden reasoning and server metadata", async () => {
  const event = {
    choices: [{
      delta: {
        reasoning_content: "private reasoning",
        content: "The sign says uscita.",
        annotations: [
          { type: "url_citation", url_citation: {
            url: "https://example.com/guide", title: "Official guide", start_index: 0, end_index: 23
          }},
          { type: "url_citation", url_citation: {
            url: "javascript:alert(1)", title: "Unsafe", start_index: 0, end_index: 1
          }}
        ],
        server_tool_calls: [{ reasoning_content: "do not forward this" }]
      }
    }]
  };
  const upstream = new ReadableStream({
    start(controller) {
      controller.enqueue(new TextEncoder().encode("data: " + JSON.stringify(event) + "\n\n"));
      controller.enqueue(new TextEncoder().encode("data: [DONE]\n\n"));
      controller.close();
    }
  });
  const response = new Response(contentOnlyStream(upstream, new AbortController()));
  const output = await response.text();
  assert.match(output, /Official guide/);
  assert.ok(output.includes("https://example.com/guide"));
  assert.doesNotMatch(output, /private reasoning|do not forward this|javascript:/);
});

test("forwards keepalive comments and turns provider generation errors into safe client errors", async () => {
  const events = [
    ": keep-alive",
    "data: " + JSON.stringify({ error: { message: "private provider failure detail" } })
  ].join("\n\n") + "\n\n";
  const upstream = new ReadableStream({
    start(controller) {
      controller.enqueue(new TextEncoder().encode(events));
      controller.close();
    }
  });
  const output = await new Response(contentOnlyStream(upstream, new AbortController())).text();
  assert.match(output, /: keep-alive/);
  assert.match(output, /模型生成未完整完成/);
  assert.doesNotMatch(output, /private provider failure detail/);
  assert.ok(!output.includes("[DONE]"));
});


function createBudgetGuard() {
  const values = new Map();
  const storage = {
    async get(key) { return values.has(key) ? structuredClone(values.get(key)) : undefined; },
    async put(key, value) { values.set(key, structuredClone(value)); }
  };
  return new TutorBudgetGuard({ storage });
}

async function budgetRequest(guard, action, payload) {
  return guard.fetch(new Request("https://budget" + action, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload)
  }));
}

const budgetArgs = (requestId, amountMicros) => ({
  requestId, amountMicros, dailyCapMicros: 100, monthlyCapMicros: 200,
  dayKey: "2026-12-07", monthKey: "2026-12"
});

test("reserves the maximum request cost against both daily and monthly hard caps", async () => {
  const guard = createBudgetGuard();
  const first = await budgetRequest(guard, "/reserve", budgetArgs("first", 70));
  const second = await budgetRequest(guard, "/reserve", budgetArgs("second", 40));
  assert.equal(first.status, 200);
  assert.equal(second.status, 429);
  assert.deepEqual(await second.json(), { error: "budget_exhausted" });
});

test("settles actual provider usage and releases unused reservation", async () => {
  const guard = createBudgetGuard();
  await budgetRequest(guard, "/reserve", budgetArgs("first", 70));
  const settled = await budgetRequest(guard, "/settle", { requestId: "first", actualMicros: 30 });
  assert.equal(settled.status, 200);
  const next = await budgetRequest(guard, "/reserve", budgetArgs("second", 70));
  assert.equal(next.status, 200);
});

test("release returns a reservation when no provider stream was started", async () => {
  const guard = createBudgetGuard();
  await budgetRequest(guard, "/reserve", budgetArgs("first", 100));
  await budgetRequest(guard, "/release", { requestId: "first" });
  const next = await budgetRequest(guard, "/reserve", budgetArgs("second", 100));
  assert.equal(next.status, 200);
});

test("serializes concurrent reservations so parallel requests cannot overspend", async () => {
  const guard = createBudgetGuard();
  const results = await Promise.all([
    budgetRequest(guard, "/reserve", budgetArgs("first", 60)),
    budgetRequest(guard, "/reserve", budgetArgs("second", 60))
  ]);
  assert.deepEqual(results.map(response => response.status).sort(), [200, 429]);
});

test("resets daily and monthly buckets only when their UTC period changes", async () => {
  const guard = createBudgetGuard();
  await budgetRequest(guard, "/reserve", budgetArgs("first", 100));
  const nextDay = await budgetRequest(guard, "/reserve", {
    ...budgetArgs("second", 100), dayKey: "2026-12-08"
  });
  assert.equal(nextDay.status, 200);
  const sameMonth = await budgetRequest(guard, "/reserve", {
    ...budgetArgs("third-same-month", 1), dayKey: "2026-12-09"
  });
  assert.equal(sameMonth.status, 429);
  const nextMonth = await budgetRequest(guard, "/reserve", {
    ...budgetArgs("fourth", 100), dayKey: "2027-01-01", monthKey: "2027-01"
  });
  assert.equal(nextMonth.status, 200);
});

test("captures final streaming usage without forwarding provider accounting metadata", async () => {
  const event = {
    usage: { prompt_tokens: 100, completion_tokens: 25 },
    choices: []
  };
  const upstream = new ReadableStream({
    start(controller) {
      controller.enqueue(new TextEncoder().encode(
        "data: " + JSON.stringify(event) + String.fromCharCode(10, 10) + "data: [DONE]" + String.fromCharCode(10, 10)
      ));
      controller.close();
    }
  });
  let captured = null;
  const output = await new Response(contentOnlyStream(
    upstream, new AbortController(), async usage => { captured = usage; }
  )).text();
  assert.deepEqual(captured, event.usage);
  assert.doesNotMatch(output, /prompt_tokens|completion_tokens/);
});

test("estimates request cost conservatively and reconciles actual token usage", () => {
  const payload = {
    messages: [
      { role: "system", content: "Ciao" },
      { role: "user", content: [
        { type: "text", text: "你好" },
        { type: "image_url", image_url: { url: "data:image/jpeg;base64,/9j/2Q==" } }
      ] }
    ]
  };
  assert.equal(estimateInputTokenUpperBound(payload), 4 + 6 + 16_384);
  assert.equal(estimateMaximumCostMicros(1_000_000, 1_000_000, 0.2, 0.8), 1_000_000);
  assert.equal(calculateActualCostMicros({ prompt_tokens: 100, completion_tokens: 50 }, 0.2, 0.8), 60);
  assert.equal(calculateActualCostMicros({ prompt_tokens: -1, completion_tokens: 50 }, 0.2, 0.8), null);
});
