# User-facing quick acceptance tests — AI Italian learning app

Version: 1.1.2 onward  
Target device baseline: ASUS ROG Phone 7 (Snapdragon 8 Gen 2)  
Purpose: make real version-to-version improvement understandable without asking the user to write test prompts or interpret engineering metrics.

## 1. Two modes

### Quick test (about 1–3 minutes; actual duration depends on model state)
A one-tap smoke check. It should verify:
- AI request can start and finish.
- The active backend/model is identified truthfully.
- Streaming begins and the final answer is non-empty.
- A short context follow-up works.
- No crash, stuck loading state or duplicate submission occurs.

Quick test is not a statistically valid speed benchmark and must not claim a percentage improvement.

### Full comparison (longer; show estimated duration before start)
Run the fixed template below. For performance, run at least five warm repetitions per prompt class; record cold model load separately. Do not run competing model workloads simultaneously.

## 2. Fixed AI prompt template

Prompt IDs and exact wording must remain stable across builds.

- T01 — Translation: "请把‘我今天下班后要去超市买一些东西’翻译成自然的意大利语，并解释关键表达。"
- T02 — Grammar: "为什么 ‘sono andato’ 用 essere，而不是 avere？请用中文解释，并给出三个日常例句。"
- T03 — Error correction: "请纠正这句话：‘Ieri ho andato al lavoro’，解释错误原因，并给出正确表达。"
- T04 — Context: ask the model to explain the difference between passato prossimo and imperfetto; then ask "那如果我想表达小时候经常去那里呢？"; then ask "请再给我两个类似的生活例句。" Check that the later turns retain the original topic.
- T05 — Offline: disable network deliberately and ask "请用中文解释意大利语 ‘mi serve’ 和 ‘ho bisogno di’ 的区别，并各给两个例句。" Confirm the active backend is local before marking offline success.

Do not silently rewrite prompts between versions. If wording or scoring changes, increment the template revision.

## 3. What the app records

For each run, record:
- app version and exact source/build identifier when available;
- device model, Android version, active backend and model artifact/version;
- cold-load duration separately from warm-turn duration;
- first visible response chunk and end-to-end completion time;
- output character count and characters/second (do not label this tokens/second);
- success/failure, cancellation and timeout;
- memory/thermal values only when the device actually exposes them.

For cloud streaming, report first chunk and end-to-end separately. For local inference, report model load, warm first chunk and generation separately. Never compare cloud and local latency as if they were the same route.

## 4. User-friendly result

Show four plain-language outcomes:
- Speed: faster / similar / slower.
- Teaching quality: better / similar / worse.
- Stability: passed / issue found / not tested.
- Offline capability: passed / issue found / not tested.

For teaching quality, offer a simple user rating: "这次回答比上一版本：更好 / 差不多 / 更差", plus an optional note. Automated checks cannot fully judge teaching quality; keep user feedback separate from measured performance.

Show which test cases failed or were skipped. Never turn skipped tests into passes. Do not display sample/demo numbers in the live result view.

## 5. Fair comparison conditions

Compare the same device, exact prompt revision, model artifact, backend, output limit, network state and similar battery/thermal/background conditions. Run at least five warm samples per prompt class and report median plus range. Record cold model initialization independently. If conditions differ, label the comparison inconclusive.

A result is a meaningful improvement only when it repeats and does not introduce answer-quality regressions, crashes, OOM or unacceptable thermal behavior. A faster but materially worse teaching answer is not an improvement.

## 6. Voice tests remain separate

The AI prompt suite does not prove speech recognition, speaker extraction or TTS. Keep separate real-device checks for:
- Italian and Chinese speech recognition with known sample phrases;
- speaker profile preparation and persistence after app restart;
- real native Italian PCM generation;
- actual audible playback, stop/cancel and lifecycle recovery.

A CI build or PCM metadata check alone is not proof that the user heard intelligible speech.

## 7. Privacy

Use fixed synthetic prompts. Do not upload audio, speaker embeddings, personal learning history or the full vocabulary database for performance testing. Keep tests local unless the user has independently enabled the cloud provider and consented to that request.
