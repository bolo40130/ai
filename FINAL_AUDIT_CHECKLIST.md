# Final audit and release acceptance checklist

## Automated gates
- [ ] Debug APK builds on the exact release-candidate commit.
- [ ] Native ARM64 JNI/TTS APK builds on the exact release-candidate commit.
- [ ] All JVM unit tests pass.
- [ ] APK package, ABI and manifest are inspected.
- [ ] Downloaded native/model assets are checksum-verified.

## Device gates — ASUS ROG Phone 7
- [ ] Install, launch, restart and uninstall/reinstall behavior.
- [ ] Download/load local language model; GPU and CPU fallback.
- [ ] Chinese and Italian text chat; stream ordering and response stability.
- [ ] Learning mode on/off and topic persistence across process restart.
- [ ] Gentle correction, role-play and short Italian practice quality.
- [ ] Speech recognition for Italian and Chinese; explicitly record whether the provider is on-device or network-backed.
- [ ] Mixed Chinese/Italian speech recognition behavior; do not mark passed unless tested.
- [ ] System TTS and native TTS generation/playback.
- [ ] Import source audio up to 5 minutes; prove the selected encoder reference never exceeds 60 seconds.
- [ ] TEN VAD load, energy fallback, and real recording quality.
- [ ] Independently prepare and test zh, it and mix profiles.
- [ ] Verify native speaker embedding extraction and cloned speech quality.
- [ ] Stop during generation and playback; check background/foreground and incoming-call behavior.
- [ ] Offline test after all required models/native assets have been downloaded.
- [ ] Peak RAM, storage use, temperature, battery and latency measurements.

## Security and release gates
- [ ] Review dependency licenses and third-party notices.
- [ ] Confirm voice consent UX and local data deletion behavior.
- [ ] Decide whether local memory and voice embeddings require at-rest encryption.
- [ ] Configure a release signing key outside the repository (GitHub secrets or local secure signing).
- [ ] Build a signed release APK and verify its signature and SHA-256.
- [ ] Verify install/upgrade from the prior package version.
- [ ] Do not label a debug artifact as a final release.

## Known limitations until tested or implemented
- Android SpeechRecognizer currently selects one language per recognition request; reliable automatic Chinese/Italian code-switch ASR is not implemented.
- Speech recognition offline behavior depends on the Android provider.
- Stop currently guarantees UI/audio cancellation, not a verified hard stop of LiteRT-LM decoding.
- Memory retrieval is bounded lexical matching, not semantic vector search; local JSON memory is not separately encrypted.
- Native voice/TTS and TEN VAD have passed cloud compilation, not target-device runtime acceptance.
