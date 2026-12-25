# RecallKit — Phase 3 Report: Documents & PDF Import/Reading

**Phase:** 3 — Documents & PDF Import/Reading
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 19 December 2026

## 1. Executive summary

Phase 3 adds offline, permission-free PDF import and reading on top of the existing Phase 1
flashcard and Phase 2 spaced-repetition foundation, without removing or breaking any earlier
functionality, user data, tests, or reports:

- **SAF-only PDF import**: `ActivityResultContracts.OpenDocument` (`application/pdf`) with no
  storage, network, or other permission declared. Streams the selected URI in a 16 KiB buffer into
  app-managed internal storage (`filesDir/documents`), validates MIME type, `%PDF-` signature,
  non-empty content, readability, and a 100 MiB maximum, detects duplicate content by SHA-256, and
  returns localized success/duplicate/failure outcomes.
- **Documents library**: a Documents screen reachable from a single new Dashboard quick action,
  listing imported PDFs newest-first with title, formatted size, localized import date, reading
  position, and progress bar. Includes loading, empty, error-with-retry, importing, snackbar
  notices, and delete-confirmation states.
- **Native PDF reader**: `PdfRenderer`-backed `AndroidPdfDocumentRenderer` behind a testable
  `PdfDocumentRenderer`/`PdfDocumentSession` abstraction; lazy vertical page list with bitmap
  rendering off the main thread, previous/next controls, current/total page indicator, progress
  bar, pinch zoom (1×–4×), last-position restore, persisted page count and reading progress, and
  safe missing/corrupt/password-protected error states. Bitmaps are released on disposal and the
  native session is closed in `ViewModel.onCleared()`.
- **Room schema version 3**: new `documents` table with unique indices on `sha256` and
  `storedFileName` and an index on `importedAt`; exported `3.json`; explicit `MIGRATION_2_3` that
  leaves decks, flashcards, review state, and review history untouched; no destructive fallback.
  PDF binaries live in internal storage, separate from database metadata.
- **Architecture and localization**: documents follow the existing Clean Architecture + MVVM +
  manual DI pattern; full English/Persian strings (198 strings + 8 plurals in each locale),
  RTL/LTR, and Light/Dark theme compatibility. No new dependency or toolchain version changed.
- **Verification**: **236 JVM unit tests passed** (0 failed, 0 errors, 0 skipped); **41
  instrumented tests compiled only** (no adb/device/emulator available); Android lint completed
  with **0 errors, 4 warnings, 1 hint**; debug APK built and verified (`versionName 0.3.0`,
  `versionCode 1`, 14,679,627 bytes, SHA-256
  `b5fb5ccc81c091f22038b8d2b2e4a057b06438da179c3e936268d52698b679c6`).

No staging, commit, or push was performed, and no Phase 4 work was started. PDF text extraction,
search, OCR, highlights, and annotations are **not** implemented.

## 2. Scope and preservation of earlier work

- **Preserved**: Phase 0 foundation, Phase 1 deck/flashcard CRUD and study screens, Phase 2 SM-2
  scheduling, review queue/session/history, theme and design system, Phase 0/1/2 and UI/UX
  enhancement reports (`docs/PHASE_0_REPORT.md`, `PHASE_1_REPORT.md`, `PHASE_2_REPORT.md`,
  `UI_UX_ENHANCEMENT_REPORT.md`), exported `1.json` and `2.json`, and all existing decks, cards,
  schedules, and review history.
- **Stable contracts**: Phase 1/2 repository interfaces and use cases were not overloaded or
  changed for documents; document functionality is exposed through new `DocumentRepository` and
  document use cases. Existing routes remain valid; only `documents` and
  `documents/{documentId}/reader` were added.
- **No destructive fallback**: `RecallKitDatabase.create` registers
  `MIGRATIONS = RecallKitMigrations.ALL` (`MIGRATION_1_2`, `MIGRATION_2_3`) and deliberately does
  not call `fallbackToDestructiveMigration()`.
- **No new permissions or dependencies**: `AndroidManifest.xml` still declares zero permissions.
  No library, plugin, or toolchain version changed; `versionName` remains `0.3.0` and
  `versionCode` remains `1`.
- **No redesign of prior screens**: the only Dashboard change is the new **Documents** quick-action
  entry (and equalizing heights of the three quick-action cards in the same row); existing cards,
  review flows, flashcard flows, colors, typography, and navigation behavior are preserved.
- **Data safety**: deletion removes only the resolved managed PDF inside `filesDir/documents`
  after containment checks, then removes its metadata; unrelated files are never touched.

## 3. Implemented features and behavior

### 3.1 PDF import through the Storage Access Framework

- `DocumentListScreen` launches `ActivityResultContracts.OpenDocument()` with
  `arrayOf("application/pdf")`; no storage permission is requested or required.
- `ContentResolverImportSource` builds a `DocumentImportSource(displayName, mimeType,
  openInputStream)` from the returned `Uri`. Display name and MIME type are queried defensively;
  `openInputStream(uri)` is invoked lazily during the streamed copy, not eagerly in the UI layer.
- **MIME validation**: accepts `application/pdf`, `application/x-pdf`, or a null/blank MIME type
  backed by a valid `%PDF-` signature. Other MIME types are rejected with
  `DocumentImportError.UNSUPPORTED_TYPE`.
- **Signature and content validation**: the managed store requires the first five bytes to be
  `%PDF-`; empty files return `EMPTY_FILE`, invalid headers return `INVALID_PDF`, files over
  `MAX_DOCUMENT_SIZE_BYTES` (100 MiB) return `FILE_TOO_LARGE`, stream-open/read failures return
  `UNREADABLE`, and filesystem write failures return `STORAGE_FAILURE`.
- **Streaming copy**: bytes are copied through a 16 KiB buffer while computing SHA-256 and the
  byte count, so an imported file is never loaded into memory as a whole. Data is written to a
  hidden `.import-<uuid>.tmp` file in the managed directory and renamed to
  `document-<uuid>.pdf` only after all validation succeeds; temporary files are cleaned up on
  failure.
- **Duplicate detection**: after storing and hashing, the repository looks up the SHA-256 through
  `DocumentDao.getDocumentBySha256`; if an existing document matches, the newly stored copy is
  deleted and `DocumentImportResult.Duplicate(existing)` is returned without inserting metadata.
- **Title derivation**: the display name is stripped of a trailing `.pdf` (case-insensitive),
  trimmed, capped at 120 characters, and falls back to `"Untitled PDF"` when blank.
- **Cleanup and error mapping**: if metadata insertion fails, the newly stored PDF is deleted and
  the failure is translated to `DataAccessException`; `DocumentImportError` maps to localized
  strings in both English and Persian.

### 3.2 Managed document file store (`data/document/DocumentFileStore.kt`)

`ManagedDocumentFileStore(rootDirectory, maxBytes)` encapsulates all filesystem operations and is
independent of Room:

- **Managed root**: `filesDir/documents` (resolved canonically; created on demand).
- **`store(openStream)`**: validates signature/size, computes SHA-256 while streaming, writes to a
  hidden temp file, and atomically renames it to `document-<uuid>.pdf`. Returns
  `DocumentStoreResult.Stored(storedFileName, sha256, sizeBytes)` or
  `Rejected(DocumentStoreRejection)`.
- **`resolve(storedFileName)`**: rejects blank names, `.`/`..`, path separators, and traversal
  attempts; verifies the canonical file's parent equals the managed root and that the canonical
  name matches. Returns `null` for unsafe or escaping names.
- **`delete(storedFileName)`**: returns `false` for unsafe names or non-file collisions; deletes a
  managed regular file; returns `true` when the file is already absent (idempotent cleanup).
  Deletion is scoped to the single resolved file; unrelated files cannot be removed.

### 3.3 Domain, repository, use cases, and dependency injection

- **Models** (`domain/model`):
  - `Document(id, title, storedFileName, fileSizeBytes, pageCount, lastPageIndex, importedAt,
    lastOpenedAt)` with derived helpers for reading state, one-based current page, and progress.
  - `DocumentImportSource`, `DocumentImportResult` (`Success`, `Duplicate`, `Failure`),
    `DocumentImportError`, and `MAX_DOCUMENT_SIZE_BYTES = 100 MiB`.
- **Repository interface**: `DocumentRepository` with `observeDocuments()`,
  `observeDocument(documentId)`, `getDocument(documentId)`, `importDocument(source)`,
  `deleteDocument(documentId)`, `updateReadingProgress(documentId, pageIndex)`,
  `updatePageCount(documentId, pageCount)`, and `getDocumentFile(documentId)`.
- **Use cases** (`domain/usecase`): `GetDocumentsUseCase`, `GetDocumentUseCase`,
  `GetDocumentFileUseCase`, `ImportDocumentUseCase`, `DeleteDocumentUseCase`,
  `UpdateReadingProgressUseCase`, `UpdatePageCountUseCase`. Validation errors
  `INVALID_DOCUMENT_ID`, `INVALID_PAGE_INDEX`, and `INVALID_PAGE_COUNT` were added with localized
  messages.
- **`DocumentRepositoryImpl`**: runs file checks and PDF storage on the injected I/O dispatcher;
  deletes the stored file on metadata failures; resolves the managed file and verifies it exists,
  is a regular file, and is readable before returning it to the reader; clamps reading progress to
  the stored page count when known; maps missing rows to `NotFoundException` and storage failures
  to `DataAccessException` while preserving `CancellationException`.
- **DI**: `AppContainer` lazily constructs `DocumentRepositoryImpl` with
  `ManagedDocumentFileStore`, exposes the renderer (`AndroidPdfDocumentRenderer`) and all document
  use cases to `RecallKitApp`.

### 3.4 Documents library UI

- **Documents screen** (`feature/documents/DocumentListScreen.kt`) with
  `DocumentListViewModel`, delete-confirmation dialog (`DocumentDialogs.kt`), and formatting
  helpers (`DocumentFormatting.kt`):
  - Lists documents newest-first with title, localized size (`B`/`KB`/`MB`), localized import
    date, last reading position pill, and progress bar; tapping opens the PDF reader.
  - Empty state with an explicit **Import PDF** action; loading state; error state with retry.
  - Importing state (progress card/disabled action) with a synchronous re-entry guard in the
    ViewModel so repeated taps cannot start overlapping imports.
  - Snackbar notices for success (title), duplicate (existing title), and localized failure
    reasons (unsupported type, invalid/corrupt, empty, too large, unreadable, storage failure).
  - Per-document delete action with an explicit confirmation dialog; deleting removes metadata and
    the managed PDF and reports failures safely.
- **ViewModel design**: combines a retryable `flatMapLatest` document stream
  (`SharingStarted.WhileSubscribed(5_000)`) with a screen-state flow for import/notice/deletion
  state; no repository or DAO access from composables.

### 3.5 PDF reader and renderer

- **Renderer abstraction** (`core/pdf/PdfDocumentRenderer.kt`): `PdfDocumentRenderer.open(file)`,
  `PdfDocumentSession` (`pageCount`, `renderPage(pageIndex, targetWidthPx)`, `close()`), and
  `PdfPageImage` with an idempotent `release()` callback.
- **Android implementation** (`core/pdf/AndroidPdfDocumentRenderer.kt`): opens a read-only
  `ParcelFileDescriptor`, wraps the platform `android.graphics.pdf.PdfRenderer`, clamps requested
  widths to `240..1440` px and heights to `4096` px, renders `ARGB_8888` bitmaps filled white, and
  recycles bitmaps on release/failure. `close()` is idempotent and releases the native renderer and
  file descriptor safely.
- **Reader ViewModel** (`feature/reader/PdfReaderViewModel.kt`):
  - Loads document metadata, resolves the file, opens the renderer session, and persists the
    discovered page count and position off the main thread.
  - Restores the saved page index, clamps it to the valid page range, and persists progress when
    page changes.
  - Exposes `onPreviousPage`, `onNextPage`, `onPageVisible`, `onRetry`, and `renderPage` (rendering
    off the main thread with cancellation-safe cleanup of page images).
  - Distinct safe error states: `DOCUMENT_NOT_FOUND`, `FILE_NOT_FOUND`, `INVALID_PDF` (corrupt,
    unsupported, or password-protected), and `LOAD_FAILED`.
  - `onCleared()` cancels jobs and closes the native session, making later renders fail safely.
- **Reader screen** (`feature/reader/PdfReaderScreen.kt`): top bar with document title, loading
  state, lazy vertical `LazyColumn` of pages rendered on demand with per-page loading/error/retry
  states, pinch zoom from 1× to 4× using Compose gesture utilities, previous/next controls with
  localized content descriptions, current/total page indicator and progress bar, and error states
  with retry/back. Page bitmaps are released when pages leave composition or the screen is
  disposed. At 1× zoom, single-finger vertical scrolling is left to the `LazyColumn`; pan is
  consumed only while zoomed in.

### 3.6 Navigation, design, and localization

- Routes added in `RecallKitRoutes`: `documents` (`documents()`) and
  `documents/{documentId}/reader` (`documentReader(documentId)`); `documentReader` validates
  positive ids and the reader parses the argument defensively, showing a not-found state for
  invalid ids.
- `RecallKitApp` wires both destinations via manual `viewModelFactory`; the Dashboard adds one
  Documents quick-action card styled with existing design tokens/components and
  `RecallGlyphs.DOCUMENT`.
- **Localization**: English in `res/values/strings.xml` and Persian in
  `res/values-fa/strings.xml`. Both files have identical key sets: **198 strings + 8 plurals
  (206 entries each)**, no duplicates, and no missing translations. Persian strings include
  corrected typography (`خوانندهٔ PDF`, `صفحه‌ای ندارد`). RTL mirroring applies to back/chevron
  icons; size/date formatting uses the device locale.
- **Design system reuse**: cards, buttons, state views, progress indicators, snackbars, dialogs,
  colors, and typography reuse existing shared components; no new theme, no redesign of prior
  screens.

## 4. Database architecture and migration

### 4.1 Configuration

- `RecallKitDatabase` (`core/database/RecallKitDatabase.kt`): entities `DeckEntity`,
  `FlashcardEntity`, `CardReviewStateEntity`, `ReviewEventEntity`, `DocumentEntity`;
  `version = 3`; `exportSchema = true`; database name `recallkit.db`.
- Exported schemas:
  - `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/1.json` — unchanged
    (`identityHash 6d60d23c9809ce85c4e2f02ff7118466`).
  - `.../2.json` — unchanged (`identityHash 36438d8139f6c3ed9ec4f5438b652947`).
  - `.../3.json` — generated by KSP (`identityHash e52f69dc6eb6cc1a351e6f703b1d49e4`).
- `MIGRATIONS = RecallKitMigrations.ALL` = `arrayOf(MIGRATION_1_2, MIGRATION_2_3)`.
- No type converters; all columns are primitives, `String`, or `Long`.
- PDF binaries are stored in `filesDir/documents`; Room stores only metadata and relative managed
  file names.

### 4.2 Schema version 3 additions

| Table | Columns | Keys, constraints, indices |
|---|---|---|
| `decks` | unchanged | unchanged |
| `flashcards` | unchanged | unchanged |
| `card_review_state` | unchanged | unchanged |
| `review_events` | unchanged | unchanged |
| `documents` | `id`, `title`, `storedFileName`, `sha256`, `fileSizeBytes`, `pageCount`, `lastPageIndex`, `importedAt`, `lastOpenedAt` (nullable) | PK `id` auto-generated; unique indices `index_documents_sha256`, `index_documents_storedFileName`; index `index_documents_importedAt` |

`DocumentDao` exposes `observeDocuments()` (ordered `importedAt DESC, id ASC`),
`observeDocument`, `getDocument`, `getDocumentBySha256`, `insert` (`ABORT` on conflict),
`updatePageCount`, `updateReadingProgress`, and `deleteById`.

### 4.3 Explicit migration `2 → 3` (`core/database/RecallKitMigrations.kt`)

`MIGRATION_2_3` executes:

1. `CREATE TABLE IF NOT EXISTS documents (...)` matching the generated `3.json`.
2. `CREATE UNIQUE INDEX IF NOT EXISTS index_documents_sha256 ON documents (sha256)`.
3. `CREATE UNIQUE INDEX IF NOT EXISTS index_documents_storedFileName ON documents (storedFileName)`.
4. `CREATE INDEX IF NOT EXISTS index_documents_importedAt ON documents (importedAt)`.

No statement alters or deletes rows in `decks`, `flashcards`, `card_review_state`, or
`review_events`, so all decks, cards, schedules, and history survive unchanged. `RecallKitDatabase`
applies migrations via `addMigrations(*MIGRATIONS)` and does not use a destructive fallback.
Instrumented migration tests build real version 2 SQLite files from the exported schema, open them
with Room v3 plus production migrations, verify existing data and constraint checks, add documents,
and also verify the full 1 → 3 chain.

## 5. Files created and modified

Because the repository has no commits, Git reports all files as untracked. Relative to Phase 2,
this phase added/updated the following.

### Created — production code

- **Schema**: `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/3.json`
- **Room** (`.../core/database/`): `DocumentEntity.kt`, `DocumentDao.kt`
- **PDF core** (`.../core/pdf/`): `PdfDocumentRenderer.kt`, `AndroidPdfDocumentRenderer.kt`
- **Data** (`.../data/document/`): `DocumentFileStore.kt`, `ContentResolverImportSource.kt`
- **Repository** (`.../data/repository/`): `DocumentRepositoryImpl.kt`
- **Domain models** (`.../domain/model/`): `Document.kt`, `DocumentImport.kt`
- **Domain repository** (`.../domain/repository/`): `DocumentRepository.kt`
- **Domain use cases** (`.../domain/usecase/`): `GetDocumentsUseCase.kt`, `GetDocumentUseCase.kt`,
  `GetDocumentFileUseCase.kt`, `ImportDocumentUseCase.kt`, `DeleteDocumentUseCase.kt`,
  `UpdateReadingProgressUseCase.kt`, `UpdatePageCountUseCase.kt`
- **Documents feature** (`.../feature/documents/`): `DocumentListViewModel.kt`,
  `DocumentListScreen.kt`, `DocumentDialogs.kt`, `DocumentFormatting.kt`
- **Reader feature** (`.../feature/reader/`): `PdfReaderViewModel.kt`, `PdfReaderScreen.kt`
- **Resources**: `app/src/main/res/drawable/ic_pdf.xml`,
  `app/src/main/res/drawable/ic_chevron_left.xml`
- **Docs**: `docs/PHASE_3_REPORT.md` (this report)

### Modified — production code

- `core/database/RecallKitDatabase.kt` — added `DocumentEntity`, `DocumentDao`, version 3,
  migration registration
- `core/database/RecallKitMigrations.kt` — added `MIGRATION_2_3` and extended `ALL`
- `core/navigation/RecallKitRoutes.kt` — added `documents` and `documents/{documentId}/reader`
  routes and builders
- `core/ui/RecallKitApp.kt` — added Documents and PDF Reader destinations and wiring
- `core/ui/ValidationErrorMessages.kt` — localized messages for new validation errors
- `core/ui/components/DesignComponents.kt` — `RecallGlyphs.DOCUMENT`
- `data/mapper/EntityMappers.kt` — `DocumentEntity` ↔ `Document` mappings
- `di/AppContainer.kt` — document repository, renderer, and use cases
- `domain/exception/DomainExceptions.kt` — added document/page validation errors
- `feature/dashboard/DashboardScreen.kt` — Documents quick-action entry and equalized quick-action
  card row (no redesign)
- `res/values/strings.xml` and `res/values-fa/strings.xml` — English and Persian documents/reader
  strings
- `README.md`, `docs/ARCHITECTURE.md`, `docs/DEVELOPMENT_SETUP.md` — Phase 3 documentation

### Created — tests

- **JVM (`app/src/test/java/com/berlin2100/recallkit/`)**:
  - `data/document/DocumentFileStoreTest.kt`
  - `data/repository/DocumentRepositoryImplTest.kt`
  - `domain/DocumentUseCasesTest.kt`
  - `feature/documents/DocumentListViewModelTest.kt`
  - `feature/reader/PdfReaderViewModelTest.kt`
- **Instrumented (`app/src/androidTest/java/com/berlin2100/recallkit/`)**:
  - `core/pdf/AndroidPdfDocumentRendererTest.kt`
  - `data/document/DocumentRoomIntegrationTest.kt`

### Modified — tests and docs

- **JVM tests**: `core/navigation/RecallKitRoutesTest.kt` (document/reader routes),
  `testing/FakeDaos.kt` (`FakeDocumentDao`), `testing/Fakes.kt` (`FakeDocumentRepository`,
  `MainDispatcherRule`)
- **Instrumented tests**: `core/database/RecallKitDatabaseTest.kt` (version 3 expectations),
  `core/database/RecallKitMigrationTest.kt` (2 → 3 and 1 → 3 migration coverage)
- **Docs**: `README.md`, `docs/ARCHITECTURE.md`, `docs/DEVELOPMENT_SETUP.md`, this report

### Unchanged

- `gradle/libs.versions.toml`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`,
  `gradle/wrapper/*`, `gradlew`, `gradlew.bat`, `.gitignore`, `.editorconfig`,
  `.github/workflows/android-ci.yml`, `app/src/main/AndroidManifest.xml` (zero permissions),
  `app/src/main/res/values/themes.xml`, `values-night/themes.xml`, theme tokens,
  `app/schemas/.../1.json` and `2.json`, prior phase reports
  (`PHASE_0_REPORT.md`, `PHASE_1_REPORT.md`, `PHASE_2_REPORT.md`,
  `UI_UX_ENHANCEMENT_REPORT.md`), and existing launcher resources.

## 6. Dependency and toolchain versions

No dependency was added or upgraded in Phase 3. Versions remain those of Phases 1 and 2:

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

`app/build.gradle.kts` test dependencies remain only JUnit and `kotlinx-coroutines-test` in the
unit-test source set; no mocking library was added (reader tests use hand-written fakes).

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
  resource processing): **BUILD SUCCESSFUL in 9m 46s**.
- Generated `app/schemas/.../3.json` (`identityHash
  e52f69dc6eb6cc1a351e6f703b1d49e4`); `1.json` and `2.json` unchanged. The v3 SQL matching
  `MIGRATION_2_3` was verified against the exported schema.
- Kotlin compilation emitted non-fatal warnings about unused `runCatching` return values in
  `AndroidPdfDocumentRenderer.kt`, `DocumentListScreen.kt`, and `PdfReaderViewModel.kt`; no
  errors were reported.
- Local `aapt2` emits noisy `No package ID 7f found…` lines during resource processing; these are
  known harmless artifacts of the Termux `aapt2` override (also observed in prior phases).

### 7.2 JVM unit tests (executed locally)

Command: `./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin …`
Result: **BUILD SUCCESSFUL in 6m 18s** — **236 tests completed, 0 failed, 0 errors, 0 skipped**
(XML results in `app/build/test-results/testDebugUnitTest/`).

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `AppIdentityTest` (Phase 0, retained) | 2 | 0 | 0 | 0 |
| `RecallKitRoutesTest` (incl. document/reader routes) | 5 | 0 | 0 | 0 |
| `DeckRepositoryImplTest` | 10 | 0 | 0 | 0 |
| `FlashcardRepositoryImplTest` | 13 | 0 | 0 | 0 |
| `ReviewRepositoryImplTest` | 13 | 0 | 0 | 0 |
| `DocumentFileStoreTest` (new) | 13 | 0 | 0 | 0 |
| `DocumentRepositoryImplTest` (new) | 31 | 0 | 0 | 0 |
| `DeckUseCasesTest` | 8 | 0 | 0 | 0 |
| `DocumentUseCasesTest` (new) | 19 | 0 | 0 | 0 |
| `FlashcardUseCasesTest` | 8 | 0 | 0 | 0 |
| `ReviewUseCasesTest` | 8 | 0 | 0 | 0 |
| `Sm2SchedulerTest` | 15 | 0 | 0 | 0 |
| `DashboardViewModelTest` | 5 | 0 | 0 | 0 |
| `DocumentListViewModelTest` (new) | 12 | 0 | 0 | 0 |
| `DeckDetailsViewModelTest` | 9 | 0 | 0 | 0 |
| `DeckListViewModelTest` | 8 | 0 | 0 | 0 |
| `FlashcardEditorViewModelTest` | 10 | 0 | 0 | 0 |
| `FlashcardStudyViewModelTest` | 6 | 0 | 0 | 0 |
| `PdfReaderViewModelTest` (new) | 23 | 0 | 0 | 0 |
| `ReviewHistoryViewModelTest` | 4 | 0 | 0 | 0 |
| `ReviewQueueViewModelTest` | 5 | 0 | 0 | 0 |
| `ReviewSessionViewModelTest` | 9 | 0 | 0 | 0 |
| **Total** | **236** | **0** | **0** | **0** |

Phase 3 added **98 JVM tests** (13 + 31 + 19 + 12 + 23) across five new test classes.

Coverage highlights:

- **File store (`DocumentFileStoreTest`, 13)**: valid PDF storage and SHA-256 calculation,
  oversized rejection, incremental streaming, invalid-signature and empty-content rejection,
  temp-file cleanup on failure, safe containment-checked `resolve` (rejects traversal/unsafe
  names, allows missing contained names), deletion of managed files, idempotent deletion of
  absent files, and rejection of unsafe names without touching an outside file.
- **Repository (`DocumentRepositoryImplTest`, 31)**: MIME acceptance/rejection rules, import
  success/title derivation/fallback, duplicate detection deleting the new copy, each rejection
  reason mapped to `DocumentImportError`, metadata-insert failure cleanup and `DataAccessException`
  translation, cancellation propagation, ordering/observation, deletion with safe file-name
  resolution and missing-row handling, reading progress clamping and persistence, page-count
  validation, and file resolution checks (missing/unreadable/absent).
- **Use cases (`DocumentUseCasesTest`, 19)**: delegation for all seven use cases, validation of
  document ids, page indices, and page counts, getter behavior for non-positive ids, duplicate
  propagation, and failure result propagation.
- **Documents ViewModel (`DocumentListViewModelTest`, 12)**: loading, loaded list ordering, empty
  state, load error and retry, import success/duplicate/every failure mapping, unexpected
  exception handling, notice dismissal/consumption, delete-confirmation flow and delete failure,
  and re-entry guard against overlapping imports.
- **Reader ViewModel (`PdfReaderViewModelTest`, 23, rebuilt with hand-written fakes and
  `MainDispatcherRule` in place of Mockito)**: document metadata/file load and session open,
  position restore and clamping, missing document/file/invalid PDF/page-count/repository errors,
  retry, previous/next navigation at boundaries, page-visible progress persistence and repeated
  same-page suppression, clamping, render delegation, render after close failure, session closure
  in `onCleared()`, progress computation, and previous/next availability.
- **Test fixes during verification**: corrected test expectations for document ordering and fake
  failure behavior in `DocumentUseCasesTest`, set fake session `pageCount` in
  `PdfReaderViewModelTest.progressComputedCorrectly`, adjusted `DocumentFileStoreTest` to match the
  idempotent-delete/contained-resolve contract, and fixed an instrumented-test reference
  (`ReviewHistoryRow.question`). These were test/test-fake corrections, not production defects.

### 7.3 Instrumented tests (compiled only — not executed)

Command: `./gradlew :app:compileDebugAndroidTestKotlin …`
Result: **BUILD SUCCESSFUL** (compiled together with the JVM test run above); **41 tests** across
6 classes compiled.

| Test class | Tests | Coverage |
|---|---:|---|
| `RecallKitDatabaseTest` | 14 | Version 3 + migrations registered; Phase 1/2 CRUD, projections, foreign keys, cascade, rollback; document CRUD, ordering, unique SHA/file-name constraints, SHA lookup |
| `RecallKitMigrationTest` | 4 | Real SQLite v1 → v2, v2 → v3, and full v1 → v3 via production migrations: decks/cards/schedules/history preserved, documents table created with indices, `PRAGMA foreign_key_check` clean, document insert works after migration |
| `AndroidPdfDocumentRendererTest` | 9 | Native `PdfRenderer` session open/page count, page rendering dimensions/background, width clamping, missing/corrupt PDF errors, out-of-range page rejection, multiple sessions on one file, idempotent close and bitmap release behavior |
| `DocumentRoomIntegrationTest` | 6 | Real Room document flows: insert/observe ordering/SHA lookup/duplicate constraint rejection, update page count and reading progress, delete, flow emission updates |
| `RepositoryRoomIntegrationTest` | 5 | Preserved Phase 1 end-to-end deck/card flows under real Room |
| `ReviewRoomIntegrationTest` | 3 | Preserved Phase 2 initial schedule, review flow, and persistence across reopen |
| **Total** | **41** | **Compiled locally, not executed** |

These tests were **not executed**: this environment has no working `adb`, device, or emulator, and
`.github/workflows/android-ci.yml` does not run `connectedDebugAndroidTest`. They must be run on a
device/emulator with `./gradlew connectedDebugAndroidTest` before claiming runtime migration,
renderer, or UI verification. Compilation emitted one non-fatal warning (redundant cast in
`AndroidPdfDocumentRendererTest`).

### 7.4 Android lint

Command: `./gradlew :app:lintDebug :app:assembleDebug …`
Result: **BUILD SUCCESSFUL in 20m 36s**; lint completed with **0 errors, 4 warnings, 1 hint**
(report: `app/build/reports/lint-results-debug.html`, also `.txt`, `.xml`, `.sarif`).

| Severity | Location | Issue |
|---|---|---|
| Warning | `PdfReaderViewModel.kt:293` | `EmptySuperCall` — unnecessary `super.onCleared()` |
| Warning | `gradle/libs.versions.toml:7` | `GradleDependency` — `activity-compose 1.13.1` available (intentionally not bumped; no dependency changes in this phase) |
| Warning | `PdfReaderScreen.kt:143` | `LocalContextResourcesRead` — display metrics read from `LocalContext.current.resources` |
| Warning | `AndroidPdfDocumentRenderer.kt:74` | `UseKtx` — suggestion to use `createBitmap` |
| Hint | `PdfReaderScreen.kt:181` | `AutoboxingStateCreation` — suggestion to use `mutableIntStateOf` for retry token |

No lint errors were reported; the task passes. Warnings were left as non-blocking and documented
rather than modifying dependencies or risking unverified behavioral changes late in the phase.

### 7.5 Debug APK build and verification (executed locally)

Command: `./gradlew :app:lintDebug :app:assembleDebug …` (same invocation as lint)
Result: **BUILD SUCCESSFUL**; `:app:assembleDebug` completed in the lint build.

| Property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **14,679,627 bytes** (14.00 MiB) |
| SHA-256 | `b5fb5ccc81c091f22038b8d2b2e4a057b06438da179c3e936268d52698b679c6` |
| Package | `com.berlin2100.recallkit` |
| versionCode / versionName | `1` / `0.3.0` |
| minSdk / targetSdk / compileSdk | `26` / `37` / `37` (37.1 specified in Gradle) |
| Signing | Debug certificate (`C=US, O=Android, CN=Android Debug`); APK Signature Scheme v2 verified; 2048-bit RSA |
| Metadata check | `aapt2 dump badging` (Termux `aapt2`) and `apksigner verify --verbose --print-certs`; package/version/launchable activity confirmed |
| Permissions | Manifest declares zero permissions; merged badging shows no storage or network permissions (only the AndroidX internal signature-level `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) |

### 7.6 Remote CI status

`.github/workflows/android-ci.yml` is unchanged from Phases 0–2: lint, JVM unit tests, assemble
debug APK, upload artifact. It has **not run remotely** because the repository has no commits and
has not been pushed. No GitHub Actions success is claimed. Local verification is the only executed
verification for Phase 3; CI does not execute instrumented tests.

## 8. Known limitations

1. **Instrumented tests not executed**: all 41 instrumented tests (including the new 2 → 3/1 → 3
   migration tests, document Room integration tests, and `PdfRenderer` tests) are compile-verified
   only. No device, emulator, or working `adb` is available locally and CI has no connected-test
   step. Runtime SQLite migration, native PDF rendering, file-provider import, and rendering
   behavior therefore await device execution.
2. **No device UI/visual verification**: screens were not exercised on a device in this
   environment. Layout/RTL/dark-theme and gesture behavior (zoom vs. scroll) are covered by
   design-system reuse, compilation, ViewModel tests, and code review only; no screenshots were
   captured.
3. **No PDF text features**: PDF text extraction, full-text search, OCR, highlights, annotations,
   bookmarks, table-of-contents navigation, and text selection are **not** implemented. Pages are
   rendered as bitmap images only.
4. **Rendering scope**: `PdfRenderer` rasterizes pages on demand; page count is persisted when a
   document is first opened in the reader, and progress is stored as a zero-based page index (no
   scroll offset within a page, no per-document zoom memory). Very large pages are clamped to
   1440 px width and 4096 px height for memory safety.
5. **Password-protected/encrypted PDFs**: not supported; they surface the generic invalid-PDF
   error state safely. No password prompt exists.
6. **Import limits**: maximum file size is 100 MiB; duplicates are detected by exact SHA-256
   content; title derivation uses display name only (no embedded metadata extraction); import is
   initiated only from the in-app Documents screen via SAF, not from external share/open intents.
7. **Lint and compiler warnings**: lint reports 0 errors with 4 warnings and 1 hint (documented in
   7.4); Kotlin compilation reports non-fatal unused-`runCatching`-result warnings. No dependency
   upgrades were made to silence the dependency-version warning.
8. **Release build and CI**: only the debug APK was built; release signing/minification is out of
   scope. Remote GitHub Actions remains unverified until the repository is committed and pushed.
9. **Remaining placeholder packages**: `feature/quiz`, `feature/statistics`, `feature/settings`,
   and `core/utils` remain intentionally unimplemented; no Phase 4 work was started.

## 9. Recommended next step

- Execute `./gradlew connectedDebugAndroidTest` on a device/emulator to validate the 41
  instrumented tests (especially 2 → 3/1 → 3 migration preservation and native PDF rendering) and
  manually verify import, reading, zoom, RTL, and dark-theme behavior.
- When a future phase is approved, consider **Phase 4 — Quizzes & Statistics** (e.g., quiz
  generation from existing decks/cards and study statistics) or settings; PDF text extraction would
  require a deliberate architecture decision because no PDF parsing library is currently included
  and the native renderer only rasterizes pages.
- Address the documented lint warnings opportunistically in a later verified change (without
  changing dependency versions unless approved).

## 10. Paths and repository state

- **Debug APK**: `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
- **This report (in repo)**: `<repo-root>/docs/PHASE_3_REPORT.md`
- **External report copy**: `<downloads-dir>/RecallKit_Phase_3_Report.md`
- **Branch / commits**: `main`; 0 commits; nothing staged, committed, or pushed. All project files
  remain untracked; no user data, prior report, or project file was deleted.
- **Prior reports untouched**: `PHASE_0_REPORT.md`, `PHASE_1_REPORT.md`, `PHASE_2_REPORT.md`, and
  `UI_UX_ENHANCEMENT_REPORT.md` retain their pre-Phase-3 timestamps and SHA-256 digests
  (`a827855d…`, `46fa696e…`, `4f466646…`, `7419d42f…`).
