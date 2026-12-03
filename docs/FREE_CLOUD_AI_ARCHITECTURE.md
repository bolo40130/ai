# Free Cloud AI integration plan

## Decision

Use Cloudflare Workers AI as the first cloud provider, with the current LiteRT-LM Qwen3-0.6B runtime retained as the offline fallback.

Reasons:
- Workers AI documents a Free Workers allocation of 10,000 Neurons per day. Requests beyond this allocation fail on the Free plan; a Paid Workers plan can bill overage, so setup instructions must explicitly keep the account on the Free plan and must not add billing.
- Standard stateless inference has a zero-data-retention commitment and Cloudflare says Customer Content is not used to train AI models.
- Cloudflare exposes an OpenAI-compatible Chat Completions endpoint, avoiding an extra SDK and allowing later provider adapters.
- v1.0 model allowlist is restricted to `@cf/qwen/qwen3.8-27b`. The app rejects arbitrary model IDs rather than letting a user accidentally select a model that requires paid billing. A provider-side 403/paid-plan response stops cloud use and falls back locally; it never switches models automatically.

## User-facing behavior

- Three states: Local only, Cloud AI preferred, and Cloud AI unavailable.
- Cloud AI is opt-in. The UI must clearly say that the current message, teaching instruction, and bounded recent conversation context are transmitted to Cloudflare.
- Cloud AI must never be enabled merely because credentials exist.
- Recent conversation context is sent to preserve multi-turn continuity. Long-term facts, stage summaries, and vocabulary are excluded by default; a separate opt-in may include only query-relevant long-term facts/checkpoints.
- On HTTP 429/quota exhaustion, do not retry automatically and do not route to a paid provider.
- Local-model fallback is enabled by default because it does not transmit data to another provider; the user can disable it. If the local model is not loaded, show a clear error and preserve the draft/reply state.
- Show a local daily request count, successes/failures, approximate input/output character counts and quota-error count. These are app-side diagnostics only, not Cloudflare's Neuron balance or remaining free quota.
- Cap generated output at 512 tokens using the documented Chat Completions `max_tokens` field; do not rely on provider-specific aliases that may be ignored.
- Align the local counter's day boundary to 00:00 UTC, matching Cloudflare's published daily reset.
- Keep local Whisper ASR, ZONOS3 TTS, encrypted memory, backup, vocabulary, and learning progress on-device.
- Enforce mutually exclusive native runtime residency: loading chat releases ZONOS3 and Whisper; loading ZONOS3 releases chat and Whisper; starting Whisper releases chat and ZONOS3; speaker-encoder extraction releases all three. Downloaded model files may remain on disk, but inference runtimes are loaded on demand. Whisper may stay warm briefly after recognition only until another runtime is requested.
- Keep the process-wide work gate as the single admission point for native inference and model loading. Do not start overlapping chat, ASR, TTS, or speaker-encoder work; cancellation and runtime-release failures must be surfaced rather than bypassing the gate.
- Do not upload voice samples, voice embeddings, local backups, or the complete memory database.
- The default cloud context builder sends recent/relevant prior chat turns only; a separate opt-in is required before including long-term facts and stage summaries.

## Credentials and privacy

- Account ID and API token are entered by the user.
- Encrypt the API token and account identifier using AES-256-GCM with an Android Keystore key.
- Never put API credentials in source code, BuildConfig, logs, crash reports, or GitHub Actions.
- Use only stateless inference and explicitly send `store: false` on Chat Completions requests. Do not use Cloudflare R2/KV/Durable Objects, AI Gateway logging, batch, or fine-tuning features for prompts.
- Cloudflare documents no retention of stateless inference inputs/outputs after processing and no use of Customer Content for model training. Operational metadata may still be retained.
- A client-side APK cannot make an API token impossible to extract from a rooted or instrumented device. Explain this limitation.

## Cost guardrails

- Setup guidance must instruct the user to remain on Workers Free and not attach a paid billing method.
- Never implement automatic paid-plan upgrade, prepaid-credit purchase, or fallback to a paid provider.
- Free allocation is shared by the Cloudflare account and is not unlimited. Current official pricing documentation states 10,000 Neurons per day on Workers Free, resetting at 00:00 UTC. Display quota/rate-limit errors and let the user wait for reset.
- Do not claim exact remaining Neurons unless Cloudflare exposes an authoritative account-level usage API and the app actually integrates it. Character counts must never be presented as tokens or Neurons.
- Local character/request counters are diagnostics only. They are not token/Neuron estimates and cannot protect against usage from other applications sharing the same Cloudflare account. The provider's own account dashboard remains authoritative; the app must not claim to know the remaining balance.

## Implementation stages

1. Add encrypted credential storage and a streaming Cloudflare client.
2. Add provider setup UI, model selector, and an explicit Cloud/Local mode switch.
3. Connect the chat stream to the existing memory and speech pipeline without sending local voice assets.
4. Add local daily usage diagnostics, safe local fallback, quota/error handling, cancellation, and tests.
5. Build the ARM64 voice-enabled Debug APK and verify existing native voice libraries remain included.
6. Do not run full unit/instrumentation workflows during intermediate branch work. Run the complete validation workflow once, after final branch integration and merge preparation; user device testing is still required for real API credentials, provider quota behavior, and sustained audio sessions.

## Provider references

- Cloudflare Workers AI pricing: https://developers.cloudflare.com/workers-ai/platform/pricing/
- Cloudflare data usage: https://developers.cloudflare.com/workers-ai/platform/data-usage/
- OpenAI-compatible endpoint: https://developers.cloudflare.com/workers-ai/configuration/open-ai-compatibility/
- Workers AI model catalog: https://developers.cloudflare.com/workers-ai/models/
