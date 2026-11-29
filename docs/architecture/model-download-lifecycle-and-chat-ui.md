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

## Bugs and risks found in current implementation

- MainActivity builds the whole screen imperatively with basic TextViews and Buttons. The chat and tools split exists, but the chat surface is not a modern conversation-first composer experience.
- Main model DownloadManager progress currently writes raw byte counts into one status TextView; speaker/TTS assets do not share a consistent progress presentation.
- TTS transfer completion verifies files, but completion of the second asset does not reliably mean the runtime has been loaded. The user must see separate downloaded, verified, and runtime-ready states.
- Offline Whisper uses a custom HTTP download/extract path. It reports coarse progress only during archive transfer and extraction; checksum-manifest retrieval, verification, staging, publication, and errors are not represented as a unified lifecycle.
- Activity configuration recreation now leaves an in-flight Whisper transfer running on its original single-thread executor; progress text is shared process-wide and refreshed by the new Activity. Explicit Activity finish cancels the transfer, while process death can still interrupt it; the `.part` archive is retained and a later retry resumes with HTTP Range when supported. A persistent WorkManager foreground transfer is not yet implemented. The tools page detects the retained archive and labels the action as a resume/install operation.
- ASR installation progress and completion/error text are now shared process-wide so a recreated Activity can display the latest phase and detect completion without requiring the user to exit and reopen the app. This is a focused lifecycle bridge, not yet a full unified model-state repository.
- Native TTS readiness/loading state is now process-wide. Verified ZONOS3 assets persist an auto-load-pending marker; after Activity recreation or process restart, the app re-verifies the files and resumes loading when device resources become available. Duplicate completion callbacks are guarded against starting multiple native loads.
- Whisper progress now includes transfer speed and ETA (B/s, KB/s, or MB/s); chat, speaker-encoder, and both TTS DownloadManager transfers show percentage, transferred size, speed, and ETA in the app. A reusable model-card UI and consistent pause/cancel controls are still outstanding.

## Implementation and verification order

1. Reproduce each failure from a clean install and from a partially downloaded state; capture HTTP response, exception, file sizes, checksums, and device storage.
2. Fix Whisper download source/redirect/range handling and checksum-manifest access. Verify expected archive size and pinned digest against the current upstream release before changing either constant. Keep extraction restricted to the three required regular files and publish atomically.
3. Build a single lifecycle/state repository for chat, Whisper ASR, speaker encoder, and both TTS assets. Persist/reconcile state across Activity recreation and process restart.
4. Trigger automatic post-download verification and installation. ZONOS3 now starts runtime loading after both assets verify, and both TTS runtime loading and ASR installation queue behind AppWorkGate instead of immediately failing when resources are busy. Runtime readiness remains distinct from downloaded-file readiness.
5. Replace the existing single-line progress labels with reusable model cards and a download detail view.
6. The first UI pass now uses a compact Personal AI header, one tools/chat toggle, a clean message surface, rounded multiline composer, and shared rounded button styling; language mode is moved into Tools. A fuller visual pass is still needed for responsive model cards, download details, and dark-mode palette support.
7. Add tests for HTTP 200/206, ignored Range, invalid Content-Range, truncated/oversized files, checksum mismatch, cancellation/resume, low storage, Activity recreation, duplicate completion broadcasts, and resource-gate contention.
8. Per the project owner's requested release sequence, keep GitHub Actions/workflow validation deferred until after the final merge. Before merge, complete code review and add/prepare targeted tests without dispatching workflows. After merge, build the APK and run unit/instrumentation checks, then request ROG Phone 7 device verification. Do not claim device-level stability without a real-device run.
