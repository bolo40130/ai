# Local AI Router and Cloud Provider Architecture — 1.1.1

## Decision

The app uses one on-device router to coordinate exactly three inference paths:

1. Gemini — primary cloud provider.
2. Groq — backup cloud provider.
3. Local Qwen3-0.6B — offline fallback.

No other provider is part of the 1.1.1 active path. DeepSeek, Cloudflare Workers AI, OpenRouter and OpenAI API/Realtime are excluded.

## Runtime topology

All tutor-facing features call a provider-neutral interface exposed by the app's local router. The router owns provider selection, request lifecycle, timeout/cancellation, failure classification, bounded fallback and truthful result attribution. Screens must not instantiate provider clients directly.

## Provider modes and credentials

- User-provided Gemini and Groq keys are optional and independently configurable.
- Store secrets with AES-GCM using an Android Keystore-protected key. Never log, export, back up or include secrets in crash metadata.
- Security boundary: Keystore encryption protects credentials at rest but cannot guarantee that a key cannot be extracted at runtime on a rooted, debugged or instrumented device. Disclose this limitation. Stronger isolation requires a real server-side proxy, which is not deployed or claimed for this release.
- Key entry is masked by default; allow replace, test and delete.
- Cloud use is opt-in. Before first enablement, disclose that the current prompt and bounded recent conversation context are sent to the selected provider. Image bytes are sent only for an explicit image-learning request.
- Gemini Free tier: Google currently states that content may be used to improve Google products; Gemini Paid tier states content is not used for product improvement. Require separate explicit consent before using Gemini Free tier. Paid-tier use requires separate cost acknowledgement.
- Groq: inference customer data is not retained by default, but inputs/outputs may be temporarily retained for reliability troubleshooting or abuse investigations for up to 30 days unless the organization enables Zero Data Retention. Explain this before first use.
- Do not send long-term memory, stage summaries, vocabulary database, backups, voice samples or speaker embeddings by default.
- Provider free quotas, model availability and pricing can change. Do not promise perpetual free access.
- Initial model candidates (re-verify before release): Gemini gemini-3.8-flash; Groq openai/gpt-oss-20b. Keep model IDs centralized and verify access with a real inference call. Do not use deprecated llama-3.3-70b-versatile.
- Gemini native REST uses streamGenerateContent with SSE and the x-goog-api-key header. Groq uses POST /openai/v1/chat/completions with Authorization: Bearer. Do not interchange the authentication schemes.
- Do not initiate a request until the user has independently enabled that provider, accepted its data-processing notice and explicitly confirmed that the account is on the provider's free tier. The app cannot inspect the user's billing tier, so it must say this is a user confirmation, not a verified billing guarantee. If the user cannot confirm the free tier, keep that provider disabled. Never enable a paid tier or paid billing in this release. Gemini and Groq consent/free-tier confirmations are independent; fallback must not call a provider whose consent is absent.
- The router may support a future managed endpoint interface, but managed mode must not be selectable or described as available until a real service is deployed and its authorization, privacy, cost and availability are verified. No server deployment is required from the user for the current BYOK path.

## Routing policy

1. If cloud is disabled or the device is offline, use local Qwen when its runtime is ready.
2. Otherwise try Gemini first when enabled and configured.
3. If Gemini fails before any user-visible token is committed, classify the error and try Groq once when enabled/configured and policy allows it.
4. If Gemini has already streamed visible output, do not silently append Groq output. Clear/mark the partial attempt and restart a clean response, or preserve the partial output with a clear failure notice and let the user retry. The chosen behavior must be deterministic and tested.
5. If Groq fails or is unavailable, use local Qwen if ready; otherwise preserve the draft and show the actual failure.
6. Never loop between providers. A user cancellation is terminal and must not trigger fallback.
7. Every final response carries an internal source label: Gemini, Groq or local Qwen. UI state and diagnostics use this label.

## Error and retry policy

Map authentication/permission errors, quota/rate limits, timeout/network loss, server errors, malformed payloads, empty responses, cancellation and local-model-not-ready separately. Avoid blind retries that can double-charge. At most one bounded pre-stream retry may be used for clearly transient failures if the provider contract and request idempotency allow it. Quota errors should not be retried immediately.

## Usage and status

- Show last successful provider, current request provider, last test result, error category and failover reason.
- Show provider-reported token usage only when the response contains authoritative usage metadata.
- Local request/character counters are diagnostics, not provider balance or quota.
- Never claim to know remaining free quota without an authoritative provider API.
- Distinguish “key saved”, “credential validation passed”, “model inference succeeded” and “provider currently unavailable”.

## Migration from the 1.1 baseline

The current 1.1 code contains Cloudflare Workers AI settings/client code and a managed DeepSeek tutor client/settings path. These are legacy implementation paths, not the 1.1.1 target.

- Reuse the proven Keystore encryption pattern and bounded HTTP/SSE transport tests where appropriate.
- Extract the reusable teaching prompt policy from the old DeepSeek-specific naming into provider-neutral tutor policy.
- Replace provider-specific settings with Gemini/Groq credential and preference storage.
- Remove old Cloudflare/DeepSeek consumer-facing controls and prevent old preferences from selecting an excluded provider.
- Do not silently transmit or convert legacy credentials. Legacy credentials may be deleted through an explicit migration/cleanup path.
- Keep a compatibility migration test so app upgrade does not crash or corrupt unrelated local learning/chat data.

## Security and test requirements

- Unit-test encryption/decryption, wrong-key/decryption failure, replace/delete, independent provider enablement, independent privacy consent, explicit free-tier confirmation and no-secret serialization.
- Fake-transport tests cover JSON/SSE parsing, chunk boundaries, malformed payloads, status mapping, timeouts, cancellation, redirects disabled, bounded response sizes and no secret leakage.
- Router tests cover Gemini success, Gemini→Groq, Gemini→Groq→Qwen, cloud disabled, offline, cancellation, quota, invalid key, provider timeout and partial-stream behavior.
- Real-provider smoke tests use user-supplied keys only after explicit consent; never send test prompts to providers in CI.
- A fake HTTP transport or successful key validation is not proof of successful model inference.


## Free-first quota policy (user-confirmed, 2026-12-13)

This is a personal, primarily local learning app. Prefer free-tier use and simple, predictable behavior over complex orchestration.

- Use Gemini Free as the primary cloud path when the user has explicitly enabled it and accepted its data-use notice.
- On an authoritative quota/rate-limit response (for example HTTP 429 or provider quota-exhausted code), mark Gemini temporarily quota-limited and stop retrying it immediately. Wait for the provider quota to recover or use the backup only if the user has explicitly enabled Groq, accepted its privacy notice and allowed failover.
- If Groq is also quota-limited, stop Groq requests and wait for quota recovery. Never auto-upgrade to a paid tier, silently switch billing mode, or keep probing with repeated requests.
- If no cloud provider is currently allowed/available, use local Qwen when ready. Otherwise preserve the user's prompt and show a clear paused/limited state.
- Do not invent remaining quota or reset timestamps. Show exact quota/reset information only when the provider supplies authoritative data; otherwise say the provider is limited and suggest waiting or using an already-enabled backup.
- User confirmation is required before any paid use. Free-first does not mean “free forever”: provider quotas and terms can change.
- Keep this behavior intentionally simple in the UI: primary provider status, backup provider status, local fallback status, and a concise reason when cloud requests are paused.
