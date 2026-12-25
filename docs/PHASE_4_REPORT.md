# RecallKit — Phase 4 Report: Quiz Center & Learning Statistics

**Phase:** 4 — Quiz Center & Learning Statistics
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 23 December 2026

## 1. Executive summary

Phase 4 adds an offline multiple-choice Quiz Center, persisted quiz history with answer
inspection, and learning statistics on top of the existing Phase 1 flashcard, Phase 2 SM-2
spaced-repetition, and Phase 3 PDF import/reading foundation, without removing or breaking any
earlier functionality, user data, tests, schemas, or reports:

- **Quiz Center**: choose a deck and a question count bounded by that deck's eligible cards.
  Eligibility, max count, and a clear explanation are shown; generation is disabled when the
  deck lacks a usable question or fewer than four distinct normalized answers.
- **Quiz generation**: multiple-choice questions are built only from the selected deck's stored
  flashcards (never extracted from PDFs). Each question has one correct answer and three
  distinct distractors; blank/duplicate questions and answers are ignored, questions never
  repeat in an attempt, and both question order and option order are randomized with an
  injectable `Random`.
- **Quiz session**: immediate correct/incorrect feedback with accessible badges and semantics,
  answer locking, progress indicator, final score/correct/incorrect counts/percentage, restart,
  and transactional saving at completion with retry feedback if persistence fails.
- **Quiz History**: newest-first attempts showing deck name, completion date, score, question
  count, and correct/incorrect counts; each attempt opens a detail screen with the summary and
  every stored question, its four options, selected answer, correct answer, and outcome.
- **Learning Statistics**: total decks, total flashcards, total review events, quiz attempts,
  correct/incorrect answer totals, overall quiz accuracy, and recent persisted review/quiz
  activity. No streaks or invented metrics are shown.
- **Dashboard**: one new Quiz Overview card between the review overview and quick actions with
  entries to Quiz Center, Quiz History, and Statistics; existing hero, 2×2 metrics, progress,
  review overview, quick actions, and recent decks are preserved.
- **Room schema version 4**: new `quiz_attempts` and `quiz_attempt_questions` tables with
  foreign keys, indices, a unique `(attemptId, orderIndex)` constraint, explicit
  `MIGRATION_3_4` preserving all existing data, exported `4.json`, and no destructive fallback.
- **Localization/accessibility**: complete English/Persian resources (298 strings + 14 plurals
  in each locale), RTL/LTR, Light/Dark, accessible labels/state descriptions/live regions, and
  reuse of the existing shared design system.
- **Verification (latest local run)**: **342 JVM tests passed** (0 failures/errors/skipped);
  **46 instrumented tests compiled only** (no device/emulator/adb); **0 lint errors** with
  **12 warnings and 1 hint**; debug APK built (versionName `0.4.0`, versionCode `1`, size
  **14,634,456 bytes**, SHA-256
  `977697acf134dd8a4216c6007f78cd1c58bbdde64bd84a8a912b62930dae5424`).

No dependency, permission, backend, network access, AI, or cloud service was added. No staging,
commit, or push was performed, and no Phase 5 work was started.

## 2. Scope and preservation of earlier work

- **Preserved**: Phase 0 foundation, Phase 1 deck/flashcard CRUD and study screens, Phase 2 SM-2
  scheduling and review queue/session/history, Phase 3 PDF import/documents/reader, the shared
  design system, and prior reports (`docs/PHASE_0_REPORT.md`, `PHASE_1_REPORT.md`,
  `PHASE_2_REPORT.md`, `PHASE_3_REPORT.md`, `UI_UX_ENHANCEMENT_REPORT.md`) plus exported schemas
  `1.json`, `2.json`, and `3.json`.
- **Stable contracts**: existing Phase 1–3 repositories, use cases, models, and routes were not
  overloaded or changed for quizzes/statistics; functionality is exposed through new
  `QuizRepository`, `StatisticsRepository`, and their use cases. Existing routes remain valid;
  only `quiz`, `quiz/session/{deckId}?count={count}` (default count `5`),
  `quiz/history`, `quiz/attempt/{attemptId}`, and `statistics` were added.
- **No destructive fallback**: `RecallKitDatabase.create` registers
  `MIGRATIONS = RecallKitMigrations.ALL` (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`)
  and deliberately does not call `fallbackToDestructiveMigration()`.
- **No new permissions or dependencies**: `AndroidManifest.xml` still declares zero
  permissions. No library, plugin, or toolchain version changed; only `versionName` was bumped
  to `0.4.0` while `versionCode` remains `1`.
- **No redesign of prior screens**: the Dashboard only gains the new Quiz Overview card;
  existing cards, metrics, review flows, flashcard flows, document/reader flows, colors,
  typography, and navigation behavior are preserved.
- **Scope safety**: quizzes are generated exclusively from the selected deck's flashcards. PDF
  content is never extracted or used as quiz questions. No PDF text extraction, search, OCR,
  highlights, or annotations were added.

## 3. Implemented features and behavior

### 3.1 Quiz rules and generator (`domain/quiz/`)

- `QuizRules` defines `OPTIONS_PER_QUESTION = 4`, `DISTRACTORS_PER_QUESTION = 3`,
  `MIN_DISTINCT_ANSWERS = 4`, and `DEFAULT_QUESTION_COUNT = 5`. `normalize(text)` trims,
  collapses internal whitespace, and lowercases with `Locale.ROOT` for duplicate detection and
  answer comparison.
- `QuizEligibility` reports `eligibleQuestionCount` (unique normalized questions among cards
  with non-blank question and answer) and `distinctAnswerCount` (unique normalized answers).
  `canGenerate` is true only when there is at least one eligible question and at least four
  distinct normalized answers.
- `QuizGenerator.analyze(cards)` computes eligibility for Quiz Center. `generate(deckId,
  deckTitle, cards, questionCount, startedAt, random)` validates positive deck ID/count and
  non-negative start timestamp, deduplicates questions by normalized text (keeping the first
  card in input order), and rejects insufficient eligibility or a question count larger than
  the unique eligible count with `ValidationException(INSUFFICIENT_QUIZ_CARDS)`.
- Generation shuffles the unique eligible questions and takes the requested count, then for each
  selected card builds four options: its trimmed correct answer plus three distinct distractors
  drawn from the deck's unique answers excluding the normalized correct answer. Options are
  shuffled as well, and the correct option index is recorded; the correct answer is never used
  as a distractor. Non-positive card IDs become a `null` `flashcardId` snapshot reference.
- Invalid inputs raise `INVALID_DECK_ID` or `INVALID_QUESTION_COUNT`; a timestamp before zero
  raises `INVALID_QUIZ_SUBMISSION`. Seeded `Random` instances produce deterministic repeated
  runs and different seeds produce different question/option orders.

### 3.2 Scoring and submission validation (`domain/quiz/QuizScoring.kt`)

- `QuizScoring.percentage(correctCount, totalQuestions)` rejects negative values and
  `correctCount > totalQuestions`, returns `0.0` when `totalQuestions == 0`, and otherwise
  computes `correct / total × 100.0`.
- `QuizScoring.evaluate(question, selectedOptionIndex)` validates the question and selected
  index (`INVALID_QUIZ_OPTION_INDEX` when out of range) and returns the selected answer and
  correctness against `correctOptionIndex`.
- `QuizScoring.validateQuestion` verifies a non-blank question, exactly four non-blank and
  distinct normalized options, an in-range correct index, and that the option at the correct
  index matches the normalized `correctAnswer`; malformed data raises `INVALID_QUIZ_SUBMISSION`.
- `QuizScoring.grade(questions, selectedOptionIndices)` rejects empty or mismatched submissions,
  evaluates every question in order, and computes `QuizGrade` totals (`correctCount`,
  `incorrectCount`, `percentage`).

### 3.3 Domain, repositories, use cases, and dependency injection

- **Models** (`domain/model/`): `QuizModels.kt` defines `QuizDeckOption`, `QuizQuestion`,
  `GeneratedQuiz`, `QuizSubmission`, `QuizQuestionOutcome`, `QuizGrade`, `QuizAttempt`,
  `QuizAttemptQuestion`, and `QuizAttemptDetail`. `Statistics.kt` defines
  `LearningStatistics` (totals, overall accuracy, recent activity) and
  `RecentLearningActivity.Review`/`RecentLearningActivity.QuizCompleted`.
- **Repository interfaces**: `QuizRepository` exposes `observeQuizDecks()`,
  `generateQuiz(deckId, questionCount)`, `saveCompletedAttempt(submission)`,
  `observeHistory(limit = 200)`, and `observeAttemptDetail(attemptId)`;
  `StatisticsRepository` exposes `observeStatistics()` with a default recent-activity limit of
  10.
- **Use cases** (`domain/usecase/`): `GetQuizDecksUseCase`, `GenerateQuizUseCase`,
  `SaveQuizAttemptUseCase`, `GetQuizHistoryUseCase`, `GetQuizAttemptDetailUseCase`, and
  `GetStatisticsUseCase`. They validate IDs/counts/limits and delegate to repositories.
- **`QuizRepositoryImpl`**: observes deck summaries and all flashcards to compute eligibility
  per deck; loads the target deck and only that deck's cards to generate a quiz with an
  injected clock and `Random`. `saveCompletedAttempt` validates inputs and grades before
  opening a transaction, then in one `TransactionRunner` run re-checks the deck and referenced
  flashcards, stores the attempt (with `completedAt = max(startedAt, now)`, a trimmed deck-title
  snapshot, and null `deckId` when the deck is missing/deleted), inserts all question snapshots
  (null `flashcardId` when the card no longer exists), and rolls back atomically on failure.
  History emits newest-first; detail combines the attempt and its ordered questions (an
  existing attempt with no rows returns an empty question list; missing or non-positive IDs
  return `null`). Storage errors are translated to `DataAccessException` while preserving
  cancellation.
- **`StatisticsRepositoryImpl`**: combines `StatisticsDao.observeCounts()`,
  `ReviewDao.observeHistory(limit)`, and `QuizDao.observeAttempts(limit)` into
  `LearningStatistics`. Totals come only from stored rows; overall accuracy is derived from
  stored correct/incorrect totals (`0.0` when no answers exist). Recent activity merges reviews
  and completed quizzes, sorted by timestamp descending, then ID descending, then review before
  quiz, and is capped at the limit while totals remain complete.
- **DI**: `AppContainer` lazily wires `QuizRepositoryImpl` and `StatisticsRepositoryImpl` with
  existing Room DAOs/`RoomTransactionRunner` and exposes the six new use cases to
  `RecallKitApp`.
- **Validation errors**: `INVALID_QUESTION_COUNT`, `INSUFFICIENT_QUIZ_CARDS`,
  `INVALID_QUIZ_SUBMISSION`, and `INVALID_QUIZ_OPTION_INDEX` were added to `ValidationError`
  and mapped to localized messages in `ValidationErrorMessages.kt`.

### 3.4 Quiz Center UI (`feature/quiz/QuizCenterScreen.kt`, `QuizCenterViewModel.kt`)

- Lists decks with description, total cards, eligible question count, distinct answer count,
  and selection state; ineligible decks explain why generation is disabled (no eligible
  questions or fewer than four different answers).
- Selecting an eligible deck clamps the question count to `1..maxQuestions` and starts at the
  default `5` when available; ineligible/absent selections cannot start. Plus/minus controls
  carry localized content descriptions and respect the eligible range. A live deck stream
  removes stale selections and re-clamps the count when cards change.
- Loading, empty, error-with-retry, selected/unselected, and not-ready states are present.
  Top-level entries open Quiz History and Learning Statistics; starting a quiz navigates with
  the deck ID and selected count. The ViewModel exposes a single state flow and never touches
  DAOs directly.

### 3.5 Quiz session UI (`feature/quiz/QuizSessionScreen.kt`, `QuizSessionViewModel.kt`)

- Generates the quiz on entry and supports loading, specific error states (missing deck,
  insufficient content, invalid request, generic load failure with retry), and guarded input
  while generation is suspended.
- Shows question progress, question text, and four option cards. Selecting an option locks the
  answer, evaluates it immediately, and shows both a textual correct/incorrect badge and
  feedback panel with the correct/your answer; colors are never the only cue. Option cards
  expose `stateDescription` semantics and decorative markers are hidden from accessibility;
  feedback and save status use polite live regions. Next/Finish advances through the quiz.
- Finishing grades all answers, saves the completed attempt transactionally, locks
  interactions while saving, and shows the final completion card: score percentage, correct
  count, incorrect count, total questions, and saved status. Save failures show a retry action
  without discarding the result; restart reloads a fresh randomized quiz and resets progress;
  actions navigate to quiz history or back to the center.

### 3.6 Quiz History and attempt detail

- **History** (`QuizHistoryScreen.kt`, `QuizHistoryViewModel.kt`): observes newest-first
  attempts with loading, empty, error-with-retry, and reactive updates; each card shows deck
  name, localized completion date, score percentage, question count, and correct/incorrect
  counts, and opens the attempt detail for that attempt ID.
- **Attempt detail** (`QuizAttemptDetailScreen.kt`, `QuizAttemptDetailViewModel.kt`): loads
  the stored attempt and ordered question snapshots; shows loading, error-with-retry, and
  missing/not-found states. The summary repeats deck title, completion date, score, and counts;
  each question card shows the question, all four options, the selected answer, the correct
  answer, and a correctness badge so history remains inspectable even if the original deck or
  cards were deleted later.

### 3.7 Learning Statistics UI (`feature/statistics/StatisticsScreen.kt`, `StatisticsViewModel.kt`)

- Exposes totals using the shared 2×2 metric cards: total decks, total flashcards, total
  review events, and quiz attempts. A separate quiz-accuracy card shows overall accuracy,
  correct/incorrect answer totals, and answered-question count, or an explicit empty prompt
  when no quiz answers exist.
- Recent activity lists stored review events and completed quiz attempts (newest first, capped
  at 10); quiz activity opens the attempt detail. Empty, loading, error-with-retry, and
  reactive updates are supported. No streak, invented target, or synthetic metric is displayed.

### 3.8 Navigation, Dashboard, design, localization, and accessibility

- **Routes** (`core/navigation/RecallKitRoutes.kt`): `QUIZ_CENTER = "quiz"`,
  `QUIZ_SESSION_PATTERN = "quiz/session/{deckId}?count={count}"`,
  `QUIZ_HISTORY = "quiz/history"`,
  `QUIZ_ATTEMPT_DETAIL_PATTERN = "quiz/attempt/{attemptId}"`, and
  `STATISTICS = "statistics"`. Builders reject non-positive IDs/counts; route parsing rejects
  malformed/non-positive values. The session route declares `count` with default `"5"`; a
  malformed explicit count maps to an invalid-request state rather than silently changing the
  user's choice. Back navigation from session/history uses dashboard-pop behavior and
  `launchSingleTop`.
- **Dashboard** (`feature/dashboard/DashboardScreen.kt`, `DashboardViewModel.kt`): combines
  deck summaries, review summary, and persisted statistics. The new `QuizOverviewCard` sits
  between the review overview and quick actions, shows attempt count and overall accuracy when
  attempts exist (otherwise a no-attempts prompt), and provides Quiz Center, Quiz History, and
  Statistics actions. Existing hero, 2×2 metrics, progress, review overview, quick actions, and
  recent decks retain their layout and visual identity.
- **Localization**: English (`res/values/strings.xml`) and Persian
  (`res/values-fa/strings.xml`) each contain **298 strings + 14 plurals (312 entries)**, with
  identical key sets, no duplicate names, and no missing translations. Persian includes the
  quiz/statistics/dashboard strings with RTL-friendly icons and layout; plurals cover question
  counts, deck counts, history counts, and activity counts.
- **Design system and accessibility**: screens reuse `Scaffold`, `RecallCard`, `MetricCard`,
  `InfoPill`, `GradientProgressBar`, `GradientIconBadge`, `QuickActionCard`, shared buttons,
  typography, spacing, rounded shapes, and Light/Dark color tokens. Added glyphs
  `RecallGlyphs.QUIZ` and `RecallGlyphs.STATISTICS`. New controls have content descriptions,
  semantics/state descriptions, live regions, readable text feedback, and ≥48dp touch targets
  consistent with prior phases.

## 4. Database architecture and migration

### 4.1 Configuration

- `RecallKitDatabase` (`core/database/RecallKitDatabase.kt`): entities `DeckEntity`,
  `FlashcardEntity`, `CardReviewStateEntity`, `ReviewEventEntity`, `DocumentEntity`,
  `QuizAttemptEntity`, and `QuizAttemptQuestionEntity`; `version = 4`; `exportSchema = true`;
  database name `recallkit.db`.
- Exported schemas:
  - `app/schemas/.../1.json` — unchanged (`identityHash 6d60d23c9809ce85c4e2f02ff7118466`).
  - `.../2.json` — unchanged (`identityHash 36438d8139f6c3ed9ec4f5438b952947`).
  - `.../3.json` — unchanged (`identityHash e52f69dc6eb6cc1a351e6f703b1d49e4`).
  - `.../4.json` — generated by KSP (`identityHash 4c4077dbcef69980d40438d5f6b62e01`).
- `MIGRATIONS = RecallKitMigrations.ALL` = `arrayOf(MIGRATION_1_2, MIGRATION_2_3,
  MIGRATION_3_4)`.
- All columns remain primitives, `String`, `Long`, or `Double`; no type converters were needed.

### 4.2 Schema version 4 additions

| Table | Columns | Keys, constraints, indices |
|---|---|---|
| `quiz_attempts` | `id`, `deckId` (nullable), `deckTitle`, `startedAt`, `completedAt`, `totalQuestions`, `correctCount`, `incorrectCount`, `percentage` | PK `id` auto-generated; FK `deckId → decks(id)` `ON DELETE SET NULL`; indices `index_quiz_attempts_deckId`, `index_quiz_attempts_completedAt` |
| `quiz_attempt_questions` | `id`, `attemptId`, `flashcardId` (nullable), `orderIndex`, `questionText`, `option1`–`option4`, `correctOptionIndex`, `selectedOptionIndex`, `correctAnswer`, `selectedAnswer`, `isCorrect` | PK `id` auto-generated; FK `attemptId → quiz_attempts(id)` `ON DELETE CASCADE`; FK `flashcardId → flashcards(id)` `ON DELETE SET NULL`; indices `index_quiz_attempt_questions_attemptId`, `index_quiz_attempt_questions_flashcardId`; unique index `index_quiz_attempt_questions_attemptId_orderIndex` on `(attemptId, orderIndex)` |

`QuizDao` inserts attempts/questions with `ABORT`, observes attempts ordered
`completedAt DESC, id DESC LIMIT :limit`, observes one attempt, and observes questions for an
attempt ordered by `orderIndex`. `StatisticsDao` exposes reactive aggregate counts for decks,
flashcards, review events, quiz attempts, and quiz correct/incorrect totals.

### 4.3 Explicit migration `3 → 4` (`core/database/RecallKitMigrations.kt`)

`MIGRATION_3_4` executes:

1. `CREATE TABLE IF NOT EXISTS quiz_attempts (...)` with nullable `deckId`, `REAL percentage`,
   and `FOREIGN KEY(deckId) REFERENCES decks(id) ON UPDATE NO ACTION ON DELETE SET NULL`.
2. `CREATE INDEX IF NOT EXISTS index_quiz_attempts_deckId ON quiz_attempts (deckId)`.
3. `CREATE INDEX IF NOT EXISTS index_quiz_attempts_completedAt ON quiz_attempts (completedAt)`.
4. `CREATE TABLE IF NOT EXISTS quiz_attempt_questions (...)` with both foreign keys
   (`attemptId` cascade, `flashcardId` set-null).
5. `CREATE INDEX IF NOT EXISTS index_quiz_attempt_questions_attemptId` and `..._flashcardId`.
6. `CREATE UNIQUE INDEX IF NOT EXISTS index_quiz_attempt_questions_attemptId_orderIndex ON
   quiz_attempt_questions (attemptId, orderIndex)`.

No statement alters or deletes rows in `decks`, `flashcards`, `card_review_state`,
`review_events`, or `documents`, so all existing decks, cards, schedules, review events, and
document metadata survive unchanged. The generated `4.json` SQL, foreign keys, and indices were
verified to match this migration.

## 5. Files created and modified

Because the repository has no commits, Git reports all files as untracked. Relative to Phase 3,
this phase added/updated the following.

### Created — production code

- **Schema**:
  `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/4.json`
- **Room** (`.../core/database/`): `QuizAttemptEntity.kt`, `QuizAttemptQuestionEntity.kt`,
  `QuizDao.kt`, `StatisticsDao.kt`, `StatisticsProjections.kt`
- **Domain models** (`.../domain/model/`): `QuizModels.kt`, `Statistics.kt`
- **Quiz rules/scoring** (`.../domain/quiz/`): `QuizGenerator.kt`, `QuizScoring.kt`
- **Domain repositories** (`.../domain/repository/`): `QuizRepository.kt`,
  `StatisticsRepository.kt`
- **Domain use cases** (`.../domain/usecase/`): `GetQuizDecksUseCase.kt`,
  `GenerateQuizUseCase.kt`, `SaveQuizAttemptUseCase.kt`, `GetQuizHistoryUseCase.kt`,
  `GetQuizAttemptDetailUseCase.kt`, `GetStatisticsUseCase.kt`
- **Repositories** (`.../data/repository/`): `QuizRepositoryImpl.kt`,
  `StatisticsRepositoryImpl.kt`
- **Quiz feature** (`.../feature/quiz/`): `QuizCenterViewModel.kt`, `QuizCenterScreen.kt`,
  `QuizSessionViewModel.kt`, `QuizSessionScreen.kt`, `QuizHistoryViewModel.kt`,
  `QuizHistoryScreen.kt`, `QuizAttemptDetailViewModel.kt`, `QuizAttemptDetailScreen.kt`,
  `QuizComponents.kt`, `QuizFormatting.kt`
- **Statistics feature** (`.../feature/statistics/`): `StatisticsViewModel.kt`,
  `StatisticsScreen.kt`
- **Docs**: `docs/PHASE_4_REPORT.md` (this report)

### Modified — production code

- `core/database/RecallKitDatabase.kt` — added quiz entities/DAOs, version 4, migration
  registration
- `core/database/RecallKitMigrations.kt` — added `MIGRATION_3_4` and extended `ALL`
- `data/mapper/EntityMappers.kt` — quiz entity ↔ domain mappings and accuracy helper
- `core/navigation/RecallKitRoutes.kt` — added quiz center/session/history/attempt-detail and
  statistics routes, builders, validation, and parsing
- `core/ui/RecallKitApp.kt` — added six destinations and wiring; dashboard callbacks
- `core/ui/ValidationErrorMessages.kt` — localized mappings for new validation errors
- `core/ui/components/DesignComponents.kt` — `RecallGlyphs.QUIZ` and `STATISTICS`
- `domain/exception/DomainExceptions.kt` — added `INVALID_QUESTION_COUNT`,
  `INSUFFICIENT_QUIZ_CARDS`, `INVALID_QUIZ_SUBMISSION`, `INVALID_QUIZ_OPTION_INDEX`
- `di/AppContainer.kt` — quiz/statistics repositories, generator, and use cases
- `feature/dashboard/DashboardViewModel.kt` — combines persisted statistics into UI state
- `feature/dashboard/DashboardScreen.kt` — adds `QuizOverviewCard` and callbacks
- `res/values/strings.xml` and `res/values-fa/strings.xml` — quiz/statistics/dashboard strings
- `app/build.gradle.kts` — only `versionName` bumped to `0.4.0`
- `README.md`, `docs/ARCHITECTURE.md`, `docs/DEVELOPMENT_SETUP.md` — Phase 4 documentation

### Created — tests

- **JVM (`app/src/test/java/com/berlin2100/recallkit/`)**:
  - `domain/QuizGeneratorTest.kt`
  - `domain/QuizScoringTest.kt`
  - `domain/QuizUseCasesTest.kt`
  - `data/QuizRepositoryImplTest.kt`
  - `data/StatisticsRepositoryImplTest.kt`
  - `feature/quiz/QuizCenterViewModelTest.kt`
  - `feature/quiz/QuizSessionViewModelTest.kt`
  - `feature/quiz/QuizHistoryViewModelTest.kt`
  - `feature/quiz/QuizAttemptDetailViewModelTest.kt`
  - `feature/statistics/StatisticsViewModelTest.kt`

### Modified — tests

- **JVM**:
  - `core/navigation/RecallKitRoutesTest.kt` — added quiz/statistics route parsing coverage
  - `feature/dashboard/DashboardViewModelTest.kt` — added statistics/quiz-summary coverage
  - `testing/FakeDaos.kt` — added `FakeQuizDao`/`FakeStatisticsDao` and failure/call counters
  - `testing/Fakes.kt` — added quiz/statistics fakes, gate/failure/call tracking, and
    transaction snapshot integration
- **Instrumented**:
  - `core/database/RecallKitDatabaseTest.kt` — version 4 expectations and quiz persistence,
    constraints, rollback, and statistics tests
  - `core/database/RecallKitMigrationTest.kt` — 3 → 4 migration and full 1 → 4 chain tests

### Unchanged

- Gradle version catalog, root/wrapper files, `AndroidManifest.xml` (zero permissions), theme
  resources/tokens, existing Phase 1–3 production models/repositories/use cases except additive
  wiring listed above, `app/schemas/.../1.json`–`3.json`, and all prior reports
  (`PHASE_0_REPORT.md`, `PHASE_1_REPORT.md`, `PHASE_2_REPORT.md`, `PHASE_3_REPORT.md`,
  `UI_UX_ENHANCEMENT_REPORT.md`).

## 6. Dependency and toolchain versions

No dependency was added or upgraded in Phase 4. Versions remain those of Phases 1–3:

| Component | Version |
|---|---|
| Gradle | 9.9.4 (wrapper, checksum pinned) |
| Android Gradle Plugin | 9.5.3 |
| Kotlin + Compose compiler plugin | 2.5.0 |
| KSP | 2.3.16 |
| Room | 2.8.5 (runtime + compiler via KSP; `room-ktx` intentionally absent) |
| Compose BOM | 2026.12.00 |
| Navigation Compose | 2.10.2 |
| Lifecycle | 2.11.1 |
| Activity Compose | 1.13.0 |
| Coroutines Test | 1.11.0 |
| JUnit | 4.13.2 |
| AndroidX Test | core-ktx 1.7.0, ext:junit 1.3.0, runner 1.7.0 |
| compileSdk / minSdk / targetSdk | 37.1 / 26 / 37 |
| Build-Tools | 37.0.0 |
| JDK | 17 |
| app versionName / versionCode | `0.4.0` / `1` |

Unit-test dependencies remain only JUnit and `kotlinx-coroutines-test`; no mocking library was
added (hand-written fakes continue to be used).

## 7. Verification results

All Gradle commands were run locally on Termux/ARM64 with the documented flags:

```bash
./gradlew <tasks> --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1680m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain
```

### 7.1 Kotlin compilation and Room/KSP code generation

- `:app:compileDebugKotlin` (including `kspDebugKotlin`, Room code generation, schema export,
  and resource processing): **BUILD SUCCESSFUL**. Only pre-existing non-fatal compiler warnings
  in PDF/document/reader files were reported; no errors.
- `app/schemas/.../4.json` was generated with `identityHash
  4c4077dbcef69980d40438d5f6b62e01`; `1.json`/`2.json`/`3.json` are unchanged. The v4 schema SQL,
  foreign keys, and indices match `MIGRATION_3_4`.

### 7.2 JVM unit tests (executed locally)

Command: `./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin …`
Result: **BUILD SUCCESSFUL in 7m 27s** — **342 tests completed, 0 failed, 0 errors, 0 skipped**
(XML results in `app/build/test-results/testDebugUnitTest/`).

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `AppIdentityTest` (Phase 0, retained) | 2 | 0 | 0 | 0 |
| `RecallKitRoutesTest` (incl. quiz/statistics routes) | 6 | 0 | 0 | 0 |
| `DeckRepositoryImplTest` | 10 | 0 | 0 | 0 |
| `FlashcardRepositoryImplTest` | 13 | 0 | 0 | 0 |
| `ReviewRepositoryImplTest` | 13 | 0 | 0 | 0 |
| `QuizRepositoryImplTest` (new) | 18 | 0 | 0 | 0 |
| `StatisticsRepositoryImplTest` (new) | 7 | 0 | 0 | 0 |
| `DocumentFileStoreTest` | 13 | 0 | 0 | 0 |
| `DocumentRepositoryImplTest` | 31 | 0 | 0 | 0 |
| `DeckUseCasesTest` | 8 | 0 | 0 | 0 |
| `DocumentUseCasesTest` | 19 | 0 | 0 | 0 |
| `FlashcardUseCasesTest` | 8 | 0 | 0 | 0 |
| `QuizGeneratorTest` (new) | 18 | 0 | 0 | 0 |
| `QuizScoringTest` (new) | 17 | 0 | 0 | 0 |
| `QuizUseCasesTest` (new) | 14 | 0 | 0 | 0 |
| `ReviewUseCasesTest` | 8 | 0 | 0 | 0 |
| `Sm2SchedulerTest` | 15 | 0 | 0 | 0 |
| `DashboardViewModelTest` (updated) | 7 | 0 | 0 | 0 |
| `DocumentListViewModelTest` | 12 | 0 | 0 | 0 |
| `DeckDetailsViewModelTest` | 9 | 0 | 0 | 0 |
| `DeckListViewModelTest` | 8 | 0 | 0 | 0 |
| `FlashcardEditorViewModelTest` | 10 | 0 | 0 | 0 |
| `FlashcardStudyViewModelTest` | 6 | 0 | 0 | 0 |
| `QuizCenterViewModelTest` (new) | 6 | 0 | 0 | 0 |
| `QuizSessionViewModelTest` (new) | 10 | 0 | 0 | 0 |
| `QuizHistoryViewModelTest` (new) | 4 | 0 | 0 | 0 |
| `QuizAttemptDetailViewModelTest` (new) | 5 | 0 | 0 | 0 |
| `PdfReaderViewModelTest` | 23 | 0 | 0 | 0 |
| `ReviewHistoryViewModelTest` | 4 | 0 | 0 | 0 |
| `ReviewQueueViewModelTest` | 5 | 0 | 0 | 0 |
| `ReviewSessionViewModelTest` | 9 | 0 | 0 | 0 |
| `StatisticsViewModelTest` (new) | 4 | 0 | 0 | 0 |
| **Total** | **342** | **0** | **0** | **0** |

Phase 4 added **106 JVM tests**: 103 across 10 new test classes plus 1 in
`RecallKitRoutesTest` and 2 in `DashboardViewModelTest`.

Coverage highlights:

- **Generator (`QuizGeneratorTest`, 18)**: normalization/whitespace/lowercasing; eligibility
  analysis with blanks/duplicates; ineligible decks (no cards, fewer than four distinct
  answers); ready decks; four distinct options and valid correct answer; count equal to eligible
  count; minimal eligible deck; duplicate-question collapsing keeping first card; duplicate
  normalized answers never used as distractors; deterministic same-seed generation and
  different-seed order randomization; trimming of question/answer/deck title; zero start
  timestamp accepted; invalid deck/question count/timestamp and excess count rejected;
  non-positive card IDs become null snapshot IDs.
- **Scoring (`QuizScoringTest`, 17)**: percentage edge cases (zero questions, standard values,
  negative/excess counts rejected); correct/incorrect evaluation; out-of-range selection
  rejected; question validation (blank question/options, wrong option count, normalized
  duplicates, out-of-range correct index, correct-answer mismatch, normalized match accepted);
  full grading (ordering, totals, all-correct/all-wrong); empty/mismatched/invalid submissions
  rejected.
- **Quiz use cases (`QuizUseCasesTest`, 14)**: delegation of all six quiz use cases; validation
  of deck ID/question count/submission/limits before repository calls; invalid attempt IDs
  handled without observation; failure propagation.
- **Quiz repository (`QuizRepositoryImplTest`, 18)**: eligibility mapping and deck order;
  deck-scoped generation with injected randomness/timestamp; invalid/missing/insufficient
  failures; storage error translation; atomic attempt/question persistence; completion
  timestamp clamping; nulled unknown deck and card references while keeping snapshots; skipping
  card lookup when no positive IDs; validation before transaction; rollback on question insert,
  attempt insert, and deck lookup failures; history ordering/limit validation/flow failures;
  detail mapping, empty-question existing attempt, missing/non-positive IDs, and flow failures.
- **Statistics repository (`StatisticsRepositoryImplTest`, 7)**: empty defaults; persisted
  counts and accuracy; boundary/repeating-decimal accuracy; merged recent activity sorting with
  timestamp/ID/type tie-breaks; limit enforcement while totals stay from counts; reactive updates
  after persisted changes; storage failure translation from each source.
- **Quiz Center ViewModel (`QuizCenterViewModelTest`, 6)**: loading then deck exposure with no
  initial selection; empty state; selection/clamping/start eligibility; ineligible selection at
  default count; retry after load failure; live deck updates removing stale selection and
  re-clamping count.
- **Quiz Session ViewModel (`QuizSessionViewModelTest`, 10)**: initial generation/state;
  suspended-generation loading and ignored input; specific load errors and retry; invalid
  deck/count request without repository call; locking selection and navigation across
  questions; finish scoring/saving and save-lock; all-correct full score; save failure and retry
  persistence; restart reloading fresh quiz and resetting progress; invalid generated question
  failing finish without saving.
- **History/Attempt Detail/Statistics ViewModels (4 + 5 + 4)**: loading/empty/error/retry and
  reactive updates; history default limit; not-found/missing/non-positive attempt handling;
  detail updates/deletion; statistics empty zero state and reactive updates.
- **Routes and Dashboard (6 + 7)**: route stability/builders/validation/parse helpers;
  dashboard quiz statistics exposure/reactive updates and statistics failure handling.
- **Test corrections during verification**: fixed test-only issues in
  `QuizRepositoryImplTest` (seed helpers now stack decks/cards; insufficient-card call count
  updated for card loading before eligibility evaluation; existing attempt without question
  rows now expects an empty-question detail), `StatisticsRepositoryImplTest` (distinct deck IDs
  via fixtures; unconfined collector for deterministic reactive update; expected flashcard
  count), and `QuizUseCasesTest` (valid submission selections). No production behavior was
  weakened. One instrumented test expectation in `RecallKitDatabaseTest` was corrected from
  totalQuestions 2 to the seeded value 1.

### 7.3 Instrumented tests (compiled only — not executed)

Command: `./gradlew :app:compileDebugAndroidTestKotlin …`
Result: **BUILD SUCCESSFUL** (compiled together with the JVM test run above); **46 tests** across
6 classes compiled, with no Android-test compilation warnings/errors.

| Test class | Tests | Coverage |
|---|---:|---|
| `RecallKitDatabaseTest` | 18 | Version 4 + migrations registered; Phase 1/2/3 CRUD, projections, constraints, cascade, rollback, document flows; quiz repository persistence, quiz foreign keys/unique index/deletion semantics, quiz save rollback, statistics aggregation |
| `RecallKitMigrationTest` | 5 | Real SQLite v1 → latest, v2 → latest, v3 → v4, and full v1 → v4 via production migrations: decks/cards/schedules/review history/documents preserved, quiz tables created with indices, `PRAGMA foreign_key_check` clean, documents and quiz work after full chain |
| `AndroidPdfDocumentRendererTest` | 9 | Native `PdfRenderer` session open/page count, page rendering dimensions/background, width clamping, missing/corrupt PDF errors, out-of-range page rejection, multiple sessions, idempotent close/bitmap release |
| `DocumentRoomIntegrationTest` | 6 | Real Room document flows: insert/observe ordering/SHA lookup/duplicate constraint rejection, update page count and reading progress, delete, flow emission updates |
| `RepositoryRoomIntegrationTest` | 5 | Preserved Phase 1 end-to-end deck/card flows under real Room |
| `ReviewRoomIntegrationTest` | 3 | Preserved Phase 2 initial schedule, review flow, and persistence across reopen |
| **Total** | **46** | **Compiled locally, not executed** |

These tests were **not executed**: this environment has no working `adb`, device, or emulator,
and `.github/workflows/android-ci.yml` does not run `connectedDebugAndroidTest`. They must be
run on a device/emulator with `./gradlew connectedDebugAndroidTest` before claiming runtime
migration, quiz persistence, statistics aggregation, PDF rendering, or UI verification.

### 7.4 Android lint and debug APK build (executed locally)

Command: `./gradlew :app:lintDebug :app:assembleDebug …` (same flags as above)
Result: **BUILD SUCCESSFUL in 22m 31s**; lint completed and `:app:assembleDebug` produced the
debug APK in the same invocation (report:
`app/build/reports/lint-results-debug.html`, also `.txt`, `.xml`, `.sarif`).

Lint summary: **0 errors, 12 warnings, 1 hint**.

| Severity | Location | Issue |
|---|---|---|
| Warning | `PdfReaderViewModel.kt:293` | `EmptySuperCall` — unnecessary `super.onCleared()` (pre-existing) |
| Warning | `gradle/libs.versions.toml:7` | `GradleDependency` — `activity-compose 1.13.1` available (pre-existing; no dependency changes in this phase) |
| Warning | `PdfReaderScreen.kt:143` | `LocalContextResourcesRead` — display metrics read from `LocalContext.current.resources` (pre-existing) |
| Warning | `res/values/strings.xml:338` | `PluralsCandidate` — `quiz_result_correct` formats `%1$d correct` |
| Warning | `res/values/strings.xml:339` | `PluralsCandidate` — `quiz_result_incorrect` formats `%1$d incorrect` |
| Warning | `res/values/strings.xml:393` | `PluralsCandidate` — `statistics_activity_quiz_score` formats `%2$d of %3$d correct` |
| Warning | `res/values/strings.xml:320` | `UnusedResources` — `R.string.quiz_option_label` |
| Warning | `res/values/strings.xml:336` | `UnusedResources` — `R.string.quiz_result_title` |
| Warning | `res/values/strings.xml:338` | `UnusedResources` — `R.string.quiz_result_correct` |
| Warning | `res/values/strings.xml:339` | `UnusedResources` — `R.string.quiz_result_incorrect` |
| Warning | `res/values/strings.xml:347` | `UnusedResources` — `R.plurals.quiz_question_count` |
| Warning | `AndroidPdfDocumentRenderer.kt:74` | `UseKtx` — suggestion to use `createBitmap` (pre-existing) |
| Hint | `PdfReaderScreen.kt:181` | `AutoboxingStateCreation` — suggestion to use `mutableIntStateOf` (pre-existing) |

No lint errors were reported; the task passes. The 4 pre-existing warnings and 1 hint remain
from Phase 3; the 8 new warnings are formatting/unused-resource suggestions for quiz strings
kept for localization parity. They were documented rather than removing resources or changing
dependency versions in this phase.

| APK property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **14,634,456 bytes** (13.96 MiB) |
| SHA-256 | `977697acf134dd8a4216c6007f78cd1c58bbdde64bd84a8a912b62930dae5424` |
| Package | `com.berlin2100.recallkit` |
| versionCode / versionName | `1` / `0.4.0` |
| minSdk / targetSdk / compileSdk | `26` / `37` / `37` (37.1 specified in Gradle) |
| Signing | Debug certificate (`C=US, O=Android, CN=Android Debug`); APK Signature Scheme v2 verified; 2048-bit RSA; signer cert SHA-256 `fb4136287e838ee6c31b15fd55372dd219f0dbdbfa00ff27f35851217a33ce82` |
| Metadata check | `aapt2 dump badging` (Termux `aapt2`) confirmed package/version/launchable `MainActivity`; `apksigner verify --verbose --print-certs` confirmed v2 signature |
| Permissions | Manifest declares zero permissions; merged badging shows no storage or network permissions (only the AndroidX internal signature-level `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) |

### 7.5 Remote CI status

`.github/workflows/android-ci.yml` is unchanged from Phases 0–3: lint, JVM unit tests,
assemble debug APK, upload artifact. It has **not run remotely** because the repository has no
commits and has not been pushed. No GitHub Actions success is claimed. Local verification is
the only executed verification for Phase 4; CI does not execute instrumented tests.

### 7.6 Resource parity and schema/report integrity checks

- **English/Persian resource parity**: both `res/values/strings.xml` and
  `res/values-fa/strings.xml` contain 298 strings + 14 plurals (312 entries), zero duplicate
  names, and identical key sets with no missing or extra entries.
- **Schema files**: `1.json` (`f38f0e729ea0a3366d3bfea831a99be6eaf3097c1b717434df4d6f525a809e99`),
  `2.json` (`608b41646ce8166ecb96d8704c9d4e90e7c4fa95a402ad6efac81c870995c1af`),
  `3.json` (`9dae3ff5ae90dbcd136c2e6228d4b47c0a777aff3087a2225c881d4fba63298b`), and
  `4.json` (`2d202ef2109964dda20f611a50c6825e2d17aabe9c5531bbff9abb1071b094a0`).
- **Prior reports unchanged**: `PHASE_0_REPORT.md` (`a827855d…`), `PHASE_1_REPORT.md`
  (`46fa696e…`), `PHASE_2_REPORT.md` (`4f466646…`), `PHASE_3_REPORT.md` (`c4f152a0…`), and
  `UI_UX_ENHANCEMENT_REPORT.md` (`7419d42f…`) retain their pre-Phase-4 SHA-256 digests.

## 8. Known limitations

1. **Instrumented tests not executed**: all 46 instrumented tests (including the new 3 → 4
   migration, full 1 → 4 chain, quiz Room persistence/constraints/rollback, and statistics
   aggregation tests) are compile-verified only. No device, emulator, or working `adb` is
   available locally and CI has no connected-test step. Runtime SQLite migration, quiz
   persistence, and statistics behavior await device execution.
2. **No device UI/visual verification**: screens were not exercised on a device in this
   environment. Layout, RTL, dark-theme, option-state, and accessibility behavior are covered
   by ViewModel tests, resource parity checks, compilation, and code review only; no
   screenshots were captured.
3. **Quiz content constraints**: a deck requires at least one card with non-blank question and
   answer and at least four distinct normalized answers across the deck. Questions with
   duplicate normalized text collapse to the first card. The default count is 5 and the maximum
   is the deck's unique eligible question count. Quizzes are generated only from deck
   flashcards; PDFs are never a quiz source.
4. **No invented metrics**: statistics list only persisted totals, derived accuracy, and the
   most recent 10 stored review/quiz activities. Streaks, goals, per-deck analytics, charts,
   and time-range filters are intentionally not implemented.
5. **History scope**: quiz history displays up to the repository default of 200 newest attempts
   and attempt deletion is not implemented; completed attempts snapshot deck title/questions so
   they remain readable after deck/card deletion.
6. **No export/import or sync**: quiz attempts and statistics remain local to the Room
   database on the device; there is no backup/export, account, or cloud sync.
7. **Lint/compiler warnings**: lint reports 0 errors with 12 warnings and 1 hint (8 new
   formatting/unused-resource warnings plus 4 pre-existing warnings and 1 hint; see 7.4).
   Pre-existing non-fatal Kotlin warnings in PDF/document/reader files remain. No dependency
   upgrades were made to silence the dependency-version warning.
8. **Release build and CI**: only the debug APK was built; release signing/minification is out
   of scope. Remote GitHub Actions remains unverified until the repository is committed and
   pushed.
9. **Remaining placeholder package**: `feature/settings` remains intentionally unimplemented;
   no Phase 5 work was started.

## 9. Recommended next step

- Execute `./gradlew connectedDebugAndroidTest` on a device/emulator to validate the 46
  instrumented tests (especially 3 → 4/1 → 4 migration preservation, quiz persistence and
  constraints, statistics aggregation, PDF rendering, and review/document flows) and manually
  verify quiz selection, feedback, saving/retry, history detail, statistics, RTL, dark theme,
  and small-screen behavior.
- When the next phase is approved, consider settings/preferences or study enhancements that
  reuse the persisted quiz/statistics data without inventing untracked metrics; PDF text
  extraction remains out of scope unless a deliberate architecture decision is made.
- Address the documented lint/dependency warnings opportunistically in a later verified change
  without changing dependency versions unless approved.

## 10. Paths and repository state

- **Debug APK**: `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
- **This report (in repo)**: `<repo-root>/docs/PHASE_4_REPORT.md`
- **External report copy**: `<downloads-dir>/RecallKit_Phase_4_Report.md`
- **Branch / commits**: `main`; 0 commits; nothing staged, committed, or pushed. All project
  files remain untracked; no user data, prior report, prior schema, or project file was deleted.
- **Prior reports untouched**: `PHASE_0_REPORT.md`, `PHASE_1_REPORT.md`, `PHASE_2_REPORT.md`,
  `PHASE_3_REPORT.md`, and `UI_UX_ENHANCEMENT_REPORT.md` retain their pre-Phase-4 timestamps and
  SHA-256 digests.
