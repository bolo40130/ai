# Final audit and release acceptance checklist

This checklist separates automated build evidence from actual ROG Phone 7 runtime acceptance. A successful CI build is not proof that a native runtime works on-device.

## Automated CI gates

- [ ] Main-branch push runs the standard Android unit tests and debug APK build.
- [ ] Main-branch changes to app/native sources run the native JNI/TTS APK build.
- [ ] Main-branch changes to the ZONOS3 Android integration run the ARM64 feasibility probe.
- [ ] Pull requests targeting main run the applicable workflows based on changed paths.
- [ ] Standard and native build artifacts are generated from the same commit under test.
- [ ] APK package, ABI and manifest are inspected before release.
- [ ] Downloaded native/model assets are checksum-verified.
- [ ] CI workflow definitions are reviewed when upstream pins, NDK, Gradle or Android SDK versions change.

## Device gates — ASUS ROG Phone 7 (Snapdragon 8 Gen 2)

- [ ] Install, launch, restart and uninstall/reinstall behavior.
- [ ] Download/load local language model; GPU and CPU fallback.
- [ ] Chinese and Italian text chat; stream ordering and response stability.
- [ ] Learning mode on/off and topic persistence across process restart.
- [ ] Gentle correction, role-play and short Italian practice quality.
- [ ] Speech recognition for Italian and Chinese; record whether the provider is on-device or network-backed.
- [ ] Mixed Chinese/Italian speech recognition; Android 14+ now requests system language switching for it-IT and zh-CN, but do not mark passed unless the actual provider and real code-switch samples are tested.
- [ ] Verify both Chinese and Italian speech models are downloaded in the selected on-device recognition provider; verify fallback behavior when switching is unsupported.
- [ ] System TTS and native TTS generation/playback.
- [ ] Import source audio up to 5 minutes; prove selected encoder reference never exceeds 60 seconds.
- [ ] TEN VAD load, energy fallback, and real recording quality.
- [ ] Independently prepare and test zh, it and mix profiles.
- [ ] Verify native speaker embedding extraction and cloned speech quality.
- [ ] Stop during generation and playback; check background/foreground and incoming-call behavior.
- [ ] Offline test after all required models/native assets have been downloaded.
- [ ] Peak RAM, storage use, temperature, battery and latency measurements.
- [ ] Run a sustained 30-minute conversation/voice session and inspect crashes, audio leaks and thermal throttling.

## Security and release gates

- [ ] Review dependency licenses and third-party notices.
- [ ] Confirm voice consent UX and local data deletion behavior.
- [ ] Encrypt sensitive local memory and voice embeddings at rest, or document an explicit risk acceptance.
- [ ] Confirm Android backup policy does not unintentionally export private memory or voice samples.
- [ ] Configure a release signing key outside the repository (GitHub secrets or local secure signing).
- [ ] Build a signed release APK and verify its signature and SHA-256.
- [ ] Verify install/upgrade from the prior package version.
- [ ] Do not label a debug artifact as a final release.

## Known limitations until implemented or tested

- Android 14+ speech input now requests automatic it-IT/zh-CN language switching and reports provider detection/switch status. This is best-effort only: actual switching depends on provider support and both downloaded language models; older Android versions retain single-language recognition.
- Speech recognition offline behavior depends on the Android provider.
- Stop currently guarantees UI/audio cancellation, not a verified hard stop of LiteRT-LM decoding.
- Memory retrieval is bounded lexical matching, not semantic vector search; local JSON memory is not separately encrypted.
- Native voice/TTS and TEN VAD have passed cloud compilation, not target-device runtime acceptance.
- The Italian tutor is prompt-guided; a persistent spaced-repetition vocabulary tracker is not yet implemented.
- Release signing and physical-device acceptance remain separate release gates.
