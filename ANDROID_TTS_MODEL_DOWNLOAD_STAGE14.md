# Stage 14 — ZONOS3 model download and verification

## Scope

This stage adds a small, explicit model asset manifest and a download path for the two required native TTS assets. It does not download the entire upstream GGUF directory.

### Required files

| Local file | Purpose | Exact bytes | SHA-256 |
|---|---|---:|---|
| `backbone-ptq.gguf` | Quantized ZONOS3 backbone | 663,150,624 | `66fceb6d73a8c30bde80249e4112bb308380ab7f3384fa11c8e4048115e4ceec` |
| `zac-keep2.gguf` | Default keep2 waveform decoder | 452,325,440 | `834e5b70b88294afc3c702a478487e0664dcc6b574c16fc6167d72444aabeafd` |

The download URLs are pinned to the upstream model revision `d78708d60375ab377501bad854bfe111b0b28d63`, from which the published conversion metadata provides the byte counts and SHA-256 values. The speaker encoder is a separate existing 45,385,728-byte asset with its own SHA-256 check.

Total TTS pair: 1,115,476,064 bytes (about 1.04 GiB / 1.12 GB decimal). The speaker encoder adds about 43.3 MiB if it is not already installed.

## Implemented

- `TtsModelStore` defines the exact model filenames, pinned URLs, sizes and SHA-256 values.
- Downloads are stored under app-specific external storage in `voice_models/zonos3`.
- Android DownloadManager handles the two large downloads and exposes system download notifications.
- Download IDs are persisted in app preferences and reconciled when the app is opened again.
- Completed files are checked against both exact byte size and SHA-256 before they can be loaded.
- Invalid partial/corrupt files are deleted and can be downloaded again.
- Once both files pass verification, the user can explicitly load them through the native JNI lifecycle methods on a background executor.

## Not included yet

- This stage does not add text-to-speech generation, speaker-conditioned generation, or PCM playback.
- It does not claim that the two models fit in memory on the ROG Phone 7.
- The existing 192-dimensional speaker embeddings still need on-device extraction verification and profile association.
- Android DownloadManager provides managed transfer/retry; this stage does not promise byte-range resume semantics from every Hugging Face CDN response.
- The native-enabled build must pass before this stage is marked build-verified.

## Upstream references

- Model files and runtime bundle: https://huggingface.co/Zyphra/ZONOS3-Mini/tree/main/gguf
- Native GGML runtime download instructions: https://github.com/Zyphra/ZONOS3-Mini/tree/main/servers/ggml
- Published conversion metadata and SHA-256 values: https://huggingface.co/mlx-community/ZONOS3-Mini/blob/main/conversion.json
