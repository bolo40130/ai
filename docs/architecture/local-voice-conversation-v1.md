# Local voice conversation v1

## Turn behavior

1. The learner taps the single **Voice conversation** control.
2. The app acquires the local ASR runtime lease, prepares the optional TEN VAD native detector, and captures mono 16 kHz PCM in memory.
3. TEN VAD evaluates 256-sample (16 ms) hops. After at least 240 ms of detected speech, a 900 ms silence hangover ends the turn automatically. The learner can also stop the microphone manually.
4. If TEN VAD cannot be loaded, a conservative local RMS energy gate is used. It is an endpoint fallback, not a claim of neural speech-recognition accuracy.
5. The captured PCM is passed to the existing on-device Whisper model. No recording file is created and raw samples are zeroed after inference.
6. The recognized text is inserted into the composer and automatically sent as a normal chat turn when voice-conversation mode is active.
7. The assistant response is displayed as streaming text and passed to the existing local TTS pipeline in bounded sentence chunks. The Stop control interrupts generation/playback. After the final speech chunk finishes, the app restores the learner's prior automatic-speaking preference.

## Runtime and privacy boundaries

- The mode is half-duplex: capture ends before Whisper inference, and inference ends before the assistant's spoken reply. It does not claim full-duplex realtime conversation.
- Audio capture and Whisper inference remain on-device. Raw microphone PCM is not sent to DeepSeek or any other provider.
- The VAD detector is a small native helper; Whisper remains the only large speech model loaded for recognition.
- Microphone capture requests transient-exclusive voice communication audio focus. Losing focus stops the active capture so another call or recording session is not fought for.
- The final `AudioRecord.startRecording()` operation is serialized with all stop paths: asynchronous focus loss, manual stop, and Activity backgrounding. If cancellation wins, the microphone is never started; if startup wins, the stop operation runs immediately afterward against that same capture. A JVM concurrency test covers both orderings.
- When Android exposes them for the active AudioRecord session, Acoustic Echo Canceler, Noise Suppressor, and Automatic Gain Control are enabled and released with the capture session. OEM/device availability varies; unsupported effects are safely omitted rather than represented as active.
- Audio focus and audio effects are released on every capture exit path, including recognition errors and lifecycle cancellation.
- Existing runtime arbitration still decides when Whisper can be loaded and releases it after the normal idle window.
- If the VAD native helper is unavailable, the app falls back to local energy endpoint detection. If the Whisper model is absent, the app asks the learner to install it rather than silently switching to a cloud ASR service.
- Assistant text citations remain separately rendered as clickable HTTP(S) source links when the managed DeepSeek tutor returns URL annotations.

## Validation boundary

JVM tests cover the speech-turn endpoint state machine, energy fallback, and the serialized capture-start/cancellation ordering used by focus loss, manual stop, and lifecycle shutdown. Android CI compilation/unit tests do not establish microphone behavior, TEN VAD performance, the effectiveness of OEM echo/noise effects, interruption latency, or 30-minute stability on the ROG Phone 7. Those require physical-device acceptance.
