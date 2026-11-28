# Resource scheduler v1 — design

**Status:** implemented on `stage-32-resource-scheduler`; pending Android build/CI and physical-device acceptance.
**Target:** Android app on ROG Phone 7 / Snapdragon 8 Gen 2.

## Problem

The previous `AppWorkGate` was a process-wide exclusive lease. It prevented simultaneous heavyweight work, but every competing request failed immediately. UI callers had to retry manually, and repeated polling could create noisy retries without guaranteeing fair admission.

## Goals

- Preserve single-owner execution for heavyweight local inference and native voice pipelines.
- Queue interactive requests rather than silently dropping them.
- Prefer user-facing work over maintenance work.
- Bound memory held by queued callbacks and prevent requests from waiting forever.
- Make cancellation, Activity destruction, callback failure and duplicate lease release safe.
- Keep existing fast-fail admission for short maintenance actions.

## Non-goals

- Do not run LLM, Whisper ASR and ZONOS3 native synthesis concurrently.
- Do not preempt an active native inference or recording operation.
- Do not promise parallel CPU/GPU execution or a particular latency on the phone.
- Do not treat this queue as a process-persistent job store. Pending work belongs to the current Activity and is cancelled when that Activity is destroyed.

## Scheduling policy

One lease may be active process-wide. Pending requests are sorted by descending priority and FIFO sequence within the same priority:

1. `MODEL_LOAD` — 105 (prerequisite when the local chat model is not ready)
2. `CHAT` — 100
3. `OFFLINE_ASR` — 90
4. `MANUAL_TTS` — 80
5. `EXCLUSIVE` maintenance work — 10

The pending queue is capped at 16. A queued request expires after 120 seconds by default. Callers receive `onRejected` for queue overflow or timeout. A caller may cancel a request while it is still pending. Once granted, the request handle no longer owns cancellation; the returned lease owns the resource until closed.

`tryAcquire` remains a non-queuing fast path and cannot jump ahead of existing waiters. It is used by maintenance actions that should fail fast rather than retain stale UI work.

## Lifecycle and failure handling

- Lease release is token-checked and idempotent.
- The next waiter is selected and its lease reserved while holding the scheduler lock; callbacks run outside the lock.
- A cancelled waiter is removed and its timeout task is cancelled.
- Timeout and queue-overflow paths mark the request rejected before notifying the caller.
- If a grant callback throws, the granted lease is immediately closed so the process gate cannot remain stuck.
- Activity callbacks marshal to the main thread. `onDestroy` cancels pending chat, ASR, TTS and model-load requests and closes leases already reserved for that Activity.
- Stop cancels queued chat and manual-TTS work; ASR has an explicit cancel-while-waiting path, including the grant-to-main-thread handoff race.
- Chat payload text is retained while waiting; later edits in the input field are not silently merged into the queued message.
- The chat lease is released on the main thread after the previous turn's UI/memory-send state is finalized, preventing the next queued turn from being granted and then rejected by stale flags.

## Integrated entry points

- Chat send and streamed response/TTS completion.
- Offline ASR recording plus recognition.
- Manual cloned TTS and system-TTS batches.
- Initial local chat-model loading (priority between chat and ASR).
- Adaptive Whisper runtime eviction before a non-ASR waiter receives the device lease, plus a 60-second foreground idle eviction window to limit resident ASR memory.

Other short maintenance actions retain fast-fail admission. They cannot bypass queued interactive work.

## Automated coverage

JVM tests cover exclusive ownership, reacquisition, duplicate close, stale lease protection, concurrent acquisition, priority order, FIFO ordering, cancellation, no fast-path bypass, bounded queue rejection, timeout, callback exceptions, and the pending-work signal used for adaptive ASR eviction.

A local Kotlin compiler smoke test also exercises priority/FIFO handoff, timeout cleanup and callback-failure cleanup. This is not a substitute for the repository's Gradle test task.

## Acceptance and known limits

- Run `:app:testDebugUnitTest`, standard Debug APK build, Android API 34 instrumentation, and native ARM64 build when GitHub Actions capacity is available.
- On the ROG Phone 7, measure queue wait, PSS/native heap, cold/warm ASR, chat first-token latency, TTS startup, cancellation, repeated-session memory growth and thermal throttling.
- The device performance snapshot now reports process PSS, native heap, Java heap, system-available RAM/low-memory status, active scheduler task, queue depth, and thermal status. The Whisper runtime stays warm for up to 60 seconds while foregrounded to accelerate rapid repeated dictation, then is closed on the ASR executor; it is also closed immediately before releasing an ASR lease to a non-ASR waiter and when the Activity backgrounds.
- The ZONOS3 TTS runtime may remain resident after synthesis to avoid repeated cold loads. It is not automatically evicted while the Activity remains alive because cloned-voice playback does not yet transparently reload it on demand. Peak memory and resident-model interaction must be measured on the target phone before changing this policy.
- Do not merge or claim device acceptance until automated checks and the required physical-device checks are reviewed.
