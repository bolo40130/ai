# AI Italian Tutor 1.1.1 — Cloud AI architecture

## Approved architecture

- **Primary cloud model: Google Gemini** for detailed Italian teaching, grammar explanations, corrections and image-based learning.
- **Backup cloud model: Groq** for text-only translation, short conversations and quick feedback.
- **In-app router: Kotlin**. No LiteLLM, Python proxy, self-hosted server or external localhost service is required.
- **Offline fallback: Qwen3-0.6B**. Cloud is optional; local learning remains available without an internet connection.
- DeepSeek and OpenRouter are not part of the active 1.1.1 provider UI or routing policy. Legacy adapters may remain temporarily for migration, but must not be selected automatically.
- A managed hosted endpoint may be added later only after it is actually deployed, secured and verified. Until then, it must be shown as unavailable, not as a working feature.

## Routing and consent

1. Cloud use is opt-in. No provider is called merely because a key exists.
2. Gemini is the preferred provider when enabled and configured.
3. Groq may receive the same request only if the user separately enables the explicit Gemini-to-Groq fallback consent.
4. Groq fallback is permitted only for a text request when Gemini fails before producing the first user-visible response chunk. Never switch providers after streaming has begun.
5. Images are sent only to Gemini after the user explicitly submits them. Images and image-derived content must not be forwarded to Groq.
6. If cloud providers are unavailable or fail, use local Qwen only when local fallback is enabled and the model is ready. Preserve the user's draft if local fallback cannot run.
7. Do not retry indefinitely. Respect provider 429/quota responses and use bounded backoff for transient failures. Never switch to a paid service automatically.

## Credentials and privacy

- Users paste their own Gemini or Groq API key in the app.
- Store keys encrypted with AES-256-GCM using Android Keystore. Never embed keys in source, BuildConfig, APK resources, logs, crash reports or CI secrets.
- Requests go directly from the device to the selected official provider over HTTPS. No server deployment is required.
- Explain before enabling each provider that message content and bounded recent context are sent to that provider and that fees, quotas and data policies depend on the user's account and provider plan.
- Groq fallback requires a separate explicit opt-in because it sends content to a second provider.
- Long-term learning memory sharing remains off by default and requires its own separate opt-in.
- Do not upload voice samples, voice embeddings, local backups or the complete memory database.
- A client-side APK cannot make a key impossible to extract from a rooted or instrumented device; communicate this limitation.

## Cost and quota safeguards

- Never promise permanent free access or unlimited requests.
- Do not auto-upgrade accounts, purchase credits, or silently invoke paid endpoints.
- Provider free-tier eligibility and rate limits may vary by account, project, model and date.
- Display provider quota/rate-limit errors clearly. Do not represent local request counters as authoritative remaining quota.
- Avoid automatic retries for 429/quota exhaustion. If transient retries are implemented, cap attempts and use exponential backoff.

## 1.1.1 acceptance requirements

- Only Gemini and Groq appear as active BYOK provider cards.
- Gemini is the default primary route; Groq is only a backup unless the user deliberately configures otherwise.
- Groq failover requires explicit consent and is allowed only before the first response chunk, for text-only requests.
- Qwen local fallback remains available and does not transmit data.
- The settings page, save/delete/enable/test controls and fallback preferences must be functional.
- Verify API request construction, SSE parsing, cancellation, error mapping, consent gating, key encryption and Android Keystore recovery.
- Run the consolidated build and tests after all planned features are complete. A passing build is not real-provider or device acceptance.
