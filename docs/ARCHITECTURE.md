# RecallKit Architecture

**Status:** Phases 1–7 stable baseline (Phase 8 Question Generator removed) plus the Phase 9
one-time startup animation. The dashboard, deck list, deck details, flashcard editor, flashcard
study, review queue, review session, review history, documents library, PDF reader, quiz center,
quiz session, quiz history, quiz attempt detail, statistics, settings, and search screens are
functional and share a brand design system.

## Goals and constraints

RecallKit is a native Android application for studying and reviewing material (documents,
flashcards, quizzes, statistics). The architecture is deliberately small:

- **Single `app` module.** Feature work does not justify a multi-module build yet; splitting modules
  later is cheap if the package boundaries below are respected.
- **Lightweight Clean Architecture + MVVM.** Features depend on domain abstractions; data
  implementations depend on domain. There is no ceremony beyond what each feature needs.
- **Offline-first.** Room is the single source of truth for persisted study data, and DataStore
  Preferences persists user settings. Backups are offline files created/read through the Storage
  Access Framework. No cloud backend, AI API, web view, storage permission, or network permission
  is required.
- **Jetpack Compose + Material 3.** One Activity hosts a Compose UI; Material 3 theming uses a
  fixed RecallKit brand palette with complete light/dark schemes, with dynamic color on Android 12+
  retained as an opt-in theme parameter.
- **AGP 9 built-in Kotlin.** Kotlin compilation is provided by AGP 9.5.3; only the Compose compiler
  plugin (`org.jetbrains.kotlin.plugin.compose`) and KSP are applied on top of
  `com.android.application`.

## Package structure

All packages live under `app/src/main/java/com/berlin2100/recallkit/`.

| Package | Responsibility | State |
|---|---|---|
| `core/` | Cross-cutting code shared by features. Contains no feature-specific logic. | Contains the sub-packages below. |
| `core/database/` | Room database, entities, DAOs, projections, and explicit migrations. | Implemented for decks, flashcards, review state/events, documents, quiz attempts/questions, statistics counts, search, and backup read/replace in `RecallKitDatabase` (schema version 4). The removed Phase 8 `QuestionBankDatabase` code/schema export no longer exists; any legacy `recallkit_questions.db` file on a device is left untouched and is no longer opened. |
| `core/navigation/` | Pure-Kotlin route patterns and safe argument helpers. | Implemented, including document, reader, quiz, statistics, settings, and search routes. |
| `core/pdf/` | PDF rendering abstraction and native `PdfRenderer` implementation. | Implemented: rendering (Android `PdfRenderer` + Compose `ImageBitmap` page images). PDF text extraction for question generation was removed with Phase 8. |
| `core/ui/` | Composition root (`RecallKitApp`/`NavHost`), one-time startup overlay, shared state views, validation messages, Material 3 theme, and localized theme wrapper. | Implemented; `LocalizedRecallKitTheme` applies persisted locale/layout direction/theme and preserves/provides the `ActivityResultRegistryOwner` across the `LocalContext` override (Phase 7); `ValidationErrorMessages` maps active validation errors; `core/ui/startup` hosts the short Phase 9 launch animation. |
| `core/ui/startup/` | Pure timing/state plus Compose one-time startup overlay and icon/wordmark sequence. | Implemented (Phase 9): `StartupAnimationHost`, `StartupAnimationOverlay`, `StartupAnimationSpec`, `StartupAnimationState`. |
| `core/utils/` | Small shared utilities with no Android UI dependencies where possible. | Implemented: `SearchTextMatcher` highlight utility (Phase 6). |
| `data/` | Room-backed repository implementations, transaction runner, and entity/domain mappers. | Implemented for decks, flashcards, review, documents, quizzes, statistics, search (Phase 6), settings, and backup/restore. |
| `data/backup/` | Offline backup/restore repository, binary codec, and payload/PDF validator. | Implemented (`BackupRepositoryImpl`, `BackupPayloadCodec`, `BackupValidator`); `.rkbak` format and `RecallKitDatabase` tables are unchanged. |
| `data/document/` | Managed internal PDF storage (`ManagedDocumentFileStore`) and SAF import source. | Implemented. |
| `data/settings/` | DataStore Preferences settings repository. | Implemented (`DataStoreSettingsRepository`, `recallkit_settings`). |
| `domain/` | Pure Kotlin models, repository interfaces, validation errors, SM-2 engine, quiz rules/scoring, and use cases. | Implemented for decks, flashcards, review, documents, quizzes, statistics, settings, backup/restore, and search/organization (Phase 6). |
| `domain/organization/` | Pure Kotlin deck/card sorting and review-filter rules. | Implemented: `DeckOrganizer`, `CardOrganizer` (Phase 6). |
| `feature/dashboard/` | Home/overview screen and its ViewModel, including review summary, quiz overview, Documents entry, and search/settings actions. | Implemented; the Phase 8 Question Generator Quick Action was removed, restoring the existing Browse decks / New deck / Documents quick-action row. |
| `feature/flashcards/` | Deck list/details, flashcard editor/study screens, ViewModels, and shared dialogs. | Implemented; added sort/filter controls and search action. |
| `feature/review/` | Review queue, review session, and review history screens, ViewModels, and formatting helpers. | Implemented. |
| `feature/documents/` | Documents library screen, ViewModel, delete dialog, and formatting helpers. | Implemented. |
| `feature/reader/` | PDF reader screen and ViewModel (lazy page rendering, zoom, navigation, progress). | Implemented (bitmap rendering only; text extraction, search, and OCR are out of scope). |
| `feature/quiz/` | Quiz Center, quiz session, quiz history, attempt detail screens, ViewModels, and components/formatting. | Implemented. |
| `feature/statistics/` | Learning statistics screen and ViewModel. | Implemented. |
| `feature/settings/` | Settings screen (language, theme, version), ViewModel, SAF backup/restore actions, and restore confirmation dialog. | Implemented. |
| `feature/search/` | Global/in-deck search screen and ViewModel. | Implemented (Phase 6). |

Empty directories contain `.gitkeep` files so Git tracks the intended layout. Implemented packages
contain real sources.

## Dependency rule

```text
feature/* (Compose screens, ViewModels, immutable UI state)
        │  depends on
        ▼
domain (models, repository interfaces, SM-2 engine, use cases)
        ▲
        │ implements
data (mappers, repository implementations, transaction runner) ──► core/database (Room)
        ▲
        │
di/AppContainer (manual wiring)

core/ui/RecallKitApp (composition root) ──► feature/*, core/navigation, di
core/navigation (pure routes) ──► no feature or data dependencies
core/ui/theme + core/ui/components ──► Compose only
```

- `domain/` is plain Kotlin: no Android framework imports, no references to `data/`. This includes
  the SM-2 scheduler and all review models/use cases.
- `data/` implements `domain/` repository interfaces and may use `core/database/`.
- `feature/*` contains presentation logic and depends on `domain/`, plus shared `core/ui` and
  `core/navigation`. Features must not access another feature's internals directly.
- `core/*` must never depend on `feature/*`, `data/`, or domain types specific to a feature.
  The one deliberate exception is the composition root in `core/ui/RecallKitApp.kt`, which wires
  feature destinations to the application container.
- Room `Entity` types never leak into `domain/` or UI.

## Data model

### Domain models (`domain/model`)

- `Deck(id, title, description, createdAt, updatedAt)`.
- `DeckSummary(deck, cardCount)` — a deck with its current number of cards.
- `Flashcard(id, deckId, question, answer, createdAt, updatedAt)`.
- `ReviewRating` — `AGAIN` (`quality = 0`), `HARD` (`3`), `GOOD` (`4`), `EASY` (`5`), with
  `fromQuality(Int): ReviewRating?` mapping stored event qualities back to labels.
- `ReviewSchedule(flashcardId, repetitions, intervalDays, easeFactor, dueAt, lastReviewedAt,
  updatedAt)` — SM-2 scheduling state for one card.
- `ReviewResult(schedule, quality, previousIntervalDays, previousEaseFactor, reviewedAt)` — output
  of one SM-2 application, including previous values for history.
- `ReviewEvent(id, flashcardId, quality, previousIntervalDays, newIntervalDays,
  previousEaseFactor, newEaseFactor, reviewedAt, nextDueAt)` — immutable history record.
- `ReviewQueueItem(flashcard, deckTitle, schedule)` — due card enriched for the queue/session.
- `ReviewSummary(dueCount, upcomingCount)`.
- `ReviewHistoryItem(event, flashcardQuestion, deckTitle)`.
- `Document(id, title, storedFileName, fileSizeBytes, pageCount, lastPageIndex, importedAt,
  lastOpenedAt)` — imported PDF metadata plus zero-based reading position. The PDF binary is kept
  in app-managed internal storage, not in Room. Derived helpers: `hasStartedReading`,
  `currentPageNumber` (one-based, `0` before opening), and `progress` (`0f..1f`).
- `DocumentImportSource(displayName, mimeType, openInputStream)` — lazily opened SAF selection.
- `DocumentImportResult` — `Success(document)`, `Duplicate(existingDocument)`, or
  `Failure(error)` where `DocumentImportError` is `UNSUPPORTED_TYPE`, `INVALID_PDF`, `EMPTY_FILE`,
  `FILE_TOO_LARGE`, `UNREADABLE`, or `STORAGE_FAILURE`.
- `MAX_DOCUMENT_SIZE_BYTES = 100 MiB` (limit used by the managed file store).
- `QuizDeckOption(deckId, deckTitle, description, totalCardCount, eligibleQuestionCount,
  distinctAnswerCount, canGenerate)` with `maxQuestions` (`eligibleQuestionCount` when eligible,
  otherwise `0`). Eligibility ignores blank questions/answers, collapses duplicate normalized
  questions, and requires at least four distinct normalized answers.
- `QuizQuestion(flashcardId, question, options, correctOptionIndex, correctAnswer)` — four distinct
  options with the correct answer at `correctOptionIndex`.
- `GeneratedQuiz(deckId, deckTitle, startedAt, questions)` — a newly generated quiz; the captured
  start timestamp is later persisted with the attempt.
- `QuizSubmission(deckId, deckTitle, startedAt, questions, selectedOptionIndices)` — validated
  completion input.
- `QuizQuestionOutcome`, `QuizGrade`, `QuizAttempt`, `QuizAttemptQuestion`, `QuizAttemptDetail` —
  evaluated outcomes, totals/percentage, persisted attempt summaries, stored question snapshots,
  and the combined detail view.
- `LearningStatistics(totalDecks, totalFlashcards, totalReviewEvents, totalQuizAttempts,
  totalQuizCorrect, totalQuizIncorrect, overallQuizAccuracy, recentActivity)` with derived
  `totalQuizAnswers`/`hasQuizAnswers`; `RecentLearningActivity.Review` and
  `RecentLearningActivity.QuizCompleted` form the unified stored-activity list. No streaks or
  invented metrics exist.
- `AppSettings(language: AppLanguage, theme: AppThemeOption)` — persisted preferences.
  `AppLanguage` = `ENGLISH("en")`, `PERSIAN("fa")`; `AppThemeOption` = `SYSTEM("system")`,
  `LIGHT("light")`, `DARK("dark")`; both have case-insensitive `fromCode` lookups.
- `BackupFormat` — container version `1`, database schema version `4`, file extension `rkbak`,
  and safety limits (`MAX_CONTAINER_BYTES`/`MAX_PAYLOAD_BYTES` = 1 GiB,
  `MAX_RECORDS_PER_TABLE` = 1,000,000, `MAX_STRING_BYTES` = 1 MiB, `MAX_PDF_BYTES` = 100 MiB).
- `BackupExportTarget(displayName, openOutputStream)` and `BackupImportSource(displayName,
  openInputStream)` — lazy SAF stream suppliers.
- `BackupSummary(createdAt, appVersion, databaseSchemaVersion, deckCount, flashcardCount,
  reviewStateCount, reviewEventCount, documentCount, quizAttemptCount, quizQuestionCount,
  totalPdfBytes)`.
- `BackupError` (`UNREADABLE_TARGET`, `DATABASE_FAILURE`, `MISSING_PDF`, `CORRUPTED_PDF`,
  `METADATA_INVALID`, `WRITE_FAILED`) and `BackupResult` (`Success(summary, sizeBytes)`,
  `Failure(error)`).
- `RestoreError` (`UNREADABLE_SOURCE`, `INVALID_FORMAT`, `UNSUPPORTED_VERSION`,
  `CORRUPTED_ARCHIVE`, `INVALID_CONTENT`, `PATH_TRAVERSAL`, `MISSING_PDF`, `PDF_HASH_MISMATCH`,
  `INVALID_PDF`, `STORAGE_FAILURE`, `NOT_PREPARED`, `APPLY_FAILED`), `PreparedRestore(id,
  summary)`, `RestorePreparationResult` (`Ready(prepared)`, `Rejected(error)`), and
  `RestoreApplyResult` (`Success(summary)`, `Failure(error)`).
- `SortDirection` — `ASCENDING`, `DESCENDING`.
- `DeckSortOption` — `ALPHABETICAL`, `CREATION_DATE`, `CARD_COUNT`, `UPDATED_DATE`.
- `CardReviewFilter` — `ALL`, `DUE`, `UPCOMING`, `NO_REVIEW_HISTORY`.
- `CardSortOption` — `CREATION_ORDER`, `QUESTION_ALPHABETICAL`, `NEXT_REVIEW_DATE`.
- `CardMatchField` — `QUESTION`, `ANSWER`, `QUESTION_AND_ANSWER`.
- `DeckCardItem(flashcard, dueAt, lastReviewedAt, hasReviewHistory)` — flashcard enriched with
  scheduling metadata for deck-level organization (read-only; scheduling/history never modified).
- `CardSearchMatch(flashcard, deckTitle, matchField)` — flashcard search match with deck and
  matched field.
- `DeckSearchMatch(deck, cardCount)` — deck search match with card count.
- `SearchResults(deckMatches, cardMatches, totalCount, isEmpty)` — combined search results.
Identifiers are positive database keys. Timestamps are epoch milliseconds.

### Room schema (`core/database`)

Database: `RecallKitDatabase`, file `recallkit.db`, **version 4**, `exportSchema = true`.

| Table | Columns | Keys and indices |
|---|---|---|
| `decks` | `id`, `title`, `description`, `createdAt`, `updatedAt` | PK `id` auto-generated; index on `updatedAt` |
| `flashcards` | `id`, `deckId`, `question`, `answer`, `createdAt`, `updatedAt` | PK `id` auto-generated; FK `deckId → decks.id` with `ON DELETE CASCADE`; index on `deckId` |
| `card_review_state` | `flashcardId`, `repetitions`, `intervalDays`, `easeFactor`, `dueAt`, `lastReviewedAt` (nullable), `updatedAt` | PK/FK `flashcardId → flashcards.id` with `ON DELETE CASCADE`; index on `dueAt` |
| `review_events` | `id`, `flashcardId`, `quality`, `previousIntervalDays`, `newIntervalDays`, `previousEaseFactor`, `newEaseFactor`, `reviewedAt`, `nextDueAt` | PK `id` auto-generated; FK `flashcardId → flashcards.id` with `ON DELETE CASCADE`; indices on `flashcardId` and `reviewedAt` |
| `documents` | `id`, `title`, `storedFileName`, `sha256`, `fileSizeBytes`, `pageCount`, `lastPageIndex`, `importedAt`, `lastOpenedAt` (nullable) | PK `id` auto-generated; unique indices on `sha256` and `storedFileName`; index on `importedAt` |
| `quiz_attempts` | `id`, `deckId` (nullable), `deckTitle`, `startedAt`, `completedAt`, `totalQuestions`, `correctCount`, `incorrectCount`, `percentage` | PK `id` auto-generated; FK `deckId → decks.id` with `ON DELETE SET NULL`; indices on `deckId` and `completedAt` |
| `quiz_attempt_questions` | `id`, `attemptId`, `flashcardId` (nullable), `orderIndex`, `questionText`, `option1`–`option4`, `correctOptionIndex`, `selectedOptionIndex`, `correctAnswer`, `selectedAnswer`, `isCorrect` | PK `id` auto-generated; FK `attemptId → quiz_attempts.id` with `ON DELETE CASCADE`; FK `flashcardId → flashcards.id` with `ON DELETE SET NULL`; indices on `attemptId` and `flashcardId`; unique index on `(attemptId, orderIndex)` |

No type converters are required: every column is a primitive, `String`, or `Long`. The generated
schemas are stored at
`app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/1.json` (preserved),
`2.json` (preserved), `3.json` (preserved), and `4.json` (current schema, unchanged).

### DAOs

- `DeckDao`
  - `observeDecks()` — decks ordered by `updatedAt DESC, id ASC`.
  - `observeDecksWithCardCount()` — `LEFT JOIN`/`COUNT`/`GROUP BY` projection returning
    `DeckWithCardCount`, same ordering.
  - `observeDeck(deckId)`, `getDeck(deckId)`, `insert`, `update`, `deleteById`.
- `FlashcardDao`
  - `observeFlashcards(deckId)` — cards ordered by `createdAt ASC, id ASC`.
  - `observeFlashcard(flashcardId)`, `getFlashcard(flashcardId)`, `deckExists(deckId)`, `insert`,
    `update`, `deleteById`.
  - `insertInitialReviewState(flashcardId, now)` — inserts the initial schedule for a card.
  - `insertWithInitialReviewState(flashcard, now)` — `@Transaction` default method that inserts the
    card and its initial schedule atomically.
  - `observeDeckCards(deckId)` — `LEFT JOIN` flashcards with `card_review_state` plus
    `EXISTS(SELECT 1 FROM review_events WHERE flashcardId = flashcards.id)` projection returning
    `CardOrganizationRow` for filtering/sorting by review status and due date.
- `SearchDao` (Phase 6; read-only, no schema change)
  - `searchDecks(pattern)` — decks where `title LIKE pattern ESCAPE '\'`, ordered by `updatedAt DESC`.
  - `searchFlashcards(pattern)` — flashcards where `question LIKE pattern ESCAPE '\'` OR
    `answer LIKE pattern ESCAPE '\'`, joined with decks for title, ordered by `deckId, createdAt`.
  - `searchFlashcardsInDeck(deckId, pattern)` — same as above scoped to one deck; deck matches not
    returned. Uses `ESCAPE '\'` so `%`, `_`, `\` in the query are escaped as literals. SQLite
    `LIKE` gives ASCII case-insensitive matching for English; Persian matches literally as
    substring. No index added because leading-wildcard `%pattern%` cannot use a B-tree index.
- `ReviewDao`
  - `observeDueQueue(now)` — `INNER JOIN` of `card_review_state`, `flashcards`, and `decks` where
    `dueAt <= now`, ordered by `dueAt ASC, flashcards.id ASC`, projected to `ReviewQueueRow`.
  - `observeSummary(now)` — counts of due (`dueAt <= now`) and upcoming (`dueAt > now`) cards
    visible through existing cards/decks, projected to `ReviewCounts`.
  - `observeHistory(limit)` — `review_events` joined with `flashcards`/`decks`, ordered by
    `reviewedAt DESC, id DESC`, limited, projected to `ReviewHistoryRow`.
  - `getSchedule(flashcardId)`, `insertState`, `updateState` (returns affected row count),
    `insertEvent`.
- `DocumentDao`
  - `observeDocuments()` — imported documents ordered by `importedAt DESC, id ASC`.
  - `observeDocument(documentId)`, `getDocument(documentId)`, `getDocumentBySha256(sha256)`.
  - `insert(document)` — `ABORT` on conflict (unique SHA-256 / stored file name).
  - `updatePageCount(documentId, pageCount)`, `updateReadingProgress(documentId, pageIndex, openedAt)`
    (both return affected row count), `deleteById(documentId)`.
- `QuizDao`
  - `insertAttempt(attempt)` — `ABORT` on conflict, returns generated attempt id.
  - `insertQuestions(questions)` — `ABORT` on conflict, persists one snapshot per question.
  - `observeAttempts(limit)` — attempts ordered by `completedAt DESC, id DESC`, limited.
  - `observeAttempt(attemptId)` — one attempt or `null`.
  - `observeQuestions(attemptId)` — question snapshots ordered by `orderIndex ASC, id ASC`.
- `StatisticsDao`
  - `observeCounts()` — single reactive `StatisticsCountsRow` aggregating persisted row counts
    (`decks`, `flashcards`, `review_events`, `quiz_attempts`, and sums of
    `correctCount`/`incorrectCount`).
- `BackupDao` (Phase 5; read/replace helpers, no schema changes)
  - `getAllDecks()`, `getAllFlashcards()`, `getAllReviewStates()`, `getAllReviewEvents()`,
    `getAllDocuments()`, `getAllQuizAttempts()`, `getAllQuizQuestions()` — deterministic
    `ORDER BY id ASC` (or `flashcardId ASC`) reads.
  - `insert*` methods with `OnConflictStrategy.ABORT`, `deleteAll*` methods in
    foreign-key-safe order, and `@Transaction replaceAll(decks, flashcards, reviewStates,
    reviewEvents, documents, quizAttempts, quizQuestions)` which deletes children first and
    inserts parents first so any constraint failure rolls back the entire replacement.
Writes use `OnConflictStrategy.ABORT`; updates return the affected row count so repositories can
detect a concurrently deleted row. Flow queries provide observation; suspend functions provide
writes. No main-thread database access is used.

### Migration strategy

- The database version is explicit and currently **4**.
- Schemas are exported by KSP and versioned in `app/schemas` (`1.json`, `2.json`, and `3.json`
  preserved; `4.json` covers the quiz tables/indices).
- `RecallKitMigrations.MIGRATION_1_2` is an explicit `Migration(1, 2)`:
  - Creates `card_review_state` with its primary key, cascade foreign key to `flashcards`, and
    `dueAt` index.
  - Creates `review_events` with its primary key, cascade foreign key to `flashcards`, and
    `flashcardId`/`reviewedAt` indices.
  - Backfills one initial schedule per existing flashcard: `repetitions = 0`, `intervalDays = 0`,
    `easeFactor = 2.5`, `dueAt = flashcards.createdAt`, `lastReviewedAt = NULL`,
    `updatedAt = flashcards.createdAt`. Existing decks and cards are untouched.
- `RecallKitMigrations.MIGRATION_2_3` is an explicit `Migration(2, 3)`:
  - Creates `documents` with the columns above and creates unique indices
    `index_documents_sha256`, `index_documents_storedFileName`, and
    `index_documents_importedAt`.
  - Makes no changes to `decks`, `flashcards`, `card_review_state`, or `review_events`, preserving
    all existing study data and review history. PDF binaries remain in internal storage, so the
    migration only introduces metadata storage.
- `RecallKitMigrations.MIGRATION_3_4` is an explicit `Migration(3, 4)`:
  - Creates `quiz_attempts` with nullable `deckId` FK `ON DELETE SET NULL`, snapshot `deckTitle`,
    timestamps, totals, and `percentage` REAL; creates indices
    `index_quiz_attempts_deckId` and `index_quiz_attempts_completedAt`.
  - Creates `quiz_attempt_questions` with `attemptId` FK `ON DELETE CASCADE` and nullable
    `flashcardId` FK `ON DELETE SET NULL`; creates indices
    `index_quiz_attempt_questions_attemptId`, `index_quiz_attempt_questions_flashcardId`, and the
    unique index `index_quiz_attempt_questions_attemptId_orderIndex` on `(attemptId, orderIndex)`.
  - Makes no changes to `decks`, `flashcards`, `card_review_state`, `review_events`, or
    `documents`, preserving all existing study data and history.
- `RecallKitDatabase.MIGRATIONS` exposes `RecallKitMigrations.ALL` (`1 → 2`, `2 → 3`, `3 → 4`), and
  `RecallKitDatabase.create` applies `addMigrations(*MIGRATIONS)`.
- The production builder deliberately does **not** call `fallbackToDestructiveMigration()`, so a
  missing migration fails loudly instead of erasing user data.

## Domain layer

### Repository interfaces

- `DeckRepository` — `observeDecks(): Flow<List<DeckSummary>>`, `observeDeck(id): Flow<Deck?>`,
  `createDeck(title, description): Long`, `updateDeck(id, title, description)`, `deleteDeck(id)`.
- `FlashcardRepository` — `observeFlashcards(deckId): Flow<List<Flashcard>>`,
  `observeFlashcard(id): Flow<Flashcard?>`, `createFlashcard(deckId, question, answer): Long`,
  `updateFlashcard(id, question, answer)`, `deleteFlashcard(id)`,
  `observeDeckCards(deckId): Flow<List<DeckCardItem>>`.
- `ReviewRepository` — `observeDueQueue(): Flow<List<ReviewQueueItem>>`,
  `observeSummary(): Flow<ReviewSummary>`,
  `observeHistory(limit = 200): Flow<List<ReviewHistoryItem>>`,
  `submitReview(flashcardId, rating): ReviewResult`.
- `DocumentRepository` — `observeDocuments(): Flow<List<Document>>`,
  `observeDocument(documentId): Flow<Document?>`, `getDocument(documentId): Document?`,
  `importDocument(source: DocumentImportSource): DocumentImportResult`,
  `deleteDocument(documentId)`, `updateReadingProgress(documentId, pageIndex)`,
  `updatePageCount(documentId, pageCount)`, `getDocumentFile(documentId): File?`.
- `QuizRepository` — `observeQuizDecks(): Flow<List<QuizDeckOption>>`,
  `generateQuiz(deckId, questionCount): GeneratedQuiz`,
  `saveCompletedAttempt(submission): QuizAttempt`,
  `observeHistory(limit = 200): Flow<List<QuizAttempt>>`,
  `observeAttemptDetail(attemptId): Flow<QuizAttemptDetail?>`.
- `StatisticsRepository` — `observeStatistics(): Flow<LearningStatistics>`.
- `SettingsRepository` — `observeSettings(): Flow<AppSettings>`, `getSettings(): AppSettings`,
  `setLanguage(language)`, `setTheme(theme)`, `replaceSettings(settings)`.
- `BackupRepository` — `createBackup(target): BackupResult`, `prepareRestore(source):
  RestorePreparationResult`, `applyRestore(preparedRestoreId): RestoreApplyResult`,
  `cancelRestore(preparedRestoreId)`.
- `SearchRepository` (Phase 6) — `search(query, deckId): Flow<SearchResults>`. Blank/whitespace
  queries and non-positive `deckId` return empty results without a database call. Global scope
  (`deckId = null`) searches deck titles and flashcard questions/answers; scoped search returns
  only matching cards in the given deck (deck title matches excluded).
### SM-2 engine (`domain/sm2`)

`Sm2Scheduler(clock: () -> Long = System::currentTimeMillis)` is pure Kotlin, deterministic, and
testable with an injected clock:

- `initialSchedule(flashcardId, now = clock())` — initial state: `repetitions = 0`,
  `intervalDays = 0`, `easeFactor = 2.5`, `dueAt = now`, `lastReviewedAt = null`, `updatedAt = now`.
- `schedule(current, quality, reviewedAt = clock())` — applies one SM-2 review:
  - `difficulty = 5 - q`; `easeDelta = 0.1 - difficulty * (0.08 + difficulty * 0.02)`;
    `EF' = max(1.3, EF + easeDelta)` (applied for all qualities, including failures).
  - `q < 3` (Again): `repetitions = 0`, `intervalDays = 1`.
  - `q ≥ 3`: `repetitions += 1`; first success → `1` day, second → `6` days, later →
    `round-half-up(previousIntervalDays × EF')`.
  - `dueAt = reviewedAt + intervalDays × 86,400,000`, saturating at `Long.MAX_VALUE`; intervals are
    capped at `36,500` days to prevent `Int`/timestamp overflow.
  - Validates positive card id, quality in `0..5`, non-negative timestamps/counters, finite ease
    factor ≥ 1.3; invalid input throws `ValidationException` with `INVALID_FLASHCARD_ID`,
    `INVALID_REVIEW_QUALITY`, or `INVALID_REVIEW_STATE`.
- Rating mapping: Again → 0, Hard → 3, Good → 4, Easy → 5 (`ReviewRating` enum).

### Use cases

Deck and flashcard use cases (Phase 1, preserved):

- Deck: `CreateDeckUseCase`, `UpdateDeckUseCase`, `DeleteDeckUseCase`, `GetDecksUseCase`,
  `GetDeckUseCase`.
- Flashcard: `CreateFlashcardUseCase`, `UpdateFlashcardUseCase`, `DeleteFlashcardUseCase`,
  `GetFlashcardsUseCase`, `GetFlashcardUseCase`.

Review use cases (Phase 2):

- `GetDueFlashcardsUseCase` — due queue flow.
- `GetReviewSummaryUseCase` — due/upcoming summary flow.
- `SubmitReviewUseCase(flashcardId, rating)` — validates positive card id, delegates to the
  repository.
- `GetReviewHistoryUseCase(limit = 200)` — validates positive limit (failures throw
  `ValidationException(INVALID_HISTORY_LIMIT)` before touching storage), delegates to the
  repository.
- `GetNextReviewUseCase` — first due item or `null`.

Document use cases (Phase 3):

- `GetDocumentsUseCase` — observes the library (`Flow<List<Document>>`).
- `GetDocumentUseCase(documentId)` — observes one document, returning `flowOf(null)` for
  non-positive ids.
- `GetDocumentFileUseCase(documentId)` — resolves the managed PDF file, returning `null` for
  non-positive ids; the repository also verifies the file exists and is readable.
- `ImportDocumentUseCase(source)` — delegates SAF import to `DocumentRepository`.
- `DeleteDocumentUseCase(documentId)` — validates a positive id and removes the managed file plus
  metadata.
- `UpdateReadingProgressUseCase(documentId, pageIndex)` — validates positive id and non-negative
  zero-based page index, then persists reading position.
- `UpdatePageCountUseCase(documentId, pageCount)` — validates positive id and positive page count.

Quiz and statistics use cases (Phase 4):

- `GetQuizDecksUseCase` — observes quiz-eligible decks with eligibility metadata.
- `GenerateQuizUseCase(deckId, questionCount)` — validates positive ids/count and delegates.
- `SaveQuizAttemptUseCase(submission)` — validates deck id, non-blank title, non-negative start
  time, and uses `QuizScoring` validation for questions/selections before saving.
- `GetQuizHistoryUseCase(limit = 200)` — validates positive limit and observes completed attempts.
- `GetQuizAttemptDetailUseCase(attemptId)` — returns `flowOf(null)` for non-positive ids, otherwise
  observes the stored attempt with ordered question snapshots.
- `GetStatisticsUseCase` — observes persisted learning statistics.

Settings and backup use cases (Phase 5):

- `GetSettingsUseCase` — observes persisted `AppSettings`.
- `SetLanguageUseCase(language)` / `SetThemeUseCase(theme)` — persist the selected preference.
- `CreateBackupUseCase(target)` — delegates SAF export to the backup repository.
- `PrepareRestoreUseCase(source)` — validates and stages a backup without touching live data.
- `ApplyRestoreUseCase(preparedRestoreId)` — replaces live data only for a prepared, confirmed
  restore.
- `CancelRestoreUseCase(preparedRestoreId)` — removes the private staging directory only.

Search and organization use cases (Phase 6):

- `SearchUseCase(query, deckId = null)` — trims the query, returns `flowOf(SearchResults())` for
  blank queries or non-positive deck scopes without touching storage, and otherwise delegates to
  `SearchRepository.search(trimmed, deckId)`.
- `GetDeckCardsUseCase(deckId)` — observes `FlashcardRepository.observeDeckCards(deckId)` enriched
  with review schedule metadata for filtering/sorting; returns `flowOf(emptyList())` for
  non-positive deck ids without calling the repository.

Validation is centralized in the use cases (and the SM-2 engine for scheduling, plus
`QuizGenerator`/`QuizScoring` for quiz rules). Inputs are trimmed before persistence where
applicable. Validation failures throw `ValidationException(ValidationError)` with one of
`BLANK_DECK_TITLE`, `BLANK_QUESTION`, `BLANK_ANSWER`, `INVALID_DECK_ID`, `INVALID_FLASHCARD_ID`,
`INVALID_REVIEW_QUALITY`, `INVALID_REVIEW_STATE`, `INVALID_HISTORY_LIMIT`, `INVALID_DOCUMENT_ID`,
`INVALID_PAGE_INDEX`, `INVALID_PAGE_COUNT`, `INVALID_QUESTION_COUNT`,
`INVALID_QUIZ_SUBMISSION`, `INVALID_QUIZ_OPTION_INDEX`, and `INSUFFICIENT_QUIZ_CARDS`. Getter
use cases return `flowOf(null)` or `flowOf(emptyList())` for non-positive identifiers instead of
querying the database.

### Quiz generation and scoring (`domain/quiz`)

- `QuizRules` defines `OPTIONS_PER_QUESTION = 4`, `DISTRACTORS_PER_QUESTION = 3`,
  `MIN_DISTINCT_ANSWERS = 4`, `DEFAULT_QUESTION_COUNT = 5`, and `normalize(text)` (trim, collapse
  whitespace, lowercase with `Locale.ROOT`).
- `QuizGenerator.analyze(cards)` counts unique normalized non-blank questions and distinct
  normalized answers. `generate(...)` rejects invalid inputs, requires at least one eligible
  question and four distinct answers, deduplicates normalized questions keeping the first card,
  selects a shuffled subset up to `questionCount`, builds one correct answer plus three distinct
  distractors from the deck's answer pool, and shuffles option order. Passing an injectable
  `Random` makes generation deterministic in tests. Inputs come only from flashcards, never PDFs.
- `QuizScoring.percentage(correct, total)` validates non-negative counts and `correct ≤ total`,
  returning `0.0` for zero questions. `evaluate(question, selectedIndex)` validates the question
  (four non-blank, normalized-distinct options; valid correct index; correct answer matches the
  option) and selected index, and `grade(questions, selections)` produces all outcomes plus totals
  and percentage. Invalid submissions/options raise validation errors rather than persisting
  corrupt attempts.

## Data layer

- `EntityMappers.kt` maps `DeckEntity`, `DeckWithCardCount`, `FlashcardEntity`, review entities,
  and review projections to domain models. UI and domain never see Room types.
- `DeckRepositoryImpl` and `FlashcardRepositoryImpl` accept a `timeProvider: () -> Long` defaulting
  to `System::currentTimeMillis`. Creates stamp `createdAt` and `updatedAt`; updates preserve
  `createdAt` and refresh `updatedAt`.
- `FlashcardRepositoryImpl.createFlashcard` uses `FlashcardDao.insertWithInitialReviewState` so
  every new card atomically gets its initial review schedule (due immediately at creation time).
  `updateFlashcard` only updates the card row, preserving scheduling state and history; deleting a
  card or deck relies on foreign-key `ON DELETE CASCADE` to remove states and events.
  `observeDeckCards(deckId)` maps `CardOrganizationRow` projections (flashcard, due date,
  last-reviewed timestamp, review-history presence) to `DeckCardItem` without writes.
- `SearchRepositoryImpl(searchDao)` (Phase 6) wraps Flow failures in `DataAccessException` and
  builds a `LIKE` pattern via `likePattern(query)` escaping `\`, `%`, and `_` in order with
  `ESCAPE '\'`. Global search (`deckId == null`) combines `SearchDao.searchDecks(pattern)` and
  `SearchDao.searchFlashcards(pattern)`; a positive `deckId` calls
  `SearchDao.searchFlashcardsInDeck(deckId, pattern)` only. Blank queries and non-positive deck
  ids yield `flowOf(SearchResults())` without DAO calls. Each card match classifies the match as
  `QUESTION`, `ANSWER`, or `QUESTION_AND_ANSWER`.
- `core/utils/SearchTextMatcher.findMatchRanges(text, query)` (Phase 6) computes non-overlapping
  highlight ranges using trimmed case-insensitive ASCII matching for English and literal substring
  matching for Persian, treating special characters literally; it returns empty ranges for blank
  input or no match.
- `ReviewRepositoryImpl(reviewDao, scheduler, transactionRunner, timeProvider)`:
  - Observes queue/summary/history through `ReviewDao`, using `timeProvider` for the "now"
    boundary passed to the queries.
  - `submitReview` runs inside `TransactionRunner` (`RoomTransactionRunner` uses Room's
    `withTransaction`): reads the current schedule (`NotFoundException` if absent), applies
    `Sm2Scheduler.schedule`, updates state (checking the affected row count), and inserts a
    `ReviewEventEntity` with previous/new intervals and ease factors. Any failure rolls back both
    writes.
  - Invalid inputs (e.g. non-positive history limit, invalid schedule state) are validated before
    or inside the scheduler and surface as `ValidationException`.
- `RepositorySupport.kt` (`dbCall`, `mapDatabaseErrors`) wraps unexpected SQLite/Room failures in
  `DataAccessException` while rethrowing `CancellationException`, `NotFoundException`,
  `ValidationException`, and `DataAccessException`. Flow failures are translated the same way.
- `TransactionRunner` / `RoomTransactionRunner` abstract Room transactions for JVM tests; the fake
  runner snapshots and restores DAO state to simulate rollback.
- `DocumentRepositoryImpl(documentDao, fileStore, timeProvider, ioDispatcher)` keeps Room metadata
  and managed PDF files separate:
  - Import accepts only `application/pdf`, `application/x-pdf`, or null/blank MIME types and runs
    `fileStore.store` on `ioDispatcher`. `ManagedDocumentFileStore` writes to a hidden temp file in
    `<filesDir>/documents`, requires the first five bytes to be `%PDF-`, streams with a 16 KiB
    buffer while computing SHA-256, rejects files over `MAX_DOCUMENT_SIZE_BYTES` (100 MiB), and
    renames the temp file only after validation. Existing SHA-256 matches delete the newly stored
    copy and return `Duplicate(existing)`; database failures clean up the stored file and translate
    to `DataAccessException`. Titles derive from the display name without `.pdf`, trimmed and
    capped at 120 characters with an `Untitled PDF` fallback.
  - Delete resolves the stored file name inside the managed directory (unsafe/navigating names are
    rejected), deletes the managed PDF, and only then deletes metadata; unrelated files cannot be
    touched. Deleting an already absent managed file is treated as success (idempotent cleanup).
  - Reading progress clamps to the stored page count when known; updates are validated and missing
    rows raise `NotFoundException`.
  - `getDocumentFile` returns `null` unless the resolved file exists, is a regular file, and is
    readable.
- `ContentResolverImportSource.kt` builds a `DocumentImportSource` from a SAF `Uri`: display name
  and MIME type are queried defensively, and `openInputStream(uri)` is invoked lazily during the
  streamed copy. No URI permission is persisted and no storage permission is declared.
- `core/pdf/PdfDocumentRenderer.kt` defines `PdfDocumentRenderer.open(file)`,
  `PdfDocumentSession` (`pageCount`, `renderPage(pageIndex, targetWidthPx)`, `close()`), and
  `PdfPageImage` (idempotent `release()` callback). `AndroidPdfDocumentRenderer` opens a
  read-only `ParcelFileDescriptor`, wraps native `PdfRenderer`, clamps requested widths to
  `240..1440` px and heights to `4096` px, renders `ARGB_8888` bitmaps filled white, recycles
  bitmaps on release/failure, and closes the renderer/descriptor safely. Text extraction, OCR,
  search, and annotations are intentionally absent.
- `QuizRepositoryImpl(deckDao, flashcardDao, quizDao, generator, transactionRunner, timeProvider,
  random)`:
  - `observeQuizDecks` combines decks (with card counts) and all flashcards, analyzes each deck's
    eligibility, and preserves deck order; flow/storage failures become `DataAccessException`.
  - `generateQuiz` validates inputs, loads the deck (`NotFoundException` if missing) and its cards,
    calls `QuizGenerator` with `timeProvider` and injected randomness.
  - `saveCompletedAttempt` validates and grades before opening a transaction. Inside
    `TransactionRunner` it inserts the attempt and all question snapshots atomically; missing decks
    and cards are stored as `null` references while preserving title/question/answer snapshots;
    `completedAt = max(startedAt, now)`. Any failure rolls back the transaction.
  - `observeHistory(limit)` validates positive limits and maps attempts newest-first;
    `observeAttemptDetail` maps the attempt plus ordered question snapshots, returning `null` for
    non-positive or missing attempts.
- `StatisticsRepositoryImpl(statisticsDao, reviewDao, quizDao, recentActivityLimit)` combines
  `StatisticsDao.observeCounts()`, `ReviewDao.observeHistory(limit)`, and
  `QuizDao.observeAttempts(limit)`. Counts and overall accuracy are derived only from persisted
  rows (`QuizScoring.percentage(correct, correct + incorrect)`); recent reviews and completed
  quizzes are merged newest-first by timestamp, then id descending, with review-before-quiz as
  the deterministic tie-break. Flow failures become `DataAccessException`.
- `DataStoreSettingsRepository(dataStore, defaultLanguage)` (Phase 5) maps Preferences keys
  `language` and `theme` to `AppSettings`; unknown values fall back to the default language and
  `SYSTEM` theme, `IOException` while reading emits empty preferences, and edits write the
  canonical codes. Production uses `PreferenceDataStoreFactory.create` with
  `preferencesDataStoreFile("recallkit_settings")`; JVM tests use an in-memory fake
  `DataStore<Preferences>` because DataStore core is Android-bound.
- `BackupRepositoryImpl(backupDao, transactionRunner, settingsRepository, documentsDirectory,
  stagingRoot, appVersion, databaseSchemaVersion, timeProvider, ioDispatcher)` (Phase 5):
  - **Export**: reads all seven tables via `BackupDao` plus settings (through
    `SettingsRepository`), validates the snapshot and managed PDFs (safe contained names,
    readability, size, SHA-256, `%PDF-` signature), writes a private temp payload, then streams
    the versioned container to the SAF target. Work directories are always cleaned up; failures
    map to safe `BackupError` values without paths.
  - **Prepare restore**: streams the container into
    `filesDir/backup-staging/<uuid>/payload.bin` (generated staging directory only, random UUID
    validated by a strict regex later), verifies the payload hash and trailing data, decodes the
    payload into entities and generated `staged-NNNNNN.bin` files inside staging, validates the
    snapshot and PDF consistency/hashes/signatures, and returns `PreparedRestore(id, summary)`.
    Rejected restores delete their staging directory. Any restored file name must be a safe
    single-segment name (no `/`, `\`, NUL, `.`/`..`, ≤ 255 chars); original names are never used
    as staging filesystem paths, and extraction never writes outside staging.
  - **Apply restore**: only accepts an existing prepared staging directory. Re-reads and
    revalidates it, snapshots current rows + settings, moves the existing `documents` directory
    aside to `old-documents`, copies staged PDFs into the canonical documents directory with
    per-file canonical containment checks (no pre-existing targets), replaces all rows via
    `BackupDao.replaceAll` inside one `TransactionRunner` transaction, then replaces settings.
    On any failure/cancellation the old rows are re-written, the old PDFs directory is restored,
    and old settings are restored; failures map to safe `RestoreError` values. Staging is
    removed after success (or kept only for a never-deleted old-data backup).
  - **Backup payload format** (`BackupPayloadCodec`, pure Kotlin):
    - Container: ASCII `RKBK`, big-endian `Int` container version (`1`), `Long` payload length,
      32-byte SHA-256 of payload, then payload bytes. Reader rejects wrong magic, unsupported
      version, invalid/oversized lengths, hash mismatch, truncation, trailing bytes, and I/O
      errors, deleting staged payload output on failure.
    - Payload (all counts `Int`, strings `Int` UTF-8 length + bytes, nullable longs `Boolean`
      presence + `Long`): schema version (`4`), `createdAt`, `appVersion`, settings
      `language`/`theme` codes; then decks, flashcards, review states, review events, documents,
      quiz attempts, quiz questions in deterministic id order with all entity columns; then PDF
      count and per-PDF `storedFileName`, `sha256`, `sizeBytes`, and bounded raw bytes. Counts
      are capped at 1,000,000 per table, strings at 1 MiB, PDFs at 100 MiB each, total PDF bytes
      and payload size at 1 GiB.
  - **Validation** (`BackupValidator`): schema version must equal `4` (`UNSUPPORTED_VERSION`);
    metadata timestamps/app version; positive unique ids; non-blank titles/questions/answers;
    parent references for flashcards→decks, review state/events→flashcards,
    quiz questions→attempts/flashcards, attempts→decks when non-null; non-negative
    counters/timestamps; finite positive ease factors; quality `0..5`; quiz attempt percentage
    matches `correct * 100 / total` within `1e-6`; each attempt has exactly `totalQuestions`
    question rows with unique order indices and consistent correctness; document names are safe
    and unique, SHA-256 is 64 lowercase hex and unique, PDF size is valid, reading position is
    within page count. PDF consistency requires one file per document with matching name, hash,
    and size (missing files → `MISSING_PDF`, extra → `INVALID_CONTENT`, mismatch →
    `PDF_HASH_MISMATCH`; unsafe names/traversal → `PATH_TRAVERSAL`).

## Dependency injection

`di/AppContainer` is a lightweight manual container owned by `RecallKitApplication`:

```text
RecallKitApplication.container (lazy)
  └── AppContainer
        ├── RecallKitDatabase (lazy; opens on first data access)
        ├── Sm2Scheduler (injectable clock, defaults to System.currentTimeMillis)
        ├── DeckRepositoryImpl / FlashcardRepositoryImpl / ReviewRepositoryImpl (lazy)
        ├── DocumentRepositoryImpl + ManagedDocumentFileStore (lazy)
        ├── QuizRepositoryImpl + QuizGenerator (lazy)
        ├── StatisticsRepositoryImpl (lazy)
        ├── DataStore<Preferences> "recallkit_settings" + DataStoreSettingsRepository (lazy)
        ├── BackupRepositoryImpl (lazy; filesDir/documents, filesDir/backup-staging, BuildConfig.VERSION_NAME)
        ├── SearchRepositoryImpl (lazy; database.searchDao())
        ├── AndroidPdfDocumentRenderer (PdfDocumentRenderer)
        ├── RoomTransactionRunner
        ├── initialSettings (first-run language from device locale)
        └── deck, flashcard, review, document, quiz, statistics, settings, backup, search, and deck-card use cases
```

`MainActivity` reads the container from the application, observes persisted settings
(`GetSettingsUseCase`, seeded with `container.initialSettings`), and passes `settings` to
`LocalizedRecallKitTheme`, which provides the selected locale/direction/theme and then hosts
`RecallKitApp`. No DI framework is used. ViewModel factories are created inline in the
composition root with `viewModelFactory { initializer { ... } }`.

## Presentation architecture

Each screen has an immutable UI-state data class, a `ViewModel`, and a stateless-ish composable that
receives state plus callbacks. ViewModels depend only on domain use cases.

- State is exposed as `StateFlow<UiState>`.
- Long-lived streams use `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)`.
- Retryable loads use a retry trigger with `flatMapLatest`, map failures to an error state, and
  preserve coroutine cancellation.
- Compose collects state with `collectAsStateWithLifecycle()`.
- Loading, empty, missing, and error states are rendered with shared `LoadingState`, `EmptyState`,
  and `ErrorState` composables.
- Validation errors are mapped from the domain enum to localized string resources in
  `core/ui/ValidationErrorMessages.kt`.
- Composables never access the database or repositories directly.
- Shared visual language lives in `core/ui/theme` (complete Light/Dark color schemes, extended
  `RecallTheme.colors` brand tokens in `Color.kt`, bold zero-letter-spacing typography in `Type.kt`,
  and rounded shapes) and `core/ui/components` (top app bar, gradient/tonal/secondary buttons,
  gradient FAB and RTL-aware animated progress bar, badges, pills, section headers, cards, metric
  and quick-action cards, and state views). Screens consume these components rather than one-off
  styling.
- `DashboardUiState` derives display-only `upToDateCount` and `learningProgress` from existing deck
  card counts and due counts; no persistence or scheduling rule changes.
- Review visuals map each grade to distinct accessible tokens in `feature/review/ReviewUiTokens.kt`
  (rose Again, amber Hard, blue Good, teal Easy) with matching glyphs.
- Flashcard study uses a Compose `graphicsLayer` 3D `rotationY` flip (`animateFloatAsState`) and the
  review card uses shared clickable card semantics for reveal.
- Review session submission guards against duplicate taps synchronously in the ViewModel, skips
  cards that disappear (`NotFoundException`), shows a retryable error on other failures, and
  distinguishes "reviewed one or more cards" from "nothing due" on completion.
- `DocumentListViewModel` combines a retryable `flatMapLatest` document stream with a screen-state
  flow (`isImporting`, snackbar `notice`, pending-deletion target). Import is guarded against
  duplicate taps, maps `Success`/`Duplicate`/`Failure`/unexpected exceptions to localized notices,
  and delete requires explicit confirmation before removing file + metadata.
- `PdfReaderViewModel` loads document metadata and file, opens the PDF session on `ioDispatcher`,
  persists page count and the clamped restored page index, and exposes `onPreviousPage`,
  `onNextPage`, `onPageVisible` (clamped, persists reading progress), and `renderPage` (background
  render with cancellation-safe release). `onCleared()` cancels jobs and closes the native session.
  The reader screen uses a `LazyColumn` of pages that render on demand, releases page bitmaps when
  disposed, and applies pinch zoom (1×–4×) while leaving one-finger vertical scrolling to the list
  at 1×.
- decorative emoji glyphs are centralized in `RecallGlyphs` (including `DOCUMENT`) and hidden from
  accessibility semantics (`clearAndSetSemantics`), while Material icons keep localized content
  descriptions.
- `QuizCenterViewModel` combines a retryable deck stream with selection state; question count
  defaults to 5 and is clamped to `1..maxQuestions` only for eligible decks, and start is enabled
  only when the selected deck can generate and the count is valid. `QuizSessionViewModel` loads a
  quiz, locks each answer after selection, tracks progression, computes the grade once, saves the
  completed attempt, retains a retryable failure state, and guards all actions while loading or
  saving; restart reloads a fresh quiz. `QuizHistoryViewModel` and `QuizAttemptDetailViewModel`
  expose retryable history/detail streams (`notFound` for invalid/missing attempts).
  `StatisticsViewModel` exposes the statistics stream with retry.
- Quiz accessibility uses explicit text badges in addition to color for correct/incorrect
  feedback, `stateDescription` on option cards, polite live regions for feedback/save status,
  content descriptions on question-count controls, and selected semantics on deck cards; option
  marker text is hidden from semantics.
- `DashboardScreen` adds a `QuizOverviewCard` between the review overview and quick actions with
  Quiz Center, Quiz History, and Statistics actions, showing attempt count and overall accuracy
  when attempts exist and a localized prompt otherwise. Its top bar includes a settings action
  opening the Settings screen.
- `SettingsViewModel` (Phase 5) combines a retryable settings load with local screen state
  (`operation`, `pendingRestore`, `notice`). `canEditSettings`/`canStartBackupOrRestore` are
  disabled while loading, after a load failure, during any operation, or while a restore
  confirmation is pending. Changing language/theme persists immediately and reports
  `SettingsUpdateFailed` on failure. Backup uses `ActivityResultContracts.CreateDocument` (lazy
  SAF output stream) and shows success counts/size or a localized safe error. Restore uses
  `ActivityResultContracts.OpenDocument`, stages/validates via `prepareRestore`, then shows a
  confirmation dialog with app version/counts; only **Restore** (explicit confirmation) calls
  `applyRestore`, while **Cancel** calls `cancelRestore` and deletes staging. Every action is
  guarded against duplicate submission; notices are dismissible.
- `SettingsScreen`/`SettingsDialogs` use the existing top bar, cards, selection controls, and
  dialogs; language options (English/فارسی) and theme options (System/Light/Dark) are shown with
  selected semantics/accessibility, the app version is displayed, and backup/restore show
  working/validating/restoring states, success notices with counts, and localized errors.
- `LocalizedRecallKitTheme` uses `LocalConfiguration.current` to build a locale-overridden
  `Configuration` (`en`/LTR or `fa`/RTL), provides the localized `Context`, `Configuration`,
  `Resources`, and `LayoutDirection` to the Compose tree, updates `Locale.getDefault()` while
  composed, and selects `RecallKitTheme(darkTheme = ...)` from System/Light/Dark settings.
  `bundle { language { enableSplit = false } }` is configured because language changes at
  runtime.
- **Phase 7 crash fix (shared owner-preservation rule):** replacing `LocalContext` with
  `baseContext.createConfigurationContext(configuration)` yields a detached `ContextImpl` that is
  not a `ContextWrapper` around `MainActivity`. Compose's
  `LocalActivityResultRegistryOwner.current` fallback walks `LocalContext` as a `ContextWrapper`
  chain, so it returns `null` and `rememberLauncherForActivityResult` throws
  `IllegalStateException: No ActivityResultRegistryOwner was provided via
  LocalActivityResultRegistryOwner` during composition. `LocalizedRecallKitTheme` therefore
  resolves the nearest `ActivityResultRegistryOwner` from the original `baseContext` wrapper chain
  (`Context.findActivityResultRegistryOwner()` / `findOwnerInWrapperChain`) before overriding
  `LocalContext`, captures it with `remember(baseContext)`, and explicitly provides it through
  `LocalActivityResultRegistryOwner` around `RecallKitTheme`. This keeps localized
  resources/direction and preserves `rememberLauncherForActivityResult` for every destination
  (notably Documents and Settings). Other screens using `BackHandler` are unaffected because
  `LocalOnBackPressedDispatcherOwner` falls back through `LocalView`/ViewTree.
- `SearchViewModel` (Phase 6) debounces non-blank query input by `SEARCH_DEBOUNCE_MS = 300L`
  (blank queries reset immediately to idle), uses `flatMapLatest` to observe reactive results for
  the trimmed current query, tracks loading/error/retry, guards against stale results from a
  previous query, and loads the scoped deck title independently (title load failure does not
  block search). The UI preserves the raw input string and computes idle/empty-result state from
  the trimmed query; debounce delay/window and loading/empty/error transitions are unit-tested.
- `DeckListViewModel` (Phase 6) keeps `sortOption` (default `UPDATED_DATE`) and `sortDirection`
  (default `DESCENDING`) in screen state and applies `DeckOrganizer.sort` to the observed list
  without mutating stored decks.
- `DeckDetailsViewModel` (Phase 6) loads `DeckCardItem` metadata via `GetDeckCardsUseCase`, applies
  `CardOrganizer.organize(filter, sort, direction, timeProvider())` in its state combine, keeps the
  unfiltered `allCards`/`totalCardCount` for the hero header, defaults to `ALL` +
  `CREATION_ORDER` + `ASCENDING`, and exposes `filter`/`sortOption`/`sortDirection` +
  `hasActiveFilter` so the screen can show filtered-empty state and reset to all cards.
- Screens use the shared Material 3 components and brand tokens; Search, Deck List, and Deck
  Details add localized search actions in their top bars (Deck Details opens search scoped to
  that deck). `SearchScreen` renders a search field with clear action, grouped Deck and
  Flashcard result sections, result-count label, deck title/question/answer preview, match-type
  pills, and highlighted matching substrings via `SearchTextMatcher` ranges; deck results open
  deck details and card results open the flashcard editor. Search/Deck List/Deck Details controls
  use shared `FilterChip`/`AssistChip` rows for sorting/filtering with localized labels, content
  descriptions, RTL-aware layout, and Light/Dark theme support.
### Screens

| Screen | Main behavior |
|---|---|
| Startup overlay (one-time) | Existing launcher icon fades/scales in over the current light/dark brand-gradient background, **RecallKit** title fades upward, and the overlay fades out at ~900 ms into the already-composed Dashboard; consumes touches only during the transition and is skipped after configuration recreation |
| Dashboard | Gradient hero; 2×2 metric cards (due today, total cards, decks, scheduled later); learning progress card; review overview with Start review when due/no-due state; quiz overview with Quiz Center/Quiz History/Statistics actions and attempt/accuracy summary; quick actions; up to three recent deck cards; queue/history actions; empty/error states |
| Deck list | Observable list with card-count pills, create/edit/delete dialogs, gradient FAB, empty state, top-bar search action, and sort controls (alphabetical, creation date, card count, recently updated; ascending/descending) |
| Deck details | Gradient deck hero with description and Study action, card-count header, styled card list, card CRUD, deck edit/delete, top-bar deck-scoped search action, flashcard review filter controls (all/due/upcoming/no history) and sort controls (creation order, question alphabetical, next review date; ascending/descending), with filtered-empty reset |
| Flashcard editor | Styled form for create/edit question and answer, inline validation, save loading state, error panel, cancel/missing states |
| Flashcard study | Distraction-free progress header, 3D flip card from question to answer, reveal/hide actions, previous/next/finish, completion, empty-deck state |
| Review queue | Summary card with due/upcoming counts, Start review and history shortcut, numbered due cards ordered earliest-first with deck/due date, loading/empty/error states |
| Review session | Progress bar, deck pill, question/answer card with reveal, four color-distinct rating buttons (Again/Hard/Good/Easy), saving/error feedback, completion card and no-due states |
| Review history | Count-pill header, newest-first cards with rating badge/pill, reviewed date/time, previous/next interval panel, empty state |
| Documents | Library list with title, size, import date, reading position pill, progress bar, delete action; empty/loading/error states; SAF import FAB/action; import progress card and snackbar notices; delete confirmation dialog |
| PDF reader | Top bar with document title, lazy vertical page list rendered as bitmaps, pinch zoom, previous/next controls with page counter and progress bar, loading/invalid/missing error states with retry, per-page render error with retry |
| Quiz Center | Eligible/ineligible deck cards with question/answer counts and explanations, selected-state semantics, question-count stepper with accessible labels, Start action disabled when ineligible; loading/empty/error states |
| Quiz session | Progress header, question and four option cards with immediate correct/incorrect text + color feedback and state descriptions, locked selections, Next/Finish, completion summary (score/percentage/counts), save-failure retry, restart, back-to-center/history actions |
| Quiz history | Newest-first attempt cards showing deck name, completion date, percentage score, question count, and correct/incorrect counts; loading/empty/error states; card click opens attempt detail |
| Quiz attempt detail | Attempt summary plus ordered question cards showing all options, selected/correct answers, and correctness badges; missing/error states |
| Statistics | 2×2 metric cards for decks, flashcards, review events, quiz attempts; quiz accuracy card with correct/incorrect totals; unified recent review/quiz activity list (quiz items open attempt detail); loading/error/empty states |
| Settings | Language selector (English/Persian), theme selector (System/Light/Dark), app version, Create backup (SAF `.rkbak`) and Restore backup (SAF `.rkbak`) with loading/working states, success/failure notices, and explicit restore-confirmation dialog |
| Search | Debounced global or deck-scoped search field with clear action, loading/idle/empty/error states with retry, grouped Deck and Flashcard result sections with result count, deck title/question/answer preview, match-type pills, highlighted matching substrings, and navigation to deck details or flashcard editor |

Primary actions use at least 48 dp touch targets (shared primary buttons 52 dp), icon-only controls
have content descriptions, and the theme supports complete light/dark schemes with contrast-checked
brand tokens (all checked text pairs ≥ 4.5:1). The brand palette is the default; dynamic color on
Android 12+ is optional. English strings live in `res/values/strings.xml` and Persian translations
(with RTL support) in `res/values-fa/strings.xml`; the two files maintain identical key sets
(385 strings + 15 plurals per locale after Phase 8 removal, including settings/backup/restore and
search/organization strings, with `tools:ignore="PluralsCandidate"` on multi-count summary
strings).
Back and chevron drawables are auto-mirrored for RTL, and progress fills from the start edge in
both layout directions. The Phase 3–6 screens consume the same shared components, colors, and
typography without replacing the established design.

## Startup animation

`core/ui/startup` provides the short one-time launch sequence without adding a navigation
destination or changing the dashboard:

- `StartupAnimationHost` is rendered once at the root of `RecallKitApp`, above the `NavHost` in a
  `Box`, so ordinary navigation inside the graph never remounts it or replays the animation. Its
  `rememberSaveable` consumed boolean is set when the sequence begins; configuration recreation
  therefore restores the consumed state and shows the already-composed dashboard directly instead
  of restarting the animation.
- `StartupAnimationOverlay` advances a single linear `Animatable` clock over **900 ms** and
  derives every property from `StartupAnimationSpec`, keeping the timeline synchronized:
  - `0–420 ms`: existing launcher foreground fades and scales from `0.82` to `1.0` (ease-out
    cubic), with an existing violet/blue brand halo behind it; the icon keeps its existing
    `ic_launcher_foreground` and `ic_launcher_background` identity.
  - `140–540 ms`: `R.string.app_name` fades in and translates upward from `16 dp` to `0 dp`.
  - `680–900 ms`: the whole overlay fades to transparent (ease-in-out), revealing the Dashboard
    that was composed underneath at launch; the overlay consumes pointer input until removal.
- `StartupAnimationSpec` is pure Kotlin and unit-tested for complete timeline coverage and bounds;
  `StartupAnimationState` is pure Kotlin and unit-tested for first-launch, finish, navigation, and
  configuration-change behavior. There is no artificial delay beyond the 900 ms timeline, and no
  new dependency, permission, or string resource.
- The overlay is inside `LocalizedRecallKitTheme`, so it picks up English LTR / Persian RTL layout
  direction, Light/Dark color tokens, and the selected locale automatically.

## Navigation

Routes are defined in `core/navigation/RecallKitRoutes.kt` and are independent of feature code:

| Destination | Route pattern |
|---|---|
| Dashboard | `dashboard` |
| Deck list | `decks` (optional `?openCreate={openCreate}`) |
| Deck details | `deck/{deckId}` |
| Flashcard editor | `deck/{deckId}/card` (optional `?flashcardId={flashcardId}`) |
| Flashcard study | `deck/{deckId}/study` |
| Review queue | `review` |
| Review session | `review/session` |
| Review history | `review/history` |
| Documents library | `documents` |
| PDF reader | `documents/{documentId}/reader` |
| Quiz Center | `quiz` |
| Quiz session | `quiz/session/{deckId}?count={count}` |
| Quiz history | `quiz/history` |
| Quiz attempt detail | `quiz/attempt/{attemptId}` |
| Statistics | `statistics` |
| Settings | `settings` |
| Search | `search` (optional `?deckId={deckId}`; missing/invalid/non-positive `deckId` → global search) |

- Builders reject non-positive IDs/counts with `IllegalArgumentException` (`reviewQueue()`,
  `reviewSession()`, `reviewHistory()`, `documents()`, `quizCenter()`, `quizHistory()`,
  `statistics()`, `settings()`, and `search(null)` take no arguments; `documentReader(id)`,
  `quizSession(deckId, count)`, `quizAttemptDetail(id)`, and `search(deckId)` validate positive
  values when a deck scope is supplied).
- Arguments are parsed defensively: `parsePositiveId` returns `null` for malformed/non-positive
  values, `parseQuestionCount` returns `null` for malformed/non-positive counts, and
  `parseOpenCreate` uses strict boolean parsing. Invalid IDs map to a safe `-1L`; a malformed
  explicit quiz count maps to `-1` so the session shows an invalid-request state instead of
  silently changing the requested count. Missing quiz-session count defaults to `5`.
  `DEFAULT_SEARCH_DECK_ID = "-1"`; missing, invalid, or non-positive `deckId` arguments fall back
  to global search. The UI shows a "not found"/invalid state instead of crashing.
- Back-to-center and back-to-history quiz actions navigate to the destination with
  `popUpTo(DASHBOARD) { inclusive = false }` and `launchSingleTop = true`.
- The `NavHost` and screen wiring live in `core/ui/RecallKitApp.kt`; `core/navigation` remains a
  pure route-definition package.

## Testing and CI

- **JVM unit tests** (`app/src/test`) — 510 tests covering:
  - SM-2 engine (initial state, all four ratings, reset/6-day/subsequent intervals, round-half-up,
    ease clamping, interval cap, timestamp saturation, invalid inputs, deterministic injected
    clock, rating mapping);
  - review use cases, `ReviewRepositoryImpl` (queue/summary/history mapping and limits, SM-2
    submission, transactional rollback simulation, error/cancellation translation), and fake DAO
    behavior;
  - review queue/session/history ViewModels and dashboard review summary states plus derived
    up-to-date count / learning progress;
  - Phase 1 use cases, validation, mappers, repositories, ViewModels, route parsing, and the
    retained Phase 0 `AppIdentityTest`;
  - Phase 3 document features: `ManagedDocumentFileStore` streaming, size/signature/empty/readable
    validation, SHA-256 hashing, containment-safe resolve/delete and idempotent deletion;
    `DocumentRepositoryImpl` import/duplicate/failure/cleanup/ordering/delete/progress/file
    resolution behavior; document use cases and validation errors; `DocumentListViewModel`
    loading/empty/error/import/duplicate/failure/confirmation/delete/import guards;
    `PdfReaderViewModel` document/file/PDF loading errors, clamped position restore, previous/next
    navigation, page visibility and progress persistence, background render delegation, session
    closure, and progress derivation; document/reader route parsing;
  - Phase 4 quiz/statistics features: `QuizGenerator` eligibility/dedup/distractors/correct-answer
    validity/deterministic shuffling/validation, `QuizScoring` evaluation/percentage edge cases,
    quiz and statistics use cases, `QuizRepositoryImpl` reactivity/generation/save/rollback/limits/
    detail/errors, `StatisticsRepositoryImpl` counts/accuracy/merged activity ordering/limits/
    reactivity/errors, Quiz Center/Session/History/Attempt Detail and Statistics ViewModels,
    dashboard quiz overview states, and quiz/statistics route parsing;
  - Phase 5 settings/backup: `BackupPayloadCodecTest` (container round-trip, limits, version
    compatibility, truncated/trailing/corrupted payloads, hash mismatch, bad magic/version,
    unsafe PDF names/path traversal, missing PDF bytes, signature validation, malformed
    counts/strings), `BackupRepositoryImplTest` (export success/failure mapping, PDF
    validation failures, restore preparation success/rejection/cleanup, confirmation-free
    preparation, apply success/rollback on transaction/settings/PDF failure, cancellation
    rollback, staging ID validation), `BackupValidatorTest` (metadata, ids, references,
    schedule/review/quiz/document constraints, quiz percentage/order/count consistency, PDF
    consistency), `DataStoreSettingsRepositoryTest` (defaults, codes, invalid values, read/write
    errors, replace), `SettingsAndBackupUseCasesTest`, `SettingsViewModelTest` (loading/error/
    retry, guards, language/theme updates, backup/restore state machine, picker failures,
    confirm/cancel/dismiss, exception mapping), and settings route assertions.
  - Phase 6 search/organization: `OrganizationSortersTest` (deck sorts/tie-breaking/Persian/card
    review filters/all sorts/schedule preservation), `SearchTextMatcherTest` (English
    case-insensitive/Persian literal/trim/non-overlap/special characters/empty ranges),
    `SearchRepositoryImplTest` (partial title/question/answer/deck/global/scoped/Persian matches,
    match-field classification, LIKE escaping, empty/invalid scope without DAO calls, reactive
    results, error wrapping), `SearchOrganizationUseCasesTest` (trimming, scope validation,
    blank/invalid guards, deck-card delegation), `SearchViewModelTest` (idle/loading/debounce/
    trimmed input/empty/error/retry/clear/scoped deck title/invalid scope fallback/reactivity/
    query replacement), plus added tests in `DeckDetailsViewModelTest` (filters, sorts, filtered
    empty, retry), `DeckListViewModelTest` (default sort, alphabetical/creation/card-count sorts,
    non-mutation), `FlashcardRepositoryImplTest` (deck-card metadata mapping and error wrapping),
    and `RecallKitRoutesTest` (search route/argument validation).
  - Phase 7 stability regression: `LocalizedRecallKitThemeTest` (owner lookup when the context
    itself is the owner, through wrapped base-context chains, absent owner, and null/missing
    chains). `MainDispatcherRule` and `kotlinx-coroutines-test` control the main dispatcher; no
    Mockito dependency was added.
  - Phase 9 startup animation: `StartupAnimationStateTest` (6 tests covering first-launch
    visibility, play marking, finish dismissal, configuration-change skip without restarting,
    recreation after completion, and repeated finish) and `StartupAnimationSpecTest` (5 tests
    covering the 800–1000 ms total duration, logo fade/scale entrance, delayed upward title
    motion, smooth overlay fade into the dashboard, and completion at the declared total without
    extra hold).
- **Instrumented tests** (`app/src/androidTest`) — 56 tests using real Room in-memory and on-disk
  databases and the platform PDF renderer: Phase 1 CRUD/projection/FK/cascade/missing-parent/reopen
  tests, schema version 4 and migration registration, initial state creation, review FK rejection,
  cascade deletion of review data, transaction rollback via a SQLite trigger, explicit migrations
  1 → 2, 2 → 3, and 3 → 4 (including the full 1 → 4 chain) from real SQLite files verifying decks,
  cards, review state/history, documents, and quizzes are preserved and `PRAGMA foreign_key_check`
  passes, end-to-end review/quiz flows, quiz FK/unique/cascade/set-null semantics, transactional
  rollback on question insert failure, statistics aggregation, missing-card failure, persistence
  across database reopen, document DAO CRUD/ordering/unique constraints/SHA lookup,
  `AndroidPdfDocumentRenderer` session, page rendering, invalid/encrypted/missing file errors, and
  resource cleanup, Phase 5 `BackupDaoIntegrationTest` (transactional full replacement and
  rollback), and Phase 6 `SearchOrganizationRoomIntegrationTest` (real SQLite search across deck
  titles/questions/answers, global/in-deck scoping, Persian partial matches, LIKE escaping, empty/
  invalid scope, search use-case integration, and `observeDeckCards` schedule/history metadata),
  and Phase 7 `LocalizedRecallKitThemeInstrumentedTest` (1 compile-verified test composing
  `rememberLauncherForActivityResult` inside `LocalizedRecallKitTheme` in a test
  `ComponentActivity`; the test activity is declared in `app/src/androidTest/AndroidManifest.xml`).
  They are compiled locally but require a device/emulator to execute; the current local
  environment and CI do not run them.
- Android lint runs via `./gradlew lintDebug`.
- The debug APK is built via `./gradlew assembleDebug` and uploaded by CI as an artifact.
- The GitHub Actions workflow is unchanged from Phase 1: lint, JVM tests, debug APK, artifact
  upload. It does not run instrumented tests. Remote CI remains unverified until the repository is
  committed and pushed.

## Planned evolution

### Phase 3 — delivered

Documents and PDF import/reading are implemented as recommended: managed internal PDF storage,
SAF-only import with MIME/signature/size validation and SHA-256 duplicate detection, Room schema
version 3 with exported `3.json` and explicit `MIGRATION_2_3` preserving all existing decks, cards,
schedules, and review history, new `DocumentRepository`/use cases without changing Phase 1/2
contracts, the Documents library and `PdfRenderer` reader screens, and zero new permissions or
dependencies. PDF text extraction, search, OCR, highlights, and annotations remain explicitly out
of scope; pages are rendered as bitmaps only.

### Phase 4 — delivered

Quiz Center, randomized multiple-choice generation from deck flashcards, immediate feedback,
scoring, transactional attempt persistence with question snapshots, Quiz History with answer
inspection, Statistics derived only from stored data, dashboard quiz overview, and Room schema
version 4 with exported `4.json` and explicit `MIGRATION_3_4` preserving all existing data. Quiz
questions are never extracted from PDFs.

### Phase 4.1 — release readiness

`versionCode` raised from 1 to 2 (versionName remains `0.4.0`) for an in-place update; lint
findings reviewed and safe fixes applied, leaving only the dependency-version advisory; unused
quiz resources removed from both locales with key parity kept; Room schema version 4, migrations,
dependencies, and permissions unchanged. Android 11 install/manual testing guidance is recorded
in `docs/PHASE_4_1_REPORT.md`.

### Phase 5 — settings and offline backup/restore (delivered)

Settings screen with persisted language (`en`/`fa`, LTR/RTL) and theme (`system`/`light`/`dark`)
via DataStore Preferences `recallkit_settings`; app version display; offline `.rkbak` backup and
restore through SAF only with a versioned checksummed binary container covering all seven Room
tables, settings, and managed PDF bytes; structural/referential/PDF-hash validation; private
staging; explicit confirmation; and transactional database replacement with PDF/settings rollback
on failure. Room schema remains version 4; `BackupDao` adds queries only; prior migrations and
all Phase 1–4.1 artifacts are unchanged. No permissions or network/cloud/AI access were added;
`androidx.datastore:datastore-preferences:1.3.0` is the only new dependency.

### Phase 6 — search and organization (delivered)

Offline search across deck titles and flashcard questions/answers, global and deck-scoped, with
escaped SQLite `LIKE` partial matching, English case-insensitive and Persian literal substring
support, blank-query/no-scope short-circuits, a `300 ms`-debounced reactive Search screen with
loading/empty/error states, match highlighting, and result navigation; deck sorting by
alphabetical, creation date, card count, or recently updated in either direction; flashcard
filtering by all/due/upcoming/no-review-history and sorting by creation order, question
alphabetical, or next review date in either direction, all as pure read-only `DeckOrganizer`/
`CardOrganizer` rules preserving schedules and review history. Room schema remains version 4
with no new migration or index: `SearchDao` adds read-only queries, `FlashcardDao` adds
`observeDeckCards` plus `EXISTS(review_events)` projection, prior migrations and 1.json–4.json are
unchanged, and the no-destructive-fallback builder is unchanged. No new dependency or permission
was added, and no Phase 7 work has started.

### Phase 7 — stability and crash investigation (delivered)

Investigated the two reported v0.6.0 crashes (tapping Documents and tapping Settings) separately
and traced both to the shared `LocalizedRecallKitTheme` owner-lookup failure: overriding
`LocalContext` with `createConfigurationContext` detached the context from `MainActivity`, so
`rememberLauncherForActivityResult` could not find an `ActivityResultRegistryOwner` during
composition. The theme now resolves the owner from the original wrapper chain before replacing
`LocalContext` and explicitly provides `LocalActivityResultRegistryOwner`, preserving localized
language/theme behavior and all screen UI. Added 4 JVM regression tests and 1 compile-verified
instrumentation regression test; Documents and Settings are the only screens using
`rememberLauncherForActivityResult` (Quiz Center and other screens were audited and do not share
the affected lookup). Version bumped to `0.7.0` / `versionCode 5`; Room schema remains version 4
with no migration, dependency, or permission changes. On-device execution remains pending
because no device/emulator/adb is available.

### Phase 8 — removed

The Phase 8 Question Generator feature (dashboard shortcut, screen/route, offline PDF text
extraction, chapter detection, rule-based question generation/editing, saved question-set UI,
and the separate `QuestionBankDatabase` code/schema export) was removed, returning the app to the
Phase 1–7 baseline. Phase 3 PDF import and native `PdfRenderer` reading and Phase 4 quiz
generation from flashcards are preserved. `RecallKitDatabase` remains schema version 4 with
unchanged migrations and `.rkbak` backup format; legacy on-device `recallkit_questions.db` files
are left untouched and no longer created or opened, with no destructive migration. See
`docs/PHASE_8_REMOVAL_REPORT.md`.

### Phase 9 — startup animation (delivered)

Added the short one-time Compose startup overlay in `core/ui/startup` with the existing launcher
icon, brand gradient halo, and localized app name over the current light/dark theme tokens. The
900 ms timeline fades/scales the logo (`0–420 ms`), brings the title upward (`140–540 ms`), and
fades the overlay into the already-composed dashboard (`680–900 ms`). A root-level
`rememberSaveable` consumed flag prevents replay during ordinary navigation and configuration
changes; the overlay consumes touches only while visible. Added 11 JVM tests in
`StartupAnimationStateTest` and `StartupAnimationSpecTest` (510 total across 46 classes). No new
dependency, permission, string, database, schema, migration, backup, or navigation change.

### Future phases (not started)

Further study enhancements remain future work. OCR, highlighting, annotations, cloud/network
sync, and release signing remain out of scope.

## Explicit non-goals

No PHP, web app/PWA, Flutter, React Native, Docker, cloud backend, or AI API. No heavy dependency
is included until a phase needs it. Release signing, analytics, and network sync are out of scope.
