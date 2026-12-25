# RecallKit — Phase 0 Report: Project Foundation & Environment Audit

**Phase:** 0 — Project Foundation & Environment Audit
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 18 December 2026

## 1. Executive summary

Phase 0 established a clean, lightweight, native Android foundation for RecallKit:

- A single-module Android application using **Kotlin 2.5.0**, **Jetpack Compose**, **Material 3**, and
  **Gradle Kotlin DSL**, with **AGP 9.5.3** and the **Gradle 9.9.4** wrapper.
- A minimal, functional Compose app (single `MainActivity`, `RecallKitApplication`, Material 3
  theme with light/dark and dynamic color, adaptive launcher icon, zero declared permissions).
- The requested package skeleton for `core/`, `data/`, `domain/`, and all seven `feature/` areas,
  with no premature feature implementation.
- A GitHub Actions workflow that sets up JDK 17 and the Android SDK, configures Gradle caching,
  runs lint and unit tests, builds a debug APK, and uploads it as an artifact.
- **Verified locally on Termux/ARM64:** Gradle configuration, Kotlin compilation, unit tests
  (2/2 passing), Android lint (**0 issues**), and a signed debug APK
  (**13,069,805 bytes**).
- Nothing was committed or pushed. The GitHub Actions workflow has **not** been executed remotely;
  its first run will occur after the repository is authorized, committed, and pushed.

## 2. Environment audit

### Device and operating system

| Item | Observed value |
|---|---|
| Platform | Android 11 on ARM64 (`aarch64`), kernel `4.19.127-g260cf359f-dirty` |
| CPU | 8 cores; high system load observed during builds |
| Memory | 3.8 GB RAM, ~3 GB swap |
| Storage at audit start | ~4.8 GB free on `/data` |
| Shell environment | Termux 0.118.3, bash; `PREFIX=<termux-prefix>` |
| Project directory | `~/RecallKit` — existed and was **empty** (no user files to preserve) |

### Available tooling

| Tool | Result |
|---|---|
| Java | OpenJDK `17.0.21.1` (Termux `openjdk-17`); `JAVA_HOME` set |
| javac | `17.0.21.1` |
| Git | `2.56.1`; user name/email configured in `~/.gitconfig` |
| System Gradle | Not installed; Gradle 9.5.0 distribution cached in `~/.gradle` from earlier work |
| Kotlin standalone compiler | Not installed (not required; AGP provides Kotlin compilation) |
| Bun / Node / npm | Bun `1.4.5`, Node `v24.23.0`, npm `12.2.3` |
| OpenCode | `v2.2.7` (development agent runtime) |
| Build helpers | `curl`, `unzip`, `tar`, `python` available; `which`, `file`, `zip`, `wget` absent; no PHP, Flutter, or Docker |
| Network | Reachable: `services.gradle.org`, `dl.google.com`, `repo.maven.apache.org`, `github.com` (HTTP 200) |
| Shared storage | `<downloads-dir>` writable by Termux (verified with a temporary probe file; Termux storage symlinks present) |
| Existing named report | `<downloads-dir>/RecallKit_Phase_0_Report.md` did not exist |

### Android SDK audit

An Android SDK was present at a non-standard location, `~/Android`:

- `cmdline-tools/latest` (Java-based tools; `sdkmanager --list_installed` works on ARM64)
- `platforms/android-37.0` (API 37.0, pre-existing) and a pre-existing `android-37` symlink
- `platform-tools` (x86_64 `adb`/`fastboot`) and `build-tools/37.0.0` (x86_64 Linux binaries)
- Accepted licenses already present

**Key limitation:** the SDK's native binaries are x86_64 Linux binaries. On this ARM64 device they
fail with `Exec format error`. The JVM parts (Gradle, Kotlin, AGP, lint, D8/R8, apksigner JAR) run
normally. There is no emulator or working `adb` in the default environment.

Additions made locally to enable verification (not committed, outside the project):

- Installed `platforms;android-37.1` via the existing Java-based `sdkmanager` (required by
  Compose BOM 2026.12.00).
- Installed the small Termux `aapt2` package (`16.0.0.4-4`, aarch64) to serve as a local
  `aapt2` override for verification.
- Downloaded Gradle distributions and dependency caches through the wrapper.

No Android Studio, emulator, NDK, or other heavy environment was installed.

## 3. Files and directories created

### Build and repository files

| Path | Purpose |
|---|---|
| `settings.gradle.kts` | Repositories (`google()`, `mavenCentral()`), root name, `include(":app")` |
| `build.gradle.kts` | Root plugin declarations (AGP 9.5.3, Compose plugin 2.5.0, `apply false`) |
| `gradle.properties` | JVM args, AndroidX, non-transitive R classes, configuration cache |
| `gradle/libs.versions.toml` | Version catalog for all plugins and libraries |
| `gradle/wrapper/gradle-wrapper.properties` | Gradle 9.9.4 distribution URL + SHA-256 checksum |
| `gradle/wrapper/gradle-wrapper.jar`, `gradlew`, `gradlew.bat` | Gradle wrapper (official 9.6.1 wrapper JAR checksum verified; bootstraps 9.9.4) |
| `.gitignore` | Ignores `local.properties`, build dirs, IDE files, keystores |
| `.editorconfig` | Formatting conventions |
| `.github/workflows/android-ci.yml` | GitHub Actions CI workflow |
| `local.properties` (untracked) | Local SDK path `~/Android` |
| `README.md`, `docs/ARCHITECTURE.md`, `docs/DEVELOPMENT_SETUP.md`, `docs/PHASE_0_REPORT.md` | Documentation |

The project was initialized as a local Git repository on branch `main`. **No commit, staging, or
push was performed.**

### Application module

| Path | Contents |
|---|---|
| `app/build.gradle.kts` | AGP 9 DSL: namespace/applicationId, compileSdk 37.1, minSdk 26, targetSdk 37, build-tools 37.0.0, Compose + BuildConfig enabled, Java 17 compatibility, minimal dependencies |
| `app/proguard-rules.pro` | Empty placeholder rules for future release minification |
| `app/src/main/AndroidManifest.xml` | Application `RecallKitApplication`, launcher `MainActivity`, **no permissions** |
| `.../recallkit/RecallKitApplication.kt` | Minimal `Application` subclass (future dependency wiring) |
| `.../recallkit/MainActivity.kt` | `ComponentActivity`, edge-to-edge, hosts `RecallKitTheme { RecallKitApp() }` |
| `.../core/ui/RecallKitApp.kt` | Initial Material 3 `Scaffold` screen (top app bar + welcome headline/message) + preview |
| `.../core/ui/theme/Color.kt` | Light and dark Material 3 color tokens |
| `.../core/ui/theme/Theme.kt` | `RecallKitTheme` with dark theme + dynamic color on API 31+ |
| `.../core/ui/theme/Type.kt` | Default Material 3 typography |
| `app/src/main/res/values/{strings,themes,colors}.xml` | Strings, light window theme, launcher background color |
| `app/src/main/res/values-night/themes.xml` | Dark window theme |
| `app/src/main/res/drawable/ic_launcher_foreground.xml` | Vector foreground (document card + check mark) |
| `app/src/main/res/mipmap-anydpi/ic_launcher{,_round}.xml` | Adaptive launcher icons (incl. monochrome layer) |
| `app/src/main/res/xml/{backup_rules,data_extraction_rules}.xml` | Standard backup rule stubs |
| `app/src/test/java/.../AppIdentityTest.kt` | 2 JVM unit tests for `BuildConfig.APPLICATION_ID`, `BUILD_TYPE`, `DEBUG` |

### Feature and layer skeleton (placeholders only)

Each of the following contains only a `.gitkeep` file under
`app/src/main/java/com/berlin2100/recallkit/`:

- `core/database/`, `core/navigation/`, `core/utils/`
- `data/`
- `domain/`
- `feature/dashboard/`, `feature/documents/`, `feature/flashcards/`, `feature/review/`,
  `feature/quiz/`, `feature/statistics/`, `feature/settings/`

## 4. Selected dependency versions and compatibility

| Component | Version | Basis |
|---|---|---|
| Gradle | **9.9.4** | Latest stable (10 Dec 2026); AGP 9.5 requires Gradle ≥ 9.6.0; checksum verified via wrapper |
| Android Gradle Plugin | **9.5.3** | Latest stable on Google Maven |
| Kotlin Gradle Plugin | **2.5.0** | Latest stable; aligned via Compose plugin declaration |
| Compose compiler plugin | **2.5.0** | `org.jetbrains.kotlin.plugin.compose` |
| Compose BOM | **2026.12.00** | Latest stable; resolves UI 1.13.1, Material 3 1.5.0 |
| AndroidX Core KTX | **1.20.0** | Latest stable |
| AndroidX Lifecycle Runtime KTX | **2.11.1** | Latest stable |
| AndroidX Activity Compose | **1.13.0** | Latest stable |
| JUnit | **4.13.2** | Latest stable in 4.x line |
| JDK | **17** (Temurin in CI) | AGP 9.5 minimum and default |
| Build-Tools | **37.0.0** | Compatible with AGP 9.5 (minimum 36.0.0) |
| SDK Platform | **37.1** (`platforms;android-37.1`) | Required by Compose UI 1.13.1 |
| compileSdk / targetSdk / minSdk | **37.1 / 37 / 26** | Verified in APK badging (`minSdkVersion:'26'`, `targetSdkVersion:'37'`) |

### Compatibility evidence

- **AGP 9.5 requirements (official docs):** maximum API level 37; Gradle minimum/default 9.6.0;
  SDK Build-Tools minimum 36.0.0; JDK 17; built-in Kotlin. AGP 9.5.3 with newer stable Gradle 9.9.4
  was verified end-to-end locally.
- **Built-in Kotlin:** AGP 9 requires Kotlin Gradle Plugin ≥ 2.2.10 and compiles Kotlin by default.
  The `org.jetbrains.kotlin.android` plugin is not applied. Declaring the Compose plugin 2.5.0
  aligns KGP to 2.5.0, which was confirmed by successful Kotlin/Compose compilation.
- **AAR metadata checked before selection:**
  - `androidx.core:core-ktx:1.20.0` → `minCompileSdk=37`, `minCompileMinorSdk=0`, `minAGP=9.1.0`
  - `androidx.compose.ui:ui-android:1.13.1` → `minCompileSdk=37`, `minCompileMinorSdk=1`, `minAGP=9.1.0`
  - `androidx.compose.material3:material3-android:1.5.0` → `minCompileSdk=37`, `minCompileMinorSdk=0`, `minAGP=9.1.0`
  - `androidx.activity:activity-compose:1.13.0` → `minCompileSdk=36`, `minAGP=8.9.1`
  - `androidx.lifecycle:lifecycle-runtime-android:2.11.1` → `minCompileSdk=34`, `minAGP=8.1.1`
- **compileSdk 37.1 DSL:** declared with the AGP 9 block
  `compileSdk { version = release(37) { minorApiLevel = 1 } }`; `minSdk` and `targetSdk` use the
  new `minSdk { version = release(26) }` / `targetSdk { version = release(37) }` blocks. No
  deprecated `compileSdkVersion(...)` or `kotlinOptions` APIs are used.
- **Room** is intentionally not added yet; its version and KSP will be selected when persistence
  work starts so the foundation does not carry unused dependencies.

## 5. GitHub Actions configuration

File: `.github/workflows/android-ci.yml`

- **Triggers:** push to `main`, pull requests, `workflow_dispatch`.
- **Runner:** `ubuntu-latest` (GitHub-hosted Ubuntu), `timeout-minutes: 30`.
- **Security:** `permissions: contents: read`; no secrets, tokens, or credentials referenced.
- **Concurrency:** one cancellable run per workflow/ref.
- **Steps:**
  1. `actions/checkout@v7`
  2. `actions/setup-java@v6` — Temurin JDK 17
  3. `gradle/actions/setup-gradle@v6` — Gradle dependency and wrapper caching
  4. `android-actions/setup-android@v4` — installs `platform-tools`,
     `platforms;android-37.1`, `build-tools;37.0.0`
  5. `./gradlew lintDebug --stacktrace`
  6. `./gradlew testDebugUnitTest --stacktrace`
  7. `./gradlew assembleDebug --stacktrace`
  8. `actions/upload-artifact@v7` — uploads `app/build/outputs/apk/debug/app-debug.apk` as
     `recallkit-debug-apk` (fails if no file found; 14-day retention)

The action major versions were checked against their published releases/tags on 18 Dec 2026.
**The workflow has not been executed on GitHub** because committing and pushing require explicit
authorization.

## 6. Verification results (local, Termux/ARM64)

Because the local SDK only had x86_64 native tooling, local Gradle invocations used the Termux
ARM64 `aapt2` override and (under memory pressure) single-use Gradle with in-process Kotlin:

```bash
./gradlew <task> --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8"
```

These flags are local-only and are **not** part of the committed project configuration.

| Check | Command | Result |
|---|---|---|
| Wrapper / distribution | `./gradlew --version` | Gradle **9.9.4** on JVM 17.0.21.1, OS Linux aarch64 — checksum-verified download |
| Configuration | `./gradlew help ...` | **BUILD SUCCESSFUL** (2m 10s; configuration cache entry stored) |
| Kotlin compilation | executed inside test/build tasks (`:app:compileDebugKotlin`) | **Success** with Kotlin/Compose plugin 2.5.0 and compileSdk 37.1 |
| Unit tests | `./gradlew :app:testDebugUnitTest ...` | **BUILD SUCCESSFUL** (4m 39s); `tests="2" skipped="0" failures="0" errors="0"` |
| Android lint | `./gradlew :app:lintDebug ...` | **BUILD SUCCESSFUL** (6m 11s); SARIF results: **0 issues** ("No issues found.") |
| Debug APK | `./gradlew :app:assembleDebug ...` | **BUILD SUCCESSFUL** (13m 25s); APK produced and verified |
| APK signature | `java -jar build-tools/37.0.0/lib/apksigner.jar verify --verbose --print-certs app-debug.apk` | **Verifies**; APK Signature Scheme v2: true; 1 signer (`CN=Android Debug`) |
| APK badging | `aapt2 dump badging app-debug.apk` | package `com.berlin2100.recallkit`, versionCode `1`, versionName `0.1.0`, minSdk `26`, targetSdk `37`, compileSdk `37`, label `RecallKit`, launchable `com.berlin2100.recallkit.MainActivity` |

### Debug APK facts

- **Path:** `app/build/outputs/apk/debug/app-debug.apk`
- **Size:** 13,069,805 bytes
- **SHA-256:** `9b5a938a875c65c3dadafe81629c73c7f6064c5dbb2049f249c3f1841b520f56`
- **Signing:** Android debug certificate, SHA-256 `fb4136287e838ee6c31b15fd55372dd219f0dbdbfa00ff27f35851217a33ce82`
- **Manifest permissions:** none declared in source. The merged manifest contains only the
  AndroidX-generated, app-scoped signature permission
  `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (not user-facing).

### Lint history

The first lint run (Gradle 9.6.1, original sources) reported three warnings: `RedundantLabel`
(duplicate activity label), `ObsoleteSdkInt` (`mipmap-anydpi-v26` with minSdk 26), and
`AndroidGradlePluginVersion` (Gradle 9.9.4 available). The label was removed, the mipmaps moved to
`mipmap-anydpi`, and the wrapper upgraded to Gradle 9.9.4. The final lint run reports **0 issues**.

### Local caveats observed

- The Termux `aapt2` workaround logs noisy `No package ID 7f found for resource ID ...` lines while
  processing resources; the tasks succeed and the resulting APK is valid, signed, and correctly
  badged. This noise comes from using a non-Google `aapt2` build and is not expected in CI.
- `assembleDebug` logged `Unable to strip ... libandroidx.graphics.path.so` (no NDK is installed);
  the debug APK packages the library unstripped, which is normal for debug builds.
- Repeated out-of-memory restarts of the local agent occurred with long-running Gradle daemons;
  single-use Gradle with reduced heap and in-process Kotlin resolved this.

## 7. Known limitations

1. **GitHub Actions is unverified remotely.** The workflow was reviewed against action metadata and
   mirrors the locally passing commands, but it has not run on GitHub. Commit/push are pending
   authorization.
2. **Local SDK is non-standard and partially non-executable.** `~/Android` contains x86_64
   build-tools/platform-tools; local builds need the Termux `aapt2` override. `adb`/emulator work
   is not available locally without further Termux packages.
3. **No instrumented or Compose UI tests.** Phase 0 verifies identity via JVM unit tests only;
   screen rendering on a device/emulator was not exercised.
4. **No release build, minification, or signing configuration.** Only debug is configured.
5. **Room, navigation, and feature logic are not implemented** by design in Phase 0.
6. **Device resources are constrained.** Builds on the Termux device are slow and memory-sensitive;
   CI should be treated as the authoritative build environment.
7. **No license file** has been added; licensing is a product decision.

## 8. Recommended next phase

**Phase 1 — Persistence and first vertical slice:**

1. Push the Phase 0 baseline (after explicit authorization) and confirm the Android CI workflow
   passes on GitHub, including artifact download.
2. Add Room with KSP versions compatible with AGP 9.5.3 / Kotlin 2.5.0; place the database,
   entities, and DAOs in `core/database`.
3. Define the initial domain model (e.g., Deck/Card and ReviewState) and repository interfaces in
   `domain/`; implement them in `data/` with Room as the single source of truth.
4. Introduce a minimal manual dependency container in `RecallKitApplication` and Navigation Compose
   routes in `core/navigation`.
5. Deliver one complete feature slice (recommended: **flashcards** or **dashboard**) with
   `ViewModel` + immutable `UiState`, plus unit tests for domain/data logic.
6. Add Compose UI tests/emulator-based tests only when the team decides to invest in that
   infrastructure.
