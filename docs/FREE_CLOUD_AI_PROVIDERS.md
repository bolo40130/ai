# Cloud AI providers: implementation and operating rules

## Implemented in this branch

- CloudProviderSettingsStore stores Gemini, Groq and DeepSeek API keys in an app-private file encrypted with Android Keystore AES-256-GCM.
- CloudProviderClient performs HTTPS streaming chat requests directly to the selected provider. Gemini accepts text and JPEG image input; Groq and DeepSeek are text-only in this version.
- CloudProvidersActivity provides API-key entry, model-name editing, enable/disable, preferred-provider selection, connection testing and deletion.
- A provider is not used until its key is saved and its enable switch is explicitly confirmed. The first enable and every manual connection test warn that the provider may charge or consume quota.
- Long-term learning memory sharing is off by default and has a separate opt-in. Recent conversation context may still be included to answer the current turn.
- Local Qwen fallback is on by default and can be disabled. Cloud failure never triggers a second cloud provider automatically.
- The auto-hosted service card is informational and unavailable until a real public service has been deployed and verified.
- No API key is bundled in the APK. Saving a key does not enable a provider or send a request.

## Provider endpoints and default models

| Provider | API family | Default model |
|---|---|---|
| Google Gemini | Gemini streamGenerateContent | gemini-3.8-flash |
| Groq | OpenAI-compatible chat completions | openai/gpt-oss-120b |
| DeepSeek | OpenAI-compatible chat completions | deepseek-flash |

Model IDs, availability, pricing and free quotas can change. A successful connection test proves only that the selected key and model can return a response at that moment; it does not prove that the account has free or unlimited usage.

## User privacy and billing

- Direct BYOK requests go to the selected provider over HTTPS. Do not log request headers, keys, full sensitive prompts or Gemini's key-bearing request URL.
- The app warns users that provider-side billing and quota rules apply. It cannot guarantee that an account is on a free tier or prevent provider-side charges.
- Long-term memory is not attached unless the user enables the dedicated setting. Users should not send passwords, identity documents or other sensitive material.
- Gemini images are uploaded only when the user explicitly sends a selected image while Gemini is enabled. Groq and DeepSeek do not receive that image in this version.
- If a cloud request fails, only the local model may be attempted automatically, and only when local fallback is enabled and the local model is ready.
- This personal-app design is not a substitute for a server-side credential broker in a public multi-user release.

## Remaining verification

This branch still requires one consolidated Android build, automated tests, APK metadata/signature checks and device testing. Code presence alone is not proof of runtime success.
