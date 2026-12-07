# DeepSeek Tutor Proxy API — v1

Status: Android text/image request contract drafted; backend implementation and end-to-end verification are not yet present in this repository.

## Security boundary

- Android must never contain a DeepSeek provider API key.
- The Android client calls an application-owned HTTPS proxy using a short-lived app session token.
- The proxy validates the session, user entitlement, rate limit, request size, and allowed mode before calling DeepSeek.
- Provider credentials are read from server-side secret storage only.
- Do not log authorization headers, raw uploaded images, or full private lesson text.
- Do not persist provider-side conversations; the proxy forwards stateless message arrays.
- The client does not send microphone recordings. Local ASR must first transcribe audio and let the user review the text.

## Endpoint

`POST /v1/tutor/chat/completions`

Headers:
- `Authorization: Bearer <short-lived app session token>`
- `Content-Type: application/json; charset=utf-8`
- `Accept: text/event-stream`
- `Cache-Control: no-store`

Request:
```json
{
  "mode": "fast",
  "stream": true,
  "messages": [
    {"role": "system", "content": "Tutor instructions"},
    {"role": "user", "content": "Explain this Italian sentence"}
  ]
}
```

Allowed `mode` values:
- `fast`: low-latency answer model/configuration; no extended reasoning mode.
- `deep`: reasoning-capable model/configuration. The proxy must return only the final answer content, never the provider's private reasoning trace.

## Streaming response

Return HTTP 200 and `Content-Type: text/event-stream; charset=utf-8`. Emit OpenAI-compatible content deltas:

```
data: {"choices":[{"delta":{"content":"La parola "}}]}

data: {"choices":[{"delta":{"content":"fosse..."}}]}

data: [DONE]
```

The proxy must not forward `reasoning_content`, hidden chain-of-thought, tool secrets, or internal prompts. It may emit a small documented `event: status` event for safe progress states such as `searching` or `composing`; status events must not contain private reasoning.

## Error mapping

Use ordinary HTTP status codes:
- 400 malformed or unsupported request
- 401 missing/expired session
- 403 user not authorized
- 413 request too large
- 429 rate limit/quota
- 502/503 provider unavailable

Error response body should be a small JSON object with a stable machine code and a short user-safe message. Never return provider stack traces or credentials.

## Image extension (planned, not implemented by current Android client)

The next compatible request version may add an `images` array to the user message:
```json
{
  "type": "image",
  "media_type": "image/jpeg",
  "data": "<base64 image bytes>"
}
```

The app must send images only after an explicit camera/gallery confirmation, downscale and compress before upload, enforce strict byte and pixel limits, and discard temporary image bytes after completion unless the user explicitly saves the image. The proxy must validate MIME type and decoded size and pass supported image content to the vision-capable DeepSeek model. Do not silently persist image content.

## Acceptance checklist

- [ ] HTTPS only; reject cleartext endpoints.
- [ ] Session token is short-lived and not a provider API key.
- [ ] Provider key is server-side only; scan APK and source/build config for accidental secrets.
- [ ] Fast/deep modes map to documented provider configurations.
- [ ] Deep mode never streams hidden reasoning.
- [ ] SSE supports chunking, cancellation, bounded response size, and terminal errors.
- [ ] Rate limits and request limits are enforced server-side.
- [ ] Images are opt-in and size/MIME validated before any provider call.
- [ ] Integration tests cover expiry, 401/403, 413, 429, provider outage, cancellation, and malformed SSE.


## Current provider mapping (verified against official DeepSeek API docs on 2026-12-07)

- Provider endpoint: https://api.deepseek.com/chat/completions.
- Model: deepseek-flash for text and image understanding.
- Fast mode: thinking type disabled.
- Deep mode: thinking type enabled; the proxy streams only choices[].delta.content and drops reasoning_content.
- Vision input follows standard multimodal content parts: type text and type image_url, with a JPEG data URL produced by the Android preprocessor.
- The Android client sends image content as an image_url data URL inside the user message content array. The secure proxy must validate MIME type and decoded size before forwarding it.
- DeepSeek web search can be added as a server-side tool in a later slice. It must not be enabled until the proxy can safely handle tool cycles and citation metadata.
