# Implementation plan — local memory v2 (Iterations 29–31)

Spec: `docs/superpowers/specs/2026-11-27-local-memory-v2-design.md`

## Global constraints
- Work only on `iteration-29-to-31-memory-v2`; never commit directly to main.
- Keep the Iteration 28 encrypted-file store and compatibility.
- Each version is a distinct implementation commit. Superseded/cancelled workflow runs are not treated as validation; the final head must pass the full cumulative CI suite.
- No plaintext persistent index; no cloud dependency.
- Final verification requires Android Debug build/unit tests and native-enabled build.

## Task 1 — Version 1: authenticated envelope and compatibility
Files: `MemoryCrypto.kt`, `LocalMemoryStore.kt`, `MemoryCryptoTest.kt`.
- Add optional AAD to AES-GCM encrypt/decrypt.
- New writes use envelope v2 and AAD bound to the v2 format marker.
- Reads accept v1 (no AAD) and v2 (AAD); reject unknown versions, malformed IV/ciphertext and malformed root structures.
- Add tests for AAD mismatch, valid v1 no-AAD round trip, v2 authenticated round trip, tamper detection and envelope-version rejection.
- Commit as `security(memory): authenticate encrypted envelope metadata`.

## Task 2 — Version 2: serialized asynchronous memory access
Files: `LocalMemoryStore.kt`, `MainActivity.kt`, tests as needed.
- Add one single-thread executor owned by LocalMemoryStore, callback APIs and close().
- Keep synchronous methods internal for executor use only; callbacks return on the main executor.
- Route startup history/context, send/remember/forget, model context and memory management through async APIs.
- Ensure user turn is durably queued before context is fetched; assistant turns are queued after generation.
- Ignore callbacks after Activity destruction; do not shut down the process-wide worker during Activity recreation.
- Commit as `perf(memory): move encrypted storage off the UI thread`.

## Task 3 — Version 3: bilingual retrieval
Files: new `MemorySearch.kt`, `LocalMemoryStore.kt`, `MemorySearchTest.kt`.
- Extract normalization/tokenization/scoring from LocalMemoryStore.
- Chinese uses overlapping bigrams; Italian/English use normalized word tokens; duplicate query tokens do not inflate scores.
- Rank phrase matches, token overlap and recency deterministically.
- Search only decrypted in-memory messages/facts; do not persist indexes.
- Preserve recent-turn behavior and context character budget.
- Commit as `feat(memory): improve bilingual local recall ranking`.

## Verification
- Run `testDebugUnitTest assembleDebug --no-daemon` on the final head via GitHub Actions.
- Run `connectedDebugAndroidTest` on an API 35 emulator for Android Keystore, migration, tamper and clear behavior.
- Run native-enabled JNI workflow for final head.
- Review final diff for callback ordering, lifecycle races, encryption compatibility and accidental plaintext persistence.
- Report CI results and clearly state that ROG Phone 7 / Android Keystore physical-device testing was not performed.


## Task 4 — Portable encrypted backup foundation
- [x] Add an Android-Keystore-independent PBKDF2-HMAC-SHA256 + AES-GCM file envelope.
- [x] Authenticate the full backup header and bound accepted KDF parameters and archive sizes.
- [x] Decrypt to a temporary file and publish only after GCM authentication succeeds.
- [x] Add portable snapshot export/import APIs that revalidate and re-encrypt memory with the destination device's Keystore key.
- [ ] Package memory, vocabulary, voice references, and profile metadata into a versioned archive.
- [ ] Add SAF create/open flows, password confirmation, restore staging, rollback and Android instrumentation coverage.
- [ ] Verify cross-device restore, wrong-password rejection, corrupt archive rollback, and interrupted restore recovery.


## Task 4 — Portable encrypted backup
- [x] Add an Android-Keystore-independent PBKDF2-HMAC-SHA256 + AES-GCM file envelope.
- [x] Authenticate the full backup header and bound accepted KDF parameters and archive sizes.
- [x] Decrypt to a temporary file and publish only after GCM authentication succeeds.
- [x] Add validated memory snapshot export/import and re-encrypt restored data with the destination device's Keystore key.
- [x] Package memory, vocabulary, original/prepared voice samples, 192-d embeddings and profile metadata into a versioned archive.
- [x] Stage and verify restored voice assets before replacing profile files; rollback profile files, preferences and memory on handled failures.
- [ ] Add SAF create/open flows and password entry; do not persist the backup password.
- [x] Add Android instrumentation tests for end-to-end memory/vocabulary/voice-asset backup restore and wrong-password non-mutation.
- [ ] Add malformed ZIP, injected mid-commit failure rollback, and interrupted-process recovery tests.
- [ ] Verify cross-device restore and interrupted-process recovery on physical Android devices.
- Model weights are intentionally excluded; they are reproducible downloads and too large for routine personal backups.


## Task 5 — Voice clone language correctness
- [x] Keep separate zh / it / mix speaker embeddings and select the profile from each speech segment.
- [x] Use the pinned upstream ZONOS3 text normalizer with the correct Mandarin (cmn) or Italian (it) grammar before prompt construction.
- [x] Preserve mixed-script segments without forcing one language grammar.
- [ ] Validate pronunciation and similarity with controlled Mandarin, Italian and mixed-language samples on ROG Phone 7.
