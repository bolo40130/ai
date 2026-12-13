# Cloud AI providers — app version 1.1.1

## Active providers

| Role | Provider | Intended use |
|---|---|---|
| Primary | Google Gemini | Detailed teaching, grammar, correction and image learning |
| Backup | Groq | Fast text translation, short dialogue and quick feedback |
| Offline fallback | Local Qwen3-0.6B | No-network use and cloud-failure fallback |

DeepSeek and OpenRouter are not active provider choices in this version. Legacy adapter code may remain for compatibility, but must not be exposed as an active provider or selected by the router.

## Default model IDs

| Provider | Default model ID |
|---|---|
| Gemini | `gemini-3.8-flash` |
| Groq | `openai/gpt-oss-120b` |

Model IDs and availability can change; users can edit the model name and use the explicit connection test to verify current access. The Gemini model ID is listed as generally available in Google's current model lifecycle documentation.

## Key handling

- The user supplies their own official API key.
- Keys are encrypted at rest using Android Keystore AES-256-GCM.
- Keys are not bundled in the APK and are never logged.
- Saving a key does not enable a provider or send a request.
- Provider connection tests make a real model request and may consume quota or incur charges; the UI must ask before testing.

## Routing rules

- Cloud access is opt-in.
- Gemini is the default primary provider.
- Groq fallback is separately opt-in and off by default.
- Groq receives a request only when Gemini fails before emitting the first visible answer chunk, the request contains no image, and the user has accepted Groq data/fee terms.
- Never fail over after partial output. Never send image data to Groq.
- If cloud generation fails, use local Qwen only when local fallback is enabled and the model is ready.
- 429/quota failures must not trigger unbounded retries or automatic paid-provider switching.

## Data handling

- Requests are sent directly from the phone to the configured provider over HTTPS.
- The app sends the current user request and bounded recent conversation context needed for continuity.
- Long-term learning memory is excluded by default; sharing it requires a separate opt-in.
- Provider terms, data retention and free-tier eligibility can differ. The app cannot guarantee permanent free use.
- Do not send passwords, identity documents, voice samples, local backups or the full memory database.

## Hosted service

No managed public cloud endpoint is currently deployed and verified. The UI must keep this option unavailable until a real service exists and its privacy, security, cost and availability behavior have been tested.

## Verification status

Code presence does not prove provider connectivity. Final acceptance requires the consolidated Android build, automated tests, APK metadata/signature checks and on-device testing with the user's own keys and provider accounts.
