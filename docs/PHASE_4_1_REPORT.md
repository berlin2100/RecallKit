# RecallKit — Phase 4.1 Report: Release Readiness & Device Verification Preparation

**Phase:** 4.1 — Release Readiness & Device Verification Preparation
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 23 December 2026

## 1. Executive summary

Phase 4.1 is a focused release-readiness update on top of the completed Phase 4 implementation.
It makes no feature, architecture, database, migration, dependency, permission, or prior-report
changes beyond the targeted items below:

- **Version:** `versionName` remains **`0.4.0`**; `versionCode` was increased from **`1` to `2`**
  in `app/build.gradle.kts` so the new debug APK can update an existing Phase 4 installation
  without uninstalling it.
- **Lint review:** all **12 warnings and 1 hint** from the Phase 4 lint report were reviewed.
  Safe, localized fixes were applied for 11 warnings and the hint; the remaining warning is the
  dependency-version advisory, which was left untouched because dependency upgrades are out of
  scope.
- **Unused resources:** five unreferenced quiz resources were verified absent from all Kotlin
  source/test references and removed from **both** English and Persian resources while keeping
  key parity.
- **Pluralization:** `statistics_activity_quiz_score` was converted to a plural resource in both
  locales and is now read with `pluralStringResource`.
- **Tests and build:** **342 JVM tests passed** (0 failed/errors/skipped); **46 instrumented
  tests compiled only** (no device/emulator/adb); lint completed with **0 errors, 1 warning,
  0 hints**; the debug APK was built and verified as versionCode `2` / versionName `0.4.0`.
- **APK:** path `app/build/outputs/apk/debug/app-debug.apk`, size **14,632,196 bytes**,
  SHA-256 **`0be2dcaead5cf1a9b0b0a1cb48db4d43a63ef10f381228013895f690eb1d6403`**.
- **Database:** Room schema remains **version 4**; `4.json`, `MIGRATION_3_4`, existing entities,
  and all prior migrations are unchanged. No migration or existing user data change was made.
- **Permissions:** the application manifest still declares **zero permissions**; merged badging
  shows only the AndroidX internal signature-level receiver permission.
- **Previous artifacts preserved:** the Phase 4 debug APK (versionCode `1`, SHA-256
  `977697acf134dd8a4216c6007f78cd1c58bbdde64bd84a8a912b62930dae5424`) was moved aside before
  building and preserved at
  `<downloads-dir>/RecallKit_Phase_4_v0.4.0-vc1_debug.apk`. Existing reports were
  not overwritten.
- **Device verification:** no device/emulator/adb is available in this environment. No
  instrumented or manual device tests were executed. Clear Android 11 installation and manual
  test instructions are provided in Sections 7–8.

No staging, commit, or push was performed, and no Phase 5 work was started.

## 2. Changes in Phase 4.1

### 2.1 Version bump

- `app/build.gradle.kts`: `versionCode = 2` (was `1`); `versionName = "0.4.0"` unchanged.
- No dependency, plugin, SDK, build-tools, or JDK version changed.

### 2.2 Lint fixes

All changes are small and limited to the warnings/hint listed in Section 3:

- Removed verified-unused resources from both `res/values/strings.xml` and
  `res/values-fa/strings.xml`: `quiz_option_label`, `quiz_result_title`, `quiz_result_correct`,
  `quiz_result_incorrect`, and the `quiz_question_count` plurals block.
- Converted `statistics_activity_quiz_score` from a string to a plural resource in both locales
  and updated `StatisticsScreen.kt` to call `pluralStringResource`.
- Removed the empty `super.onCleared()` call in `PdfReaderViewModel.kt`.
- Replaced `LocalContext.current.resources` with `LocalResources.current` in
  `PdfReaderScreen.kt`.
- Replaced `Bitmap.createBitmap(...)` with `androidx.core.graphics.createBitmap(...)` in
  `AndroidPdfDocumentRenderer.kt`.
- Replaced `mutableStateOf(0)` with `mutableIntStateOf(0)` for the retry token in
  `PdfReaderScreen.kt`.

Resource parity after edits: **293 strings + 14 plurals = 307 entries** in each locale, with
identical key sets, no duplicates, and no missing/extra entries. No schema, migration, entity,
DAO, repository, domain, ViewModel (except plural call in the statistics screen), route, or
manifest behavior changed. The only Compose/reader/renderer edits are the safe lint fixes above.

### 2.3 Files changed in Phase 4.1

- `app/build.gradle.kts` — versionCode `1 → 2`
- `app/src/main/res/values/strings.xml` — removed 4 unused strings + 1 unused plurals block;
  converted quiz score to plurals
- `app/src/main/res/values-fa/strings.xml` — matching Persian changes
- `app/src/main/java/com/berlin2100/recallkit/feature/statistics/StatisticsScreen.kt` — plural
  resource call
- `app/src/main/java/com/berlin2100/recallkit/feature/reader/PdfReaderScreen.kt` — lint fixes
  (`LocalResources`, `mutableIntStateOf`)
- `app/src/main/java/com/berlin2100/recallkit/feature/reader/PdfReaderViewModel.kt` — removed
  empty `super.onCleared()`
- `app/src/main/java/com/berlin2100/recallkit/core/pdf/AndroidPdfDocumentRenderer.kt` — KTX
  `createBitmap`
- `docs/PHASE_4_1_REPORT.md` — this report
- `README.md`, `docs/ARCHITECTURE.md`, `docs/DEVELOPMENT_SETUP.md` — updated release-readiness
  references if noted in the respective files

Unchanged: Room schema files `1.json`–`4.json`, `RecallKitMigrations.kt`,
`RecallKitDatabase.kt`, all entities/DAOs/repositories/domain logic, `AndroidManifest.xml`,
dependency versions, and all prior reports and schema files.

## 3. Lint warning and hint review

The Phase 4 lint report had **0 errors, 12 warnings, 1 hint**. Every finding was reviewed:

| # | Original location | Severity / issue | Disposition in Phase 4.1 |
|---|---|---|---|
| 1 | `PdfReaderViewModel.kt:293` | Warning `EmptySuperCall` | **Fixed** — removed empty `super.onCleared()` call |
| 2 | `gradle/libs.versions.toml:7` | Warning `GradleDependency` (`activity-compose 1.13.1`) | **Kept** — dependency upgrades explicitly out of scope; no change |
| 3 | `PdfReaderScreen.kt:143` | Warning `LocalContextResourcesRead` | **Fixed** — use `LocalResources.current` |
| 4 | `res/values/strings.xml:338` | Warning `PluralsCandidate` (`quiz_result_correct`) | **Fixed** — resource was unused; removed from both locales |
| 5 | `res/values/strings.xml:339` | Warning `PluralsCandidate` (`quiz_result_incorrect`) | **Fixed** — resource was unused; removed from both locales |
| 6 | `res/values/strings.xml:393` | Warning `PluralsCandidate` (`statistics_activity_quiz_score`) | **Fixed** — converted to plurals in both locales; `pluralStringResource` used |
| 7 | `res/values/strings.xml:320` | Warning `UnusedResources` (`quiz_option_label`) | **Fixed** — verified no Kotlin/test reference, removed from both locales |
| 8 | `res/values/strings.xml:336` | Warning `UnusedResources` (`quiz_result_title`) | **Fixed** — verified no Kotlin/test reference, removed from both locales |
| 9 | `res/values/strings.xml:338` | Warning `UnusedResources` (`quiz_result_correct`) | **Fixed** — verified no Kotlin/test reference, removed from both locales |
| 10 | `res/values/strings.xml:339` | Warning `UnusedResources` (`quiz_result_incorrect`) | **Fixed** — verified no Kotlin/test reference, removed from both locales |
| 11 | `res/values/strings.xml:347` | Warning `UnusedResources` (`R.plurals.quiz_question_count`) | **Fixed** — verified no Kotlin/test reference, removed from both locales |
| 12 | `AndroidPdfDocumentRenderer.kt:74` | Warning `UseKtx` | **Fixed** — switched to `androidx.core.graphics.createBitmap` |
| 13 | `PdfReaderScreen.kt:181` | Hint `AutoboxingStateCreation` | **Fixed** — switched to `mutableIntStateOf(0)` |

Post-fix lint result: **0 errors, 1 warning, 0 hints**. The single remaining warning is the
pre-existing `GradleDependency` advisory for `activity-compose 1.13.1` in
`gradle/libs.versions.toml:7`, intentionally left because dependency upgrades are out of scope.
All 11 other warnings and the hint were resolved.

## 4. Verification results

All Gradle tasks were run locally on Termux/ARM64 with the documented local-only flags. Final
successful confirmation runs used `-Xmx1280m` (the initial combined run used `-Xmx1680m` and was
interrupted by environment server restarts after producing test, androidTest-compile, and APK
outputs; the final clean confirmation completed all tasks successfully):

```bash
./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug \
  --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain

./gradlew :app:lintDebug --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain
```

### 4.1 JVM unit tests and compilation

- Result: **BUILD SUCCESSFUL in 2m 28s** (57 tasks up-to-date after the prior verification run)
  for `:app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug`.
- JVM tests: **342 completed, 0 failed, 0 errors, 0 skipped** across 32 test classes.
- Instrumented tests: **46 tests compiled** via `:app:compileDebugAndroidTestKotlin`; **not
  executed** (no device/emulator/adb). The test sources were not changed in Phase 4.1.

| Verification area | Result |
|---|---|
| JVM unit tests (`:app:testDebugUnitTest`) | **342 passed**, 0 failures/errors/skipped |
| Instrumented test compilation (`:app:compileDebugAndroidTestKotlin`) | **46 tests compiled**, not executed |
| Android lint (`:app:lintDebug`) | **0 errors, 1 warning, 0 hints** |
| Debug APK (`:app:assembleDebug`) | **Built**, versionName `0.4.0`, versionCode `2` |

### 4.2 Lint result

Command: `./gradlew :app:lintDebug …` (same local flags with `-Xmx1280m`)
Result: **BUILD SUCCESSFUL in 21m 9s**; lint report written to
`app/build/reports/lint-results-debug.html` (also `.txt`, `.xml`, `.sarif`).

**0 errors, 1 warning, 0 hints.**

| Severity | Location | Issue | Status |
|---|---|---|---|
| Warning | `gradle/libs.versions.toml:7` | `GradleDependency` — `activity-compose 1.13.1` available | Pre-existing; intentionally unchanged (dependency upgrade prohibited) |

All other Phase 4 lint findings (11 warnings and 1 hint) were fixed in code/resources as
documented in Section 3. No lint errors remain.

### 4.3 APK verification

| Property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **14,632,196 bytes** (13.95 MiB) |
| SHA-256 | **`0be2dcaead5cf1a9b0b0a1cb48db4d43a63ef10f381228013895f690eb1d6403`** |
| Package | `com.berlin2100.recallkit` |
| versionCode / versionName | **`2`** / **`0.4.0`** |
| minSdk / targetSdk / compileSdk | `26` / `37` / `37` (37.1 specified in Gradle) |
| Signing | Debug certificate (`C=US, O=Android, CN=Android Debug`); APK Signature Scheme v2 verified; 2048-bit RSA; signer cert SHA-256 `fb4136287e838ee6c31b15fd55372dd219f0dbdbfa00ff27f35851217a33ce82` |
| Metadata / launchable activity | `aapt2 dump badging`: package `com.berlin2100.recallkit`, versionCode `2`, versionName `0.4.0`, launchable `com.berlin2100.recallkit.MainActivity` |
| Permissions | Manifest declares zero permissions; merged badging lists only the AndroidX internal signature-level `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |

- Preserved prior Phase 4 APK: `<downloads-dir>/RecallKit_Phase_4_v0.4.0-vc1_debug.apk`
  (14,634,456 bytes, SHA-256
  `977697acf134dd8a4216c6007f78cd1c58bbdde64bd84a8a912b62930dae5424`) — moved before building so
  no existing APK was overwritten.
- Copy of this Phase 4.1 APK for device installation:
  `<downloads-dir>/RecallKit_Phase_4_1_v0.4.0-vc2_debug.apk` (identical size and
  SHA-256 `0be2dcaead5cf1a9b0b0a1cb48db4d43a63ef10f381228013895f690eb1d6403`).

### 4.4 Room schema, migration, and data-preservation check

- `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/4.json` is unchanged:
  SHA-256 `2d202ef2109964dda20f611a50c6825e2d17aabe9c5531bbff9abb1071b094a0`, `version 4`,
  `identityHash 4c4077dbcef69980d40438d5f6b62e01`.
- `1.json`, `2.json`, and `3.json` are unchanged with their Phase 4 digests
  (`f38f0e72…`, `608b4164…`, `9dae3ff5…`).
- `RecallKitMigrations.kt` and `RecallKitDatabase.kt` were not modified in Phase 4.1; the
  explicit migration chain `1 → 2 → 3 → 4` and absence of destructive fallback remain intact.
- No production entity, DAO, repository, or persistence code changed. Existing user data
  (decks, flashcards, schedules, review events, documents, quiz attempts/questions) is neither
  migrated nor altered by this release-readiness update.
- All prior phase reports remain unchanged.

### 4.5 Permissions check

`app/src/main/AndroidManifest.xml` still declares **no permissions**. `aapt2 dump permissions`
and badging show only the signature-level `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`
injected by AndroidX; there are no storage, network, camera, or other runtime permissions.

## 5. Known limitations

1. **Instrumented tests not executed**: all 46 instrumented tests (Room v4 persistence,
   3 → 4 and full 1 → 4 migrations, schema constraints/rollback, statistics aggregation, PDF
   renderer, document/review/repository flows) were compiled only. No device, emulator, or
   working `adb` is available locally, and CI does not run connected tests. Runtime database
   migration and UI behavior remain unverified on-device.
2. **No device UI verification**: screens and the manual checklist in Section 8 were not
   executed on a device or emulator; no screenshots were captured. Layout, RTL, dark theme,
   accessibility, and small-screen behavior are supported by compilation, resource parity,
   ViewModel tests, and code review only.
3. **Manual testing required on Android 11**: installation-as-update, preservation of existing
   app data, quiz flows, statistics, Persian RTL rendering, and history persistence must be
   checked on the user's Android 11 device using Section 7–8.
4. **Lint remaining warning**: the `GradleDependency` advisory for `activity-compose 1.13.1`
   remains intentionally because dependency upgrades were prohibited for this focused update.
5. **Debug build only**: only the debug APK was built; release signing/minification is out of
   scope. The debug signing certificate must match the previously installed build for an in-place
   update; if Android reports a signature mismatch, do **not** uninstall or clear data—stop and
   resolve signing first.
6. **No release/CI execution**: repository remains uncommitted/unpushed, so GitHub Actions has
   not run. No Phase 5 work was started.

## 6. Installation instructions for Android 11 (preserve existing app data)

**Important:** these steps are for the user to run on their Android 11 device. They were **not**
executed in this environment.

### Before installing

- Do **not** uninstall RecallKit and do **not** clear its storage/data.
- The existing app must be `com.berlin2100.recallkit` and the new APK must be signed with the
  same debug certificate for Android to accept an in-place update. If installation fails with a
  signature mismatch, stop and do not uninstall.
- Keep a copy of the APK (for example the
  `<downloads-dir>/RecallKit_Phase_4_1_v0.4.0-vc2_debug.apk` copy on the device if
  using the Download-based install).

### Option A — Install via `adb` from Termux (recommended if `adb` is available)

```bash
adb devices
adb install -r "<downloads-dir>/RecallKit_Phase_4_1_v0.4.0-vc2_debug.apk"
```

`-r` reinstalls while keeping app data. Because versionCode is `2` (higher than existing `1`),
this is an update, not a downgrade. Do not use `adb uninstall` or `pm clear`.

### Option B — Install from the Android 11 device directly

1. Copy the new APK to the device (for example to Downloads) and open it with the Files app.
2. If prompted, allow **Install unknown apps** for the Files app (Settings → Apps → Special app
   access → Install unknown apps), then return to the APK.
3. Tap **Update** / **Install** (not Uninstall). Android should update RecallKit in place because
   versionCode is `2` and the package/signing match.
4. If the device says the app is not installed or shows a signature conflict, stop; do not
   uninstall or clear app data.

### After installing (quick confirmation)

- Open **Settings → Apps → RecallKit** and confirm version `0.4.0` (build/versionCode `2` where
  shown) and that existing data is still present.
- Launch RecallKit and verify existing decks, flashcards, review history, documents, and any
  previous quiz attempts still appear.

## 7. Manual testing checklist for Android 11

Record pass/fail and any screenshots/notes; these steps are **not yet executed**.

1. **Update and data preservation**
   - Install over the existing build without uninstalling/clearing data.
   - Confirm app launches and all pre-existing decks, flashcards, review state/history,
     documents, and quiz history remain intact.
2. **Dashboard**
   - Confirm the existing hero, metrics, learning progress, review overview, quick actions, and
     recent decks still render normally.
   - Verify the **Quiz Center** card appears, shows attempts/accuracy when attempts exist (or the
     no-attempts prompt), and its Quiz Center/Quiz History/Statistics actions open the correct
     screens.
3. **Quiz Center**
   - Verify eligible decks show question-count bounds and the count can be adjusted within
     `1..maxQuestions`; the default is 5 when available.
   - Verify a deck with fewer than four distinct answers or no usable question is disabled with a
     clear explanation.
   - Start a quiz and confirm the session opens with the chosen count.
4. **Quiz session**
   - Answer a question: verify immediate correct/incorrect feedback, selected/correct-answer
     text, locked options, and Next/Finish progression.
   - Finish the quiz: confirm score percentage, correct/incorrect counts, total questions, and
     "Saved to quiz history" status; try Restart and confirm a fresh variant.
   - If practical, test save-failure/retry path only if reproducible (not expected normally).
5. **Quiz History and attempt detail**
   - Confirm the attempt appears at the top with deck name, completion date, score, question
     count, and correct/incorrect counts.
   - Open the attempt and verify every stored question shows all four options, selected answer,
     correct answer, and correctness badge.
   - Delete a deck or card used by an attempt (only test data) and confirm the historical attempt
     remains readable with snapshot deck title/questions.
6. **Learning Statistics**
   - Verify total decks/flashcards/review events/quiz attempts match existing data.
   - Verify accuracy and correct/incorrect totals match completed attempts; if no quiz answers
     exist, confirm the empty accuracy prompt.
   - Verify recent activity lists persisted reviews and quiz completions; tapping a quiz item
     opens the attempt detail. Confirm no streaks/unstored metrics appear.
7. **PDFs and quiz source isolation**
   - Verify existing documents list, PDF reading, page navigation/zoom, and document deletion
     still work.
   - Confirm quiz questions come only from deck flashcards and never extract PDF content.
8. **Persian/RTL, English/LTR, themes, and accessibility**
   - Switch system language between English and Persian (فارسی) and verify all labels, digits,
     plurals, RTL/LTR layout, and navigation icons mirror correctly.
   - Check Light and Dark themes and a small-screen/font-scale layout for clipping/overflow.
   - With TalkBack, verify question options have readable state/feedback labels and buttons are
     reachable with content descriptions.
9. **Persistence and upgrade**
   - Force-stop and reopen RecallKit; verify quiz history and statistics persist.
   - Reboot the device and recheck the same persisted data.

## 8. Paths and repository state

- **New debug APK (versionCode 2):**
  `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
- **Preserved Phase 4 APK (versionCode 1):**
  `<downloads-dir>/RecallKit_Phase_4_v0.4.0-vc1_debug.apk`
- **Optional install copy of Phase 4.1 APK:**
  `<downloads-dir>/RecallKit_Phase_4_1_v0.4.0-vc2_debug.apk`
  (14,632,196 bytes, SHA-256
  `0be2dcaead5cf1a9b0b0a1cb48db4d43a63ef10f381228013895f690eb1d6403`)
- **This report (in repo):** `<repo-root>/docs/PHASE_4_1_REPORT.md`
- **External report copy:** `<downloads-dir>/RecallKit_Phase_4_1_Report.md`
- **Branch / commits:** `main`; 0 commits; nothing staged, committed, or pushed. All project
  files remain untracked. No existing report, schema, or APK was overwritten; no Phase 5 work
  was started.
- **Prior reports untouched:** `PHASE_0_REPORT.md`, `PHASE_1_REPORT.md`, `PHASE_2_REPORT.md`,
  `PHASE_3_REPORT.md`, `PHASE_4_REPORT.md`, and `UI_UX_ENHANCEMENT_REPORT.md` retain their
  pre-Phase-4.1 SHA-256 digests.
