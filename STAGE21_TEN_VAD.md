# Stage 21 — TEN VAD integration for local speech screening

## What changed

- Add a small JNA binding for TEN VAD's C API.
- On arm64-v8a devices, download the pinned TEN VAD Android library (544,440 bytes) to the app-private files directory on first use.
- Verify the downloaded file against its pinned Git blob object ID before loading it. A mismatch is rejected.
- Run frame-level VAD on the locally decoded mono audio after resampling to 16 kHz. TEN VAD uses 256-sample (16 ms) hops and a 0.5 probability threshold.
- Aggregate the VAD decisions onto the existing 20 ms analysis grid. Candidate-window ranking and the existing clipping / RMS checks remain in place.
- If the library cannot be downloaded or loaded, keep the existing energy-based screening as an offline fallback and report that fallback in the UI.
- The source audio is never uploaded. Only the small native library is downloaded.

## Why TEN VAD

The upstream project documents Android support for arm64-v8a and armeabi-v7a, a C API and Java/JNI bindings, and 16 kHz operation with 160- or 256-sample hops. Its published Android arm64 library is about 544 KB. We use the 256-sample hop to keep the integration small and frame-oriented.

Upstream references:
- https://github.com/TEN-framework/ten-vad
- Pinned upstream commit: b425116336f400f1181a46ba2d58b913cc19d3e5
- Android arm64 library Git blob: 6dd5bccfef07ab011d8b5864f8f6ebfce0e2f0d6

## Important language and accuracy limitations

VAD estimates whether a frame resembles speech; it does not transcribe speech, identify the language, or verify the speaker. TEN VAD is not being represented as specifically validated for Chinese / Italian code-switching. It must be evaluated using the user's own Chinese, Italian, and mixed-language samples, plus music, television, traffic, silence, and background voices.

The upstream project's README publishes its own performance comparisons and device measurements. Those are upstream claims, not independent measurements on the ROG Phone 7. No performance or accuracy claim for the user's device is made here.

## Runtime and privacy

- First use requires internet access to download the pinned ~544 KB native library. Subsequent uses load the verified app-private copy.
- No audio, transcript, embedding, or personal data is sent to TEN or any server by this VAD integration.
- The app's existing imported source and prepared audio remain app-private.
- On non-arm64 devices or when the download / native load fails, the existing energy-based fallback remains available.

## License

TEN VAD is distributed under the upstream project's Apache 2.0 license with additional deployment conditions. This project is intended for a single user's personal assistant and that user's direct use; it must not be deployed to compete with Agora offerings or to enable third parties to develop/deploy applications. The upstream LICENSE and NOTICES files are included under `third_party/ten-vad/`. The application documentation should include the attribution “Powered by ten-vad”.

## Acceptance checks still required

1. Build the exact PR head with the Android Gradle Plugin / JNA AAR.
2. Install on an arm64 Android device and verify first-run download, Git blob verification, JNA load, VAD create/process/destroy, and offline cached reuse.
3. Test Chinese, Italian, and code-switched recordings, as well as silence, music, TV, traffic, clipping, quiet speech, and background voices.
4. Compare selected segments against Stage 20's energy-only results.
5. Measure runtime, memory, and battery impact on the ROG Phone 7.
6. Confirm that TEN VAD receives 16 kHz mono PCM, while MECT-B2 receives a mono PCM16 WAV at 16 kHz or 44.1 kHz (maximum 60 seconds); the 44.1-kHz path must use the model-resident upstream resampler.

No device-level validation is claimed by this change.
