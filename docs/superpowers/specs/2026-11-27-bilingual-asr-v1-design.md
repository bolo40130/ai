# Bilingual offline ASR v1 — design

**Status:** implementation target; not yet shipped  
**Target device:** ROG Phone 7, Snapdragon 8 Gen 2, 8 GB class device  
**Primary languages:** Simplified Chinese (`zh`) and Italian (`it`)

## Goal

Replace the Android system speech-recognition dependency as the primary path with a first-party, on-device ASR path. The user must be able to dictate Chinese, Italian, or mixed Chinese/Italian without sending microphone audio to a recognition provider.

The system recognizer may remain as an explicitly labelled optional fallback, never as the only speech path and never described as guaranteed offline.

## Candidate runtime and models

Use **sherpa-onnx Android** as the first runtime candidate. Pin the Android AAR to release v2.0.3 and verify its SHA-256 before adding it to the build:

- AAR: `sherpa-onnx-2.0.3.aar`
- SHA-256: `4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50`
- Upstream license: Apache-2.0

Evaluate two model profiles before selecting the shipped default:

1. **Whisper multilingual tiny (INT8)** — compact baseline, supports Chinese and Italian, automatic language detection, and a relatively small download. The upstream archive is 116,204,861 bytes. Pin and verify the archive digest against the upstream checksum before use.
2. **Qwen3-ASR 0.6B** — quality candidate with Chinese and Italian among its supported languages and published offline/streaming modes. It is likely to require substantially more memory and compute. It must be benchmarked on the target device before being offered as a default or loaded concurrently with the chat LLM.

Do not assume that language identification equals token-level code-switching. sherpa-onnx Whisper's language-candidate selection chooses one language for a recognition stream. Mixed utterances therefore need a tested segmentation strategy or a model/runtime that demonstrably handles intra-utterance switching. The UI must not claim perfect mixed recognition until the test corpus supports that claim.

## User modes

- **Auto / mixed:** detect Chinese and Italian; preserve both languages in the transcript.
- **Chinese:** use a Chinese language hint.
- **Italian:** use an Italian language hint.

The recognition mode is independent from the chat response language and the three voice-cloning profiles.

## Audio pipeline

1. Request microphone permission and capture mono PCM at 16 kHz on a dedicated audio worker.
2. Apply voice activity detection and bounded buffering. Do not allocate unbounded arrays for long recordings.
3. In mixed mode, evaluate short overlapping speech windows for language changes; compare against a single-pass baseline to avoid damaging context or word boundaries.
4. Decode locally on a dedicated inference executor. Never run model initialization or decoding on the UI thread.
5. Return transcript, detected language per segment where available, elapsed time, model profile, and whether processing was fully on-device.
6. Delete temporary PCM and intermediate files in all success, cancellation, and failure paths.

## Model installation and integrity

- Model files are downloaded only after explicit user action.
- Use app-private storage; never put model files or recordings in shared storage by default.
- Verify the pinned archive SHA-256, reject truncated files, extract only allow-listed model files, and publish the completed model directory atomically.
- Preserve a working model if a replacement download or extraction fails.
- Show download size, progress, storage requirement, checksum status, and installed model version.
- Support pause/resume or safe restart, retry, delete, and low-storage errors.
- No model or microphone audio is uploaded by this ASR path.

## Runtime and lifecycle

- One recognizer instance per active model, serialized access, explicit release.
- Stop must halt capture immediately, discard queued audio, suppress late transcript callbacks, and release stream resources.
- Activity recreation must not leak AudioRecord, JNI streams, or worker threads.
- If the device is low on memory, release ASR resources before loading another large model; do not silently kill the chat model.
- Surface a clear distinction between offline local ASR and Android provider fallback.

## Validation gates

### Automated
- Unit tests for mode mapping, model-file validation, checksum rejection, safe extraction/path traversal, bounded audio buffers, chunk overlap, language stitching, cancellation epochs, and temporary-file cleanup.
- Instrumented tests for microphone permission denial, recorder initialization failure, model load/release, lifecycle interruption, and low-storage handling.
- Regression clips: Chinese only, Italian only, alternating Chinese/Italian sentences, code-switch within a sentence, restaurant vocabulary, names/numbers, silence, music/noise, and clipped speech.

### Physical ROG Phone 7 acceptance
- Test with airplane mode enabled after model download.
- Measure cold model load, first transcript latency, real-time factor, peak memory, CPU use, battery drain, and thermal throttling.
- Compare Whisper tiny INT8 with Qwen3-ASR 0.6B before selecting the default.
- Verify mixed-language word preservation, not only language-label detection.
- Test interruption, screen-off, app switching, and repeated sessions.

## Acceptance criteria

- A user can select Auto/mixed, Chinese, or Italian.
- The local path works in airplane mode after model installation.
- No audio leaves the device through the local path.
- Chinese and Italian regression clips pass agreed accuracy thresholds; code-switch clips are scored separately.
- No crash, leak, or unbounded memory growth during repeated sessions.
- UI clearly identifies model state, language mode, progress, errors, and fallback behavior.
- ROG Phone 7 performance is measured before declaring the P0 ASR requirement complete.
