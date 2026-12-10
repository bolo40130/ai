# DeepSeek Tutor Proxy API — v1

Status: Android tutor integration and Cloudflare Worker source are implemented on this feature branch. Proxy tests and Wrangler dry-run have passed on the preceding revision. Android debug/unit/instrumentation APK compilation also passed on that revision; the latest provider-error handling change is awaiting a fresh Android CI run. The Worker is not deployed and no live provider call has been made.

## Security boundary

- The DeepSeek provider API key exists only as the Cloudflare Worker secret `DEEPSEEK_API_KEY`; it is never packaged in Android.
- Android stores the separate owner-managed `APP_ACCESS_TOKEN` locally using Android Keystore AES-256-GCM and AtomicFile. It is not a short-lived session or multi-user login.
- The owner-managed token must be rotated manually. This private-deployment approach is not suitable for public APK distribution.
- The Worker does not log or persist authorization headers, prompts, or image bytes. Provider calls are stateless.
- Microphone recordings are not uploaded. Local ASR transcribes audio first; the user reviews and sends text.
- A photo is sent only after the user chooses it and submits the chat message. A selected photo is never silently routed to Cloudflare or local text inference.

## Endpoint

`POST /v1/tutor/chat/completions`

Headers:
- `Authorization: Bearer <owner-managed app access token>`
- `Content-Type: application/json; charset=utf-8`
- `Accept: text/event-stream`
- `Cache-Control: no-store`

Request:
- `mode`: `fast` or `deep`
- `stream`: `true`
- `messages`: one leading system message, followed by user/assistant turns; final message must be user
- Optional image: one JPEG data URL in a standard `image_url` content part

Fast mode maps to `deepseek-flash` with thinking disabled. Deep mode enables thinking.

## Server-side web tools and citations

The Worker declares DeepSeek's `deepseek_web_search` and `deepseek_read_url` tools. The model decides whether a question needs a web search or URL reading. Deep mode can use DeepSeek's multi-step deep-thinking search. The Android app does not execute provider tool calls.

The Worker filters upstream SSE and forwards only answer text and sanitized HTTP(S) URL citation metadata. It drops `reasoning_content`, server tool-call internals, encrypted page payloads, and other provider fields. The app displays returned citations as clickable source links. Provider keepalive comments are forwarded to prevent idle timeouts; provider generation errors are converted to safe app errors rather than false successful completion.

## Image handling

- Gallery picker supports common image formats, then decodes locally with source-pixel bounds and EXIF orientation handling.
- The app converts the selected image to JPEG, maximum 1600 px long edge and 1.8 MB, before upload.
- The original photo is not stored by the tutor feature. Prepared bytes are cleared on success, error, cancellation, and Activity teardown.
- Direct in-app camera capture and thumbnail preview remain future improvements.

## Limits and protections

- 4,000,000-byte request body limit.
- At most one JPEG image, maximum 1,800,000 decoded bytes.
- Maximum 30 messages; one system message; only system/user/assistant roles.
- Durable Object rate limit: 12 requests per source IP per rolling minute.
- HTTPS-only proxy URL; the app rejects cleartext endpoints, embedded credentials, query strings, and full API endpoint URLs.
- Provider errors are normalized to user-safe messages.
- Citations are restricted to HTTP(S), bounded in count and title length.
- No prompts, image bytes, or authorization headers are logged.

## Current acceptance state

- [x] Android chat is wired to DeepSeek with fast/deep selection, streaming, stop, error handling, and text-only local fallback.
- [x] Proxy URL and app access token settings UI; token encrypted with Android Keystore AES-256-GCM.
- [x] Gallery photo import, bounds-checked decode, EXIF rotation, JPEG preprocessing, explicit send action, and image byte cleanup.
- [x] DeepSeek web search and URL reading enabled server-side; safe citation metadata reaches the chat UI.
- [x] Worker request validation, separate server-side secrets, Durable Object rate limiting, SSE reasoning filter, safe error mapping, and cancellation propagation.
- [x] Proxy unit tests and Wrangler dry-run passed on the current proxy revision.
- [x] Android `testDebugUnitTest`, `assembleDebug`, and `assembleDebugAndroidTest` passed on commit `21aeea1`; latest client error-handling patch is awaiting revalidation.
- [ ] Run Android instrumentation tests on an emulator and validate secure storage on a physical device.
- [ ] Add APK secret scanning and inspect the generated APK.
- [ ] Deploy the Worker and configure Cloudflare secrets; perform live text, image, search, cancellation, outage, and quota tests.
- [ ] Replace the owner-managed token with short-lived pairing/session authentication before any public distribution.
- [ ] Verify on the user's ASUS ROG Phone 7; CI compilation is not a physical-device test.

The v1.1 feature branch does not alter the 1.0 stable branch.