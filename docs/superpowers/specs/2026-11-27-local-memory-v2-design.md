# Local memory hardening and responsiveness — design

Date: 2026-11-27

## Intent
Improve the existing encrypted local memory so private conversation history remains authenticated, existing encrypted data stays readable across format upgrades, chat UI does not synchronously wait for disk I/O, and bilingual retrieval is more useful without creating a plaintext on-disk search index.

## Goals
- Preserve compatibility with Iteration 28 AES-GCM envelope version 1.
- Authenticate envelope format metadata for new writes.
- Reject malformed or tampered data without silently resetting or overwriting it.
- Serialize memory disk operations off the Android main thread and preserve operation order.
- Keep the existing user-facing memory commands and bounded retention.
- Improve Chinese/Italian/English keyword retrieval with deterministic scoring and tests.
- Keep search indexes ephemeral in memory; no plaintext FTS sidecar or cloud sync.

## Non-goals
- Cloud sync, semantic embeddings, remote inference, account-based memory.
- Claiming Android Keystore behavior is validated on ROG Phone 7 without device access.
- Replacing the local encrypted file format with a database in this iteration.

## Approaches considered
1. **Keep synchronous file access and optimize serialization** — lowest code change, but UI can still block during encryption, fsync and migration.
2. **Encrypted SQLite / SQLCipher with FTS** — powerful query support, but adds a database/key lifecycle and migration surface; not justified before memory lifecycle is tested.
3. **Serialized background executor plus in-memory search over authenticated decrypted snapshots** — preserves the current file format and privacy boundary, moves disk work off the UI thread, and gives deterministic bilingual retrieval. Chosen.

## Three-version delivery
### Version 1 — authenticated format and compatibility
- Introduce envelope v2 with AES-GCM Additional Authenticated Data (AAD) binding the format version.
- Continue to read v1 envelopes (the Iteration 28 format) without AAD and upgrade on the next successful write.
- Validate envelope fields and decrypted root shape; fail closed.
- Add JVM tests for AAD tampering and v1 compatibility primitives.

### Version 2 — asynchronous memory I/O
- Add a process-wide single-thread memory worker so reads/writes/migrations are serialized across Activity recreation and never run on the UI thread.
- Keep LocalMemoryStore's synchronous storage API private to the worker call sites; MainActivity wraps operations in callback-based tasks.
- Guard callbacks after Activity destruction and disable conflicting send/clear operations while a memory operation is active.
- Preserve conversation ordering: user message persistence precedes context retrieval; assistant persistence is queued after generation.

### Version 3 — bilingual retrieval
- Extract a pure search/ranking helper.
- Use normalized Italian/English word tokens and Chinese overlapping bigrams.
- Score exact phrase, token overlap, and recency deterministically; de-duplicate tokens.
- Keep the search index and decrypted JSON snapshot in memory only; source content remains encrypted at rest and the cache is cleared on explicit memory clear.
- Add regression tests for Chinese/Italian mixed queries, recency ties, stop words, and empty queries.

## Constraints and security
- Android minSdk 26, Kotlin/JVM 17, existing Gradle 8.9 CI.
- Do not store plaintext index or key material in app files.
- Never replace an existing encrypted file after authentication or parsing failure.
- Keep bounded history (500 messages), facts (100), and model context budget (4,500 characters).
- User controls remain local; explicit remember/forget/clear semantics are retained.

## Acceptance criteria
- JVM unit tests cover encryption AAD, v1 compatibility primitives, serialized executor ordering, and bilingual ranking.
- Android instrumentation tests cover Keystore encryption, v1 migration, legacy plaintext migration, tamper fail-closed behavior, missing-key behavior, and clear.
- Android Debug APK and native-enabled Debug APK build successfully in GitHub Actions.
- All MainActivity memory disk operations are routed through the serialized background executor.
- No claim of real-device validation; Android Keystore and ROG Phone 7 verification remain explicit follow-up items.
