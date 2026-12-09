# Italian vocabulary sourcing and curation (Personal AI 1.1)

## Purpose

The A1–B2 catalog is a curated learner resource, not a copied textbook glossary and not a claim that one official exhaustive Italian CEFR word list exists. CEFR levels guide progression; each entry is reviewed for learner usefulness, level fit, meaning, part of speech, collocation and an original example.

## Reference sources and how to use them

These sources inform editorial selection and verification. They are references, not permission to copy protected explanations, examples, lesson text or complete datasets.

- [Università di Pavia – Vocabulary: Italian A1](https://cla.unipv.it/?page_id=53478): a university language-centre guide listing A1 everyday domains such as greetings, time, daily activities, public places, restaurants, accommodation, food, needs, weather, transport and city directions. Use it as a topic-coverage checklist, not as a ready-made app glossary.
- [CoLFIS – CNR frequency lexicon](https://www.cnr.it/en/institutes-databases/database/521/colfis): a lemmatized and part-of-speech-aware frequency resource based on written Italian from newspapers, magazines and books. Its source material is historical (newspapers from 1992–1994 plus magazines and books), so use it as one frequency signal, not as a complete picture of contemporary spoken Italian or learner difficulty.
- [DICI-A – Dizionario delle Collocazioni Italiane per Apprendenti](https://dici-a.it/it): a learner-oriented, corpus-based collocation dictionary. Its project describes balanced contemporary written and spoken Italian sources, frequency and dispersion measures, CEFR labels, definitions and examples. Use it to prioritize natural multi-word combinations and level-aware chunks; write original app examples.
- [Università per Stranieri di Perugia – DICI-A project](https://dici-a.it/): academic project context and methodology for collocations in Italian L2.
- [Università di Pavia – A1 course programme](https://cla.unipv.it/wp-content/uploads/2024/05/programmi-corsi-italiano-Copia-per-sito-CORSO-PRINCIPIANTI-logo-2019_aggiornato-2024.pdf): practical A1 outcomes include understanding everyday signs, directions, instructions and menus, asking for information, and handling familiar daily situations. Use these communicative outcomes to balance the word list with useful real-life language.

## Selection and validation rules

1. **Course alignment:** cover the communicative tasks and core vocabulary introduced in the corresponding A1, A2, B1 or B2 lessons. Every item listed as lesson vocabulary must resolve to a catalog entry or an explicit lemma/inflection alias. Reusable short lexical chunks belong in the catalog when learners should capture and review them; complete model sentences and open-ended sentence frames remain lesson patterns and are not mechanically counted as vocabulary entries.
2. **Frequency and dispersion:** prefer common words used across more than one context; do not treat a single corpus rank as a complete measure of usefulness.
3. **Spoken and written balance:** do not let a written-news frequency list dominate a learner catalog. Include everyday spoken requests, service interactions, directions, work communication and formal written language at suitable levels.
4. **Collocations and chunks:** include practical multi-word units such as *in ritardo*, *secondo me* and *alla luce di*, not only isolated headwords.
5. **Level fit:** assign levels pedagogically. A frequent word can appear later if its relevant meaning, register or grammatical use is more demanding.
6. **Original examples:** write new Italian example sentences for the app. Do not copy examples from a textbook, dictionary or corpus source.
7. **Quality gate:** verify spelling and accents, Chinese meaning, part of speech, natural collocation, CEFR suitability, duplicate identity and example grammar before adding an entry.
8. **Frequency metadata:** the app's `frequencyRank` is an internal ordering within each CEFR band; it must not be presented as a rank copied from CoLFIS or another external corpus.

## Current implementation note

The current development branch contains 32 original A1–B2 lessons (8 per level) and 558 catalog entries. These are branch-level implementation figures, not a fixed target or a release claim. There is no minimum, maximum or 700-entry quota: the catalog grows only when the complete course requires additional useful words or reviewable lexical chunks. Automated coverage checks verify that every item declared in each lesson's vocabulary list resolves to the catalog or an explicit lemma/inflection alias. Sentence patterns are taught and assessed as lesson content without padding the vocabulary catalog with whole example sentences.
