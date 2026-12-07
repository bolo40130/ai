# Unified v1.0 + v1.1 Product Integration Plan

## Product outcome
Deliver one polished Chinese–Italian AI learning app. The final integrated app combines the stable v1.0 learning foundation with v1.1 DeepSeek tutoring and image teaching, plus the revised home and a real hands-free voice conversation experience.

This document unifies product scope and integration order. It does not authorize blind merging of divergent branches or marking unverified features complete.

## Source branches at planning checkpoint (2026-12-07)
- v1.0 integration line: `fix/cloud-ai-usage-fallback-v1` at `98dcf34c6d5237e6ea5cb6c7336b422c6d959fd6`.
- v1.0 navigation/ASR repair: `fix/v1-navigation-dialog-stack` at `ae20ab9d8db82a601bae93d2de6de49af1b52f05`; PR #92 targets the v1.0 integration line.
- v1.1 branch: `feature/v1.1-deepseek-vision-teaching`.
- The v1.1 branch is 93 commits ahead and 12 commits behind the v1.0 integration line at this checkpoint. The branches diverged from `bd98546981074c17ae76bd4caa25000906e9e613`. MainActivity has overlapping edits, so integration must be deliberate and tested.

## Shared foundation (reuse, do not duplicate)
- Existing A1–B2 vocabulary, high-frequency sentence patterns, review queue, mistakes, learner progress and encrypted learning storage.
- Existing local Whisper ASR, local TTS, model/resource manager, offline chat, backup/privacy boundaries and Cloudflare/local modes.
- Reuse the existing learning store and model scheduler. Do not create a second vocabulary database, second mistakes system, or parallel model-residency manager.

## Unified home and navigation
- Conversation is the primary home, with a compact header, one prominent real-time voice entry, recent conversation and a clean text composer.
- Remove the row of secondary controls below the chat composer (standalone ASR, read-aloud, streaming toggle). Put configuration and one-off utilities in Tools.
- Bottom navigation: Conversation, Learning, Tools.
- Dedicated full-screen voice conversation, separate from ordinary text chat.
- Visual direction: polished editorial layout, warm neutral canvas, deep green primary surface, generous spacing, clear typography, consistent surfaces and accessible contrast.
- No placeholder or decorative-only controls.

## Real-time voice conversation (v1.0 delivery requirement)
- Local microphone capture, local VAD/turn detection, local Whisper recognition, local TTS and playback.
- Continuous multi-turn listening without pressing record for every utterance.
- Streaming/early text generation where supported; speak response in chunks.
- User speech interrupts TTS immediately and returns the session to listening.
- Show live transcript/subtitles and optional Chinese learning explanation.
- Handle audio focus, permissions, route changes, echo/feedback mitigation, app lifecycle, cancellation and recoverable errors.
- No raw audio, voice samples or speaker embeddings are uploaded.
- Local LLM is optional under resource pressure; don't keep ASR, LLM and TTS resident simultaneously by default.

## Cloud AI and v1.1 DeepSeek teaching
- DeepSeek tutor client and provider abstraction from v1.1: reuse after API/build/security review.
- Fast tutoring and deeper explanation modes; Chinese–Italian grammar, translation, contextual explanation and level-adjusted examples.
- Web research with sanitized visible citations/links where enabled.
- Cloud is a text/reasoning service by default. Local ASR converts speech to text and local TTS reads the answer.
- Images are sent only after an explicit camera/gallery action and user confirmation. Keep preprocessing bounded, clean temporary bytes, and never save raw images by default.
- Photo teaching: signs, menus, forms, labels, rules and real-world objects/scenes; separate literal transcription/translation from practical interpretation and identify uncertain text.
- Extract vocabulary/phrases only after learner confirmation; write into the existing v1.0 learning store.

## Zero-setup managed cloud service
- Ordinary users must not find providers, create accounts, paste API keys, enter proxy URLs/tokens, or choose model identifiers.
- Reuse v1.1 Cloudflare Worker proxy and DeepSeek adapter only as a backend prototype until production onboarding is complete.
- Replace owner-managed static bearer token/manual proxy settings with managed service discovery, installation enrollment, device-bound key authentication where supported, short-lived scoped sessions, silent renewal and revocation.
- Provider secrets remain server-side. Never embed a shared token or provider key in the APK.
- Enforce per-installation/IP/global quotas, abuse controls, request-size limits and spend ceilings.
- Explicit user opt-in for cloud text/image processing; clearly explain what data is sent.
- Quota exhausted/outage: explain plainly, preserve drafts and keep local learning/speech usable. Never silently switch to a paid provider or incur charges.
- Until a managed backend is actually deployed and funded, cloud AI must be labelled unavailable; do not simulate success.

## Workstreams and dependencies
1. Stabilize v1.0 baseline: PR #92 navigation/Whisper checksum fixes, CI, debug APK integrity, then ROG Phone 7 verification.
2. Home/navigation redesign: simplify chat home and remove secondary action clutter; retain existing learning/tools screens and real behavior.
3. Voice session engine: continuous capture/VAD/ASR -> turn manager -> selected local/cloud text engine -> local TTS; interruption and lifecycle first-class.
4. DeepSeek tutor integration: review v1.1 provider/policy/proxy code, integrate behind provider interface, wire fast/deep teaching to the redesigned composer.
5. Image teacher: camera/gallery, preview/retake/crop, explicit send, bounded preprocessing, real proxy vision request, uncertainty-aware results, confirmed vocabulary handoff.
6. Managed service bootstrap: automatic service discovery/enrollment and short-lived sessions; deploy and test the backend before enabling consumer cloud access.
7. Unified regression and release: emulator/instrumentation, backend tests, secret scanning, APK inspection, airplane-mode tests, network/quota failure tests, 30-minute voice session, and physical ROG Phone 7 memory/thermal/latency/echo checks.

## Acceptance and release discipline
- A screen is not a feature. Each control must execute a real path, persist settings when applicable, handle failures, and have tests.
- CI success, APK generation, APK integrity inspection and physical-device acceptance are separate gates and must be reported separately.
- Deliver an installable Debug APK as soon as the integrated build is stable; do not wait for signing to begin practical testing. Release signing can follow.
- v1.1's existing proxy/client and image preprocessing are partial implementation assets, not proof of a deployed zero-setup cloud service or complete image feature.
