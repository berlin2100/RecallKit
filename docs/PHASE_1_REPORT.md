# RecallKit — Phase 1 Report: Persistence Foundation & Flashcards

**Phase:** 1 — Persistence Foundation & Flashcards
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 19 December 2026

## 1. Executive summary

Phase 1 delivered the first complete, offline-capable vertical slice of RecallKit on top of the
Phase 0 foundation:

- **Local persistence**: Room 2.8.5 database (`RecallKitDatabase`, version 1) with `DeckEntity`,
  `FlashcardEntity`, Flow-based DAOs, a foreign-key `ON DELETE CASCADE`, exported schema, and an
  explicit migration policy with no destructive fallback.
- **Domain and data layers**: `Deck`, `Flashcard`, and `DeckSummary` models; repository interfaces;
  all eight required use cases plus `GetDeckUseCase` and `GetFlashcardUseCase`; entity mappers;
  Room-backed repository implementations with centralized error handling.
- **Manual dependency injection**: `AppContainer` owned by `RecallKitApplication`; no DI framework.
- **Navigation**: Navigation Compose 2.10.2 with stable routes for Dashboard, Deck List, Deck
  Details, Flashcard Editor, and Flashcard Study, including defensive argument parsing.
- **UI**: Material 3 screens for Dashboard, Deck List, Deck Details, Flashcard Editor, and
  Flashcard Study with light/dark themes, loading/empty/error states, dialogs for create/edit/delete,
  inline validation, 48 dp primary touch targets, and six new vector icons.
- **State management**: one ViewModel per screen, `StateFlow` + immutable UI state, lifecycle-aware
  collection, and coroutine/Flow-based retry handling. Composables never access the database.
- **Tests**: **78 JVM unit tests pass** (0 failures, 0 errors, 0 skipped), including the retained
  Phase 0 `AppIdentityTest`. **11 instrumented Room tests** were added and **compile-verified only**;
  they were not executed because no device/emulator or working `adb` is available locally and the CI
  workflow has no connected-test step.
- **Build**: `assembleDebug` succeeds and produces a signed debug APK of **13,920,316 bytes**
  (versionName `0.2.0`).
- **Lint**: Final `:app:lintDebug` result after removing unused resources: **0 issues**
  (`No issues found.`), `BUILD SUCCESSFUL in 11m 31s`.
- **Repository / CI**: Nothing was committed, staged, or pushed. `.github/workflows/android-ci.yml`
  is unchanged and has **not been executed on GitHub**; remote CI remains unverified.

## 2. Scope and constraints respected

- Native Android only; single `app` module; no web/PWA, Flutter, React Native, Docker, or backend.
- No internet, AI, cloud sync, analytics, or network permission was added. The application manifest
  declares no `<uses-permission>` entries; the merged manifest contains only the AndroidX-generated
  signature-level self-permission `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
- No future-phase feature (documents, spaced review, quizzes, statistics, settings) was implemented.
- Phase 0 configuration, Gradle wrapper, and the CI workflow were preserved; `AppIdentityTest` was
  not modified.
- No existing project data was deleted; the six placeholder `.gitkeep` files in directories that now
  contain real sources were removed, and placeholders remain for future packages.
- No commit, push, or staging was performed.

## 3. Dependency and toolchain versions

All versions are declared in `gradle/libs.versions.toml` (except Gradle, the JDK, and the Android
SDK). Versions were checked against published artifacts on 18 December 2026.

| Component | Version | Notes |
|---|---|---|
| Gradle | 9.9.4 | Unchanged from Phase 0; wrapper checksum pinned |
| Android Gradle Plugin | 9.5.3 | Unchanged; AGP 9 built-in Kotlin |
| Kotlin + Compose compiler plugin | 2.5.0 | Unchanged |
| KSP | 2.3.16 | Added; supports AGP 9 built-in Kotlin |
| Compose BOM | 2026.12.00 | Unchanged; resolves Compose UI 1.13.1, Material 3 1.5.0 |
| AndroidX Core KTX | 1.20.0 | Unchanged |
| AndroidX Lifecycle | 2.11.1 | `lifecycle-runtime-ktx`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose` |
| AndroidX Activity Compose | 1.13.0 | Unchanged |
| Navigation Compose | 2.10.2 | Added; stable route patterns and `NavHost` |
| Room | 2.8.5 | Added: `room-runtime` + `room-compiler` via KSP; `room-ktx` intentionally omitted |
| JUnit | 4.13.2 | Unchanged |
| Coroutines Test | 1.11.0 | Added; `kotlinx-coroutines-test` |
| AndroidX Test | core-ktx 1.7.0, ext:junit 1.3.0, runner 1.7.0 | Added for instrumented Room tests |
| JDK | 17 | Local OpenJDK 17 / CI Temurin 17 |
| compileSdk / targetSdk / minSdk | 37.1 / 37 / 26 | Unchanged |
| Build-Tools / SDK Platform | 37.0.0 / `platforms;android-37.1` | Unchanged |

Compatibility evidence:

- **Room 2.8.5** is the latest stable release; AAR metadata declares `minCompileSdk=34` and
  `minAGP=8.1.1`, satisfied by compileSdk 37.1 and AGP 9.5.3. `room-ktx` is an empty marker artifact
  in this version; Flow and `suspend` DAO support live in `room-runtime`, so it was not added.
- **KSP 2.3.16** is the latest stable and supports AGP 9 built-in Kotlin. Room code generation and
  schema export succeeded through `kspDebugKotlin` in every local build.
- **Navigation Compose 2.10.2** and **Lifecycle 2.11.1** declare `minCompileSdk=37` and
  `minAGP=9.1.0`, satisfied by this project's compileSdk 37.1 and AGP 9.5.3.
- **AndroidX Test `ext:junit` 1.3.0** is used (latest stable); `1.4.0-alpha*` was not used.
- Application `versionName` was raised from `0.1.0` to `0.2.0`; `versionCode` remains `1`.
  `testInstrumentationRunner` is `androidx.test.runner.AndroidJUnitRunner`.

## 4. Database architecture

### Configuration

- `RecallKitDatabase` (`core/database/RecallKitDatabase.kt`): `@Database(entities = [DeckEntity,
  FlashcardEntity], version = 1, exportSchema = true)`, database name `recallkit.db`.
- Schema exported by KSP to
  `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/1.json`.
- `MIGRATIONS` is an explicit empty `Array<Migration>` until version 2.
- `RecallKitDatabase.create(context)` applies `addMigrations(*MIGRATIONS)` and does **not** call
  `fallbackToDestructiveMigration()`; a future missing migration fails rather than deleting data.
- No type converters are needed; all columns are primitives, `String`, or `Long`.

### Schema

| Table | Columns | Keys, constraints, indices |
|---|---|---|
| `decks` | `id`, `title`, `description`, `createdAt`, `updatedAt` | PK `id` auto-generated; index on `updatedAt` |
| `flashcards` | `id`, `deckId`, `question`, `answer`, `createdAt`, `updatedAt` | PK `id` auto-generated; index on `deckId`; FK `deckId → decks.id` `ON DELETE CASCADE` |

### DAOs

- **`DeckDao`**: `observeDecks()` (`updatedAt DESC, id ASC`), `observeDecksWithCardCount()`
  (`LEFT JOIN` + `COUNT` + `GROUP BY`, same ordering), `observeDeck(deckId)`, `getDeck(deckId)`,
  `insert`, `update`, `deleteById`.
- **`FlashcardDao`**: `observeFlashcards(deckId)` (`createdAt ASC, id ASC`), `observeFlashcard(id)`,
  `getFlashcard(id)`, `deckExists(deckId)`, `insert`, `update`, `deleteById`.
- Inserts use `OnConflictStrategy.ABORT`; updates return affected row counts so repositories detect
  concurrently deleted rows. Observation uses `Flow`; writes are `suspend` functions.
- Room is the single source of truth: all repository reads are Room Flows and all writes go through
  Room on a background dispatcher managed by Room's coroutine integration.

## 5. Domain and data layers

### Domain (`domain/`)

- Models: `Deck(id, title, description, createdAt, updatedAt)`,
  `DeckSummary(deck, cardCount)`, `Flashcard(id, deckId, question, answer, createdAt, updatedAt)`.
- Repository interfaces: `DeckRepository`, `FlashcardRepository`.
- Exceptions: `ValidationError` enum (`BLANK_DECK_TITLE`, `BLANK_QUESTION`, `BLANK_ANSWER`,
  `INVALID_DECK_ID`, `INVALID_FLASHCARD_ID`), `ValidationException`, `NotFoundException`, and
  `DataAccessException`. The domain has no Android framework or Room dependencies.
- Use cases (all requested Phase 1 use cases plus two detail getters):
  - Deck: `CreateDeckUseCase`, `UpdateDeckUseCase`, `DeleteDeckUseCase`, `GetDecksUseCase`,
    `GetDeckUseCase`.
  - Flashcard: `CreateFlashcardUseCase`, `UpdateFlashcardUseCase`, `DeleteFlashcardUseCase`,
    `GetFlashcardsUseCase`, `GetFlashcardUseCase`.
- Validation: inputs are trimmed; blank deck titles, questions, and answers and non-positive IDs
  raise `ValidationException` with the appropriate `ValidationError`. Getters reject non-positive
  IDs by returning `flowOf(null)` / `flowOf(emptyList())` instead of querying the database.

### Data (`data/`)

- `EntityMappers.kt` maps Room entities and `DeckWithCardCount` projections to domain models; Room
  types never leave the data/core boundary.
- `DeckRepositoryImpl` and `FlashcardRepositoryImpl` accept an injectable `timeProvider`
  (default `System::currentTimeMillis`). Creates set `createdAt = updatedAt = now`; updates preserve
  `createdAt` and refresh `updatedAt`.
- Updating a missing row throws `NotFoundException`; deletes are idempotent. Creating a flashcard
  checks `deckExists` and throws `NotFoundException` for a missing deck, backed by the database FK.
- `RepositorySupport.kt` translates unexpected SQLite/Room failures (including Flow failures) into
  `DataAccessException` while rethrowing cancellation and domain exceptions unchanged.

### Dependency injection

`di/AppContainer.kt` is a lightweight manual container created lazily by `RecallKitApplication`.
It lazily creates the Room database and repository implementations and exposes immutable use cases.
`MainActivity` retrieves the container and passes it to `RecallKitApp`; ViewModel factories live in
the composition root. No DI framework is used.

## 6. Navigation

Defined in `core/navigation/RecallKitRoutes.kt`, independent of feature code:

| Destination | Route |
|---|---|
| Dashboard | `dashboard` |
| Deck List | `decks` (optional `?openCreate={openCreate}`) |
| Deck Details | `deck/{deckId}` |
| Flashcard Editor | `deck/{deckId}/card` (optional `?flashcardId={flashcardId}`) |
| Flashcard Study | `deck/{deckId}/study` |

Builders reject non-positive IDs with `IllegalArgumentException`. Arguments are parsed defensively
with `parsePositiveId` and strict boolean parsing; unparseable IDs become `-1L` and screens render a
safe "not found" state instead of crashing. The `NavHost` and screen wiring live in
`core/ui/RecallKitApp.kt`.

## 7. UI, state, and implemented flows

### Screens and behavior

| Screen | Implemented behavior |
|---|---|
| **Dashboard** | Study overview with total deck/card counts, quick actions (browse decks, new deck), up to three recent decks; loading, empty, and error/retry states |
| **Deck List** | Observable decks with card counts; create/edit deck dialogs; delete confirmation; empty state; validation and operation-error feedback |
| **Deck Details** | Deck title/description/card count; Study action; card list; add/edit/delete card; edit/delete deck; missing-deck state; empty card list state |
| **Flashcard Editor** | Question and answer fields; inline validation for blank fields; save/cancel; edit and create modes; missing deck/card states; save-in-progress and error handling |
| **Flashcard Study** | Question display, reveal/hide answer, previous/next card navigation, progress indicator, completion state, graceful empty-deck and missing-deck states |

### State management

- Each screen owns a `ViewModel` exposing an immutable `StateFlow<UiState>` created with
  `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)`.
- Screens collect state with `collectAsStateWithLifecycle()`.
- Retryable streams use a retry trigger with `flatMapLatest`; failures map to explicit error states
  while preserving `CancellationException`.
- `ViewModel`s depend only on domain use cases, never DAOs or repositories.
- Validation messages are mapped from the domain enum to string resources in
  `core/ui/ValidationErrorMessages.kt`; shared `LoadingState`, `EmptyState`, and `ErrorState`
  composables live in `core/ui/components/StateViews.kt`.

### Accessibility and theming

- Material 3 light/dark schemes with dynamic color on Android 12+ (existing Phase 0 theme).
- Primary actions use at least 48 dp touch targets; icon-only actions have content descriptions and
  localized plurals where applicable.
- Responsive layouts with scrollable content, empty/loading/error states, and confirmation dialogs
  for destructive actions.

## 8. Files created and modified

Because the repository has no commits, Git reports all files as untracked. Relative to Phase 0, this
phase added/updated the following.

### Created — production code

- **Schema**: `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/1.json`
- **Room** (`app/src/main/java/com/berlin2100/recallkit/core/database/`): `DeckEntity.kt`,
  `DeckDao.kt`, `DeckWithCardCount.kt`, `FlashcardEntity.kt`, `FlashcardDao.kt`,
  `RecallKitDatabase.kt`
- **Navigation** (`.../core/navigation/RecallKitRoutes.kt`)
- **Shared UI** (`.../core/ui/`): `ValidationErrorMessages.kt`, `components/StateViews.kt`
- **Data** (`.../data/`): `mapper/EntityMappers.kt`, `repository/DeckRepositoryImpl.kt`,
  `repository/FlashcardRepositoryImpl.kt`, `repository/RepositorySupport.kt`
- **DI** (`.../di/AppContainer.kt`)
- **Domain exceptions** (`.../domain/exception/DomainExceptions.kt`)
- **Domain models** (`.../domain/model/`): `Deck.kt`, `Flashcard.kt`
- **Domain repositories** (`.../domain/repository/`): `DeckRepository.kt`, `FlashcardRepository.kt`
- **Use cases** (`.../domain/usecase/`): `CreateDeckUseCase.kt`, `UpdateDeckUseCase.kt`,
  `DeleteDeckUseCase.kt`, `GetDecksUseCase.kt`, `GetDeckUseCase.kt`, `CreateFlashcardUseCase.kt`,
  `UpdateFlashcardUseCase.kt`, `DeleteFlashcardUseCase.kt`, `GetFlashcardsUseCase.kt`,
  `GetFlashcardUseCase.kt`
- **Dashboard** (`.../feature/dashboard/`): `DashboardScreen.kt`, `DashboardViewModel.kt`
- **Flashcards** (`.../feature/flashcards/`): `DeckListScreen.kt`, `DeckListViewModel.kt`,
  `DeckDetailsScreen.kt`, `DeckDetailsViewModel.kt`, `FlashcardEditorScreen.kt`,
  `FlashcardEditorViewModel.kt`, `FlashcardStudyScreen.kt`, `FlashcardStudyViewModel.kt`,
  `components/FlashcardDialogs.kt`
- **Resources**: six vector icons (`ic_add.xml`, `ic_arrow_back.xml`, `ic_delete.xml`,
  `ic_edit.xml`, `ic_more_vert.xml`, `ic_play_arrow.xml`)

### Created — tests

- **JVM (`app/src/test/java/com/berlin2100/recallkit/`)**: `core/navigation/RecallKitRoutesTest.kt`,
  `data/DeckRepositoryImplTest.kt`, `data/FlashcardRepositoryImplTest.kt`,
  `domain/DeckUseCasesTest.kt`, `domain/FlashcardUseCasesTest.kt`,
  `feature/dashboard/DashboardViewModelTest.kt`,
  `feature/flashcards/DeckDetailsViewModelTest.kt`,
  `feature/flashcards/DeckListViewModelTest.kt`,
  `feature/flashcards/FlashcardEditorViewModelTest.kt`,
  `feature/flashcards/FlashcardStudyViewModelTest.kt`, `testing/FakeDaos.kt`, `testing/Fakes.kt`
- **Instrumented (`app/src/androidTest/java/com/berlin2100/recallkit/`)**:
  `core/database/RecallKitDatabaseTest.kt`, `data/repository/RepositoryRoomIntegrationTest.kt`
- **Docs**: `docs/PHASE_1_REPORT.md` (this report)

### Modified

- `build.gradle.kts` (KSP plugin declaration, `apply false`)
- `app/build.gradle.kts` (KSP plugin, schema args, navigation/lifecycle/Room/test dependencies,
  `versionName 0.2.0`, instrumentation runner)
- `gradle/libs.versions.toml` (KSP, Room, Navigation, Lifecycle, coroutines-test, AndroidX Test)
- `app/src/main/AndroidManifest.xml` (`RecallKitApplication`, updated comment)
- `app/src/main/res/values/strings.xml` (Phase 1 strings/plurals; unused strings removed)
- `app/src/main/java/com/berlin2100/recallkit/MainActivity.kt` (container wiring)
- `app/src/main/java/com/berlin2100/recallkit/RecallKitApplication.kt` (manual container)
- `app/src/main/java/com/berlin2100/recallkit/core/ui/RecallKitApp.kt` (NavHost/composition root)
- `README.md`, `docs/ARCHITECTURE.md`, `docs/DEVELOPMENT_SETUP.md`
- Removed `.gitkeep` from now-populated skeleton directories (`core/database`, `core/navigation`,
  `data`, `domain`, `feature/dashboard`, `feature/flashcards`)

### Unchanged

- `.github/workflows/android-ci.yml`, `gradle/wrapper/*`, `gradlew`, `gradlew.bat`, `settings.gradle.kts`,
  `gradle.properties`, `.gitignore`, `.editorconfig`, `app/src/test/.../AppIdentityTest.kt`,
  Phase 0 launcher resources and theme token files.

## 9. Verification results

All commands were run locally on the Termux/ARM64 device with the local-only flags documented in
`docs/DEVELOPMENT_SETUP.md`:

```bash
./gradlew <tasks> --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain
```

### Gradle configuration and compilation

- Configuration succeeded; AGP 9.5.3, Kotlin 2.5.0, KSP 2.3.16, Room 2.8.5 code generation, and
  schema export all completed without Kotlin compiler warnings.
- `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin`, and resource processing succeeded.
- Robolectric/Android-bundled SQLite was not added; instrumented tests use real Room under
  `androidTest`.

### JVM unit tests (executed locally)

Command: `./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin …`
Result: **BUILD SUCCESSFUL in 3m 55s**, no compiler warnings.
The JVM suite was re-run on the final source state after lint/unused-resource cleanup:
`./gradlew :app:testDebugUnitTest …` → **BUILD SUCCESSFUL in 2m 20s**, same **78/0/0/0** totals,
no compiler warnings.

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `AppIdentityTest` (Phase 0, retained) | 2 | 0 | 0 | 0 |
| `RecallKitRoutesTest` | 5 | 0 | 0 | 0 |
| `DeckRepositoryImplTest` | 10 | 0 | 0 | 0 |
| `FlashcardRepositoryImplTest` | 10 | 0 | 0 | 0 |
| `DeckUseCasesTest` | 8 | 0 | 0 | 0 |
| `FlashcardUseCasesTest` | 8 | 0 | 0 | 0 |
| `DashboardViewModelTest` | 2 | 0 | 0 | 0 |
| `DeckDetailsViewModelTest` | 9 | 0 | 0 | 0 |
| `DeckListViewModelTest` | 8 | 0 | 0 | 0 |
| `FlashcardEditorViewModelTest` | 10 | 0 | 0 | 0 |
| `FlashcardStudyViewModelTest` | 6 | 0 | 0 | 0 |
| **Total** | **78** | **0** | **0** | **0** |

Coverage areas: deck/flashcard CRUD logic, trimming and validation failures, invalid IDs, missing
rows, deck-card relationships (cascade expectations), repository error mapping with fake DAOs,
time-stamp preservation, route building/parsing, and ViewModel state transitions (loading, success,
empty, missing, error, retry, validation, save/delete flows). XML results are in
`app/build/test-results/testDebugUnitTest/`.

### Instrumented Room tests (compiled only — not executed)

Two test classes with 11 tests were added:

- `RecallKitDatabaseTest` (6 tests): explicit version 1 with no pending migrations, deck/card CRUD
  persistence, foreign-key rejection of orphan cards, cascade delete from deck to cards,
  card-count projection and ordering, flashcard creation ordering.
- `RepositoryRoomIntegrationTest` (5 tests): full deck/card lifecycle through use cases and real
  Room, cascade delete, missing-parent errors, and persistence across a database reopen.

They were compiled successfully via `:app:compileDebugAndroidTestKotlin`. They were **not executed**:
this environment has no emulator/working `adb`, and `.github/workflows/android-ci.yml` does not run
`connectedDebugAndroidTest`. Execute them on a device/emulator with
`./gradlew connectedDebugAndroidTest` once such a target is available.

### Android lint

Command: `./gradlew :app:lintDebug …`
Result: **BUILD SUCCESSFUL in 11m 31s**, **0 issues** (`No issues found.`; SARIF results: 0).
Report: `app/build/reports/lint-results-debug.html` (and `.txt`, `.xml`, `.sarif`).
A previous run reported one `UnusedResources` warning for `R.string.edit`; the unused string was
removed and lint was re-run for the final state.

### Debug APK build (executed locally)

Command: `./gradlew :app:assembleDebug …`
Result: **BUILD SUCCESSFUL in 15m 17s** (39 actionable tasks: 28 executed, 11 up-to-date), no
compiler warnings. The only packaging note was that `libandroidx.graphics.path.so` could not be
stripped and was packaged as-is (normal for debug builds).

APK verification:

| Property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **13,920,316 bytes** |
| SHA-256 | `746f6e9b1b44324c6ffa7ccac25d1627545c3d2bda1f64754267ec915913c52e` |
| Package | `com.berlin2100.recallkit` |
| versionCode / versionName | `1` / `0.2.0` |
| minSdk / targetSdk / compileSdk | `26` / `37` / `37` |
| Label / launchable activity | `RecallKit` / `com.berlin2100.recallkit.MainActivity` |
| Signing | Debug certificate; APK Signature Scheme v2 verified; 2048-bit RSA |

APK metadata was inspected with `aapt2 dump badging` and `apksigner verify --verbose --print-certs`.
The Termux `aapt2` override emits noisy `No package ID 7f found for resource ID ...` lines locally;
these are harmless artifacts of the local non-Google `aapt2` and are not expected in CI.

### Remote CI status

`.github/workflows/android-ci.yml` is unchanged from Phase 0 (lint, JVM unit tests, debug APK,
artifact upload; no instrumented tests). It has **not run remotely** because the repository has no
commits and has not been pushed. No GitHub Actions success is claimed. Local verification is the
only executed verification for Phase 1; the first push/trigger will be the authoritative CI result.

## 10. Known limitations

1. **Instrumented tests not executed**: the 11 Room tests are compile-verified only. No device,
   emulator, or working `adb` is available locally, and CI has no connected-test step. Room SQLite
   behavior (FK enforcement, cascade, reopening) is therefore asserted by tests that await execution.
2. **Remote CI unverified**: GitHub Actions has not run; local Termux builds use non-committed
   workarounds (`aapt2` override, in-process Kotlin, reduced heap).
3. **No migration tests yet**: schema version 1 has no migrations by design; the first real migration
   will be introduced in Phase 2 and must add migration tests and a version 2 schema JSON.
4. **No automated UI/instrumented Compose tests**: screen behavior is covered indirectly through
   ViewModel unit tests and successful compilation; the app was not manually run on a device/emulator
   in this environment.
5. **Study mode is basic**: sequential question → reveal answer → previous/next navigation with
   progress and completion. There is no spaced repetition, grading, shuffle, bookmarks, or persisted
   study position (planned for Phase 2).
6. **No release build verification**: only the debug APK was built; release signing and minification
   are out of scope.
7. **Local build performance**: builds on the low-RAM ARM64 device are slow (minutes per task) and
   require local flags; GitHub-hosted runners are the intended authoritative build environment.
8. **Remaining placeholder packages**: `core/utils`, `feature/documents`, `feature/review`,
   `feature/quiz`, `feature/statistics`, and `feature/settings` are intentionally not implemented.

## 11. Recommended next phase

**Phase 2 — Study Sessions and Spaced Review**:

1. Add persisted review-session/review-event entities and per-card scheduling metadata, bump the
   database to version 2, export the new schema, and register an explicit `Migration` with tests.
2. Add a review-queue use case and extend the study screen with grading/rating and due-card logic
   while keeping the existing deck/card repository contracts stable.
3. Execute the instrumented suite on a device/emulator (locally or by adding a CI step) and establish
   the first green GitHub Actions run after the repository is committed and pushed.

## 12. Paths and repository state

- **Debug APK**: `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
- **This report (in repo)**: `<repo-root>/docs/PHASE_1_REPORT.md`
- **Independent report copy**: `<downloads-dir>/RecallKit_Phase_1_Report.md`
- **Branch / commits**: `main`; 0 commits; nothing staged, committed, or pushed.
