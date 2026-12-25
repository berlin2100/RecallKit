# Phase 8 Removal Report — Question Generator

**Project:** RecallKit (`<repo-root>`)
**Date:** 2026-12-25
**Result:** The entire Phase 8 Question Generator feature was removed. RecallKit is returned to
the Phase 1–7 stable offline flashcard, PDF reader, review, quiz, statistics, settings,
backup/restore, and search/organization baseline.

## 1. Summary

- Removed the Question Generator dashboard shortcut, screen, navigation route, ViewModel,
  dialogs, and all generated/saved question UI.
- Removed QG-only PDF text extraction, chapter detection, rule-based question generation,
  question models, use cases, repository, Room database code, converters, DAO, entities, tests,
  fixtures, localized strings, validation errors, and DI wiring.
- Removed the repository copy of the exported `QuestionBankDatabase` schema. Existing
  `recallkit_questions.db` files on any device are **not deleted, migrated, or otherwise
  modified**; the app simply no longer creates or opens that database.
- Left `RecallKitDatabase` at schema version **4** with unchanged migrations, schema hashes,
  `.rkbak` backup/restore format, manifest permissions, dependencies, app version
  (`0.8.0`), and versionCode (`6`).
- Preserved all Phase 1–7 production features and tests.
- No Git commit, staging, or push was performed; repository remains on `main` with zero staged
  changes and no commits (all project files are untracked).

## 2. Removed production files

All paths are relative to `<repo-root>`.

| Removed file | Purpose previously |
|---|---|
| `app/src/main/java/com/berlin2100/recallkit/feature/questiongenerator/QuestionGeneratorScreen.kt` | Question Generator screen and UI |
| `app/src/main/java/com/berlin2100/recallkit/feature/questiongenerator/QuestionGeneratorViewModel.kt` | QG state, extraction, generation, editing, persistence orchestration |
| `app/src/main/java/com/berlin2100/recallkit/feature/questiongenerator/QuestionGeneratorDialogs.kt` | PDF chooser, save-set, edit-question, and delete dialogs |
| `app/src/main/java/com/berlin2100/recallkit/domain/question/ChapterDetector.kt` | Automatic English/Persian chapter detection and manual chapter fallback |
| `app/src/main/java/com/berlin2100/recallkit/domain/question/QuestionGenerator.kt` | Rule-based Multiple Choice / Short Answer / Essay / Fill in the Blanks generation |
| `app/src/main/java/com/berlin2100/recallkit/domain/model/QuestionGeneration.kt` | Extracted-page, chapter, generated-question, and saved-set models/errors |
| `app/src/main/java/com/berlin2100/recallkit/domain/repository/QuestionBankRepository.kt` | Saved question-set repository contract |
| `app/src/main/java/com/berlin2100/recallkit/domain/usecase/QuestionGeneratorUseCases.kt` | Extract/detect/generate/observe/save/update/delete QG use cases |
| `app/src/main/java/com/berlin2100/recallkit/core/pdf/PdfTextExtractor.kt` | PDF text extraction written exclusively for question generation |
| `app/src/main/java/com/berlin2100/recallkit/core/database/QuestionBankConverters.kt` | QG list-column converter/codec |
| `app/src/main/java/com/berlin2100/recallkit/core/database/QuestionBankDao.kt` | Saved question-set DAO |
| `app/src/main/java/com/berlin2100/recallkit/core/database/QuestionBankDatabase.kt` | Separate `recallkit_questions.db` Room database |
| `app/src/main/java/com/berlin2100/recallkit/core/database/QuestionBankEntities.kt` | `question_sets` and `saved_questions` entities |
| `app/src/main/java/com/berlin2100/recallkit/data/repository/QuestionBankRepositoryImpl.kt` | Saved question-set repository implementation |
| `app/schemas/com.berlin2100.recallkit.core.database.QuestionBankDatabase/1.json` | Repository copy of exported QG schema (schema directory removed) |

## 3. Removed test files and fixtures

| Removed file |
|---|
| `app/src/test/java/com/berlin2100/recallkit/core/pdf/PdfTextExtractorTest.kt` |
| `app/src/test/java/com/berlin2100/recallkit/core/database/StringListCodecTest.kt` |
| `app/src/test/java/com/berlin2100/recallkit/data/repository/QuestionBankRepositoryImplTest.kt` |
| `app/src/test/java/com/berlin2100/recallkit/domain/question/ChapterDetectorTest.kt` |
| `app/src/test/java/com/berlin2100/recallkit/domain/question/QuestionGeneratorTest.kt` |
| `app/src/test/java/com/berlin2100/recallkit/feature/questiongenerator/QuestionGeneratorViewModelTest.kt` |
| `app/src/test/java/com/berlin2100/recallkit/testing/QuestionBankFakes.kt` |
| `app/src/test/java/com/berlin2100/recallkit/testing/SyntheticPdf.kt` |

These accounted for 89 JVM tests (6 test classes) plus QG fixtures. The empty test directories
left behind (`core/database`, `core/pdf` under `app/src/test`) were also removed.

## 4. Modified production and test files

- `core/navigation/RecallKitRoutes.kt` — removed `QUESTION_GENERATOR` and `questionGenerator()`.
- `core/ui/RecallKitApp.kt` — removed QG imports, dashboard callback, and the
  `question-generator` composable destination.
- `feature/dashboard/DashboardScreen.kt` — removed the `onQuestionGeneratorClick` plumbing and
  Question Generator `QuickActionCard`. Quick Actions now contain only the pre-existing
  **Browse decks**, **New deck**, and **Documents** row.
- `di/AppContainer.kt` — removed `QuestionBankDatabase`, `QuestionBankRepositoryImpl`, QG
  repository, and all QG use-case imports/fields.
- `domain/exception/DomainExceptions.kt` — removed QG-only validation errors
  (`INVALID_QUESTION_SET_TITLE`, `INVALID_QUESTION_SET_ID`, `INVALID_SAVED_QUESTION`,
  `INVALID_QUESTION_OPTIONS`).
- `core/ui/ValidationErrorMessages.kt` — removed mappings for those four QG errors.
- `app/src/test/java/com/berlin2100/recallkit/core/navigation/RecallKitRoutesTest.kt` — removed
  `question-generator` constant and builder assertions.
- `app/src/main/res/values/strings.xml` and `app/src/main/res/values-fa/strings.xml` — removed
  the QG comment, `dashboard_question_generator`, 104 `question_generator_*` strings, four QG
  validation strings, and two QG plurals per locale (105 string entries + 2 plurals in each
  locale). Both locales now contain **385 strings + 15 plurals**, with full key parity.
- `README.md`, `docs/ARCHITECTURE.md`, `docs/DEVELOPMENT_SETUP.md` — updated to the Phase 1–7
  baseline, removed QG feature claims and test counts, and documented the removal/data-safety
  decision.
- Removed obsolete repository docs `docs/PHASE_8_REPORT.md` and
  `docs/PHASE_8_PDF_EXTRACTION_FIX_REPORT.md`. Their existing Downloads copies were preserved
  untouched:
  - `<downloads-dir>/RecallKit_Phase_8_Report.md`
  - `<downloads-dir>/RecallKit_Phase_8_PDF_Extraction_Fix_Report.md`
- Added this report at `docs/PHASE_8_REMOVAL_REPORT.md`.

No unused dependency was removed because Phase 8 added none; the existing dependency catalog
and Gradle build files are unchanged. No new dependency, permission, AI, network, OCR, or PDF
text-extraction library was introduced.

## 5. Preserved features

| Preserved feature | Representative code | Verification |
|---|---|---|
| Phase 3 PDF import and native PDF reading | `data/document/DocumentFileStore.kt`, `data/repository/DocumentRepositoryImpl.kt`, `core/pdf/PdfDocumentRenderer.kt`, `core/pdf/AndroidPdfDocumentRenderer.kt`, `feature/documents/`, `feature/reader/` | Existing `DocumentFileStoreTest`, `DocumentRepositoryImplTest`, `DocumentListViewModelTest`, `PdfReaderViewModelTest` passed in JVM run; `AndroidPdfDocumentRendererTest` and `DocumentRoomIntegrationTest` compiled in androidTest sources |
| Flashcards and decks | `feature/flashcards/`, `feature/dashboard/`, deck/flashcard repositories and use cases | Existing ViewModel/repository/use-case tests passed |
| SM-2 spaced repetition, review queue/session/history | `domain/sm2/`, `feature/review/`, `ReviewRepositoryImpl` | Existing review tests passed |
| Quiz Center, quiz session/history/attempt detail based only on deck flashcards | `domain/quiz/`, `feature/quiz/`, `QuizRepositoryImpl`, `QuizScoring` | Existing quiz tests passed; PDFs are not used for quizzes |
| Learning statistics | `feature/statistics/`, `StatisticsRepositoryImpl` | Existing statistics tests passed |
| Settings, English/Persian language, System/Light/Dark themes | `feature/settings/`, `data/settings/`, `core/ui/` theme/localization | Existing settings/theme tests passed; `LocalizedRecallKitThemeInstrumentedTest` compiled |
| Offline `.rkbak` backup/restore | `data/backup/`, `feature/settings/` backup UI | Existing backup/validator/ViewModel tests passed; `BackupDaoIntegrationTest` compiled |
| Search and deck/card organization | `feature/search/`, `domain/organization/`, `SearchRepositoryImpl` | Existing search/organization tests passed; `SearchOrganizationRoomIntegrationTest` compiled |
| Existing UI design, routes, and navigation | Shared Material 3 components/theme; all Phase 1–7 destinations intact | `RecallKitRoutesTest` passed; `RecallKitApp` assembled successfully |

Existing app URLs/routes, drawer/back-navigation structure, Dashboard hero/metrics, theming, and
UI design were not redesigned.

## 6. Data-safety decision for `QuestionBankDatabase`

**Decision:** Remove `QuestionBankDatabase` production/test code and its repository schema
export, while preserving any existing on-device `recallkit_questions.db` file without deleting,
migrating, or opening it.

Rationale and guarantees:

1. `QuestionBankDatabase` was a separate Room database added only for Phase 8 saved question
   sets (`recallkit_questions.db`, version 1). It was lazily created only when QG DI code ran
   and was not part of `RecallKitDatabase`, `RecallKitMigrations`, or `BackupDao`.
2. Removing its Kotlin code removes the only code path that opened or created that file. No
   deletion API, destructive migration, database clear, app data clear, or uninstall was added
   or executed.
3. Existing `recallkit_questions.db` files on a device (if present) remain untouched on disk.
   The saved question data is preserved but dormant/inaccessible in the app because the
   Question Generator UI and access layer were removed, and it was already excluded from
   `.rkbak` backup/restore.
4. `RecallKitDatabase` remains schema version **4**. Its four exported schemas and migrations
   were not modified:

| Schema | SHA-256 |
|---|---|
| `RecallKitDatabase/1.json` | `f38f0e729ea0a3366d3bfea831a99be6eaf3097c1b717434df4d6f525a809e99` |
| `RecallKitDatabase/2.json` | `608b41646ce8166ecb96d8704c9d4e90e7c4fa95a402ad6efac81c870995c1af` |
| `RecallKitDatabase/3.json` | `9dae3ff5ae90dbcd136c2e6228d4b47c0c7a777aff3087a2225c881d4fba63298b` |
| `RecallKitDatabase/4.json` | `2d202ef2109964dda20f611a50c6825e2d17aabe9c5531bbff9abb1071b094a0` |

5. The existing no-destructive-fallback Room builder, backup container/payload format, and
   `.rkbak` restore semantics are unchanged. No app data, database file, or device state was
   modified by environment commands during this work. Because no device runtime was available,
   the file-preservation behavior was verified statically by removal of all open/delete paths
   and absence of any destructive migration, not by inspecting a physical device's app sandbox.

If legacy saved question data is ever needed, back up the device's app data before uninstalling
or clearing the app; RecallKit itself no longer exposes it and `.rkbak` does not include it.

## 7. Validation

### 7.1 Project-wide reference search

Searches were run over `app/src`, `app/schemas`, `README.md`, and `docs` for QG identifiers
(`QuestionGenerator`, `question-generator`, `QuestionBankDatabase`,
`QuestionBankRepository`, `QuestionBankDao`, `PdfTextExtractor`, `ChapterDetector`,
`QuestionGeneration`, `QuestionType`, `GeneratedQuestion`, `QuestionSet`, `SavedQuestion`,
`recallkit_questions`, `question_generator_*`, `dashboard_question_generator`, QG validation
errors, and obsolete schema paths).

- Production source (`app/src/main`) has **zero** QG references.
- `app/schemas` contains only `RecallKitDatabase/1.json`–`4.json`; the
  `QuestionBankDatabase` directory is gone.
- The only remaining matches in `app/src` were legitimate Phase 4 quiz items: the comment
  “generated question” in `QuizScoring.kt`/`QuizModels.kt` and the quiz test name
  `QuizSessionViewModelTest.invalidGeneratedQuestionFailsFinishingWithoutSaving`. These refer
  to quiz questions generated from flashcards, not the removed Phase 8 feature.
- Documentation matches for QG are limited to removal explanations in the updated docs and
  this report.

### 7.2 Gradle verification (combined final run)

Command (Termux/ARM64 local overrides, not committed):

```bash
./gradlew --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain \
  :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug :app:lintDebug
```

Result: **BUILD SUCCESSFUL** (exit code `0`, 66 actionable tasks: 29 executed, 37 up-to-date).

| Check | Result |
|---|---|
| JVM unit tests (`:app:testDebugUnitTest`) | **499 passed**, 0 failures, 0 errors, 0 skipped across **44 test classes** (down from 588/50 after removing 89 Phase 8 tests) |
| Instrumented test compilation (`:app:compileDebugAndroidTestKotlin`) | **56 tests in 9 classes compiled**; **not executed** (no device/emulator/adb) |
| Android lint (`:app:lintDebug`) | **0 errors, 0 hints, 1 pre-existing warning**: `GradleDependency` — `activity-compose` 1.13.0 can be upgraded to 1.13.1 (`gradle/libs.versions.toml:7`). No new lint issue from removal. |
| Debug build (`:app:assembleDebug`) | Succeeded; signed debug APK produced |
| Resource parity | English and Persian each 385 strings + 15 plurals; identical key set |
| Manifest / dependencies | Zero manifest `uses-permission` declarations; no dependency changes |

JVM test coverage includes the retained PDF/document/reader tests plus deck, flashcard, review,
quiz, statistics, settings, backup, search/organization, route, and Phase 7 theme-owner
regression tests. Instrumented sources compiled include real Room/migration/document/PDF
renderer/backup/search/theme tests, but they remain unexecuted locally.

### 7.3 APK metadata

| Property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **16,119,162 bytes** (15.37 MiB) |
| SHA-256 | `73aa1c1c1b5c17d59eaeec4bd90b5f420ca1556101a01bf41eaa8f4c80c5abd7` |
| Package / version | `com.berlin2100.recallkit`, versionName `0.8.0`, versionCode `6` |
| SDK | minSdk 26, targetSdk 37, compileSdk 37 (API 37.1) |
| Signature | Verified with APK Signature Scheme v2; debug certificate DN `C=US, O=Android, CN=Android Debug`; certificate SHA-256 `fb4136287e838ee6c31b15fd55372dd219f0dbdbfa00ff27f35851217a33ce82` |
| Permissions | Manifest declares none; APK badging contains only AndroidX's auto-generated `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` signature permission |

## 8. Additional validation evidence and caveats

- **No device runtime verification was performed.** No working `adb`, emulator, or physical
  device was available. Therefore PDF import/reading UI, quiz/review flows, settings, backup/
  restore, Room migrations, legacy `recallkit_questions.db` physical-file preservation, and
  visual/RTL checks were not executed at runtime. They are supported by successful compilation,
  lint, JVM tests, existing instrumented-source compilation, and static reference/schema
  checks only. Do not treat this report as on-device test confirmation.
- **Lint warning is pre-existing and unrelated** to the removal; it was intentionally not
  “fixed” because no dependency update was requested and the project preserves the existing
  version catalog.
- **Git state:** branch `main`, zero commits, zero staged files, all files untracked; nothing
  was staged, committed, or pushed.
- **Prior Downloads artifacts preserved:** existing Phase 8 reports and APKs in Downloads were
  not overwritten or deleted. This report is also copied there under a new name.

## 9. Deliverables

- Repository report: `<repo-root>/docs/PHASE_8_REMOVAL_REPORT.md`
- Downloads copy (non-overwriting):
  `<downloads-dir>/RecallKit_Phase_8_Removal_Report.md`
- Rebuilt debug APK:
  `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
  (size `16,119,162` bytes; SHA-256
  `73aa1c1c1b5c17d59eaeec4bd90b5f420ca1556101a01bf41eaa8f4c80c5abd7`)
