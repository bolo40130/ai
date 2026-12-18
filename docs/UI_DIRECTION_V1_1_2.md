# 1.1.2 Visual Direction — Product-wide Redesign

## Purpose

This document changes the 1.1.2 visual-design method. The objective is not to reskin the existing screens or merely apply the current token set. Treat the existing, frozen 1.1.2 feature set as product requirements and redesign how those capabilities should look and feel as one coherent Android application.

The visual quality target is the natural, polished, carefully composed UI mockups the user sees in ChatGPT: balanced composition, clear hierarchy, generous but purposeful whitespace, thoughtful typography, restrained color, and components that feel designed together. The mockups are a quality reference, not static assets to place over interactive screens.

## Scope boundary

- Keep the 1.1.2 feature scope frozen as already recorded in `V1_1_2_DEVELOPMENT_PLAN.md` and the final audit checklist.
- Do not add speculative 1.1.3 features or expand product behavior as part of the visual redesign.
- Existing features may be reorganized visually and navigationally when that improves clarity, but their behavior, permissions, privacy guarantees and data ownership must remain intact.
- A visual redesign is not permission to remove, hide, stub, or weaken a working feature.
- Any discovered functional defect is recorded and handled within the existing 1.1.2 scope; do not silently turn visual work into an open-ended feature project.

## Design direction

Use a **soft editorial learning product** direction: warm, calm, confident and contemporary rather than a generic dashboard made from identical cards.

1. Design each screen around its primary user task. The first visual focus should be the action or information that matters most on that screen.
2. Use composition, alignment, typography, spacing and grouping to create hierarchy. Do not rely on putting every item in a separate rounded rectangle.
3. Use cards selectively for genuinely grouped or actionable content. Prefer open layouts, section dividers, inline rows and clear typographic hierarchy where they are more natural.
4. Keep the existing recognizable cool-blue identity as an accent, but do not let the previous pale-blue token palette dictate every surface. Re-evaluate the balance of canvas, neutral surfaces, blue accents and semantic colors across the app. Avoid both sterile all-white screens and excessive tinted panels.
5. Favor soft shapes and precise edges: restrained corner radii, crisp boundaries, clean icon strokes, subtle state feedback. No broad shadows, haze, glow, blur, glass effects or decorative gradients merely for decoration.
6. Use a coherent icon family and consistent stroke weight. Avoid mixing emoji, unrelated filled icons and line icons.
7. Keep copy concise. Explain advanced or risky operations contextually rather than filling the screen with helper text.
8. Motion should clarify state changes and provide feedback; it must not delay interaction or disguise work.

## Screen-specific art direction

These are design responsibilities, not rigid templates. The implementation may choose better layouts when supported by the actual feature and interaction flow.

### Chat and tutor

- Make the conversation the dominant canvas; keep navigation and composer visually quiet.
- Message hierarchy should feel conversational and readable, not like a stack of heavy panels.
- Attachment, microphone and send controls should be compact, familiar and visually balanced.
- Clearly but unobtrusively distinguish streaming, waiting for a local model, provider switching, cancellation, offline fallback and errors.
- Preserve keyboard/IME behavior, scroll position and accessible touch targets.

### Learning home and curriculum

- Give the learner one clear next action and a meaningful sense of progress.
- Use editorial hierarchy and selective progress visualization rather than many equal-weight dashboard tiles.
- Curriculum should communicate level, lesson sequence, current position, completion and locked prerequisites without visual clutter.
- Never fabricate progress or imply completion without persisted learning data.

### Vocabulary, review and mistakes

- Prioritize finding and practicing words. Search, filters and due review should be easy to discover.
- Give Italian headwords visual prominence, with Chinese meaning, level, category and examples in a clear secondary hierarchy.
- Distinguish due, known and mistake states with restrained semantic cues.
- Keep review actions direct and make persisted outcomes visible.

### Image and OCR

- Make capture/import the clear primary action.
- Present recognized source text, AI interpretation and uncertainty as distinct information layers.
- Keep correction, rotate, crop and retry secondary to the main flow.
- Preserve the existing OCR-to-chat and add-to-vocabulary behavior; do not create a duplicate OCR engine.

### Voice center and speaker profile

- Make the voice workflow understandable as one guided task, not a collection of technical buttons.
- Show the current language/profile, actual stage, elapsed time, actionable failure and recovery state.
- Use indeterminate progress whenever the underlying operation exposes no measurable progress; never draw invented percentages.
- Separate ASR, TTS, speaker profile and model lifecycle states clearly without overwhelming the default view with diagnostics.

### Tool center

- Retain the approved two-column category landing grid and the existing category/feature hierarchy.
- Make category cards visually distinct and easy to scan, but avoid oversized cards or repeated descriptive copy.
- Feature pages should focus on the actual task and current state. Do not duplicate the central test-launch controls across feature pages.

### Performance and test center

- Make the full-system test, individual module test and model-effective automatic checks understandable as different concepts.
- Show real execution state, elapsed time, completed/skipped/failed modules and useful results.
- Prefer readable summaries first, with technical details available on demand.
- A skipped test must never look successful; do not fabricate measurements or benchmark improvements.

### Settings and model management

- Group settings by user intent, not by implementation class.
- Make current selection, persistence, permission and privacy implications explicit.
- Use plain-language model lifecycle labels and distinguish downloaded, verified, loading, resident, unavailable and failed states.
- Keep secrets masked and preserve the existing encryption and consent behavior.

## Responsive and accessibility behavior

- Design for the actual Android phone viewport first, then adapt to larger widths without stretching every element.
- Support Android font scaling without clipped labels, overlapping controls or inaccessible scroll regions.
- Maintain at least 44dp practical touch targets; prefer 48dp for primary actions.
- Provide TalkBack labels and state descriptions for icon-only controls.
- Preserve keyboard insets, focus order, back navigation, process restoration and long-running task continuity.
- Light, Dark and Follow system modes must share the same hierarchy and component behavior; dark mode is not a simple inversion if contrast or surface hierarchy becomes poor.

## Design and implementation workflow

1. Inventory the actual 1.1.2 screens, controls, states and navigation paths from source. Treat this inventory as the content brief.
2. Establish one product-wide visual language and component grammar before polishing individual screens.
3. Redesign each screen according to its user task. The designer/implementer owns layout decisions; the user is not required to provide a separate mockup for every page.
4. Implement with real Android views/components and existing feature logic. A static screenshot, background image or decorative overlay is never a substitute for an interactive screen.
5. Compare actual rendered screenshots against the intended visual direction and adjacent screens. Iterate on composition and hierarchy, not only colors and corner radii.
6. Verify all existing interactions and dynamic states after each screen-family change. Reuse unaffected test evidence only when the code and assumptions remain unchanged.

## Visual acceptance gate

A screen family is not visually complete merely because it compiles or uses shared tokens. Review:

- Overall composition and visual hierarchy at normal phone size.
- Whitespace, alignment, typography, icon consistency and density.
- Normal, pressed, selected, disabled, loading, empty, error and success states where applicable.
- Light, Dark and Follow system appearance.
- Larger font scale, keyboard open/closed and scrolling behavior where applicable.
- Navigation, back behavior and continuity of background work.
- Real interaction and persisted outcomes for every visible control.

Required screenshot coverage remains: chat (keyboard open/closed), learning home, curriculum/lesson, vocabulary/review, OCR result, voice/model status, AI provider settings, tool center/category/feature pages, performance/test center and general settings.

Visual acceptance and functional acceptance are separate gates. Passing one does not imply the other.

## Versioning rule

This redesign applies only to the existing 1.1.2 feature scope. New product capabilities and a new visual direction for those future capabilities belong to later version planning; do not pre-implement them in 1.1.2.


## User-provided visual reference — dark Tool Center (2026-12-14)

The user supplied a screenshot of the proposed **Scheme B two-column square-card Tool Center** and explicitly approved its appearance as a strong target. Treat that screenshot as a concrete visual benchmark for the Tool Center, especially in Dark mode. This is more specific than the general design direction above.

### What to reproduce

- Near-black page/background surface with a clearly separated, subtly outlined content region.
- A responsive two-column grid of similarly sized charcoal cards; cards have consistent dimensions, internal padding and gaps.
- Simple blue outline/line icons near the top of each card, using one consistent icon family and stroke weight.
- A clear, bright title below the icon and one short, muted-grey helper line beneath the title.
- Calm, high-contrast hierarchy: white primary text, subdued secondary text, restrained blue accents.
- Comfortable card padding and grid spacing. The icon, title and helper line should have deliberate vertical rhythm.
- Concise category labels and descriptions; do not add long explanations or extra metadata to fill space.
- Keep the existing six approved categories and their real navigation destinations. The screenshot's categories are AI and models, Voice Center, Image and OCR, Data and storage, App appearance/settings, and Performance and Test Center.

### Implementation interpretation

- This is a **visual target**, not a requirement to copy the screenshot pixel-for-pixel or embed it as a background.
- Build the grid from real Android components with working navigation and accessible touch targets.
- Reproduce the same composition and hierarchy in Light mode using appropriately adapted surfaces and text contrast; do not force the dark palette onto Light mode.
- Keep the overall two-column arrangement responsive to phone width and font scale. If a larger accessibility font makes the exact card proportions impractical, preserve readability and hierarchy rather than clipping.
- Category cards should remain visually calm: no heavy shadows, glow, blur, glass effects or decorative gradients.
- This screenshot is specifically a Tool Center reference. Do not mechanically impose the same card grid on chat, lessons, vocabulary, voice workflows or settings; design those screen families around their own tasks while maintaining the same quality level and coherent visual language.

### Acceptance emphasis

For the Tool Center, visual review must explicitly compare the implemented Dark-mode screen against this reference for card proportions, grid gaps, icon placement/weight, title/helper hierarchy, contrast and overall density. Verify that every card opens the correct existing category page and that back navigation works. A visually similar but nonfunctional mock screen does not pass.


### Chat speech controls — 2026-12-15
- The assistant-message speaker button is icon-only and its accessibility label is now `朗读 AI 回复`; chat playback progress, success and failure messages use ordinary wording such as `正在生成语音…` / `朗读完成` / `语音暂不可用`, without exposing clone-engine terminology.
- Voice Center remains the place for speaker-profile import, model setup and technical diagnostics. No ordinary/system TTS fallback was added; clone-only routing remains enforced internally.
- Source commits: chat action/status copy `431a95b8e5bf3c8f3894225368415fe07215e43a`, remaining error copy `90fae77058b53797dec4b2d400ec314ef0006e72`.
