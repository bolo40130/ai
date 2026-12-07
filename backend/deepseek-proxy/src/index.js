const ENDPOINT = "/v1/tutor/chat/completions";
const PROVIDER_URL = "https://api.deepseek.com/chat/completions";
const MAX_BODY_BYTES = 4_000_000;
const MAX_IMAGE_BYTES = 1_800_000;
const MAX_MESSAGES = 30;
const MAX_SYSTEM_CHARS = 16_000;
const MAX_TEXT_CHARS = 64_000;
const MAX_UPSTREAM_ERROR_CHARS = 4_000;

function jsonError(status, code, message) {
  return Response.json({ error: { code, message } }, {
    status,
    headers: { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" }
  });
}

export function constantTimeTokenMatch(provided, expected) {
  if (typeof provided !== "string" || typeof expected !== "string") return false;
  const a = new TextEncoder().encode(provided);
  const b = new TextEncoder().encode(expected);
  let diff = a.length ^ b.length;
  const length = Math.max(a.length, b.length);
  for (let i = 0; i < length; i++) diff |= (a[i] || 0) ^ (b[i] || 0);
  return diff === 0 && b.length >= 32;
}

async function readBoundedBody(request) {
  const announced = Number(request.headers.get("content-length") || 0);
  if (announced > MAX_BODY_BYTES) throw Object.assign(new Error("body_too_large"), { status: 413 });
  if (!request.body) throw Object.assign(new Error("empty_body"), { status: 400 });
  const reader = request.body.getReader();
  const chunks = [];
  let total = 0;
  try {
    while (true) {
      const item = await reader.read();
      if (item.done) break;
      total += item.value.byteLength;
      if (total > MAX_BODY_BYTES) {
        await reader.cancel();
        throw Object.assign(new Error("body_too_large"), { status: 413 });
      }
      chunks.push(item.value);
    }
  } finally {
    reader.releaseLock();
  }
  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder().decode(bytes);
}

function validateContent(content, counters) {
  if (typeof content === "string") {
    counters.textChars += content.length;
    return content.length <= MAX_TEXT_CHARS;
  }
  if (!Array.isArray(content) || content.length < 1 || content.length > 3) return false;
  for (const part of content) {
    if (!part || typeof part !== "object") return false;
    if (part.type === "text" && typeof part.text === "string") {
      counters.textChars += part.text.length;
      if (counters.textChars > MAX_TEXT_CHARS) return false;
      continue;
    }
    if (part.type === "image_url" && part.image_url && typeof part.image_url.url === "string") {
      if (++counters.images > 1) return false;
      const match = /^data:image\/jpeg;base64,([A-Za-z0-9+/]+={0,2})$/.exec(part.image_url.url);
      if (!match) return false;
      const encoded = match[1];
      const decodedBytes = Math.floor(encoded.length * 3 / 4) -
        (encoded.endsWith("==") ? 2 : encoded.endsWith("=") ? 1 : 0);
      if (decodedBytes < 1 || decodedBytes > MAX_IMAGE_BYTES) return false;
      continue;
    }
    return false;
  }
  return true;
}

export function validateTutorRequest(value) {
  if (!value || typeof value !== "object" || Array.isArray(value)) return "invalid_json_shape";
  if (value.mode !== "fast" && value.mode !== "deep") return "invalid_mode";
  if (value.stream !== true) return "stream_required";
  if (!Array.isArray(value.messages) || value.messages.length < 2 ||
      value.messages.length > MAX_MESSAGES) return "invalid_messages";
  const counters = { images: 0, textChars: 0 };
  let systemCount = 0;
  for (let i = 0; i < value.messages.length; i++) {
    const message = value.messages[i];
    if (!message || typeof message !== "object" ||
        !["system", "user", "assistant"].includes(message.role)) return "invalid_role";
    if (message.role === "system") {
      systemCount++;
      if (i !== 0 || typeof message.content !== "string" ||
          message.content.length < 1 || message.content.length > MAX_SYSTEM_CHARS) {
        return "invalid_system_message";
      }
    } else if (message.role === "assistant") {
      if (typeof message.content !== "string" || message.content.length > MAX_TEXT_CHARS) {
        return "invalid_assistant_message";
      }
      counters.textChars += message.content.length;
    } else if (!validateContent(message.content, counters)) {
      return "invalid_user_content";
    }
  }
  if (systemCount !== 1 || value.messages[value.messages.length - 1].role !== "user") {
    return "invalid_message_order";
  }
  if (counters.textChars > MAX_TEXT_CHARS) return "text_too_large";
  return null;
}

function safeProviderError(status, text) {
  const lower = text.toLowerCase();
  if (status === 401 || status === 403) return jsonError(502, "provider_auth_error", "联网教学服务配置暂不可用。");
  if (status === 429 || lower.includes("quota") || lower.includes("rate limit")) {
    return jsonError(429, "provider_rate_limited", "联网教学请求过于频繁或额度暂不可用，请稍后再试。");
  }
  if (status === 400 || status === 413) return jsonError(400, "provider_rejected_request", "教学请求未被模型接受，请缩短内容或重新选择图片。");
  return jsonError(503, "provider_unavailable", "联网教学服务暂时不可用，请稍后重试。");
}

export function contentOnlyStream(upstream, abortController) {
  const reader = upstream.getReader();
  const decoder = new TextDecoder();
  const encoder = new TextEncoder();
  let buffer = "";
  let ended = false;
  return new ReadableStream({
    async start(controller) {
      const emitLine = (line) => {
        if (line.startsWith(":")) {
          controller.enqueue(encoder.encode(": keep-alive\\n\\n"));
          return false;
        }
        if (!line.startsWith("data:")) return false;
        const payload = line.slice(5).trim();
        if (!payload) return false;
        if (payload === "[DONE]") {
          controller.enqueue(encoder.encode("data: [DONE]\n\n"));
          return true;
        }
        let parsed;
        try { parsed = JSON.parse(payload); } catch { return false; }
        if (parsed?.error && typeof parsed.error === "object") {
          controller.enqueue(encoder.encode("data: " + JSON.stringify({
            error: { message: "模型生成未完整完成，请重试。" }
          }) + "\\n\\n"));
          return true;
        }
        const delta = parsed?.choices?.[0]?.delta;
        const safeDelta = {};
        if (typeof delta?.content === "string" && delta.content.length) {
          safeDelta.content = delta.content;
        }
        if (Array.isArray(delta?.annotations)) {
          const citations = delta.annotations.slice(0, 20).flatMap((annotation) => {
            const item = annotation?.url_citation;
            if (annotation?.type !== "url_citation" || typeof item?.url !== "string") return [];
            let parsedUrl;
            try { parsedUrl = new URL(item.url); } catch { return []; }
            if (!["http:", "https:"].includes(parsedUrl.protocol)) return [];
            return [{
              type: "url_citation",
              url_citation: {
                url: parsedUrl.toString(),
                title: typeof item.title === "string" ? item.title.slice(0, 300) : "",
                start_index: Number.isInteger(item.start_index) ? item.start_index : 0,
                end_index: Number.isInteger(item.end_index) ? item.end_index : 0
              }
            }];
          });
          if (citations.length) safeDelta.annotations = citations;
        }
        if (Object.keys(safeDelta).length) {
          const safeChunk = { choices: [{ delta: safeDelta }] };
          controller.enqueue(encoder.encode("data: " + JSON.stringify(safeChunk) + "\n\n"));
        }
        return false;
      };
      try {
        while (true) {
          const item = await reader.read();
          if (item.done) break;
          buffer += decoder.decode(item.value, { stream: true });
          let newline;
          while ((newline = buffer.indexOf("\n")) >= 0) {
            const line = buffer.slice(0, newline).replace(/\r$/, "");
            buffer = buffer.slice(newline + 1);
            if (emitLine(line)) {
              ended = true;
              await reader.cancel();
              controller.close();
              return;
            }
          }
          if (buffer.length > 128 * 1024) throw new Error("upstream_sse_line_too_large");
        }
        buffer += decoder.decode();
        if (buffer.trim()) ended = emitLine(buffer.replace(/\r$/, ""));
        if (!ended) controller.enqueue(encoder.encode("data: [DONE]\n\n"));
        controller.close();
      } catch {
        abortController.abort();
        controller.error(new Error("upstream_stream_failed"));
      } finally {
        if (abortController.signal.aborted) {
          try { await reader.cancel(); } catch {}
        }
      }
    },
    async cancel(reason) {
      abortController.abort(reason);
      try { await reader.cancel(reason); } catch {}
    }
  });
}

export class TutorRateLimiter {
  constructor(ctx) {
    this.ctx = ctx;
    this.queue = Promise.resolve();
  }
  async fetch() {
    const run = async () => {
      const now = Date.now();
      const prior = (await this.ctx.storage.get("hits")) || [];
      const recent = prior.filter((time) => now - time < 60_000);
      if (recent.length >= 12) {
        await this.ctx.storage.put("hits", recent);
        return new Response("limited", { status: 429 });
      }
      recent.push(now);
      await this.ctx.storage.put("hits", recent);
      return new Response("ok");
    };
    const result = this.queue.then(run, run);
    this.queue = result.then(() => undefined, () => undefined);
    return result;
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname !== ENDPOINT) return jsonError(404, "not_found", "接口不存在。");
    if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "POST" } });
    if (!env.APP_ACCESS_TOKEN || !env.DEEPSEEK_API_KEY || !env.RATE_LIMITER) {
      return jsonError(503, "server_not_configured", "联网教学服务尚未完成服务器配置。");
    }
    const authorization = request.headers.get("authorization") || "";
    const supplied = authorization.startsWith("Bearer ") ? authorization.slice(7) : "";
    if (!constantTimeTokenMatch(supplied, env.APP_ACCESS_TOKEN)) {
      return jsonError(401, "unauthorized", "联网教学授权无效，请检查服务配置。");
    }
    let bodyText;
    try {
      bodyText = await readBoundedBody(request);
    } catch (error) {
      const status = error.status || 400;
      return jsonError(status, status === 413 ? "request_too_large" : "invalid_body",
        status === 413 ? "请求内容过大，请缩小图片或分段发送。" : "请求内容无法读取。");
    }
    let payload;
    try { payload = JSON.parse(bodyText); } catch {
      return jsonError(400, "invalid_json", "请求格式不正确。");
    }
    const validationError = validateTutorRequest(payload);
    if (validationError) return jsonError(400, validationError, "教学请求格式不正确或超出允许范围。");

    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    let limitResponse;
    try {
      const limiter = env.RATE_LIMITER.get(env.RATE_LIMITER.idFromName(ip));
      limitResponse = await limiter.fetch("https://rate-limit/check");
    } catch {
      return jsonError(503, "rate_limiter_unavailable", "安全限流服务暂不可用，请稍后重试。");
    }
    if (limitResponse.status === 429) return jsonError(429, "rate_limited", "请求过于频繁，请稍后再试。");

    const abortController = new AbortController();
    if (request.signal.aborted) abortController.abort();
    else request.signal.addEventListener("abort", () => abortController.abort(), { once: true });
    let upstream;
    try {
      upstream = await fetch(PROVIDER_URL, {
        method: "POST",
        headers: {
          Authorization: "Bearer " + env.DEEPSEEK_API_KEY,
          "Content-Type": "application/json",
          Accept: "text/event-stream"
        },
        body: JSON.stringify({
          model: "deepseek-flash",
          thinking: { type: payload.mode === "deep" ? "enabled" : "disabled" },
          stream: true,
          max_tokens: payload.mode === "deep" ? 8192 : 4096,
          tools: [
            { type: "deepseek_web_search" },
            { type: "deepseek_read_url" }
          ],
          messages: payload.messages
        }),
        signal: abortController.signal
      });
    } catch {
      return jsonError(503, "provider_unreachable", "暂时无法连接联网教学模型，请稍后重试。");
    }
    if (!upstream.ok || !upstream.body) {
      let detail = "";
      try { detail = (await upstream.text()).slice(0, MAX_UPSTREAM_ERROR_CHARS); } catch {}
      return safeProviderError(upstream.status || 502, detail);
    }
    const contentType = upstream.headers.get("content-type") || "";
    if (!contentType.toLowerCase().includes("text/event-stream")) {
      abortController.abort();
      return jsonError(502, "invalid_provider_stream", "教学服务返回了无法识别的数据格式。");
    }
    return new Response(contentOnlyStream(upstream.body, abortController), {
      status: 200,
      headers: {
        "Content-Type": "text/event-stream; charset=utf-8",
        "Cache-Control": "no-store, no-transform",
        "X-Content-Type-Options": "nosniff",
        "X-Accel-Buffering": "no"
      }
    });
  }
};
