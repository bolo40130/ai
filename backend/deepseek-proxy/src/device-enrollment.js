const CHALLENGE_TTL_MS = 2 * 60 * 1000;
const SESSION_TTL_MS = 30 * 60 * 1000;
const MAX_BODY_BYTES = 16 * 1024;
const INSTALL_ID_PATTERN = /^[A-Za-z0-9_-]{16,64}$/;
const BASE64URL_PATTERN = /^[A-Za-z0-9_-]+$/;

function json(status, body) {
  return Response.json(body, {
    status,
    headers: { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" }
  });
}

export function isValidInstallId(value) {
  return typeof value === "string" && INSTALL_ID_PATTERN.test(value);
}

function decodeBase64Url(value) {
  if (typeof value !== "string" || !BASE64URL_PATTERN.test(value)) {
    throw new Error("invalid_base64url");
  }
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const padded = normalized + "=".repeat((4 - normalized.length % 4) % 4);
  const binary = atob(padded);
  return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}

function encodeBase64Url(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

export function sanitizeP256PublicJwk(value) {
  if (!value || typeof value !== "object" || Array.isArray(value) ||
      value.kty !== "EC" || value.crv !== "P-256" ||
      typeof value.x !== "string" || typeof value.y !== "string" ||
      value.d !== undefined) return null;
  try {
    if (decodeBase64Url(value.x).length !== 32 || decodeBase64Url(value.y).length !== 32) return null;
  } catch {
    return null;
  }
  return { kty: "EC", crv: "P-256", x: value.x, y: value.y, ext: true };
}

function constantTimeStringMatch(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  let diff = a.length ^ b.length;
  const length = Math.max(a.length, b.length);
  for (let i = 0; i < length; i++) diff |= (a.charCodeAt(i) || 0) ^ (b.charCodeAt(i) || 0);
  return diff === 0;
}

export function samePublicKey(a, b) {
  return !!a && !!b && a.kty === b.kty && a.crv === b.crv && a.x === b.x && a.y === b.y;
}

export function canonicalDeviceChallenge(installId, challengeId, nonce, expiresAt, purpose) {
  return ["personal-ai-device-auth-v1", purpose, installId, challengeId, nonce, String(expiresAt)].join("\n");
}

export async function sha256Base64Url(value) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return encodeBase64Url(new Uint8Array(digest));
}

async function verifyDeviceSignature(publicJwk, message, signatureText) {
  let signature;
  try { signature = decodeBase64Url(signatureText); } catch { return false; }
  // Android's ECDSA signature is converted to the WebCrypto P1363 r||s representation.
  if (signature.length !== 64) return false;
  try {
    const key = await crypto.subtle.importKey(
      "jwk", publicJwk, { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]
    );
    return await crypto.subtle.verify(
      { name: "ECDSA", hash: "SHA-256" }, key, signature, new TextEncoder().encode(message)
    );
  } catch {
    return false;
  }
}

async function readJsonBounded(request) {
  const announced = Number(request.headers.get("content-length") || 0);
  if (announced > MAX_BODY_BYTES) return { error: "request_too_large", status: 413 };
  if (!request.body) return { error: "empty_body", status: 400 };
  const reader = request.body.getReader();
  const chunks = [];
  let total = 0;
  try {
    while (true) {
      const part = await reader.read();
      if (part.done) break;
      total += part.value.byteLength;
      if (total > MAX_BODY_BYTES) {
        await reader.cancel();
        return { error: "request_too_large", status: 413 };
      }
      chunks.push(part.value);
    }
  } finally {
    reader.releaseLock();
  }
  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  try {
    return { value: JSON.parse(new TextDecoder().decode(bytes)) };
  } catch {
    return { error: "invalid_json", status: 400 };
  }
}

async function checkEnrollmentRateLimit(env, ip, installId) {
  if (!env.RATE_LIMITER) return false;
  try {
    const keys = ["device-ip:" + ip, "device-install:" + installId];
    for (const key of keys) {
      const limiter = env.RATE_LIMITER.get(env.RATE_LIMITER.idFromName(key));
      const response = await limiter.fetch("https://rate-limit/check");
      if (response.status === 429) return false;
      if (!response.ok) return false;
    }
    return true;
  } catch {
    return false;
  }
}

function registryFor(env, installId) {
  if (!env.DEVICE_SESSIONS) return null;
  return env.DEVICE_SESSIONS.get(env.DEVICE_SESSIONS.idFromName(installId));
}

async function registryPost(stub, path, body) {
  return stub.fetch("https://device-registry" + path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body)
  });
}

export async function authenticateDeviceSession(env, installId, token) {
  if (!isValidInstallId(installId) || typeof token !== "string" ||
      token.length < 40 || token.length > 128) return false;
  const stub = registryFor(env, installId);
  if (!stub) return false;
  const tokenHash = await sha256Base64Url(token);
  try {
    const response = await registryPost(stub, "/validate", { tokenHash, now: Date.now() });
    if (!response.ok) return false;
    const value = await response.json();
    return value.ok === true;
  } catch {
    return false;
  }
}

export async function handleDeviceEnrollment(request, env, url) {
  const path = url.pathname;
  const purposes = new Set(["enroll", "refresh", "revoke"]);
  if (!["/v1/device/challenge", "/v1/device/enroll", "/v1/device/refresh", "/v1/device/revoke"].includes(path)) {
    return null;
  }
  if (request.method !== "POST") return json(405, { error: "method_not_allowed" });
  if (!env.DEVICE_SESSIONS || !env.RATE_LIMITER) {
    return json(503, { error: "device_auth_not_configured" });
  }
  const parsed = await readJsonBounded(request);
  if (parsed.error) return json(parsed.status, { error: parsed.error });
  const body = parsed.value;
  const installId = body?.installId;
  if (!isValidInstallId(installId)) return json(400, { error: "invalid_install_id" });
  const ip = request.headers.get("CF-Connecting-IP") || "unknown";
  if (!(await checkEnrollmentRateLimit(env, ip, installId))) {
    return json(429, { error: "device_enrollment_rate_limited" });
  }
  const stub = registryFor(env, installId);
  if (!stub) return json(503, { error: "device_auth_not_configured" });

  if (path === "/v1/device/challenge") {
    const purpose = body.purpose;
    if (!purposes.has(purpose)) return json(400, { error: "invalid_challenge_purpose" });
    const publicKeyJwk = purpose === "enroll" ? sanitizeP256PublicJwk(body.publicKeyJwk) : null;
    if (purpose === "enroll" && !publicKeyJwk) return json(400, { error: "invalid_public_key" });
    const response = await registryPost(stub, "/challenge", { purpose, publicKeyJwk, now: Date.now() });
    const value = await response.json().catch(() => ({}));
    return json(response.status, value);
  }

  const challengeId = body.challengeId;
  const signature = body.signature;
  if (typeof challengeId !== "string" || challengeId.length > 80 ||
      typeof signature !== "string" || signature.length > 100) {
    return json(400, { error: "invalid_signed_challenge" });
  }
  const purpose = path.endsWith("/enroll") ? "enroll" : path.endsWith("/refresh") ? "refresh" : "revoke";
  const consumed = await registryPost(stub, "/consume", {
    challengeId, purpose, signature, now: Date.now()
  });
  const verified = await consumed.json().catch(() => ({}));
  if (!consumed.ok || verified.ok !== true) return json(consumed.status || 401, { error: verified.error || "challenge_verification_failed" });

  if (purpose === "revoke") {
    const revoked = await registryPost(stub, "/mark-revoked", {});
    return json(revoked.ok ? 200 : 503, revoked.ok ? { revoked: true } : { error: "revoke_failed" });
  }

  const tokenBytes = crypto.getRandomValues(new Uint8Array(32));
  const sessionToken = encodeBase64Url(tokenBytes);
  tokenBytes.fill(0);
  const expiresAt = Date.now() + SESSION_TTL_MS;
  const tokenHash = await sha256Base64Url(sessionToken);
  const issued = await registryPost(stub, "/issue", { tokenHash, expiresAt, now: Date.now() });
  if (!issued.ok) return json(503, { error: "session_issue_failed" });
  return json(200, {
    sessionToken,
    tokenType: "Bearer",
    expiresAt,
    refreshAfter: Math.floor(SESSION_TTL_MS * 0.7)
  });
}

export class DeviceSessionRegistry {
  constructor(ctx) {
    this.ctx = ctx;
    this.queue = Promise.resolve();
  }

  async fetch(request) {
    const run = async () => {
      const path = new URL(request.url).pathname;
      let body = {};
      try { body = await request.json(); } catch { return json(400, { error: "invalid_json" }); }
      const state = await this.ctx.storage.get("device_state") || {
        installId: null, publicKeyJwk: null, challenges: {}, tokenHash: null, expiresAt: 0, revoked: false
      };
      const now = Number.isSafeInteger(body.now) ? body.now : Date.now();

      if (path === "/challenge") {
        if (!purposesSafe(body.purpose)) return json(400, { error: "invalid_challenge_purpose" });
        if (body.purpose === "enroll") {
          const supplied = sanitizeP256PublicJwk(body.publicKeyJwk);
          if (!supplied) return json(400, { error: "invalid_public_key" });
          if (state.publicKeyJwk && !samePublicKey(state.publicKeyJwk, supplied)) {
            return json(409, { error: "installation_key_already_registered" });
          }
          body.publicKeyJwk = supplied;
        } else if (!state.publicKeyJwk || state.revoked) {
          return json(401, { error: "installation_not_registered" });
        }
        for (const [id, challenge] of Object.entries(state.challenges)) {
          if (challenge.expiresAt <= now) delete state.challenges[id];
        }
        if (Object.keys(state.challenges).length >= 4) return json(429, { error: "too_many_pending_challenges" });
        const challengeId = encodeBase64Url(crypto.getRandomValues(new Uint8Array(18)));
        const nonce = encodeBase64Url(crypto.getRandomValues(new Uint8Array(32)));
        const expiresAt = now + CHALLENGE_TTL_MS;
        if (state.installId && state.installId !== body.installId) return json(409, { error: "installation_identity_mismatch" });
        state.installId = body.installId;
        const challenge = { purpose: body.purpose, nonce, expiresAt };
        if (body.purpose === "enroll") challenge.publicKeyJwk = body.publicKeyJwk;
        state.challenges[challengeId] = challenge;
        await this.ctx.storage.put("device_state", state);
        return json(200, {
          challengeId, nonce, expiresAt,
          message: canonicalDeviceChallenge(this.ctx.id?.name || "", challengeId, nonce, expiresAt, body.purpose)
        });
      }

      if (path === "/consume") {
        const challenge = state.challenges[body.challengeId];
        if (!challenge || challenge.purpose !== body.purpose || challenge.expiresAt <= now) {
          return json(401, { error: "challenge_expired_or_invalid" });
        }
        const installId = state.installId || "";
        const publicKeyJwk = challenge.publicKeyJwk || state.publicKeyJwk;
        const message = canonicalDeviceChallenge(installId, body.challengeId, challenge.nonce, challenge.expiresAt, challenge.purpose);
        const valid = await verifyDeviceSignature(publicKeyJwk, message, body.signature);
        delete state.challenges[body.challengeId];
        if (!valid) {
          await this.ctx.storage.put("device_state", state);
          return json(401, { error: "invalid_device_signature" });
        }
        if (challenge.purpose === "enroll") {
          if (state.publicKeyJwk && !samePublicKey(state.publicKeyJwk, publicKeyJwk)) {
            await this.ctx.storage.put("device_state", state);
            return json(409, { error: "installation_key_already_registered" });
          }
          state.publicKeyJwk = publicKeyJwk;
          state.revoked = false;
        }
        await this.ctx.storage.put("device_state", state);
        return json(200, { ok: true });
      }

      if (path === "/issue") {
        if (!state.publicKeyJwk || state.revoked ||
            typeof body.tokenHash !== "string" || body.tokenHash.length !== 43 || !BASE64URL_PATTERN.test(body.tokenHash) ||
            !Number.isSafeInteger(body.expiresAt) || body.expiresAt <= now ||
            body.expiresAt > now + SESSION_TTL_MS + 5000) {
          return json(409, { error: "session_cannot_be_issued" });
        }
        state.tokenHash = body.tokenHash;
        state.expiresAt = body.expiresAt;
        await this.ctx.storage.put("device_state", state);
        return json(200, { ok: true });
      }

      if (path === "/validate") {
        return json(200, {
          ok: !!state.publicKeyJwk && !state.revoked &&
            typeof body.tokenHash === "string" &&
            constantTimeStringMatch(body.tokenHash, state.tokenHash) &&
            Number.isSafeInteger(state.expiresAt) && state.expiresAt > now
        });
      }

      if (path === "/mark-revoked") {
        state.revoked = true;
        state.tokenHash = null;
        state.expiresAt = 0;
        state.challenges = {};
        await this.ctx.storage.put("device_state", state);
        return json(200, { ok: true });
      }

      return json(404, { error: "not_found" });
    };
    const result = this.queue.then(run, run);
    this.queue = result.then(() => undefined, () => undefined);
    return result;
  }
}

function purposesSafe(value) {
  return value === "enroll" || value === "refresh" || value === "revoke";
}
