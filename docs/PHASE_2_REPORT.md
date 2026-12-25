# RecallKit — Phase 2 Report: Smart Review & Spaced Repetition

**Phase:** 2 — Smart Review & Spaced Repetition
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 19 December 2026

## 1. Executive summary

Phase 2 adds an offline spaced-repetition system on top of the Phase 1 persistence and flashcard
foundation, without removing or breaking any existing functionality, user data, tests, or reports:

- **SM-2 scheduling engine**: pure-Kotlin `Sm2Scheduler` with deterministic injected clock,
  initial ease `2.5`, minimum ease `1.3`, first success `1` day, second success `6` days, later
  `previousInterval × updatedEaseFactor` (round-half-up), failure reset to `1` day, interval cap
  and safe timestamp arithmetic.
- **Persisted review state and history**: Room schema **version 2** with separate
  `card_review_state` and `review_events` tables, cascade foreign keys, indices, exported `2.json`
  (with `1.json` preserved), and an explicit `Migration(1, 2)` that backfills a valid initial
  schedule for every existing flashcard while preserving all decks/cards.
- **Transactional review submission**: `ReviewRepositoryImpl` runs schedule read → SM-2 →
  schedule update → history insert inside a Room transaction (`RoomTransactionRunner` using
  `withTransaction`), with rollback on failure.
- **New-card auto-initialization and cascade integrity**: creating a flashcard atomically inserts
  its initial schedule; editing a card preserves schedule/history; deleting a card or deck
  cascades to review state and history.
- **Review UI**: dashboard due/upcoming counts, Start review/no-due state, review queue,
  graded review session (reveal → Again/Hard/Good/Easy → progress → completion), and review
  history, plus complete English and Persian string resources.
- **Manual DI and navigation**: `AppContainer` wires the scheduler, repositories, transaction
  runner, and review use cases; stable routes `review`, `review/session`, and `review/history`
  were added; all Phase 1 routes remain intact.
- **Verification**: 137 JVM unit tests executed and passed; 20 instrumented Room/migration tests
  compile-verified only (no device/emulator); Android lint passed with 0 issues; debug APK built
  and metadata/signature inspected (`versionName 0.3.0`, `versionCode 1`).

No new dependency, network permission, cloud service, or Phase 3 feature was added. No commit,
push, staging, visibility change, or project data deletion was performed.

## 2. Scope and preservation of earlier work

- **Preserved**: Phase 0 foundation, Phase 1 deck/flashcard CRUD, study screen, theme, localization,
  navigation, exported `1.json`, Phase 0/1 reports, existing tests, and existing user data.
- **Phase 1 repository contracts** (`DeckRepository`, `FlashcardRepository`) remain stable; review
  capability was added as a new `ReviewRepository` rather than overloading existing interfaces.
- **No destructive migration fallback**: `RecallKitDatabase.create` registers
  `MIGRATIONS = RecallKitMigrations.ALL` and does not call `fallbackToDestructiveMigration()`.
- **Dependency bump**: only `versionName` changed from `0.2.0` to `0.3.0`; `versionCode` stays `1`.
  No library or tool version was changed in Phase 2.

## 3. Implemented features and behavior

### 3.1 SM-2 scheduling engine (`domain/sm2/Sm2Scheduler.kt`)

`Sm2Scheduler(clock: () -> Long = System::currentTimeMillis)` is pure Kotlin (no Android/Room
imports) and deterministic with an injectable clock.

| Rule | Behavior |
|---|---|
| Initial state | `repetitions = 0`, `intervalDays = 0`, `easeFactor = 2.5`, `dueAt = now`, `lastReviewedAt = null`, `updatedAt = now` |
| Ease factor update | `EF' = EF + (0.1 - (5 - q) × (0.08 + (5 - q) × 0.02))`, applied for all qualities, then clamped to `≥ 1.3` |
| Failure (`q < 3`, Again) | `repetitions = 0`, `intervalDays = 1` day, updated ease still persisted |
| First success (`q ≥ 3`) | `repetitions = 1`, `intervalDays = 1` day |
| Second success (`q ≥ 3`) | `repetitions = 2`, `intervalDays = 6` days |
| Later successes (`q ≥ 3`) | `repetitions += 1`, `intervalDays = round-half-up(previousIntervalDays × EF')` using `floor(x + 0.5)` |
| Due timestamp | `reviewedAt + intervalDays × 86,400,000`, saturating at `Long.MAX_VALUE` rather than overflowing |
| Safety cap | Intervals clamped to `1..36,500` days; non-finite calculations capped deterministically |
| Validation | Positive card id, quality `0..5`, non-negative counters/timestamps, finite ease `≥ 1.3`; invalid input throws `ValidationException` with `INVALID_FLASHCARD_ID`, `INVALID_REVIEW_QUALITY`, or `INVALID_REVIEW_STATE` |
| Result | `ReviewResult` carries the updated schedule plus `quality`, `previousIntervalDays`, `previousEaseFactor`, and `reviewedAt` for history |

Examples used in tests: every rating updates ease (`Again` −0.8, `Hard` −0.14, `Good` 0,
`Easy` +0.1); remaining at `6` days with `EF = 2.5` gives Hard `14` days (`EF 2.36`), Good `15`
days (`EF 2.5`), Easy `16` days (`EF 2.6`); `5 × 2.5 = 12.5` rounds to `13`; repeated Again
reviews clamp ease at `1.3`.

### 3.2 Ratings and localization

Only four grades are accepted, mapped to SM-2 quality:

| UI label (English / Persian) | `ReviewRating` | Quality |
|---|---|---:|
| Again / دوباره | `ReviewRating.AGAIN` | 0 |
| Hard / سخت | `ReviewRating.HARD` | 3 |
| Good / خوب | `ReviewRating.GOOD` | 4 |
| Easy / آسان | `ReviewRating.EASY` | 5 |

Labels and all review UI text come from string resources: English in
`res/values/strings.xml` and Persian in `res/values-fa/strings.xml` (148 keys/plurals in each, key
sets verified equal). Persisted event qualities are mapped back to labels with
`ReviewRating.fromQuality`; unknown stored values show a localized fallback label.

### 3.3 Persistence and migration

See section 4.

### 3.4 Domain, use cases, and data layer

- **Models**: `ReviewRating`, `ReviewSchedule`, `ReviewResult`, `ReviewEvent`, `ReviewQueueItem`,
  `ReviewSummary`, `ReviewHistoryItem`.
- **Repository interface**: `ReviewRepository` with `observeDueQueue()`, `observeSummary()`,
  `observeHistory(limit = 200)`, and `submitReview(flashcardId, rating)`.
- **Use cases**: `GetDueFlashcardsUseCase`, `GetReviewSummaryUseCase`, `SubmitReviewUseCase`,
  `GetReviewHistoryUseCase` (validates positive limit), and `GetNextReviewUseCase`.
- **Validation errors**: `INVALID_REVIEW_QUALITY`, `INVALID_REVIEW_STATE`,
  `INVALID_HISTORY_LIMIT` added to `ValidationError`; localized messages in
  `ValidationErrorMessages.kt`.
- **Error semantics**: `dbCall` and `mapDatabaseErrors` translate unexpected storage failures to
  `DataAccessException` while preserving `CancellationException`, `NotFoundException`,
  `ValidationException`, and `DataAccessException`.
- **Mappers**: `EntityMappers.kt` maps `CardReviewStateEntity`, `ReviewEventEntity`,
  `ReviewQueueRow`, `ReviewHistoryRow`, and `ReviewCounts` to/from domain types; Room entities never
  reach domain or UI.
- **Transactions**: `TransactionRunner` / `RoomTransactionRunner` wrap submission in
  `database.withTransaction`; JVM tests use `FakeTransactionRunner` snapshots to simulate rollback.
- **New-card flow**: `FlashcardRepositoryImpl.createFlashcard` calls
  `FlashcardDao.insertWithInitialReviewState(flashcard, now)`, a `@Transaction` DAO default method
  that inserts the card and its initial schedule atomically. `updateFlashcard` updates only the
  card row; deleting card/deck relies on `ON DELETE CASCADE`.

### 3.5 UI and navigation

| Screen | Phase 2 additions |
|---|---|
| Dashboard | Due and upcoming review counts, **Start review** action when cards are due, no-due state, and **Review queue** / **Review history** actions; combined loading/error handling for decks and summary with retry |
| Review queue (`review`) | Due/upcoming counts, start-review and history actions, earliest-due-first list with question, deck title, due date; loading, empty, and error/retry states |
| Review session (`review/session`) | Progress text and bar, card question, reveal answer, four rating buttons only after reveal, saving indicator, retryable save error, completion state with count, empty/no-due state; duplicate taps guarded synchronously; deleted/missing cards skipped via `NotFoundException` |
| Review history (`review/history`) | Newest-first list capped at 200 events showing card question, deck title, localized rating, localized review timestamp, and previous/next intervals; loading, empty, error/retry states |

- All screens use immutable UI state + `ViewModel` + `StateFlow` with
  `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)`, retry triggers with
  `flatMapLatest`, and `collectAsStateWithLifecycle()`.
- Composables never access DAOs or repositories; ViewModels depend only on domain use cases.
- Primary/rating actions use `heightIn(min = 48.dp)` touch targets; icon-only back buttons have
  localized content descriptions; the reveal surface has an accessible click label.
- Existing Material 3 light/dark themes, dynamic color, and RTL/LTR support apply to all new
  screens; Persian strings live in the `values-fa` resource qualifier.
- Routes added in `RecallKitRoutes`: `review` (`reviewQueue()`), `review/session`
  (`reviewSession()`), `review/history` (`reviewHistory()`); Phase 1 routes unchanged.
- `AppContainer` exposes the new use cases and `RecallKitApp` wires the three destinations.

## 4. Database architecture and migration

### 4.1 Configuration

- `RecallKitDatabase` (`core/database/RecallKitDatabase.kt`): entities `DeckEntity`,
  `FlashcardEntity`, `CardReviewStateEntity`, `ReviewEventEntity`; `version = 2`;
  `exportSchema = true`; database name `recallkit.db`.
- Exported schemas:
  - `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/1.json` — untouched
    (`identityHash 6d60d23c9809ce85c4e2f02ff7118466`).
  - `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/2.json` — generated by
    KSP (`identityHash 36438d8139f6c3ed9ec4f5438b652947`).
- `MIGRATIONS = RecallKitMigrations.ALL` = `arrayOf(MIGRATION_1_2)`.
- No type converters; all columns are primitives, `String`, or `Long`.

### 4.2 Schema version 2

| Table | Columns | Keys, constraints, indices |
|---|---|---|
| `decks` | `id`, `title`, `description`, `createdAt`, `updatedAt` | Unchanged: PK `id` auto-generated; index on `updatedAt` |
| `flashcards` | `id`, `deckId`, `question`, `answer`, `createdAt`, `updatedAt` | Unchanged: PK `id`; FK `deckId → decks.id` `ON DELETE CASCADE`; index on `deckId` |
| `card_review_state` | `flashcardId`, `repetitions`, `intervalDays`, `easeFactor`, `dueAt`, `lastReviewedAt` (nullable), `updatedAt` | PK/FK `flashcardId → flashcards.id` `ON DELETE CASCADE`; index on `dueAt` |
| `review_events` | `id`, `flashcardId`, `quality`, `previousIntervalDays`, `newIntervalDays`, `previousEaseFactor`, `newEaseFactor`, `reviewedAt`, `nextDueAt` | PK `id` auto-generated; FK `flashcardId → flashcards.id` `ON DELETE CASCADE`; indices on `flashcardId` and `reviewedAt` |

All timestamps are epoch milliseconds. Event rows are append-only history.

### 4.3 Explicit migration `1 → 2` (`core/database/RecallKitMigrations.kt`)

`MIGRATION_1_2` executes:

1. `CREATE TABLE card_review_state (...)` with primary key on `flashcardId`, cascade FK to
   `flashcards(id)`, and `CREATE INDEX index_card_review_state_dueAt`.
2. `CREATE TABLE review_events (...)` with autoincrement primary key, cascade FK to
   `flashcards(id)`, and indices `index_review_events_flashcardId` and
   `index_review_events_reviewedAt`.
3. Backfill for existing cards:
   `INSERT INTO card_review_state (flashcardId, repetitions, intervalDays, easeFactor, dueAt,
   lastReviewedAt, updatedAt) SELECT id, 0, 0, 2.5, createdAt, NULL, createdAt FROM flashcards`.
   Existing decks and flashcards are not modified; every existing card becomes due immediately
   with its creation timestamp as `dueAt`/`updatedAt`.

The SQL matches the generated `2.json` schema. Migration tests build a real version 1 SQLite file
from the exported v1 schema, open it with Room v2 + production migrations, and verify deck/card
preservation, initial state values, `PRAGMA foreign_key_check` = 0 rows, and working review history.

## 5. Files created and modified

Because the repository has no commits, Git reports all files as untracked. Relative to Phase 1,
this phase added/updated the following.

### Created — production code

- **Schema**: `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/2.json`
- **Room** (`.../core/database/`): `CardReviewStateEntity.kt`, `ReviewEventEntity.kt`,
  `ReviewProjections.kt`, `ReviewDao.kt`, `RecallKitMigrations.kt`
- **Domain models** (`.../domain/model/`): `ReviewRating.kt`, `ReviewSchedule.kt`,
  `ReviewResult.kt`, `ReviewEvent.kt`, `ReviewQueueItem.kt`, `ReviewSummary.kt`,
  `ReviewHistoryItem.kt`
- **Domain repository** (`.../domain/repository/`): `ReviewRepository.kt`
- **SM-2 engine** (`.../domain/sm2/`): `Sm2Scheduler.kt`
- **Review use cases** (`.../domain/usecase/`): `GetDueFlashcardsUseCase.kt`,
  `GetReviewSummaryUseCase.kt`, `SubmitReviewUseCase.kt`, `GetReviewHistoryUseCase.kt`,
  `GetNextReviewUseCase.kt`
- **Data** (`.../data/repository/`): `ReviewRepositoryImpl.kt`, `TransactionRunner.kt`
- **Feature review** (`.../feature/review/`): `ReviewQueueViewModel.kt`, `ReviewQueueScreen.kt`,
  `ReviewSessionViewModel.kt`, `ReviewSessionScreen.kt`, `ReviewHistoryViewModel.kt`,
  `ReviewHistoryScreen.kt`, `ReviewFormatting.kt`
- **Resources**: `app/src/main/res/values-fa/strings.xml` (Persian translations)
- **Docs**: `docs/PHASE_2_REPORT.md` (this report)

### Modified — production code

- `core/database/FlashcardDao.kt` — `insertInitialReviewState` query and `@Transaction`
  `insertWithInitialReviewState`
- `core/database/RecallKitDatabase.kt` — added review entities/DAO, version 2,
  `MIGRATIONS = RecallKitMigrations.ALL`
- `domain/exception/DomainExceptions.kt` — added review validation errors
- `data/mapper/EntityMappers.kt` — review entity/projection mappings
- `data/repository/FlashcardRepositoryImpl.kt` — atomic initial review state on create
- `di/AppContainer.kt` — review repository, scheduler, transaction runner, use cases
- `core/navigation/RecallKitRoutes.kt` — `review`, `review/session`, `review/history` routes and
  builders
- `core/ui/RecallKitApp.kt` — dashboard summary argument and review destinations
- `core/ui/ValidationErrorMessages.kt` — new validation error messages
- `feature/dashboard/DashboardViewModel.kt` and `DashboardScreen.kt` — review summary, Start
  review/no-due state, queue/history actions
- `res/values/strings.xml` — English review strings/plurals
- `app/build.gradle.kts` — `versionName = "0.3.0"` only

### Created — tests

- **JVM (`app/src/test/java/com/berlin2100/recallkit/`)**: `domain/Sm2SchedulerTest.kt`,
  `domain/ReviewUseCasesTest.kt`, `data/ReviewRepositoryImplTest.kt`,
  `feature/review/ReviewQueueViewModelTest.kt`, `feature/review/ReviewSessionViewModelTest.kt`,
  `feature/review/ReviewHistoryViewModelTest.kt`
- **Instrumented (`app/src/androidTest/java/com/berlin2100/recallkit/`)**:
  `core/database/RecallKitMigrationTest.kt`, `data/repository/ReviewRoomIntegrationTest.kt`

### Modified — tests and docs

- **JVM tests**: `testing/FakeDaos.kt` (initial-state tracking in `FakeFlashcardDao`, new
  `FakeReviewDao`), `testing/Fakes.kt` (new `FakeReviewRepository`, `FakeTransactionRunner`),
  `feature/dashboard/DashboardViewModelTest.kt` (+2 tests), `data/FlashcardRepositoryImplTest.kt`
  (+3 initial-state tests), `core/navigation/RecallKitRoutesTest.kt` (new route assertions)
- **Instrumented tests**: `core/database/RecallKitDatabaseTest.kt` (updated for version 2; added
  initial-state, FK rejection, cascade and rollback tests)
- **Docs**: `README.md`, `docs/ARCHITECTURE.md`, `docs/DEVELOPMENT_SETUP.md`, this report
- Removed `.gitkeep` from the now-populated `feature/review` package

### Unchanged

- `gradle/libs.versions.toml`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`,
  `gradle/wrapper/*`, `gradlew`, `gradlew.bat`, `.gitignore`, `.editorconfig`,
  `.github/workflows/android-ci.yml`, `app/src/main/AndroidManifest.xml` (no new permissions),
  `app/schemas/.../1.json`, Phase 0/1 reports, launcher resources, and theme tokens.

## 6. Dependency and toolchain versions

No dependency was added or upgraded in Phase 2. Versions remain those of Phase 1:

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

## 7. Verification results

All Gradle commands were run locally on the Termux/ARM64 device with the documented local-only
flags:

```bash
./gradlew <tasks> --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain
```

### 7.1 Gradle configuration, Room/KSP codegen, Kotlin compilation

- `:app:compileDebugKotlin` (including `kspDebugKotlin`, Room code generation, schema export,
  resource processing): **BUILD SUCCESSFUL in 15m 50s**, no Kotlin errors/warnings.
- Generated `app/schemas/.../2.json`; `1.json` unchanged. Schema v2 SQL verified against
  `MIGRATION_1_2` SQL.
- `:app:compileDebugAndroidTestKotlin`: **BUILD SUCCESSFUL** (see 7.3).
- Local `aapt2` emits noisy `No package ID 7f found…` lines during resource processing; these are
  known harmless artifacts of the Termux `aapt2` override (also observed in Phase 1).

### 7.2 JVM unit tests (executed locally)

Command: `./gradlew :app:testDebugUnitTest …`
Result: **BUILD SUCCESSFUL in 4m 48s** — 137 tests completed, 0 failed, 0 errors, 0 skipped (XML
results in `app/build/test-results/testDebugUnitTest/`).

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `AppIdentityTest` (Phase 0, retained) | 2 | 0 | 0 | 0 |
| `RecallKitRoutesTest` | 5 | 0 | 0 | 0 |
| `DeckRepositoryImplTest` | 10 | 0 | 0 | 0 |
| `FlashcardRepositoryImplTest` (incl. +3 initial-state tests) | 13 | 0 | 0 | 0 |
| `DeckUseCasesTest` | 8 | 0 | 0 | 0 |
| `FlashcardUseCasesTest` | 8 | 0 | 0 | 0 |
| `Sm2SchedulerTest` (new) | 15 | 0 | 0 | 0 |
| `ReviewUseCasesTest` (new) | 8 | 0 | 0 | 0 |
| `ReviewRepositoryImplTest` (new) | 13 | 0 | 0 | 0 |
| `DashboardViewModelTest` (incl. +2 review-summary tests) | 4 | 0 | 0 | 0 |
| `DeckDetailsViewModelTest` | 9 | 0 | 0 | 0 |
| `DeckListViewModelTest` | 8 | 0 | 0 | 0 |
| `FlashcardEditorViewModelTest` | 10 | 0 | 0 | 0 |
| `FlashcardStudyViewModelTest` | 6 | 0 | 0 | 0 |
| `ReviewQueueViewModelTest` (new) | 5 | 0 | 0 | 0 |
| `ReviewSessionViewModelTest` (new) | 9 | 0 | 0 | 0 |
| `ReviewHistoryViewModelTest` (new) | 4 | 0 | 0 | 0 |
| **Total** | **137** | **0** | **0** | **0** |

Coverage highlights:

- **SM-2 exhaustive**: initial state + explicit timestamp, invalid initial inputs, first/second/
  later intervals for Hard/Good/Easy, Again reset from initial and mature states, ease update
  formula values, ease clamping (including repeated Again), round-half-up, interval cap, timestamp
  saturation near `Long.MAX_VALUE`, invalid quality/state/timestamp, deterministic injected clock,
  rating→quality mapping and `fromQuality`.
- **Use cases**: delegation of queue/summary/history/next, default and custom history limits,
  invalid limit and card id validation, all four rating submissions, propagation of
  `NotFoundException`/`DataAccessException`.
- **Repository**: due filtering (`dueAt <= now`), ordering, domain mapping, summary counts,
  reactive updates after submission, history ordering/limit/enrichment, invalid limit, SM-2
  updates and event insertion, previous/updated ease on Hard, Again reset, missing schedule/
  concurrent row update `NotFoundException`, rollback simulation when event insert fails, storage
  error translation on flows/read/write, cancellation propagation, initial-state rollback on
  flashcard create, edit preserving initial schedule, delete removing initial state.
- **ViewModels**: dashboard summary counts/error/retry; queue loading/empty/error/retry/reactive
  updates; session reveal requirement, rating-before-reveal ignored, progression/completion,
  empty queue, rapid duplicate-tap guard via gate, failure + retry, missing-card skip, load retry;
  history default limit/empty/error/retry/reactive updates.
- **First run findings fixed before final pass**: two new test assertions needed correction
  (`Sm2SchedulerTest` expected `INVALID_FLASHCARD_ID` for non-positive card id, and
  `ReviewRepositoryImplTest` seeded multiple cards under the same fake deck title). Both were test
  data/expectation mistakes, not production defects; fixed and re-run.

### 7.3 Instrumented Room/migration tests (compiled only — not executed)

Command: `./gradlew :app:compileDebugAndroidTestKotlin …`
Result: **BUILD SUCCESSFUL in 2m 26s** (final dedicated invocation; 31 tasks up-to-date).
Compilation covers 20 tests in 4 classes.

| Test class | Tests | Coverage |
|---|---:|---|
| `RecallKitDatabaseTest` | 10 | Version 2 + migration registered; Phase 1 CRUD/projection/ordering/FK/cascade/missing-parent; `insertWithInitialReviewState`; review FK rejection of orphan state/event; cascade delete of state/history via card and deck; transaction rollback of schedule update when event insert fails (SQLite trigger) |
| `RecallKitMigrationTest` (new) | 2 | Real SQLite v1 file → Room v2 with production migrations: decks/cards intact, initial state backfill per card, `PRAGMA foreign_key_check` clean, empty history; due queue/history/review submission/summary work after migration |
| `RepositoryRoomIntegrationTest` | 5 | Phase 1 end-to-end deck/card flows under real Room |
| `ReviewRoomIntegrationTest` (new) | 3 | New-card initial schedule + full review flow through use cases (queue/next/summary/submit/history/edit/deck delete cascade); missing card NotFound; state/history persistence across database close/reopen |
| **Total** | **20** | **Compiled locally, not executed** |

These tests were **not executed**: this environment has no working `adb`, device, or emulator, and
`.github/workflows/android-ci.yml` does not run `connectedDebugAndroidTest`. They must be executed
on a device/emulator with `./gradlew connectedDebugAndroidTest` before claiming runtime SQLite
verification.

### 7.4 Android lint

Command: `./gradlew :app:lintDebug …`
Result: **BUILD SUCCESSFUL in 13m 30s**, **0 issues** (`No issues found.`; SARIF results: 0).
Report: `app/build/reports/lint-results-debug.html` (also `.txt`, `.xml`, `.sarif`).

### 7.5 Debug APK build and verification (executed locally)

Command: `./gradlew :app:assembleDebug …`
Result: **BUILD SUCCESSFUL in 3m 32s** (39 actionable tasks: 4 executed, 35 up-to-date), no compiler warnings

| Property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **14,080,738 bytes** (13.43 MiB) |
| SHA-256 | `99705d8806f00eaf377c95dcc139e0e0b6785f7dd5abad89172b372f3f9f68ac` |
| Package | `com.berlin2100.recallkit` |
| versionCode / versionName | `1` / `0.3.0` |
| minSdk / targetSdk / compileSdk | `26` / `37` / `37` |
| Signing | Debug certificate (`C=US, O=Android, CN=Android Debug`); APK Signature Scheme v2 verified; 2048-bit RSA |
| Metadata check | `aapt2 dump badging` (Termux `aapt2`; the SDK `aapt2` is x86_64 and cannot execute on ARM64) and `apksigner verify --verbose --print-certs`; package/version/label/launchable activity confirmed; no network permission |

### 7.6 Remote CI status

`.github/workflows/android-ci.yml` is unchanged from Phase 0/1: lint, JVM unit tests, assemble
debug APK, upload `recallkit-debug-apk`. It has **not run remotely** because the repository has no
commits and has not been pushed. No GitHub Actions success is claimed. Local verification is the
only executed verification for Phase 2; the first push/trigger will be the authoritative CI result.
CI does not execute instrumented tests.

## 8. Known limitations

1. **Instrumented tests not executed**: all 20 Room/migration tests (including the new explicit
   1 → 2 migration tests and real-SQLite rollback trigger test) are compile-verified only. No
   device, emulator, or working `adb` is available locally and CI has no connected-test step.
   Runtime SQLite migration/cascade/transaction behavior is therefore asserted by tests awaiting
   device execution.
2. **No UI/instrumentation Compose tests**: screen behavior is covered indirectly through
   ViewModel tests and successful compilation; the app was not manually exercised on a device in
   this environment.
3. **Due queue is evaluated at collection time**: `observeDueQueue`/`observeSummary` compute their
   "now" boundary when the Room Flow is collected; they update on any review-state change but do
   not tick automatically as wall-clock time passes while a screen stays open. A time-based refresh
   can be added later if needed.
4. **History view capped at 200 events**: `GetReviewHistoryUseCase` defaults to the newest 200
   events (positive limit validation added); no pagination UI exists yet.
5. **Session ordering**: review sessions process due cards ordered by `dueAt ASC, id ASC`; there is
   no shuffle, interleaving across decks, or configurable daily limit.
6. **Release build not verified**: only the debug APK was built; release signing/minification is
   out of scope.
7. **Remote CI unverified**: GitHub Actions has not run; local Termux builds require the
   documented flags and are slow (minutes per task) on the low-memory ARM64 device.
8. **Remaining placeholder packages**: `core/utils`, `feature/documents`, `feature/quiz`,
   `feature/statistics`, and `feature/settings` remain intentionally unimplemented.

## 9. Recommended next phase

**Phase 3 — Documents & PDF Import/Reading**:

1. Add offline document storage, import, and reading views on top of the existing Room/migration
   and Compose foundation without changing flashcard/review contracts or existing data.
2. Add any needed entities with an exported schema, explicit migration, and migration tests; keep
   no-destructive-fallback policy.
3. Use scoped storage / Storage Access Framework where possible; avoid unnecessary network
   permissions and heavy dependencies to preserve low-memory/offline compatibility.
4. Execute the instrumented test suite on a device/emulator (locally or via a CI connected-test
   step) and establish the first green GitHub Actions run after commit/push.

## 10. Paths and repository state

- **Debug APK**: `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
- **This report (in repo)**: `<repo-root>/docs/PHASE_2_REPORT.md`
- **Independent report copy**: `<downloads-dir>/RecallKit_Phase_2_Report.md`
- **Branch / commits**: `main`; 0 commits; nothing staged, committed, or pushed. All project files
  remain untracked/reset-free; no user data or project files were deleted.
