# Performance Scope Freeze — Branch `perf/local-offline-voice-v1`

Status: local-only, additive engineering branch. The policy files added in this
wave are pure JVM decisions: immutable data classes and `internal object`
policies under `app/src/main/java/com/personalassistant/ai/`, with no Android
framework import, no native/JNI call and no model training. Native runtime
wiring remains a gated on-device step (see Section 4). No performance claim in
this document rests on measured numbers; every speed or quality conclusion
requires same-device evidence on the ROG Phone 7 baseline first.

This freeze records the target scope confirmed for this branch. It supplements
`docs/PERF_LOCAL_OFFLINE_V1.md` (timeline, metrics and retained pipeline
primitives) and shares its restraint: a unit-testable policy is not a measured
result, and a passing JVM test does not prove native loading, intelligible
speech or device latency.

## 1. Frozen targets

### F1. Multi-clip speaker reference similarity

Several short reference clips per speaker may be selected and averaged into a
multi-clip reference so the cloned voice sits closer to the target speaker.
The policy (`SpeakerReferencePolicy.kt`) owns validation, deterministic
ranking, audio-hash de-duplication and the equal-weight aggregation plan only.

- Valid clips: supported language (`zh`, `it`), in-range duration, low silence
  ratio, low clipping ratio, unique audio hash within the candidate set.
- At most `MAX_RETAINED_CLIPS` clips are retained; a single valid clip is a
  valid degenerate average.
- Chinese and Italian profiles stay isolated; no mixed-language profile flag
  exists.

### F2. Speaker feature (embedding) extraction speed

Reduce speaker-extraction and preprocessing waiting time without changing the
model (`VoiceExtractionSpeedPolicy.kt`). The policy fixes the stage order
(resample → normalize → analyze → prepare reference → extract embedding), the
reuse/cache-skip rule for the prepared reference, per-stage and overall
planning budgets, and scratch-buffer reuse hints.

- The prepared reference and embedding are reused only when both are valid and
  their generation markers match; a generation mismatch forces re-preparation.
- Budgets are planning thresholds, not measured device timings.

### F3. Retained end-to-end pipeline speed items

These items were already documented in `docs/PERF_LOCAL_OFFLINE_V1.md` and are
carried over unchanged by this freeze; this document does not re-open their
design. The new policy layer does not alter them.

| Item | Existing policy / source | Reference |
|---|---|---|
| Warm-up and model residency | `ModelWarmupPolicy.kt`, `RuntimeResidencyPolicy.kt` | PERF_LOCAL_OFFLINE_V1.md §1, §5.3 |
| Context trimming / history budget | `ConversationHistoryPolicy.kt`, `MemoryContextComposer.kt` | PERF_LOCAL_OFFLINE_V1.md §1 |
| Streaming TTFT milestone recording | `PerformanceTimeline.kt`, `ModelPerformanceMetricsTest.kt` | PERF_LOCAL_OFFLINE_V1.md §2.1, §3.3 |
| TTS segment ordering and synth/playback split | `TtsSegmentPolicy.kt`, `VoiceSegmentPipeline.kt`, `OrderedBoundedQueue.kt` | PERF_LOCAL_OFFLINE_V1.md §1, §4 |
| Backend GPU→CPU fallback order | `LocalBackendPolicy.kt` | PERF_LOCAL_OFFLINE_V1.md §1, §5.1 |
| ASR ordered segment queue | `AsrSegmentPipeline.kt`, `OrderedBoundedQueue.kt` | PERF_LOCAL_OFFLINE_V1.md §1, §4 |
| Safe preparation overlap with ASR | `ConversationPrepPolicy.kt` | PERF_LOCAL_OFFLINE_V1.md §1, §4 |

### F4. Speech-rate and pitch/tone output control

Cloned-voice output exposes speech rate and pitch (semitone) adjustment
(`VoiceOutputControlPolicy.kt`). The voice remains clone-only; the policy only
normalizes a control request before the native TTS layer receives it.

- Rate supported range 0.80–1.20, default 1.00; pitch −4 to +4 semitones,
  default 0. Null or out-of-range requests resolve to the neutral defaults.

### F5. Honest measurement gates

Measurement discipline carried over from `PERF_LOCAL_OFFLINE_V1.md` §2 and §3,
restated as freeze gates:

- Cold load is recorded separately from warm TTFT and warm end-to-end latency;
  cold and warm rounds are never pooled into one number.
- Character-per-second remains a proxy and must never be labeled token/s. Token
  throughput appears only when a real runtime API supplies a token count;
  otherwise the field stays null.
- Missing metrics stay null; no value is fabricated to fill a missing field.
- NPU, CPU thread-count and model-size swap remain probe-only until real
  ROG Phone 7 data exists; no winner is declared offline.

## 2. Explicit exclusions

The following are out of scope for this branch and must not be introduced by
the new policy layer or its future device wiring:

- Speaker fine-tuning, on-device embedding training, or any weight update to
  the clone-only TTS model; multi-clip averaging is a reference aggregation,
  not training.
- Enlarging, swapping or adding a resident model; no second-tier model and no
  model-size change behind a speed claim.
- Forced NPU, QNN, HTP or NNAPI delegate; GPU then CPU remain the active
  candidates, and NPU stays a controlled probe only.
- New cloud or online AI provider; no network dependency added to the local
  voice path.
- Uploading recordings, speaker embeddings, profiles, review history or
  vocabulary data; local-only storage and encryption are preserved.
- Any speed, latency, memory or quality number that is not backed by a
  same-device measurement under the §3 template of `PERF_LOCAL_OFFLINE_V1.md`.
- Bilibili audio, video or subtitle scraping; learning sources listed in the
  repository exclusions are untouched.

## 3. Adoption and rejection criteria

A new policy defaults to adopt-on-device only when every condition in the
"adopt when" column holds on real hardware; otherwise it stays documented as
unproven or rejected rather than deleted. Rollback removes the wiring hunk;
the pure policy file can be deleted without touching native runtime code.

| New policy | Adopt when (device evidence) | Reject / rollback when |
|---|---|---|
| `SpeakerReferencePolicy.kt` (F1) | Selected clips keep zh/it isolation; multi-clip average produces a timbre closer to the target on the real speaker without mixed-language contamination; duplicate hash clips are not counted twice; selection order and retained cap match the policy; profile restore and failed-replacement paths keep the prior valid profile. | Mixed-language profile appears; a duplicate recording enters the average; ranking drops a clearly better clip; invalid clip audio reaches embedding extraction; any embedding or profile storage format changes; quality regresses versus the single-clip baseline. |
| `VoiceExtractionSpeedPolicy.kt` (F2) | Stage order matches the real preprocessing/extraction pipeline; prepared reference and embedding are skipped only on valid, generation-matching artifacts; per-stage and overall budgets are compared against measured same-device timings; buffer reuse hint does not corrupt PCM; extraction latency improves without embedding quality or isolation regression. | A generation-mismatched artifact is reused; an invalid prepared reference or embedding is skipped; budget thresholds are reported as measured results; buffer reuse aliases two owned outputs; extraction or profile-loading crashes on cancel, background stop or Activity destroy. |
| `VoiceOutputControlPolicy.kt` (F4) | In-range rate and pitch reach native synthesis unchanged; null and out-of-range requests fall back to neutral; neutral control matches the unmodified cloned voice; pitch/rate changes do not alter speaker identity or language isolation; no fine-tuning path is opened by the control request. | Out-of-range value reaches synthesis; neutral voice is modified by a default request; control request changes the embedding or model; a non-cloned voice provider is introduced; playback crashes on boundary or canceled utterance. |
| F5 measurement gates | Cold/warm separation holds in every report row; char/s proxy is never relabeled token/s; missing fields render as null; NPU, thread-count and model-size conclusions cite measured ROG Phone 7 data. | A report pools cold and warm rounds; char/s is labeled token/s; a missing metric is estimated from characters; a probe-only backend, thread count or model size is declared faster without device data. |

Retained F3 optimizations keep the adoption and rejection criteria already
listed in `PERF_LOCAL_OFFLINE_V1.md` §4; this freeze does not weaken them.

## 4. Pending device-orchestration wiring

The policy primitives are in place as pure decisions. The following remain
device-side changes that this branch does not compile-verify; each must be
validated on device against Section 3 before adoption.

1. Multi-clip reference: feed the candidate clip list from the existing sample
   vault into `SpeakerReferencePolicy.selectClips` / `aggregationPlan`; perform
   the equal-weight average on device; keep zh and it profiles separate and
   preserve the existing valid profile on failed replacement.
2. Extraction speed: apply the `VoiceExtractionSpeedPolicy` stage order, attach
   real timers to each stage, honor the prepared-reference skip rule against
   stored generation markers, and use buffer reuse hints only where the native
   worker owns a mutable scratch buffer.
3. Output control: pass the sanitized `VoiceControl` to native TTS synthesis;
   request the neutral default when no rate/pitch control is supplied; verify
   cloned-voice identity after rate and pitch changes on device.
4. Measurement wiring: keep cold-start timing separate from warm TTFT and
   end-to-end; leave token throughput null without a real token API; retain
   NPU, thread-count and model-size candidates as probes pending ROG Phone 7
   measurements.

No APK was built or signed, no device install was triggered, and no push, PR,
merge, model training or audio/video scraping occurred on this branch.
