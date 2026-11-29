# Model lifecycle repair and ChatGPT-inspired mobile UI

## Product direction

Use a conversation-first Android layout inspired by ChatGPT's information hierarchy, not a pixel copy.

- Chat is the default full-screen destination.
- A compact top app bar shows the app name and a clear model/runtime state.
- Messages use readable, restrained chat bubbles with comfortable spacing.
- The composer is anchored to the bottom, rounded, multiline, and contains attachment/voice/send affordances.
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
- Activity destruction cancels the Whisper transfer. Partial archive retention is useful, but cancellation and resume need an explicit persisted state and a clear user-visible explanation.
- ASR installed-state validation and UI state are currently separate. On completion, update a shared observable model state and refresh all relevant surfaces immediately.
- Model manager currently has no unified card-level progress view, no speed/ETA, and no consistent retry/resume affordance.

## Implementation and verification order

1. Reproduce each failure from a clean install and from a partially downloaded state; capture HTTP response, exception, file sizes, checksums, and device storage.
2. Fix Whisper download source/redirect/range handling and checksum-manifest access. Verify expected archive size and pinned digest against the current upstream release before changing either constant. Keep extraction restricted to the three required regular files and publish atomically.
3. Build a single lifecycle/state repository for chat, Whisper ASR, speaker encoder, and both TTS assets. Persist/reconcile state across Activity recreation and process restart.
4. Trigger automatic post-download verification and installation. Runtime loading remains a separate step, with resource-gate waiting shown explicitly; never label a model loaded merely because it is downloaded.
5. Replace the existing single-line progress labels with reusable model cards and a download detail view.
6. Rebuild the main screen as a conversation-first layout with a bottom composer and move secondary capabilities into a clean tools/settings area.
7. Add tests for HTTP 200/206, ignored Range, invalid Content-Range, truncated/oversized files, checksum mismatch, cancellation/resume, low storage, Activity recreation, duplicate completion broadcasts, and resource-gate contention.
8. Build the APK and run unit/instrumentation checks before asking for device verification. Do not claim device-level stability without a real-device run.
