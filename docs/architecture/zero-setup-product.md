# Zero-Setup Product Architecture

## Non-negotiable user experience

The shipped app must be usable immediately after installation and first launch. Ordinary users must never be asked to:

- Find, create, paste, rotate, or troubleshoot API keys, proxy URLs, bearer tokens, Cloudflare account IDs, or model identifiers.
- Choose a provider, model, reasoning mode, endpoint, image format, or local model file path.
- Manually move data between chat, vocabulary, phrasebook, mistakes, camera, gallery, or speech features.
- Understand provider errors, HTTP status codes, quota mechanics, or device performance diagnostics.

Provider selection, model selection, credentials, retry, fallback, image preprocessing, speech engine selection, and learning-data extraction belong to application services. Advanced diagnostics may exist in a developer-only screen, not the normal user journey.

## Required first-launch flow

1. App checks a signed, versioned public service manifest over HTTPS.
2. App creates a random installation identity and a hardware-backed Android Keystore signing key where supported. Private keys never leave the device.
3. App enrolls automatically with the managed service. The service validates installation policy, rate limits enrollment, and issues a short-lived scoped session bound to the installation public key.
4. App renews sessions silently. Revocation, expiry, provider rotation, and service migration are handled without asking the user to paste credentials.
5. The app selects the best currently available teaching provider/model from server policy and local capability checks. User-facing controls may offer simple choices such as faster response or more detailed explanation, but not provider configuration.
6. If cloud service is unavailable, the app keeps offline learning, local speech, saved lessons, and local model functions usable. It explains the reduced capability in plain language and retries safely.

## Backend security and cost controls

- Provider keys are server-side secrets only; never compile them into the APK, BuildConfig, resources, logs, or analytics.
- The mobile client receives short-lived, scoped session credentials, not a shared permanent bearer token.
- Bind sessions to installation public keys using signed challenges; rotate and revoke sessions.
- Apply per-installation, per-IP, and global rate limits, quotas, abuse detection, request size limits, and provider spend ceilings.
- Never log prompts, images, access tokens, or provider credentials. Keep retention minimal and explicit.
- Use app attestation when available, but provide a privacy-conscious fallback for non-Play distribution without making users solve a technical challenge.
- Do not expose a public unauthenticated relay to the provider.
- The public service manifest contains endpoints and public configuration only; it must never contain secrets.

## Release gate

A release is not zero-setup complete until all of these are true:

- Fresh install requires no proxy URL, API key, access token, account ID, or model configuration.
- First successful cloud tutor request works after normal app onboarding without technical setup.
- Reinstall/session expiry renews automatically; revoked sessions fail closed and recover automatically where possible.
- Provider outage triggers a tested local fallback without losing the user's draft or selected image.
- The app clearly distinguishes offline/local and online/cloud capability without asking the user to configure providers.
- Automated tests cover enrollment, challenge signing, token expiry/rotation, rate limiting, revocation, provider fallback, and privacy-safe logging.
- A release APK is built, signed, scanned for embedded secrets, and tested on a physical Android device.

## Current implementation boundary

The device-enrollment development slice now has:
- Worker endpoints for per-installation P-256 challenge, enrollment, session refresh, and revocation.
- A Durable Object registry that consumes two-minute challenges once, stores only a SHA-256 session-token hash, and issues 30-minute sessions.
- Per-IP and per-installation enrollment limits, plus per-IP and per-installation tutor request limits.
- Android Keystore P-256 identity/signing, DER-to-P1363 conversion, encrypted short-lived session storage, and a client that renews sessions before use.
- Process-wide synchronization prevents concurrent first-launch calls from racing installation-ID creation, enrollment, session refresh, or revocation; enrollment responses are bounded and authenticated HTTP clients reject redirects.
- Existing development settings are migrated to remove the retired owner token from encrypted storage.
- Tutor requests authenticate with X-Install-Id plus a short-lived device-bound bearer session; the previous static owner bearer token is no longer accepted by this Worker path.

The Android app now fetches a signed, versioned bootstrap manifest from the repository's stable raw-content URL, verifies it against a pinned P-256 public key, and resolves the tutor Worker origin without asking the user for a proxy URL. A disabled signed bootstrap manifest is committed by default; the service remains unavailable until the operator publishes an enabled manifest through the dedicated workflow. The app caches disabled manifests and backs off transient fetch failures. The manual proxy-entry screen has been removed from the normal user journey.

Remaining acceptance items are production Worker deployment, provider/budget secret provisioning, the GitHub Actions secrets `SERVICE_MANIFEST_PRIVATE_JWK` and `TUTOR_SERVICE_BASE_URL`, publishing an enabled signed manifest, live enrollment/chat smoke tests, and physical-device validation. The manifest publishing workflow is implemented but cannot publish an enabled endpoint until those operator-side secrets and the Worker deployment exist. Ordinary app users must not be asked to configure any of these values. If managed backend hosting is not provisioned, the app states that cloud capability is unavailable rather than silently embedding a secret or claiming it works.
