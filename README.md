# RecallKit

RecallKit is a native Android study and recall app built with Kotlin and Jetpack Compose. It is
designed as a lightweight, offline-first foundation for flashcards, documents, spaced review,
quizzes, and study statistics.

**Current status: Phases 1–7 stable baseline (Phase 8 Question Generator removed) plus the
Phase 9 startup animation.** The app combines the Phase 1 deck/flashcard vertical slice, the
Phase 2 offline SM-2 spaced-repetition system, Phase 3 offline PDF import and native reading,
Phase 4 multiple-choice quizzes and
learning statistics, Phase 5 persisted English/Persian language and System/Light/Dark theme
settings plus offline `.rkbak` backup/restore, Phase 6 offline library search plus deck and
flashcard organization, and Phase 7 stability fixes. The Phase 8 Question Generator feature
(dashboard shortcut, screen/route, PDF text extraction for question generation, chapter
detection, automatic question generation/editing, saved question-set UI, and its
`QuestionBankDatabase` code/schema export) has been removed. The existing `RecallKitDatabase`
remains schema version **4** with unchanged migrations, backup format, permissions (zero), and
prior features. If a device still has a `recallkit_questions.db` file from Phase 8, it is left
untouched on disk and is no longer created or opened; no destructive migration was introduced.
The app is presented through the shared violet/blue/teal design system with Light/Dark themes and
Persian RTL + English LTR support.

- **Application ID:** `com.berlin2100.recallkit`
- **Version:** `0.8.0` (versionCode `6`)
- **Platform:** Native Android only
- **Minimum SDK:** 26 (Android 8.0)
- **Target SDK:** 37 (Android 17)
- **Compile SDK:** 37.1 (API 37, minor API level 1)
- **Database:** Room 2.8.5 — `RecallKitDatabase` schema version **4** (`recallkit.db`);
  exported schemas `1.json`–`4.json`
- **Settings storage:** DataStore Preferences 1.3.0 (`recallkit_settings`)

## Implemented in Phase 9 (startup animation)

- **One-time Compose startup overlay** — new `core/ui/startup/` package adds a short, polished
  startup sequence above the existing `NavHost` without adding a destination or changing
  navigation. The existing launcher icon foreground (`ic_launcher_foreground`) is shown on its
  existing `ic_launcher_background` tile with a subtle violet/blue brand halo; the app name comes
  from `R.string.app_name`. No new visual identity, drawable, or string was introduced.
- **900 ms timeline** — the logo fades in and scales from `0.82` to `1.0` during `0–420 ms`; the
  **RecallKit** title fades in and moves upward by `16 dp` during `140–540 ms`; the overlay then
  fades out during `680–900 ms`, revealing the dashboard that was already composed underneath.
  The overlay consumes touches only during this short transition, and the animation starts
  immediately with no artificial waiting beyond the 900 ms total.
- **Navigation and configuration safety** — `StartupAnimationHost` lives once at the root of
  `RecallKitApp`, above `NavHost`, so ordinary in-app navigation never remounts it or replays the
  animation. A `rememberSaveable` consumed flag is marked when the overlay starts; after a
  configuration change the already-composed dashboard is shown directly rather than restarting
  the sequence, and once finished it never reappears in that activity session.
- **Localization and theme support** — the overlay is centered and layout-direction-aware inside
  the existing `LocalizedRecallKitTheme`, so English LTR and Persian RTL both work, and Light/Dark
  colors use the existing `RecallTheme` gradient and background tokens. The launcher icon tile
  keeps the existing icon colors in both themes.
- **Tests and verification** — adds 11 JVM tests in 2 new classes:
  `StartupAnimationStateTest` (6: first-launch visibility, preserving visibility while playing,
  finish dismissal, configuration-change skip, recreation after completion, repeated finish) and
  `StartupAnimationSpecTest` (5: 800–1000 ms budget, logo fade/scale, delayed upward title motion,
  smooth overlay fade, and no extra hold at completion). No dependency, permission, database,
  schema, backup, or existing screen behavior changed; minSdk 26 remains supported. The startup
  animation has **not yet been verified on a physical device**.

## Phase 8 removal (Question Generator)

The entire Phase 8 Question Generator feature was removed without altering Phases 1–7. Removed
production code, tests, fixtures, routes, dependency-injection wiring, translations, and the
separate `QuestionBankDatabase` schema export include the Question Generator dashboard shortcut,
screen/route/ViewModel/dialogs, `PdfTextExtractor`, `ChapterDetector`, `QuestionGenerator`,
question models/use cases/repository/DAO/entities/converters, and saved question-set data
access. PDF import and native `PdfRenderer` reading from Phase 3 remain intact; Phase 4 quiz
generation from flashcard decks remains intact. `RecallKitDatabase` version 4, its exported
`1.json`–`4.json` schemas, migrations, and `.rkbak` backup format are unchanged. Existing
device files named `recallkit_questions.db` are preserved on disk; the app only stops creating
or opening that database, with no destructive migration and no app-data clearing. Full details
are in [docs/PHASE_8_REMOVAL_REPORT.md](docs/PHASE_8_REMOVAL_REPORT.md).

## Implemented in Phase 7 (preserved)

- **Reported crashes** — tapping **Documents** and tapping **Settings** in v0.6.0 crashed
  immediately. Both destinations call `rememberLauncherForActivityResult` unconditionally at the
  top of composition; the crash happened during composition before any screen state, loading,
  data, ViewModel, Room, DataStore, backup/restore, or PDF code ran.
- **Shared root cause** — `LocalizedRecallKitTheme` replaced `LocalContext` with
  `baseContext.createConfigurationContext(configuration)`. That context is a detached
  `ContextImpl`, not a `ContextWrapper` around `MainActivity`, so Compose's
  `LocalActivityResultRegistryOwner.current` fallback could not find an
  `ActivityResultRegistryOwner` in the `LocalContext` wrapper chain. It returned `null`, and
  `rememberLauncherForActivityResult` threw
  `IllegalStateException: No ActivityResultRegistryOwner was provided via LocalActivityResultRegistryOwner`.
  Documents uses `ActivityResultContracts.OpenDocument()`; Settings creates
  `CreateDocument("application/octet-stream")` and `OpenDocument()` launchers. Both independently
  reached the same faulty shared theme code.
- **Fix** — `LocalizedRecallKitTheme` resolves the nearest `ActivityResultRegistryOwner` from the
  original `baseContext` wrapper chain before overriding `LocalContext`, then explicitly provides
  it via `LocalActivityResultRegistryOwner` around the existing `RecallKitTheme`. The localized
  context, configuration, resources, layout direction, and theme behavior are unchanged, and no
  screen UI or architecture was altered.
- **Regression tests** — 4 new JVM unit tests in `LocalizedRecallKitThemeTest` verify owner lookup
  when the context itself is the owner, through wrapped base-context chains, absent owners, and
  null/missing chains. 1 new compile-verified instrumentation test in
  `LocalizedRecallKitThemeInstrumentedTest` composes `rememberLauncherForActivityResult` inside
  `LocalizedRecallKitTheme` using a test `ComponentActivity` (instrumented tests remain
  compile-only locally because no device/emulator/adb is available).
- **Shared-code audit** — Documents and Settings are the only screens that use
  `rememberLauncherForActivityResult`; Quiz Center and all other screens do not perform the
  affected owner lookup. All prior UI, Phase 1–6 features, Room schema version 4, migrations
  `1.json`–`4.json`, resource parity, permissions, and dependencies remain unchanged.
- **Verification** — **499 JVM tests passed** across 44 classes; **56 instrumented tests in 9
  classes compiled only**; `:app:lintDebug` **0 errors, 1 pre-existing warning**; debug APK built
  as `0.7.0` / versionCode `5`. On-device confirmation is still pending because no device/adb is
  available.

## Implemented in Phase 6 (preserved)

- **Offline library search** — new read-only `SearchDao` queries search deck titles and flashcard
  questions/answers through Room/SQLite `LIKE … ESCAPE '\'`. Queries are trimmed and `%`, `_`, and
  `\` are escaped so they match literally; SQLite `LIKE` gives ASCII case-insensitive English
  matching while Persian text matches literally as a substring. No schema change, migration, or
  extra index was added because leading-wildcard substring search cannot use a B-tree index.
- **Global and in-deck scope** — the Search screen is reachable from the Dashboard, Deck List, and
  Deck Details top bars (`route search`, optional `deckId` argument). Without a deck scope it
  returns matching decks and matching flashcards across the library; with a deck scope it returns
  only matching cards in that deck (deck title matches are not returned). Blank queries and invalid
  scope ids resolve to empty results without a database query. Invalid/missing `deckId` falls back
  to global search.
- **Search UI** — debounced input (`300 ms`), reactive Room results, loading/idle/empty/error
  states with retry, grouped Deck and Flashcard sections, result-count label, deck title, question,
  answer preview, match-type pills (Question / Answer / Question & answer), highlighted matching
  substrings, and navigation to deck details (deck match) or the flashcard editor (card match).
- **Deck sorting** — the deck list can be sorted by alphabetical title, creation date, card count,
  or recently updated, in ascending or descending order. The existing default (recently updated,
  descending) is preserved. Sorting is pure Kotlin in `DeckOrganizer` and never mutates stored
  decks.
- **Flashcard filters and sorting** — inside a deck, cards can be filtered by all, due
  (`dueAt <= now`), upcoming (`dueAt > now`), or no review history (no `review_events`), and sorted
  by creation order, question alphabetically, or next review date, ascending or descending.
  Filtering/sorting is read-only and preserves schedules and review history; the hero shows the
  total card count while the list heading shows the filtered count. A filtered-empty state offers
  a one-tap **Show all cards** reset.
- **Database** — `FlashcardDao.observeDeckCards` adds a read-only `LEFT JOIN` on
  `card_review_state` plus `EXISTS(review_events)` projection; `SearchDao` is exposed via
  `RecallKitDatabase.searchDao()`. Room schema stays **version 4**; `1.json`–`4.json`, all
  migrations, and the no-destructive-fallback builder are unchanged.
- **Domain/data/DI** — new `domain/organization/Organizers.kt` (`DeckOrganizer`, `CardOrganizer`),
  `domain/model/Organization.kt`, `SearchRepository`/`SearchRepositoryImpl`, `SearchUseCase`,
  `GetDeckCardsUseCase`, `SearchTextMatcher`, and read-only `FlashcardRepository.observeDeckCards`.
  `AppContainer` wires the new repository and use cases; no new dependency or permission was
  added.
- **Localization and accessibility** — matching English/Persian strings and plurals, RTL/LTR
  layout using existing components, content descriptions on new icon actions/results, Light/Dark
  compatibility, and reuse of the existing Material 3 design system without redesigning existing
  screens.
- **Tests** — Phase 6 adds 57 JVM tests (495 total across 43 classes) covering partial/empty/
  English/Persian/global/in-deck search, LIKE escaping, match-field classification, reactive
  results, error wrapping, use cases, organizers (all deck/card sorts and review filters),
  highlight ranges, repository metadata mapping, and Search/Deck List/Deck Details ViewModel
  states. One new instrumented class with 7 tests (55 instrumented tests total) covers real Room
  search/organization queries; instrumented tests are compiled only (no device/emulator/adb).
- **Preserved scope** — all Phase 0–5 features, prior reports, schemas, migrations, and APK
  artifacts are unchanged. Features that are deliberately not added remain unchanged: PDF text
  extraction/search/OCR is still out of scope.

## Implemented in Phase 5 (preserved)

- **Settings screen** — reachable from the dashboard top-bar settings action (`route settings`)
  and built with the existing Material 3 components and design system. It offers an
  English/Persian language selector (English LTR, Persian RTL), a System/Light/Dark theme
  selector, the app version (`BuildConfig.VERSION_NAME`, `0.5.0`), and the Backup/Restore
  actions. Controls are guarded while loading or during any backup/restore operation.
- **Persisted preferences** — `DataStoreSettingsRepository` stores `language` (`en`/`fa`) and
  `theme` (`system`/`light`/`dark`) in a Preferences DataStore named `recallkit_settings`.
  Unknown stored codes fall back safely; read `IOException`s emit an empty snapshot; the first-run
  default language follows the device locale (`fa` → Persian, otherwise English). `MainActivity`
  observes settings and `LocalizedRecallKitTheme` applies the selected locale, layout direction,
  and theme across the entire Compose tree and resource lookups. No permission or account is
  required. `bundle { language { enableSplit = false } }` keeps runtime language switching safe
  in App Bundles.
- **Offline backup export (SAF)** — `CreateDocument` lets the user choose a destination
  `.rkbak` file; no storage permission is requested. Export reads all seven Room tables (`decks`,
  `flashcards`, `card_review_state`, `review_events`, `documents`, `quiz_attempts`,
  `quiz_attempt_questions`), DataStore settings, and every managed PDF binary. Each PDF is
  validated before export (containment-checked `storedFileName`, existence/readability, declared
  size, actual SHA-256 equal to stored hash, and `%PDF-` signature) and then streamed.
- **Versioned `.rkbak` format** — pure-Kotlin binary container: `RKBK` magic, big-endian
  container version `1`, payload length, 32-byte SHA-256 of the payload, then the payload. The
  payload starts with database schema version `4`, metadata (creation timestamp, app version),
  settings, all seven tables (with record counts), and PDF records (safe relative file name,
  SHA-256, size, raw bytes). Limits: 1 GiB container/payload, 1,000,000 records per table, 1 MiB
  per string, 100 MiB per PDF, 16 KiB stream buffer. Every count/length is bounded while
  reading so malformed archives cannot cause unbounded allocation. Safe errors never expose
  internal paths or database details.
- **Offline restore with validation, explicit confirmation, staging, and rollback** — choosing a
  backup via `OpenDocument` only prepares a restore: the container/payload is streamed into a
  private generated staging directory (`filesDir/backup-staging/<uuid>`), the payload SHA-256
  is verified, container and payload trailing data are rejected, every string/count/size is
  bounded, and archive-level schema/format versions are checked. `BackupValidator` then checks
  metadata, ids/timestamps, referential integrity for flashcards, schedules, review events,
  documents, quiz attempts/questions, percentage arithmetic, per-attempt question counts, and
  PDF consistency (document ↔ PDF name/hash/size). PDF records are extracted only to generated
  `staged-NNNNNN.bin` names inside staging; traversal names are rejected and original names are
  never used as filesystem paths. A restore summary dialog shows the backup's app version and
  counts and requires explicit confirmation; cancelling deletes staging only. On confirmation
  the existing documents directory is moved aside, staged PDFs are copied with canonical
  containment checks, all rows are replaced in one Room `@Transaction`
  (`BackupDao.replaceAll`, foreign-key-safe delete order then parent-first inserts), and
  settings are replaced. Any failure (including cancellation or settings failure) restores the
  old database rows, old PDF directory, and old settings; original data is preserved and never
  silently deleted. The Room schema, `BackupDao` queries, and prior migrations are unchanged;
  no destructive migration fallback exists.
- **Tests** — Phase 5 adds 96 JVM tests (438 total across 38 classes) covering container/payload
  serialization, backup creation, metadata/version validation, hash and integrity checks,
  corrupted/truncated/trailing/missing-PDF archives, path traversal, restore preparation,
  staging/rollback/recovery, settings persistence and failures, settings/backup use cases, the
  settings ViewModel state machine, and the new route. Two instrumented Room tests were added
  for transactional `BackupDao.replaceAll` and rollback (48 instrumented tests total, compiled
  only; no device/emulator/adb).
- **Preserved scope** — Room schema remains version `4`; `1.json`–`4.json`, prior migrations,
  existing features, and prior reports/APKs are unchanged. The only dependency addition is
  `androidx.datastore:datastore-preferences:1.3.0`. The manifest still declares zero
  permissions and no storage/internet/cloud/AI access is used.

## Implemented in Phase 4 (preserved)

- **Quiz Center** — decks are listed with eligibility metadata (eligible questions, distinct
  answers, max question count). A quiz can be started only when the deck has at least one usable
  question and four distinct normalized answers; otherwise generation is disabled with a clear
  explanation. The question count defaults to 5 and is clamped to the deck's eligible range.
- **Quiz generation** — multiple-choice questions are generated only from the selected deck's
  flashcards (never from PDFs). Each question has one correct answer and three distinct
  distractors; duplicated or blank questions/answers are ignored, questions never repeat in an
  attempt, and both question order and option order are shuffled with an injectable `Random`.
- **Quiz session** — immediate correct/incorrect feedback with accessible text badges and option
  states, answer locking, progress indicator, final score/correct/incorrect counts/percentage, and
  restart. Completed attempts are saved transactionally at completion, with retry feedback if
  persistence fails; all interactions are guarded while saving.
- **Quiz History** — attempts are listed newest-first with deck name, completion date, score
  percentage, question count, and correct/incorrect counts. Each attempt opens a detail screen
  showing the summary and every stored question with all options, the selected answer, the correct
  answer, and a correctness badge.
- **Learning Statistics** — total decks, total flashcards, total review events, quiz attempts,
  correct/incorrect totals, overall quiz accuracy (`correct / (correct + incorrect)`, `0.0` with no
  answers), and a unified recent-activity list derived only from stored review events and completed
  quiz attempts. No streaks or invented metrics are shown.
- **Dashboard** — adds a Quiz Overview card with Quiz Center, Quiz History, and Statistics entries
  plus the latest attempt count and accuracy when attempts exist; the existing hero, metrics,
  progress, review overview, quick actions, and recent decks remain intact.
- **Room schema version 4** — new `quiz_attempts` and `quiz_attempt_questions` tables with
  foreign keys (`deckId`/`flashcardId` `ON DELETE SET NULL`, `attemptId` `ON DELETE CASCADE`),
  indices on `deckId`, `completedAt`, `attemptId`, `flashcardId`, and a unique
  `(attemptId, orderIndex)` index. Explicit `MIGRATION_3_4` preserves all existing decks,
  flashcards, review state/history, and documents; exported `4.json`; no destructive fallback.
- **Localization and theming** — complete English and Persian strings (`293` strings + `14`
  plurals in each locale after Phase 4.1 unused-resource cleanup), RTL/LTR support, Light/Dark
  compatibility, accessible content descriptions/state descriptions/live regions, and reuse of
  existing shared components.
- **Preserved scope** — no new dependencies, permissions, network access, backend, AI, or cloud.
  Prior phases, reports, and `1.json`/`2.json`/`3.json` are unchanged.

## Implemented in Phase 3 (preserved)

- **PDF import through the Storage Access Framework only** — `ActivityResultContracts.OpenDocument`
  with `application/pdf`; no broad storage permission, network permission, or new dependency was
  added (the manifest still requests zero permissions). The selected PDF is opened lazily and
  streamed in 16 KiB chunks into app-managed internal storage (`filesDir/documents`) rather than
  loaded into memory.
- **Import validation and failures** — accepts `application/pdf`, `application/x-pdf`, or a
  null/blank MIME type backed by the `%PDF-` signature; rejects known non-PDF MIME types. Rejects
  empty, unreadable, invalid-signature, and oversized files (maximum 100 MiB). Duplicate content
  is detected by SHA-256, stores no second copy, and reports the existing document.
- **Documents library** — Documents screen lists imported PDFs newest-first with title, size,
  localized import date, last reading position, and practical progress bar; loading, empty,
  error-with-retry, importing, success/duplicate/failure snackbar, and delete-confirmation states.
  Import and delete failures are reported safely; deleting a document removes its managed PDF via
  containment-checked relative names without touching unrelated files and then removes metadata.
- **PDF reader** — Android native `PdfRenderer` (`AndroidPdfDocumentRenderer`) wrapped behind
  `PdfDocumentRenderer`/`PdfDocumentSession` abstractions; no external PDF library. Vertical
  `LazyColumn` page scrolling plus previous/next controls, current/total page indicator and
  progress bar, lazy per-page rendering off the main thread, pinch zoom from 1× to 4× (single-finger
  vertical scrolling remains available at 1×), last-position restore, and persisted page count and
  reading position. Bitmaps are released when pages leave composition and the native session is
  closed in `ViewModel.onCleared()`. Missing files, deleted metadata, corrupt files, and
  password-protected PDFs produce safe error states instead of crashes.
- **Room schema version 3** — new `documents` table (`id`, `title`, `storedFileName`, `sha256`,
  `fileSizeBytes`, `pageCount`, `lastPageIndex`, `importedAt`, nullable `lastOpenedAt`) with unique
  indices on `sha256` and `storedFileName` and an index on `importedAt`. File binaries stay in
  internal storage, separate from database metadata. Explicit `MIGRATION_2_3` creates the table and
  indices without touching decks, flashcards, review state, or review history; exported
  `app/schemas/.../3.json`; no destructive fallback.
- **Architecture and DI** — `DocumentEntity`, `DocumentDao`, `DocumentRepository`,
  `DocumentRepositoryImpl`, `ManagedDocumentFileStore`, `ContentResolverImportSource`, domain
  `Document`/`DocumentImport` models, document use cases, `DocumentListViewModel`,
  `PdfReaderViewModel`, screens, and route wiring follow the existing Clean Architecture + MVVM
  manual DI pattern. New routes: `documents` and `documents/{documentId}/reader`; the dashboard adds
  only a Documents quick-action entry alongside existing content.
- **Localization and theming** — complete English and Persian strings (`198` strings + `8` plurals
  in each locale), RTL/LTR support, Light/Dark theme compatibility, accessible content descriptions,
  and reuse of the existing shared design-system components.
- **Explicit scope limits** — PDF text extraction, search, OCR, highlights, and annotations are
  **not** implemented. Documents are rendered as images only.

## Implemented in Phase 2 (preserved)

- **SM-2 scheduling engine** — pure-Kotlin `Sm2Scheduler` with injectable clock, initial ease
  factor `2.5`, minimum ease `1.3`, first success `1` day, second success `6` days, later
  `previousInterval × updatedEaseFactor`, rounded to the nearest day. Again resets repetitions and
  schedules `1` day later. Intervals are capped at 36,500 days and due timestamps saturate instead
  of overflowing. All inputs are validated.
- **Four ratings with fixed quality mapping** — Again → `0`, Hard → `3`, Good → `4`, Easy → `5`,
  with English and Persian labels from string resources.
- **Room schema version 2** — separate `card_review_state` and `review_events` tables with
  foreign keys to `flashcards` (`ON DELETE CASCADE`), indices on `dueAt`, `flashcardId`, and
  `reviewedAt`, epoch-millisecond timestamps, and an explicit `Migration(1, 2)` that preserves all
  existing decks and flashcards and gives every existing card a valid initial schedule. No
  destructive fallback is used.
- **Transactional review submission** — reading the schedule, applying SM-2, updating the schedule,
  and inserting the review event happen inside a Room transaction (`withTransaction`) so duplicate
  or partially saved reviews cannot be left behind.
- **Automatic new-card scheduling** — creating a flashcard inserts its initial review state in the
  same transaction. Editing a card's question/answer preserves its schedule and history; deleting
  a card or deck cascades to both.
- **Domain and data layers** — review domain models (`ReviewSchedule`, `ReviewEvent`,
  `ReviewRating`, `ReviewResult`, `ReviewQueueItem`, `ReviewSummary`, `ReviewHistoryItem`),
  `ReviewRepository`, `Sm2Scheduler`, and use cases `GetDueFlashcardsUseCase`,
  `GetReviewSummaryUseCase`, `SubmitReviewUseCase`, `GetReviewHistoryUseCase`,
  `GetNextReviewUseCase`. Storage failures are translated to the existing `DataAccessException`
  while cancellation and domain errors are preserved.
- **Dashboard review overview** — due and upcoming review counts, a clear **Start review** action
  when cards are due, a no-due empty state, and actions for the review queue and history.
- **Review queue** — due cards ordered by earliest due time (then card id), deck title and due
  date, due/upcoming counts, reactive updates after each review, and loading/empty/error states.
- **Review session** — question, reveal answer, four rating buttons after reveal, synchronous
  duplicate-submission guard, error feedback with retry, progress indicator, and a completion state
  when no due cards remain. Missing/deleted cards are skipped safely.
- **Review history** — newest-first list (capped at 200 events by default) showing the reviewed
  card, deck, localized rating, localized review date/time, and previous/next interval.
- **Navigation** — new stable routes `review`, `review/session`, and `review/history`; all Phase 1
  destinations are preserved.
- **Localization** — complete Persian (`values-fa`) and English (`values`) string resources; RTL
  and LTR are supported by the existing Compose/Material 3 layout and theme.
- **Manual dependency injection** — review repository, scheduler, transaction runner, and use cases
  are wired in `di/AppContainer`; no DI framework was added.
- **Tests** — 137 JVM unit tests passed at Phase 2 close; 20 instrumented Room/migration tests
  compile and require a device/emulator to execute (not run locally).

## UI/UX design enhancement (completed)

- **Design system** — complete Light/Dark Material 3 schemes based on a fixed violet/blue/teal
  palette, extended `RecallTheme.colors` tokens (screen/button/progress gradients, card border,
  tonal containers, rating grade colors), custom bold typography with `0.sp` letter spacing for
  correct Persian shaping, and rounded shapes (`8dp`–`28dp`).
- **Reusable components** — shared top app bar, brand mark, gradient/tonal/secondary buttons,
  gradient FAB and RTL-aware animated progress bar, icon badges, info pills, section headers,
  cards, metric cards, quick-action cards, and enhanced loading/error/empty states in
  `core/ui/components/`.
- **Redesigned screens** — dashboard (gradient hero, 2×2 metrics, learning progress card, review
  overview, quick actions, recent decks); deck list; deck details with gradient hero; flashcard
  editor; flashcard study with a 3D flip animation and distraction-free layout; review queue;
  review session with distinct Again/Hard/Good/Easy colors and a completion card; review history
  with rating badges and interval panels.
- **Localization and accessibility** — 158 matching entries in English and Persian (151 strings +
  7 plurals), no duplicates/unused resources, auto-mirrored back/chevron icons, start-edge-aware
  progress fill, decorative glyphs hidden from TalkBack, content descriptions and ≥48dp touch
  targets preserved, and contrast-checked colors (all checked text pairs ≥ 4.5:1).
- **Tests and verification** — added one JVM test for dashboard progress derivation (now 138 JVM
  tests passing), 0 lint issues, 20 instrumented tests compile-only, and a successful debug APK
  build (versionName `0.3.0`, versionCode `1`). No dependency, database schema, or version change.
  Screenshots are unavailable locally because no device/emulator/adb is present; see
  [docs/UI_UX_ENHANCEMENT_REPORT.md](docs/UI_UX_ENHANCEMENT_REPORT.md) for full evidence.

## Implemented in Phase 1 (preserved)

- Dashboard with deck/card totals, quick actions, and up to three recent decks.
- Deck list with card counts, create/edit/delete dialogs, and a first-run empty state.
- Deck details with description, card count, study action, card list, and card CRUD.
- Flashcard editor with question/answer inputs, inline validation, and save/cancel feedback.
- Basic study mode with answer reveal, previous/next navigation, and progress.
- Room persistence with Flow observation, foreign-key cascade delete, exported schemas, and no
  destructive migration fallback.
- Accessibility basics: Material 3 light/dark themes, dynamic color on Android 12+, content
  descriptions, localized strings, and minimum 48 dp primary touch targets.

## Tech stack

| Area | Choice |
|---|---|
| Language | Kotlin 2.5.0 (compiled by AGP built-in Kotlin support) |
| UI | Jetpack Compose + Material 3 |
| Architecture | Lightweight Clean Architecture + MVVM, single `app` module |
| Build system | Gradle 9.9.4 (Kotlin DSL) + Android Gradle Plugin 9.5.3 |
| Persistence | Room 2.8.5 with KSP 2.3.16; exported schemas in `app/schemas`; DataStore Preferences 1.3.0 for settings |
| Navigation | Navigation Compose 2.10.2 |
| Lifecycle | Lifecycle 2.11.1 (`runtime-ktx`, `runtime-compose`, `viewmodel-compose`) |
| Async | Kotlin coroutines + Flow (`StateFlow`) |
| Testing | JUnit 4.13.2, `kotlinx-coroutines-test` 1.11.0, AndroidX Test (instrumented sources) |
| CI/CD | GitHub Actions on GitHub-hosted `ubuntu-latest` |
| Local development | Termux on ARM64 Android (GitHub Actions recommended for authoritative builds) |

No dependency was added in Phase 8, Phase 7, Phase 6, Phase 4.1, Phase 4, Phase 3, Phase 2, or
the UI/UX enhancement pass. Phase 5 adds only `androidx.datastore:datastore-preferences:1.3.0` for
persisted settings. All other version catalog and toolchain versions are unchanged from Phase 1
(see the version matrix below). The app `versionName` was bumped to `0.4.0` in Phase 4, Phase 4.1
raised `versionCode` to `2`, Phase 5 bumped `versionName` to `0.5.0` and `versionCode` to `3`,
Phase 6 bumped `versionName` to `0.6.0` and `versionCode` to `4`, Phase 7 bumped `versionName`
to `0.7.0` and `versionCode` to `5`, and Phase 8 bumped `versionName` to `0.8.0` and `versionCode`
to `6`. The Phase 8 removal keeps `versionName 0.8.0` / `versionCode 6` unchanged and adds no
dependency or permission.

## Version matrix

All versions are declared in `gradle/libs.versions.toml`, except Gradle (wrapper) and the JDK.

| Component | Version | Notes |
|---|---|---|
| Gradle | 9.9.4 | Pinned in `gradle/wrapper/gradle-wrapper.properties` with SHA-256 verification |
| Android Gradle Plugin | 9.5.3 | Built-in Kotlin, new AGP 9 DSL |
| Kotlin + Compose compiler plugin | 2.5.0 | `org.jetbrains.kotlin.plugin.compose`; no `kotlin-android` plugin needed |
| KSP | 2.3.16 | Room annotation processing; supports AGP 9 built-in Kotlin |
| Compose BOM | 2026.12.00 | Resolves Compose UI 1.13.1 and Material 3 1.5.0 |
| AndroidX Core KTX | 1.20.0 | Requires compileSdk 37 and AGP 9.1.0+ |
| AndroidX Lifecycle | 2.11.1 | `lifecycle-runtime-ktx`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose` |
| AndroidX Activity Compose | 1.13.0 | Provides `enableEdgeToEdge()` |
| Navigation Compose | 2.10.2 | Stable route patterns and `NavHost` |
| Room | 2.8.5 | Runtime + compiler; `room-ktx` is intentionally not used |
| DataStore Preferences | 1.3.0 | Persisted language/theme settings (`recallkit_settings`) |
| JUnit | 4.13.2 | JVM unit tests |
| Coroutines Test | 1.11.0 | ViewModel and use case tests |
| AndroidX Test | core-ktx 1.7.0, ext:junit 1.3.0, runner 1.7.0 | Instrumented Room/migration tests (compile-only locally) |
| JDK | 17 | Temurin 17 in CI; Android Gradle Plugin 9.5 minimum and default |
| Android SDK Build-Tools | 37.0.0 | Platform: `platforms;android-37.1` |
| SDK Platform | 37.1 | Required by Compose UI 1.13.1 and Navigation/Lifecycle AAR metadata |

Compatibility summary:

- AGP 9.5 requires **Gradle 9.6.0 or newer** and **JDK 17**. CI uses Gradle 9.9.4 (latest stable).
- Compose BOM 2026.12.00 requires **compileSdk 37 with minor API level 1**.
- AGP 9 compiles Kotlin itself; the Compose compiler plugin aligns the Kotlin Gradle Plugin to
  2.5.0, and KSP 2.3.16 supports built-in Kotlin.
- Room 2.8.5 declares `minCompileSdk=34` and `minAndroidGradlePluginVersion=8.1.1`. Its Flow,
  `suspend` DAO, and `withTransaction` support live in `room-runtime`; `room-ktx` is an empty marker
  artifact in this version and remains omitted.
- Navigation Compose 2.10.2 and Lifecycle 2.11.1 declare `minCompileSdk=37` and
  `minAndroidGradlePluginVersion=9.1.0`, both satisfied by this project.
- AndroidX Test `ext:junit` 1.3.0 is the latest stable release used here; alpha releases are not
  used.

## SM-2 behavior

For a review at `reviewedAt = now` with previous state `(repetitions, intervalDays, easeFactor)`
and quality `q`:

```text
EF' = max(1.3, EF + (0.1 - (5 - q) × (0.08 + (5 - q) × 0.02)))
```

- `q < 3` (Again, `q = 0`): `repetitions = 0`, `intervalDays = 1`.
- `q ≥ 3` (Hard `3`, Good `4`, Easy `5`): `repetitions += 1`; first success `1` day, second success
  `6` days, later `round(previousIntervalDays × EF')` using round-half-up.
- `dueAt = reviewedAt + intervalDays × 86,400,000`; `lastReviewedAt` and `updatedAt` are set to
  `reviewedAt`.
- Initial state for a new or migrated card: `repetitions = 0`, `intervalDays = 0`,
  `easeFactor = 2.5`, `dueAt = createdAt` (immediately due), `lastReviewedAt = null`.
- Intervals are clamped to `1..36500` days; due timestamps saturate at `Long.MAX_VALUE`; non-finite
  ease/interval inputs are rejected or clamped deterministically.

## Project layout

```text
RecallKit/
├── .github/workflows/android-ci.yml     # Lint, unit tests, debug APK, artifact upload
├── LICENSE                              # MIT License
├── app/
│   ├── build.gradle.kts                 # App module configuration (AGP 9 DSL, KSP, dependencies)
│   ├── proguard-rules.pro
│   ├── schemas/                         # Exported Room schemas: RecallKitDatabase 1–4
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml      # Zero permissions; SAF import requires none
│       │   ├── java/com/berlin2100/recallkit/
│       │   │   ├── MainActivity.kt
│       │   │   ├── RecallKitApplication.kt
│       │   │   ├── core/
│       │   │   │   ├── database/        # Entities, DAOs, projections, migrations, database
│       │   │   │   ├── navigation/      # Stable routes and safe argument helpers
│       │   │   │   ├── pdf/             # PdfRenderer abstraction + Android implementation
│       │   │   │   ├── ui/              # NavHost/composition root, startup overlay, shared state views, theme
│       │   │   │   └── utils/           # SearchTextMatcher highlight utility
│       │   │   ├── data/
│       │   │   │   ├── backup/          # Backup/restore repository, codec, validator
│       │   │   │   ├── document/        # Managed PDF file store + SAF import source
│       │   │   │   ├── mapper/          # Entity ↔ domain mappers
│       │   │   │   ├── repository/      # Repository implementations and transaction runner
│       │   │   │   └── settings/        # DataStore Preferences settings repository
│       │   │   ├── di/                  # Manual AppContainer
│       │   │   ├── domain/
│       │   │   │   ├── exception/       # Validation, not-found, and data-access errors
│       │   │   │   ├── model/           # Deck, Flashcard, review, Document, quiz, statistics, settings, backup, organization/search models
│       │   │   │   ├── organization/    # Pure deck/card sorting and review-filter rules
│       │   │   │   ├── quiz/            # Quiz generator, rules, scoring
│       │   │   │   ├── repository/      # Repository interfaces
│       │   │   │   ├── sm2/             # Pure-Kotlin SM-2 scheduler
│       │   │   │   └── usecase/         # Deck, flashcard, review, document, quiz, statistics, settings, backup, search use cases
│       │   │   └── feature/
│       │   │       ├── dashboard/       # Dashboard screen + ViewModel (+ search/settings actions)
│       │   │       ├── flashcards/      # Deck list/details, editor, study, dialogs, organization controls
│       │   │       ├── search/          # Global/in-deck search screen + ViewModel
│       │   │       ├── review/          # Queue, session, history screens, rating tokens + ViewModels
│       │   │       ├── documents/       # Documents library screen, ViewModel, dialogs, formatting
│       │   │       ├── reader/          # PDF reader screen + ViewModel
│       │   │       ├── quiz/            # Quiz Center, session, history, attempt detail + ViewModels
│       │   │       ├── statistics/      # Learning statistics screen + ViewModel
│       │   │       └── settings/        # Settings (language, theme, version) + backup/restore UI
│       │   └── res/                     # values (English), values-fa (Persian), themes, icons
│       ├── test/java/com/berlin2100/recallkit/   # JVM unit tests (510 tests)
│       └── androidTest/java/com/berlin2100/recallkit/ # Room/migration/PDF/backup/search/theme tests (56 tests)
├── docs/
│   ├── ARCHITECTURE.md
│   ├── DEVELOPMENT_SETUP.md
│   ├── PHASE_0_REPORT.md
│   ├── PHASE_1_REPORT.md
│   ├── PHASE_2_REPORT.md
│   ├── PHASE_3_REPORT.md
│   ├── PHASE_4_REPORT.md
│   ├── PHASE_4_1_REPORT.md
│   ├── PHASE_5_REPORT.md
│   ├── PHASE_6_REPORT.md
│   ├── PHASE_7_REPORT.md
│   ├── PHASE_8_REMOVAL_REPORT.md
│   ├── PHASE_9_REPORT.md
│   ├── PHASE_10_1_GITHUB_AUDIT_REPORT.md
│   ├── PHASE_10_2_PUBLICATION_PREPARATION_REPORT.md
│   ├── PHASE_10_3_FINAL_PREPUBLICATION_REPORT.md
│   ├── PHASE_10_4_GIT_CONNECTION_AUDIT.md
│   ├── PHASE_10_5_GITHUB_ORIGIN_REPORT.md
│   ├── PHASE_10_6_INITIAL_COMMIT_READINESS_REPORT.md
│   ├── PHASE_10_7_FINAL_PRECOMMIT_CLEANUP_REPORT.md
│   └── UI_UX_ENHANCEMENT_REPORT.md
├── gradle/
│   ├── libs.versions.toml               # Version catalog
│   └── wrapper/                         # Gradle wrapper JAR and properties
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
├── .editorconfig
└── .gitignore
```

Implemented feature packages contain real sources; no placeholder `.gitkeep` files remain. Room
schema JSON files are kept with the source so every version change can be reviewed and covered by
migration tests.

## Getting started

Prerequisites: JDK 17 and an Android SDK with `platforms;android-37.1` and `build-tools;37.0.0`.
No system Gradle installation is needed — always use the wrapper.

```bash
# Point Gradle at your Android SDK (local.properties is untracked),
# or export ANDROID_HOME instead.
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# Static analysis, unit tests, and debug build
./gradlew lintDebug
./gradlew testDebugUnitTest
./gradlew assembleDebug

# Compile the instrumented tests without a device (execution needs an emulator/device)
./gradlew :app:compileDebugAndroidTestKotlin
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Termux/ARM64 notes, local verification flags, and troubleshooting are documented in
[docs/DEVELOPMENT_SETUP.md](docs/DEVELOPMENT_SETUP.md).

## Testing

- **JVM unit tests** (510) cover the SM-2 engine, Phase 1–3 repositories/ViewModels/use cases,
  route parsing, the retained Phase 0 `AppIdentityTest`, Phase 4 quiz/statistics behavior:
  quiz eligibility and generation rules (distractor uniqueness, correct-answer validity, no
  duplicate/repeated questions, deterministic seeded randomization, insufficient-content and
  validation errors), answer evaluation/scoring/percentage edge cases, quiz and statistics use
  cases, `QuizRepositoryImpl` (atomic save, rollback on failure, deleted-deck/card snapshots,
  history/detail ordering, storage-error translation), `StatisticsRepositoryImpl` (counts,
  accuracy, recent-activity ordering/limits, reactive updates, failures), Quiz Center/Session/
  History/Attempt Detail and Statistics ViewModels, dashboard quiz overview states, and all
  Phase 4 routes. Phase 5 adds 96 tests: `BackupPayloadCodecTest` (23), `BackupRepositoryImplTest`
  (24), `BackupValidatorTest` (12), `DataStoreSettingsRepositoryTest` (10),
  `SettingsAndBackupUseCasesTest` (7), and `SettingsViewModelTest` (20), plus settings route
  assertions in `RecallKitRoutesTest` (6). They cover serialization, container/payload
  validation, version compatibility, integrity hashes, corrupted/truncated/trailing/missing-PDF
  archives, path traversal, export/restore validation, staging cleanup, commit/rollback/recovery,
  settings persistence/fallback/errors, and the settings state machine. Phase 6 adds 57 tests:
  `OrganizationSortersTest` (8), `SearchTextMatcherTest` (6), `SearchRepositoryImplTest` (15),
  `SearchOrganizationUseCasesTest` (6), `SearchViewModelTest` (13), `DeckDetailsViewModelTest` (4
  new), `DeckListViewModelTest` (3 new), `RecallKitRoutesTest` (search route assertions),
  `FlashcardRepositoryImplTest` (2 new). They cover partial/empty/English/Persian/global/in-deck
  search, LIKE escaping, match-field classification, reactive results, error wrapping, organizers
  (all deck/card sorts, review filters, tie-breaking, Persian), highlight ranges, repository
  metadata mapping, use-case guards, and ViewModel states (idle/loading/empty/error/retry/debounce/
  scoped/fallback/reactivity). Phase 7 adds 4 tests in `LocalizedRecallKitThemeTest` covering
  `ActivityResultRegistryOwner` resolution from the context itself, through wrapper chains, and
  absent/null/missing chains. Phase 9 adds 11 startup-animation tests: `StartupAnimationStateTest`
  (6) verifies first-launch visibility, finishing dismissal, configuration-change skipping, and
  recreation after completion; `StartupAnimationSpecTest` (5) verifies the 900 ms total budget,
  logo fade/scale, delayed upward title motion, overlay fade-out, and no extra waiting. An
  in-memory fake `DataStore<Preferences>` is used in JVM tests because DataStore core is
  Android-bound; production uses the real Preferences DataStore.
- **Instrumented tests** (56) under `app/src/androidTest` exercise real Room in-memory and on-disk
  databases, schema version 4, migrations 1 → 2, 2 → 3 and 3 → 4 (including the full 1 → 4 chain),
  document CRUD/unique constraints, review flows, quiz attempt/question persistence, foreign keys,
  unique `(attemptId, orderIndex)`, cascade/set-null deletion semantics, transactional rollback,
  statistics aggregation, Android `PdfRenderer` behavior, Phase 5 `BackupDao.replaceAll`
  replacement/rollback (2 tests in `BackupDaoIntegrationTest`), and Phase 6
  `SearchOrganizationRoomIntegrationTest` (7 tests: global/in-deck/Persian search, LIKE literal
  wildcard matching, empty/invalid scope, search use case integration, observeDeckCards metadata
  projection), and Phase 7 `LocalizedRecallKitThemeInstrumentedTest` (1 test: composing
  `rememberLauncherForActivityResult` inside `LocalizedRecallKitTheme`). They require an Android
  device or emulator and are **not executed** by the current local Termux setup (no adb/device) or
  CI; they are compiled only.
- Latest local verification (after Phase 9 startup animation): **510 JVM tests passed** (0
  failures/errors/skipped, 46 classes); **56 instrumented tests compiled** only (no
  device/emulator/adb, none executed); `:app:lintDebug` completed with **0 errors, 0 hints, and
  1 pre-existing `activity-compose` dependency-version warning**; and `:app:assembleDebug`
  produced a signed debug APK (versionName `0.8.0`, versionCode `6`). The startup animation has
  **not yet been verified on a physical device**. See
  [docs/PHASE_9_REPORT.md](docs/PHASE_9_REPORT.md) for startup-animation implementation details,
  tests, build evidence, exact APK size/SHA-256, and limitations.

## Continuous integration

`.github/workflows/android-ci.yml` runs on pushes to `main`, on pull requests, and on manual
dispatch. The workflow:

1. Checks out the repository with least-privilege permissions (`contents: read`).
2. Sets up Temurin JDK 17.
3. Configures Gradle with dependency and wrapper caching (`gradle/actions/setup-gradle`).
4. Installs Android SDK packages `platforms;android-37.1` and `build-tools;37.0.0`.
5. Runs `./gradlew lintDebug`, `./gradlew testDebugUnitTest`, and `./gradlew assembleDebug`.
6. Uploads `app/build/outputs/apk/debug/app-debug.apk` as the `recallkit-debug-apk` artifact.

The workflow references no secrets and requests no write permissions (`contents: read`). All
actions are pinned to reviewed full commit SHAs with version comments, and checkout uses
`persist-credentials: false` (hardened in Phase 10.2). It has **not yet run on GitHub** because
nothing has been committed or pushed (see "Repository status" below). CI does not run
instrumented tests.

## Repository status

- The project is initialized as a local Git repository on branch `main`.
- No commit or push has been performed. All project files are untracked pending authorization.
- `local.properties`, `.gradle/`, and `build/` directories are ignored by `.gitignore`.

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — package responsibilities, dependency rules, data flow,
  database schema/migrations, SM-2 design, and navigation.
- [Development setup](docs/DEVELOPMENT_SETUP.md) — toolchain, SDK packages, Termux/CI notes,
  verification commands, troubleshooting.
- [Phase 0 report](docs/PHASE_0_REPORT.md) — foundation audit results and verification evidence.
- [Phase 1 report](docs/PHASE_1_REPORT.md) — persistence/flashcards implementation, test and build
  results, and known limitations.
- [Phase 2 report](docs/PHASE_2_REPORT.md) — spaced-repetition implementation, SM-2 behavior,
  migration/testing/build evidence, and known limitations.
- [Phase 3 report](docs/PHASE_3_REPORT.md) — documents and PDF import/reading implementation,
  schema 2 → 3 migration, import/reader behavior, testing/build evidence, and known limitations.
- [Phase 4 report](docs/PHASE_4_REPORT.md) — quiz center, quiz history, learning statistics,
  dashboard integration, schema 3 → 4 migration, testing/build evidence, and known limitations.
- [Phase 4.1 report](docs/PHASE_4_1_REPORT.md) — release-readiness update: versionCode 2, lint
  cleanup, Android 11 installation/manual testing checklist, and verification evidence.
- [Phase 5 report](docs/PHASE_5_REPORT.md) — settings persistence, offline SAF backup/restore
  format and validation/rollback, tests, lint, APK metadata, and limitations.
- [Phase 6 report](docs/PHASE_6_REPORT.md) — offline search, deck/card organization, tests, lint,
  APK metadata, Room-schema preservation, and limitations.
- [Phase 7 report](docs/PHASE_7_REPORT.md) — Documents/Settings crash investigation, shared
  `LocalizedRecallKitTheme` owner-lookup root cause and fix, regression tests, verification
  evidence, APK metadata, and device-verification limitations.
- [Phase 8 removal report](docs/PHASE_8_REMOVAL_REPORT.md) — complete removal of the Question
  Generator feature, preserved Phase 1–7 scope, database/data-safety decision, verification
  results, APK metadata, and limitations.
- [Phase 9 report](docs/PHASE_9_REPORT.md) — short one-time startup animation, navigation and
  configuration-change behavior, RTL/theme support, tests, build results, APK metadata, and
  limitations.
- [Phase 10.1 GitHub audit](docs/PHASE_10_1_GITHUB_AUDIT_REPORT.md) — pre-publication security,
  GitHub Actions, documentation, privacy, and release-asset audit findings.
- [Phase 10.2 publication preparation](docs/PHASE_10_2_PUBLICATION_PREPARATION_REPORT.md) —
  MIT license, `.gitignore` hardening, pinned GitHub Actions, documentation cleanup, and
  verification results.
- [Phase 10.3 final pre-publication verification](docs/PHASE_10_3_FINAL_PREPUBLICATION_REPORT.md) —
  read-only GitHub visibility, Git, publication-file, and identity checks with limitations.
- [Phase 10.4 Git connection audit](docs/PHASE_10_4_GIT_CONNECTION_AUDIT.md) — local Git,
  `.gitignore`, publication-set, and origin connection audit.
- [Phase 10.5 GitHub origin report](docs/PHASE_10_5_GITHUB_ORIGIN_REPORT.md) — authorized
  addition and verification of the `origin` remote.
- [Phase 10.6 initial commit readiness](docs/PHASE_10_6_INITIAL_COMMIT_READINESS_REPORT.md) —
  publication-set audit, security checks, and `.env.example` ignore issue.
- [Phase 10.7 final pre-commit cleanup](docs/PHASE_10_7_FINAL_PRECOMMIT_CLEANUP_REPORT.md) —
  `.env.example` ignore fix, README updates, and removal of empty `.gitkeep` placeholders.
- [UI/UX enhancement report](docs/UI_UX_ENHANCEMENT_REPORT.md) — design system tokens and
  components, redesigned screens, RTL/LTR and Light/Dark evidence, contrast checks, verification
  results, and limitations.

## License

RecallKit is licensed under the [MIT License](LICENSE).

## Publication status

Publication preparation is still in progress; no commit has been created or pushed and no public
release has been published. RecallKit remains on the Phase 1–7 stable baseline with the short
Phase 9 one-time startup animation added. Phases 1–7 remain preserved: offline flashcards/decks,
SM-2 spaced repetition and review history, native PDF import/reading, quiz center and history
based only on deck flashcards, learning statistics, English/Persian settings and themes, `.rkbak`
backup/restore, search, and organization. `RecallKitDatabase` remains schema version 4 with
unchanged migrations and backup format; any existing `recallkit_questions.db` file on a device is
left untouched and is no longer created or opened. Instrumented tests and real-device
UI/PDF/Room/animation behavior remain unexecuted locally because no device/emulator/adb is
available. OCR, PDF text search, highlighting, annotations, cloud sync, and release signing
remain out of scope.
