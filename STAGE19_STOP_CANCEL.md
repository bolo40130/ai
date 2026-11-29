# Stage 19 — Stop and cancel streamed responses

## Implemented

- Added a visible Stop control for an active response.
- Added cooperative cancellation state to `LocalModelEngine`; after cancellation, subsequent LLM chunks are ignored and completion is reported through a dedicated callback.
- Preserves already-generated partial text in local history when the user stops a response.
- Added a speech epoch guard so queued TTS segments and queued playback tasks from a cancelled response are discarded.
- Stops Android TextToSpeech playback and pauses/flushes/stops the reusable AudioTrack.
- Guards TTS fallback paths so stale queued segments do not begin speaking after cancellation.
- Keeps the existing single active LLM request guard.

## Current cancellation status (updated 2026-11-28)

Later integration added a call to LiteRT-LM `Conversation.cancelProcess()` for the active conversation. The callback path suppresses late chunks and rebuilds the conversation before allowing the next turn. This is the current code path; the earlier statement that the integration had no cancellation API is historical and no longer describes the source.

The API call and immediate UI/audio stop still do not replace device-level verification. Measure whether native decoding actually stops promptly, whether its resources are released, and whether repeated cancel/restart cycles remain stable on the ROG Phone 7. Do not claim hard, instantaneous interruption until those checks pass.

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

Stress-test the supported `Conversation.cancelProcess()` path on the target device, including cancellation during long generation, immediate restart, repeated cycles, Activity backgrounding and resource release. Do not close a live Engine unsafely.
