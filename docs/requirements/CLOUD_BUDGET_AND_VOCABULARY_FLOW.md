# Cloud Budget Guardrails and Vocabulary Practice Flow

## Cloud AI budget

Keep user-facing quota management minimal. The primary requirement is a hard spending ceiling so cloud usage cannot exceed the configured budget.

- Enforce daily and/or monthly spend ceilings on the server side, not only in the Android client.
- Reject new billable provider requests before dispatch when the applicable ceiling is reached.
- Never silently fall back to another paid model/provider.
- Keep local vocabulary, saved learning data, Whisper ASR, and local TTS available when cloud usage is blocked.
- A simple status/limit warning is sufficient; do not build a complex subscription, billing, or quota-management UI unless later requested.
- Track actual provider usage/cost where available and apply a conservative budget guard when exact cost is delayed or unavailable.

## Vocabulary quiz interaction

Reduce one tap after each answer:

1. Before answering, show the existing answer controls and a **Check** action.
2. After the learner submits an answer and checks it, show whether it is correct, the correct answer, and the existing explanation/feedback.
3. In the result state, replace the **Check** button in the same primary action position with **Next question**.
4. Tapping **Next question** immediately loads the next item and resets the answer/result state for that item.
5. Apply the same flow to correct and incorrect answers. Do not require a separate confirmation or a second check action.
6. Preserve existing scoring, progress persistence, wrong-answer collection, and retry behavior; changing the button flow must not duplicate submissions or advance before feedback is shown.

## Acceptance checks

- A request that would exceed the server-side budget is blocked before it reaches a billable model.
- A blocked cloud request does not disable local learning features.
- In a vocabulary quiz, the primary button changes from **Check** to **Next question** after feedback is displayed.
- One tap on **Next question** advances exactly once and resets the next question state.
- Both correct and incorrect answers follow the same transition.
