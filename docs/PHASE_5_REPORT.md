# RecallKit — Phase 5 Report: Settings & Backup/Restore

**Phase:** 5 — Settings & Backup/Restore
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 23 December 2026

## 1. Executive summary

Phase 5 adds persisted user settings and offline backup/restore on top of the completed Phase 1–4.1
app while preserving all existing features, data, schemas, migrations, reports, and APK artifacts.

- **Version:** `versionName` is **`0.5.0`** and `versionCode` is **`3`** in `app/build.gradle.kts`
  (previously `0.4.0` / `2`).
- **Settings screen:** reachable from the dashboard top-bar settings action (`settings` route),
  with English/Persian language selection, System/Light/Dark theme selection, app version
  `0.5.0`, and Backup/Restore actions using the existing Material 3 design; controls are disabled
  while loading or busy and language/theme persist immediately.
- **Settings persistence:** `androidx.datastore:datastore-preferences:1.3.0` is the only new
  dependency. `DataStoreSettingsRepository` stores `language` (`en`/`fa`) and `theme`
  (`system`/`light`/`dark`) in the app-private `recallkit_settings` Preferences DataStore with
  safe fallbacks. `MainActivity` observes settings and `LocalizedRecallKitTheme` applies locale
  (`en`→LTR, `fa`→RTL), layout direction, resources, and Light/Dark/System theme across the app.
- **Offline backup (SAF only):** exports all seven Room tables (`decks`, `flashcards`,
  `card_review_state`, `review_events`, `documents`, `quiz_attempts`, `quiz_attempt_questions`),
  settings, and every managed PDF binary into a versioned `.rkbak` container with metadata and
  SHA-256 hashes. PDF names, existence, size, SHA-256, and `%PDF-` signature are validated before
  export. No storage, network, or other permission is requested.
- **Offline restore (SAF only):** validates container magic/version/length/hash/trailing data,
  payload schema version, strings/counts/size bounds, metadata, ids/timestamps, referential
  integrity, quiz arithmetic/order/counts, document fields, path safety, and document↔PDF
  name/hash/size consistency (including actual PDF bytes, hash, and `%PDF-` signature). Restore is
  staged privately under `filesDir/backup-staging/<uuid>`; only after explicit confirmation does it
  move the existing PDF directory aside, copy staged PDFs with canonical containment checks,
  replace all Room rows in one `@Transaction`, and replace settings. Any failure/cancellation rolls
  back rows, PDFs, and settings, so original data is preserved and never silently deleted.
  Corrupt/unsupported/traversal archives are rejected with safe error codes that expose no internal
  paths.
- **Database unchanged:** Room schema remains **version 4**. `1.json`–`4.json` and all prior
  migrations are unchanged; `BackupDao` adds read/replace queries only, and there is no
  destructive migration fallback.
- **Tests:** **438 JVM tests passed** (0 failures/errors/skipped) across 38 classes, including 96
  new Phase 5 tests in six new test classes plus settings route assertions. **48 instrumented
  tests compiled** (46 prior + 2 new `BackupDaoIntegrationTest` tests); they were **not executed**
  because no device/emulator/adb is available.
- **Lint:** `:app:lintDebug` completed with **0 errors, 1 warning** (pre-existing
  `GradleDependency` advisory for `activity-compose 1.13.1`), and no other findings.
- **Debug APK:** built and verified as `com.berlin2100.recallkit`, versionName `0.5.0`,
  versionCode `3`, minSdk `26`, targetSdk/compileSdk `37` (37.1 configured), size **15,916,714
  bytes**, SHA-256
  **`80dd17b049cf1222175ceb694c6ff58bdf23de965b9a43d3d788e85970d42355`**, debug-signed with APK
  Signature Scheme v2 verified. The manifest declares **zero permissions**; merged badging shows
  only the AndroidX internal signature-level receiver permission.
- **Preservation:** prior reports/schemas/migrations/APKs were not overwritten or modified. This
  report and an optional APK copy were added to Downloads as new files.
- **Device verification:** no device/emulator/adb or emulator is present locally; no instrumented
  or manual UI/restore execution was performed. Manual steps are provided in Sections 7–8.

No staging, commit, or push was performed, and no Phase 6 work was started.

## 2. Changes in Phase 5

### 2.1 Version and dependency

- `app/build.gradle.kts`: `versionName = "0.5.0"`, `versionCode = 3`.
- `gradle/libs.versions.toml`: added catalog version `datastore = "1.3.0"` and library
  `androidx-datastore-preferences = { group = "androidx.datastore", name =
  "datastore-preferences", version.ref = "datastore" }`.
- `app/build.gradle.kts`: `implementation(libs.androidx.datastore.preferences)`; added
  `bundle { language { enableSplit = false } }` so runtime language switching is safe in App
  Bundles (lint `AppBundleLocaleChanges`).
- All existing dependency versions and toolchain versions are unchanged.

### 2.2 Domain and data additions

- `domain/model/AppSettings.kt` — `AppLanguage` (`en`, `fa`), `AppThemeOption` (`system`,
  `light`, `dark`), `AppSettings`, and safe `fromCode` lookups.
- `domain/model/Backup.kt` — `BackupFormat` (`CONTAINER_VERSION = 1`,
  `DATABASE_SCHEMA_VERSION = 4`, extension `rkbak`, limits: 1 GiB container/payload, 1,000,000
  records per table, 1 MiB string, 100 MiB PDF), `BackupExportTarget`, `BackupImportSource`,
  `BackupSummary`, `BackupError` (`UNREADABLE_TARGET`, `DATABASE_FAILURE`, `MISSING_PDF`,
  `CORRUPTED_PDF`, `METADATA_INVALID`, `WRITE_FAILED`), `BackupResult`, `RestoreError`
  (`UNREADABLE_SOURCE`, `INVALID_FORMAT`, `UNSUPPORTED_VERSION`, `CORRUPTED_ARCHIVE`,
  `INVALID_CONTENT`, `PATH_TRAVERSAL`, `MISSING_PDF`, `PDF_HASH_MISMATCH`, `INVALID_PDF`,
  `STORAGE_FAILURE`, `NOT_PREPARED`, `APPLY_FAILED`), `PreparedRestore`,
  `RestorePreparationResult`, and `RestoreApplyResult`.
- `domain/repository/SettingsRepository.kt` — `observeSettings`, `getSettings`, `setLanguage`,
  `setTheme`, `replaceSettings`.
- `domain/repository/BackupRepository.kt` — `createBackup`, `prepareRestore`, `applyRestore`,
  `cancelRestore`.
- Use cases: `GetSettingsUseCase`, `SetLanguageUseCase`, `SetThemeUseCase`,
  `CreateBackupUseCase`, `PrepareRestoreUseCase`, `ApplyRestoreUseCase`, `CancelRestoreUseCase`.
- `core/database/BackupDao.kt` — deterministic reads of all seven tables, `ABORT` inserts,
  foreign-key-safe deletes, and `@Transaction replaceAll(...)`; exposed through
  `RecallKitDatabase.backupDao()`. No schema/entity/migration changes.
- `data/settings/DataStoreSettingsRepository.kt` — Preferences keys `language` and `theme`;
  unknown codes fall back to the default language and `SYSTEM`; `IOException` on read emits empty
  preferences; writes persist canonical codes.
- `data/backup/BackupPayloadCodec.kt` — pure-Kotlin bounded binary container/payload codec.
  PDFs are streamed in 16 KiB chunks into generated staging names (`staged-NNNNNN.bin`); original
  stored file names are never used as filesystem paths.
- `data/backup/BackupValidator.kt` — structural/referential/quiz/document validation and
  document↔PDF consistency validation.
- `data/backup/BackupRepositoryImpl.kt` — export, private staging/preparation, and confirmed
  apply with rollback on transaction/settings/PDF/cancellation failures.
- `di/AppContainer.kt` — wires the Preferences DataStore `recallkit_settings`, settings
  repository, `initialSettings` (first-run language follows device locale: `fa` → Persian,
  otherwise English), `BackupRepositoryImpl` (`filesDir/documents`,
  `filesDir/backup-staging`, `BuildConfig.VERSION_NAME`), and all settings/backup use cases.

### 2.3 UI, theme, and navigation

- `feature/settings/SettingsViewModel.kt` — immutable `SettingsUiState`
  (`isLoading`, `loadFailed`, `settings`, `appVersion`, `operation`, `pendingRestore`, `notice`),
  `SettingsOperation` (`IDLE`, `EXPORTING`, `PREPARING_RESTORE`, `RESTORING`), and
  `SettingsNotice` types. `canEditSettings` and `canStartBackupOrRestore` require not loading, no
  load failure, idle operation, and no pending restore. Restore only prepares and shows a
  confirmation dialog; `onConfirmRestore` applies, `onCancelRestore` deletes staging. All
  operations guard duplicate taps and map exceptions to safe localized notices.
- `feature/settings/SettingsScreen.kt` and `SettingsDialogs.kt` — Settings UI using existing
  Material 3 components, SAF `CreateDocument`/`OpenDocument` launchers, loading/working states,
  success notices with counts/size, error notices, and the explicit restore confirmation dialog
  showing backup app version and counts.
- `core/ui/LocalizedRecallKitTheme.kt` — uses `LocalConfiguration.current` to build the
  locale-overridden `Configuration` and provides localized `Context`, `Configuration`,
  `Resources`, and `LayoutDirection`; selects `RecallKitTheme(darkTheme = ...)` from
  System/Light/Dark settings.
- `MainActivity.kt` — observes `GetSettingsUseCase()` and wraps `RecallKitApp` in
  `LocalizedRecallKitTheme`.
- `core/navigation/RecallKitRoutes.kt` — added `SETTINGS = "settings"` and `settings()`.
- `DashboardScreen.kt` / `RecallKitApp.kt` / dashboard top bar — settings action with
  `ic_settings.xml`, settings destination, and SettingsViewModel factory. Existing screens and
  navigation remain unchanged.
- `res/values/strings.xml` and `res/values-fa/strings.xml` — matching English/Persian
  settings/backup/restore strings and `xmlns:tools` + `tools:ignore="PluralsCandidate"` on the
  three multi-count summary strings (`settings_backup_success_message`,
  `settings_restore_success_message`, `settings_restore_confirm_summary`).

### 2.4 Backup format and restore safety specification

- **Container:** ASCII magic `RKBK`, big-endian 32-bit version (`1`), 64-bit payload length,
  32-byte SHA-256 of payload, payload bytes. Wrong magic/version/length/hash/truncation/trailing
  bytes are rejected; staged payload output is deleted on failure.
- **Payload:** 32-bit database schema version (`4`), 64-bit creation timestamp, app version
  string, language/theme codes, then the seven Room tables in deterministic order with record
  counts, then PDF records (`storedFileName`, 64-hex `sha256`, `sizeBytes`, bounded raw bytes).
  All counts are ≤ 1,000,000 per table, strings ≤ 1 MiB, PDFs ≤ 100 MiB each, total PDF bytes and
  payload ≤ 1 GiB. Every count/length is checked while reading; trailing payload bytes fail.
- **Archive validation:** format/version/hash/truncation/trailing, UTF-8 strings, bounded
  counts/sizes, supported language/theme codes, positive unique ids/timestamps, non-blank
  titles/questions/answers, referential integrity across all relationships, finite positive ease
  factors, quality `0..5`, quiz percentage arithmetic (`correct * 100 / total` within `1e-6`),
  per-attempt question count/order/correctness consistency, document reading-position validity,
  unique document names/SHA-256s, and safe single-segment file names (no `/`, `\`, NUL, `.`/`..`,
  ≤ 255 chars). PDF records must match documents one-to-one by name/hash/size; extracted bytes
  must match the stated SHA-256, size, and `%PDF-` signature.
- **Staging/apply/rollback:** preparation writes only inside a generated UUID staging directory
  under `filesDir/backup-staging` (ID validated by strict lowercase-UUID regex on apply/cancel);
  rejected preparations delete the staging directory. Applied PDF copies are created only under
  the canonical `filesDir/documents` directory with per-file canonical containment checks and no
  overwriting of existing targets. Current rows/settings are snapshotted before mutation and the
  old documents directory is renamed aside; a failed transaction, settings write, PDF copy, or
  cancellation restores the old rows/settings and old PDF directory. No restore occurs without
  explicit confirmation in the UI. Error surfaces are typed safe codes only.

## 3. Lint results

Final detached run of `:app:lintDebug` completed **BUILD SUCCESSFUL in 16m 25s** with report files
written at 16:52–16:53 local time.

**0 errors, 1 warning, no other findings.** The only warning is the pre-existing dependency
advisory:

| Severity | Location | Issue | Disposition |
|---|---|---|---|
| Warning | `gradle/libs.versions.toml:7` | `GradleDependency` — `activity-compose 1.13.1` available while `1.13.0` is pinned | Kept; dependency upgrades were out of scope, only DataStore Preferences was added |

Phase 5 lint findings that were fixed before the final run:

- `LocalContextConfigurationRead` in `LocalizedRecallKitTheme.kt` — switched to
  `LocalConfiguration.current` when building the localized `Configuration`.
- `AppBundleLocaleChanges` — added `bundle { language { enableSplit = false } }` in
  `app/build.gradle.kts` because the app switches locales at runtime.
- `PluralsCandidate` on the three multi-count success/confirmation summary strings — annotated
  with `tools:ignore="PluralsCandidate"` in both `values/strings.xml` and
  `values-fa/strings.xml` (they are multi-count composite summaries, not single-quantity plurals).

## 4. Verification results

All Gradle verification was run locally on Termux/ARM64 with the documented local-only flags:

```bash
./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug \
  --offline --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain

./gradlew :app:lintDebug \
  --offline --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain
```

### 4.1 JVM tests and instrumented test compilation

- JVM tests: **438 completed, 0 failed, 0 errors, 0 skipped** across 38 test classes (XML results
  in `app/build/test-results/testDebugUnitTest/`).
- Instrumented tests: **48 tests compiled** via `:app:compileDebugAndroidTestKotlin`; **not
  executed** (no device/emulator/adb). `BackupDaoIntegrationTest` adds 2 compile-verified Room
  tests for transactional replacement and rollback.

| Verification area | Result |
|---|---|
| JVM unit tests (`:app:testDebugUnitTest`) | **438 passed**, 0 failures/errors/skipped |
| Instrumented test compilation (`:app:compileDebugAndroidTestKotlin`) | **48 tests compiled**, not executed |
| Android lint (`:app:lintDebug`) | **0 errors, 1 warning**, no other findings |
| Debug APK (`:app:assembleDebug`) | **Built**, versionName `0.5.0`, versionCode `3` |

Phase 5 test classes and counts:

| Test class | Tests | Coverage summary |
|---|---|---|
| `BackupPayloadCodecTest` | 23 | container/payload serialization, limits, version compatibility, corrupted/truncated/trailing payloads, hash mismatch, bad magic/version, unsafe/traversal PDF names, missing PDF bytes, invalid signatures, malformed strings/counts |
| `BackupRepositoryImplTest` | 24 | export success/failure mapping, PDF validation errors, restore preparation success/rejection/cleanup, staging isolation, apply success/rollback on transaction/settings/PDF failure, cancellation rollback, staging ID validation |
| `BackupValidatorTest` | 12 | metadata/ids/references/schedules/reviews/quiz/document constraints, quiz percentage/order/count consistency, PDF consistency |
| `DataStoreSettingsRepositoryTest` | 10 | defaults/codes, invalid value fallback, read/write failures, replace, unknown values, locale default |
| `SettingsAndBackupUseCasesTest` | 7 | settings and backup/restore use-case delegation |
| `SettingsViewModelTest` | 20 | loading/error/retry, guards, language/theme updates and failures, backup/restore state machine, picker failures, confirm/cancel/dismiss, exception mapping |
| `RecallKitRoutesTest` (updated) | 6 | existing routes plus settings route/builder assertions |

The settings JVM tests use an in-memory fake `DataStore<Preferences>` because DataStore core is
Android-bound; production wiring uses the real Preferences DataStore.

### 4.2 APK verification

| Property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **15,916,714 bytes** (~15.18 MiB) |
| SHA-256 | **`80dd17b049cf1222175ceb694c6ff58bdf23de965b9a43d3d788e85970d42355`** |
| Package | `com.berlin2100.recallkit` |
| versionCode / versionName | **`3`** / **`0.5.0`** |
| minSdk / targetSdk / compileSdk | `26` / `37` / `37` (37.1 specified in Gradle) |
| Launchable activity | `com.berlin2100.recallkit.MainActivity` |
| Signing | Debug certificate `C=US, O=Android, CN=Android Debug`; APK Signature Scheme v2 verified (v1/v3/v3.1/v3.2/v4 false); RSA 2048-bit; cert SHA-256 `fb4136287e838ee6c31b15fd55372dd219f0dbdbfa00ff27f35851217a33ce82`; cert SHA-1 `66f43dbf2a6a1e8c28c9d49a1d27761dc0684052`; public key SHA-256 `c851d21bab159ec3b341a4c85e51c0c582613288d8ca0fa0fff52d46d5c8ff2a` |
| Permissions | Manifest declares **zero permissions**; `aapt2 dump badging`/`dump permissions` show only the AndroidX signature-level `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; no storage, internet, or other permissions/features |
| APK copy | `<downloads-dir>/RecallKit_Phase_5_v0.5.0-vc3_debug.apk` (15,916,714 bytes, identical SHA-256 `80dd17b049cf1222175ceb694c6ff58bdf23de965b9a43d3d788e85970d42355`) |

The fresh debug APK was rebuilt after the final source/resource/lint edits.

### 4.3 Room schema, migrations, and resources

- Room schema remains **version 4**; no entity, DAO schema, migration, or database builder change
  was made. `BackupDao` adds queries only.
- Preserved schema digests:
  - `1.json`: `f38f0e729ea0a3366d3bfea831a99be6eaf3097c1b717434df4d6f525a809e99`
  - `2.json`: `608b41646ce8166ecb96d8704c9d4e90e7c4fa95a402ad6efac81c870995c1af`
  - `3.json`: `9dae3ff5ae90dbcd136c2e6228d4b47c0a777aff3087a2225c881d4fba63298b`
  - `4.json`: `2d202ef2109964dda20f611a50c6825e2d17aabe9c5531bbff9abb1071b094a0`
- No destructive migration fallback is used.
- Resource parity: **351 strings + 14 plurals** in each of `values/strings.xml` and
  `values-fa/strings.xml` (365 entries per locale), identical key sets, zero duplicates, no
  missing/extra entries.
- Permissions: `AndroidManifest.xml` still declares no `<uses-permission>` or `<uses-feature>`;
  all SAF file access uses optional user-selected documents without broad storage permission.

### 4.4 Documentation updated

- `README.md` — Phase 5 status, version 0.5.0/vc3, settings/backup format summary, DataStore
  dependency, updated project layout/test counts/coverage and docs link.
- `docs/ARCHITECTURE.md` — settings/backup packages, domain models, DAOs, repositories, use cases,
  format/validation/rollback details, DI/theme/settings presentation, screen/navigation tables,
  tests, and Phase 5 evolution notes.
- `docs/DEVELOPMENT_SETUP.md` — toolchain/dependency note, schema/backup/settings notes, updated
  test counts and compile-only caveats.
- `docs/PHASE_5_REPORT.md` — this report; a separate copy was placed in Downloads without
  overwriting prior files.

## 5. Known limitations

1. **Instrumented tests not executed:** all 48 instrumented tests (including the 2 new
   `BackupDaoIntegrationTest` tests) were compiled only. No device/emulator/working adb exists
   locally, and CI does not run connected tests. Real-device Room replacement/rollback and UI
   behavior remain unverified on-device.
2. **No device UI/SAF verification:** Settings language/theme switching, SAF backup/restore
   pickers, confirmation dialog, and restore on a real device were not executed; no screenshots
   were captured. They are covered by JVM tests, compilation, resource parity, and code review.
3. **No real user data touched:** no destructive restore was executed on real user data or on a
   device. Rollback/restore behavior is verified with JVM fakes and compile-only Room tests.
4. **Lint remaining warning:** the `GradleDependency` advisory for `activity-compose 1.13.1`
   remains because dependency upgrades were out of scope beyond the required DataStore addition.
5. **Debug build only:** only the debug APK was built. It is signed with the same debug
   certificate as prior builds; if Android reports a signature mismatch, do not uninstall or clear
   data — stop and resolve signing first.
6. **No release/CI execution:** the repository remains uncommitted/unpushed, so GitHub Actions has
   not run. No Phase 6 work was started.

## 6. Installation instructions for Android 11 (preserve existing app data)

**Important:** these steps are for the user to run on their Android 11 device. They were **not**
executed in this environment.

### Before installing

- Do **not** uninstall RecallKit and do **not** clear its storage/data.
- The existing app must be `com.berlin2100.recallkit` and the new APK must be signed with the
  same debug certificate for Android to accept an in-place update. If installation fails with a
  signature mismatch, stop and do not uninstall.
- Keep a copy of the APK, for example
  `<downloads-dir>/RecallKit_Phase_5_v0.5.0-vc3_debug.apk`.

### Option A — Install via `adb` from Termux (recommended if `adb` is available)

```bash
adb devices
adb install -r "<downloads-dir>/RecallKit_Phase_5_v0.5.0-vc3_debug.apk"
```

`-r` reinstalls while keeping app data. Because versionCode is `3` (higher than the existing `2`),
this is an update, not a downgrade. Do not use `adb uninstall` or `pm clear`.

### Option B — Install from the Android 11 device directly

1. Copy the new APK to the device (for example to Downloads) and open it with the Files app.
2. If prompted, allow **Install unknown apps** for the Files app, then return to the APK.
3. Tap **Update** / **Install** (not Uninstall). Android should update RecallKit in place because
   versionCode is `3` and package/signing match.
4. If the device shows a signature conflict or is not installed, stop; do not uninstall or clear
   app data.

### After installing (quick confirmation)

- Open **Settings → Apps → RecallKit** and confirm version `0.5.0` (versionCode `3` where shown).
- Launch RecallKit and verify existing decks, flashcards, review history, documents, quiz
  attempts, and settings remain present.

## 7. Manual testing checklist for Android 11

Record pass/fail and any screenshots/notes; these steps are **not yet executed**.

1. **Update and data preservation**
   - Install over the existing build without uninstalling/clearing data.
   - Confirm app launches with all pre-existing decks, flashcards, review state/history, documents,
     quiz history, and stats intact.
2. **Settings navigation and display**
   - Tap the settings action in the dashboard top bar; confirm Settings opens and shows version
     `0.5.0`.
   - Confirm language choices English/فارسی and theme choices System/Light/Dark render with
     selected state and accessible labels, and backup/restore actions are visible.
3. **Language and RTL/LTR**
   - Select English: confirm all labels/resources are English and layout is LTR.
   - Select فارسی: confirm labels switch to Persian, layout mirrors to RTL, screens remain usable,
     and back/chevron/progress visuals mirror correctly.
   - Force-stop and reopen the app: confirm the selected language persists. Switch back if
     desired and confirm it persists too.
4. **Theme**
   - Select System, Light, and Dark; confirm the whole app recolors accordingly (including newly
     opened screens and dialogs) and the choice persists after force-stop/reopen. On a device in
     dark system mode, confirm Light forces a light palette and System follows the system.
5. **Offline backup creation**
   - With some decks/cards/review history, imported PDFs, and quiz attempts present, tap Create
     backup, choose a destination `.rkbak` in Downloads/Documents, and confirm success notice with
     counts and size.
   - Confirm no storage permission dialog appears and the file exists at the chosen SAF location.
   - Optional failure check (only with test data): reject/deny picker or choose an unwritable
     target and confirm a safe error notice appears without crashing or exposing paths.
6. **Restore validation and confirmation**
   - Tap Choose backup file and pick the `.rkbak` created above; confirm a validation step and a
     confirmation dialog showing backup app version and counts.
   - Tap Cancel: confirm staging cleanup and that current data, PDFs, and settings are unchanged.
   - For a corrupt/invalid test file (e.g., truncated copy made in Downloads): confirm it is
     rejected with a safe localized error and current data remains intact.
7. **Confirmed restore**
   - Only after the confirmation dialog, tap Restore and confirm success notice; verify decks,
     flashcards, review history, documents/PDF reading, quiz history, and settings match the
     backed-up state and the app remains usable.
   - Optional: restore the same backup twice to confirm idempotent replacement and no stale PDF
     files; verify PDFs open and render.
8. **Failure/rollback behavior (only with disposable test data)**
   - If practical, test restore against a backup referencing a missing/corrupted PDF or a
     truncated archive and confirm rejection with no loss of current data.
   - Verify existing screens (dashboard, study, review, documents, quiz, statistics) still work
     after backup/restore and after reboot.
9. **Persistence and upgrade**
   - Force-stop/reopen and reboot the device; verify settings and restored data persist.

## 8. Paths and repository state

- **New debug APK (versionCode 3):**
  `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
- **Optional install copy of Phase 5 APK:**
  `<downloads-dir>/RecallKit_Phase_5_v0.5.0-vc3_debug.apk`
  (15,916,714 bytes, SHA-256
  `80dd17b049cf1222175ceb694c6ff58bdf23de965b9a43d3d788e85970d42355`)
- **This report (in repo):** `<repo-root>/docs/PHASE_5_REPORT.md`
- **External report copy:** `<downloads-dir>/RecallKit_Phase_5_Report.md`
- **Branch / commits:** `main`; 0 commits; nothing staged, committed, or pushed. All project
  files remain untracked. No prior report, schema, or APK was overwritten; no Phase 6 work was
  started.
- **Prior artifacts preserved:** Phase 0–4.1 reports and Phase 4/4.1 APKs remain in
  `docs/` and `<downloads-dir>/` unchanged, including
  `<downloads-dir>/RecallKit_Phase_4_1_Report.md` and
  `<downloads-dir>/RecallKit_Phase_4_1_v0.4.0-vc2_debug.apk`.
