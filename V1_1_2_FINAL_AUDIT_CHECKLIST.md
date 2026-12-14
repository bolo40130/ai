# Version 1.1.2 Final Audit Checklist

## Speaker extraction — source and automated validation
- [ ] Foreground/background policy covers every peer-runtime eviction and the transition into encoder loading.
- [ ] If Activity backgrounds before JNI starts, no additional model eviction or encoder load begins; the exclusive lease is released exactly once.
- [ ] If Activity backgrounds after synchronous JNI extraction begins, the bounded operation completes or reports a real error, encrypted save is atomic, temporary plaintext is removed, and the lease is released exactly once.
- [ ] Progress UI uses truthful stage milestones; native extraction remains indeterminate unless native code provides a real progress callback.
- [ ] Model load false/exception/OOM/linkage paths always attempt safe encoder cleanup; native partial-initialization semantics are documented and tested.
- [ ] WAV parser rejects malformed/truncated headers, unsupported formats, oversized PCM, invalid duration and non-finite/out-of-range samples.
- [ ] PCM16, PCM_FLOAT and PCM8 decode/downmix; resampling produces valid mono PCM16 16 kHz output and correct RIFF sizes.
- [ ] VAD and energy fallback paths cover silence, music/noise, low voiced ratio, clipping, low/high volume, short audio and maximum-length audio.
- [ ] Model download verifies pinned revision, exact length and SHA-256; failed/corrupt assets are rejected and retry state recovers after process death.
- [ ] Chinese and Italian profiles remain isolated; profile/kind AAD mismatch and tampering are rejected.
- [ ] Encrypted embedding decrypts to exactly 192 finite floats (768 bytes); old valid profile is not destroyed by a failed replacement.
- [ ] Process-death cleanup removes only known temporary plaintext files and never permanent encrypted user assets.
- [ ] No duplicate extraction on repeated taps; no stale callbacks update a destroyed/recreated Activity.
- [ ] AppWorkGate ownership is released exactly once for success, failure, executor rejection, OOM, background pause and Activity destruction.

## Speaker extraction — ROG Phone 7 physical-device acceptance
- [ ] Import and prepare a Chinese sample; inspect duration, voiced ratio, clipping and prepared WAV format.
- [ ] Extract and save Chinese 192-float profile; close/reopen app and decrypt/validate profile.
- [ ] Repeat independently for Italian; verify one profile never overwrites the other.
- [ ] Test malformed audio, silent/noisy audio, clipped audio, short audio, maximum allowed audio and corrupted model file.
- [ ] Test backgrounding during peer-model eviction, encoder load, JNI extraction and encrypted save.
- [ ] Test repeated taps, hide progress, Activity recreation and process restart.
- [ ] Confirm encoder is unloaded after success and all failure paths; verify no stuck exclusive resource lease.
- [ ] Inspect logcat for native load/free errors and verify no sensitive audio/embedding contents are logged.

## Local chat performance — baseline and tuning
- [ ] Fixed short/medium/long benchmark prompts and a scoring rubric are versioned with the plan.
- [ ] Cold model-load time and warm-turn latency are measured separately.
- [ ] At least three repetitions per prompt/backend/configuration under comparable thermal and battery conditions.
- [ ] Record backend, CPU thread count, prompt/context size, end-to-end first chunk, inference first chunk, total response time, characters/second, PSS/peak PSS and thermal state.
- [ ] GPU and CPU configurations are compared; CPU threadCount sweep uses only supported LiteRT-LM API.
- [ ] MTP/speculative decoding is tested only if exact model artifact/runtime supports it; default remains unchanged otherwise.
- [ ] Compare answer correctness, Chinese explanations, Italian grammar corrections and context continuity before/after tuning.
- [ ] No default output-token or context truncation is introduced without paired quality evidence.
- [ ] Adopt only repeatable improvements meeting the plan threshold; document negative experiments and retain the safest configuration when gains are inconclusive.
- [ ] Re-run changed JVM tests and the single planned integration build; do not launch overlapping Gradle packaging jobs.

## Integration and delivery
- [ ] Re-read development handbook, 1.1.1 dependency status and this plan before integration.
- [ ] Android Debug CI, JVM tests and ARM64 native build pass on the same integration commit.
- [ ] Artifact metadata, ABI, SHA-256 and included native libraries are verified.
- [ ] Install the correct native-enabled APK on ROG Phone 7 and complete the physical-device checks above.
- [ ] Report source review, unit tests, instrumentation, CI build, emulator and physical-device acceptance as separate statuses.
