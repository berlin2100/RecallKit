# Phase 9 Report — Startup Animation

**Project:** RecallKit (`<repo-root>`)
**Date:** 2026-12-25
**Result:** Added a short, one-time, 900 ms Compose startup sequence above the existing
navigation graph. The existing dashboard and every Phase 1–7/removal behavior remain intact;
no new navigation destination, visual identity, dependency, permission, string, drawable,
database, or schema change was introduced.

## 1. Summary

RecallKit previously went straight from the system launch window into the composed Dashboard.
Phase 9 adds a brief Compose overlay at the root of `RecallKitApp` so the first frame shows the
existing launcher icon and **RecallKit** name, then transitions directly into the Dashboard that
is already composed underneath.

Requirement coverage:

- **Logo fades in and scales smoothly** — the existing launcher icon foreground fades from alpha
  `0` to `1` and scales from `0.82` to `1.0` over `0–420 ms` with ease-out cubic easing. It sits
  on a rounded tile using the existing launcher background color, with a soft halo and shadow
  built from the existing violet/blue brand gradient tokens.
- **Title appears with subtle upward movement** — `R.string.app_name` fades in over
  `140–540 ms` while moving upward from a `16 dp` offset to `0 dp` (ease-out cubic). The title
  uses the existing Material 3 `headlineLarge` typography and theme `onBackground` color.
- **Smooth transition into the existing dashboard** — the Dashboard route is the start
  destination and is composed beneath the overlay from the first frame. The overlay fades from
  alpha `1` to `0` over `680–900 ms` (ease-in-out cubic), then is removed from composition.
- **Short total duration** — nominal timeline length is **900 ms**, inside the requested
  800–1000 ms window. There is no artificial delay or timer after the animation completes.
- **Existing visual identity only** — uses `R.drawable.ic_launcher_foreground`,
  `R.color.ic_launcher_background`, `R.string.app_name`, the `RecallTheme` screen gradient
  tokens, and Material 3 theme colors. No new drawable, color, font, logo, or brand asset was
  added.
- **Persian RTL, English LTR, Light Mode, Dark Mode** — the overlay is rendered inside
  `LocalizedRecallKitTheme`, so it inherits the persisted locale, layout direction, and
  light/dark theme selection. Its composition is centered and only uses a vertical title
  translation, so no left/right direction assumptions are introduced; the app name resolves
  through the localized resource. All colors come from the active `RecallTheme` palette.
- **Preserved functionality** — existing screens, `NavHost`, routes, Room database
  (`RecallKitDatabase`, schema version 4), data, backup/restore, PDF import/reader, quiz,
  review, statistics, search, settings, and the Phase 8 Question Generator removal are
  unchanged.
- **No unnecessary dependencies or network access** — only existing Compose runtime/animation,
  foundation, Material 3, and resource APIs are used. Gradle files, the version catalog, and the
  manifest are untouched; minSdk remains 26.
- **No restart on navigation or configuration changes** — `StartupAnimationHost` lives once at
  the root above `NavHost`; ordinary in-app navigation never remounts it. A `rememberSaveable`
  consumed flag is marked when the animation starts, so an Activity recreation during the
  animation skips replay and shows the already-composed Dashboard directly. After completion
  the overlay stays removed for that Activity instance.
- **Tests** — 11 new JVM unit tests in 2 test classes cover the timeline math and the one-time
  state transitions.
- **Documentation and report** — README, architecture, and development setup docs are updated;
  this report and the rebuilt debug APK are copied to Downloads under new, non-overwriting
  names.

## 2. Files changed

All paths are relative to `<repo-root>`.

### 2.1 New production files

| File | Lines | Purpose |
|---|---:|---|
| `app/src/main/java/com/berlin2100/recallkit/core/ui/startup/StartupAnimation.kt` | 192 | `StartupAnimationHost` (one-time visibility/persistence gate) and private `StartupAnimationOverlay` (Compose overlay, halo/icon tile/title, pointer blocking, 900 ms linear clock) |
| `app/src/main/java/com/berlin2100/recallkit/core/ui/startup/StartupAnimationSpec.kt` | 71 | Pure-Kotlin timing constants and easing functions for logo fade/scale, title fade/offset, and overlay fade |
| `app/src/main/java/com/berlin2100/recallkit/core/ui/startup/StartupAnimationState.kt` | 27 | Pure-Kotlin one-time animation state: `hasPlayedOnLaunch` and `overlayVisible` transitions |

### 2.2 Modified production file

| File | Change |
|---|---|
| `app/src/main/java/com/berlin2100/recallkit/core/ui/RecallKitApp.kt` | Wraps the existing `NavHost` in a root `Box` and places `StartupAnimationHost(modifier = Modifier.matchParentSize())` after it. The existing start destination, routes, ViewModel factories, and destination content are unchanged (only indentation shifted for the new `Box`). |

### 2.3 New test files

| File | Lines | Tests |
|---|---:|---:|
| `app/src/test/java/com/berlin2100/recallkit/core/ui/startup/StartupAnimationStateTest.kt` | 81 | 6 |
| `app/src/test/java/com/berlin2100/recallkit/core/ui/startup/StartupAnimationSpecTest.kt` | 123 | 5 |

### 2.4 Documentation

- `README.md` — status, Phase 9 feature section, project layout, test counts/details, latest
  verification section, docs links, and next-phase text.
- `docs/ARCHITECTURE.md` — status, `core/ui`/`core/ui/startup` package entries, startup
  presentation row and architecture subsection, test counts, and delivered Phase 9 evolution.
- `docs/DEVELOPMENT_SETUP.md` — test count and startup-animation testing/verification notes.
- `docs/PHASE_9_REPORT.md` — this report.

### 2.5 Unchanged

- No files were deleted.
- No changes to `app/src/main/res/**`, `app/src/main/AndroidManifest.xml`,
  `app/build.gradle.kts`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`,
  `gradle/libs.versions.toml`, `MainActivity.kt`, `LocalizedRecallKitTheme.kt`, navigation
  routes, feature screens/ViewModels, DI container, database/DAO/entities/migrations, schemas,
  backup code, or existing tests.
- App version remains `versionName "0.8.0"` / `versionCode 6`; minSdk remains 26.

## 3. Animation implementation

### 3.1 Integration and lifecycle

`MainActivity` continues to set content with `LocalizedRecallKitTheme { RecallKitApp(container) }`.
`RecallKitApp` now composes:

```text
Box(fillMaxSize)
├── NavHost(startDestination = DASHBOARD, ...)   // existing app content
└── StartupAnimationHost(matchParentSize)        // Phase 9 overlay, removed when done
```

Because the `NavHost` is mounted at the same time as the overlay, the Dashboard exists beneath
the overlay from the first frame. Navigation inside the graph does not recreate `RecallKitApp`
or `StartupAnimationHost`, so the animation cannot replay while moving between screens.

`StartupAnimationHost` keeps a `rememberSaveable` boolean `hasPlayedOnLaunch`, initially
`false`. On a fresh composition `StartupAnimationState(hasAlreadyPlayed = false)` reports the
overlay as visible. A `LaunchedEffect` marks both the saved flag and the pure state as played
as soon as the overlay is shown. When the overlay's 900 ms clock finishes, the state and a
Compose `overlayVisible` state are updated to hide the overlay, removing it from composition.

On Activity recreation the saved flag is restored as `true`; the newly remembered state starts
with the overlay hidden and the already-composed Dashboard is shown immediately instead of
restarting the animation. The flag is intentionally per Activity launch (saved across
configuration changes), not a permanent install-wide "first ever launch only" flag: each new
app/Activity launch shows the brief startup sequence again. This matches the requirement to
avoid restarts during ordinary navigation and configuration changes while still displaying a
startup animation on app launch.

### 3.2 Timeline (900 ms total)

A single Compose `Animatable(0f)` runs linearly from `0f` to `1f` over
`StartupAnimationSpec.TOTAL_DURATION_MS` (`900 ms`). Every frame computes `elapsedMs` from that
clock and derives all visual properties from the pure functions in `StartupAnimationSpec`, so
entrance and exit phases stay synchronized.

| Window | Elements | Motion | Easing |
|---|---|---|---|
| `0–420 ms` | Launcher icon tile and brand halo | Alpha `0 → 1`; scale `0.82 → 1.0` | Ease-out cubic |
| `140–540 ms` | **RecallKit** title | Alpha `0 → 1`; upward translation `16 dp → 0 dp` | Ease-out cubic |
| `680–900 ms` | Full-screen overlay | Alpha `1 → 0`, revealing the already-composed Dashboard | Ease-in-out cubic |

- The icon is the existing adaptive-icon foreground vector
  (`R.drawable.ic_launcher_foreground`) drawn at `1.5×` inside a `104 dp` rounded tile
  (`28 dp` corner radius) filled with `R.color.ic_launcher_background` and an `18 dp` shadow.
  A `168 dp` radial-gradient halo behind the tile uses `RecallTheme.colors.gradientStart` /
  `gradientEnd` at low alpha.
- The full-screen background uses the existing `RecallTheme.colors.screenGradientTop` to
  `screenGradientBottom` vertical gradient, so Light and Dark Mode retain the existing app
  surface styling.
- The title text is `stringResource(R.string.app_name)` with
  `MaterialTheme.typography.headlineLarge` and `MaterialTheme.colorScheme.onBackground`,
  centered under the icon and animated only vertically.
- While the overlay is composed, a `pointerInput` loop consumes pointer changes on the initial
  pass so taps cannot activate Dashboard controls hidden underneath. The input handler is
  removed along with the overlay when the animation completes.
- Completion is driven solely by the 900 ms clock; there is no hold, extra delay, or post-
  animation wait. Nothing schedules or replays the animation on subsequent navigation.

### 3.3 Why the pure spec/state split

`StartupAnimationSpec` and `StartupAnimationState` contain no Android or Compose types, so JVM
unit tests can deterministically verify frame values, monotonic motion, exact boundary
behavior, and lifecycle transitions without relying on frame timing on a device.

## 4. Tests

### 4.1 New JVM tests

`StartupAnimationSpecTest` (5 tests):

1. `totalDurationIsShortAndFullyAccountedFor` — total is within 800–1000 ms and the fade-out
   end equals total duration.
2. `logoFadesInAndScalesSmoothly` — starts at alpha 0 / scale 0.82, is monotonic and bounded
   over the entrance window, and reaches alpha 1 / scale 1 at 420 ms and thereafter.
3. `titleAppearsAfterDelayAndMovesUpSubtly` — title stays hidden until 140 ms, starts at a
   `16 dp` downward offset, is monotonic/bounded during `140–540 ms`, and ends at alpha 1 with
   zero offset.
4. `overlayFadesOutSmoothlyIntoDashboard` — overlay is fully opaque through 680 ms, decreases
   monotonically over `680–900 ms`, and is fully transparent at 900 ms and beyond.
5. `sequenceFinishesAtTotalDurationWithoutExtraWaiting` — all properties are at their final
   values exactly at 900 ms, with sampled values bounded across `0–1000 ms`.

`StartupAnimationStateTest` (6 tests):

1. `freshLaunchShowsOverlayAndHasNotPlayedYet`
2. `markingPlayedKeepsOverlayVisibleUntilAnimationFinishes`
3. `finishingAnimationHidesOverlay`
4. `configurationChangeMidAnimationSkipsOverlayInsteadOfRestarting`
5. `recreatedActivityAfterCompletionDoesNotReplayAnimation`
6. `repeatedFinishCallbacksRemainHiddenDuringNavigation`

Targeted startup test run (`:app:testDebugUnitTest --tests "com.berlin2100.recallkit.core.ui.startup.*"`):
`BUILD SUCCESSFUL`, **11 tests, 0 failures, 0 errors, 0 skipped**.

### 4.2 Full verification

Command (Termux/ARM64 local overrides, matching prior phases and not committed):

```bash
./gradlew --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain \
  :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug :app:lintDebug
```

Result: **BUILD SUCCESSFUL** (exit code `0`, 21m 24s; 66 actionable tasks: 14 executed, 52 up-to-date).

| Check | Result |
|---|---|
| JVM unit tests (`:app:testDebugUnitTest`) | **510 passed**, 0 failures, 0 errors, 0 skipped across **46 test classes** (499 existing tests/44 classes plus 11 new startup tests in 2 new classes) |
| Instrumented test compilation (`:app:compileDebugAndroidTestKotlin`) | **56 tests in 9 classes compiled**; **not executed** (no device/emulator/adb) |
| Android lint (`:app:lintDebug`) | **0 errors, 0 hints, 1 pre-existing warning**: `GradleDependency` — `activity-compose` 1.13.0 can be upgraded to 1.13.1 (`gradle/libs.versions.toml:7`). No new lint issue was introduced by the startup animation. |
| Debug build (`:app:assembleDebug`) | Succeeded; signed debug APK produced |
| Resource parity | English and Persian each remain 385 strings + 15 plurals; identical key set (unchanged) |
| Manifest / dependencies | Zero manifest `uses-permission` declarations; no dependency or version-catalog changes |

### 4.3 APK metadata

| Property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **16,119,162 bytes** (15.37 MiB) |
| SHA-256 | `eb138d0bbb6fe8614784b6813a4fa0d0ec257b225a77ab44d76f87cad2cf7cb9` |
| Package / version | `com.berlin2100.recallkit`, versionName `0.8.0`, versionCode `6` |
| SDK | minSdk 26, targetSdk 37, compileSdk 37 (API 37.1) |
| Signature | Verified with APK Signature Scheme v2 (v2 true; v1/v3/v4 false); debug certificate DN `C=US, O=Android, CN=Android Debug`; certificate SHA-256 `fb4136287e838ee6c31b15fd55372dd219f0dbdbfa00ff27f35851217a33ce82` |
| Permissions | Manifest declares zero `uses-permission` entries; APK badging contains only AndroidX's auto-generated `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` signature permission |

## 5. Preservation and data safety

- `RecallKitDatabase` remains at schema version 4; no database code, migration, DAO, entity, or
  backup/restore code was touched. Exported schema hashes are unchanged:

| Schema | SHA-256 |
|---|---|
| `RecallKitDatabase/1.json` | `f38f0e729ea0a3366d3bfea831a99be6eaf3097c1b717434df4d6f525a809e99` |
| `RecallKitDatabase/2.json` | `608b41646ce8166ecb96d8704c9d4e90e7c4fa95a402ad6efac81c870995c1af` |
| `RecallKitDatabase/3.json` | `9dae3ff5ae90dbcd136c2e6228d4b47c0a777aff3087a2225c881d4fba63298b` |
| `RecallKitDatabase/4.json` | `2d202ef2109964dda20f611a50c6825e2d17aabe9c5531bbff9abb1071b094a0` |

- The Phase 8 removal remains in place: Question Generator code, tests, routes, strings, DI
  wiring, and schema export stay removed; existing device `recallkit_questions.db` files are
  still neither created/opened nor deleted by this change.
- Existing screens, navigation graph, dashboard composition, ViewModels, use cases,
  repositories, backup/restore, PDF reading, quiz/review/statistics/search/settings flows, and
  shared design components were not modified.
- `R.string.app_name`, `R.drawable.ic_launcher_foreground`, and
  `R.color.ic_launcher_background` are referenced from the overlay; their definitions were not
  changed. No new resources were added.
- No dependency was added or upgraded and no network capability was introduced; the manifest
  and Gradle build files are unchanged from the Phase 8 removal baseline.

## 6. Known limitations and caveats

- **No physical-device or emulator runtime verification was performed.** No working
  device/emulator/adb was available. The actual rendered appearance, subjective animation
  smoothness and 900 ms feel, RTL/Persian and LTR/English presentation, Light/Dark appearance,
  touch blocking while the overlay is showing, and real Activity recreation behavior were not
  observed on a device. They are supported by compilation, lint, pure JVM tests of the
  timeline/state, and static review only. Do not treat this report as on-device confirmation.
- **Instrumented tests were compiled only.** The 56 existing instrumented tests across 9 classes
  compiled via `:app:compileDebugAndroidTestKotlin` but were not executed.
- **The startup tests are pure JVM tests.** They verify the deterministic timeline functions and
  state transitions; no Compose UI test or frame-timing instrumentation test was added.
  Compose UI test dependencies were deliberately not introduced to avoid new dependencies.
- **Per-launch behavior:** the consumed flag lives in `rememberSaveable` at the root
  composition, so it survives configuration changes and ordinary navigation but not a full
  process/Activity relaunch; each new launch replays the 900 ms startup sequence. No
  reduced-motion/animation-scale override or user setting was added because none was requested
  and no new preference/string surface was desired.
- **Platform launch window:** RecallKit does not use the Android 12+ SplashScreen API or a
  custom splash theme; the platform launch window (theme background) may appear briefly before
  the Compose overlay. The animation is implemented entirely inside the Activity's Compose
  content as requested.
- **Pre-existing lint warning:** the `activity-compose` 1.13.0 → 1.13.1 `GradleDependency`
  warning in `gradle/libs.versions.toml` predates this phase and was intentionally not changed
  to avoid dependency updates.
- **Git state:** branch `main`, zero commits, zero staged files, all files untracked; nothing
  was staged, committed, or pushed.
- **Downloads preservation:** existing Phase 0–8 reports and APKs in Downloads were not
  overwritten or deleted. New files were copied under previously absent names.

## 7. Deliverables

- Repository report: `<repo-root>/docs/PHASE_9_REPORT.md`
- Downloads report copy (non-overwriting):
  `<downloads-dir>/RecallKit_Phase_9_Report.md`
- Rebuilt debug APK:
  `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
  (size `16,119,162` bytes; SHA-256 `eb138d0bbb6fe8614784b6813a4fa0d0ec257b225a77ab44d76f87cad2cf7cb9`)
- Downloads APK copy (non-overwriting):
  `<downloads-dir>/RecallKit_Phase_9_v0.8.0-vc6_debug.apk`
  (size `16,119,162` bytes; SHA-256 `eb138d0bbb6fe8614784b6813a4fa0d0ec257b225a77ab44d76f87cad2cf7cb9`)
