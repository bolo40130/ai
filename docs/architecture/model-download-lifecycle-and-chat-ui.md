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

