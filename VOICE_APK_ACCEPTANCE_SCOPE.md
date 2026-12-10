# Voice-enabled APK delivery scope

## Required deliverable

The only APK intended for user delivery and ROG Phone 7 testing is:

- Artifact name: `personal-ai-native-tts-debug-apk`
- Target ABI: ARM64
- Required native component: ZONOS3 JNI/TTS library
- Required output: installable Android Debug APK, with artifact SHA-256 and exact source commit recorded.

The standard non-voice APK is not a deliverable and must not be presented as the completed app.

## Automated release validation

The final integration branch is validated by an explicit, manual, serial dispatch; do not merge the branch into `main` or rely on a PR merge to start final validation. The native voice workflow is the primary delivery gate and must pass:

- Native ARM64 JNI compilation.
- Native-enabled Debug APK assembly.
- APK metadata, package/permission and model-payload checks.
- AArch64 ELF verification for the ZONOS3 native library.
- SHA-256 generation and artifact upload under the required name.

The standard Android workflow is dispatched only after the native voice workflow completes. Its non-voice APK is not the requested artifact.

## Device acceptance

After the native artifact is available, install it on the ROG Phone 7 and verify app launch, navigation, microphone permission handling, system TTS fallback, native ZONOS3 TTS loading/playback, voice profile import/use, cancellation and app lifecycle behavior. Model inference, Whisper ASR, long-form audio, memory/backup restore, resource usage and sustained-session stability remain separate device checks and must not be claimed as passed without device evidence.

## Release honesty

A successful CI build proves that the APK was built and passed the listed automated checks. It does not prove that the app has been installed or that microphone recognition, voice similarity, model inference, thermal behavior or long-session reliability works on a physical phone. This is a Debug test APK, not a production-signed release.

## Final integration-branch CI run order

Both final validation workflows support manual dispatch against the selected branch. For `integration/v1.1-final`, run them sequentially:

1. Dispatch **Android native voice and TTS build** first. Confirm the ARM64 JNI build, native-enabled APK checks, APK checksum, and `personal-ai-native-tts-debug-apk` artifact all succeed.
2. Only after step 1 completes, dispatch **Android debug APK**. Confirm the full JVM unit suite, debug/instrumentation APK assembly, and API 34 emulator instrumentation suite succeed.
3. Keep the two workflows in their shared non-cancelling concurrency group; do not start a second Android validation run while one is active.

The standard workflow's emulator APK is a non-native build. Its instrumentation result validates the covered Android persistence/backup paths, but it does not replace the native ARM64 artifact or ROG Phone 7 native TTS/ASR device acceptance.
