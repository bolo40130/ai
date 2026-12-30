# AI Italian 2.0 — Learning Goals and Product Roadmap

**Status:** Planning baseline (documentation only)  
**Target:** AI Italian Android learning assistant 2.0  
**Branch:** `docs/2.0-learning-roadmap`  
**Relationship to 1.1.2:** This document defines future 2.0 learning/product goals. It does not expand or unfreeze the 1.1.2 scope, authorize implementation, trigger APK builds, or alter existing performance work.

## 1. Product mission

Build an effective Italian-learning system that helps the learner move from accurate Chinese-supported understanding to direct comprehension and natural Italian expression. The product must teach language that can be used in real life in Italy, not merely reward completion of quizzes or accumulation of vocabulary.

The 2.0 product combines:

1. A coherent CEFR-aligned curriculum (A1–C2 as the long-term learning map).
2. Chinese-first teaching that gradually reduces Chinese dependence as proficiency grows.
3. Listening-first lessons: hear Italian before revealing Italian text and Chinese translation.
4. Systematic practice across listening, speaking, reading and writing.
5. Real-life scenario learning integrated with grammar and vocabulary.
6. Reliable long-term retention through active recall, spaced review and use in varied contexts.
7. A local-first Android experience, reusing existing on-device capabilities where appropriate.

The first delivery milestones should prioritize a complete, usable A1 foundation and a clear A2 progression. B1–C2 are long-term curriculum coverage goals, not a requirement to ship every advanced lesson in the first 2.0 release.

## 2. Confirmed teaching principles

These are product-level requirements, not optional presentation preferences.

### 2.1 Chinese-first, then gradual immersion

- At beginner levels, explain meaning, grammar and usage primarily in clear Chinese.
- Show the original Italian wording and preserve important Italian terminology.
- Explain why an expression is used, not just provide a word-for-word translation.
- Gradually reduce Chinese prompts as the learner demonstrates comprehension.
- At higher proficiency, use more Italian definitions, paraphrases and instructions, while retaining on-demand Chinese clarification.
- Never force an all-Italian immersion mode before the learner has enough comprehensible input.

### 2.2 Listening before subtitles

Default listening lesson sequence:

1. Play the Italian audio with subtitles hidden.
2. Ask the learner to identify the topic, speaker intention or key information; do not require perfect comprehension on the first listen.
3. Reveal the Italian transcript and accurate Chinese translation, preferably sentence by sentence.
4. Explain the words, grammar, reductions and expressions that caused difficulty.
5. Replay the audio with the transcript available.
6. Hide the transcript again and replay; encourage direct comprehension without translating each word.
7. Ask the learner to repeat, answer or use the expression.

Allow replay, sentence looping and playback-speed adjustment. Do not equate repeated exposure to incomprehensible audio with effective learning. Select material with substantial comprehensible content and a manageable amount of new language.

### 2.3 Systematic curriculum plus real-life scenarios

Maintain two connected learning tracks:

- **Knowledge track:** pronunciation, vocabulary, grammar, sentence patterns and CEFR progression.
- **Scenario track:** practical tasks and conversations in Italy.

Every scenario should link back to relevant curriculum knowledge. Every important grammar or vocabulary item should be practiced in meaningful contexts rather than isolated drills only.

## 3. Curriculum and competency model

Use CEFR as the long-term structure:

- **A1:** introductions, personal information, numbers, time, basic requests, food, shopping and simple questions.
- **A2:** everyday routines, work, transport, appointments, past experiences and simple plans.
- **B1:** independent everyday communication, connected narration, opinions and common administrative/life tasks.
- **B2:** more fluent discussion, news and media comprehension, reasoning and nuanced expression.
- **C1:** complex texts, professional communication, register and precise expression.
- **C2:** flexible, highly proficient use across demanding contexts.

Each level must cover listening, speaking, reading and writing. Grammar and vocabulary are supporting knowledge, not substitutes for communicative ability.

### 3.1 A1 foundation priorities

Build A1 in a teachable sequence, including:

- Italian sounds, spelling-to-sound rules, stress and pronunciation.
- Greetings, introductions, personal information and numbers.
- Nouns, gender, singular/plural and articles.
- Subject pronouns and the core verbs essere, avere and regular present-tense verbs.
- Common irregular verbs and high-frequency expressions.
- Adjectives, agreement, basic prepositions and contractions.
- Questions, negation, possession, time, dates and everyday requests.
- Food, restaurants, shopping, directions, transport, home and work.
- Basic listening, short reading, guided speaking and simple writing.

Do not teach grammar only as abstract rules. Each topic needs understandable examples, audio, controlled practice and a communicative task.

### 3.2 Real-life scenario library

Prioritize scenarios useful to a learner living in Italy:

- Restaurant work: greeting customers, explaining dishes, taking orders, recommendations, allergies/preferences, complaints and payment.
- Daily food and shopping: supermarket, bakery, market, prices, quantities and returns.
- Work and colleagues: schedules, tasks, requests, clarification and polite disagreement.
- Transport and directions: tickets, routes, delays and asking for help.
- Home and services: renting, repairs, utilities and appointments.
- Health and pharmacy: describing simple symptoms and understanding basic instructions.
- Social communication: introductions, invitations, plans, opinions and everyday conversation.
- Public administration: appointments, forms and common service interactions, introduced progressively and with careful terminology.

Scenario difficulty must match the learner's level. Include natural Italian variants and polite/informal register distinctions where useful.

## 4. Standard lesson workflow

A normal lesson should follow this sequence, with the ability to shorten or repeat individual stages:

1. **Listen first:** audio only; predict the topic and meaning.
2. **Reveal and compare:** Italian transcript plus Chinese translation, sentence by sentence.
3. **Understand:** Chinese explanation of meaning, grammar, vocabulary, pronunciation and usage.
4. **Listen again:** replay at normal or adjusted speed, then hide text and test direct comprehension.
5. **Speak:** shadowing, pronunciation practice, substitution drills and open-ended response.
6. **Apply:** role-play or practical scenario using the new material.
7. **Recall and review:** test without showing the answer; schedule future review based on performance.

A lesson must distinguish recognition from productive mastery. Seeing or selecting the correct translation alone is not proof that the learner can understand spoken Italian or produce the expression.

## 5. Memory and mastery system

Track knowledge at the level of words, phrases, grammar concepts, sentence patterns and communicative tasks.

For vocabulary, retain where available:

- Italian surface form and lemma.
- Chinese meaning and concise usage explanation.
- Part of speech.
- Noun gender and plural form.
- Verb infinitive, conjugation information and common irregular forms.
- Pronunciation/audio.
- Natural example sentences with Chinese translations.
- Common collocations, register and context.
- Source lesson/article/video and learner notes.
- Learner history: attempts, errors, confidence and last successful recall.

Use active recall and adaptive spaced repetition. A suggested initial review schedule is same day, day 1, day 3, day 7, day 14 and day 30; the scheduler should adjust intervals based on actual recall, difficulty and lapse history rather than enforce fixed dates.

Measure at least four distinct abilities:

1. Read an Italian word or sentence and understand it.
2. Hear the word or sentence and recognize its meaning.
3. Retrieve and say/write the Italian expression from a meaning or communicative intention.
4. Use it appropriately in a new sentence or scenario.

Avoid claiming mastery from a single multiple-choice answer. Re-test items in varied directions and contexts.

## 6. High-value product capabilities to research and integrate

The following capabilities are approved as 2.0 product goals for research and prioritization. Reuse an existing open-source implementation or library when it is technically suitable, maintainable, license-compatible and secure. If direct reuse is not appropriate, reproduce the useful interaction pattern or design it natively. Do not copy code, course content, audio, illustrations or datasets without checking their licenses and attribution requirements.

### 6.1 Reading and article learning — high priority

A dedicated reading experience should support:

- Import or open supported articles and learning texts.
- Tap a word to open a compact lookup panel without losing reading position.
- Show Chinese meaning, lemma, part of speech, noun gender/plural or verb information as relevant.
- Provide contextual meaning rather than blindly selecting the first dictionary translation.
- Generate or retrieve natural Italian example sentences with Chinese translations.
- Explain the word's meaning in the current sentence.
- Save the word or phrase to the learner's vocabulary collection.
- Add personal notes, highlights and bookmarks to words, sentences or paragraphs.
- Create a review item from a selected word or phrase.
- Show source and context so saved vocabulary is not detached from its original use.

AI-generated definitions and examples must be labelled or validated as generated where appropriate. Avoid presenting uncertain conjugations, translations or examples as authoritative facts.

### 6.2 Notes and personal learning library — high priority

- Create notes linked to a course lesson, article, sentence, word or video timestamp.
- Save the original Italian, Chinese explanation, learner's own notes and source.
- Search and filter saved notes and vocabulary.
- Revisit a saved item in its original context.
- Support export/backup in a documented, portable format.
- Keep personal notes and learning history local by default.

### 6.3 Subtitle and video learning — high priority

For supported local media or legally accessible subtitle sources:

- Display Italian and Chinese subtitles in a synchronized two-line layout.
- Support sentence-level replay/looping and seek-to-sentence.
- Allow hiding either language and hiding all subtitles for listening-first practice.
- Tap a subtitle word to open the same contextual dictionary/learning panel used by articles.
- Save words, sentences and timestamp-linked notes.
- Adjust playback speed and subtitle timing where possible.
- Preserve the relationship between the subtitle, audio timestamp and saved learning item.

Do not assume every streaming service permits subtitle extraction or modification. Respect service terms, DRM and copyright; support user-provided or otherwise authorized media/subtitles.

### 6.4 Listening and audio practice — high priority

- Audio-first mode with subtitles initially hidden.
- Sentence-level playback, repeat and speed controls.
- Italian transcript and Chinese translation revealed on demand.
- Shadowing and recording.
- Compare the learner's utterance with a reference transcript/audio where technically meaningful.
- Clearly distinguish speech recognition feedback from true pronunciation assessment; do not claim phoneme-level accuracy unless implemented and validated.

### 6.5 AI tutor and scenario role-play — high priority

- Explain Italian in Chinese at beginner levels.
- Answer questions about grammar, word choice, register and natural usage.
- Generate level-appropriate examples and exercises.
- Conduct practical role-play with defined scenario, learner level and communication goal.
- Correct errors with a concise explanation and a natural alternative.
- Encourage the learner to respond in Italian, but provide scaffolding when needed.
- Reuse the learner's current curriculum and saved vocabulary when relevant, without exposing private learning data unnecessarily.
- Avoid fabricating grammar rules or claiming certainty when unsure.

### 6.6 Adaptive practice and progress — high priority

- Review queue based on actual recall and mistakes.
- Mixed exercises: listening, reading, translation, recall, sentence construction and spoken response.
- Identify weak concepts and recommend the next useful lesson.
- Report progress by competency, not just streaks, points or number of completed cards.
- Include periodic unfamiliar-material tests to check transfer beyond memorized examples.


## 6.7 Built-in graded vocabulary and dictionary — high priority

The app should ship with a substantial, curated Italian vocabulary database so a learner can use it as a practical dictionary immediately after installation. Users must not be required to find, download or import a vocabulary file before the basic dictionary and learning workflows become useful.

### Built-in vocabulary coverage

- Research and evaluate legally reusable vocabulary lists and datasets from reputable educational, linguistic and open-source sources.
- Prioritize high-frequency Italian words and expressions, organized by CEFR level (A1, A2, B1, B2, C1 and C2 where reliable level data exists), frequency and practical topic.
- Include everyday Italian used in Italy, with particular attention to work, restaurants, shopping, transport, housing, health, services and social communication.
- Store source/provenance, license, version and any known limitations for every imported dataset.
- Do not treat every online "CEFR word list" as an official or complete CEFR vocabulary standard. Record whether a level is source-provided, independently reviewed or estimated.
- Deduplicate entries and normalize inflected forms to their lemmas while retaining useful searchable surface forms.
- Where reliable data is available, include Chinese meanings, part of speech, noun gender/plural, verb infinitive and conjugation information, pronunciation, collocations and example sentences. Missing or uncertain fields must remain explicitly unknown or pending review rather than be fabricated.
- Separate reusable lexical facts from copyrighted dictionary definitions, example sentences, audio and other protected content. Check each dataset's code/content/database license and attribution obligations before bundling it.

### Dictionary-first user experience

- Provide an immediately usable Italian-to-Chinese dictionary backed by the built-in vocabulary database.
- Support lookup by Italian word, common inflected form and phrase; return the lemma and relevant grammatical information where available.
- Allow users to search and browse by CEFR level, frequency band, topic and part of speech.
- Show a clear distinction between a dictionary entry, a word the learner has studied, and a word the learner has mastered.
- Allow one-tap saving to the learner's personal vocabulary collection, with source/context when the word came from a lesson, article, subtitle or scenario.
- Support offline lookup for the bundled dictionary data.
- Keep the built-in shared vocabulary database separate from each learner's personal notes, saved items and mastery history.

### Minimize user setup and manual imports

- Built-in curated vocabulary is the default starting point; importing a vocabulary file is optional, not a prerequisite.
- Provide optional import for personal lists and compatible external vocabulary files (for example CSV/TSV or documented formats) when users want to add material not already included.
- Detect likely duplicates during import, match entries to existing lemmas and let the user review ambiguous matches rather than creating duplicate records.
- Never require users to manually assemble a large word list merely to get a useful dictionary.
- Expand and update the bundled vocabulary dataset through versioned content updates, without silently overwriting personal notes or review history.

### Acceptance criteria

- A fresh installation can search common Italian vocabulary without importing anything.
- Common inflected forms resolve to useful dictionary entries when supported by the data.
- Search results expose source and confidence/quality status for level assignments and uncertain linguistic fields.
- Users can save a built-in entry into their personal learning list in one action.
- Dictionary lookup works offline for the bundled dataset.
- Optional imports merge safely with the built-in database, identify duplicates and preserve user data.

## 7. Daily learning guidance

Offer a flexible 45–60 minute reference routine:

- 10 min: listening-first preview.
- 15 min: structured lesson and Chinese explanation.
- 10 min: bilingual sentence-level listening and replay.
- 10 min: speaking and output.
- 10 min: active vocabulary/grammar recall.
- 5 min: real-life application or reflection.

Provide a shorter 15-minute fallback for busy days: listen to familiar Italian, recall a small set of previously learned items and produce a few sentences. Do not make a missed full session feel like failure.

## 8. Open-source and competitor research policy

Use open-source language-learning projects as learning references and potential dependencies, not as unquestioned product specifications.

Research candidates previously identified include:

- Language Transfer / Italian course materials: study its guided discovery and audio-first lesson structure; verify the exact app/repository, content rights and language of instruction.
- Italian A1–B1 vocabulary trainer: examine vocabulary, examples, reading and offline behavior; verify current repository identity, license and data quality.
- Parla: examine lesson progression, exercise variety and gamified feedback; verify whether the service is currently runnable and what backend it requires.
- LinguaCafe: examine reading workflow, word lookup and vocabulary capture; verify deployment cost, supported languages and license.
- Vocavox: examine native Android vocabulary-card and review interactions; verify current source, buildability, license and actual Chinese support.
- Andiamo and other CEFR/reading tools: examine contextual vocabulary capture and active-production exercises where the implementation and licensing can be verified.

For every candidate, record:

1. Exact repository URL and current maintenance/activity status.
2. License for source code and separate rights for content, audio, images and datasets.
3. Android-native, PWA, browser-only or self-hosted classification.
4. Online/offline behavior and backend/service dependencies.
5. Whether Chinese support means UI translation, dictionary translation or genuine Chinese teaching.
6. Actual user journey and usability observations from hands-on testing.
7. Reusable modules/data versus interaction patterns that should only be referenced.
8. Security, privacy, dependency and maintenance risks.
9. Candidate 2.0 feature, priority and acceptance test.

Do not claim a project has accurate Chinese teaching or can be reused until it has been checked. Avoid adding multiple tools that solve the same problem unless their learning value is clearly different.

## 9. Priority and staged delivery

### P0 — Learning foundation

- Confirmed teaching principles and lesson workflow.
- Coherent A1 curriculum and A2 progression plan.
- Accurate Chinese explanations paired with Italian originals.
- Audio-first listening with bilingual reveal.
- Vocabulary/phrase records with context and active recall.
- Basic scenario practice tied to the curriculum.

### P1 — High-value learning workflows

- Article/reading workspace with tap-to-lookup.
- Contextual definitions, example sentences and save-to-vocabulary.
- Linked notes, highlights and bookmarks.
- Sentence-level audio replay and listening tests.
- Adaptive spaced review and competency-based progress.
- Practical AI role-play and corrective feedback.

### P2 — Integrated media learning

- Synchronized Italian/Chinese subtitles.
- Subtitle word lookup and timestamp-linked notes.
- Import and organization of authorized reading/media materials.
- Shadowing and richer speech feedback.
- Cross-link vocabulary between lessons, articles, subtitles and scenarios.

### P3 — Advanced curriculum and refinement

- Progressive B1–C2 curriculum expansion.
- More advanced reading, writing and register practice.
- Richer learner analytics and personalized recommendations.
- Additional offline content packs and import/export workflows.

Priorities are planning guidance, not authorization to begin implementation. Each work package needs a bounded scope, technical review, tests and acceptance criteria before development.

## 10. Existing technology alignment

Reuse the existing architecture where it fits; do not replace working components merely to match a new roadmap.

- **Qwen3 local model:** Chinese explanations, level-aware tutoring, exercise generation and scenario dialogue, subject to quality and latency validation.
- **Whisper Tiny / Sherpa-ONNX ASR:** speech input and transcript assistance; ASR output must not be presented as definitive pronunciation scoring.
- **Android TTS:** reference speech and sentence playback; evaluate naturalness and Italian pronunciation.
- **Local encrypted memory/storage:** learner progress, vocabulary, notes and review scheduling, with privacy and data integrity preserved.
- **Existing streaming and model scheduling:** retain current resource-management constraints and optimize only through separately scoped, measured work.

Keep local-first behavior and make cloud processing opt-in where applicable. Do not send the full vocabulary database, private notes, recordings or learning history to cloud services by default.

## 11. Acceptance criteria for 2.0 learning quality

A feature is not accepted merely because its screen exists or a model returns text.

- **Teaching accuracy:** Italian and Chinese meanings, grammar explanations and examples are reviewed for correctness; uncertainty is surfaced.
- **Listening workflow:** the learner can listen with subtitles hidden, reveal bilingual text, replay and test comprehension again.
- **Contextual vocabulary:** tapping a word shows useful contextual information and can save the item with its source sentence.
- **Notes:** notes remain linked to the source item and can be found again.
- **Retention:** review scheduling responds to recall performance and tests both recognition and production.
- **Scenario transfer:** the learner can use target expressions in a new but related situation, not only repeat the lesson dialogue.
- **Accessibility/usability:** controls are clear, touch-friendly and usable with text scaling and normal navigation.
- **Offline/privacy:** offline claims are tested; sensitive learning data remains local unless the learner explicitly authorizes otherwise.
- **Evidence:** record exact source commit, tests, observed behavior and known limitations. Keep source, test, build and physical-device acceptance as separate evidence levels.

## 12. Scope and change-control guardrails

- This document is a 2.0 planning target only.
- Do not change the frozen 1.1.2 scope or merge 2.0 features into 1.1.2.
- Do not modify or overwrite the active performance optimization branch as part of this planning work.
- Do not build, package, sign or publish an APK as a consequence of this document.
- Do not start implementation simply because a capability appears in this roadmap; first define a bounded work package and confirm its dependencies and acceptance tests.
- Preserve existing project development rules, continuity protocol, test-reuse policy and evidence requirements.
- Prefer small, independent modules and reuse existing validated behavior to avoid unnecessary retesting and slow integration.
- Keep this roadmap updated as competitor research and hands-on learning reveal better priorities. Record decisions and evidence rather than adding features indiscriminately.

## 13. Definition of success

The 2.0 learning experience succeeds when the learner can:

- Understand why an Italian expression means what it means.
- Hear familiar and progressively unfamiliar Italian and understand it without relying on subtitles.
- Read authentic material, look up a word in context, save it and later recall it.
- Produce useful expressions without first translating every sentence from Chinese.
- Apply learned vocabulary and grammar in real-life situations in Italy.
- See honest evidence of improvement in listening, speaking, reading and writing.

The product should optimize for durable understanding and independent communication, not feature count, streaks or raw vocabulary totals.


## 14. Initial built-in vocabulary data-source research (2026-12-30)

This is an initial source assessment for the built-in dictionary goal in §6.7. It is research evidence, not approval to bundle any dataset. Before distribution, verify the exact source files, upstream rights, attribution text, share-alike obligations, database rights and any commercial-use restrictions.

### 14.1 Best candidates by role

| Source | Useful contribution | Initial assessment | Important limitation |
|---|---|---|---|
| Università per Stranieri di Perugia, *Profilo della lingua italiana* | Italian learner inventories and lexical lists for A1–B2, alongside grammar, functions and semantic areas | Highest-priority reference for CEFR-level assignment and curriculum alignment. The project describes expert/teacher validation. | The public site does not clearly state a reusable data license in the material reviewed. Do not copy/bundle its lexical inventories until reuse permission and terms are confirmed. |
| Tullio De Mauro, *Nuovo vocabolario di base* (NVdB, 2016) | Approximately 7,000 lemmas in three categories: Fondamentale (FO), Alto Uso (AU), Alta Disponibilità (AD) | High-priority reference for practical/basic vocabulary. The published methodology uses a broad, manually checked sample of contemporary texts and speaker judgments for availability words. | It is not a CEFR list. The publication page does not clearly grant a bulk redistribution license. Treat the list as reference-only until rights for extraction and bundling are clarified. |
| ItWaC frequency lists (GitHub: franfranz/Word_Frequency_Lists_ITA) | Lemmas, surface forms, POS and frequency measures for nouns, verbs and adjectives | Strong candidate for frequency ranking and inflected-form mapping. The repository declares an MIT license for its repository materials. | Confirm the provenance and rights of the underlying ItWaC corpus and generated data independently; a repository code license alone does not automatically settle upstream corpus/database rights. Coverage shown is primarily nouns, verbs and adjectives. |
| Kaikki / Wiktextract, Chinese Wiktionary edition | Structured dictionary data with Chinese glosses; the published index reports about 194,980 Italian-language senses in the Chinese-edition dictionary index | Promising candidate for Italian-to-Chinese lookup and grammatical metadata; downloadable raw JSONL is available (about 1.9 GB, compressed about 219.7 MB for the whole Chinese-edition extraction). | Sense count is not unique lemma count. Quality, duplicate senses, coverage and simplified/traditional Chinese consistency require sampling. Wiktionary-derived content carries CC BY-SA and GFDL terms; evaluate attribution and share-alike implications before bundling. |
| Kaikki / Wiktextract, Italian Wiktionary edition | Structured Italian-language dictionary entries with glosses and metadata in Italian | Useful as a supplementary Italian-language dictionary/morphology source and cross-check. | Not a Chinese dictionary. Same Wiktionary-derived licensing concerns; raw extraction is large (about 543 MB, compressed about 42.2 MB). |
| Sketch Engine Italian frequency lists | Publicly downloadable top 500 words and top 200 nouns, verbs and adjectives, lemmatized | Useful as a quick independent frequency sanity-check and benchmark. | The public page offers selected lists, not an unrestricted complete dataset. Confirm redistribution terms before inclusion; do not assume that a free download grants bundling rights. |
| Tatoeba | Downloadable Italian sentences and translations; some sentences are CC0 and the general download includes CC BY 2.0 FR material | Candidate for optional example-sentence material after filtering by the exact license of each sentence. | Translations inherit licensing constraints; audio is separately licensed by contributor. Start with verified CC0 originals only if sentence material is needed, and retain per-item provenance/license metadata. |
| Open Multilingual Wordnet / ItalWordNet | Linked lexical-semantic relations and multilingual synsets | Supplementary semantic cross-check or synonym/concept graph. | Not a graded learner vocabulary or complete bilingual dictionary; individual wordnets vary in size and accuracy. Verify component license and attribution (the cited catalog reports ODC-By 1.0 for ItalWordNet). |

### 14.2 Evidence and source links

- Perugia *Profilo della lingua italiana*: https://www.unistrapg.it/profilo_lingua_italiana/site/ and CVCL overview: https://cvcl.unistrapg.it/pagine/l-profilo-della-lingua-italiana-livelli-del-qcer-a1-a2-b1-b2
- De Mauro NVdB article and published list: https://www.internazionale.it/opinione/tullio-de-mauro/2016/12/23/il-nuovo-vocabolario-di-base-della-lingua-italiana
- ItWaC frequency lists: https://github.com/franfranz/Word_Frequency_Lists_ITA
- Kaikki Chinese Wiktionary raw data: https://kaikki.org/zhwiktionary/rawdata.html
- Kaikki Italian Wiktionary raw data: https://kaikki.org/itwiktionary/rawdata.html
- Sketch Engine Italian word lists: https://www.sketchengine.eu/italian-word-list/
- Tatoeba downloads and license notes: https://tatoeba.org/en/downloads
- Open Multilingual Wordnet: http://compling.hss.ntu.edu.sg/omw/

### 14.3 Recommended source strategy

1. **CEFR layer:** use Perugia as the principal reference for A1–B2, subject to permission. Do not invent C1/C2 word lists by extrapolating from A1–B2.
2. **Core everyday layer:** use NVdB as a high-value reference for basic and available vocabulary, subject to permission. Keep FO/AU/AD labels distinct from CEFR.
3. **Frequency layer:** evaluate ItWaC frequency data as a ranking signal, after checking the underlying corpus/data rights. Cross-check with Sketch Engine's public lists and other corpus evidence rather than treating one corpus as universal.
4. **Chinese dictionary layer:** prototype a quality sample from the Chinese Wiktionary extraction, while auditing licensing, sense quality and Chinese consistency. Use Italian Wiktionary and other licensed sources to cross-check morphology and meanings.
5. **Examples layer:** prefer independently authored examples or sentence data whose individual license is verified. Do not bundle Tatoeba audio merely because its sentence text is downloadable.
6. **Semantic layer:** consider Open Multilingual Wordnet only as a supplementary relationship resource, not as the primary dictionary.

### 14.4 Required validation before any dataset is accepted

For each candidate, record:
- Exact upstream URL, retrieval date, version/dump date and checksum.
- License of the specific data, not only the repository code; attribution text and share-alike/database obligations.
- Whether commercial distribution and offline redistribution are permitted.
- Unique lemma count, sense count, inflection coverage, POS coverage and duplicate rate.
- CEFR provenance: official/source-assigned, independently reviewed, estimated or unknown.
- Chinese script, translation quality, sense alignment and missing-field rates.
- Sampled accuracy for gender, plural, verb conjugation, register, collocations and examples.
- Final packaged size and update strategy.

Do not ship a source as part of the built-in dictionary until its license is cleared and a representative sample passes linguistic review. Where rights are unclear, use it only as a research reference and create independently authored data or obtain explicit permission.

### 14.5 Current conclusion

The most promising architecture is a **multi-source, provenance-aware lexical database** rather than importing one giant dictionary wholesale: CEFR classification from an authorized learner inventory; practical core vocabulary from an authorized basic-vocabulary source; frequency ranking from cleared corpus-derived lists; Chinese glosses and morphology from carefully audited, license-compatible dictionary data; and separately licensed examples. The app should expose source and confidence for level labels and uncertain fields. This research does not authorize implementation, APK builds or changes to the frozen 1.1.2/performance branches.


### 14.6 Additional morphology and frequency resources verified in follow-up review

The following sources improve coverage of inflected forms and frequency evidence. They are added as candidates, not yet approved for inclusion in an app release.

- **Flex It** (https://github.com/franfranz/Flex_it): documents 71,954 Italian noun/adjective word forms (33,637 noun types and 38,317 adjective types), annotated for frequency, inflection, gender, number and inflection class. The repository displays an MIT license. This is a particularly useful morphology candidate for noun gender/plural handling and adjective forms. Preserve attribution and verify dataset provenance and the exact license file before packaging.
- **LeFFI** (https://github.com/matteo-pellegrini/LeFFI): version 2.0.1 provides inflected forms for 2,743 Italian verb lexemes, covering 53 non-periphrastic paradigm cells, with IPA and COLFIS frequency information. It declares CC BY-SA 4.0. Useful for verb-form lookup and conjugation cross-checking, but share-alike compatibility must be assessed before combining or redistributing derived database content.
- **PAISÀ corpus and frequency lists** (https://www.corpusitaliano.it/en/contents/description.html): approximately 250 million words across about 380,000 Italian web documents, with downloadable lemma-frequency lists and annotated text. The project explicitly licenses the compiled corpus and derived information CC BY-NC-SA. This makes it unsuitable for a product that may be commercially distributed unless separate permission is obtained. It can still inform research where the terms permit.
- **CoLFIS** (CNR frequency lexicon; https://www.istc.cnr.it/en/node/76325): academically curated Italian written-frequency resource with free downloadable frequency files. The source page says the corpus is only available in an authorized portion and does not provide a clear blanket redistribution license for the frequency lexicon. Treat as research/reference pending permission and terms clarification.
- **Sketch Engine Italian lists** (https://www.sketchengine.eu/italian-word-list/): a limited selection of lemmatized frequency lists (including top 500 words and selected top-200 POS lists). Useful for cross-checking rankings, not as the main bundled dataset without explicit redistribution permission.
- **FrequencyWords / OpenSubtitles-derived lists**: the source documentation identifies content as CC BY-SA 4.0 and code as MIT. This may provide a media-dialogue frequency perspective, but the OpenSubtitles source and share-alike conditions must be checked carefully. Treat as an optional research comparator, not a default inclusion.

### 14.7 Updated selection decision

For the next research pass, prioritize these complementary roles:
1. **Noun/adjective morphology:** Flex It, subject to complete license/provenance validation.
2. **Verb conjugation lookup:** LeFFI, subject to CC BY-SA compatibility and attribution review.
3. **Frequency ranking:** compare ItWaC, CoLFIS, Sketch Engine and media-derived lists; do not rely on a single corpus or silently mix incompatible licenses.
4. **CEFR tagging:** keep Perugia as a reference candidate only until explicit reuse terms are established.
5. **Chinese glosses:** continue auditing Wiktionary-derived material, while considering an independently authored Chinese gloss layer for entries that cannot safely be redistributed.

A non-commercial dataset (for example PAISÀ's CC BY-NC-SA corpus) must not enter a distributable product merely because it is downloadable. If the future product's commercial status is undecided, default to sources whose verified terms permit the intended distribution, or obtain written permission.


### 14.8 License and Chinese-lookup follow-up (2026-12-30)

This pass checked the actual repository license files and dataset documentation more closely.

- **Flex It license check:** the repository's `LICENSE` file contains the MIT License and names F. Franzon (2021). The README explicitly asks users to acknowledge the 2021 research publication and explains that the noun/adjective source lists were obtained from Morph-It! and ItWac. The repository-level MIT grant is encouraging, but the upstream provenance means the exact data lineage and any upstream restrictions should still be confirmed before treating the CSVs as fully cleared for redistribution. Retain the publication citation and license notice if used. Sources: https://github.com/franfranz/Flex_it/blob/main/LICENSE and https://github.com/franfranz/Flex_it/blob/main/README.md.
- **LeFFI dataset-sheet verification:** the dataset card for LeFFI 2.0.1 reports 145,432 inflected forms and 2,744 lexemes, with a maximum paradigm size of 53 cells. The lexeme set is a frequency-based subset: GLAFF-IT verbs with COLFIS frequency >= 5. The IPA reflects the authors' Northern Italian pronunciation and does not distinguish close-mid/open-mid vowel pairs. The data sheet explicitly states CC BY-SA 4.0. This is a useful verb-form lookup source, but it is not a complete verb inventory; preserve attribution and assess share-alike implications before distributing adapted or incorporated database contents. Source: https://github.com/matteo-pellegrini/LeFFI/blob/main/data_sheet.md.
- **Wikidict-zh / Wikidata interwiki data:** https://github.com/open-dict-data/wikidict-zh publishes an `it-zh` dataset and reports 268,870 entries. Its README says the data consists of parallelized Wikidata interwiki-link data and declares CC0 based on Wikidata structured data. This is a promising low-friction candidate for generating a broad Italian-Chinese lookup index, but it must not be represented as a conventional bilingual dictionary: interwiki links connect knowledge-base pages/items and do not guarantee that the Italian and Chinese labels are exact lexical equivalents, translations, or learner-friendly glosses. Use it as a candidate/alias/concept seed only; sample and validate entries, filter proper names and non-lexical pages, and supplement meanings with reliable lexical sources or independently authored Chinese explanations. Check the precise data files and release/version before importing. Sources: https://github.com/open-dict-data/wikidict-zh and https://www.wikidata.org/wiki/Wikidata:Database_download.
- **Wiktionary database obligations:** the CC BY-SA 4.0 legal text explicitly addresses sui generis database rights. If all or a substantial part of a protected database is extracted and reused in another database, that database can itself be treated as adapted material for share-alike purposes. This makes it unsafe to assume that placing Wiktionary-derived entries inside a proprietary app database automatically avoids share-alike obligations. Obtain legal review or keep the source as a clearly separable, properly attributed dataset under compatible terms. Source: https://en.wiktionary.org/wiki/Wiktionary:CC-BY-SA.

#### Updated practical decision

1. Promote Wikidict-zh's Italian-Chinese mapping to a **CC0 candidate for discovery and cross-reference**, not a trusted translation dictionary. A quality sample is mandatory.
2. Keep Flex It as a **high-priority morphology candidate**, with the upstream Morph-It!/ItWaC provenance check still open.
3. Keep LeFFI as a **high-value but share-alike constrained verb morphology source**, with its limited lexeme selection and Northern-Italian IPA characteristics documented.
4. Do not treat any single repository's code license as proof that every bundled data file is unrestricted. Record licenses and provenance per dataset component.
5. The dictionary should expose a confidence/source distinction: verified Chinese gloss, Wikidata cross-reference, machine/independently authored explanation, and unresolved entry must not look identical to the learner.
