# DeepSeek Tutor Proxy API — v1

Status: Android text/image request client and Cloudflare Worker proxy source are present on the v1.1 feature branch. Automated proxy tests and Android build are queued through GitHub Actions; deployment, app-side token setup, and live provider verification remain outstanding.

## Security boundary

- Android must never contain a DeepSeek provider API key.
- The Android client calls an application-owned HTTPS proxy using an owner-managed access token.
- This first private-deployment slice uses one long-lived token that must be rotated manually. It is not a short-lived session or multi-user authentication system and must not be distributed publicly.
- Provider credentials are read from Cloudflare Worker secrets only.
- Do not log authorization headers, raw uploaded images, or full private lesson text.
- The Worker validates request roles, mode, body size, image type/size, and rate limits before calling DeepSeek.
- Provider-side conversations are not persisted; message arrays are forwarded statelessly.
- Microphone recordings are not sent. Local ASR must first transcribe audio and let the user review the text.

## Endpoint

POST /v1/tutor/chat/completions

Headers:
- Authorization: Bearer <owner-managed app access token>
- Content-Type: application/json; charset=utf-8
- Accept: text/event-stream
- Cache-Control: no-store

Request:
- mode: fast or deep
- stream: true
- messages: one leading system message, followed by user/assistant turns; final message must be user
- Image input: optional single JPEG data URL in a standard image_url content part

Fast mode maps to deepseek-flash with thinking disabled. Deep mode maps to deepseek-flash with thinking enabled.

## Streaming response

The Worker emits OpenAI-compatible content deltas and [DONE]. It forwards only choices[0].delta.content. It discards reasoning_content and all other provider fields.

## Limits and protections

- 4,000,000-byte request body limit.
- At most one JPEG image, maximum 1,800,000 decoded bytes.
- Maximum 30 messages; one system message; only system/user/assistant roles.
- Durable Object rate limit: 12 requests per source IP per rolling minute.
- HTTPS is provided by the Cloudflare edge; the Android client rejects non-HTTPS proxy base URLs.
- Provider error bodies are reduced to user-safe messages; prompts, images, and credentials are not logged.

## Current acceptance state

- [x] Android client enforces HTTPS and supports bounded text/image streaming requests.
- [x] Worker stores provider credentials as server-side secrets and requires a separate app access token.
- [x] Worker validates request size, roles, mode, JPEG data URL, and rate limit.
- [x] Fast/deep provider mapping and reasoning-content filtering implemented.
- [ ] Replace the owner-managed bearer token with a short-lived pairing/session issuer before public distribution.
- [ ] Add Android settings/pairing UI and secure token storage.
- [ ] Run proxy tests, Wrangler dry-run, Android Gradle tests/build, APK secret scan, and emulator tests.
- [ ] Deploy Worker and verify live text/image calls, cancellation, provider outage, and quota behavior.
- [ ] Physical-device validation and user-facing tutor UI remain outstanding.

DeepSeek web search is not enabled. It requires a separate safe tool-call loop and citation handling.
