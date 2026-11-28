# Stage 18 — Italian-aware streaming speech segmentation

## Scope

This stage adopts only the changes that fit the current implementation without replacing its architecture.

## Implemented

- Added a small, dependency-free `SpeechSegmenter` used by the existing sentence/clause TTS queue.
- Avoids treating common Italian abbreviations (for example `sig.`, `dott.`, `prof.`, `ecc.`, `es.`, `art.`, `pag.`, `e.g.`, `i.e.`) as sentence endings.
- Avoids splitting decimal numbers at their decimal point.
- Preserves hard boundaries for Chinese punctuation, question/exclamation marks, semicolons and newlines.
- Retains the existing comma threshold and bounded fallback chunk size.
- Only the TTS segmentation changes; model output text and conversation history are not rewritten.

## Confirmed voice-profile rules

The existing app already has three separate profile slots (`zh`, `it`, `mix`) and separate imported, prepared and embedding files.

- User import limit: 5 minutes and 100 MB.
- Internal reference audio: at most 60 seconds, converted to mono 16 kHz PCM WAV.
- Each profile has its own prepared audio and 192-float embedding file.
- This does not imply three different speaker identities. It stores three independent reference conditions for the same speaker.
- The current selection of the 60-second segment is manual by start time. Automatic speech-activity/quality-based selection is not implemented and is not claimed.

## Deliberately not adopted

- No forced migration to Distil-Whisper. It is not established as the correct Chinese–Italian code-switching ASR choice.
- No mandatory split into four Android Services. The existing modules should be decoupled through interfaces and controlled executors first.
- No BGE-M3 dependency until a small multilingual retrieval model is benchmarked on the target device.
- No claim that GGML/GGUF and ONNX runtimes can share a Vulkan context.
- No claim of target-device performance without physical measurements.

## Remaining validation

- Compile and run standard and native-enabled Android builds on this exact branch head.
- Test segmentation examples including `Il dott. Rossi arriva alle 10.30.`, `Per es. possiamo iniziare domani.`, `Ciao! Come stai?`, Chinese punctuation and mixed Chinese–Italian sentences.
- Verify no clipped words, unnatural micro-segments, duplicated or missing audio.
- Test on the ROG Phone 7. CI alone cannot validate pronunciation, voice quality, thermal behavior or audio queue timing.

## Next work after this stage

1. Add full stop/cancel semantics spanning LLM generation, pending TTS tasks and PCM playback.
2. Improve reference-audio selection with speech-activity and clipping/noise checks while preserving the 5-minute import / 60-second internal-use rule.
3. Benchmark multilingual ASR candidates on representative Chinese, Italian and code-switched recordings before selecting one.
