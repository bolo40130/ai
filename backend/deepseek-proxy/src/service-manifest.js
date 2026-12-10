function encodeBase64Url(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function parseTutorOrigin(rawValue) {
  const raw = typeof rawValue === "string" ? rawValue.trim() : "";
  if (!raw) return null;
  const url = new URL(raw);
  if (url.protocol !== "https:" || !url.hostname || url.username || url.password ||
      url.search || url.hash || (url.pathname !== "/" && url.pathname !== "")) {
    throw new Error("TUTOR_SERVICE_BASE_URL must be an HTTPS origin without credentials, path, query, or fragment.");
  }
  return url.origin;
}

export async function buildSignedServiceManifest(env, now = Date.now()) {
  const privateJwkText = env?.SERVICE_MANIFEST_PRIVATE_JWK;
  if (typeof privateJwkText !== "string" || !privateJwkText) {
    throw new Error("SERVICE_MANIFEST_PRIVATE_JWK is required.");
  }
  const privateJwk = JSON.parse(privateJwkText);
  if (privateJwk.kty !== "EC" || privateJwk.crv !== "P-256" ||
      typeof privateJwk.d !== "string" || typeof privateJwk.x !== "string" ||
      typeof privateJwk.y !== "string") {
    throw new Error("SERVICE_MANIFEST_PRIVATE_JWK must be a P-256 private JWK.");
  }

  const tutorBaseUrl = parseTutorOrigin(env.TUTOR_SERVICE_BASE_URL);
  const minimumAppVersionCode = Number(env.MINIMUM_APP_VERSION_CODE || "1");
  if (!Number.isSafeInteger(minimumAppVersionCode) || minimumAppVersionCode < 1) {
    throw new Error("MINIMUM_APP_VERSION_CODE must be a positive integer.");
  }
  const manifestVersion = String(env.SERVICE_MANIFEST_VERSION || now);
  if (!manifestVersion.trim() || manifestVersion.length > 80) {
    throw new Error("SERVICE_MANIFEST_VERSION must contain 1–80 characters.");
  }

  const payload = {
    schemaVersion: 1,
    manifestVersion,
    issuedAt: now,
    expiresAt: now + 6 * 60 * 60 * 1000,
    serviceEnabled: tutorBaseUrl !== null,
    tutorBaseUrl,
    minimumAppVersionCode
  };
  const payloadBytes = new TextEncoder().encode(JSON.stringify(payload));
  const key = await crypto.subtle.importKey(
    "jwk",
    privateJwk,
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign(
    { name: "ECDSA", hash: "SHA-256" },
    key,
    payloadBytes
  );
  return {
    payload: encodeBase64Url(payloadBytes),
    signature: encodeBase64Url(new Uint8Array(signature))
  };
}
