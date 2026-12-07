# Personal AI DeepSeek Tutor Proxy

A Cloudflare Worker proxy for the Android v1.1 tutor client.

## Security model

- DEEPSEEK_API_KEY is a Cloudflare Worker secret. Never put it in Android resources, BuildConfig, Git, or APK files.
- APP_ACCESS_TOKEN is a separate random access token configured as a Worker secret and entered through a future in-app connection/settings flow. It is not a DeepSeek key. Rotate it by updating the Worker secret and the app-side value.
- This private-deployment slice uses one owner-managed bearer token; it is not a multi-user account/session service and the token is not short-lived. Do not distribute this endpoint publicly until a proper pairing/session issuer is implemented.
- Durable Object rate limiter: 12 requests per source IP per rolling minute.
- Request bodies, image bytes, prompts, and authorization headers are not logged or persisted by this Worker.
- Provider stream output is filtered: only choices[0].delta.content is emitted. reasoning_content and all other provider fields are discarded.

## Deploy

1. Install Node.js 22.12+.
2. Run npm install.
3. Create a random token with at least 32 characters, for example: openssl rand -hex 32.
4. Configure secrets (never commit their values):
   - npx wrangler secret put DEEPSEEK_API_KEY
   - npx wrangler secret put APP_ACCESS_TOKEN
5. Deploy with npm run deploy.
6. Set the Android proxy base URL to the deployed Worker origin. The Android app still needs a settings/pairing UI and secure token storage before end-to-end use; the current client accepts a token provider but the app does not yet supply one.

## Local checks

- npm test runs request-validation and token tests with Node's built-in test runner.
- npm run dev starts the local Worker.
- Add the two secrets with Wrangler for an authenticated live smoke test. Never paste secrets into source files or issue comments.

## Limits

- POST /v1/tutor/chat/completions only; HTTPS is enforced by Cloudflare at the edge.
- 4 MB JSON request cap; at most one JPEG data URL up to 1.8 MB decoded.
- Only system, user, and assistant messages; one leading system message; last message must be user.
- Fast mode disables thinking; deep mode enables thinking on deepseek-flash.
- No web search/tool loop in this version.
