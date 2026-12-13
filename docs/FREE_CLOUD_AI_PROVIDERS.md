# Free cloud AI providers: implementation notes

## Current implementation state

- `CloudProviderSettingsStore` stores personal Gemini, Groq, and DeepSeek API keys in an app-private file encrypted with an Android Keystore AES-256-GCM key.
- Provider enablement, preferred provider, and local-fallback preference are stored separately from credentials.
- No API key is bundled in the APK. No server, proxy, or automatic shared credential is assumed.
- Saving a key does not enable a provider and does not send a request.
- This commit adds the secure settings foundation only. It does not yet expose the settings UI or claim that provider connectivity works.

## Provider integration rules

| Provider | API family | Default model in settings |
|---|---|---|
| Google Gemini | Gemini generateContent / streamGenerateContent | gemini-3.8-flash |
| Groq | OpenAI-compatible chat completions | openai/gpt-oss-120b |
| DeepSeek | OpenAI-compatible chat completions | deepseek-flash |

Provider model availability and free quotas can change. The app must not describe a provider as free, connected, or available until a live test succeeds and current provider terms are checked.

## Planned user experience

1. A provider card has an explicit enable switch, API-key setup action, and connection-test action.
2. API keys are entered by the user and encrypted locally. The UI must never display the saved key in full.
3. Automatic hosted routing is a separate future capability. It remains hidden/disabled until an actual hosted endpoint is deployed, secured, and tested. No personal API key is to be embedded in the APK.
4. If enabled cloud providers fail, use the local model only when local fallback is enabled.
5. Cloud requests are opt-in. Show which provider will receive the current prompt before first use, and never silently upload private memory or attachments.

## Security notes

- The credential file is app-private and encrypted with AES-256-GCM.
- Android Keystore protects the encryption key; app uninstall/device credential reset may make stored credentials unrecoverable.
- Direct BYOK requests expose the API key only to the selected provider over HTTPS. Do not log request headers, keys, or full sensitive prompts.
- This personal-app design is not a substitute for a server-side credential broker in a public multi-user release.
