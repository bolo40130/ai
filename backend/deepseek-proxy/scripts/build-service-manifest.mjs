import { webcrypto } from "node:crypto";
import { writeFile } from "node:fs/promises";

const privateJwkText = process.env.SERVICE_MANIFEST_PRIVATE_JWK;
if (!privateJwkText) throw new Error("SERVICE_MANIFEST_PRIVATE_JWK is required.");

const privateJwk = JSON.parse(privateJwkText);
if (privateJwk.kty !== "EC" || privateJwk.crv !== "P-256" ||
    typeof privateJwk.d !== "string" || typeof privateJwk.x !== "string" ||
    typeof privateJwk.y !== "string") {
  throw new Error("SERVICE_MANIFEST_PRIVATE_JWK must be a P-256 private JWK.");
}

const now = Date.now();
const rawBaseUrl = (process.env.TUTOR_SERVICE_BASE_URL || "").trim();
let tutorBaseUrl = null;
if (rawBaseUrl) {
  const url = new URL(rawBaseUrl);
  if (url.protocol !== "https:" || !url.hostname || url.username || url.password ||
      url.search || url.hash || (url.pathname !== "/" && url.pathname !== "")) {
    throw new Error("TUTOR_SERVICE_BASE_URL must be an HTTPS origin without credentials, path, query, or fragment.");
  }
  tutorBaseUrl = url.origin;
}

const minimumAppVersionCode = Number(process.env.MINIMUM_APP_VERSION_CODE || "1");
if (!Number.isSafeInteger(minimumAppVersionCode) || minimumAppVersionCode < 1) {
  throw new Error("MINIMUM_APP_VERSION_CODE must be a positive integer.");
}

const payload = {
  schemaVersion: 1,
  manifestVersion: process.env.SERVICE_MANIFEST_VERSION || String(now),
  issuedAt: now,
  expiresAt: now + 6 * 60 * 60 * 1000,
  serviceEnabled: tutorBaseUrl !== null,
  tutorBaseUrl,
  minimumAppVersionCode
};
const payloadBytes = new TextEncoder().encode(JSON.stringify(payload));
const key = await webcrypto.subtle.importKey(
  "jwk",
  privateJwk,
  { name: "ECDSA", namedCurve: "P-256" },
  false,
  ["sign"]
);
const signature = await webcrypto.subtle.sign(
  { name: "ECDSA", hash: "SHA-256" },
  key,
  payloadBytes
);
const toBase64Url = (bytes) => Buffer.from(bytes).toString("base64url");
const envelope = {
  payload: toBase64Url(payloadBytes),
  signature: toBase64Url(new Uint8Array(signature))
};
await writeFile("service-manifest.json", JSON.stringify(envelope, null, 2) + "\n", { mode: 0o644 });
console.log("Signed service manifest generated. Service enabled:", payload.serviceEnabled);
