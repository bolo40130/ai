# Stage 17 — Streaming conversation, persistent memory, and latency work

## Delivered in this branch

### Text streaming
- Replaced the blocking `Conversation.sendMessage()` path with LiteRT-LM `sendMessageAsync(text, callback)`.
- Assistant bubbles update as model text chunks arrive.
- Added a single-turn guard so the same Conversation is not sent another request while a stream is active.
- Set a bounded output budget of 256 tokens for the mobile chat path.
- Kept the existing single initialized Engine and Conversation alive between turns to avoid repeated model initialization.

### Streaming speech
- Added an opt-in `流式语音` control. Text streaming works regardless of this setting.
- When enabled, generated text is buffered and split at sentence / clause boundaries, with a 90-character safety split if punctuation is absent; each segment is sent to native ZONOS3 TTS as soon as available.
- Native TTS generation runs on one serial worker to protect the upstream singleton; generated PCM is handed to a separate serial playback queue so the next segment can be synthesized while the previous segment is playing.
- Reuses one Android `AudioTrack` across segments instead of constructing and releasing a track for every sentence.
- Adds first-token and first-audio latency readouts for physical-device profiling.

**Important distinction:** this is sentence/clause-level incremental TTS, not sample-level neural audio streaming. Each segment is generated as a complete short utterance before its PCM is played. The first audio should arrive before the entire assistant answer is finished, but each segment still incurs ZONOS3 generation latency.

### Persistent private memory
- Replaced the 24-message SharedPreferences-only store with a private app-files JSON store.
- Retains up to 500 conversation messages (up to 3,000 characters each) and migrates the old SharedPreferences history on first read.
- Supports up to 100 explicit user-approved memory facts.
- Memory is saved only on explicit user instruction; no automatic hidden extraction of personal facts.
- Supports commands:
  - `记住：……` / `请记住：……`
  - `忘记：关键词` / `请忘记：关键词`
  - English / Italian variants: `remember:`, `forget:`, `ricorda:`, `dimentica:`
- Added a UI to inspect and delete saved facts.
- Query-time retrieval adds keyword-relevant older turns and saved facts to the prompt. Chinese recall uses character bigrams; Latin words use token matching.
- A full memory wipe deletes both the private memory file and legacy preference data.

Memory remains on-device and is not encrypted separately from Android's app-private storage. Retrieval is lexical, not vector/semantic retrieval. A 500-message bounded archive is not an unlimited transcript archive.

## Latency strategy
- Token streaming reduces perceived wait time by showing partial output immediately.
- Model engine remains initialized across turns.
- GPU backend is attempted first, CPU is the fallback.
- The chat output is capped at 256 tokens to avoid long mobile generations.
- Query-time retrieval is bounded to a small number of older matching turns, avoiding replaying the entire archive.
- Streaming TTS begins on punctuation / clause boundaries and reuses AudioTrack.
- UI exposes first-token and first-cloned-audio timing for measurements.

No numeric speed-up is claimed until tested on the target phone. Actual time-to-first-token, time-to-first-audio, tokens/sec, thermal throttling and memory pressure depend on the ROG Phone 7 runtime, backend and model state.

## Acceptance tests required
1. Send Chinese and Italian messages; verify text appears in multiple updates rather than all at once.
2. Enable streaming voice; verify first spoken segment starts before the full answer is complete.
3. Verify sentence order, no duplicated/missing fragments, and no overlap between turns.
4. Close and reopen the app; verify saved history is restored.
5. Save facts with `记住：`, restart, and ask a related question; verify the model receives the relevant fact.
6. Delete one saved fact; verify it is no longer supplied in memory context.
7. Use `忘记：关键词`; verify matching facts and matching archived snippets are removed.
8. Use full memory wipe; verify both history and facts are cleared.
9. Measure first-token / first-audio latency, tokens per second, peak RAM, temperature, and battery on device.
10. Test GPU failure / CPU fallback, TTS failure / system TTS fallback, and app background / foreground transitions.

## Known remaining limitations
- The 0.6B-class local chat model's answer quality and reasoning are limited by model size.
- Streaming speech is chunked, not a true continuous waveform stream; clause boundaries can create short pauses.
- No user-facing stop-generation / stop-speaking button yet.
- Memory retrieval is lexical and bounded, not semantic vector search or LLM-generated summarization.
- Memory facts are explicit-only. The app does not silently infer and store personal profile details.
- No ROG Phone 7 device measurements or voice-quality sign-off are available from CI.
- Debug APK artifacts are not production-signed releases.

## Release status
Stage 17 is a development candidate. Merge only after all relevant CI jobs pass and device acceptance is completed.
