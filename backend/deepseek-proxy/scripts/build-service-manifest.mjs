import { writeFile } from "node:fs/promises";
import { buildSignedServiceManifest } from "../src/service-manifest.js";

const envelope = await buildSignedServiceManifest(process.env);
await writeFile("service-manifest.json", JSON.stringify(envelope, null, 2) + "\n", { mode: 0o644 });
const payloadBytes = Buffer.from(envelope.payload, "base64url");
const payload = JSON.parse(payloadBytes.toString("utf8"));
console.log("Signed service manifest generated. Service enabled:", payload.serviceEnabled);
