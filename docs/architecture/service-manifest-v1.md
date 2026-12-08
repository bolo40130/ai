# Signed service manifest v1

## Bootstrap

The Android app fetches the signed manifest from the stable repository URL:

`https://raw.githubusercontent.com/bolo40130/ai/main/service-manifest.json`

The manifest is public configuration, not a credential. It contains only:
- Schema and manifest versions
- Issued-at and expiry timestamps
- Whether the managed tutor service is enabled
- The HTTPS tutor Worker origin, when enabled
- The minimum supported app version code

The Android app pins the P-256 public JWK in `ServiceManifestTrust`. It verifies the exact payload bytes with SHA-256/ECDSA before parsing or trusting any service URL. Signatures use the 64-byte WebCrypto P1363 representation. The Android verifier converts that representation to ASN.1 DER for JCA verification.

## Publishing

The `Publish signed service manifest` workflow generates a six-hour manifest and commits it to `main`. It requires repository Actions secrets:
- `SERVICE_MANIFEST_PRIVATE_JWK`: P-256 private JWK matching the public key pinned in the app. Never commit or print it.
- `TUTOR_SERVICE_BASE_URL`: HTTPS origin of the deployed tutor Worker. Leave unset only when deliberately publishing a disabled manifest.

Optional workflow input `manifest_version` provides a human-readable version label. The workflow never writes the private key into the repository or generated manifest.

If the signing key is rotated, update the public JWK pinned in the Android app and ship an app version that trusts the new key before publishing a manifest signed by it. The private key remains a server-side Actions secret.

## Client behavior

- Rejects invalid signatures, malformed payloads, expired manifests, future-issued manifests outside clock skew, unsupported schema versions, and app versions below the manifest minimum.
- Rejects non-HTTPS tutor origins, embedded credentials, query strings, fragments, and non-origin paths.
- Persists the highest accepted issue timestamp and payload digest; rejects older manifests and same-timestamp payload replacement to reduce signed-manifest rollback/replay risk.
- Does not follow redirects when fetching the bootstrap manifest.
- Caches a verified disabled manifest until it approaches expiry and backs off transient fetch failures for 30 seconds.
- When the service is disabled or unavailable, cloud requests stop before enrollment or prompt/image transmission. Local vocabulary and offline speech remain available.

## Current deployment boundary

The repository currently contains a validly signed bootstrap manifest with `serviceEnabled=false`. This intentionally keeps cloud requests disabled until the Worker is deployed and the operator publishes an enabled manifest. The publishing workflow is code-complete, but its required Actions secrets and production Worker deployment have not been provisioned in this development environment. The feature must not be described as live cloud service discovery until an enabled manifest is published and a live enrollment/chat smoke test succeeds.
