import assert from "node:assert/strict";
import { test } from "node:test";
import {
  DeviceSessionRegistry,
  canonicalDeviceChallenge,
  isValidInstallId,
  sanitizeP256PublicJwk
} from "./device-enrollment.js";

const installId = "install_0123456789abcdef";

function registryHarness() {
  const values = new Map();
  const storage = {
    async get(key) { return values.get(key); },
    async put(key, value) { values.set(key, structuredClone(value)); }
  };
  return new DeviceSessionRegistry({ storage });
}

function request(path, body) {
  return new Request("https://registry" + path, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(body)
  });
}

function base64Url(bytes) {
  return Buffer.from(bytes).toString("base64url");
}

async function makeSignedChallenge(registry, pair, jwk, purpose, now = Date.now()) {
  const created = await registry.fetch(request("/challenge", {
    installId, purpose, publicKeyJwk: purpose === "enroll" ? jwk : undefined, now
  }));
  const challenge = await created.json();
  assert.equal(created.status, 200);
  const message = canonicalDeviceChallenge(
    installId, challenge.challengeId, challenge.nonce, challenge.expiresAt, purpose
  );
  const signature = await crypto.subtle.sign(
    { name: "ECDSA", hash: "SHA-256" }, pair.privateKey, new TextEncoder().encode(message)
  );
  return { challenge, signature: base64Url(signature) };
}

test("installation identifiers and P-256 public keys are strictly validated", async () => {
  assert.equal(isValidInstallId(installId), true);
  assert.equal(isValidInstallId("short"), false);
  assert.equal(isValidInstallId("bad install id with spaces"), false);
  const pair = await crypto.subtle.generateKey(
    { name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]
  );
  const jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
  assert.ok(sanitizeP256PublicJwk(jwk));
  assert.equal(sanitizeP256PublicJwk({ ...jwk, d: "private" }), null);
  assert.equal(sanitizeP256PublicJwk({ ...jwk, crv: "P-384" }), null);
});

test("enrollment requires proof of private-key possession and issues a single-use session", async () => {
  const registry = registryHarness();
  const pair = await crypto.subtle.generateKey(
    { name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]
  );
  const jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
  const { challenge, signature } = await makeSignedChallenge(registry, pair, jwk, "enroll");
  const consumed = await registry.fetch(request("/consume", {
    challengeId: challenge.challengeId, purpose: "enroll", signature, now: Date.now()
  }));
  assert.equal(consumed.status, 200);
  const replay = await registry.fetch(request("/consume", {
    challengeId: challenge.challengeId, purpose: "enroll", signature, now: Date.now()
  }));
  assert.equal(replay.status, 401);

  const tokenHash = "a".repeat(43);
  const now = Date.now();
  const issued = await registry.fetch(request("/issue", {
    tokenHash, expiresAt: now + 60_000, now
  }));
  assert.equal(issued.status, 200);
  const valid = await registry.fetch(request("/validate", { tokenHash, now }));
  assert.equal((await valid.json()).ok, true);
  const wrong = await registry.fetch(request("/validate", { tokenHash: "wrong", now }));
  assert.equal((await wrong.json()).ok, false);
  const expired = await registry.fetch(request("/validate", { tokenHash, now: now + 60_001 }));
  assert.equal((await expired.json()).ok, false);
});

test("expired challenges cannot enroll a device", async () => {
  const registry = registryHarness();
  const pair = await crypto.subtle.generateKey(
    { name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]
  );
  const jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
  const { challenge, signature } = await makeSignedChallenge(registry, pair, jwk, "enroll");
  const response = await registry.fetch(request("/consume", {
    challengeId: challenge.challengeId,
    purpose: "enroll",
    signature,
    now: challenge.expiresAt + 1
  }));
  assert.equal(response.status, 401);
});

test("a signed revoke invalidates the current device session", async () => {
  const registry = registryHarness();
  const pair = await crypto.subtle.generateKey(
    { name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]
  );
  const jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
  const first = await makeSignedChallenge(registry, pair, jwk, "enroll");
  await registry.fetch(request("/consume", {
    challengeId: first.challenge.challengeId, purpose: "enroll", signature: first.signature
  }));
  const now = Date.now();
  await registry.fetch(request("/issue", { tokenHash: "b".repeat(43), expiresAt: now + 60_000, now }));
  const revoke = await makeSignedChallenge(registry, pair, jwk, "revoke");
  const consumed = await registry.fetch(request("/consume", {
    challengeId: revoke.challenge.challengeId, purpose: "revoke", signature: revoke.signature
  }));
  assert.equal(consumed.status, 200);
  await registry.fetch(request("/mark-revoked", {}));
  const result = await registry.fetch(request("/validate", { tokenHash: "b".repeat(43), now: Date.now() }));
  assert.equal((await result.json()).ok, false);
});

test("refresh requires the installation signature and rotates the prior session hash", async () => {
  const registry = registryHarness();
  const pair = await crypto.subtle.generateKey(
    { name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]
  );
  const jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
  const enrolled = await makeSignedChallenge(registry, pair, jwk, "enroll");
  const enrollment = await registry.fetch(request("/consume", {
    challengeId: enrolled.challenge.challengeId,
    purpose: "enroll",
    signature: enrolled.signature
  }));
  assert.equal(enrollment.status, 200);

  const oldHash = "c".repeat(43);
  const newHash = "d".repeat(43);
  const now = Date.now();
  await registry.fetch(request("/issue", { tokenHash: oldHash, expiresAt: now + 60_000, now }));

  const refresh = await makeSignedChallenge(registry, pair, jwk, "refresh");
  const refreshed = await registry.fetch(request("/consume", {
    challengeId: refresh.challenge.challengeId,
    purpose: "refresh",
    signature: refresh.signature
  }));
  assert.equal(refreshed.status, 200);
  await registry.fetch(request("/issue", {
    tokenHash: newHash,
    expiresAt: now + 120_000,
    now
  }));

  const oldSession = await registry.fetch(request("/validate", { tokenHash: oldHash, now }));
  const newSession = await registry.fetch(request("/validate", { tokenHash: newHash, now }));
  assert.equal((await oldSession.json()).ok, false);
  assert.equal((await newSession.json()).ok, true);
});
