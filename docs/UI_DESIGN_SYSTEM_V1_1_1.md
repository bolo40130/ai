# UI Design System — AI Italian Learning App 1.1.1

## 1. Design intent

Use the previously approved AI settings-page concept as the visual reference for the whole application: calm, soft, modern, compact and easy to understand. The interface should feel like a polished daily learning app, not a technical control panel.

The existing AppDesignSystem.kt is the starting point, not proof that all screens already conform. Apply the system to actual screens and preserve their working behavior.

## 2. Visual language

- Canvas: soft warm green-white background (existing token near #F4F7F4).
- Main surfaces: white cards with subtle borders; muted pale-green surfaces for secondary grouping.
- Primary accent: deep natural green for learning actions and selected navigation.
- Chat send action: clear blue accent, centered icon, visually distinct from secondary actions.
- Status colors: restrained success green, warning amber and error red; never use status color as decoration.
- Typography: clear Chinese-first hierarchy; page title, section title, body, helper text and metadata should have consistent sizes and weights.
- Shape: rounded cards around 20–24dp, controls around 14–18dp, composer around 26–30dp; avoid sharp rectangular blocks.
- Spacing: use a consistent 4/8/12/16/20/24dp rhythm.
- Icons: consistent simple line icons; avoid mixing emoji, filled icons and unrelated icon styles.

## 3. Shared components

Create/reuse reusable native components for:
- Page header with title, concise subtitle and optional trailing action.
- Section heading with optional small status.
- Standard content card and soft secondary card.
- Primary, secondary and destructive action buttons.
- Compact status row with icon, state text and optional action.
- Provider/model row showing provider, role, connection state and selected state.
- Empty/loading/error/success states.
- Confirmation and permission explanation dialogs.
- Text input field with clear label, masked-secret behavior and inline validation.

Components must retain real click listeners, accessibility labels, enabled/disabled states, focus behavior, saved state and scrolling behavior.

## 4. Screen family specifications

### Chat
- Keep the conversation as the primary visual focus; avoid unnecessary chrome.
- Composer stays above the on-screen keyboard and responds to IME insets/resizing.
- Attachment action is compact and unobtrusive; microphone uses a simple line icon.
- Send action is a blue circular/rounded control with a centered icon.
- Copy and read-aloud controls are compact line icons with at least 44dp touch targets.
- Streaming, waiting for local model, switching provider, cancellation, offline fallback and error states must be distinguishable.
- When a response changes provider mid-request, show a concise “已切换到 …” explanation; never imply that the original provider completed the answer.

### Learning home
- Show today's progress and the next useful action first.
- Keep CEFR level and study target visible but not dominant.
- Use small progress indicators and compact cards rather than many equal-weight panels.
- Empty/new-user state should guide the first lesson without pretending progress exists.

### Curriculum and lesson
- Clearly distinguish level, lesson, learning objective, current stage and completion state.
- Locked stages show the prerequisite; completed stages show saved progress.
- Lesson explanation, vocabulary, example and exercise should have consistent card hierarchy.
- Answer feedback should be immediate and readable; avoid decorative cards that compete with the content.

### Vocabulary and mistakes
- Prioritize search, level/category filtering, due review and mistake review.
- A vocabulary card should show Italian headword, Chinese meaning, level/category and a natural example.
- Keep known/due/mistake states visually distinct but low-noise.
- Review actions must be easy to tap and their result must persist.

### Camera/OCR
- Make capture/import the primary action.
- Show the original recognized text separately from AI interpretation and confidence/uncertainty.
- Keep rotate/crop/retry actions secondary.
- Make “加入词库” explicit and confirm duplicate handling.

### Voice and model management
- Show each model's lifecycle as separate states: not downloaded, downloading, verifying, downloaded, loading, resident, unavailable, failed.
- Show language selection, microphone permission, recording, recognition result and playback state clearly.
- Keep advanced diagnostics collapsed by default; present plain-language memory/thermal advice first.
- Never display “ready” based only on a downloaded file.

### AI and app settings
- Follow the approved concept: a top-level AI service card, separate Gemini and Groq provider cards, a visible local Qwen fallback row, concise status labels, clear toggles and a one-tap test action.
- Each provider card shows its role (primary/backup), enabled state, API key state (not the key), last test result and an edit/test action.
- Key entry is masked by default and encrypted at rest. Provide replace/delete controls.
- Add a concise security note: Keystore protects stored keys, but a rooted/debugged device can potentially expose keys at runtime; do not claim perfect client-side secret protection.
- Explain before first cloud enablement what content leaves the phone and that provider free quotas/pricing can change.
- Show a separate Gemini Free-tier data-use consent and a Groq retention/ZDR disclosure. Keep each provider's enablement/consent independent so fallback cannot invoke an unconsented provider.
- Clearly distinguish Free tier limits from paid usage; never make a free/paid status assumption based only on a saved API key.
- Show actual current model and failover reason; never use a generic “cloud connected” label for a configuration-only check.
- Managed/hosted cloud mode must remain absent or explicitly unavailable until a real backend is deployed and verified.

## 5. Interaction and accessibility

- Minimum practical touch target: 44dp, prefer 48dp for primary controls.
- All icon-only controls have meaningful TalkBack labels and state descriptions.
- Maintain readable contrast and support Android font scaling without clipping.
- Keyboard, focus and scroll behavior must be checked on the target phone.
- Every state-changing setting must persist and restore after process restart.
- Loading and long-running operations need cancellation or a clear reason why cancellation is unavailable.
- Use concise Chinese labels; keep explanatory details behind contextual help or secondary text.

## 6. Visual acceptance

A screen is visually accepted only after:
1. It is rendered in the actual app on a real emulator/device.
2. Its normal, loading, empty, error and disabled states are inspected where applicable.
3. Its primary interactions are exercised.
4. It is compared against adjacent screens for spacing, typography, surfaces and icon consistency.
5. Accessibility labels and touch targets are checked.

Required screenshot set: chat (keyboard open and closed), learning home, curriculum/lesson, vocabulary/review, OCR result, voice/model status, AI provider settings, general settings. Screenshots are evidence for review, not substitutes for interaction tests.
