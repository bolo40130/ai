# UI Design System — AI Italian Learning App 1.1.1

## 1. Design decision

**The app-wide visual direction is now light blue / pale blue.** This supersedes the former green and warm-green palette. Do not retain green as the brand accent, selected navigation color, hero gradient or primary action color. The approved soft chat mockup is the leading visual reference: calm, airy, rounded, modern and friendly.

The existing AppDesignSystem.kt is the shared source of color, spacing, typography and shape tokens. Actual screens must use the tokens; a token change alone is not visual completion.

## 2. Color language

Use a cool, pale-blue canvas and restrained blue accents, with white surfaces and dark blue-grey text. Keep semantic status colors (success, warning, error) distinct from the brand palette.

Suggested token values (ARGB):
- Canvas: #F4F8FC
- Main surface: #FFFFFF
- Soft surface: #F9FBFE
- Muted pale-blue surface: #EEF5FC
- Selected pale-blue surface: #E2EFFB
- Border: #DFE9F3
- Primary text: #26394D
- Secondary text: #718397
- Main blue accent: #5B91C9
- Strong blue accent: #3F7DBB
- Soft blue accent: #EAF3FC
- Chat send action: #4D8FE8
- Hero gradient: #5E91C5 → #7BAEDB

Use these as the single source of truth in AppDesignSystem. Minor contrast adjustments are allowed after actual-device inspection, but do not drift back to green.

## 3. Shape, spacing and typography

- Cards: rounded 20–24dp, subtle cool-blue borders and very light elevation only where useful.
- Controls: 14–18dp; composer: 26–30dp.
- Spacing rhythm: 4/8/12/16/20/24dp.
- Typography: clear Chinese-first hierarchy; title, section title, body, helper text and metadata must be consistent.
- Icons: consistent simple line icons; avoid mixing emoji, filled icons and unrelated styles.
- Keep generous whitespace and concise labels. Avoid heavy outlines, dense panels and oversized decorative illustrations.

## 4. Shared components

Create/reuse reusable native components for:
- Page header with title, concise subtitle and optional trailing action.
- Section heading with optional small status.
- Standard white content card and pale-blue secondary card.
- Blue primary, neutral secondary and semantic destructive action buttons.
- Compact status row with icon, state text and optional action.
- Provider/model row showing provider, role, connection state and selected state.
- Empty/loading/error/success states.
- Confirmation and permission explanation dialogs.
- Text input field with clear label, masked-secret behavior and inline validation.

Components must retain real click listeners, accessibility labels, enabled/disabled states, focus behavior, saved state and scrolling behavior.

## 5. Screen family specifications

### Chat — visual reference screen
- Match the approved chat mockup: airy pale-blue/white surfaces, soft rounded message treatment, restrained blue accents and a calm uncluttered composition.
- Keep the conversation as the primary visual focus; avoid unnecessary chrome.
- Composer stays above the on-screen keyboard and responds to IME insets/resizing.
- Attachment action is compact and unobtrusive; microphone uses a simple line icon.
- Send action is a blue circular/rounded control with a centered icon.
- Copy and read-aloud controls are compact line icons with at least 44dp touch targets.
- Streaming, waiting for local model, switching provider, cancellation, offline fallback and error states must be distinguishable.
- When a response changes provider mid-request, show a concise “已切换到 …” explanation; never imply that the original provider completed the answer.

### Learning home
- Use pale-blue canvas, white cards and blue progress/action accents.
- Show today's progress and the next useful action first.
- Keep CEFR level and study target visible but not dominant.
- Use small progress indicators and compact cards rather than many equal-weight panels.
- Empty/new-user state should guide the first lesson without pretending progress exists.

### Curriculum and lesson
- Clearly distinguish level, lesson, learning objective, current stage and completion state.
- Use blue as the selected/current learning state; semantic success color may indicate completion.
- Locked stages show the prerequisite; completed stages show saved progress.
- Lesson explanation, vocabulary, example and exercise should have consistent card hierarchy.

### Vocabulary and mistakes
- Prioritize search, level/category filtering, due review and mistake review.
- A vocabulary card should show Italian headword, Chinese meaning, level/category and a natural example.
- Keep known/due/mistake states visually distinct but low-noise.
- Review actions must be easy to tap and their result must persist.

### Camera/OCR
- Make capture/import the primary blue action.
- Show original recognized text separately from AI interpretation and confidence/uncertainty. The chat user-message bubble now includes a distinct local OCR verification section, capped at 1,200 preview characters while the complete OCR text remains in the tutor prompt.
- Keep rotate/crop/retry actions secondary.
- Make “加入词库” explicit and confirm duplicate handling.

### Voice and model management
- Show each model's lifecycle as separate states: not downloaded, downloading, verifying, downloaded, loading, resident, unavailable, failed.
- Show language selection, microphone permission, recording, recognition result and playback state clearly.
- Keep advanced diagnostics collapsed by default; present plain-language memory/thermal advice first.
- Never display “ready” based only on a downloaded file.

### AI and app settings
- Follow the approved soft-card concept: pale-blue page background, white Gemini/Groq provider cards, blue primary actions, and a distinct local Qwen fallback row.
- Each provider card shows role (primary/backup), enabled state, API key state (not the key), last test result and edit/test action.
- Key entry is masked by default and encrypted at rest. Provide replace/delete controls.
- Explain before first cloud enablement what content leaves the phone and that provider free quotas/pricing can change.
- Show a separate Gemini Free-tier data-use consent and a Groq retention/ZDR disclosure. Keep each provider's enablement/consent independent so fallback cannot invoke an unconsented provider.
- Clearly distinguish Free tier limits from paid usage; never make a free/paid status assumption based only on a saved API key.
- Show actual current model and failover reason; never use a generic “cloud connected” label for a configuration-only check.
- Managed/hosted cloud mode must remain absent or explicitly unavailable until a real backend is deployed and verified.

## 6. Interaction and accessibility

- Minimum practical touch target: 44dp, prefer 48dp for primary controls.
- All icon-only controls have meaningful TalkBack labels and state descriptions.
- Maintain readable contrast and support Android font scaling without clipping.
- Keyboard, focus and scroll behavior must be checked on the target phone.
- Every state-changing setting must persist and restore after process restart.
- Loading and long-running operations need cancellation or a clear reason why cancellation is unavailable.
- Use concise Chinese labels; keep explanatory details behind contextual help or secondary text.

## 7. Visual acceptance

A screen is visually accepted only after:
1. It is rendered in the actual app on a real emulator/device.
2. Its normal, loading, empty, error and disabled states are inspected where applicable.
3. Its primary interactions are exercised.
4. It is compared against adjacent screens for spacing, typography, surfaces and icon consistency.
5. Accessibility labels and touch targets are checked.

Required screenshot set: chat (keyboard open and closed), learning home, curriculum/lesson, vocabulary/review, OCR result, voice/model status, AI provider settings, general settings. Screenshots are evidence for review, not substitutes for interaction tests.


## 8. Source audit snapshot — 2026-12-13

The following MainActivity screen families were inspected at source level against the pale-blue design direction:

- Main navigation and learning home: selected-tab treatment, hero, overview panel and actionable learning tiles.
- Tools home: section grouping into white rounded cards, shared button treatment and preservation of the purpose-built offline-ASR controls.
- Curriculum map, lesson workspace and unit quiz: shared hero/card hierarchy, progress states and selected-answer treatment.
- Vocabulary notebook, vocabulary search, due-review queue, mistake queue, course-quiz mistakes, learning dashboard and daily study plan: use the shared pale-blue canvas, white cards and semantic status colors.
- Chat composer: keyboard inset handling, compact attachment/dictation actions and centered blue send/voice action were rechecked.
- MainActivity contains no remaining hard-coded hexadecimal color literals or legacy green brand color references in the inspected source.

This is a source review only. It does not certify screenshots, dynamic-state rendering, TalkBack behavior, or real-device touch/keyboard behavior. The required visual acceptance set in Section 7 remains open for emulator/ROG Phone 7 verification. OCR result presentation, voice/model runtime states and AI provider settings still require focused cross-state screenshot and interaction review.


## 9. User-approved refinement — crisp, low-shadow surfaces (2026-12-14)

The user approved the pale-blue/white rounded-card visual concept and clarified that the current app's card edges look hazy because of white-grey shadowing. Refine the same design language as follows:

- Ordinary content cards: white surface, thin cool-blue 1dp border, 0dp elevation by default. Use spacing and border definition instead of ambient shadow.
- Avoid broad grey/white shadows, glow, blur, halo, stacked borders and tonal surface overlays that make edges look washed out.
- Floating menus, dialogs and bottom sheets may use restrained elevation because they need to separate from underlying content; keep it subtle and localized.
- Inspect Material3 tonalElevation/surfaceTintColor and component defaults as likely sources of the pale halo; set explicit values where needed rather than layering compensating colors.
- Keep existing pale-blue canvas (#F4F8FC), white surfaces (#FFFFFF), cool-blue border (#DFE9F3), blue-grey text and blue action palette. Do not revert to green or use dark heavy outlines.
- Prefer crisp typography and icon strokes, consistent corner radii and clean 1dp boundaries. Do not make the interface look hard-edged; the intended result remains soft in shape but precise at the edges.
- Apply to actual screens, not just tokens. Review chat, learning home, vocabulary, OCR, voice/model management and settings screenshots side-by-side, including pressed/selected/disabled states and real interaction.


## 10. User-approved 1.1.2 tool-center layout and appearance modes (2026-12-14)

### Tool Center navigation
- The Tool Center landing page uses a responsive two-column grid of rounded category cards, adapting to available screen width. Each card has one consistent line icon, a concise category name and at most one short helper line.
- Approved categories: AI and models; Voice Center; Image and OCR; Data and storage; App appearance/settings; Performance and Test Center.
- Category pages use concise vertical lists of feature entries. Each feature opens its own functional page. Avoid unnecessary nested navigation.
- Keep the pale-blue/white visual language, 20–24dp corners, crisp 1dp cool-blue borders and default 0dp elevation on ordinary cards. No grey haze, glow, blur or broad shadows.

### Theme modes
- Provide three persisted appearance choices: Light, Dark and Follow system. Light remains the default for new installs unless an existing user preference dictates otherwise.
- Follow system tracks Android's current night mode. Explicit Light/Dark choices remain selected across process restart and app update.
- Dark theme must use a deliberately designed dark palette with readable text, semantic status colors, clear card boundaries and accessible contrast. Do not implement it by simply inverting light-theme colors.
- Apply theme tokens consistently to chat, learning home, curriculum/lesson, vocabulary/review, OCR, voice/model management, Tool Center, performance/test center and app settings, including dialogs, menus, inputs, selected/pressed/disabled states and system-bar/icon contrast.
- Theme changes must not interrupt active recording, playback, model downloads, model inference, speaker extraction or background tests. Preserve navigation and task state across a theme change.
- Verify font scaling, contrast, TalkBack labels, touch targets and keyboard/insets in both themes and follow-system transitions.

### Visual acceptance
- Light mode must retain the approved pale-blue canvas (#F4F8FC), white surfaces (#FFFFFF), cool-blue border (#DFE9F3) and restrained blue accents.
- Dark mode requires its own approved surface, border and text tokens; no hard black/white inversion and no washed-out halo around cards.
- Capture and inspect the required screen families in Light and Dark, plus Follow system transitions on a real Android environment. Theme preference persistence and task continuity must be interaction-tested.
- These are implementation and acceptance requirements, not a claim that theme support is already complete.
