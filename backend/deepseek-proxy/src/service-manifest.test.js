import assert from "node:assert/strict";
import { test } from "node:test";
import { webcrypto } from "node:crypto";
import { buildSignedServiceManifest } from "./service-manifest.js";

async function signingKeyPair() {
  const pair = await webcrypto.subtle.generateKey(
    { name: "ECDSA", namedCurve: "P-256" },
    true,
    ["sign", "verify"]
  );
  return {
    privateJwk: await webcrypto.subtle.exportKey("jwk", pair.privateKey),
    publicKey: pair.publicKey
  };
}

test("builds a verifiable disabled manifest when no tutor origin is configured", async () => {
  const pair = await signingKeyPair();
  const envelope = await buildSignedServiceManifest({
    SERVICE_MANIFEST_PRIVATE_JWK: JSON.stringify(pair.privateJwk),
    SERVICE_MANIFEST_VERSION: "test-offline",
    MINIMUM_APP_VERSION_CODE: "11"
  }, 1_800_000_000_000);
  const payloadBytes = Buffer.from(envelope.payload, "base64url");
  const signature = Buffer.from(envelope.signature, "base64url");
  assert.equal(signature.length, 64);
  assert.equal(await webcrypto.subtle.verify(
    { name: "ECDSA", hash: "SHA-256" },
    pair.publicKey,
    signature,
    payloadBytes
  ), true);
  const payload = JSON.parse(payloadBytes.toString("utf8"));
  assert.equal(payload.serviceEnabled, false);
  assert.equal(payload.tutorBaseUrl, null);
  assert.equal(payload.minimumAppVersionCode, 11);
  assert.equal(payload.expiresAt - payload.issuedAt, 6 * 60 * 60 * 1000);
});

test("enables only a valid HTTPS tutor origin", async () => {
  const pair = await signingKeyPair();
  const envelope = await buildSignedServiceManifest({
    SERVICE_MANIFEST_PRIVATE_JWK: JSON.stringify(pair.privateJwk),
    TUTOR_SERVICE_BASE_URL: "https://tutor.example",
    MINIMUM_APP_VERSION_CODE: "1"
  }, 1_800_000_000_000);
  const payload = JSON.parse(Buffer.from(envelope.payload, "base64url").toString("utf8"));
  assert.equal(payload.serviceEnabled, true);
  assert.equal(payload.tutorBaseUrl, "https://tutor.example");
});

test("rejects insecure or path-bearing tutor service URLs", async () => {
  const pair = await signingKeyPair();
  for (const url of [
    "http://tutor.example",
    "https://user:pass@tutor.example",
    "https://tutor.example/path",
    "https://tutor.example?token=secret"
  ]) {
    await assert.rejects(() => buildSignedServiceManifest({
      SERVICE_MANIFEST_PRIVATE_JWK: JSON.stringify(pair.privateJwk),
      TUTOR_SERVICE_BASE_URL: url
    }));
  }
});

test("refuses to publish without a valid signing key", async () => {
  await assert.rejects(() => buildSignedServiceManifest({}), /SERVICE_MANIFEST_PRIVATE_JWK/);
  await assert.rejects(() => buildSignedServiceManifest({
    SERVICE_MANIFEST_PRIVATE_JWK: JSON.stringify({ kty: "RSA", d: "x" })
  }), /P-256/);
});
