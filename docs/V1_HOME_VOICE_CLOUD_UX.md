# v1.0 Home, Voice Conversation, and Managed Cloud AI UX

## Scope
This is a v1.0 product requirement. It must not import v1.1 features. A visual shell is not complete unless every visible control is wired to working behavior and tested.

## Home information architecture
- The conversation tab is the primary home.
- Keep the header compact: product identity and CEFR level only.
- Put one prominent voice-conversation entry card above the conversation history.
- Keep text chat as the secondary, always-available composer.
- Remove the current row of secondary controls (offline ASR, read-aloud, streaming voice) from the home composer. Put configuration and one-off tools in the Tools tab.
- Keep bottom navigation limited to Conversation, Learning, and Tools.
- Do not put model downloads, model management, settings, or diagnostics below the chat transcript.
- Use a restrained editorial visual system: warm off-white canvas, deep green primary surface, generous spacing, clear typography, consistent rounded surfaces, accessible contrast, and restrained iconography.
- The voice entry must not be presented as a completed phone-like conversation until continuous turn-taking, interruption, audio focus, and lifecycle handling are implemented.

## Dedicated real-time voice conversation
- Full-screen conversation mode, visually distinct from text chat.
- One clear listening/speaking state, live transcript/subtitles, and a compact translation/learning explanation area.
- Controls: mute, end session, and interruption/stop speaking.
- Local microphone capture, local VAD/turn detection, local ASR, local TTS and playback.
- The assistant must be interruptible by the user's speech; stop current TTS promptly and resume listening.
- Handle audio focus, route changes, permission denial, app backgrounding, screen lock, and process/activity teardown.
- Prevent speaker-to-microphone feedback with supported Android audio processing and echo handling; report degraded behavior rather than claiming perfect cancellation.
- No raw audio, voice samples, or speaker embeddings may be uploaded.

## Compute and network policy
- Default speech path stays on-device: capture, VAD, ASR, TTS, playback.
- Cloud AI is an optional text-only reasoning/generation backend. Only recognized text and the minimum necessary conversational context may be sent after explicit opt-in.
- Local LLM may be skipped when memory/thermal/latency measurements indicate pressure; do not keep ASR, LLM, and TTS models resident together by default.
- When cloud service is unavailable or quota is exhausted, show an explicit status and use local AI only if it is ready and the user has allowed fallback. Never silently incur paid usage or switch to a paid model.
- Do not require end users to find providers, create API keys, enter account IDs, model names, or endpoint URLs.

## Managed cloud onboarding requirement
- End-user UX is one simple opt-in: explain what text is sent, the quota/availability policy, and allow enable/disable.
- Provider credentials must never be embedded in the APK. A shared app-managed service requires a separately deployed authenticated relay/backend with server-side secrets, abuse controls, per-install/device rate limits, privacy policy, and a funded/known quota.
- If that managed backend has not been deployed and configured by the project owner, keep cloud AI unavailable with a clear message; do not fake a working endpoint and do not ask ordinary users to paste provider secrets.
- Keep the existing direct-provider credential setup out of the primary user journey. It may only remain as an explicitly advanced/developer configuration if required for project testing.

## Acceptance checks
- Home has no pile of secondary action buttons below the conversation.
- Bottom navigation switches real screens and preserves useful state.
- Voice entry only appears enabled when its implementation is available; otherwise clearly marks it as not yet available rather than simulating a call.
- End-to-end voice session supports at least repeated listen -> recognize -> generate -> speak turns, interruption, cancel/end, and recoverable errors.
- Test on the target ROG Phone 7 for memory pressure, thermal behavior, latency, speaker feedback, and a 30-minute session.
- Cloud opt-in requires no API-key entry by the end user; quota exhaustion is explicit and never triggers paid fallback.
