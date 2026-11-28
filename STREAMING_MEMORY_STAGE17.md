# Streaming conversation, private memory and cancellation

> Historical Stage 17 notes updated on 2026-11-28. Later iterations expanded memory encryption/retrieval and wired cancellation into the LiteRT-LM conversation API. The current source and README are authoritative where older stage notes differ.

## Current implementation

### Text streaming
- Uses LiteRT-LM `sendMessageAsync` callbacks to append text chunks to the assistant bubble.
- Keeps the initialized Engine and Conversation alive between turns.
- Prevents a second turn from starting while the previous callback is still active.
- Caps the mobile chat response at 256 output tokens.
- Shows first-token latency in the UI for on-device measurement.

### Speech playback
- Optional sentence/clause-level streaming TTS.
- Uses an Italian-aware segmenter to avoid splitting common abbreviations and decimal numbers.
- Native TTS generation and playback use separate serial queues; AudioTrack is reused.
- This is incremental utterance playback, not sample-by-sample continuous waveform streaming.
- Android system TTS remains a fallback.

### Stop behavior
- The Stop button invalidates the active speech epoch, suppresses late text chunks, stops Android TTS and flushes/stops AudioTrack.
- Partial assistant text already generated is retained in history.
- The current integration calls LiteRT-LM `Conversation.cancelProcess()` for active generation, suppresses late chunks, and rebuilds the conversation before the next turn. Stop latency and native decoder/resource release still require stress testing on the ROG Phone 7; do not infer instantaneous hardware-level cancellation from the UI response.

### Local memory
- Uses a versioned encrypted file in app-private storage, not a plaintext JSON file.
- Keeps at most 500 messages (up to 3,000 characters each) and 100 explicit user-approved facts.
- Migrates legacy SharedPreferences message history when needed.
- Supports Chinese, English and Italian remember/forget commands.
- Provides a UI to inspect and delete saved facts.
- Query-time retrieval uses recent turns plus corpus-aware BM25 ranking over decrypted in-memory candidates, Chinese character/overlapping-bigram matching, Italian accent normalization, phrase relevance and recency tie-breaking. Saved vocabulary expands Chinese/Italian query terms across languages. Retrieval remains lexical rather than neural-vector search.
- Context supplied to the model is bounded to approximately 4,500 characters.
- Conversation content and explicit facts are encrypted at rest with AES-256-GCM using an Android Keystore-held key. The decrypted snapshot cache exists only in process memory; no plaintext search index is persisted.

## Latency and reliability
- Streaming text reduces perceived wait time but does not make the underlying model decode faster.
- Keeping the model loaded avoids repeated initialization.
- GPU is attempted first, with CPU fallback.
- TTS sentence segmentation allows playback to begin before the entire answer finishes.
- Actual first-token/first-audio latency, tokens per second, peak memory, temperature and battery use must be measured on the ROG Phone 7; CI cannot provide these results.

## Required physical-device acceptance
1. Test Chinese, Italian and mixed-language typed conversations.
2. Confirm streaming updates arrive incrementally and in order.
3. Test optional sentence-level voice output and ensure no overlapping segments.
4. Press Stop during text generation and during speech playback.
5. Confirm the app does not start a second generation until the first callback has completed.
6. Restart the app and verify history and explicit facts persist.
7. Add, inspect, delete and fully clear explicit facts.
8. Test GPU failure / CPU fallback and TTS failure / system TTS fallback.
9. Test background/foreground transitions, incoming calls and process recreation.
10. Record first-token and first-audio latency, peak RAM, temperature and battery consumption.

## Release status

The CI build and JVM tests validate code compilation and selected pure-Kotlin behavior. They do not replace ROG Phone 7 device testing. Debug APKs are not production-signed releases.
