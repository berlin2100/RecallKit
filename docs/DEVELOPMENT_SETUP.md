# Development Setup

This guide covers the toolchain, Android SDK packages, build commands, and environment-specific
notes for RecallKit.

## Toolchain baseline

| Tool | Version | Notes |
|---|---|---|
| JDK | 17 | CI uses Eclipse Temurin 17. AGP 9.5 requires JDK 17. |
| Gradle | 9.9.4 | Provided by the wrapper (`./gradlew`); pinned with SHA-256 verification. |
| Android Gradle Plugin | 9.5.3 | Declared in `gradle/libs.versions.toml`. |
| Kotlin | 2.5.0 | Built-in Kotlin from AGP + Compose compiler plugin 2.5.0. |
| KSP | 2.3.16 | Room annotation processing; compatible with AGP 9 built-in Kotlin. |
| Room | 2.8.5 | Runtime + compiler; schema export enabled. |
| DataStore Preferences | 1.3.0 | Persisted settings (`recallkit_settings`); added in Phase 5. |
| Navigation Compose | 2.10.2 | Stable route patterns and `NavHost`. |
| Lifecycle | 2.11.1 | `runtime-ktx`, `runtime-compose`, `viewmodel-compose`. |
| Android SDK Platform | 37.1 | Package `platforms;android-37.1`. |
| Android SDK Build-Tools | 37.0.0 | Package `build-tools;37.0.0`. |
| Git | Any recent version | Tested with Git 2.56.1. |

No standalone Gradle, Kotlin compiler, or Android Studio installation is required to build from the
command line.

## Android SDK setup

Install the exact SDK packages the build declares:

```bash
sdkmanager "platforms;android-37.1" "build-tools;37.0.0"
```

If licenses have not been accepted on that machine and you agree to them:

```bash
yes | sdkmanager --licenses
```

Point Gradle at the SDK using either an environment variable or an untracked `local.properties`:

```properties
# local.properties (ignored by Git)
sdk.dir=/absolute/path/to/Android/Sdk
```

or:

```bash
export ANDROID_HOME=/absolute/path/to/Android/Sdk
```

CI installs `platform-tools`, `platforms;android-37.1`, and `build-tools;37.0.0` automatically
(see `.github/workflows/android-ci.yml`).

## Build and verification commands

Run from the repository root:

```bash
./gradlew lintDebug            # Android lint (report: app/build/reports/lint-results-debug.html)
./gradlew testDebugUnitTest    # JVM unit tests (report: app/build/reports/tests/testDebugUnitTest/)
./gradlew assembleDebug        # Debug APK (output: app/build/outputs/apk/debug/app-debug.apk)
```

These are the same three verification steps GitHub Actions runs. You can also combine them in one
invocation: `./gradlew lintDebug testDebugUnitTest assembleDebug`.

### Latest local verification (Phase 9)

- **JVM unit tests:** 510 passed across 46 classes (0 failures, 0 errors, 0 skipped).
- **Instrumented tests:** 56 tests in 9 classes compiled with
  `:app:compileDebugAndroidTestKotlin` but were **not executed** (no device/emulator/adb).
- **Android lint:** 0 errors, 0 hints, 1 existing dependency-update warning
  (`GradleDependency` for `activity-compose` 1.13.0 → 1.13.1).
- **Debug build:** `:app:assembleDebug` succeeded and produced a signed debug APK
  (versionName `0.8.0`, versionCode `6`).
- **Physical device:** the Phase 9 startup animation has **not yet been verified on a physical
  device**; visual appearance, timing feel, RTL, and Light/Dark rendering remain unverified on
  hardware.

The Room instrumented tests live in `app/src/androidTest`. They can be compiled without a device:

```bash
./gradlew :app:compileDebugAndroidTestKotlin
```

Executing them requires an emulator or physical device:

```bash
./gradlew :app:connectedDebugAndroidTest
```

The current Termux/ARM64 environment has no working `adb` or emulator, and CI has no connected-test
step, so the 56 instrumented tests are **compile-verified only** in the Phase 9 baseline. The
instrumented tests under `app/src/androidTest` include Room CRUD/foreign-key/
cascade checks, the explicit version 1 → 2, 2 → 3, and 3 → 4 migrations (and full 1 → 4 chain)
from real SQLite files, transactional rollback, review/document/quiz persistence, quiz
uniqueness/foreign-key set-null/cascade behavior, statistics aggregation, document uniqueness
constraints, Android `PdfRenderer` session/rendering/error/resource behavior, Phase 5
`BackupDao.replaceAll` transactional replacement/rollback, Phase 6
`SearchOrganizationRoomIntegrationTest` (7 tests for real SQLite search, LIKE escaping,
global/in-deck scoping, Persian partial matches, and the deck-card schedule/history projection),
and Phase 7 `LocalizedRecallKitThemeInstrumentedTest` (1 test composing
`rememberLauncherForActivityResult` inside `LocalizedRecallKitTheme` in a manifest-registered test
`ComponentActivity`); they compile locally and must be executed on a device/emulator with
`connectedDebugAndroidTest`. The Phase 9 JVM run passed 510 tests, including the Phase 7
`LocalizedRecallKitThemeTest` owner-lookup regression tests and the Phase 9
`StartupAnimationStateTest`/`StartupAnimationSpecTest` startup-animation tests. Real-device PDFs,
UI/UX visual checks, RTL/Persian rendering, and screenshots require a device/emulator, which the
current Termux environment does not have. The Phase 8 Question Generator feature and its
`QuestionBankDatabase` were removed; legacy on-device `recallkit_questions.db` files are left
untouched and are no longer created or opened.

Useful diagnostics:

```bash
./gradlew --version            # Gradle, JVM, OS versions
./gradlew help --task lintDebug
./gradlew :app:tasks --all
```

Do not invoke a system `gradle` command; always use the wrapper so the pinned distribution and its
checksum are enforced.

## Room schema and migrations

- The database is `RecallKitDatabase` (`recallkit.db`), currently version 4:
  - Version 1: `decks` and `flashcards`.
  - Version 2: adds `card_review_state` (SM-2 per-card schedule) and `review_events`
    (append-only review history), both with `ON DELETE CASCADE` foreign keys to `flashcards`.
  - Version 3: adds `documents` metadata (title, managed file name, SHA-256, size, page count,
    reading position/timestamps) with unique indices on `sha256` and `storedFileName` and an index
    on `importedAt`. PDF binaries remain in `filesDir/documents`, separate from Room.
  - Version 4: adds `quiz_attempts` (nullable deck reference with `SET NULL`, deck title snapshot,
    start/completion timestamps, totals, percentage; indices on `deckId` and `completedAt`) and
    `quiz_attempt_questions` (attempt reference with `ON DELETE CASCADE`, nullable flashcard
    reference with `SET NULL`, order index, option snapshots, correct/selected indices and answers,
    correctness; indices on `attemptId`/`flashcardId` and unique `(attemptId, orderIndex)`).
- KSP exports schemas to
  `app/schemas/com.berlin2100.recallkit.core.database.RecallKitDatabase/` (`1.json`, `2.json`, and
  `3.json` are preserved unchanged; `4.json` is the current schema, unchanged in Phases 5–8 and
  the Phase 8 removal).
- Phase 6 adds no database schema version, entity, index, or migration: `SearchDao` adds only
  read-only `LIKE ... ESCAPE '\'` queries (escaped by `SearchRepositoryImpl`) and
  `FlashcardDao.observeDeckCards` adds a read-only `LEFT JOIN card_review_state` +
  `EXISTS(review_events)` projection under the existing schema version 4. No SQLite index was
  added because leading-wildcard substring search (`%query%`) cannot use a B-tree index and the
  existing lookups cover the joins. Room schema hashes for `1.json`–`4.json` remain unchanged and
  the no-destructive-fallback builder is untouched.
- Phase 7 changes no database schema, entity, DAO, migration, index, or builder: it is a UI/theme
  owner-preservation fix in `LocalizedRecallKitTheme.kt` plus tests. Schema remains version 4,
  `1.json`–`4.json` digests are unchanged, and no destructive fallback exists.
- Phase 8 removal leaves `RecallKitDatabase` untouched at **version 4** (all `1.json`–`4.json`
  digests, migrations, and the no-destructive-fallback builder unchanged). The Phase 8
  `QuestionBankDatabase` code and schema export were removed, so the app no longer creates or
  opens `recallkit_questions.db`. Any existing file of that name on a device is left untouched on
  disk (not deleted, not migrated, and app data is not cleared); it is simply no longer used.
  The `.rkbak` backup/restore format and `BackupDao` are unchanged.
- Phase 5 adds no database schema version or migration: `BackupDao` only adds read/replace queries
  under the existing schema version 4. Backups are versioned separately by the `.rkbak` container
  (`RKBK`, version `1`) and payload database schema version (`4`); unsupported versions are
  rejected, and restore replaces rows inside one Room transaction with PDF/settings rollback.
- Settings are persisted with DataStore Preferences in the app-private file
  `recallkit_settings.preferences_pb` (keys `language` = `en`/`fa`, `theme` = `system`/`light`/
  `dark`), not in Room. `bundle { language { enableSplit = false } }` is set because the in-app
  language selector changes locales at runtime.
- `core/database/RecallKitMigrations.kt` holds explicit migrations. `MIGRATION_1_2` creates the new
  tables/indices and backfills an initial schedule for every existing flashcard (`0` repetitions,
  `0`-day interval, ease factor `2.5`, due at `createdAt`, `lastReviewedAt = NULL`,
  `updatedAt = createdAt`) without modifying decks or cards. `MIGRATION_2_3` creates the
  `documents` table and its indices without touching existing decks, cards, schedules, or history.
  `MIGRATION_3_4` creates `quiz_attempts` and `quiz_attempt_questions` and their indices without
  touching any earlier tables or data.
- Keep exported schemas in source control. When changing entities:
  1. Bump `@Database(version = ...)`.
  2. Add the new schema JSON generated by the build.
  3. Add an explicit `Migration` to `RecallKitMigrations` and expose it through
     `RecallKitDatabase.MIGRATIONS`.
  4. Add or update migration tests (see `RecallKitMigrationTest` in `app/src/androidTest`).
- The production builder intentionally does **not** use `fallbackToDestructiveMigration()`. A
  missing migration must fail rather than delete user data.

## CI workflow

`.github/workflows/android-ci.yml`:

- Triggers on pushes to `main`, pull requests, and `workflow_dispatch`.
- Runs on `ubuntu-latest` with read-only repository permissions (`contents: read`) and no secrets.
- Checks out the repository with `persist-credentials: false`; all actions are pinned to reviewed
  full commit SHAs with version comments (hardened in Phase 10.2).
- Uses `actions/checkout`, `actions/setup-java` (Temurin 17), `gradle/actions/setup-gradle`,
  `android-actions/setup-android` (`platform-tools platforms;android-37.1 build-tools;37.0.0`),
  and `actions/upload-artifact` for the debug APK (retention 14 days, failure if missing).
- Runs lint, unit tests, and the debug build; uploads `recallkit-debug-apk`.
- Does not run `connectedDebugAndroidTest`; no emulator is configured.

No commit or push has been performed yet, so the first workflow run happens only after the
repository is committed and pushed to GitHub and a trigger matches. The workflow has **not been
executed** and does not run instrumented tests.

## Local development on Termux / ARM64 Android

RecallKit was developed on an ARM64 Android device running Termux. That environment is useful for
editing and quick checks, but it has caveats:

1. **Java-based tools work; x86_64 host binaries do not.** `java`, `javac`, the Gradle wrapper,
   `sdkmanager` (a shell script that runs Java), Gradle, and the Kotlin compiler run fine. Native
   tools shipped in `build-tools` and `platform-tools` (for example `aapt2`, `adb`, `fastboot`) are
   x86_64 Linux binaries and fail with `cannot execute binary file: Exec format error` on ARM64.
2. **SDK location on the development device.** The SDK lives at `~/Android`, with `sdk.dir` set
   accordingly in the untracked `local.properties`. Other environments should use their own path.
3. **Verified local override for `aapt2`.** For local verification only, the Termux `aapt2`
   package (`aarch64`, package version `16.0.0.4-4`, reporting itself as
   `Android Asset Packaging Tool (aapt) 2.20-android-16.0.0_r4`) can be passed to AGP explicitly:

   ```bash
   ./gradlew assembleDebug \
     -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2"
   ```

   Do **not** add this override to `gradle.properties` or any committed file. GitHub-hosted x86_64
   runners use the official `aapt2` artifact resolved by AGP. The Termux override is a local
   verification workaround, not a project dependency.
4. **Tight memory and CPU.** On a 3.8 GB RAM Android device, Gradle daemons plus the Kotlin daemon
   can trigger Android's low-memory killer. For local builds use a single-use Gradle process,
   in-process Kotlin compilation, and a smaller heap:

   ```bash
   ./gradlew assembleDebug --no-daemon \
     -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
     -Pkotlin.compiler.execution.strategy=in-process \
     -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8"
   ```

   These flags are local mitigations, not part of the committed build configuration.
5. **No emulator or device tests.** The Termux device has no usable `adb`/emulator, and CI does not
   run instrumentation. Room, migration, backup-DAO, search/organization, and theme owner-lookup
   instrumented tests in `app/src/androidTest` (56 tests) are compiled with
   `:app:compileDebugAndroidTestKotlin` but not executed locally. Do not report them as executed
   without a device/emulator run. Likewise, the Phase 7 Documents/Settings crash fix, launcher
   flows, search/organization UI flows, SAF backup/restore, PDF import/reading UI, and settings UI
   flows were not manually executed on a device; the crash fix is supported by source/API
   bytecode analysis, JVM regression tests, and compilation, and still needs final on-device
   confirmation. The Phase 9 startup overlay timeline/state is covered by JVM unit tests and
   compilation; its visual appearance, timing feel, and RTL/Light/Dark rendering were not
   manually verified on a physical device.
6. **KSP and Room compile locally.** KSP 2.3.16 runs through AGP's built-in Kotlin compilation and
   generates the Room implementation and schema JSON. If a build stops after `kspDebugKotlin`,
   inspect the reported Room/KSP error before changing dependency versions.
7. **Use GitHub Actions as the authoritative environment.** Builds on this device pass but are
   slow (minutes per task). Treat the first successful GitHub Actions run as the authoritative
   confirmation of the CI configuration.

## Dependency and version update policy

- Update versions in `gradle/libs.versions.toml`; update Gradle in
  `gradle/wrapper/gradle-wrapper.properties` (including `distributionSha256Sum`).
- Before merging an upgrade, check compatibility: AGP ↔ Gradle minimum/default version,
  AGP ↔ JDK, library AAR metadata (`minCompileSdk`, `minCompileMinorSdk`,
  `minAndroidGradlePluginVersion`) ↔ `compileSdk`, Kotlin ↔ Compose compiler plugin, and
  Kotlin ↔ KSP.
- Room 2.8.5 uses KSP for annotation processing. Do not add KAPT; AGP 9's built-in Kotlin setup and
  KSP are sufficient.
- `room-ktx` is intentionally absent. In Room 2.8.5 it is an empty marker artifact; Flow and
  `suspend` DAO support are provided by `room-runtime`.
- After an upgrade run `./gradlew lintDebug testDebugUnitTest assembleDebug` and let CI confirm.
  Also run `:app:compileDebugAndroidTestKotlin` when instrumented sources change.
- Keep dependencies minimal. Do not add libraries for future phases before those phases start.
  Phase 5 added only `androidx.datastore:datastore-preferences:1.3.0` for settings persistence;
  its transitive artifacts must be cached for offline local builds. Phase 6 added no dependency:
  search uses Room/SQLite and Compose, and organization uses pure Kotlin. Phase 7 added no
  dependency and no permission: the crash fix uses existing `activity-compose` APIs. The removed
  Phase 8 feature had added no dependency or permission, and its removal keeps the same
  dependency set and zero manifest permissions (no PDF text-extraction library, OCR engine,
  AI/network library, or storage permission).

## Troubleshooting

| Symptom | Likely cause and fix |
|---|---|
| `SDK location not found` | Create `local.properties` with `sdk.dir=...` or export `ANDROID_HOME`. |
| `Unsupported class file major version` / JVM errors | Run `./gradlew --version`; ensure JDK 17 is active. |
| `Failed to install platforms;android-37.1` | Run `sdkmanager --install "platforms;android-37.1"` and accept licenses. |
| `minCompileSdk (37) ...` / AAR metadata failure | Ensure compileSdk is configured as `release(37) { minorApiLevel = 1 }`; do not lower it while using Compose BOM 2026.12.00, Navigation 2.10.2, or Lifecycle 2.11.1. |
| Wrapper checksum mismatch | Verify network/proxy integrity; do not remove `distributionSha256Sum` or switch to an unverified URL. |
| `Cannot execute binary file: Exec format error` on Termux | An x86_64 SDK binary was invoked on ARM64. Use the local `aapt2` override documented above or build in CI. |
| Gradle/Kotlin process disappears on a low-memory device | Use `--no-daemon`, `-Pkotlin.compiler.execution.strategy=in-process`, and a reduced heap as shown above. |
| KSP/Room error about a missing schema or generated class | Re-run the build; confirm `room.schemaLocation` and `room.generateKotlin` remain in `app/build.gradle.kts`, and inspect `app/schemas`. |
| `connectedDebugAndroidTest` fails with no devices | Start an emulator or connect a device with working `adb`; this environment cannot execute instrumented tests. |
| Lint report shows a newer Gradle available | Updating the wrapper or accepting the informational warning is a deliberate decision; keep `lintDebug` green. |

## Repository hygiene

- Never commit `local.properties`, `.gradle/`, `build/`, `app/build/`, keystores, or signing
  property files; they are covered by `.gitignore`.
- `gradle/wrapper/gradle-wrapper.jar` **is** committed intentionally.
- Room schema JSON files under `app/schemas` **are** kept in source control intentionally.
- Release signing configuration is out of scope; do not add secrets to the repository.
- RecallKit is licensed under the MIT License; see `LICENSE` at the repository root.
