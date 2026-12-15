# Stage 20 — Voice reference audio quality screening

## Goal

Replace the manual “start at N seconds” reference preparation with an on-device quality screening pass. The user may import an audio file up to 5 minutes / 100 MB, but the file passed to the MECT-B2 speaker encoder is always a newly written mono PCM16 WAV containing no more than 60 seconds. Preserve 16 kHz when the decoded source is already 16 kHz; otherwise prepare 44.1 kHz so the pinned MECT-B2 GGUF can apply its embedded torchaudio-derived 44.1-to-16-kHz resampling kernel.

The zh, it, and mix profiles remain independent: each profile has its own imported source, prepared WAV, metadata, and 192-float embedding.

## Processing pipeline

1. Copy the selected file into app-private storage. Existing import validation still enforces non-empty audio, duration <= 5 minutes, and size <= 100 MB.
2. Decode the first audio track using Android MediaExtractor / MediaCodec and downmix to mono PCM16 in a temporary app-private file.
3. Analyze 20 ms frames:
   - frame RMS and peak amplitude;
   - clipping samples at or above 32760 absolute PCM units;
   - adaptive energy threshold using the 20th-percentile frame RMS as a rough noise-floor estimate.
4. Score continuous candidate windows of up to 60 seconds, moving in 1-second steps. Prefer higher voiced-frame ratio, penalize clipping, and slightly prefer a healthy RMS level.
5. Reject the recording unless the selected window has at least 15 seconds of detected voiced frames, >= 30% voiced-frame ratio, <= 2% clipped samples, and average RMS between -45 and -6 dBFS.
6. Resample only the selected window to the encoder input rate (16 kHz for an already-16-kHz source; otherwise 44.1 kHz) and write a WAV capped at 60 seconds. The embedding extractor passes that WAV's actual sample rate to upstream `spk_embed`; its 44.1-kHz path uses the resampling kernel embedded in the pinned speaker-encoder GGUF. TEN VAD continues to receive a separate 16-kHz stream.

## User feedback

On success, the UI reports the selected start time and duration, estimated voiced ratio, average RMS, and clipping ratio. On failure, it explains which screening condition was not met and asks the user to choose or record a better sample.

## Important limitations

- This is lightweight DSP / energy-based voice-activity screening, not neural VAD, ASR, denoising, or source separation.
- Energy screening cannot reliably distinguish speech from music, television, or other sustained sounds. A high score is not proof that the recording contains only the intended speaker.
- The thresholds are initial engineering heuristics and require listening tests with real Chinese, Italian, and mixed-language recordings on the target phone.
- A single continuous segment is selected; the encoder is not asked to average embeddings across disjoint clips.
- The temporary decoded mono file is deleted in a finally block. Prepared WAV and embedding remain in the selected language profile's app-private paths.

## Acceptance checks still required

- Build this exact branch head in CI.
- On a ROG Phone 7, test WAV / AAC / MP3 / M4A files, mono and stereo, 44.1 / 48 kHz sources, short clips, silence, low volume, clipping, background music, and recordings longer than 60 seconds.
- Verify each zh / it / mix import and preparation does not overwrite another profile.
- Verify the file passed to JNI is always <= 60 seconds, mono PCM16, and exactly 16 kHz or 44.1 kHz; verify the sample rate is forwarded unchanged to `spk_embed`.
- Listen to generated speech from all three profiles and compare against the source voice.

No device-level validation is claimed by this change.
