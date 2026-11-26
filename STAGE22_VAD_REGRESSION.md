# Stage 22 — VAD regression tests and on-device diagnostics

## Scope

This stage adds deterministic JVM regression tests for the time mapping between
TEN VAD's 16 kHz / 256-sample hops and the audio preprocessor's source-rate
20 ms frames. The mapping is extracted into an Android-free helper so the tests
do not require the native library or a phone.

The preprocessor now records elapsed preparation time and the decoded source
duration. The UI displays the elapsed time alongside the selected segment and
quality metrics. This is diagnostic telemetry for a single local operation,
not a claim about ROG Phone 7 performance.

## Tests

- 16 kHz hop-to-frame alignment.
- 44.1 kHz source alignment after 16 kHz VAD resampling.
- Empty/uncovered frames remain non-speech.
- The per-frame majority threshold is applied consistently.
- Invalid frame geometry is rejected.

Run with:

```bash
./gradlew :app:testDebugUnitTest
```

## Important limitations

These tests validate deterministic index mapping only. They do not validate TEN
VAD's speech classification accuracy, JNA ABI compatibility, native loading,
audio decoding, memory pressure, or real-time performance. Those require a
built Android app and representative recordings on a physical arm64 device,
ideally the target ROG Phone 7.

No personal recordings or synthetic audio files are committed to the repository.
The hard output limit remains 60 seconds, mono PCM16, 16 kHz.
