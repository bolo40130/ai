# Stage 26 — Practical Italian learning mode

## User-facing behavior

This stage adds a separate, optional Italian-learning mode to the bilingual assistant.

- The mode is off by default; ordinary bilingual chat remains available.
- The selected mode and learning topic are saved locally in Android SharedPreferences.
- The learning topic can be changed independently: Restaurant work, Daily life, Shopping and ordering food, Public services and residence procedures, Transport and driving, Gentle grammar correction, Vocabulary review.
- Switching mode or topic recreates the local LiteRT-LM conversation with the corresponding system instruction. Model weights are not reloaded.
- Existing local history and explicitly saved long-term facts are retained and passed back as context.

## Teaching policy

The learner is a Chinese native speaker with a beginner-level Italian foundation. In learning mode the assistant:

- Uses only Chinese and Italian, never English.
- Prefers short, natural, practical Italian over literal textbook translation.
- Responds to the learner's intended meaning first, then gently corrects genuine mistakes.
- Gives brief Chinese explanations only when useful.
- Uses role-play and one exercise at a time.
- Avoids overwhelming grammar lectures or large vocabulary dumps.
- Does not claim the learner has mastered material without evidence.

Restaurant-work examples include greeting customers, seating, taking orders, asking about the dish of the day, food preferences/allergies, serving, handling complaints and asking for payment.

## Implementation

- MainActivity adds a learning-mode toggle and a topic selector.
- LocalModelEngine stores the mode and topic in memory and builds a topic-aware system instruction whenever it creates a conversation.
- The selected preferences are stored locally under italian_learning.
- The mode can be selected before the model has finished loading; the setting is applied when the conversation is created.

## Limits and validation

- Teaching quality depends on the downloaded local model; the system prompt cannot guarantee perfect Italian grammar or factual correctness.
- This is prompt-guided tutoring, not a separate fine-tuned teaching model.
- The current Android speech-recognition path still chooses one recognition language at a time. The learning mode does not yet provide robust automatic Chinese–Italian code-switch ASR.
- Vocabulary and learning progress are not yet stored as a structured spaced-repetition curriculum. Existing explicit long-term memory remains available.
- Validate mode switching, topic persistence, model reload, streaming replies and voice input on the ROG Phone 7.
