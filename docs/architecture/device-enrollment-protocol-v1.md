# Device-bound enrollment protocol v1

## Scope

This backend slice replaces the shared static app bearer token with per-installation, short-lived sessions. It does not yet complete the Android first-launch flow or signed service-manifest discovery.

## Device identity

- Android generates a random 128-bit installation ID and a P-256 signing key in Android Keystore.
- The private key never leaves the device.
- The public key is exported as a public-only EC JWK (kty=EC, crv=P-256, x, y).
- Installation IDs are opaque random identifiers, not hardware identifiers or account identifiers.

## Challenge and enrollment

1. POST /v1/device/challenge with installId, purpose=enroll, and the public JWK.
2. The Worker applies per-IP and per-installation rate limits and stores a random, two-minute, single-use challenge in the installation's Durable Object.
3. The response includes a canonical UTF-8 message: personal-ai-device-auth-v1, purpose, installId, challengeId, nonce, expiresAt, each separated by a newline.
4. Android signs the exact message using SHA256withECDSA and converts the Android ASN.1 DER signature into the 64-byte P-1363 r||s representation required by WebCrypto.
5. POST /v1/device/enroll with installId, challengeId, and the base64url signature.
6. The Worker verifies the signature against the stored public key, consumes the challenge, and issues a random 256-bit bearer session valid for 30 minutes. Only its SHA-256 hash is stored.

## Renewal and revocation

- Renewal obtains a fresh purpose=refresh challenge and proves possession of the existing private key. The Worker rotates the bearer token; the old token immediately stops working.
- Revocation obtains a fresh purpose=revoke challenge and signs it with the same key. The registry clears the token hash and rejects all future requests.
- Challenges expire after two minutes and are single-use.
- The session registry serializes state changes per installation using a Durable Object.
- Requests to the tutor endpoint include X-Install-Id and Authorization: Bearer <short-lived-session>.

## Security boundaries

- Provider credentials remain server-side.
- No shared permanent bearer token is required by the tutor endpoint.
- Enrollment and tutor requests fail closed if the rate limiter or device-session registry is unavailable.
- The current backend still requires service deployment and provider/budget configuration by the operator.
- The Android Keystore client, DER-to-P1363 conversion, encrypted session persistence, and automatic renewal-before-use are now implemented in this development branch.
- Identity/session operations are serialized across client instances, enrollment response bodies are bounded, authenticated tutor requests reject redirects, and legacy encrypted settings are rewritten without the retired owner token. Signed public service-manifest discovery, removal of the temporary test-URL screen, live deployment/smoke tests, and physical-device validation remain acceptance items; this code is not yet the finished zero-setup feature.