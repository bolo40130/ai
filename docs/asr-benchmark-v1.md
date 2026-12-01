# ASR tiny INT8 benchmark v1

## Scope and guardrails

- Benchmark only the already-installed multilingual Whisper tiny INT8 model through the existing `OfflineWhisperEngine`.
- Do not add Whisper base/small, Qwen3-ASR, a second inference runtime, or a second resident model.
- Do not change the production recording or recognition path.
- Keep audio samples and transcripts on-device. Never commit personal recordings or real transcript files.
- Export results to a user-selected app-private file first; sharing/exporting the CSV is an explicit user action.

## Corpus design

Every case is tagged with both a corpus source and a language:

| Corpus | Italian | Chinese | Mixed Chinese/Italian |
|---|---:|---:|---:|
| Standard pronunciation | Required | Required | Required |
| User's own recordings | Required | Required | Required |

The user's own recordings are essential, not optional. They should represent natural speaking pace, the user's actual Italian accent, hesitations, and code-switching. Standard pronunciation is a separate comparison cohort and must never be pooled with user-recorded results.

A useful first pilot is at least five utterances in each of the six cells above; expand the set before making a model-selection decision. Use the same scripted prompts where possible, and preserve the exact reference transcript.

## Scoring rules

- Italian-only cases: WER.
- Chinese-only cases: CER over Unicode code points; never whitespace-token WER.
- Mixed cases: report whole-utterance CER as a secondary sentence-level score.
- Mixed primary score: split the reference and recognized text into manually verified language spans, then calculate Italian WER and Chinese CER separately. The recognizer does not currently return word-level language spans, so the benchmark deliberately marks this score as pending until the hypothesis is manually segmented. It must not guess language boundaries from text.
- Keep standard-pronunciation and user-recorded score summaries separate.

## Runtime and device measurements

- One engine instance is created for the complete run. The first row is explicitly tagged `first_after_model_load`; subsequent rows are `warm`.
- RTF is inference time divided by audio duration. Model-load time is recorded separately and must not be averaged into RTF.
- PSS baseline is sampled after model load and before the first inference. The final PSS is sampled after the last utterance.
- The 15% PSS growth acceptance flag remains unset until at least 20 consecutive utterances have been run.
- Android Thermal API status is sampled before and after each utterance. Null means the API is unavailable on that OS/device.
- Record ambient temperature, charging state, screen brightness and case status in the environment metadata. Keep these conditions as similar as practical between runs.
- A PSS snapshot cannot by itself prove that memory recovered after `onTrimMemory`; that requires a separately observed trim event and before/after snapshots. Do not claim this check passed unless the app-level trim callback is instrumented and observed.

## CSV fields

The CSV contains corpus type, language, inference phase, audio duration, model load time, inference time, RTF, transcript hypothesis, applicable error rates, segment-scoring status, PSS, thermal status and the manually supplied environment metadata.

## Current limitations

This is a benchmark foundation, not a finished benchmark screen or a claim of device acceptance. The caller must provide locally loaded 16 kHz mono float samples, the ground-truth transcript and environment metadata. No accuracy, latency, memory, battery or thermal result is asserted until it is run on the target ROG Phone 7 with the actual recordings.
