# Streaming conversation, private memory and cancellation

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
- **Important limitation:** LiteRT-LM's current async callback API path does not expose a verified hard cancellation handle in this integration. The UI and audio stop promptly, but the underlying decoder may continue until its callback returns. A new generation is blocked until the old callback releases the active turn.

### Local memory
- Uses an app-private JSON file, not the old SharedPreferences-only store.
- Keeps at most 500 messages (up to 3,000 characters each) and 100 explicit user-approved facts.
- Migrates legacy SharedPreferences message history when needed.
- Supports Chinese, English and Italian remember/forget commands.
- Provides a UI to inspect and delete saved facts.
- Query-time retrieval uses recent turns plus lexical keyword matching for older turns and explicit facts. Chinese uses character bigrams; Latin text uses word tokens.
- Context supplied to the model is bounded to approximately 4,500 characters.
- Memory is not encrypted separately from Android app-private storage. Retrieval is lexical, not semantic vector search.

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
