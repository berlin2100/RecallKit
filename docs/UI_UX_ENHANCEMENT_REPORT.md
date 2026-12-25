# RecallKit — UI/UX Design Enhancement Report

**Scope:** Professional UI/UX design pass on top of Phase 2 (Smart Review & Spaced Repetition)
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 19 December 2026

## 1. Executive summary

RecallKit's existing Android Compose app was upgraded with a cohesive, commercial-quality design
system and redesigned screens. The work preserved the Kotlin/Compose/Material 3/MVVM/Room
architecture, all navigation routes, deck/flashcard CRUD, study mode, SM-2 review scheduling,
review history, persisted user data, exported Room schemas, and all Phase 0/1/2 reports and tests.

Highlights:

- **Brand design system** — fixed violet/blue/teal brand palette with complete light and dark
  Material 3 color schemes, extended tokens for gradients/borders/tonal containers/review grades,
  custom bold typography with zero letter spacing (safe for Persian shaping), and rounded shapes.
- **Reusable component library** — shared top app bar, brand mark, gradient/tonal/secondary action
  buttons, gradient FAB and progress bar, icon badges, info pills, section headers, cards, metric
  cards, and quick-action tiles in `core/ui/components/DesignComponents.kt`; enhanced
  loading/error/empty states in `StateViews.kt`.
- **Redesigned product screens** — dashboard, deck list, deck details, flashcard editor, flashcard
  study, review queue, review session, and review history now share consistent spacing, hierarchy,
  cards, gradients, feedback states, and localized copy.
- **Study experience** — distraction-free flashcard study with a 3D flip animation (`420 ms`),
  gradient progress, reveal/hide actions, and clear previous/next/finish controls.
- **Review experience** — distinct, accessible colors and glyphs for Again/Hard/Good/Easy, gradient
  session progress, saving/error feedback, and a dedicated completion card with progress.
- **RTL/LTR and Light/Dark** — English and Persian each have 158 matching resource entries
  (151 strings + 7 plurals), auto-mirrored back/chevron icons, start-edge-aware progress
  fill, and contrast-checked color tokens (all text pairs ≥ 4.5:1).

No new dependencies were added, no network permission exists, `minSdk` remains 26, Room schema
version remains 2 (`1.json` and `2.json` preserved), and `versionName` remains `0.3.0`
(`versionCode 1`).

## 2. Design system

### 2.1 Color (`core/ui/theme/Color.kt`, `Theme.kt`)

- Full light and dark `ColorScheme` values cover background, surface, containers, inverse roles,
  outline, error, and scrim.
- Brand primary is violet, secondary blue, tertiary teal; neutrals are soft lavender-tinted
  surfaces for comfortable reading in both modes.
- Extended `RecallKitExtendedColors` tokens provide screen gradients, gradient start/end and
  on-gradient colors, progress gradient stops, card surface/border, purple/blue/teal/amber/rose
  tonal containers with matching content colors, success, and `RatingColorTokens` for each review
  grade.
- Tokens are read through `RecallTheme.colors` (only valid inside composables), while standard
  roles use `MaterialTheme.colorScheme`.
- `RecallKitTheme(dynamicColor = false)` uses the custom brand palette by default; dynamic
  wallpaper color on Android 12+ remains available as an opt-in parameter.

Representative WCAG contrast ratios verified with a luminance script:

| Pair (foreground / background) | Light | Dark |
|---|---:|---:|
| primary / onPrimary | 6.72 | 6.97 |
| secondary / onSecondary | 5.77 | 7.67 |
| tertiary / onTertiary | 5.20 | 7.95 |
| onBackground / background | 16.42 | 15.08 |
| onSurface / surface | 17.12 | 14.08 |
| onSurfaceVariant / surfaceVariant | 7.54 | 8.53 |
| Rating Again content / container | 7.69 | 8.40 |
| Rating Hard content / container | 7.07 | 8.69 |
| Rating Good content / container | 7.96 | 8.51 |
| Rating Easy content / container | 6.67 | 8.88 |
| Purple tonal container content / container | 7.32 | 7.47 |
| Blue tonal container content / container | 6.83 | 8.51 |
| Teal tonal container content / container | 6.63 | 8.42 |
| Amber tonal container content / container | 6.58 | 8.69 |
| Rose tonal container content / container | 7.69 | 8.40 |

On-gradient text also remains above 4.5:1 at both gradient ends (white on light violet/blue starts
at 6.72/5.77, muted on-gradient at 5.94/5.11; dark hero white at 8.67/8.41, muted at 6.67/6.47).

### 2.2 Typography and shapes (`core/ui/theme/Type.kt`, `Theme.kt`)

- Platform sans-serif family keeps Latin and Persian glyph shaping native and offline.
- Bolder headings and tuned sizes establish a clear hierarchy (headline, title, body, label styles).
- All styles set `letterSpacing = 0.sp` so Persian cursive connections are not broken.
- Shapes: `extraSmall 8dp`, `small 12dp`, `medium 16dp`, `large 20dp`, `extraLarge 28dp`.

### 2.3 Shared components (`core/ui/components/`)

- **Layout/navigation:** `RecallTopAppBar`, `BrandMark`, `SectionHeader`, `InfoPill`,
  `GradientIconBadge`, `RecallCard`, `MetricCard`, `QuickActionCard`.
- **Actions/feedback:** `GradientActionButton` (52dp minimum, optional loading indicator),
  `SecondaryActionButton`, `TonalActionButton`, `GradientFab`, `GradientProgressBar`
  (animated, RTL-aware, exposes `ProgressBarRangeInfo` semantics),
  `LoadingState`, `ErrorState`, `EmptyState` (optional glyph/tonal colors and secondary action).
- **Decorative glyphs:** emoji constants live in `RecallGlyphs`; decorative glyphs use
  `clearAndSetSemantics {}` so TalkBack does not read them, while vector icons retain localized
  content descriptions.
- **Gradients and backgrounds:** `Modifier.recallScreenBackground()` provides a light/dark-aware
  vertical gradient shared by all screens.

## 3. Screen enhancements

| Screen | Enhancements |
|---|---|
| Dashboard | Gradient hero with offline/private pill and app message; 2×2 metric cards (due today, total cards, decks, scheduled later); learning progress card derived from up-to-date cards; review overview card with due/ready/all-caught-up states, Start review, queue/history actions; quick action cards; recent deck cards with chevron; loading/error/empty states |
| Deck list | Gradient background/top bar, gradient extended FAB, richer deck cards with badge, description, card-count pill, edit/delete actions, dialogs preserved |
| Deck details | Gradient deck hero with description and Study button, section header with card count, styled question/answer cards with edit/delete footer, add-card FAB, empty/error/missing states |
| Flashcard editor | Styled form card with shaped fields and focused/unfocused colors, inline validation, error panel, gradient save with loading state, cancel action, keyboard/IME padding |
| Flashcard study | Gradient progress bar, distraction-free 3D flip card (`420 ms` rotation with camera distance), question face with hint, answer face with answer panel, reveal/hide actions, previous/next/finish controls, empty-deck state |
| Review queue | Gradient background, summary card with due/upcoming counts, Start review and history actions, numbered due-card tiles with deck and due-date pills, enhanced all-caught-up state |
| Review session | Gradient progress bar, deck pill, question/answer card with reveal hint and tap-to-reveal, four distinct rating buttons (rose Again, amber Hard, blue Good, teal Easy) with glyphs/borders, saving indicator and retryable error panel, completion card with celebration badge and full progress |
| Review history | Count-pill section header, cards with rating badge/pill, reviewed timestamp, interval panel, newest-first list, enhanced empty state |

All existing behavior and ViewModel contracts are preserved. The only production logic addition is
computed UI-state progress in `DashboardViewModel.kt` (`upToDateCount` and `learningProgress`),
which derives display progress from the existing card/due counts without changing storage or
scheduling.

## 4. Localization, RTL, and accessibility

- `values/strings.xml` and `values-fa/strings.xml` each contain 151 strings and 7 plurals
  (158 matching entries), with no duplicates, no unknown references, and no unused resources.
- `dashboard_due_label` copy is "Due today" / "امروز برای مرور"; dashboard/progress/quick-action
  copy was added in both languages. `dashboard_progress_summary` is a proper plural resource to
  support singular/plural card counts and keep Android lint clean.
- New strings cover dashboard hero/progress/quick actions/review overview, review history heading
  and count, and plural-aware labels; existing English/Persian keys for navigation, dialogs,
  validation, study, review, and history are preserved.
- `ic_arrow_back.xml` is auto-mirrored; new `ic_chevron_right.xml` is auto-mirrored so the
  dashboard recent-card chevron flips in RTL. Review history/interval rows and progress fills use
  start/end-aware layout and RTL-aware canvas positioning.
- All text comes from resources (no hardcoded user-facing prose); decorative emojis are centralized
  and hidden from semantics. Touch targets remain at least 48dp (primary buttons 52dp).
- Light/dark appearance follows the system setting via complete schemes and extended tokens.

## 5. Files changed

### Created

- `app/src/main/java/com/berlin2100/recallkit/core/ui/components/DesignComponents.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/review/ReviewUiTokens.kt`
- `app/src/main/res/drawable/ic_chevron_right.xml`
- `docs/UI_UX_ENHANCEMENT_REPORT.md`

### Modified

- `app/src/main/java/com/berlin2100/recallkit/core/ui/theme/Color.kt`
- `app/src/main/java/com/berlin2100/recallkit/core/ui/theme/Theme.kt`
- `app/src/main/java/com/berlin2100/recallkit/core/ui/theme/Type.kt`
- `app/src/main/java/com/berlin2100/recallkit/core/ui/components/StateViews.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/dashboard/DashboardScreen.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/dashboard/DashboardViewModel.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/flashcards/DeckListScreen.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/flashcards/DeckDetailsScreen.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/flashcards/FlashcardEditorScreen.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/flashcards/FlashcardStudyScreen.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/review/ReviewQueueScreen.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/review/ReviewSessionScreen.kt`
- `app/src/main/java/com/berlin2100/recallkit/feature/review/ReviewHistoryScreen.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-fa/strings.xml`
- `app/src/main/res/drawable/ic_arrow_back.xml`
- `app/src/test/java/com/berlin2100/recallkit/feature/dashboard/DashboardViewModelTest.kt`
- `README.md`
- `docs/ARCHITECTURE.md`
- `docs/DEVELOPMENT_SETUP.md`

### Unchanged (preserved)

- Room schema version 2 and exported `app/schemas/.../1.json`, `2.json`.
- Domain models, use cases, SM-2 scheduler, repositories, DAOs, database/migrations.
- Navigation routes and `RecallKitApp` screen wiring.
- `AndroidManifest.xml` (no permissions), Gradle build files, version catalog/dependencies.
- All Phase 0/1/2 reports and `<downloads-dir>/RecallKit_Phase_2_Report.md`.
- Existing tests (one new dashboard progress test was added; all prior tests retained).

## 6. Verification results

Commands were run locally in Termux/ARM64 with the project's standard invocation, including the
Termux `aapt2` override and in-process Kotlin compiler; no dependency changed.

| Check | Result |
|---|---|
| `:app:compileDebugKotlin` | **PASSED** (`BUILD SUCCESSFUL`) |
| `:app:testDebugUnitTest` | **138 tests passed**, 0 failures, 0 errors, 0 skipped (17 suites; includes new `progressDerivesUpToDateCardCountAndHandlesEmptyState`) |
| `:app:compileDebugAndroidTestKotlin` | **PASSED** (20 instrumented Room/migration tests compile; not executed) |
| `:app:lintDebug` | **0 issues** |
| `:app:assembleDebug` | **BUILD SUCCESSFUL** |
| Resource parity validation | 158 entries each in English and Persian; key parity true; 0 duplicates, unknown refs, or unused resources |
| Contrast script | All checked text/background pairs ≥ 4.5:1 in Light and Dark |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk`, 14,656,460 bytes (~13.98 MiB), SHA-256 `026199b9b50eb8cfc6f07553548698d23fde15a65ba79fa32259ab8d7f0c9795` |
| APK metadata | `applicationId com.berlin2100.recallkit`, versionName `0.3.0`, versionCode `1`, minSdk 26 |

Note: `:app:lintDebug` initially reported one `PluralsCandidate` warning for
`dashboard_progress_summary`; it was converted to a plural resource and the full verification run
above then completed with 0 lint issues. The earlier local build log still shows the Termux `aapt2`
override's non-fatal `No package ID 7f found` diagnostic lines; resource processing, lint, tests,
and APK packaging all succeeded.

The combined final Gradle invocation
(`:app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:lintDebug :app:assembleDebug`)
finished `BUILD SUCCESSFUL` after the plural fix.

## 7. Screenshots and runtime verification

**Screenshots are unavailable.** This Termux environment has no `adb`, emulator, or attached
Android device, so the app could not be launched, instrumented tests could not be executed, and
screenshots could not be captured. Visual verification was performed through source review,
compile/lint checks, resource parity checks, and computed WCAG contrast ratios rather than rendered
UI inspection. For the same reason, RTL/LTR and Light/Dark behavior were verified by implementation
(complete schemes/tokens, start/end-aware layout, auto-mirrored drawables, RTL-aware progress fill)
and static checks, not by on-device screenshots.

## 8. Known limitations

- No on-device runtime/visual verification or screenshots (no device/emulator/adb in the local
  environment). Instrumented tests compile only; CI does not run them either.
- Persian typography uses the platform sans-serif font with fallback; no custom font is bundled to
  keep the app offline and dependency-free. Actual Persian shaping on device was not visually
  inspected here.
- Dynamic color remains an opt-in parameter; the default fixed brand palette is intentional. If a
  host app enables dynamic color, extended brand tokens still use the RecallKit palette, which may
  be visually mixed with dynamic Material roles.
- Emoji glyphs in `RecallGlyphs` rely on the device emoji font; they are decorative and hidden from
  accessibility services, and vector icons remain for functional iconography.
- The repository still has zero commits and all files are untracked; no staging, commit, or push
  was performed.

## 9. Repository state

- Branch `main`, no commits, all files untracked.
- No `local.properties`, build outputs, or generated caches are intended for version control
  (covered by `.gitignore`).
- Recommended next phase remains **Phase 3 — Documents & PDF Import/Reading** as described in
  `docs/ARCHITECTURE.md` and `README.md`.
