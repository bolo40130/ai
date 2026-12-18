# Development rules — AI Italian learning app

Applies across the integration and feature branches. Version-specific scope and acceptance gates live in the active version plan. The deliverable remains the integrated ARM64 native-voice Debug APK; a standard non-voice APK is not a substitute.

## 1. Work in small, verifiable batches

- Split work by independent module and acceptance gate. Keep each batch small enough to review and test without waiting for unrelated modules.
- Before editing, inspect the current branch head, relevant implementation, tests, workflow triggers and acceptance documents. Do not rely on an old conversation summary as proof of repository state.
- Keep a concise record of changed files, exact commit SHA, tests actually run, test reports and remaining device-only checks.
- Never mark a feature passed because its UI exists, its code compiles, or a mock returns a value. Distinguish implemented, source-reviewed, unit-tested, CI-built, emulator-tested and physical-device-accepted states.

## 2. Parallelize preparation and independent checks

- Run independent source review, test-gap analysis, documentation review and native toolchain preparation in parallel when they do not write the same files or contend for the same resource.
- The ARM64 native workflow's `prepare-native` job may run alongside the standard Android workflow. It checks out pinned ZONOS3/GGML sources, cross-compiles the pinned Rust text normalizer for `aarch64-linux-android`, caches Cargo/native inputs and uploads a short-lived prepared-input artifact.
- APK validation is deferred until a coherent integration checkpoint: finish the planned functional changes, matching UI work and source review first; do not start a build for every commit or isolated visual refinement. Standard and ARM64 native workflows are reserved for explicit `workflow_dispatch`, a merged PR to `main` carrying the `release-ready` label, or the one-time controlled integration checkpoint described below. Ordinary application-source pushes and PR updates must not trigger APK builds.
- **User-confirmed 2026-12-18 delivery order for AI Italian 1.1.2:** complete Stage 1/2, integrate PR #138 then PR #139, record the exact integration SHA, and stop to ask the user. Do not build, package, sign or publish an APK at the integration checkpoint. After the user's explicit go-ahead, create `perf/ai-response-latency-model-feasibility` from that exact integration commit and complete the performance feasibility/optimization phase before final APK packaging. A benchmark APK/device-install build requires separate explicit authorization; final APK packaging requires another explicit go-ahead. This version-specific order overrides any generic build-at-integration wording elsewhere.
- If the GitHub connector cannot invoke `workflow_dispatch`, a deliberate workflow-configuration-only commit may serve as the one-time integration checkpoint: allow `push` only on `integration/v1.1-final` and only when workflow/CI gate files themselves change. Do not include application source paths in this push filter; ordinary feature commits remain build-free. The standard and native gates then run from the exact same integration commit.
- The standard and native workflows are separate gates. Run native preparation and ARM64 packaging only at the agreed checkpoint; do not add a dependency on an unrelated standard workflow run. Keep Gradle packaging concurrency non-cancelling so a queued validation is not silently discarded.
- Pin the Android Gradle Plugin `ndkVersion` to the same exact NDK release used by the ARM64 Rust text-normalizer cross-compile; do not allow CMake to silently select a runner-preinstalled NDK. Reuse the prepared native artifact within the same workflow run. Cache the ARM64 text-normalizer archive with the pinned upstream revision, Cargo.lock hash, NDK version and exact Rust compiler version. Store and verify a build fingerprint plus archive-member checks; when the fingerprint matches, skip `cargo rustc` entirely. Recompile only on a fingerprint mismatch or missing/invalid archive. Do not use a broad restore prefix for compiled native outputs. Apply the pinned `metal-conv1d-implicit.patch` to the packaged GGML submodule before upload, verify its public declaration and CPU implementation, and remove the unapplied GPU-only patch files from the Android CPU-only package so configure does not depend on copied Git metadata.
- At the final validation checkpoint, run the full JVM unit suite once in the standard workflow. A manual `workflow_dispatch` runs the full API 34 instrumentation suite; an approved `release-ready` PR merge runs the focused instrumentation regressions covering visible settings controls, settings legacy-token migration, vocabulary rescheduling and lesson-stage prerequisites. The native APK job packages the native-enabled variant only and must not repeat the JVM suite.
- Keep the focused module-validation workflow manual-only. Run it after a coherent module batch when the full standard gate is not already covering the same tests; do not launch duplicate overlapping suites.
- Do not create artificial source changes merely to trigger CI. If manual dispatch is unavailable, report the limitation and leave the gate pending rather than weakening trigger policy or claiming a pass.

## 2.2 Parallel UI implementation and visual acceptance

- Develop the visual layer in parallel with feature implementation whenever the work can be separated by screen/component ownership. Do not postpone all visual refinement until after functional work is declared complete.
- Apply the shared design tokens to actual screens and controls; adding tokens or replacing color literals alone is not a completed UI task.
- Review each changed screen as a whole: hierarchy, spacing, typography, card density, touch targets, navigation state, dialogs, loading/empty/error states and consistency with adjacent screens.
- Prefer a coherent, calm, modern visual language with concise labels and clear icon affordances. Avoid unnecessary explanatory text, oversized decorative imagery and inconsistent default Android button styling.
- Keep visual changes functional: preserve accessibility labels, enabled/disabled states, focus behavior, click handlers, persistence and responsive scrolling. Never trade working interactions for a static mockup.
- Batch visual refinements by screen family and validate the affected interaction paths after the batch. Record which screens were actually updated and which still need visual review; do not claim app-wide visual completion from a token migration or a single screenshot.

## 2.1 Incremental test reuse and change-impact validation

- Treat a test result as reusable only when its recorded source commit, relevant input files, dependency/lockfile state, toolchain and test configuration are unchanged.
- Record reusable evidence by commit SHA, workflow run, job/test name, relevant input fingerprint, result and timestamp. Never infer a pass from a prior branch or a different commit.
- Skip already-passed test suites when their complete impact set is unchanged. Do not rerun the full JVM suite for a documentation-only or isolated CI-script change; do rerun it when production Kotlin/Java code, resources, dependencies, Gradle configuration or test code affecting that suite changes.
- After a CI-script or workflow-only change, rerun the affected validation gate and APK packaging/integrity checks; reuse unrelated unit-test evidence only when the built application inputs are byte-for-byte unchanged.
- After native build-script, CMake, JNI, native source, NDK, pinned upstream revision or native artifact changes, rerun native configuration/compilation and ARM64 ELF/package verification. Reuse native preparation only if its pinned source, Rust lockfile, compiler/NDK and preparation scripts are unchanged.
- Always rerun failed checks after a fix. Run the smallest affected checks first, then the required downstream integration gates. Keep final release acceptance as a complete, fresh gate.
- Parallelize independent read-only inspections and tests. Serialize Gradle packaging jobs through the shared non-cancelling concurrency group; do not run competing Gradle builds concurrently.

## 2.3 Cloud tutor transport regression tests

- Keep the production tutor HTTP transport injectable only through an internal app-module constructor seam. Its default must remain the normal HTTPS URL connection; do not expose a production setting that can replace TLS transport.
- Test the client with an in-memory `HttpURLConnection` fake. Never send unit-test prompts, credentials, or image bytes to the real proxy or an external provider.
- Cover text JSON and multimodal image JSON, JPEG Base64 payload integrity, installation-bound authorization headers, no-store behavior and disabled redirects.
- Cover SSE chunk assembly, completion markers, malformed/non-SSE content types, provider error events, empty responses, and the localized 401/403/413/429/5xx paths.
- Cover cancellation while the response stream is blocked: disconnect must unblock the reader, emit the cancellation callback once, and settle the request once. Also test invalid image metadata/size and request/stream limits.
- When closing a client whose queued tasks own terminal callbacks, cancel active and superseded handles, then drain the executor with orderly `shutdown()`; do not use `shutdownNow()` unless every returned queued task is explicitly settled. Check cancellation at the beginning of each task so drained cancelled requests do not resolve credentials or open connections. Add a regression test for close during an active connection factory with another request queued.
- Keep endpoint HTTPS validation and production URL construction unchanged when adding test seams. A fake transport test validates client serialization and response handling; it does not prove external proxy availability, TLS configuration, or live provider behavior.
- Run the focused transport tests first after client changes, then the full JVM unit suite at the next authorized integration gate. Report source review, tests executed, CI packaging and physical-device acceptance as separate states.

## 3. TTS/PCM verification rules

- The Italian probe must call the real JNI method `NativeVoiceEngine.nativeGenerateSpeech` with the decrypted Italian 192-float speaker embedding and language code `it`. A system-TTS fallback, mock PCM, model-load success or APK build is not proof of native TTS generation.
- Validate the returned float32 PCM for non-empty samples, finite values, normalized amplitude within [-1, 1], non-silence and a positive duration at the expected 44.1 kHz sample rate. The native bridge must reject non-finite decoder output rather than silently replacing it with zero. Clear temporary embeddings and generated PCM in `finally` blocks.
- Keep PCM validation in a pure Kotlin helper with unit tests for valid audio, empty output, silence, NaN, infinity, out-of-range amplitudes, invalid sample rate and invalid duration. These tests validate the acceptance logic, not the native model itself.
- Native TTS acceptance has separate gates: (a) unit tests for PCM validation, (b) native ARM64 compilation and APK packaging/ELF checks, (c) real Italian profile decryption and JNI inference on the phone, (d) actual audible playback and cancellation/lifecycle checks on the ROG Phone 7. Do not collapse these into one green status.
- The on-device performance probe must play its validated Italian PCM through AudioTrack on the background worker and wait until the playback head reaches the target frame before marking generation/playback successful. Cancellation must pause/flush playback and clear the PCM buffer. Playback-head completion is not acoustic proof that the phone speaker is audible; retain a separate real-device listening check.
- AudioTrack playback is successful only after the playback head reaches the queued PCM target. If the track stops or resets before the target in the same stream epoch, fail the playback probe; user cancellation via an epoch change is not a playback failure. Cover early-stop, completed-playback and cancellation cases with pure policy unit tests.
- A successful CI native build proves that the JNI library was compiled and packaged. It does not prove that the library loads, the model fits in memory, the Italian voice is intelligible/similar, or playback succeeds on the device.

## 4. CI order and evidence

- Start the standard Android workflow only at a functional/UI integration checkpoint or for an approved `release-ready` merge. It runs the complete JVM suite, standard APK integrity checks and the instrumentation scope selected by the trigger.
- Start the native voice workflow at the same checkpoint to prepare and package the ARM64 native-enabled APK. Verify its pinned upstream inputs, native library architecture, APK integrity and checksum independently; do not infer native acceptance from the standard APK gate.
- Confirm the native artifact is named `personal-ai-native-tts-debug-apk`; record the exact source SHA-256, APK SHA-256 and artifact run ID.
- Inspect job summaries and test reports, not just the overall workflow badge. Retry failed jobs only after identifying whether the failure is transient or source-related.
- Keep the ROG Phone 7 test as a separate acceptance gate: install, native library load, model asset verification, Italian PCM generation, audible playback, stop/cancel, lifecycle, RAM and thermal behavior.

## 5. Safe change and delivery policy

- Do not overwrite or force-push unrelated work. Fetch current file/blob SHAs before updates and write sequentially when changing the same path.
- Keep upstream model revisions, checksums, ABI filters and toolchain versions pinned. Never weaken validation to make a build green.
- Do not bundle large model weights in the APK. Keep voice reference and embedding data encrypted at rest and wipe temporary plaintext/buffers.
- Debug APKs are test artifacts, not production-signed releases. Do not call a build a phone acceptance pass or a production release.


## 6. 1.1.1 local AI routing and provider security

- The active cloud/local topology is one on-device router, Gemini primary, Groq backup and local Qwen3-0.6B offline fallback. No legacy proxy provider is part of the active product architecture.
- Tutor screens call only the provider-neutral local router; provider-specific clients must remain behind adapters.
- Cloud use is opt-in. Never initiate potentially billable requests before explicit user enablement.
- Store BYOK secrets using Android Keystore-backed authenticated encryption. Never log, export, back up, hardcode or expose secrets in UI status text.
- Distinguish saved credentials, credential validation, successful live inference and provider availability. A base URL/session check is not a successful model inference test.
- Bound fallback to Gemini → Groq → local Qwen. Cancellation is terminal; do not retry quota errors immediately; do not silently concatenate partial streams from different providers.
- Never claim exact provider quota remaining without an authoritative usage endpoint. Provider-reported token usage and app-local diagnostics must be labelled separately.
- A managed endpoint is not available until it is actually deployed and its security, privacy, cost and runtime behavior are verified. Do not expose a fake toggle or placeholder connection status.
- Do not send long-term memory, voice samples, speaker embeddings, local backups or the full vocabulary database to cloud providers by default.

## 7. 1.1.1 visual design and screen acceptance

- Use docs/UI_DESIGN_SYSTEM_V1_1_1.md as the shared visual contract. The previously approved soft rounded-card AI settings concept is the reference for the full app, not just the provider settings screen.
- Apply shared tokens and reusable components to actual screens; token-only changes do not count as visual completion.
- Review screen families in batches: chat, learning home, curriculum/lesson, vocabulary/review, camera/OCR, voice/model management, AI settings and general settings.
- For each changed screen, inspect normal/loading/empty/error/disabled states and exercise its main interactions. Preserve working click handlers, persistence, keyboard/focus behavior and accessibility.
- Keep the chat composer above the IME; use the approved blue centered send action and compact line-icon copy/read actions.
- Keep touch targets at least 44dp (prefer 48dp for primary actions), provide content descriptions for icon-only controls, and check font scaling/scrolling on the target device.
- Record actual screenshots and tested paths. A static mockup, a successful compile or a shared token migration is not visual acceptance.


## 8. Provider-specific privacy and billing consent

- Treat Gemini and Groq as independent consent boundaries. A router failover is still a new provider disclosure and must not run without that provider's explicit enablement.
- Gemini Free-tier prompts may be used to improve Google products; disclose this and obtain separate consent before sending. Paid-tier prompts are not used for product improvement according to current provider pricing terms, but require a separate billing acknowledgement.
- Groq inference is not retained by default, but reliability/abuse monitoring may temporarily retain customer inputs/outputs for up to 30 days unless Zero Data Retention is enabled. Disclose this before first use.
- Never describe Groq as unconditionally free. Keep Free and Developer tier distinctions visible and never automatically upgrade an account or initiate paid use.
- Keep provider model IDs centralized and verify the selected model with a live inference test. Recheck official endpoints, authentication and deprecation status before a release.


## 9. 1.1.1 confirmed pale-blue visual direction

- The user selected the previously shown chat-screen visual concept and explicitly rejected the former green palette.
- App-wide brand palette is pale/light blue with white rounded surfaces and blue-grey typography. Green must not remain as the brand accent, selected navigation, hero gradient or primary action; semantic success/warning/error colors remain semantic.
- The chat screen is the visual reference for the entire app. Apply the same design language to learning home, lessons, vocabulary/review, OCR, voice/model management and settings.
- AppDesignSystem.kt is the single source for shared palette tokens. Do not reintroduce the old green palette in individual screens or hardcoded color literals.
- UI work must update actual screens and preserve functionality; a token-only update is an intermediate step, not completion.


## 10. 用户确认的 UI 与成本执行补充（2026-12-13）

- 全应用必须以此前展示并获用户认可的聊天页面示意图为整体美术标准：浅蓝/淡蓝底色、白色圆角卡片、柔和蓝灰文字、蓝色主操作、简洁线性图标、轻量边框/阴影和充足留白。不能仅替换颜色而保留生硬、拥挤的旧布局。
- 聊天页作为视觉基准，其他屏幕按功能迁移同一设计语言；逐页验证真实控件、状态和交互，不以 mockup 或 token 更新宣称完成。
- 本项目按个人本地应用定位，采用免费优先策略。Gemini 免费额度优先；额度耗尽后暂停该服务请求，不立即重试，等待刷新或在用户已单独启用并同意 Groq 的前提下切换备用。
- Groq 达到限额后也暂停，等待额度刷新；不得自动升级付费层、不得静默产生费用。云端均不可用时可回退本地 Qwen。
- 不得伪造剩余额度或刷新时间；仅展示供应商权威返回的数据，其他情况只显示“额度受限/等待恢复/备用服务未启用”等状态。

## 11. Integration regression policy — reuse evidence, test changed boundaries

The purpose of final regression is to detect integration defects, not to repeat every module test.

- A module test that passed remains reusable when its implementation, callers/contracts, dependencies, build inputs, test configuration and runtime assumptions have not changed. Record the exact commit/run and affected-input scope; do not rerun it merely because another unrelated module changed.
- During development, keep proportionate module-level checks: source review and focused unit tests for the changed behavior. Fix discovered defects immediately. Do not defer obvious defects to the final integration stage.
- At integration, run a change-impact review across module boundaries: changed APIs/contracts, dependency injection, lifecycle/cancellation, threading, persistence, permissions, model/resource ownership, network/provider routing and navigation/state restoration. Test the boundaries actually touched.
- The final integration regression is a compact, risk-based pass over cross-module user journeys and changed code paths. It is not a second full manual test of every unchanged feature.
- Required final CI gates are determined by changed inputs:
  - Production Kotlin/Java, Android resources, Gradle/dependency configuration or relevant tests: run the applicable JVM suite and standard Debug packaging at the authorized integration checkpoint.
  - JNI, C/C++, CMake, native packaging, ABI, NDK or pinned native inputs: run the native ARM64 build plus ELF/APK integrity checks.
  - Workflow-only changes: run the affected workflow/integrity gate; reuse unrelated application test evidence only when application inputs are unchanged.
  - Documentation-only changes: no application build or test is required.
  - UI-only changes: review the changed screen family and its interactions; run JVM/build checks only when the changed source/resources or build inputs require them. Do not rerun native packaging for a UI-only change.
- Run the full JVM suite once at the planned coherent integration checkpoint, not after every small commit. Run instrumentation only at the defined manual/release gate or when a changed behavior requires it. Do not launch overlapping suites that cover the same tests.
- A final integration gate is required even when all module tests passed, because integration can introduce regressions. Keep it bounded to one coherent checkpoint and the affected cross-module paths; do not turn it into an unlimited full retest.
- After a fix, rerun the smallest failed/affected checks and required downstream gates. Reuse every unaffected passing result with traceable evidence.
- Never describe a reused result as a fresh test on the latest commit. State the tested commit, what changed afterward and why the evidence remains applicable.
- Physical-device checks remain separate. CI and emulator success do not establish ROG Phone 7 acceptance.

## 12. Project-goal review and development handbook maintenance

- DEVELOPMENT_RULES.md is the canonical, durable handbook for workflow, quality, security, UI, test reuse and delivery rules. When a user confirms a new project-wide rule, update this file in the active development branch in the same work batch; do not leave the decision only in chat history.
- Keep the product scope, phase plan, UI design system, architecture documents and final audit checklist aligned with this handbook. If a rule changes, update the relevant companion document as well; avoid contradictory duplicate instructions.
- At each coherent milestone, and periodically during long development sessions, perform a short goal review against the active version development plan and its final audit checklist (for 1.1.1, V1_1_1_DEVELOPMENT_PLAN.md / FINAL_AUDIT_CHECKLIST.md; for 1.1.2, V1_1_2_DEVELOPMENT_PLAN.md / V1_1_2_FINAL_AUDIT_CHECKLIST.md): current phase, completed acceptance evidence, remaining blockers, out-of-scope requests and next smallest deliverable batch.
- **Recurring handbook checkpoint (user-requested):** before each new bounded work batch, reread the relevant handbook section(s), current phase plan and applicable audit gates. During long sessions, repeat this check at module/task boundaries and at least every 3–5 implementation commits. Before integration or any proposed scope/architecture change, perform a full handbook/plan/audit reconciliation. If work starts drifting from the frozen goal or a rule is unclear, pause implementation and realign first; do not rely on chat memory alone.
- Goal reviews are status checks, not permission to expand scope. Do not add new features merely because a review finds unfinished work; prioritize the frozen 1.1.1 scope and delivery gates.
- Maintain a concise execution record with date, branch, exact HEAD SHA, changed files, checks run/reused, outcomes, artifact identifiers and unresolved device-only acceptance. Separate verified facts from estimates and planned work.
- Before continuing after a branch/window/context change, inspect the live repository branch, HEAD, PR and workflow state, then reconcile them with the handbook. A chat summary is navigation context, not repository evidence.
- Keep the user informed at meaningful milestones: what is actually complete, what is being worked on, what remains, and whether an APK is genuinely available. Avoid repetitive progress narration and do not claim a deliverable before its artifact and source SHA are verified.
- Preserve the frozen 1.1.1 scope: Gemini primary, independently consented Groq backup, local Qwen fallback; approved pale-blue UI; existing learning/OCR/ASR/TTS functions; privacy, cost and credential protections; integrated ARM64 native-voice Debug APK and explicit device acceptance. Any proposed scope change must be called out before implementation.


## 13. Version 1.1.2 — speaker extraction reliability and local chat performance

- Keep 1.1.2 as a bounded follow-up branch stacked on the current 1.1.1 development baseline. Do not mix its optimizations into the 1.1.1 release candidate or bypass the 1.1.1 integration dependency.
- Speaker extraction review must cover the entire path: source import and encryption, MediaCodec decode/downmix, VAD/energy selection, 16-kHz mono PCM16 WAV, pinned model download and SHA-256, native encoder load/extract/free, 192-float validation, atomic encrypted persistence, crash cleanup, resource leases and Activity lifecycle.
- Never display synthetic percentages for work that has no measurable progress callback. Use truthful named stages and indeterminate progress for synchronous native work unless a real native progress callback is implemented and tested.
- Heavy speaker preparation must obey foreground/lifecycle policy before starting new model eviction or native model loading. If a non-interruptible JNI inference has already started, define its completion/cleanup behavior explicitly; never abandon an exclusive lease or plaintext temporary file.
- Every native encoder load path, including false returns, Java exceptions, OOM and linkage failures, must have a reviewed cleanup path. Verify whether upstream model initialization can leave partial native state before calling native free on a failed initialization.
- Keep audio and embedding data local and encrypted. Test profile/kind AAD isolation, tampering, atomic replacement, 192 finite float validation, temporary-file cleanup and failure preservation. Never log raw audio or embeddings.
- Local chat uses LiteRT-LM with Qwen3-0.6B. Do not apply llama.cpp-only tuning flags or assume another runtime's benchmark results transfer. Verify the exact installed LiteRT-LM API and exact model artifact before changing backend/thread/speculative-decoding settings.
- Speaker-profile integrity must bind each 192-float embedding to the exact prepared-reference generation. All TTS entry points must use the shared generation check/load helper; no path may trust file existence alone. Use inactive encrypted slots and an atomic generation pointer so failed preparation preserves the last valid profile.
- Keystore decryption must use an existing key and fail closed if the alias is missing. Do not silently create a replacement key while encrypted assets exist. Serialize key creation across vault instances and keep instrumentation tests on a dedicated test alias.
- Import/delete invalidation must be recoverable after process death. A pending invalidation marker blocks TTS until all old profile assets are safely removed.
- Local Qwen3 direct-answer mode may disable hidden reasoning only as an explicit measured profile change; preserve output budget and user-visible teaching instructions. Report character throughput as characters/second, never tokens/second. Measure cloud SSE first-chunk and end-to-end latency separately from local inference-only latency.
- Establish a repeatable ROG Phone 7 baseline before tuning: fixed prompts, cold-load vs warm-turn separation, repeated runs, backend, first-chunk latency, total latency, output throughput, prompt/context size, PSS and thermal state.
- Compare CPU thread counts and GPU/CPU paths only through supported LiteRT-LM configuration. Enable MTP/speculative decoding only if the exact Qwen artifact supports it; preserve answer correctness and Italian-learning quality.
- Adopt only repeatable measured optimizations. Do not lower response length or truncate context solely to make a benchmark faster. Record negative experiments and retain the safest baseline when gains are inconclusive.
- Update V1_1_2_DEVELOPMENT_PLAN.md and V1_1_2_FINAL_AUDIT_CHECKLIST.md at each completed work-package checkpoint, including exact commits and evidence. Device acceptance remains separate from source review and CI.


## 12. User-facing repeatable acceptance tests (1.1.2 onward)

- Provide a simple in-app "体验测试" entry that can run fixed, versioned test templates without requiring the user to invent prompts or understand engineering metrics. The screen must be a real implemented workflow, not a mockup or static sample.
- Separate automated/device-measurable checks from subjective user review. The app may report measured latency, success/failure, backend, model-load time, memory/thermal readings and playback state only when actually collected. Never show illustrative/sample values as live measurements.
- Keep a stable prompt set with IDs and revisions. Initial AI template: T01 Chinese-to-Italian translation; T02 Italian grammar explanation; T03 error correction; T04 three-turn context follow-up; T05 local offline answer. Keep exact prompts and evaluation criteria identical across compared builds.
- Run at least five warm repetitions per prompt class for performance comparisons; measure cold model load separately. Use the same device, model artifact, backend, network condition, prompt, output budget and comparable battery/thermal/background conditions. Report median and range, not a single lucky run.
- For cloud providers, separately report first streamed chunk and end-to-end response. For local inference, separately report cold load, warm first chunk and total generation. Never compare unlike metrics as if equivalent.
- Include a short user-facing quality rubric: correct meaning, grammar explanation understandable in Chinese, natural Italian examples, correction actually fixes the error, and context retained across turns. Offer simple "更好 / 差不多 / 更差" feedback with optional note; subjective feedback must remain distinct from automated pass/fail.
- A/B comparison must display plain-language conclusion: faster / similar / slower; teaching quality better / similar / worse; stability pass / issue. Explain which test cases support the conclusion and show missing/failed cases rather than hiding them.
- Keep regression templates versioned. If a prompt or scoring rubric changes, create a new template revision and do not compare it directly with old results without rerunning the old revision.
- Provide one-tap quick test and a separate full test. Quick test is a smoke check, not a statistically valid performance benchmark. Full test performs the repeated runs and reports its longer expected duration before starting.
- Preserve privacy: do not upload recordings, speaker embeddings, private learning history or full vocabulary data as part of these tests. Use fixed synthetic prompts unless the user explicitly starts a feature-specific local test.
- A user-facing green/pass status requires the relevant checks actually ran. If a check cannot run on the device, label it "未测试/需要真机验证", not passed.

## 13. Flat, crisp surface and edge treatment (user-approved refinement)

- Retain the approved pale-blue canvas, white rounded cards, blue-grey typography and blue primary actions, but refine the surfaces to look crisp rather than hazy.
- Default content cards should use a clean white fill, a thin cool-blue border (about 1dp; tokenized), and zero or near-zero elevation. Do not apply broad grey/white shadows, glow, blurred outlines or stacked tonal overlays around ordinary cards.
- Reserve a restrained shadow/elevation only for genuinely floating elements (menus, dialogs, bottom sheets, transient overlays), and keep it neutral and subtle. Do not use shadows to separate every card.
- Inspect and remove unintended Material tonal elevation/surface tint, default component elevation, duplicated borders and parent/child background contrast that create a white-grey halo at card edges.
- Keep corner radii consistent and edges sharply defined; use spacing and a subtle border, not shadow, to separate adjacent surfaces.
- Validate both light and dark themes if supported, at normal and enlarged font scale. Compare actual screenshots on the target ROG Phone 7; do not judge only from design tokens or preview mocks.
- This is a refinement of the approved visual direction, not a change to the pale-blue brand palette. Apply to actual screens in batches while preserving all interactions.


## 14. Version 1.1.2 unified test architecture (user-approved)

- Keep one global **AI Performance & System Experience Center** as the full-system test entry and shared test-history view.
- Provide three modes: (a) manually started full-system test across all applicable modules; (b) manually started individual module tests; (c) automatic lightweight model-activation smoke tests after relevant model install, update or reload events.
- Full-system tests cover applicable AI/provider, local model, ASR, TTS, speaker-cloning, OCR, data/storage and stability checks. Show scope and estimated duration before start. Report per-case outcomes; skipped or unavailable checks remain **Not tested**, never passed.
- Individual feature pages may offer contextual test shortcuts, but all shortcuts must invoke the same shared orchestration and result store. Do not duplicate test engines or create separate incompatible histories.
- Automatic model-activation checks verify artifact identity/integrity, runtime initialization, a minimal real model-specific inference/operation and output validity. They are smoke checks, not full performance benchmarks; do not trigger the full test suite after every model lifecycle event.
- The Voice Center remains a functional category for ASR, TTS, speaker profiles and voice runtime status. It may show latest results and link to shared tests, but must not duplicate the global test center or history.
- Preserve progress, elapsed time, cancellation and recoverable state across navigation. A running test must not be silently cancelled because its screen is closed.
- Use explicit outcomes: Passed, Failed, Not tested, Skipped/not applicable, Needs physical-device check and Cancelled. Distinguish automated, emulator and physical-device evidence.
- Reuse evidence only when the complete relevant input/runtime scope is unchanged, and always retain the original commit, model artifact and timestamp. Never relabel stale evidence as a fresh pass.
- Keep privacy and provider-consent rules: synthetic prompts by default; no default upload of audio, speaker embeddings, private learning history or full vocabulary data; no billable cloud test without explicit enablement and consent.
- Full design and acceptance criteria: docs/TEST_ARCHITECTURE_V1_1_2.md.


## 15. 1.1.2 scope freeze and implementation discipline

- The approved 1.1.2 scope is frozen in `docs/AI_ITALIAN_1_1_2_SCOPE_FREEZE.md`. Treat it as the authoritative feature and acceptance boundary for this release.
- Do not add new product features to 1.1.2 without explicit user approval. Defects, security fixes, compatibility fixes and work required to meet an already-approved acceptance criterion remain in scope. New ideas go to the 1.1.3 backlog.
- Tool Center uses a two-column adaptive grid of category cards. Category pages use concise vertical lists; individual feature pages own their actual controls and workflows.
- Manual full-system and individual-module test launch controls live only in the unified Performance & Test Center. Feature pages show live health/status and the latest relevant result, but do not add duplicate manual test-launch controls or independent test histories.
- Contextual automatic checks are part of the feature lifecycle (for example, profile usability verification after cloning and a model activation smoke test after model install/update/reload). They use the shared test/result infrastructure and are not additional test centers.
- Implement light, dark and follow-system appearance modes as real persisted themes. Validate the main screen families in all applicable themes; do not treat a color inversion as dark-theme implementation.
- Complete feature implementation, source review and focused tests before the controlled integration build. Do not claim completion from documentation, UI presence or CI compilation alone.


## 16. Mandatory 1.1.2 project-handbook execution contract

- Before starting any 1.1.2 task, read `V1_1_2_DEVELOPMENT_PLAN.md` section **1.1.2 Project Handbook — authoritative delivery contract**, this development handbook, the relevant scope/UI/test specification and the corresponding final-audit checklist items.
- The project handbook is the release objective and completion contract. The scope-freeze document is the product boundary. The UI direction and test architecture are specialist acceptance contracts. The checklist is the evidence ledger. Do not rely on conversation summaries or memory instead of the current repository documents.
- Every code/documentation change must map to a frozen 1.1.2 work package and checklist item. If no frozen criterion justifies it, defer it to 1.1.3 unless it is a defect, security, compatibility or required acceptance fix.
- Do not declare a work package complete because source code exists, a page opens, controls are visible, a static scan passes or an APK compiles. Record source review, focused tests, CI build, emulator checks and physical-device checks as separate evidence levels.
- The only final 1.1.2 APK deliverable is the integrated ARM64 native-enabled build from the coherent integration source commit. Intermediate artifacts may be offered for early testing but must be labelled intermediate and must not be called the completed 1.1.2 release.
- The final delivery report must include exact source SHA, standard and native workflow/job results, artifact URL, APK SHA-256, package/version/ABI verification, test evidence, untested/device-only items and known limitations.
- Keep the 1.1.1 dependency intact. Do not start 1.1.3 feature implementation before the 1.1.2 candidate has been delivered and the user's ROG Phone 7 feedback has been assessed.
- Use parallel work only when ownership and resources are independent. Shared-file edits and Gradle packaging are serialized; avoid redundant builds and artificial commits solely to trigger CI.


## 17. Project continuity and chat handoff (mandatory)

- Durable project state lives in repository files and live CI/artifact evidence, not in chat history. Chat summaries are navigation aids, never proof of code, tests, builds or APK delivery.
- Follow `PROJECT_CONTINUITY_PROTOCOL.md`; maintain `PROJECT_HANDOFF.md` at every coherent milestone and before a planned interruption/window transition.
- Before resuming, read this handbook, the active version plan, frozen scope, specialist test/UI documents, continuity protocol, handoff and final checklist; verify live branch/HEAD/PR/CI and reconcile discrepancies before editing.
- Report source, tests, build, APK artifact and physical-device acceptance as five independent evidence levels.
- The assistant cannot guarantee automatic creation of a new chat or a fixed-threshold capacity warning. Do not claim either happened; keep the handoff current so a user-opened chat can resume safely.
- Parallelize only non-overlapping tasks; serialize shared-file edits, Gradle packaging and shared device/emulator tests.

## 18. Periodic handbook reflection and parallel-work governance (mandatory; 2026-12-15)

- At every coherent milestone, and after roughly 3–5 bounded implementation tasks (whichever comes first), pause for a short retrospective against this handbook, the 1.1.2 Project Handbook, frozen scope, work-package acceptance criteria and final-audit checklist. Do not interrupt every small edit with a retrospective.
- Record the review date, source HEAD, what is working, drift/inefficiency found, decisions, handbook changes and remaining risks in `PROJECT_HANDOFF.md`; update the checklist when evidence or acceptance status changes. If no change is needed, record that conclusion rather than manufacturing a policy edit.
- Review specifically: scope creep; task ownership and branch isolation; shared-file contention; duplicated or excessive tests/builds; stale CI evidence; unverified claims; integration/release gates; privacy and user-approved constraints.
- Parallel work is real only when independent workstreams are actually assigned to isolated branches/files or independent review tasks with explicit ownership, deliverables and integration points. A list of proposed tracks, or multiple historical branches in the repository, is not evidence of active parallel development.
- Before creating parallel implementation branches, identify shared hotspots (especially `MainActivity.kt`, Gradle configuration, shared stores and test orchestration). Prefer bounded tasks that do not edit the same files. Shared-file edits, Gradle packaging and shared emulator/device sessions remain serialized.
- Keep one integration branch/PR as the release source of truth. Merge completed work only after checking base/head ancestry, conflict risk, scope mapping and focused evidence. Do not merge stale or unrelated branches merely to increase apparent parallelism.
- When parallel ownership cannot be made safe, use a small sequential queue and state that plainly. Do not claim multiple agents or concurrent builds are running unless tool evidence proves it.
- Superseding retrospective (2026-12-15): PR #139 remains the sole integration/release line. Three active Draft workstreams now exist with isolated ownership and separate CI: Voice PR #141 (`VoiceTemporaryFileCleanupTest.kt` plus owned voice cleanup review), AI routing PR #142 (`CloudAiRouterPolicyTest.kt`), and Test Center PR #143 (`TestCenterOrchestratorTest.kt` and its owned orchestrator). They do not edit `MainActivity.kt` or each other's files. Runs `49527470428`, `49527526786`, `49527536431`, and `49527538850` passed bounded JVM tests and instrumentation-source compilation. A follow-up Test Center cancellation/startup-exception race fix is at `a379500`; Run `49529207323` must pass before that fix is considered validated. The earlier conclusion that no active parallel implementation existed is historical and superseded by this entry. Keep branches Draft and unmerged until focused review, ancestry checks and integration evidence are complete.


## 19. Delivery-gate retrospective — 2026-12-15 (superseding update)

- Reviewed integration HEAD `77ef0fbf7aab78a34645408851e08dcde6c5a900`, PR #139, specialist PRs #141–#143, workflow triggers and current Actions evidence.
- The earlier Test Center follow-up at `a379500` is no longer pending: focused CI Run `49529207323` passed. The latest integration focused run on `63bc588` also passed as Run `49530008965`.
- Standard Debug APK Run `49529997428` passed metadata, ZIP integrity, APK v2 signature, AndroidX instrumentation-runner packaging and SHA-256 checks. Native ARM64 Run `49529997440` passed ZONOS3 ARM64 Rust preparation, native-enabled APK build, AArch64 ELF, required JNI exports, packaged dependency scan (no `libomp.so`), APK metadata, ZIP integrity, v2 signature and SHA-256 checks.
- Standard and native artifacts are exact to application-source checkpoint `63bc5889cacf9683e08df66b47c864d4732cf061`; the later `77ef0fb` commit changes workflow gating only, not application code.
- The Android workflow now accepts an explicit `[run-emulator]` commit marker on the 1.1.2 integration branch. Such a push runs the focused instrumentation scope; ordinary pushes remain emulator-free and manual dispatch remains full-suite. The triggering commit also used `[skip-native]` to avoid rebuilding an already verified native APK.
- At this review, standard artifact rebuild Run `49531487764` and focused source validation Run `49531501276` were still in progress. The dependent emulator job has not yet executed; do not claim emulator instrumentation success until its job result is available.
- Branch ancestry check: integration branch `feat/v1.1.2-speaker-perf` is four commits ahead of specialist PR fork base `792e91f`; those four integration commits touch workflows/documentation only, not the specialist-owned files. No specialist PR is merged; #139 and #141–#143 remain Draft.
- Decision: keep one integration source of truth, do not merge specialists yet, avoid further build-trigger commits, and wait for the explicitly requested emulator gate. ROG Phone 7, visual/TalkBack acceptance and subjective voice A/B remain physical/manual gates.


## 20. No-wait parallel development and recurring handbook retrospectives — 2026-12-15

- A blocked acceptance gate must not idle the entire project. Keep the blocked gate running/monitored, and continue independent, scope-approved work in parallel (for example: isolated regression tests, source audits, UI/accessibility review, documentation/evidence preparation, and non-conflicting module fixes).
- Before starting a parallel task, name its owner/workstream, exact file ownership, dependency, expected output and focused verification. Prefer read-only reviews or isolated test/module files. Do not let parallel workers edit the same files or trigger competing Gradle packaging/native builds.
- Parallel work is not permission to expand 1.1.2. The frozen scope and acceptance gaps remain authoritative. Defects, security/privacy issues, compatibility fixes and work required to satisfy an existing 1.1.2 acceptance criterion may proceed; new product capabilities, curriculum expansion, provider additions and unrelated redesign go to the 1.1.3 backlog for separate approval.
- Maintain at least two active lanes whenever useful: (A) integration/CI/emulator/device acceptance and (B) independent implementation, regression hardening, UI review or evidence preparation. A lane may pause only when its own dependency genuinely blocks it; it must not block unrelated lanes.
- Recheck the live branch/PR/workflow state before each write. Record exact base/head SHAs, changed-file ownership and CI evidence. Do not merge stale specialist branches solely because GitHub reports mergeable; update/reconcile their ancestry, review overlap, then run focused checks before integration.
- **Handbook retrospective cadence:** after every 3–5 bounded development tasks, at each major milestone, and whenever a blocker, repeated failure, scope drift or workflow inefficiency appears, review this handbook, the 1.1.2 frozen-scope document, project handoff and final audit checklist. Do not wait for the cadence if a deviation is already visible.
- Each retrospective must explicitly answer: (1) Are we still solving the approved 1.1.2 goal? (2) What is blocked and why? (3) Which independent work can proceed now? (4) Are file ownership and parallel branches safe? (5) Are tests proportionate and evidence-backed? (6) What belongs in 1.1.3 rather than this release? (7) What exact next actions prevent waiting and drift?
- Record the retrospective date, branch/commit checkpoint, decisions, changed priorities and next bounded actions in `PROJECT_HANDOFF.md`; update this handbook only when a reusable rule changes. Keep the frozen scope authoritative rather than silently editing it to legitimize scope growth.
- Every status report must distinguish implemented, source-reviewed, unit-tested, CI-built, emulator-tested and physical-device-accepted. “Waiting for CI” is not a project-wide status when independent work remains available.


## 21. Emulator failure diagnosis before repair and rerun — user-confirmed

- When any emulator/instrumentation gate fails, do not immediately patch the first failing assertion or start another expensive emulator run. First complete a bounded failure review.
- Inspect the entire failed job log and instrumentation report, including every passed, failed, skipped or unexecuted case. Download and inspect all failure artifacts: logcat, Activity/Window state, package/service state, device/ADB state, instrumentation output and emulator diagnostics.
- Inspect the exact application source, test source, workflow and test script at the failed run's commit SHA. Do not diagnose against a later branch head without reconciling the diff.
- Build a timeline for the failing interaction: user/test action, launch request, Activity create/start/resume, window/display completion, assertion deadline, cleanup and any crash/ANR. Distinguish a real production behavior failure from a test observer/timeout defect and from emulator/CI infrastructure or load.
- Review emulator health and resource symptoms when relevant: ADB disconnect/retry, boot duration, media scans, skipped frames, slow frame rendering, main-thread stalls, ANRs, memory pressure and service failures. Record concrete log evidence; do not infer a production defect from an overloaded emulator.
- Identify all failure points and their dependencies before choosing the repair. Preserve meaningful product assertions. Do not delete, weaken or bypass an assertion merely to obtain a green run; change the test only when its observation/expectation is demonstrably wrong.
- Make one root-cause-driven corrective batch, run the smallest affected source/unit/compile checks first, then schedule the costly emulator gate once the fix is ready. Avoid repeating a full emulator suite for unrelated or documentation-only changes when existing evidence remains reusable.
- Record the original failure, root cause, evidence, exact fix, tests rerun and remaining uncertainty in `PROJECT_HANDOFF.md`. A focused CI pass is not an emulator pass; a successful emulator run must retain its exact source SHA and per-test result.


## 22. User-requested functional closeout before one final acceptance pass — 2026-12-15

- The user requested that software-side functional completion and closeout happen first, with their manual ROG Phone 7 testing consolidated into one final acceptance pass. Do not repeatedly ask the user to install intermediate APKs or perform fragmented manual tests during ordinary implementation batches.
- Prioritize real in-scope behavior, control wiring, failure/retry/cancellation/recovery paths, persistence, lifecycle/resource ownership, privacy and the unified test architecture before requesting the final user test.
- Continue proportionate source review, focused JVM/unit tests and necessary CI validation during development. This rule does not prohibit engineering checks; it avoids repeated user-led device sessions and redundant expensive emulator/build runs.
- Keep genuinely device-only checks explicitly open and prepare one consolidated acceptance checklist for the final candidate APK: microphone/ASR in Chinese and Italian, cloned voice playback/listening, speaker-profile import/extract/save/reload, interruption/recovery, model behavior, latency/memory/thermal measurements, CFG A/B listening, UI themes/interactions and accessibility.
- Do not silently convert device-only checks into automated passes or remove them from the release gate. Once the software-side scope is closed and the candidate APK is built from the final source SHA, give the user one coherent test package and one consolidated test sequence.
- Continue to follow the frozen WP-A–WP-G boundary. New features remain in 1.1.3; defects and work required by existing 1.1.2 acceptance criteria remain in scope.

## 23. User-confirmed Test Center diagnostics and post-integration performance work — 2026-12-16

- The unified Test Center is the only manual test-launch area and shared-history owner. Make its entry easy to find and label it clearly as **性能与测试中心**.
- Users inspect the latest run and per-case evidence in-app. Show only the concise diagnostic details needed to locate a failure: run time, summary counts, case ID, module, status, evidence type, duration, model/backend when available, and failure/skip/cancellation reason.
- Do not implement portable TXT/JSON export, a document picker, share sheet or a separate report-generation workflow. The user explicitly prefers concise in-app diagnostics and does not need an exportable report.
- Include only measurements actually collected. Unknown metrics remain absent or labelled 未采集; never fabricate zero values or present sample values as live measurements.
- Never expose prompts, model responses, chat history, recordings, PCM, speaker embeddings, API credentials or private learning data in diagnostics. Cloud execution remains gated by explicit provider selection and consent.
- A PCM-validity or playback-head check is not proof of natural sound or voice similarity. Automated, emulator and physical-device evidence remain distinct.
- Keep 1.1.2 bounded: finish the frozen functional scope and the concise in-app Test Center diagnostics. Do not start model replacement, new speech providers or deep performance tuning in this release.
- After 1.1.2 has passed its integration and acceptance gates, create a separate performance branch from the exact stable integration commit. That branch is dedicated to AI answer responsiveness and model feasibility; it must not destabilize the integrated release.
- The post-integration performance work must first establish reproducible baselines, then compare local/cloud/hybrid model candidates and runtime optimizations using fixed prompts, cold/warm runs, first-chunk and end-to-end latency, output throughput, memory/PSS, thermal state, quality and cost. Use the ROG Phone 7 for device-specific conclusions.
- Preserve ZONOS3, original imported reference audio and encrypted speaker assets until a replacement is proven. Keep voice similarity, pronunciation/prosody, first-audio latency, total generation time, long-text continuity, memory and thermal behavior as separate acceptance dimensions.
- No model, speaker-encoder or provider replacement is pre-approved. Select candidates from measured feasibility, privacy, cost, device resource use and output quality; do not make a replacement decision from vendor claims alone.
