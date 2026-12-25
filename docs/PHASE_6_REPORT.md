# RecallKit — Phase 6 Report: Search & Organization

**Phase:** 6 — Search & Organization
**Project directory:** `<repo-root>`
**Package / application ID:** `com.berlin2100.recallkit`
**Date of verification:** 24 December 2026

## 1. Executive summary

Phase 6 adds offline, Room-backed library search and deck/flashcard organization on top of the
completed Phase 1–5 app while preserving all existing features, data, schemas, migrations,
reports, and APK artifacts.

- **Version:** `versionName` is **`0.6.0`** and `versionCode` is **`4`** in `app/build.gradle.kts`
  (previously `0.5.0` / `3`).
- **Offline search:** searches deck titles, flashcard questions, and flashcard answers with
  partial substring matching across the whole library (global) or restricted to one deck
  (in-deck). SQLite `LIKE ... ESCAPE '\'` provides ASCII case-insensitive English matching and
  literal Persian substring matching; `%`, `_`, and `\` in queries are escaped and matched
  literally. Blank queries and non-positive deck scopes return empty results without querying the
  database.
- **Search UI:** a debounced (`300 ms`), reactive Material 3 Search screen using the existing
  design system with loading, idle, empty, and error/retry states; grouped Deck and Flashcard
  result sections; result count; deck title/question/answer previews; match-type labels; and
  highlighted match ranges where practical. Search actions are available in the Dashboard and
  Deck List top bars (global) and the Deck Details top bar (scoped to that deck). Deck results
  open deck details; card results open the flashcard editor. Missing/invalid/non-positive
  `deckId` route arguments fall back to global search.
- **Deck sorting:** alphabetical, creation date, card count, and recently updated, each
  ascending or descending (defaults: recently updated, descending). Ties are deterministic by
  ascending deck id. Sorting is view-only and never mutates stored decks.
- **Flashcard filtering and sorting:** filters for all cards, due (`dueAt <= now`), upcoming
  (`dueAt > now`), and no review history (no review events); sorting by creation order, question
  alphabetically, or next review date, each ascending or descending (defaults: all cards,
  creation order, ascending). Filtering/sorting is read-only and preserves every card's review
  schedule and review history; filtered-empty state offers a reset to all cards.
- **Database unchanged:** Room schema remains **version 4**. `SearchDao` adds read-only queries,
  `FlashcardDao` adds a read-only `observeDeckCards` projection joining `card_review_state` and
  `EXISTS(review_events)`. No entity, schema, migration, or index was added; prior migrations
  and `1.json`–`4.json` are unchanged, and no destructive fallback exists. No SQLite index was
  added because leading-wildcard substring search cannot use a B-tree index.
- **No new dependency or permission:** Phase 6 uses existing Room, Compose, and Kotlin only. The
  manifest still declares zero permissions/features; badging shows only the AndroidX internal
  signature-level receiver permission and the implicitly added `faketouch` feature. All search
  and organization behavior is offline.
- **Tests:** **495 JVM tests passed** (0 failures/errors/skipped) across 43 classes, including 57
  new Phase 6 tests across five new classes and four existing test classes. **55 instrumented
  tests compiled** (48 prior + 7 new `SearchOrganizationRoomIntegrationTest` tests); they were
  **not executed** because no device/emulator/adb is available.
- **Lint:** `:app:lintDebug` completed with **0 errors, 1 warning** (the pre-existing
  `GradleDependency` advisory for `activity-compose 1.13.1`), and no other findings. Five unused
  Phase 6 string resources found by the first lint run were removed from both locales before the
  final verification.
- **Debug APK:** built and verified as `com.berlin2100.recallkit`, versionName `0.6.0`,
  versionCode `4`, minSdk `26`, targetSdk/compileSdk `37` (37.1 configured), size
  **15,823,962 bytes**, SHA-256
  **`edaf7da0cd6329937824eca2dee4e128d298c730b5deb77f9aa0a57f5ed8b35f`**, debug-signed with APK
  Signature Scheme v2 verified.
- **Preservation:** prior reports, schemas, migrations, and APKs were not overwritten or
  modified. This report and a new optional APK copy were added to Downloads as new files.
- **Device verification:** no device/emulator/adb is present locally; no instrumented or manual
  UI execution was performed. Manual steps are provided in Sections 5 and 6.

No staging, commit, or push was performed, and no Phase 7 work was started.

## 2. Changes in Phase 6

### 2.1 Version and build

- `app/build.gradle.kts`: `versionName = "0.6.0"`, `versionCode = 4`.
- No dependency, Gradle plugin, SDK, or manifest permission change was made. Phase 5's DataStore
  dependency remains the latest addition.

### 2.2 Domain, data, and utility additions

- `domain/model/Organization.kt` — `SortDirection`, `DeckSortOption` (`ALPHABETICAL`,
  `CREATION_DATE`, `CARD_COUNT`, `UPDATED_DATE`), `CardReviewFilter` (`ALL`, `DUE`, `UPCOMING`,
  `NO_REVIEW_HISTORY`), `CardSortOption` (`CREATION_ORDER`, `QUESTION_ALPHABETICAL`,
  `NEXT_REVIEW_DATE`), `CardMatchField` (`QUESTION`, `ANSWER`, `QUESTION_AND_ANSWER`),
  `DeckCardItem` (flashcard plus `dueAt`, `lastReviewedAt`, `hasReviewHistory`), `CardSearchMatch`
  (flashcard, deck id/title, match field), and `SearchResults` (deck and card matches with count/
  empty helpers).
- `domain/organization/Organizers.kt` — pure `DeckOrganizer.sort` and `CardOrganizer.organize`
  rules. Case-insensitive text comparison with deterministic ascending-id tie breaks; due/
  upcoming/no-history filter predicates; read-only outputs.
- `domain/repository/SearchRepository.kt` — `search(query, deckId)` returning a reactive
  `Flow<SearchResults>`.
- `domain/usecase/SearchUseCase.kt` — trims queries, returns `flowOf(SearchResults())` for blank
  queries or non-positive deck ids without touching storage, and delegates otherwise.
- `domain/usecase/GetDeckCardsUseCase.kt` — observes a deck's flashcards enriched with scheduling
  metadata, short-circuiting non-positive deck ids.
- `core/database/OrganizationProjections.kt` — `CardOrganizationRow` and `FlashcardSearchRow`
  read-only Room projections.
- `core/database/SearchDao.kt` — `searchDecks(pattern)`, `searchFlashcards(pattern)`, and
  `searchFlashcardsInDeck(deckId, pattern)` using `LIKE :pattern ESCAPE '\'`, deterministic
  `COLLATE NOCASE` ordering, and match-field flags computed in SQL. No schema change.
- `core/database/FlashcardDao.kt` — added read-only `observeDeckCards(deckId)` (`LEFT JOIN
  card_review_state`, `COALESCE` default due date, `EXISTS(review_events)` history flag).
- `core/database/RecallKitDatabase.kt` — exposes `searchDao()`; database version remains 4 and
  builder remains non-destructive.
- `core/utils/SearchTextMatcher.kt` — computes non-overlapping highlight ranges for trimmed
  queries with case-insensitive English and literal Persian substring matching.
- `data/repository/SearchRepositoryImpl.kt` — trims queries, returns empty results for blank/
  invalid scope without DAO calls, escapes `\`, `%`, and `_` into `%...%` `LIKE` patterns
  (`likePattern`), combines separate global deck/card flows or uses the deck-scoped card query,
  maps rows to domain results/match fields, and translates Flow failures to
  `DataAccessException` without swallowing cancellation.
- Mappers/repository extensions — search and organization projection mappings plus
  `FlashcardRepository.observeDeckCards(deckId)` backed by the DAO projection.
- `di/AppContainer.kt` — wires `SearchRepositoryImpl`, `SearchUseCase`, and
  `GetDeckCardsUseCase` into the manual container.

### 2.3 UI and navigation

- `feature/search/SearchViewModel.kt` — immutable `SearchUiState` (`query`, loading/failed,
  results, scoped deck id/title and scoped title failure, retry) with a `300 ms`
  (`SEARCH_DEBOUNCE_MS`) debounce for non-blank input, immediate reset for blank input,
  `flatMapLatest` reactive query observation, stale-result protection, independent scoped-deck
  title loading, and loading/error/retry handling.
- `feature/search/SearchScreen.kt` — existing Material 3 components/design tokens, localized
  strings, Clear action, idle/loading/error/empty states, grouped Deck and Flashcard sections,
  result count, deck title/question/answer previews, match-type labels, highlighted substrings,
  and clickable results navigating to deck details or the flashcard editor.
- `feature/flashcards/OrganizationControls.kt` — shared dropdown/chip controls for deck sort
  options and direction, and flashcard review filter/sort controls, with localized labels and
  RTL-aware layouts.
- `DeckListViewModel`/`DeckListScreen` — adds sort state (default `UPDATED_DATE` + `DESCENDING`)
  and applies `DeckOrganizer.sort` in UI state; top-bar global search action; sort controls.
- `DeckDetailsViewModel`/`DeckDetailsScreen` — loads enriched deck cards, applies
  `CardOrganizer.organize` with an injectable time provider, defaults to `ALL` +
  `CREATION_ORDER` + `ASCENDING`, exposes filter/sort state, `totalCardCount`, and
  `hasActiveFilter`, renders filter/sort controls and a filtered-empty state with reset action,
  and adds a top-bar deck-scoped search action while preserving card/deck CRUD and Study.
- `core/navigation/RecallKitRoutes.kt` — adds `SEARCH = "search"`, optional scoped
  `search?deckId={deckId}`, and `DEFAULT_SEARCH_DECK_ID = "-1"`; invalid/missing/non-positive
  deck ids resolve to global search.
- `RecallKitApp`/dashboard/deck screens/navigation — wires SearchViewModel, search entry points,
  and result navigation. `ic_search.xml` added. Existing screens, theme, language, backup/
  restore, quiz, review, document, and statistics behavior are preserved.
- `res/values/strings.xml` and `res/values-fa/strings.xml` — matching English/Persian search and
  organization strings; unused draft strings were removed in both locales after lint.

## 3. Lint results

Final combined verification run completed **BUILD SUCCESSFUL in 23m 56s**. `:app:lintDebug`
reported **0 errors, 1 warning, no other findings**:

| Severity | Location | Issue | Disposition |
|---|---|---|---|
| Warning | `gradle/libs.versions.toml:7` | `GradleDependency` — `activity-compose 1.13.1` available while `1.13.0` is pinned | Kept; dependency upgrades are out of scope |

An earlier lint pass flagged five unused Phase 6 string resources (`search_cd`,
`search_result_deck_cd`, `search_result_card_cd`, `sort_label`, `filter_label`). Because the UI
uses the shared localized labels and content descriptions directly, these unused entries were
removed from both English and Persian resources before the final verified build, after which
lint had no resource findings.

## 4. Verification results

All Gradle verification was run locally on Termux/ARM64 with the documented local-only flags:

```bash
./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug \
  :app:lintDebug --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx1280m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  --console=plain
```

### 4.1 JVM tests and instrumented test compilation

- JVM tests: **495 completed, 0 failed, 0 errors, 0 skipped** across 43 test classes (XML
  results in `app/build/test-results/testDebugUnitTest/`).
- Instrumented tests: **55 tests across 8 classes compiled** via
  `:app:compileDebugAndroidTestKotlin`; **not executed** (no device/emulator/adb). The new
  `SearchOrganizationRoomIntegrationTest` adds 7 compile-verified real-Room tests for global and
  in-deck search, question/answer/deck-title matches, Persian partial matches, literal `%`/`_`
  wildcard handling, empty/invalid scope, `SearchUseCase` integration, and the
  `observeDeckCards` schedule/history projection.

| Verification area | Result |
|---|---|
| JVM unit tests (`:app:testDebugUnitTest`) | **495 passed**, 0 failures/errors/skipped, 43 classes |
| Instrumented test compilation (`:app:compileDebugAndroidTestKotlin`) | **55 tests in 8 classes compiled**, not executed |
| Android lint (`:app:lintDebug`) | **0 errors, 1 warning**, no other findings |
| Debug APK (`:app:assembleDebug`) | **Built**, versionName `0.6.0`, versionCode `4` |

Phase 6 JVM test additions/updates:

| Test class | Tests | Coverage summary |
|---|---|---|
| `OrganizationSortersTest` (new) | 8 | deck sorts, directions, tie-breaking, Persian text, card review filters (all/due/upcoming/no history), card sorts, schedule/history preservation |
| `SearchTextMatcherTest` (new) | 6 | English case-insensitive ranges, Persian literal match, trim, non-overlap, repeated matches, special characters, empty ranges |
| `SearchRepositoryImplTest` (new) | 15 | partial title/question/answer/deck/global/scoped/Persian matches, match-field classification, LIKE escaping, wildcards matched literally, empty results, reactive updates, error wrapping, empty/invalid scope without DAO calls |
| `SearchOrganizationUseCasesTest` (new) | 6 | query trimming, blank/invalid scope short-circuiting, search delegation, deck-card use-case delegation |
| `SearchViewModelTest` (new) | 13 | idle/loading/debounce/trimmed input/empty results/error/retry/clear/scoped deck title/invalid scope fallback/reactivity/query replacement/stale results |
| `DeckDetailsViewModelTest` (existing, +4) | 13 | review filters, sorts, filtered-empty and reset, retry/error handling |
| `DeckListViewModelTest` (existing, +3) | 11 | default sort/direction, alphabetical/creation/card-count sorts, non-mutation of stored decks |
| `FlashcardRepositoryImplTest` (existing, +2) | 15 | deck-card organization projection mapping and error wrapping |
| `RecallKitRoutesTest` (existing, assertions updated) | 6 | search route/builder and deck-scope argument validation/fallback |

`MainDispatcherRule` and `kotlinx-coroutines-test` control the main dispatcher; no Mockito or
new test dependency was added.

### 4.2 APK verification

| Property | Value |
|---|---|
| Path | `<repo-root>/app/build/outputs/apk/debug/app-debug.apk` |
| Size | **15,823,962 bytes** (~15.09 MiB) |
| SHA-256 | **`edaf7da0cd6329937824eca2dee4e128d298c730b5deb77f9aa0a57f5ed8b35f`** |
| Package | `com.berlin2100.recallkit` |
| versionCode / versionName | **`4`** / **`0.6.0`** |
| minSdk / targetSdk / compileSdk | `26` / `37` / `37` (37.1 specified in Gradle) |
| Launchable activity | `com.berlin2100.recallkit.MainActivity` |
| Signing | Debug certificate `C=US, O=Android, CN=Android Debug`; APK Signature Scheme v2 verified (v1/v3/v3.1/v3.2/v4 false); RSA 2048-bit; cert SHA-256 `fb4136287e838ee6c31b15fd55372dd219f0dbdbfa00ff27f35851217a33ce82`; cert SHA-1 `66f43dbf2a6a1e8c28c9d49a1d27761dc0684052`; public key SHA-256 `c851d21bab159ec3b341a4c85e51c0c582613288d8ca0fa0fff52d46d5c8ff2a` |
| Permissions | Manifest declares **zero permissions/features**; `aapt2 dump badging`/`dump permissions` show only the AndroidX signature-level `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` and implicit `android.hardware.faketouch`; no storage, internet, or other permissions |
| APK copy | `<downloads-dir>/RecallKit_Phase_6_v0.6.0-vc4_debug.apk` (15,823,962 bytes, identical SHA-256 `edaf7da0cd6329937824eca2dee4e128d298c730b5deb77f9aa0a57f5ed8b35f`) |

The APK was rebuilt after the final resource cleanup and before final verification.

### 4.3 Room schema, migrations, and resources

- Room schema remains **version 4**; no entity, schema, migration, or database builder change
  was made. `SearchDao` and `observeDeckCards` add read-only queries/projections only.
- Preserved schema digests:
  - `1.json`: `f38f0e729ea0a3366d3bfea831a99be6eaf3097c1b717434df4d6f525a809e99`
  - `2.json`: `608b41646ce8166ecb96d8704c9d4e90e7c4fa95a402ad6efac81c870995c1af`
  - `3.json`: `9dae3ff5ae90dbcd136c2e6228d4b47c0a777aff3087a2225c881d4fba63298b`
  - `4.json`: `2d202ef2109964dda20f611a50c6825e2d17aabe9c5531bbff9abb1071b094a0`
- No destructive migration fallback is used.
- Resource parity: **385 strings + 15 plurals** in each of `values/strings.xml` and
  `values-fa/strings.xml` (400 entries per locale), identical key sets, zero duplicates.
- Full string parity was checked with a sorted key diff between the two locales.

### 4.4 Documentation updated

- `README.md` — Phase 6 status/features, version 0.6.0/vc4, search and organization summary,
  updated test counts/layout/coverage/verification notes and report link.
- `docs/ARCHITECTURE.md` — Phase 6 packages, models, DAOs/projections, repositories, use cases,
  DI tree, presentation/navigation, screens table, localization counts, testing notes, and
  Phase 6 delivered evolution.
- `docs/DEVELOPMENT_SETUP.md` — compile-only Phase 6 test notes, counts, schema/search notes,
  no new dependency, CI and device caveats.
- `docs/PHASE_6_REPORT.md` — this report; a separate copy was placed in Downloads without
  overwriting prior files.

## 5. Known limitations

1. **Instrumented tests not executed:** all 55 instrumented tests (including the 7 new
   `SearchOrganizationRoomIntegrationTest` tests) were compiled only. No device/emulator/working
   adb exists locally, and CI does not run connected tests. Real-device Room search, LIKE
   semantics, and `observeDeckCards` behavior remain unverified on-device.
2. **No device UI verification:** search debounce/highlighting/navigation, deck/card sort and
   filter controls, RTL/LTR, Light/Dark, and Persian text rendering were not manually executed on
   a device; no screenshots were captured. They are covered by JVM tests, compilation, resource
   parity, and code review.
3. **No real user data touched:** no migration or destructive database operation was run on
   real user data; schema version 4 and prior migrations are unchanged.
4. **Lint remaining warning:** the pre-existing `GradleDependency` advisory for
   `activity-compose 1.13.1` remains because dependency upgrades were out of scope.
5. **Debug build only:** only the debug APK was built. It is signed with the same debug
   certificate as prior builds; if Android reports a signature mismatch, do not uninstall or
   clear data — stop and resolve signing first.
6. **No release/CI execution:** the repository remains uncommitted/unpushed, so GitHub Actions
   has not run. No Phase 7 work was started. PDF text extraction/search/OCR/highlights remain out
   of scope; search covers deck titles and flashcard questions/answers only.

## 6. Installation instructions for Android 11 (preserve existing app data)

**Important:** these steps are for the user to run on their Android 11 device. They were **not**
executed in this environment.

### Before installing

- Do **not** uninstall RecallKit and do **not** clear its storage/data.
- The existing app must be `com.berlin2100.recallkit` and the new APK must be signed with the
  same debug certificate for Android to accept an in-place update. If installation fails with a
  signature mismatch, stop and do not uninstall.
- Keep a copy of the APK, for example
  `<downloads-dir>/RecallKit_Phase_6_v0.6.0-vc4_debug.apk`.

### Option A — Install via `adb` from Termux (recommended if `adb` is available)

```bash
adb devices
adb install -r "<downloads-dir>/RecallKit_Phase_6_v0.6.0-vc4_debug.apk"
```

`-r` reinstalls while keeping app data. Because versionCode is `4` (higher than the existing
`3`), this is an update, not a downgrade. Do not use `adb uninstall` or `pm clear`.

### Option B — Install from the Android 11 device directly

1. Copy the new APK to the device (for example to Downloads) and open it with the Files app.
2. If prompted, allow **Install unknown apps** for the Files app, then return to the APK.
3. Tap **Update** / **Install** (not Uninstall). Android should update RecallKit in place because
   versionCode is `4` and package/signing match.
4. If the device shows a signature conflict or is not installed, stop; do not uninstall or clear
   app data.

### After installing (quick confirmation)

- Open **Settings → Apps → RecallKit** and confirm version `0.6.0` (versionCode `4` where shown).
- Launch RecallKit and verify existing decks, flashcards, review history, documents, quiz
  attempts, and settings remain present.

## 7. Manual testing checklist for Android 11

Record pass/fail and any screenshots/notes; these steps are **not yet executed**.

1. **Update and data preservation**
   - Install over the existing build without uninstalling/clearing data.
   - Confirm app launches with all pre-existing decks, flashcards, review state/history,
     documents, quiz history, and stats intact.
2. **Search access and idle state**
   - Tap the search action in the Dashboard top bar and Deck List top bar; confirm the Search
     screen opens with a focused field, localized placeholder, and idle state.
   - Confirm the Clear action appears only with text and resets to idle.
3. **Global search matches**
   - Search a partial deck title, a partial question, and a partial answer; confirm matching
     results appear after the short debounce in the correct Deck/Flashcard sections with result
     count, deck title/question/answer preview, match-type labels, and visible highlights.
   - Search an English word in different letter cases (e.g. `cell`/`CELL`) and confirm matches.
   - Search a Persian partial word and confirm Persian matches appear and highlight correctly.
   - Search special characters such as `%` and `_`; confirm only literal matches appear.
4. **Scoped search and navigation**
   - Open a deck, tap its search action, and confirm results are restricted to that deck; verify
     global search still spans all decks.
   - Tap a Deck result and confirm deck details opens; tap a Flashcard result and confirm the
     flashcard editor opens with the card.
   - Test empty results (e.g. `zzzz`), a blank/whitespace query, and back/close navigation.
5. **Deck organization**
   - On the Deck List, cycle sort options (Alphabetical, Creation date, Card count, Recently
     updated) and toggle ascending/descending; confirm order changes correctly and deck data is
     unchanged after reopening.
6. **Flashcard filters and sorts**
   - In Deck Details with cards in due, upcoming, no-history, and reviewed states, test All,
     Due, Upcoming, and No review history filters; confirm reviewed schedules/history are not
     modified.
   - Cycle creation order, question (A–Z), and next review date in both directions; confirm the
     card count header still reflects the deck total and filtered-empty shows the reset action.
7. **Language, RTL/LTR, theme, and persistence**
   - Switch English/Persian and System/Light/Dark in Settings; confirm search/organization labels
     localize, Persian is RTL, English is LTR, both themes render correctly, and choices persist
     after force-stop/reopen.
8. **Error/retry and regression checks**
   - If practical, verify a simulated storage failure shows the localized search error with
     Retry without crashing (only with disposable test data).
   - Confirm existing dashboard, Study, review, documents/PDF reader, quiz, statistics, and
     backup/restore flows still work after upgrading.

## 8. Paths and repository state

- **New debug APK (versionCode 4):**
  `<repo-root>/app/build/outputs/apk/debug/app-debug.apk`
- **Optional install copy of Phase 6 APK:**
  `<downloads-dir>/RecallKit_Phase_6_v0.6.0-vc4_debug.apk`
  (15,823,962 bytes, SHA-256
  `edaf7da0cd6329937824eca2dee4e128d298c730b5deb77f9aa0a57f5ed8b35f`)
- **This report (in repo):** `<repo-root>/docs/PHASE_6_REPORT.md`
- **External report copy:** `<downloads-dir>/RecallKit_Phase_6_Report.md`
- **Branch / commits:** `main`; 0 commits; nothing staged, committed, or pushed. All project
  files remain untracked. No prior report, schema, migration, or APK was overwritten; no Phase 7
  work was started.
- **Prior artifacts preserved:** Phase 0–5 reports and Phase 4/4.1/5 APKs remain in `docs/` and
  `<downloads-dir>/` unchanged, including
  `<downloads-dir>/RecallKit_Phase_5_Report.md` and
  `<downloads-dir>/RecallKit_Phase_5_v0.5.0-vc3_debug.apk`.
