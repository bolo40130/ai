# Final audit and release acceptance checklist

This checklist separates source/build evidence from actual ROG Phone 7 runtime acceptance. A successful build is not proof that a native runtime or model works on-device.

## Repository and build state

- [x] PR #21 (memory v2) merged into `main`.
- [x] PR #22 (resource scheduler diagnostics) merged into `main`.
- [x] Configure both Android workflows to trigger automatically only when a PR is merged into `main` with the `release-ready` label.
- [x] Retain `workflow_dispatch` for explicit final validation of the frozen integration branch; ordinary pushes and PR updates do not trigger APK builds.
- [x] Keep ordinary pushes and unlabelled/intermediate PR merges from consuming build capacity.
- [x] Add model inventory policy tests for verification, retained Whisper data and verified-model precedence.
- [x] Add 100-iteration AppWorkGate cancellation-versus-grant race test.
- [x] Add voice temporary-file cleanup tests and model-asset manifest tests.
- [ ] Build the standard Debug APK and pass JVM unit tests.
- [ ] Build the native-enabled ARM64 Debug APK; this is the intended integrated test artifact.
- [ ] Review CI APK checks for package ID, min/target SDK, required permissions, forbidden broad storage access, absence of bundled model weights, and native ARM64 library/ELF; inspect final APK contents and signature.
- [ ] Run Android API 34 instrumentation tests when runner capacity is available.
- [ ] Publish APK SHA-256 and record the exact source commit used.
- [ ] Review dependency licenses and third-party notices before a production release.

**Artifact selection:** the standard Debug APK does not include the ZONOS3 JNI library. Use the native-enabled artifact named `personal-ai-native-tts-debug-apk` for the integrated ROG Phone 7 feature test. Do not treat the standard APK as the complete voice-cloning build.

**Current validation status:** after the source merges through 2026-11-29, no final-head build, JVM unit-test, emulator, or model-inference pass is claimed. Additional inventory, cancellation-race, voice-cleanup and model-manifest tests have been added but remain unexecuted. The initial phone smoke test is intentionally planned without downloading or running models.

## ROG Phone 7 — initial phone smoke test (no model inference)

- [ ] Install the native-enabled ARM64 Debug APK and confirm the app launches.
- [ ] Confirm the main screen renders without crash, blank sections or stuck loading indicators.
- [ ] Navigate through chat, Italian learning, memory/history, voice-profile and backup sections without loading a model.
- [ ] Toggle Italian learning mode and topics; restart the app and check saved settings.
- [ ] Open performance diagnostics and confirm PSS/heap/thermal/resource-queue fields render without errors.
- [ ] Background and foreground the app; rotate/recreate the Activity if supported; confirm no crash or stale progress overlay.
- [ ] Test permission denial and later permission grant without forcing the user through a crash loop.
- [ ] Confirm model weights are not bundled in the APK and are not downloaded during this smoke test.
- [ ] Create an encrypted portable backup of non-sensitive test data, then verify the archive can be selected for restore. Do not overwrite real data during the first test.
- [ ] Record app version, Android version, free storage, and any crash/ANR symptoms.

Do not uninstall an existing installation merely to work around a signing mismatch before backing up. Debug APKs built on separate GitHub-hosted runners may use different ephemeral debug signing keys; uninstalling clears app-private memory and voice profiles.

## Italian native TTS PCM diagnostic

- [x] The performance probe calls the real JNI `nativeGenerateSpeech` path using the decrypted Italian 192-float speaker embedding and `it` language code.
- [x] Validate non-empty, finite, non-silent PCM and positive duration through a pure Kotlin helper.
- [x] Add unit tests for valid PCM, empty output, silence, NaN, infinity, invalid sample rate and invalid duration.
- [ ] Run the new PCM diagnostics unit tests on the current integration head and retain the test report.
- [ ] Build and package the native ARM64 JNI/TTS APK on the same integration head.
- [ ] On the ROG Phone 7, decrypt the real Italian profile, load pinned TTS assets, generate PCM through JNI, play audible Italian speech, and verify stop/cancel and lifecycle cleanup.

The first three checked items are source changes only. They are not evidence that the unit tests have run or that native inference/playback has passed on a physical phone.

## ROG Phone 7 — model and audio acceptance (later, after smoke test)

- [ ] Download/load the local chat model; verify GPU and CPU fallback.
- [ ] Verify model inventory states for active transfer, active verification, retained/resumable Whisper data, verified, pending-verification and missing assets; confirm pinned revision and SHA-256 fingerprints.
- [ ] Cancel chat, speaker-encoder, ZONOS3 and Whisper downloads; confirm UI recovery and ASR partial-download continuation.
- [ ] Verify cancellation failures retain DownloadManager IDs and that delete actions never remove files while transfers are still active.
- [ ] Chinese and Italian text chat; stream ordering, first-token latency and response stability.
- [ ] Learning mode quality: natural everyday Italian, gentle correction, role-play and practical vocabulary.
- [ ] Download Whisper and verify Chinese, Italian and mixed-language recognition using real samples.
- [ ] Verify offline ASR in airplane mode after model installation; transcript remains editable before sending.
- [ ] Test system TTS and native ZONOS3 TTS generation/playback.
- [ ] Test long Chinese and Italian manual/streaming speech for bounded chunking, natural joins, no truncation and per-chunk system-TTS fallback.
- [ ] Import source audio up to 5 minutes; prove the selected encoder reference never exceeds 60 seconds.
- [ ] Independently prepare and test zh, it and mix voice profiles.
- [ ] Verify speaker embedding extraction, pronunciation and voice similarity.
- [ ] Stop during generation and playback; check cancellation, background/foreground, incoming-call and Activity teardown behavior.
- [ ] Measure peak RAM/native heap, storage, temperature, battery, cold-start and response latency.
- [ ] Run a sustained 30-minute conversation/voice session and inspect crashes, audio leaks and thermal throttling.

## Security and production release gates

- [ ] Confirm voice consent UX and local data deletion behavior.
- [x] Add JNI-side 60-second / 16 kHz PCM16 speaker-reference bound and scoped clearing of temporary raw audio and extracted embeddings.
- [x] Add JNI-side 4 KiB TTS input bound and scoped clearing of temporary speaker embeddings, codec buffers and generated PCM.
- [x] Wipe the full allocated capacity of native temporary vectors, including unused capacity after vector shrink/erase.
- [x] Catch native allocation failures at JNI boundaries and map them to Java OutOfMemoryError rather than allowing C++ exceptions to escape.
- [x] Zeroize voice-vault and portable-backup streaming plaintext/cipher buffers; wipe decrypted restore-journal bytes and clean known interrupted plaintext voice/backup work files once per app process.
- [x] Handle OutOfMemoryError in chat model load, summary recovery, voice import, audio preprocessing and speaker extraction by releasing native resources instead of attempting more allocations.
- [ ] Verify encrypted memory and voice assets at rest, including restore and failure rollback paths.
- [ ] Confirm Android backup policy does not unintentionally export private memory or voice samples.
- [ ] Configure a production signing key outside the repository.
- [ ] Build a signed release APK and verify its signature and SHA-256.
- [ ] Verify install/upgrade from the prior package version.
- [ ] Do not label a Debug artifact as a final production release.

## Known limitations

- The default Qwen3 0.6B model is a compact compatibility baseline, not a large-capability assistant.
- Mixed-language ASR detects language per VAD segment; word-level switching inside one uninterrupted segment is not guaranteed.
- The Italian shadowing score is ASR text matching, not phoneme-level pronunciation assessment.
- Memory retrieval is bounded lexical/BM25-style matching with Chinese/Italian query expansion, not neural-vector retrieval.
- The scheduler's 120-second lease-age warning is a diagnostic snapshot, not an automatic watchdog or forced lease reclaim.
- Stop cancels the LiteRT-LM conversation and suppresses late UI chunks, but hard native decode termination and resource-release timing require phone stress tests.
- Native voice/TTS source code and ARM64 build workflow exist; successful phone-side loading, pronunciation, similarity and thermal behavior are not yet accepted.
- The Italian tutor is prompt-guided rather than fine-tuned.
- Manual pause controls are not provided for Android DownloadManager transfers; the system may pause/resume them automatically under network conditions. Users can cancel and restart these transfers. Whisper has a custom validated byte-range resume path.
- Production signing and physical-device acceptance remain separate release gates.


## 2026-11-30 follow-up — automatic final-merge workflow policy

The two Android workflows are now configured for a single release gate:

1. Finish integrating all source and documentation changes into one final release-candidate PR targeting `main`.
2. Add the GitHub label `release-ready` to that PR **before merging**.
3. When that labelled PR is merged into `main`, GitHub automatically starts both workflows:
   - `Android debug APK`: JVM unit tests, standard Debug APK integrity checks, and Android API 34 instrumentation tests.
   - `Android native voice and TTS build`: native ARM64 JNI compilation, APK/ELF architecture checks, and SHA-256 generation.
4. The required device-test artifact is `personal-ai-native-tts-debug-apk`. The standard Debug APK does not contain the ZONOS3 JNI library and is not the full voice test build.

Both workflow files listen only for `pull_request: types: [closed]`; each build job additionally requires `pull_request.merged == true`, base branch `main`, and the `release-ready` label. There is no `workflow_dispatch` trigger and no manual rerun path. Ordinary pushes, intermediate PR merges, and closed-but-unmerged PRs do not start these builds.

**Current validation status:** the trigger configuration and this checklist update are committed, but neither workflow has yet run against the current final source head. No final-head APK, JVM test, emulator test, or native build is claimed. Physical ROG Phone 7 acceptance remains a separate required gate.

**Important:** do not add `release-ready` or merge the final candidate until source review and integration are complete. A successful CI run is necessary but does not prove model inference, real microphone recognition, voice similarity, thermal stability, or 30-minute session reliability on the ROG Phone 7.

## 2026-11-30 final integrated CI candidate

The integrated source baseline for this candidate is `main` commit `49d7834d4f428de8f79e7f27108724aae50e9d45`. All current feature and hardening changes are already merged; this candidate adds no new application behavior. The final merge is intended to validate the integrated code and the APK verification scripts through the automatic release gate.

This is a **Debug test candidate**, not a production release. The native-enabled APK is the required artifact for the ROG Phone 7 smoke test. Do not treat CI success as physical-device acceptance or as permission to store irreplaceable personal data before backup/restore and encryption checks are completed.

## 2026-11-30 CI evidence — native build passed, standard packaging needs diagnosis

- Native workflow run #276 completed successfully on source commit `ce9e710c2910e1e6eb8a077d31d1f279d53e19f6`. Rust text-normalizer cross-compilation, `testDebugUnitTest`, native-enabled `assembleDebug`, APK metadata/permission/model-payload checks, ARM64 ELF verification and SHA-256 generation all passed.
- Native APK SHA-256: `3e49d092e56c45a17217a9e5a6b14ae4252e5dd3db6fb9538786279cad7fbb4a`. Artifact: `personal-ai-native-tts-debug-apk`, ID `15355959456`, size 35,145,425 bytes (artifact ZIP); contained APK size 79,094,307 bytes.
- Standard workflow run #343 compiled Kotlin and reached `testDebugUnitTest`, but failed at `:app:packageDebug` with an incomplete Gradle exception message. The instrumentation job was skipped and no standard APK artifact was uploaded.
- The standard workflow now adds `--stacktrace` to Gradle so any repeat packaging failure includes its underlying cause. The next labelled final merge will revalidate the standard build and instrumentation path; the native APK above is a valid test artifact but does not replace the missing emulator result.

## 2026-11-30 CI evidence — emulator harness and Gradle heap fixes

- Standard workflow run #344 successfully built the standard Debug APK and passed metadata, permission, payload and signature checks. It uploaded `personal-ai-debug-apk` (artifact ID `15355914574`), SHA-256 `8107726f96d2badb0561f55c9f1b6efa685a2bfb33d42794cb38830732f262c2`.
- The API 34 emulator booted, but the test script failed before APK installation because the emulator action invoked each line in a separate shell. PR #75 moved the script into `.github/scripts/run-android-instrumentation.sh` and runs it as one process; this fix is merged, but not yet validated by a new emulator run.
- Standard workflow run #345 then exposed an intermittent `:app:packageDebug` failure caused by `java.lang.OutOfMemoryError: Java heap space`. The app's standard APK contains multiple ABI native libraries and is substantially larger than the ARM64-only voice APK.
- This change sets Gradle heap to 4 GiB, Kotlin daemon heap to 1 GiB, and caps Gradle workers at 2. A new release-ready merge is required to validate the memory and emulator fixes; no emulator pass is claimed yet.

## 2026-12-10 — current integration branch supersedes earlier workflow notes

This section is authoritative for the current `integration/v1.1-final` branch. Earlier entries in this historical checklist describe older release-gate configurations and must not be used to infer the current trigger policy.

- Current integration head at the time of this audit: `51081f08998916cc67b33819be3538ef88604a86`.
- Both `.github/workflows/android-native-jni.yml` and `.github/workflows/android-build.yml` now support explicit `workflow_dispatch` on the selected branch.
- The two final validation workflows share a non-cancelling concurrency group, so only one Android build/test job set runs at a time; the second waits rather than cancelling or competing with the first.
- Final integration acceptance order is documented in `VOICE_APK_ACCEPTANCE_SCOPE.md` and `DEVELOPMENT_RULES.md`: dispatch the standard Android workflow first; while it runs, dispatch the native voice workflow so `prepare-native` overlaps; the native Gradle packaging job waits on the shared non-cancelling concurrency lock. Do not launch the focused module suite in parallel with the full JVM suite.
- These final full-build workflows have **not** yet been dispatched against the current integration head. Do not claim a final APK build, emulator pass, or native APK artifact from this branch yet.
- Targeted module workflow run `48579931729` completed successfully for the earlier 18-class validation set. The follow-up run `48579992417`, which includes the latest Whisper Content-Range and test cleanup changes, also completed successfully. These are targeted JVM tests, not the complete release gate.
- Source review of MainActivity settings found concrete listeners and persistence paths for Italian system speech language, learning mode/topic/CEFR level, Cloudflare/DeepSeek preferences and depth, ASR language mode, voice profile actions, model management, memory/history, and encrypted learning backup. This is static source evidence only; it does not replace interaction testing on Android.
- Remaining acceptance gates: complete source review; final serial native and standard CI runs; review APK metadata/signature/checksum and dependency notices; install and smoke-test the native ARM64 APK on ROG Phone 7; verify real Whisper download/recognition, TTS, OCR/AI image flow, backup/restore and settings persistence on-device.
- 1.1 remains local-only: no account login or automatic cross-device cloud sync. Encrypted manual learning backup/restore is in scope. Account binding and multi-device synchronization remain 1.2 work.


## 2026-12-10 — Italian native TTS PCM and accelerated validation follow-up

- Latest application-source commit for this PCM probe: `3a71fb269ff82903164c4a72cbb62e075a9dd45d`; later commits in this batch update the focused test workflow and validation documentation.
- The Italian performance probe still invokes the real JNI `nativeGenerateSpeech` call with the decrypted Italian speaker embedding and `it` language code. Its returned 44.1 kHz float32 PCM is now passed to the pure Kotlin `NativeTtsPcmDiagnostics` validator.
- Added unit coverage for valid non-silent PCM, empty PCM, silence, NaN, infinity, invalid sample rate and invalid duration. Added this test class to the focused 1.1 module-validation workflow.
- Source changes and test definitions are committed. The current head has no associated workflow run evidence; the new unit tests have **not** been executed, and no native APK build or emulator pass is claimed.
- The accelerated CI sequence is documented in `DEVELOPMENT_RULES.md` and `VOICE_APK_ACCEPTANCE_SCOPE.md`: start the standard Android workflow, dispatch the native workflow while it runs, let `prepare-native` overlap, and let native Gradle packaging wait on the shared non-cancelling lock.
- Remaining gates: execute the current-head JVM suite and API 34 instrumentation, build and verify the ARM64 native APK, then run real Italian profile/JNI generation and audible playback on the ROG Phone 7.



## 2026-12-10 — accelerated CI order consistency review

- Reviewed the actual workflow definitions on `integration/v1.1-final`: `.github/workflows/android-build.yml` runs `testDebugUnitTest`, APK checks and API 34 instrumentation; `.github/workflows/android-native-jni.yml` has an independent `prepare-native` job and a Gradle packaging job in the shared non-cancelling concurrency group.
- Corrected the acceptance-scope document so its order matches `DEVELOPMENT_RULES.md`: standard workflow first, native preparation in parallel, native Gradle packaging after the shared lock is released.
- `NativeTtsPcmDiagnosticsTest` is included in the complete `testDebugUnitTest` task automatically; the focused module workflow also includes it, but should not be run concurrently with the complete suite.
- This is a workflow/source review only. No current-head CI run has been dispatched or passed; no native APK artifact or physical-device TTS result is available yet.


## 2026-12-10 — PCM integrity hardening and trigger review

- Hardened `NativeTtsPcmDiagnostics`: returned PCM must now remain within the normalized float range [-1, 1], in addition to being non-empty, finite, non-silent and longer than 1 ms at 44.1 kHz.
- Added two unit cases for positive and negative out-of-range samples. The PCM diagnostics suite now contains 9 tests. These are source/test changes only; execution remains pending.
- Hardened `native_tts_jni.cpp`: decoder output containing NaN or infinity is rejected and the utterance fails, rather than silently converting invalid samples to zero. Finite output is still clamped to the supported normalized range before JNI return.
- Updated `DEVELOPMENT_RULES.md` to make normalized PCM bounds and native non-finite rejection part of the acceptance contract.
- Workflow trigger review: both final workflows declare `workflow_dispatch`, but their push branch allowlists do not include `integration/v1.1-final`. Commits on this integration branch therefore do not automatically start these workflows; explicit manual dispatch is required. Do not change trigger policy or create dummy commits just to start CI.
- No current-head CI run has been dispatched or passed. Native ARM64 packaging, emulator instrumentation, APK artifact checks and ROG Phone 7 runtime/audio acceptance remain pending.

## 2026-12-11 — defer full APK validation until feature and UI integration is complete

This entry supersedes the earlier workflow-trigger notes above for the current integration branch.

- Removed automatic `push` triggers from both Android build workflows. They now run only by explicit `workflow_dispatch` or when a PR carrying the `release-ready` label is merged into `main`.
- Intermediate commits to `integration/v1.1-final`, ordinary PR updates, and unlabelled PR merges no longer consume Gradle/native build capacity.
- The previous workflow configuration still triggered builds on integration pushes despite older README wording. A small number of runs were therefore already started by the source commits immediately before this trigger correction; they are not new acceptance runs requested after the policy change.
- Continue functional implementation, source review, test coverage and visual integration first. Run the standard Debug APK, emulator suite and native ARM64 APK together at the next agreed integration checkpoint.
- Fixed lesson-stage launch: entering a lesson stage now persists the started state, rejects an invalid prerequisite state, and dismisses the lesson workspace before switching to the tutor conversation. This allows the learner to return and explicitly confirm completion.
- Applied shared AppDesignSystem spacing, rounded-card and action-button styling to the curriculum lesson workspace. No new APK build is claimed for these source changes.


## 2026-12-13 — 1.1.1 Gemini/Groq local-router and visual acceptance gates

This section supersedes legacy Cloudflare/DeepSeek provider assumptions for the 1.1.1 candidate. The original 1.1 history remains useful for earlier evidence, but must not be interpreted as validation of the new provider architecture.

### Source and architecture
- [ ] Local router is the only AI tutor entry point used by app screens.
- [ ] Gemini adapter is primary; Groq adapter is backup; local Qwen3-0.6B is offline fallback.
- [ ] No active DeepSeek, Cloudflare Workers AI, OpenRouter or OpenAI API/Realtime consumer route remains.
- [ ] Legacy settings migration cannot silently enable an excluded provider or transmit old credentials.
- [ ] Gemini→Groq and Gemini→Groq→Qwen fallback behavior is covered, including cancellation, quota, timeout and partial-stream cases.

### Credential, privacy and cost
- [ ] Gemini/Groq keys are masked and Android Keystore encrypted; replace/delete/restart behavior verified.
- [ ] No key appears in logs, crash reports, APK constants, exported backups or diagnostics.
- [ ] Cloud use requires explicit opt-in and a clear disclosure of transmitted data.
- [ ] No long-term memory, voice sample, speaker embedding or backup is sent by default.
- [ ] No exact remaining quota is claimed without authoritative provider usage data.
- [ ] Managed cloud mode remains unavailable unless a real service has been deployed and separately audited.

### Learning and UI
- [ ] A1–B2 lesson quality and course-to-vocabulary coverage reviewed dynamically; current catalog counts are not treated as completion proof.
- [ ] Learning progress, course mastery, daily plan, due review and mistakes remain independent and persist after restart.
- [ ] OCR original text and AI interpretation are distinguishable; uncertain recognition is not presented as verified.
- [ ] Chat, learning home, curriculum, vocabulary/review, OCR, voice/model management, AI settings and general settings follow the shared visual specification.
- [ ] Chat keyboard avoidance, blue centered send action, copy/read icons, touch targets, TalkBack labels, font scaling and screen states are checked on device.
- [ ] Visual acceptance includes real rendered screenshots and interaction checks, not only design-token changes.

### Final routing/device acceptance
- [ ] Gemini real inference succeeds using an explicitly configured key.
- [ ] Gemini failure triggers Groq once and clearly reports the switch.
- [ ] Both cloud providers failing returns a truthful local Qwen response or a clear local-unavailable error.
- [ ] Cloud-disabled and offline flows remain usable.
- [ ] ROG Phone 7 validates settings persistence, chat UI, OCR, ASR, native JNI TTS/PCM playback, model resource scheduling, backup/restore and sustained-session behavior.
- [ ] Final ARM64 Native Voice/TTS APK SHA-256, source commit, workflow run and artifact identity are recorded.


### Provider-specific consent and cost controls
- [ ] Gemini Free-tier data-use disclosure is shown and consent is separately recorded before any Free-tier prompt is transmitted.
- [ ] Gemini Paid-tier use requires a distinct cost acknowledgement; no account billing upgrade or paid usage is initiated automatically.
- [ ] Groq retention and Zero Data Retention behavior is disclosed; paid Developer tier usage is not assumed to be free.
- [ ] Provider consent flags are independent; router fallback skips any provider without explicit consent.
- [ ] Gemini x-goog-api-key and Groq Bearer authentication are implemented against their respective official endpoints.
- [ ] Candidate model IDs are centrally configured and verified against live provider availability; deprecated model IDs are rejected.


- [ ] AI settings disclose that Keystore encryption protects API keys at rest but cannot guarantee protection from runtime extraction on a rooted/debugged/instrumented device.

## 1.1.1 cloud provider credential and routing acceptance

- [ ] On a supported Android device, save Gemini and Groq keys independently; force-stop/restart the app and confirm each key remains decryptable without ever being displayed in full.
- [ ] Replace and delete each key independently; confirm deleting one provider does not corrupt or remove the other provider's key and always disables the deleted provider.
- [ ] Verify first-install defaults: both providers disabled, both consents absent, and no cloud request is sent before explicit provider-specific consent and free-tier confirmation.
- [ ] Revoke consent or free-tier confirmation and confirm that provider is disabled for subsequent requests; document that an already transmitted in-flight request cannot be recalled.
- [ ] Exercise corrupted ciphertext, missing Keystore alias and Keystore invalidation/recovery. The app must report that the key needs reconfiguration; it must not silently generate a replacement key and pretend the old credential survived.
- [ ] Verify Gemini 429/quota pause persists across process restart; no automatic retry occurs. User-confirmed resume only clears the local pause and the next ordinary request is the availability check.
- [ ] Verify Groq receives no request unless independently enabled, consented and free-tier-confirmed; image payloads must never be sent to Groq.
- [ ] Verify Gemini zero-output failure can switch to Groq once only when Groq is eligible; partial Gemini output must not be duplicated or silently replaced.
- [ ] Verify Groq failure or both cloud providers being unavailable produces a truthful local Qwen fallback when ready, otherwise preserves the user's draft and reports unavailability.
- [ ] Verify API keys never appear in logs, URLs, analytics, crash text, exported backup or UI status labels.

**Coverage note:** `CloudAiRouterPolicyTest` and `CloudTutorProviderClientTest` cover routing decisions, request headers/SSE parsing, quota response handling and the Gemini-to-Groq failover cancellation edge. There is currently no dedicated automated `CloudProviderCredentialStore` test in the app JVM test source set. Android Keystore encryption, persistence, invalidation and restart behavior therefore remain explicit device acceptance gates; do not mark them complete based on source review or a successful APK build.

### Credential recovery UI — source fix added, runtime validation pending

- [x] Add an explicit destructive reset action that clears both local cloud-provider keys, provider preferences/consents/quota pauses and the Android Keystore alias after user confirmation.
- [x] Surface credential decryption/Keystore read failures as an actionable error instead of misreporting the provider as simply unconfigured.
- [ ] On device, simulate/verify a missing or invalidated Keystore key and confirm the error is visible and the confirmed reset restores the settings page to the safe disabled/unconsented default state.
- [ ] Confirm ordinary per-provider key deletion still works when the credential file is healthy and does not affect the other provider.



### Background native-model residency — source fix added, device validation pending

- [x] On backgrounding, stop speech output and cancel queued TTS requests.
- [x] Queue an exclusive, process-wide resource lease to unload resident ZONOS3 weights only after active synthesis has released its lease; cancel the queued eviction when the Activity resumes.
- [ ] Verify on device that backgrounding during synthesis stops playback, waits for synthesis teardown, then unloads ZONOS3 without racing JNI calls.
- [ ] Verify a quick foreground return cancels a queued eviction; if eviction has already started, the UI must accurately show the unloaded state and allow a fresh load.
- [ ] Verify unload failure leaves the runtime marked resident and does not report a false release.
- [ ] Recheck TTS/Whisper/chat admission and model-residency status after background/foreground transitions.

**Coverage note:** this is source-level lifecycle/resource coordination only. It has not been compiled or run on a device; include it in the single planned integration JVM/Debug gate and ROG Phone 7 acceptance. No native source or CMake input changed.


### OCR lifecycle / background acceptance

- [ ] Start image OCR, background the app before recognition completes, then return after completion; verify the current image's OCR result is stored, the request does not remain stuck as “recognizing”, and the pending chat send resumes exactly once.
- [ ] Return to foreground before OCR completes; verify the callback sends once after completion without duplicate dispatch.
- [ ] Replace or remove the selected image while OCR is in flight; verify the stale result cannot attach to the replacement or trigger a chat send.
- [ ] Destroy/recreate the Activity during OCR; verify the old Activity callback cannot publish into stale UI or trigger a duplicate request.
- [ ] Confirm background OCR completion does not transmit a cloud request until the app returns to foreground and the existing user-initiated send resumes.

**Coverage note:** `TutorOcrRequestPolicyTest` now covers background request ownership independently from foreground dispatch. The asynchronous Activity/executor behavior still requires integration and ROG Phone 7 validation; do not mark these device gates complete based on the unit policy test alone.

- [ ] Start the one-tap model performance probe, background the app during Whisper inference and during TTS load/generation; verify cancellation is observed, test-only TTS unload is attempted, the exclusive AppWorkGate lease is released, and no new heavy inference begins while backgrounded.


### Chat model background-load lifecycle

- [ ] Queue local chat-model loading behind another gate owner, background the Activity before grant, and verify the pending request is cancelled or the granted lease is immediately released without starting model load.
- [ ] Background after the grant but before its main-thread callback; verify the foreground guard closes the lease and no peer model is evicted.
- [ ] Background while `prepareRuntimeFor(Target.CHAT)` is releasing another runtime; verify the next step aborts and no further model eviction or chat initialization begins.
- [ ] Background during LiteRT chat-model initialization; verify the serialized engine worker unloads the model after initialization, the MODEL_LOAD lease remains held through unload completion, and the UI reports the confirmed residency state.
- [ ] Return to foreground after each cancellation path; verify a user can reload the chat model and send a message normally.

**Coverage note:** `RuntimeResidencyPolicyTest.chatModelLoadRequiresLiveForegroundActivity` covers the pure foreground gate. Queue handoff, asynchronous native initialization/unload ordering, and real-device memory behavior remain integration/ROG Phone 7 gates.


## ASR preparation lifecycle — background cancellation gate
- [ ] If the Activity backgrounds after ASR has acquired `AppWorkGate` but before Whisper recording/inference begins, stop subsequent peer-runtime eviction/preparation.
- [ ] Allow an already-started native unload to finish safely, then release the ASR lease exactly once and do not start Whisper capture/inference.
- [ ] Return to foreground and start a fresh ASR request; verify no stale cancellation flag, stranded lease, duplicate recording or unnecessary runtime unload.


## TTS preparation lifecycle — background cancellation gate
- [ ] Background the Activity after ZONOS3 acquires MODEL_LOAD but during peer-runtime eviction; verify no subsequent CHAT/ASR eviction begins.
- [ ] Verify any already-started native unload completes safely, the TTS MODEL_LOAD lease is released exactly once, and the persisted auto-load intent remains set.
- [ ] Return to foreground; verify one retry occurs, no duplicate TTS load is queued, and the resulting runtime status reflects actual residency.

**Coverage note:** RuntimeResidencyPolicyTest.ttsPreparationRequiresLiveForegroundActivity covers the pure foreground gate. Asynchronous gate handoff, peer unload ordering, persisted resume and actual native TTS loading remain integration/ROG Phone 7 gates.



## Speaker embedding extraction progress UI — ROG Phone 7 acceptance
- [ ] Start Chinese and Italian speaker-profile extraction separately; verify the dialog identifies CHAT, ZONOS3 and Whisper eviction stages accurately, skipping runtimes that are not resident.
- [ ] Verify WAV preparation/decryption, MECT-B2 integrity check, encoder load, native extraction, 192-dimension validation and encrypted save stage labels.
- [ ] During native JNI extraction, verify the progress indicator is indeterminate (no fabricated percent) and total/current-stage elapsed times continue updating.
- [ ] At 120 seconds in one stage, verify the long-stage/no-completion-callback warning appears without falsely marking the operation failed.
- [ ] Hide the dialog while work continues; verify voice status keeps updating and the operation is not duplicated by another tap.
- [ ] Verify success reaches 100% and persists the encrypted 192-float profile; verify OOM, invalid model, JNI and executor failures show an actionable error and release the exclusive lease exactly once.


## 2026-12-18 cloud failover privacy/correctness gate

- [x] Corrected unconditional Gemini-to-Groq failover: only quota, HTTP 5xx or transient network failures are eligible.
- [x] Authentication, permission, client/model errors, malformed/empty output and TLS trust failures do not trigger cross-provider transmission.
- [x] Existing zero-output/text-only/independent Groq-consent/one-fallback guards remain required; partial output never fails over.
- [x] Added JVM cases for HTTP 400/401/403/404 (ineligible), 429/500/503 (eligible) and quota-detail classification.
- [ ] Verify exact current PR #138 HEAD focused CI and inspect Gradle test logs before marking the new tests passed.
- [ ] Only run real Gemini/Groq smoke tests after the user provides credentials and explicitly confirms provider requests.
- Evidence boundary: implementation and test source are committed; CI pending. No live provider request, emulator, APK or ROG Phone 7 acceptance is claimed.


## 2026-12-18 APK build authorization guard

- [x] Automatic Cloud AI PR validation changed to bounded JVM tests + Kotlin compilation only; standard APK and Android test APK assembly removed.
- [x] ARM64 preparation and APK packaging changed to require explicit `workflow_dispatch` on `integration/v1.1-final`.
- [x] Standard APK validation Run `50281384559` was cancelled after the workflow update.
- [ ] Monitor pre-existing native workflow Run `50281384529`, which was launched under the previous PR condition. Preparation passed; the dependent APK job had begun environment setup at the latest poll. Cancellation is not available through the connected GitHub controls in this session.
- [ ] Do not build, distribute or use any artifact from Run 50281384529 as the post-performance acceptance APK. The user's explicit authorization sequence remains controlling.
- Evidence boundary: workflow files are updated and fetched back; no new APK is authorized by the updated workflows.


## 2026-12-18 transient network failover regression addition

- [x] Added a deterministic socket-timeout test proving transient connectivity failures are classified as eligible for guarded Groq failover.
- [x] Confirmed the source-level classification still excludes TLS trust failures and non-transient authentication/client/model errors.
- [ ] Execute the updated `CloudTutorProviderClientTest` on the exact current PR #138 HEAD `49046a80c378392d3d7117595f80152be224f4c4`; no current-head CI run has been returned yet.
- Evidence boundary: test source only; no live Gemini/Groq requests or emulator/device acceptance.


## 2026-12-18 cloud provider test lifecycle gate

- [x] Add a single-flight guard to prevent concurrent real-provider smoke tests from repeated taps or stacked confirmation dialogs.
- [x] Disable both provider test buttons while a test is active and restore them after the request settles.
- [x] Own the test client in the Activity and cancel/close it from `onDestroy()` so a test does not continue after its screen is destroyed.
- [x] Preserve explicit confirmation, independent provider data consent and free-tier acknowledgement; no live provider call was made during this change.
- [ ] Verify current PR #138 HEAD CI compiles and runs the provider transport tests and MainActivity changes.
- Evidence boundary: implementation/source review only; no emulator or device acceptance.


## 2026-12-18 workflow authorization outcome

- [x] Confirmed pre-guard Run `50281384529` completed native ARM64 APK build, metadata/ELF/signature/dependency verification and uploaded artifact ID `17220336016`; it is a historical development artifact only, not the authorized post-performance release candidate.
- [x] Confirmed standard APK run `50281384559` was cancelled.
- [x] Confirmed post-guard native run `50282071889` skipped both native preparation and APK packaging on the PR event.
- [x] Confirmed automatic Cloud AI PR workflow no longer contains APK assembly tasks.
- [ ] Obtain focused current-head source/JVM validation for provider failover classification, socket timeout and single-flight/lifecycle-safe settings test.
- Evidence boundary: the older native APK build is verified but not a user acceptance artifact. Current latest source/test changes are not yet CI-validated; no ROG Phone 7 acceptance is claimed.


## 2026-12-18 manual provider-test quota guard

- [x] Disable real-provider smoke test for a provider with an active quota pause.
- [x] Require the existing explicit quota-recovery confirmation before another test request can be sent.
- [x] Recheck quota state after the confirmation dialog to prevent stale-dialog bypass.
- [x] Restore each provider's test button according to its own quota state after the request settles.
- [ ] Verify current-head focused CI after the quota guard source change.
- Evidence boundary: implementation/source review only; no live provider call or device acceptance.


## 2026-12-18 exact-head PR #138 validation result

- [x] Run [50282668119](https://github.com/bolo40130/ai/actions/runs/50282668119) passed on exact PR #138 HEAD `e05bd17a5b68aa243a32b791fb985f0d8d5a983c`.
- [x] Gradle 8.9 executed `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin` and `:app:testDebugUnitTest`; final result `BUILD SUCCESSFUL`.
- [x] Includes current failover eligibility, transient socket timeout and cloud provider test lifecycle/quota guard source and unit-test changes.
- [x] Artifact `17220053008` contains JVM XML test results only. No APK assembly, ARM64 native packaging or emulator instrumentation was run.
- [x] PR #138 remains Open / Draft / unmerged; branch head equals the validated SHA.
- [ ] Synchronize PR #139 to the accepted #138 base, serially reconcile MainActivity, then validate the exact updated PR #139 head.
- [ ] Emulator/runtime UI, screenshot/accessibility, native ARM64 and ROG Phone 7 acceptance remain open. No live Gemini/Groq requests were made.

**CI label correction required:** the upload step is still named `Publish installable debug APK and test APK`, but its configured path is only `app/build/test-results/testDebugUnitTest/*.xml`; do not infer an APK exists from the step name.


## 2026-12-18 transient HTTP failover compatibility

- [x] Preserved the existing 1.1.2 policy for HTTP 408 and 425 as transient service/request failures eligible for guarded Gemini-to-Groq failover.
- [x] Typed eligibility still rejects authentication, permission, ordinary client/model/request errors and TLS trust failures; quota/429, 5xx and transient socket/DNS/connectivity remain eligible.
- [x] Added HTTP 408 and 425 regression cases to `CloudTutorProviderClientTest`.
- [ ] Validate the new exact PR #138 HEAD with the focused JVM/Kotlin CI run.
- Evidence boundary: source/test update only until the new run completes; no live provider call, emulator, APK or device acceptance.


## 2026-12-18 latest failover-classifier CI run

- [x] Run [50288184503](https://github.com/bolo40130/ai/actions/runs/50288184503) for source/test HEAD `b7d9c0d7a4d6c2c2073d53ed80f072d0a183488f` ended `cancelled`; it is not a pass.
- [x] Later exact-head Run [50288632940](https://github.com/bolo40130/ai/actions/runs/50288632940) for `c0756cdb74b7398dd92f2cabb8979a6ef960dd92` completed successfully, validating JVM tests and both Android Kotlin source-set compilations including HTTP 408/425 regression coverage.
- [x] Paired Native workflow Run `50288183241` skipped both native preparation and APK packaging.
- Evidence boundary: the successful run is source-only; it did not build APKs or run emulator instrumentation.
