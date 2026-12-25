# RecallKit — Phase 7 Report: Stability & Crash Investigation

**Phase:** 7 — Stability & Crash Investigation
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 24 December 2026

## 1. Executive summary

Phase 7 investigated two reported crashes in the v0.6.0 build — tapping **Documents** and
tapping **Settings** both crashed immediately — and fixed their shared root cause without changing
the UI, architecture, Room schema, migrations, permissions, or dependencies.

- **Version:** `versionName` is **`0.7.0`** and `versionCode` is **`5`** in
  `app/build.gradle.kts` (previously `0.6.0` / `4`).
- **Separate investigations, shared cause:** Documents and Settings were traced independently.
  - **Documents:** `DocumentListScreen` unconditionally calls
    `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())` at the top of
    composition. The crash occurred during composition before state, loading, ViewModel, Room,
    document file-store, or PDF code ran.
  - **Settings:** `SettingsScreen` unconditionally creates two launchers at the top of composition
    (`CreateDocument("application/octet-stream")` and `OpenDocument()`). The first launcher
    triggered the same failure before the Settings UI, settings loading, backup, or restore code
    ran.
  - **Shared failure:** `LocalizedRecallKitTheme` replaced `LocalContext` with
    `baseContext.createConfigurationContext(configuration)`, which is a detached context, not a
    `ContextWrapper` around `MainActivity`. In `activity-compose 1.13.0`,
    `LocalActivityResultRegistryOwner.current` falls back to walking `LocalContext`'s
    `ContextWrapper` chain for an `ActivityResultRegistryOwner`; it found `null`, and
    `rememberLauncherForActivityResult` threw
    `IllegalStateException: No ActivityResultRegistryOwner was provided via LocalActivityResultRegistryOwner`.
- **Fix:** `LocalizedRecallKitTheme` now resolves the nearest `ActivityResultRegistryOwner` from the
  original `baseContext` wrapper chain before overriding `LocalContext`, then explicitly provides
  it via `LocalActivityResultRegistryOwner` around `RecallKitTheme`. Localized resources,
  configuration, layout direction, and theme selection are unchanged.
- **Shared-code audit:** Documents and Settings are the only application screens using
  `rememberLauncherForActivityResult`. Quiz Center and all other screens do not perform the
  affected owner lookup, which explains why they were not affected by this crash.
- **Tests:** **499 JVM tests passed** (0 failures/errors/skipped) across 44 classes, including 4
  new `LocalizedRecallKitThemeTest` regression tests. **56 instrumented tests in 9 classes
  compiled** (including 1 new compile-verified `LocalizedRecallKitThemeInstrumentedTest`); they
  were **not executed** because no device/emulator/working `adb` is available.
- **Lint:** `:app:lintDebug` completed with **0 errors, 1 warning** (the pre-existing
  `GradleDependency` advisory for `activity-compose 1.13.1`) and no other findings.
- **Preservation:** Room schema remains **version 4**; `1.json`–`4.json`, all migrations, resource
  parity (385 strings + 15 plurals per locale), permissions, and dependencies are unchanged. No
  prior report or APK was overwritten.
- **Debug APK:** built and verified as `com.berlin2100.recallkit`, versionName `0.7.0`,
  versionCode `5`, minSdk `26`, targetSdk/compileSdk `37` (37.1 configured), size
  **15,821,758 bytes**, SHA-256
  **`f4b3b3dd03c619ff3ae63c1868c576e9a3ee5b3bd0b6efef96658a838f5655a2`**,
  debug-signed with APK Signature Scheme v2 verified.
- **Verification limitation:** the crash fix is supported by source and library-bytecode analysis,
  JVM regression tests, and compilation, but it has **not been confirmed by launching the app on
  a device**. See Section 5.

No staging, commit, or push was performed. This report and an optional APK copy were added to
Downloads as new files, preserving all Phase 0–6 artifacts.

## 2. Crash investigation

### 2.1 Documents crash

- **Entry path:** Dashboard Documents action → `Documents` route → `DocumentListScreen` →
  `DocumentListViewModel` / document use cases / `DocumentRepositoryImpl` / Room + managed PDF file
  store.
- **Crash point:** `DocumentListScreen` calls
  `rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocument())`
  unconditionally at the top of the composable, before the screen state, loading, library list,
  or import/delete callbacks are used.
- **What was ruled out:** The ViewModel, `GetDocumentsUseCase`, `DocumentRepositoryImpl`,
  `DocumentDao`, `ManagedDocumentFileStore`, and `AppContainer` wiring were inspected. None of
  them runs before the launcher creation during composition, and their JVM tests remain green.
  The crash was not a Room, DataStore, file, PDF, or document-import failure.
- **Library behavior:** In `activity-compose 1.13.0` bytecode,
  `rememberLauncherForActivityResult` reads `LocalActivityResultRegistryOwner.current`;
  `LocalActivityResultRegistryOwner` first checks its composition local (not provided by the app)
  and then walks the current `LocalContext` as a `ContextWrapper` chain looking for an
  `ActivityResultRegistryOwner`. The localized theme's `createConfigurationContext` context is not
  a wrapper around the Activity, so the lookup returned `null`. The library then calls
  `checkNotNull(...)` and throws the `IllegalStateException` immediately during composition.

### 2.2 Settings crash

- **Entry path:** Dashboard/route → `Settings` → `SettingsScreen` → `SettingsViewModel` /
  settings use cases / `DataStoreSettingsRepository` / backup/restore use cases and
  `BackupRepositoryImpl`.
- **Crash point:** `SettingsScreen` unconditionally creates two launchers at the top of
  composition: `rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream"))`
  and `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())`. The first
  launcher executes the same owner lookup and fails before any Settings content, settings loading,
  version display, language/theme selection, or backup/restore operation is composed or invoked.
- **What was ruled out:** `SettingsViewModel`, `DataStoreSettingsRepository`, backup/restore use
  cases, `BackupRepositoryImpl`, formatting helpers, and DI wiring were inspected and are not
  reached before the launcher-creation throw. The crash was not caused by DataStore, backup
  files, restore validation, or Formatter code.
- **Convergence:** The independent Settings trace reached the exact same failure in
  `LocalizedRecallKitTheme`, confirming a shared root cause rather than two feature-specific bugs.

### 2.3 Why the root cause is deterministic

The failure follows from ordinary composition order and library code, not from user data or
timing:

1. `MainActivity` wraps the app in `LocalizedRecallKitTheme`.
2. `LocalizedRecallKitTheme` replaces `LocalContext` with `baseContext.createConfigurationContext(configuration)`.
3. A screen with a launcher calls `rememberLauncherForActivityResult` during composition.
4. `LocalActivityResultRegistryOwner.current` finds no directly provided composition local and
   walks the replaced `LocalContext`; the detached context yields `null`.
5. `rememberLauncherForActivityResult` rejects `null` with `IllegalStateException`.

## 3. Fix and regression coverage

### 3.1 Fix in `LocalizedRecallKitTheme.kt`

- Before replacing `LocalContext`, the theme captures the original `baseContext` and resolves:
  `activityResultRegistryOwner = remember(baseContext) { baseContext.findActivityResultRegistryOwner() }`.
- Inside the existing `CompositionLocalProvider` for the localized context/config/resources/
  direction, when the resolved owner is non-null, the theme wraps `RecallKitTheme` in
  `CompositionLocalProvider(LocalActivityResultRegistryOwner provides activityResultRegistryOwner)`.
- Added internal helpers:
  - `Context.findActivityResultRegistryOwner()` walks `ContextWrapper.baseContext` from the
    original context.
  - `findOwnerInWrapperChain(...)` performs the bounded typed owner lookup and tolerates
    `null`/missing chains.
- The localized `Context`, `Configuration`, `Resources`, `LayoutDirection`, `Locale.getDefault()`
  handling, theme selection, and all screen UI/architecture are unchanged. The fix uses only
  existing `activity-compose` APIs and adds no dependency.

### 3.2 Shared-code and Quiz Center audit

- Application-wide search found `rememberLauncherForActivityResult` only in
  `feature/documents/DocumentListScreen.kt` and `feature/settings/SettingsScreen.kt`.
- Quiz Center (and quiz session/history/attempt detail) does not use activity-result launchers or
  the affected owner lookup. All other screens were checked and do not rely on
  `rememberLauncherForActivityResult`.
- Back handling uses `LocalOnBackPressedDispatcherOwner`, whose fallback lookup goes through
  `LocalView`/the ViewTree rather than only the replaced `LocalContext`, so those screens were not
  exposed to this failure. No other shared screen code was changed.

### 3.3 Tests added

- **JVM regression tests:** `app/src/test/java/com/berlin2100/recallkit/core/ui/LocalizedRecallKitThemeTest.kt`
  with 4 tests:
  - `returnsOwnerWhenContextItselfIsOwner`
  - `returnsOwnerFromWrappedBaseContextChain`
  - `returnsNullWhenWrapperChainHasNoOwner`
  - `genericLookupHandlesNullStartAndMissingOwner`
- **Instrumentation regression test (compile-verified only):**
  `app/src/androidTest/java/com/berlin2100/recallkit/core/ui/LocalizedRecallKitThemeInstrumentedTest.kt`
  composes `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())` inside
  `LocalizedRecallKitTheme` in a test `ComponentActivity`, asserts the launcher composition
  succeeded, and checks the observed owner matches the Activity. The test activity is declared in
  the new `app/src/androidTest/AndroidManifest.xml`. It was compiled by
  `:app:compileDebugAndroidTestKotlin` but not executed because no device/emulator/adb is
  available locally.

### 3.4 Version change

- `app/build.gradle.kts`: `versionCode = 5`, `versionName = "0.7.0"`.
- No dependency, Gradle plugin, SDK, manifest permission, Room schema, or migration change.

## 4. Verification results

Gradle verification ran locally on Termux/ARM64 with the documented local-only flags:

```bash
./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug \
  :app:lintDebug --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain
```

The combined run completed **BUILD SUCCESSFUL**.

| Verification area | Result |
|---|---|
| JVM unit tests (`:app:testDebugUnitTest`) | **499 passed**, 0 failures/errors/skipped, 44 classes |
| Instrumented test compilation (`:app:compileDebugAndroidTestKotlin`) | **56 tests in 9 classes compiled**, not executed |
| Android lint (`:app:lintDebug`) | **0 errors, 1 warning**, no other findings |
| Debug APK (`:app:assembleDebug`) | **Built**, versionName `0.7.0`, versionCode `5` |

### 4.1 Lint

| Severity | Location | Issue | Disposition |
|---|---|---|---|
| Warning | `gradle/libs.versions.toml:7` | `GradleDependency` — `activity-compose 1.13.1` available while `1.13.0` is pinned | Kept; dependency upgrades are out of scope |

No lint errors or other warnings were reported.

### 4.2 APK verification

| Property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **15,821,758 bytes** |
| SHA-256 | **`f4b3b3dd03c619ff3ae63c1868c576e9a3ee5b3bd0b6efef96658a838f5655a2`** |
| Package | `com.berlin2100.recallkit` |
| versionCode / versionName | **`5`** / **`0.7.0`** |
| minSdk / targetSdk / compileSdk | `26` / `37` / `37` (37.1 configured in Gradle) |
| Launchable activity | `com.berlin2100.recallkit.MainActivity` |
| Signing | Debug certificate `C=US, O=Android, CN=Android Debug`; APK Signature Scheme v2 verified (v1/v3/v3.1/v3.2/v4 false); RSA 2048-bit; cert SHA-256 `fb4136287e838ee6c31b15fd55372dd219f0dbdbfa00ff27f35851217a33ce82`; cert SHA-1 `66f43dbf2a6a1e8c28c9d49a1d27761dc0684052`; public key SHA-256 `c851d21bab159ec3b341a4c85e51c0c582613288d8ca0fa0fff52d46d5c8ff2a` |
| Permissions | Manifest declares **zero permissions/features**; `aapt2 dump badging`/`dump permissions` show only the AndroidX signature-level `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` and implicit `android.hardware.faketouch`; no storage, internet, or other permissions |
| APK copy | `<downloads-dir>/RecallKit_Phase_7_v0.7.0-vc5_debug.apk` (15,821,758 bytes, identical SHA-256 `f4b3b3dd03c619ff3ae63c1868c576e9a3ee5b3bd0b6efef96658a838f5655a2`) |

### 4.3 Room schema, migrations, and resources preserved

- Room schema remains **version 4**; no entity, DAO, migration, index, or database builder change
  was made. No destructive migration fallback is used.
- Preserved schema digests:
  - `1.json`: `f38f0e729ea0a3366d3bfea831a99be6eaf3097c1b717434df4d6f525a809e99`
  - `2.json`: `608b41646ce8166ecb96d8704c9d4e90e7c4fa95a402ad6efac81c870995c1af`
  - `3.json`: `9dae3ff5ae90dbcd136c2e6228d4b47c0a777aff3087a2225c881d4fba63298b`
  - `4.json`: `2d202ef2109964dda20f611a50c6825e2d17aabe9c5531bbff9abb1071b094a0`
- Resource parity: **385 strings + 15 plurals** in each of `values/strings.xml` and
  `values-fa/strings.xml` (400 entries per locale), identical sorted key sets, zero duplicates.

### 4.4 Documentation updated

- `README.md` — Phase 7 status, version 0.7.0/vc5, crash-fix summary, test counts, layout, and
  report link.
- `docs/ARCHITECTURE.md` — Phase 7 status/package state, `LocalizedRecallKitTheme` owner-
  preservation rule, testing counts/coverage, and Phase 7 delivered evolution.
- `docs/DEVELOPMENT_SETUP.md` — Phase 7 compile-only test notes/counts, schema/dependency notes,
  and device-verification caveat.
- `docs/PHASE_7_REPORT.md` — this report; a separate copy was placed in Downloads without
  overwriting prior files.

## 5. Known limitations

1. **On-device crash fix not yet confirmed:** no device/emulator or working `adb` is available
   locally, so the v0.7.0 APK could not be installed and manually launched on device. Device crash
   logs for v0.6.0 were also unavailable in this environment (`logcat` did not contain a captured
   RecallKit crash trace). The root cause is deterministic from the app source and the
   `activity-compose 1.13.0` bytecode, and the JVM regression tests prove the owner-resolution
   logic, but final confirmation requires tapping Documents and Settings on a device (checklist
   below).
2. **Instrumented tests not executed:** all 56 instrumented tests, including
   `LocalizedRecallKitThemeInstrumentedTest`, were compiled only. Real-device Room, SAF, PDF, and
   Compose instrumentation behavior remain unverified on-device.
3. **No UI/manual verification:** localized text, RTL/LTR, Light/Dark, Documents import/delete,
   Settings backup/restore, and all other screens were not manually exercised on a device after
   the fix; no screenshots were captured. The fix intentionally preserves all theme/UI behavior.
4. **No real user data touched:** no migration or destructive database operation was run on real
   user data; schema version 4 and prior migrations are unchanged.
5. **Debug build only:** only the debug APK was built. It uses the same debug signing certificate
   as prior builds; if Android reports a signature mismatch, stop — do not uninstall or clear app
   data.
6. **No release/CI execution:** the repository remains uncommitted/unpushed, so GitHub Actions
   has not run.

## 6. Installation instructions for Android 11 (preserve existing app data)

**Important:** these steps are for the user to run on their Android 11 device. They were **not**
executed in this environment.

### Before installing

- Do **not** uninstall RecallKit and do **not** clear its storage/data.
- The existing app must be `com.berlin2100.recallkit` and the new APK must be signed with the same
  debug certificate for Android to accept an in-place update. If installation fails with a
  signature mismatch, stop and do not uninstall.
- Keep a copy of the APK, for example
  `<downloads-dir>/RecallKit_Phase_7_v0.7.0-vc5_debug.apk`.

### Option A — Install via `adb` from Termux (recommended if `adb` is available)

```bash
adb devices
adb install -r "<downloads-dir>/RecallKit_Phase_7_v0.7.0-vc5_debug.apk"
```

`-r` reinstalls while keeping app data. Because versionCode is `5` (higher than the existing `4`),
this is an update, not a downgrade. Do not use `adb uninstall` or `pm clear`.

### Option B — Install from the Android 11 device directly

1. Copy the new APK to the device (for example to Downloads) and open it with the Files app.
2. If prompted, allow **Install unknown apps** for the Files app, then return to the APK.
3. Tap **Update** / **Install** (not Uninstall). Android should update RecallKit in place because
   versionCode is `5` and package/signing match.
4. If the device shows a signature conflict or is not installed, stop; do not uninstall or clear
   app data.

### After installing (quick confirmation)

- Open **Settings → Apps → RecallKit** and confirm version `0.7.0` (versionCode `5` where shown).
- Launch RecallKit and verify existing decks, flashcards, review history, documents, quiz
  attempts, and settings remain present.

## 7. Manual testing checklist for Android 11

Record pass/fail and any screenshots/notes; these steps are **not yet executed**.

1. **Update and data preservation**
   - Install over the existing build without uninstalling/clearing data.
   - Confirm app launches with all pre-existing decks, flashcards, review state/history,
     documents, quiz history, and stats intact.
2. **Previously crashing Documents screen**
   - Tap **Documents** from the Dashboard; confirm the Documents library opens instead of
     crashing, with existing documents, empty/loading/error states as applicable.
   - Tap Import PDF, confirm the system document picker opens, cancel it, and confirm the app
     returns to Documents without crashing; optionally import a small PDF and verify it appears,
     opens in the reader, and can be deleted with confirmation.
3. **Previously crashing Settings screen**
   - Open **Settings** from the Dashboard; confirm the Settings screen opens instead of crashing
     and shows language, theme, version `0.7.0`, and Backup/Restore actions.
   - Tap Create backup; confirm the system file picker opens and cancel; optionally create a
     disposable backup and confirm the success notice.
   - Tap Restore backup; confirm the picker opens and cancel; optionally select a disposable
     backup and confirm the confirmation dialog appears, cancel safely, and verify existing data
     remains intact.
4. **Theme and language regression**
   - Switch English/Persian and System/Light/Dark; confirm localized text, RTL/LTR layout, and
     themes still apply, and choices persist after force-stop/reopen.
   - With Persian selected, reopen Documents and Settings and confirm both still open and are RTL.
5. **Other screens regression**
   - Verify Dashboard, Decks, Flashcard editor, Study, Review queue/session/history, Quiz Center,
     Quiz history, Statistics, and Search still open and behave as before.
6. **Storage/permission regression**
   - Confirm no new runtime permission prompt appears on launch or when opening Documents/Settings.

## 8. Paths and repository state

- **New debug APK (versionCode 5):**
  `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
- **Optional install copy of Phase 7 APK:**
  `<downloads-dir>/RecallKit_Phase_7_v0.7.0-vc5_debug.apk`
  (15,821,758 bytes, SHA-256
  `f4b3b3dd03c619ff3ae63c1868c576e9a3ee5b3bd0b6efef96658a838f5655a2`)
- **This report (in repo):** `<repo-root>/docs/PHASE_7_REPORT.md`
- **External report copy:** `<downloads-dir>/RecallKit_Phase_7_Report.md`
- **Branch / commits:** `main`; 0 commits; nothing staged, committed, or pushed. All project files
  remain untracked. No prior report, schema, migration, or APK was overwritten.
- **Prior artifacts preserved:** Phase 0–6 reports and Phase 4/4.1/5/6 APKs remain in `docs/` and
  `<downloads-dir>/` unchanged, including
  `<downloads-dir>/RecallKit_Phase_6_Report.md` and
  `<downloads-dir>/RecallKit_Phase_6_v0.6.0-vc4_debug.apk`.
