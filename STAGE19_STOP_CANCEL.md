# Stage 19 — Stop and cancel streamed responses

## Implemented

- Added a visible Stop control for an active response.
- Added cooperative cancellation state to `LocalModelEngine`; after cancellation, subsequent LLM chunks are ignored and completion is reported through a dedicated callback.
- Preserves already-generated partial text in local history when the user stops a response.
- Added a speech epoch guard so queued TTS segments and queued playback tasks from a cancelled response are discarded.
- Stops Android TextToSpeech playback and pauses/flushes/stops the reusable AudioTrack.
- Guards TTS fallback paths so stale queued segments do not begin speaking after cancellation.
- Keeps the existing single active LLM request guard.

## Important limitation

This is cooperative cancellation at the application layer. The currently used LiteRT-LM `sendMessageAsync` callback surface in this project does not expose a verified native cancel handle. Therefore the Stop button immediately stops visible output and speech, but the underlying model may continue decoding until LiteRT-LM calls `onDone` or `onError`. A new request remains blocked until that callback releases the active generation.

Do not describe this as hard interruption of native inference.

## Validation required

- Build this exact PR head.
- Start a long answer, press Stop during text generation, and verify no later text chunks appear.
- Press Stop while cloned TTS is generating and verify generated audio is discarded.
- Press Stop during PCM playback and verify playback halts and queued segments do not resume.
- Repeat with Android TextToSpeech fallback.
- Send another prompt after the cancelled callback completes.
- Test Activity background/foreground and destruction during playback.
- Test on the ROG Phone 7; AudioTrack stop/flush behavior and native generation timing are device-dependent.

## Next

Investigate whether the pinned LiteRT-LM version provides a supported cancellation API or request handle. If not, retain cooperative cancellation rather than closing a live Conversation or Engine unsafely.
