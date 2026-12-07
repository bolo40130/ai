# Personal AI DeepSeek Tutor Proxy

A Cloudflare Worker proxy for the Android v1.1 tutor client.

## Security model

- DEEPSEEK_API_KEY is a Cloudflare Worker secret. Never put it in Android resources, BuildConfig, Git, or APK files.
- APP_ACCESS_TOKEN is a separate random access token configured as a Worker secret. It is not a DeepSeek key.
- The current owner-token implementation is an engineering prototype only. It must not ship as the end-user connection experience: requiring users to enter a Worker URL or bearer token violates the product's no-setup requirement.
- Release architecture: a managed service endpoint is provisioned by the release pipeline; the Android app discovers that endpoint from its release configuration and obtains short-lived, per-installation sessions through a real attestation/authentication flow. Never embed a shared bearer token or provider key in the APK. Do not expose an unauthenticated public cost-bearing proxy.
- The final app must not ask learners to create a Cloudflare account, create a DeepSeek key, deploy a Worker, paste an endpoint, or copy/paste tokens.
- Durable Object rate limiter: 12 requests per source IP per rolling minute.
- A separate global Durable Object enforces hard daily and monthly USD spending ceilings before any provider request is sent. It reserves the full remaining 1M-token DeepSeek Flash context (after the configured output cap), including possible server-side search/fetch context, then reconciles against provider-reported prompt/completion usage from the final streaming usage chunk.
- Configure these non-secret Worker variables from the current DeepSeek pricing contract: `DAILY_BUDGET_USD`, `MONTHLY_BUDGET_USD`, `INPUT_USD_PER_MILLION_TOKENS`, and `OUTPUT_USD_PER_MILLION_TOKENS`. Set token rates to the highest applicable peak rates (including uncached input and output), not off-peak/cache-hit discounts. If any are missing or invalid, the Worker fails closed and does not send paid requests.
- If the provider stream ends without a valid usage event, the reservation is retained for the rest of that UTC billing month rather than assuming a zero-cost request. This is intentionally conservative to prevent unmetered spend.
- Request bodies, image bytes, prompts, and authorization headers are not logged or persisted by this Worker.
- Provider stream output is filtered: only assistant text and validated HTTP(S) URL citation metadata are emitted. reasoning_content, tool internals, and unrelated provider fields are discarded.

## Deploy

1. Install Node.js 22.12+.
2. Run npm install.
3. Create a random token with at least 32 characters, for example: openssl rand -hex 32.
4. Configure secrets (never commit their values):
   - npx wrangler secret put DEEPSEEK_API_KEY
   - npx wrangler secret put APP_ACCESS_TOKEN
5. Set the four budget variables listed above in the Worker environment. Choose daily/monthly ceilings and per-million-token prices from the current provider pricing contract; do not copy stale example prices.
6. Deploy with npm run deploy.
7. The release pipeline must capture the deployed Worker origin and inject it into the release build configuration. This is developer/release infrastructure, never an end-user setup step. The current app still uses a prototype manual configuration dialog; replace it with managed endpoint discovery and short-lived per-installation sessions before public release.

## Local checks

- npm test runs request-validation and token tests with Node's built-in test runner.
- npm run dev starts the local Worker.
- Add the two secrets with Wrangler for an authenticated live smoke test. Never paste secrets into source files or issue comments.

## Limits

- POST /v1/tutor/chat/completions only; HTTPS is enforced by Cloudflare at the edge.
- 4 MB JSON request cap; at most one JPEG data URL up to 1.8 MB decoded.
- Only system, user, and assistant messages; one leading system message; last message must be user.
- Fast mode disables thinking; deep mode enables thinking on deepseek-flash.
- Web-search citations are now forwarded by the worker and parsed by Android. A full production rollout still requires live provider smoke tests and deployment.
- No end-user setup screens are acceptable in the final product. The prototype configuration dialog is temporary and must be removed after managed service bootstrap is implemented.
