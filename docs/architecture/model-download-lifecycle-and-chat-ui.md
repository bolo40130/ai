# Model lifecycle repair and ChatGPT-inspired mobile UI

## Product direction

Use a conversation-first Android layout inspired by ChatGPT's information hierarchy, not a pixel copy.

- Chat is the default full-screen destination.
- A compact top app bar shows the app name and a clear model/runtime state.
- Messages use readable, restrained chat bubbles with comfortable spacing.
- The composer is anchored to the bottom, rounded, and multiline; the current native screen keeps send/stop beside the input and voice/read/streaming controls in a compact secondary row.
- Move model management, Italian learning, voice profiles, memory, diagnostics, and settings into a dedicated settings/tools destination. Do not put a wall of buttons above the conversation.
- Use a coherent light/dark palette, typography scale, 8dp spacing rhythm, rounded cards, clear disabled/loading/error states, and accessible touch targets.
- On small screens, avoid nested horizontal button rows and long status text. Prefer cards with one primary action and secondary details.

## Model lifecycle: one source of truth

Represent every asset with a persistent state:
NOT_INSTALLED -> QUEUED -> DOWNLOADING -> VERIFYING -> EXTRACTING -> INSTALLING -> READY
and terminal/recoverable states PAUSED, FAILED, CANCELLED.

The UI must observe state changes directly; it must not infer readiness from a file existing or require Activity recreation. Persist transfer IDs, byte counts, ETag/Last-Modified where available, and last error. Reconcile persisted state with DownloadManager and on-disk files at app start and onResume.

## Required download UX

Each model card displays:
- model name, purpose, size, storage location, online/offline capability;
- current phase in plain Chinese;
- determinate progress bar and percentage when total size is known;
- downloaded / total size, current speed, and ETA when measurable;
- pause/resume/cancel/retry actions appropriate to the transfer;
- verification/extraction/install progress separately from network progress;
- actionable errors (HTTP status, timeout, insufficient storage, checksum mismatch, permission, missing asset), without exposing stack traces.

A 100% network transfer is not installed. Only publish READY after checksum validation, extraction, atomic placement, runtime registration, and UI state publication have completed.

## Current status and remaining gaps

- MainActivity still builds much of the screen imperatively. The first UI pass now provides a compact Personal AI header, one chat/tools toggle, restrained message bubbles, a rounded multiline composer, and consistent button styling. A dedicated reusable model-card component, richer responsive layouts, and dark-mode palette support remain outstanding.
- DownloadManager task IDs for the chat model, speaker encoder, and both TTS assets are persisted and reconciled. The app displays percentage, transferred size, speed, and ETA for active transfers; the chat model has its own progress line.
- The chat-model progress poll now checks DownloadManager terminal states directly, so a missed completion broadcast still starts integrity verification and a failed transfer exits the polling loop. Null/missing query results and transient query exceptions receive bounded retries before persisted task reconciliation, rather than silently polling forever.
- Reconciliation for chat, speaker-encoder, and ZONOS3 transfers no longer treats a null DownloadManager cursor or transient query exception as proof that the task was deleted. Persisted task IDs remain available for the next resume/reconciliation; confirmed missing rows and terminal failures still follow their cleanup paths.
- Chat-model and speaker-encoder downloads now run a storage preflight before enqueueing. The estimate includes a 128 MiB safety reserve; insufficient space or an unavailable storage query stops the transfer early with a clear message. The capacity arithmetic is isolated in a pure helper with boundary and overflow unit tests.
- ZONOS3 files are verified separately from runtime readiness. Once both assets pass SHA-256 checks, runtime loading is queued through AppWorkGate. Readiness/loading state is shared across Activity recreation, and a persisted pending marker allows re-verification and auto-load recovery after process restart. Duplicate completion callbacks are guarded.
- Whisper's stale checksum-manifest pin was updated against the current upstream asset digest. HTTP 206 Content-Range is parsed and checked strictly; partial archives resume with Range when supported; the UI exposes transfer speed/ETA and distinct verification, extraction, publication, and installed-model phases.
- Whisper Activity configuration recreation does not cancel an active transfer. Explicit Activity finish can cancel it; process death can still interrupt the custom transfer, but the partial archive remains and the tools page offers resume/install on the next launch. A persistent WorkManager foreground transfer is not yet implemented.
- Interrupted Whisper publication now recovers or validates the previous model directory and discards incomplete staging data before retrying. A dedicated verified-directory publisher retains the previous model until the new directory passes its final integrity check; failed replacement restores the previous directory, while a failed first install removes the unverified candidate. Unit tests cover both rollback and successful publication. Model deletion also clears related task IDs and temporary files.
- ASR install progress and status are shared process-wide as a focused lifecycle bridge, not yet a unified persistent model-state repository. Downloaded, verified, installed, and runtime-ready remain separate states.

## Remaining implementation and verification work

1. Continue code review of the DownloadManager and custom Whisper transfer edge cases, especially process interruption, stale task IDs, low storage, and duplicate completion. The final-publication rollback path has now been hardened and covered by focused unit tests.
2. Consolidate the scattered model-specific state into a reusable model lifecycle repository so all model surfaces observe the same persistent state.
3. Replace remaining progress labels/buttons with reusable model cards and a download detail view, including pause/resume/cancel controls where the underlying transfer supports them.
4. Complete responsive layout, dark-mode palette, and accessibility review for the ChatGPT-inspired conversation surface.
5. Expand unit tests for HTTP 200/206, ignored Range, invalid Content-Range, truncated/oversized files, checksum mismatch, cancellation/resume, low storage, Activity recreation, duplicate completion broadcasts, and resource-gate contention.
6. Per the project owner's requested release sequence, keep GitHub Actions/workflow validation deferred until after the final merge. Before merge, complete code review and prepare targeted tests without dispatching workflows. After merge, build the APK and run unit/instrumentation checks, then request ROG Phone 7 device verification. Do not claim device-level stability without a real-device run.



## Real-device feedback: new 1.0 blockers (2026-12-05)

The owner tested the ARM64 voice Debug APK on the target phone and reported:
- typed messages cannot be sent;
- offline ASR model download does not complete;
- the chat model repeatedly becomes unavailable and needs to be loaded again;
- the UI is too bare and multiple functions are incomplete;
- the CEFR vocabulary catalog is too small.

These are release blockers. A successful CI build or emulator instrumentation run must not be described as real-device acceptance.

### Confirmed chat-model eviction cause

The previous residency policy evicted CHAT when starting ASR, and evicted CHAT again when loading cloned TTS. This was an intentional conservative memory policy, but it causes a visible reload cycle after dictation. The policy has now been changed so CHAT and Whisper ASR may remain resident together on the target 16 GB device; AppWorkGate continues to serialize inference, so this does not authorize simultaneous decoding. Cloned TTS and speaker-encoder extraction remain exclusive and may still evict other runtimes.

The updated policy and its unit tests are committed on the integration branch. This is a source-level change only; it has not yet been rebuilt or validated on the phone.

### Typed-send acceptance and recovery

- The composer must accept multiline input, remain visible when the keyboard opens, and send from both the send control and the keyboard action.
- A tap must never silently discard the draft.
- If the chat model is already downloaded and verified but unloaded, sending should queue the exact draft, load the model automatically, then send once. It must not require the user to navigate to Tools and manually reload.
- If the model is missing or fails integrity verification, retain the draft and show a direct recovery action.
- Add UI tests for empty input, rapid double taps, send while model loads, send while ASR is queued, Activity recreation, and failure recovery.

### Offline ASR download acceptance

The current installer uses a custom HTTP transfer, checksum-manifest verification, strict Range/Content-Range validation, staging extraction and rollback. The user-facing failure still needs device-level diagnosis. Capture and surface the exact phase and actionable cause (DNS/TLS/connect timeout/read timeout/HTTP status/Range mismatch/short response/checksum mismatch/low storage/extraction failure), while keeping tokens and private paths out of logs. Verify download and resume on the target network and in airplane mode after installation. A persistent foreground WorkManager transfer should be evaluated so process death or background restrictions do not leave the user with an opaque failed download.

### UI redesign scope

Replace the current flat collection of imperative controls with a coherent conversation-first screen:
- compact app header with clear local/cloud/model status;
- readable message bubbles and message actions;
- fixed, multiline composer with send/stop and a compact voice action;
- dedicated Tools destination with grouped cards for Chat model, Offline speech recognition, TTS, Italian learning, vocabulary, memory and settings;
- reusable model cards with phase, progress, size, speed, ETA, retry/resume and error details;
- accessible touch targets, responsive spacing, light/dark theme and keyboard-safe layout.

Do not add more buttons to the chat home screen to compensate for missing navigation structure.

### Vocabulary expansion target

Expand the starter 115-entry catalog into a curated target of approximately 1,600 high-frequency Italian words and useful expressions across A1–B2. Organize by CEFR level, category and frequency, with Italian headword/expression, Chinese meaning, part of speech, natural example and Chinese example translation. Deduplicate inflections and near-duplicates; preserve the distinction between a lemma and useful fixed expressions. Keep user-added entries, learning progress and mistake-book history intact during catalog upgrades. Do not claim the catalog is an exhaustive official frequency list.

### Revised order of work

1. Fix typed send and draft retention; add automatic chat-model reload when its verified file is present.
2. Diagnose and repair ASR download using exact on-device failure phase and network response; verify resumable transfer and install.
3. Keep CHAT + ASR resident together and validate memory/thermal behavior on ROG Phone 7; keep cloned TTS exclusive unless measurements justify otherwise.
4. Redesign the chat home and Tools/model-management surfaces.
5. Expand and validate the CEFR vocabulary catalog and mistake-book workflows.
6. Rebuild, run unit/instrumentation checks, then repeat real-device acceptance. Do not promote the Debug APK as a completed 1.0 release until these gates pass.

### Implementation progress after real-device report

- Runtime policy commit 09555e4: CHAT and ASR can coexist; TTS remains exclusive. Focused policy tests updated in 091c215.
- Typed composer commit 3d7f849: keyboard Send action is supported, and sending with a downloaded-but-unloaded chat model now preserves the draft, verifies/loads the model and resumes the send automatically. Follow-up callback fix 4ee100c also resumes when a load was already in progress.
- ASR transfer diagnostics commit 466c98e: checksum-manifest requests now explicitly check HTTP 200; archive failures include HTTP status and a short sanitized server response; requests ask for identity encoding; initial transfer progress is published immediately rather than waiting for the first 512 KiB update.
- Navigation/UI commits 092db7b, b91e467, 52b3264, 078e580: bottom navigation, keyboard resize handling, Tools introduction panel, consistent section cards, and nullable keyboard-event handling.
- Vocabulary commit 6545aa8: curated catalog expanded from 115 to 276 entries (A1 80, A2 66, B1 65, B2 65). Capacity raised from 500 to 2,000 learner/catalog cards; VocabularyCatalogTest count assertions updated in 5617aa0.
- These are source changes only. They have not yet been compiled or run on a physical device. The owner-requested final validation remains deferred until the consolidated implementation is ready.
- Additional UI work: navigation now stays at the bottom with explicit selected states; opening the keyboard uses resize behavior; the Tools page has a clear learning/model-center introduction and styled section cards. The vocabulary notebook now includes live bilingual search across Italian headwords and Chinese meanings (commits dc0c91a, f6fc26f, bbbbd6ca, 100a24f).
- The expanded catalog was statically checked for 276 entries, per-level counts (80/66/65/65), duplicate headwords, and generated ID collisions. Automated tests are updated but have not yet been executed.

### Visual refresh implementation (2026-12-05)

The first source-level visual refresh is now committed on the integration branch:
- Added a real top app identity header (Italiano / AI Italian learning partner / A1–B2) rather than relying on the bottom tab label as the app identity.
- Shifted the base surface to a soft botanical-neutral palette with muted green as the primary action color.
- Made send and explicit learning-start actions visually primary; destructive actions use a restrained warning treatment; ordinary actions use quiet outlined surfaces.
- Updated the runtime status surface and selected bottom-navigation state to match the new palette.
- Kept the existing real click handlers and feature wiring intact; this is a visual-system pass, not a claim that the underlying incomplete features are now complete.

This change is source-only and has not been compiled or viewed on the ROG Phone 7. Remaining UI work: redesign the chat empty state and message bubbles, turn each Tools group into a properly titled/illustrated model or learning card, add clear progress/empty/error states, and complete responsive/dark-theme/accessibility review. Do not mark the UI redesign complete until the full feature surfaces are implemented and visually checked on device.

### Functional learning-center pass (2026-12-06)

Implemented on the integration branch:
- Added a dedicated third bottom-navigation destination, **学习**, separate from **对话** and **工具**. The learning tab is not a static showcase: each tile invokes an existing real workflow (CEFR vocabulary notebook, due-review queue, mistake review, learning dashboard, or daily study plan).
- The learning tab reads the encrypted vocabulary store asynchronously and displays live totals: total cards, practiced cards, due reviews, and active mistakes. Re-entering the tab refreshes the counts.
- Corrected spaced-review semantics: fresh built-in CEFR catalog words are unlearned material for level practice and must not inflate the due-review queue. Personal cards remain due immediately; attempted catalog words enter the queue according to their actual schedule, including a failed answer's 10-minute retry.
- Applied the same due-review predicate to the notebook summary, level summaries, learning dashboard, and study-plan task generation so these screens no longer disagree about the number of due words.
- The dashboard's “open today's vocabulary review” action now opens the due-review queue rather than the whole catalog.
- Added unit coverage for fresh catalog cards, practiced cards reaching their due time, and the short retry after a mistake.

Commits in this pass include e51b084, 6b07850, 54a35f0, 4d6fb05, and follow-up navigation/runtime-comment fixes. These are source changes only. No Gradle test/build, APK rebuild, or ROG Phone 7 verification has been run in this pass. Do not mark the learning center or due-review behavior as device-verified until that validation is performed.


### Interactive usability follow-up (2026-12-06)

- Vocabulary search now has a working **清除** action, a live result count, explicit empty-query guidance, and a no-results explanation. Search results remain live-filtered against Italian headwords and Chinese meanings; selecting a result opens its real recall/detail workflow. This replaces a blank list state that gave no feedback.
- The streaming-voice toggle now persists its value in the existing voice preferences store and restores it on app startup. Previously the toggle only changed an in-memory flag and silently reset after process restart.
- These changes are committed as 781f651cbce851e005df668403928d7944de6264 and 3afe6c3ac7a6407a1b5a42ca5f98ff74fb720ae3.
- Static source review confirms the streaming flag is consumed by the streaming speech pipeline; persistence makes the visible setting survive app restarts.
- No build, automated tests, APK rebuild, or physical-device interaction test has been run for these two commits. They remain **implemented, not yet validated**.

### Offline ASR download root-cause repair and usable controls (2026-12-06)

- Root cause found: `CHECKSUM_MANIFEST_SHA256` was pinned to the old checksum.txt digest `6aba3c6c...`, while the upstream `asr-models` GitHub Release refreshed `checksum.txt` on 2026-12-05. GitHub Release asset metadata now reports `sha256:2b6f5ae42c26155cddb4d588da61b70140d93f4047470e2be5eab54b0eee8a1f` for that manifest. Since `install()` verifies the manifest before downloading the archive, this stale pin makes every install fail before the 116,204,861-byte archive transfer begins.
- Confirmed the upstream Whisper archive still exists and its published size is 116,204,861 bytes; sherpa-onnx documentation continues to point to this exact asset.
- An interim source fix updated the embedded digest to the then-current upstream value. That temporary pin was subsequently superseded by the dynamic GitHub release-metadata lookup documented below; the current code no longer contains a permanent checksum-manifest digest. Archive SHA-256 verification remains mandatory; no checksum bypass was introduced.
- Reworked the offline-ASR area into a distinct rounded task card with live status text, language mode, install/resume action, and a cancel action. The cancel action invokes `OfflineAsrModelManager.cancel()` to disconnect the active HTTP connection; partial archive bytes remain available for a later verified resume.
- The cancel control is hidden again after successful installation, failure, or cancellation. The existing installation path still performs archive checksum verification, safe extraction, file hashing, and verified directory publication.
- Source changes committed: 977100ae6d0dc8d2024c5a932252acc59851ff9b (manifest digest), 4f4c880d2b950db227c48718a47dfd4192bce0ac (ASR task card and cancel action), a198781b65008a953069df32d3aaeff62e8b659a (reset cancel UI state).
- Validation status: upstream GitHub release metadata confirms the current manifest asset digest and archive asset size. No APK rebuild, unit/instrumentation test, actual manifest download-and-hash from the Android runtime, or ROG Phone 7 retry has yet been performed. Therefore the stale-pin cause is identified and corrected in source, but successful on-device model installation is not yet verified.

## Dynamic upstream checksum-manifest verification (2026-12-06)

The previous implementation pinned the SHA-256 of the mutable `asr-models` release asset `checksum.txt` inside the APK. Upstream refreshed that asset on 2026-12-05, so a newly downloaded manifest no longer matched the old embedded digest and installation stopped before downloading the model archive.

The installer now obtains the SHA-256 digest for the exact `checksum.txt` asset from GitHub's HTTPS release metadata endpoint (`/repos/k2-fsa/sherpa-onnx/releases/tags/asr-models`). It requires exactly one asset with a valid `sha256:` digest, then downloads `checksum.txt` and compares its actual bytes against that digest before parsing the model archive checksum. The archive is still independently checked against the manifest before extraction. If GitHub metadata is unavailable, ambiguous, malformed, or does not match the downloaded manifest, installation fails closed; it never skips integrity verification.

The release metadata was checked during this change: the current `checksum.txt` asset reports SHA-256 `2b6f5ae42c26155cddb4d588da61b70140d93f4047470e2be5eab54b0eee8a1f`, size 69,635 bytes, updated 2026-12-05. A unit test covers exact-asset selection, malformed/missing digest rejection, and duplicate asset rejection.

This removes the permanent stale-hash failure mode. It does not yet constitute a successful device download: build/test execution and a real 116,204,861-byte archive download plus checksum verification remain required before declaring the download path validated.


### Download resilience follow-up (2026-12-06)

- Added a bounded two-attempt refresh for the checksum manifest: each attempt fetches fresh GitHub release metadata and then fetches the manifest; a digest mismatch triggers one complete metadata+manifest retry. The installer still fails closed after the second mismatch. Both requests ask intermediaries not to reuse cached responses.
- Wired the existing overflow-safe `ModelDownloadStoragePolicy` into ASR install preflight. The required capacity is the remaining archive bytes plus the extraction safety margin, and the check runs before network transfer.
- Existing partial downloads remain resumable only when the server returns a valid HTTP 206 response with the exact requested Content-Range; if the server ignores Range and returns HTTP 200, the installer restarts from byte zero rather than appending. The final archive length and SHA-256 remain mandatory.
- Existing extraction writes only the three required regular files, rejects duplicate names, bounds each extracted file, checks copied lengths, and publishes only after verification. The existing tests cover content-range parsing, rollback, cancellation, and model file completeness.
- Source-only follow-up commits: e0ea068abad43d89cdaf6b4695eceef692892200 (manifest race retry and storage policy integration), 29fcebefd5ee7789bc6efc20aa7703d708bb3b4b (verification comment).
- Validation remains pending: no Gradle build, unit/instrumentation suite, live full-archive transfer, or physical-device install has been run in this pass.

- Follow-up source audit caught and removed one stale UI diagnostics reference to the deleted `CHECKSUM_MANIFEST_SHA256` constant in `MainActivity.kt`; the model inventory now labels the checksum as dynamically retrieved rather than displaying a fake/truncated digest. This is a source-level compile blocker avoided before the next build (commit 1555289b0d0c9e2f1a443357342adfcd30a58a97).
- The low-storage failure message now reports both currently available space and the required capacity, rounded up to MB, so the user can tell how much storage to free (commit 137d005929740f26481ccefa3608b9d068f644b5).



### ASR transfer feedback and failure recovery follow-up (2026-12-06)

- Added a real horizontal progress indicator to the offline Whisper task card. It switches between indeterminate preparation/verification/extraction states and a determinate download percentage, and is hidden after success, failure, or cancellation.
- The progress indicator is restored when the Activity refresh loop observes an installation that is still running; the transfer callback continues to publish the live byte percentage, speed, and ETA.
- Added user-facing failure classification for DNS resolution, TLS handshake, connect/read timeout, connection refusal, low storage, GitHub API rate limiting, and common HTTP status failures. The formatter avoids exposing raw hostnames and local filesystem paths, while preserving integrity-failure details such as SHA-256 mismatch.
- Added focused formatter tests for DNS privacy, TLS/timeouts/connectivity, GitHub rate limiting/HTTP 5xx, and checksum failure detail.
- Source commits: 45062f3 (progress bar), ae75032 (failure formatter), 53d2114 (formatter tests), 1d5c4b6 (wire actionable errors into ASR status), and 73bd938 (restore progress indicator during Activity refresh).
- This remains source-level implementation only. No Gradle compilation, unit-test execution, emulator validation, full model download, or ROG Phone 7 verification has been performed yet.



### Chat draft resume and cancellation correction (2026-12-06)

- Fixed the first-install path in the chat composer: when the user sends before the local chat model exists, the draft is now explicitly marked for automatic resume after DownloadManager completion, SHA-256 verification, and successful native model load. Previously the draft remained visible but the resume flag was only set when a model file already existed and needed verification.
- Fixed the matching cancellation path: pressing Stop while a chat draft is waiting for the model now clears the queued draft and resume flag, so a user-cancelled message cannot unexpectedly send after a later model load.
- Source commits: 922a6e7 (resume after first model download) and 7d9190f (cancel pending model-load send).
- Validation remains pending: no Gradle build, unit-test execution, emulator interaction, or physical-device chat test has been run for these changes.

## Chat recovery after native inference errors (2026-12-06)

- A terminal LiteRT-LM inference error previously cleared the generating flags and surfaced the error while retaining the same Conversation instance. A native failure can leave that conversation unusable, causing subsequent turns to fail until the user reloads the model.
- The error path now queues recovery on the serialized model worker. It closes the failed conversation and creates a fresh chat conversation from the current Engine before reporting the original inference error and permitting another turn.
- Recovery is serialized with Activity teardown through the existing generation lifecycle lock. If teardown wins, recovery does not allocate another conversation. If recovery itself fails, the engine is marked not-ready so the UI must reload rather than reuse an uncertain session; an out-of-memory failure releases the runtime.
- This is a source-level recovery improvement only. Build, unit/instrumentation tests, emulator checks, and ROG Phone 7 repeated-turn / fault-injection validation remain pending.

## Chat composer preserves subsequent drafts (2026-12-06)

- While the first message waits for model download, verification, or loading, a second Send action previously re-entered the send path and could consume the queued first message again instead of clearly explaining the wait.
- The composer now keeps the later draft untouched and reports that the first message is still queued. Once the model is ready, the queued message resumes first; the later draft remains in the input for the next turn.
- Source change only; automated and device validation remain pending.


## Simple device status and one-tap model co-residency probe (2026-12-06)

- Replaced the raw PSS/native-heap diagnostic dialog with a plain-language device status panel: Android available-memory headroom, thermal state, and actual chat/Whisper/TTS residency flags.
- Added a one-tap, guarded co-residency probe. It requires the chat model and verified Whisper model to be installed/loaded, obtains the process-wide model-load lease, then initializes Whisper beside the resident chat model if needed.
- The optional three-runtime probe only runs when both TTS assets are present and verified, Android reports at least 6 GB available memory, and thermal status is NONE/LIGHT. It temporarily initializes the native TTS runtime beside chat + Whisper, samples memory/thermal headroom, and unloads the test TTS runtime even after a failed native initialization attempt.
- The probe leaves a successfully initialized Whisper runtime resident for normal dictation. It does not silently change the app's runtime residency policy; results are recommendations only.
- The report explicitly distinguishes a successful load/co-residency probe from the separate 30-minute stability and sustained-performance acceptance gate. Android available-memory and thermal signals are advisory and cannot guarantee the OS will not reclaim memory.
- Added unit coverage for plain-language memory/thermal labels, TTS safety thresholds, and recommendation gating.
- Not yet build/test/device-validated. The three-runtime native load probe can still fail due to native allocator/device-specific constraints; thresholds are intentionally conservative.
## Device performance UI redesign and compile repair (2026-12-06)

- Replaced the plain diagnostic text block with a compact card-based device status screen: memory pressure and available RAM, Android thermal status, chat/Whisper/TTS residency, and a separate performance recommendation panel.
- Kept process PSS behind an optional advanced-information disclosure so ordinary use does not require interpreting low-level memory numbers.
- Refresh reads a new live ActivityManager.MemoryInfo, thermal status, process PSS and runtime residency snapshot; values are not demo data.
- The one-tap test remains an explicit user action. The screen does not automatically load or unload models when opened.
- Fixed the malformed nested try/catch/finally in the performance test worker that had closed the Activity class scope early, and converted Debug.getPss() to the Int expected by the snapshot data class.
- This is a source/UI implementation only until the new Android and native CI runs pass. No ROG Phone 7 device validation or 30-minute endurance test is claimed.

## Model performance test persistence and progress (2026-12-06)

- The device performance page now restores the latest completed model-coexistence report from a dedicated local SharedPreferences file after the Activity/process is recreated.
- A completed or interrupted test records its report and completion timestamp locally. When available, the record also stores the ASR and TTS pass flags plus the memory, PSS, thermal, and low-memory snapshot used for the recommendation.
- The page displays the last-test time and whether the report is persisted locally. A failed preference commit is surfaced instead of silently claiming the result was saved.
- The report now records real Whisper and ZONOS3 initialization/load durations when those runtimes are newly loaded, plus before/after app PSS and system-available-memory deltas. Already-resident models are explicitly labeled as already resident rather than assigned a fabricated load time. Missing timing/snapshot fields are cleared on interrupted runs so a previous test's metrics cannot leak into a newer report.
- The three-runtime check now treats an unavailable thermal reading as unsafe instead of interpreting the unknown value as a cool device.
- The one-tap test now reports the Whisper initialization/check phase, the chat+ASR residency result, and whether the TTS stage is being attempted or safely skipped. These are progress updates from the actual test path, not simulated percentages.
- The Whisper stage now performs one real encode/decode inference using a deterministic two-second synthetic non-speech PCM signal generated in memory. The signal is validated by the VAD splitter, passed to the actual Whisper runtime, then zeroed; the transcript is discarded. This measures inference completion/time, not recognition accuracy. A unit test verifies bounded finite PCM and VAD eligibility.
- Added a user-visible cancel action. Cancellation is checked between Whisper segments and before/after native decode; if native decode is already executing, the request waits for that call to return before releasing the model. Cancelling also prevents the optional TTS load stage from starting; if cancellation arrives during native TTS initialization, the runtime is unloaded in the existing finally path.
- TTS is still only load/co-residency-tested. Generating speech would require a valid user voice embedding, which this device diagnostic deliberately does not fabricate or read from private voice samples.
- Before starting the ASR probe, the app checks live available RAM, Android low-memory status, and thermal state; it refuses to add the Whisper inference load when memory is below 2.5 GB, Android reports low memory, or the device is in a severe thermal state. This admission policy is unit-tested.
- The one-tap test now also runs one real local Whisper encode/decode call against a deterministic two-second synthetic non-speech PCM signal. The signal is generated in memory, checked by the VAD range splitter, passed to the installed Whisper runtime, and zeroed afterward; the transcript is discarded and is not saved, played, or uploaded. This measures inference completion and elapsed time, not recognition accuracy or conversational quality. If inference fails, the ASR stage is not recommended as passed and the TTS stage is skipped; an out-of-memory failure also closes the recognizer.
- The three-runtime stage still measures TTS runtime initialization/co-residency rather than synthesizing speech: native TTS generation requires a valid user voice embedding, and this diagnostic does not fabricate one or use the user's private voice samples. The test does not establish 30-minute stability. No ROG Phone 7 device validation has been performed.
- Validation remains pending: the Android Debug workflow failed while Maven Central returned HTTP 429 for the `jsr305` POM; the native ARM64 workflow completed successfully. The source changes have not yet passed a complete Android build/unit-test run.

- Added a unit test ensuring the synthetic ASR probe remains bounded, finite, and accepted by the speech chunker. CI validation is pending for this latest source change.

- The report wording distinguishes Whisper inference from TTS load-only validation and labels a user-cancelled ASR stage separately from an inference failure.


## Cross-screen visual refresh (2026-12-06)

- Applied a consistent botanical-green visual system across the app shell, selected bottom navigation state, conversation surface, message bubbles, composer, learning dashboard, vocabulary notebook, vocabulary quiz, device-health screen, and model inventory.
- The conversation remains fully functional: send/stop, offline ASR, TTS, streaming voice preference, copy, and read-aloud callbacks are retained; only backgrounds, borders, typography, and color hierarchy were adjusted.
- Replaced the model inventory's plain text selection list with scrollable status cards. Each card retains the existing verified file state, size, source revision/checksum metadata, and the same cancel/delete confirmation actions.
- Restyled the vocabulary quiz with density-aware spacing, a real progress indicator, answer field, and feedback panel. Answer grading, review scheduling, and mistake-book persistence are unchanged.
- These are native Android view changes, not static screenshots or mockups. They still require a fresh Android build, instrumentation test pass, and ROG Phone 7 visual inspection before being called complete.
- The last validation build on commit 9622df9 completed Android compile/unit tests successfully, but its emulator instrumentation job and native ARM64 job were cancelled after subsequent source pushes. The visual refresh commits after that run have not yet been built or tested; no release APK is claimed.

## Vocabulary expansion: separate high-frequency words and sentence patterns (2026-12-07)

- Added 160 curated Italian sentence-pattern cards (40 each for A1, A2, B1 and B2) and 300 additional high-frequency single words in total across the expansion batches. The current catalog contains 576 words and 160 sentence patterns (736 entries total). This batch adds 40 words (10 per CEFR level) and 20 sentence patterns (5 per level), covering city services, housing, employment communication and formal administrative language. Every new entry has a Chinese meaning and an Italian example; sentence-pattern cards have a complete target sentence rather than an unanswerable placeholder.
- The latest expansion adds practical personal belongings, household and daily-life language, postal services, identity documents, rental deposits, employment contracts, payroll reimbursements, and formal administrative/legal terminology. The current CEFR totals are A1 180, A2 166, B1 165 and B2 165.
- Sentence patterns use stable `phrase_<level>_<slug>` catalog IDs and the `高频句型` card type marker. Existing single-word IDs and learner review records are unchanged.
- The vocabulary notebook now shows separate word and sentence-pattern counts per CEFR level. Level detail exposes separate practice, random-practice and browse actions for each content type.
- Search, spaced repetition, mistake tracking and local persistence continue to use the same `VocabularyCard` lifecycle, so sentence patterns are reviewable rather than display-only.
- Search-result taps on sentence patterns now launch the Chinese-to-Italian full-sentence quiz directly; single-word search results retain the existing recall-and-grade flow.
- Catalog unit tests now assert 736 total entries (576 single-word/fixed-expression cards plus 160 sentence patterns), CEFR totals A1 195 / A2 181 / B1 180 / B2 180, unique IDs and normalized Italian headwords, complete meanings/examples, and 40 sentence patterns per CEFR level.

- Sentence-pattern quiz answers use the existing typed-answer grading and spaced-repetition path. Final sentence punctuation is optional when grading (case/spacing and Italian accents remain meaningful); tests cover punctuation tolerance and phrase-card review scheduling.
- This change has not yet been run through Android compilation/unit tests or emulator/device verification. Do not treat source commits as validated runtime behavior.


### Vocabulary merge and chat-session recovery test seams (2026-12-07)
- Extracted `VocabularyCatalogMerge.additions` and wired `LocalMemoryStore.ensureVocabularyCatalog` through it. The store appends only unseen catalog IDs, leaves existing learner records untouched, ignores non-catalog input, de-duplicates incoming IDs, and respects remaining capacity.
- Added four `VocabularyCatalogMergeTest` cases for preserving repetitions/lapses/due date/mistake streak, ignoring non-catalog entries and duplicate IDs, respecting remaining capacity, and safely doing nothing when the store is full.
- Extracted `ConversationRecovery.replaceIfCurrent` and wired both chat cancellation recovery and native inference-error recovery through it. The lifecycle lock remains owned by `LocalModelEngine`; the helper enforces that teardown or a stale conversation cannot trigger a replacement, and that the old session is closed before a new one is published.
- Added four `ConversationRecoveryTest` cases for close/create/publish ordering, teardown rejection, stale-session rejection, and failed replacement not being published.
- These are new source-level test seams and test cases only. They have not been compiled or executed; they do not prove native LiteRT-LM recovery on the ROG Phone 7.