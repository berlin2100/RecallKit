# Phase 10.1 Report — Public GitHub Pre-publication Audit

**Project:** RecallKit (`<repo-root>`)
**Audit date:** 2026-12-25
**Target repository:** `https://github.com/berlin2100/RecallKit` (public)
**Final status:** **AUDIT ONLY — NOTHING PUBLISHED.**

No Git state was changed: nothing was added, staged, committed, pushed, or configured as a
remote. No application source, build logic, resources, dependencies, `.gitignore`, or public
documentation was changed. The only new files produced by this audit are this report and its
copy in Android Downloads.

---

## 1. Executive summary

The project is technically clean from a secret-exposure standpoint: **no API keys, tokens,
passwords, private keys, signing keystores, or credential-bearing files were found** in the
working tree. The Android app declares zero permissions, uses no network libraries or remote
endpoints, and the current debug APK is ignored by Git. The existing GitHub Actions workflow has
least-privilege `contents: read` permissions and references no secrets.

Before public publication, the following items should be addressed with approval and without
using the risky git operations prohibited by this phase:

| Priority | Finding | Severity |
|---|---|---|
| 1 | **No `LICENSE` file.** A public repository without an explicit license defaults to all-rights-reserved; choose and add a license before announcing a public release. | Publication / legal gap |
| 2 | **GitHub Actions are referenced by mutable tags, not immutable commit SHAs.** | Medium (supply chain) |
| 3 | **Local machine paths in public docs/reports** (local Termux home paths and shared-storage paths; 47 Termux and 44 shared-storage references across 14 docs; sanitized in Phase 10.2). | Low (privacy/hygiene) |
| 4 | **`.gitignore` lacks several common secret/environment patterns** (`.env*`, `.p12/.pfx/.pem/.key`, `signing.properties`, `google-services.json`, etc.). No such files currently exist. | Low (defense in depth) |
| 5 | **Pre-publication status text will become stale after first push** (README "Repository status" / CI "has not yet run", and DEVELOPMENT_SETUP wording still says Phase 1–7/1–8). | Low (documentation accuracy) |
| 6 | `.gitignore`/project-hygiene check: **`local.properties`** exists with a machine-specific SDK path, but is correctly ignored. | Informational |
| 7 | No existing commits, no remote configured, all project files untracked (expected for a fresh local repository). | Process status |

No critical or high-severity secret leak was identified. Details, evidence, and exact proposed
changes are below.

---

## 2. Git audit

Observed state (read-only commands; no Git state changed):

| Item | Result |
|---|---|
| Current branch | `main` (HEAD is unborn/initial; no commits exist yet) |
| Commit count | **0** (`git rev-list --count --all` = 0; no refs/tags/stashes) |
| Tracked files | **0** (`git ls-files` is empty) |
| Staged files | **0** (`git diff --cached --name-only`) |
| Remotes | **None** (`git remote -v` and local `remote.*` config are empty) |
| Target remote | `https://github.com/berlin2100/RecallKit` is **not configured** locally |
| Local Git config | Only core repository settings; no `remote.*`, `user.name`, or `user.email` configured locally |
| Untracked, not ignored | **285 pre-existing project files**; **286 including this new report** |
| Ignored local/generated files | **4,034** entries, all under build/cache/local configuration locations |

Untracked-file breakdown before this report was added: `app/` 259, `docs/` 14, `gradle/` 3,
and 9 top-level files (`README.md`, `.gitignore`, `.editorconfig`, `build.gradle.kts`,
`settings.gradle.kts`, `gradle.properties`, `gradlew`, `gradlew.bat`; `.github/` contributes
one workflow file). After adding this report, `docs/` contains 15 files.

Ignored files are concentrated in:

- `app/build/` (3,647 files, including the debug APK and generated reports/tests)
- `.gradle/` (configuration cache, checksums, build output cleanup, etc.)
- `build/` (reports)
- `local.properties` (1 file, ignored)
- `.kotlin/` (local Kotlin session/cache directory)

There is no existing commit history to audit for historical secrets, and no branch/remote
history has been published. Because there are zero commits, `git branch -a` shows no branch
refs yet, although `git branch --show-current` reports the unborn branch name `main`.

---

## 3. Security audit

### 3.1 Scope and method

- Scanned **285 UTF-8 text files** across source, Gradle/configuration, workflows, resources,
  documentation, and scripts (excluding `.git/`, `.gradle/`, `.kotlin/`, and build output).
- Pattern classes checked included private-key blocks, AWS/GitHub/Google/Slack/Stripe/OpenAI-style
  keys, embedded-URL credentials, literal bearer tokens, credential assignments
  (`password`, `secret`, `api_key`, `token`, `storePassword`, `keyPassword`, etc.), and signing
  configuration literals.
- Binary files were reviewed by filename/type and APK metadata/signature inspection; the Gradle
  wrapper JAR and debug APK were not treated as text.
- Only file paths/line locations and risk categories were emitted during scanning; **no matched
  secret values were printed** (there were none to print).

### 3.2 Findings

| ID | Severity | Finding | Details / risk |
|---|---|---|---|
| SEC-1 | Informational | **No hardcoded secrets found** | 0 hits for all secret patterns across 285 text files. No `.env`, `.env.*`, private key, keystore, `keystore.properties`, or signing config files exist in the working tree. |
| SEC-2 | Informational | **No remote/network credentials or endpoints** | Source URLs are limited to XML namespace URIs (`schemas.android.com`). `gradlew`/`gradlew.bat` contain standard Apache/Gradle documentation URLs. No API keys, auth headers, SDK keys, or private service endpoints found. |
| SEC-3 | Low | **Missing future-proof secret ignore patterns** | `.gitignore` protects existing `*.jks`, `*.keystore`, `keystore.properties`, and `local.properties`, but does not ignore `.env*`, `*.p12`, `*.pfx`, `*.pem`, `*.key`, `*.cer`, `*.der`, `signing.properties`, or Google services config files. None currently exist; risk is accidental future commit. See §4. |
| SEC-4 | Informational | **Debug certificate is public debug material** | The only APK in the tree is ignored under `app/build/` and is signed with the standard Android debug certificate (`CN=Android Debug`). This is not a private signing credential and is expected for debug builds; never use it for production signing. No release keystore is present. |
| SEC-5 | Low / Informational | **Local machine path file exists but is ignored** | `local.properties` exists and contains only the `sdk.dir` key with a local Termux Android SDK path (value not reproduced here). `git check-ignore` confirms it is ignored by `.gitignore` rule `local.properties`. It must never be force-added. |
| SEC-6 | Low | **Local environment paths in docs/reports** | 14 documentation files contained 47 occurrences of local Termux home paths and 44 occurrences of shared-storage paths (sanitized in Phase 10.2). These were not secrets, but were machine-specific development context. See §6 and §8. |
| SEC-7 | Medium | **Unpinned GitHub Actions references** | Workflow actions use mutable major-version tags rather than full commit SHAs. A compromised/moved tag could execute unexpected code in CI; read-only token and absence of secrets limit blast radius, but it could manipulate build artifacts. See §5. |

False-positive keyword matches in docs were prose only (for example, “password-protected PDFs”
and “pending authorization”); no actual credential values were found.

### 3.3 Sensitive/local files and their disposition

| Path / pattern | Present now? | Git status | Required action |
|---|---:|---|---|
| `local.properties` | Yes | **Ignored** (verified) | Keep untracked/ignored; never commit; contains machine-specific SDK path only. |
| `.env`, `.env.*` | No | Not ignored (no file) | Add ignore rules (proposed §4). |
| `*.jks`, `*.keystore`, `keystore.properties` | No | Currently ignored | Keep ignored; never add signing material. |
| `*.p12`, `*.pfx`, `*.pem`, `*.key`, `*.cer`, `*.der`, `*.mobileprovision` | No | Not currently ignored | Add ignore rules (proposed §4). |
| `signing.properties`, `release-keystore.properties` | No | Not currently ignored | Add ignore rules (proposed §4). |
| `google-services.json`, `GoogleService-Info.plist` | No | Not currently ignored | Add ignore rules if future use is ever possible; project remains offline. |
| `.gradle/`, `.kotlin/`, `build/`, `app/build/` | Yes | **Ignored** (verified) | Keep excluded; generated caches/reports and the debug APK must not be committed. |
| `app/build/outputs/apk/debug/app-debug.apk` | Yes | **Ignored** (verified) | Do not commit; see release strategy in §7. |
| `gradle/wrapper/gradle-wrapper.jar` | Yes | **Not ignored** (verified) | Keep included; it is required for the Gradle wrapper and is not a secret. |
| `app/schemas/.../RecallKitDatabase/1.json`–`4.json` | Yes | **Not ignored** | Keep included intentionally; reviewed source-controlled Room schemas. |

---

## 4. `.gitignore` audit

Current `.gitignore` (39 lines) correctly covers:

- **Gradle/Android/Kotlin/local build:** `local.properties`, `.gradle/`, `build/` (matches
  nested `app/build/`), `.kotlin/`, `.externalNativeBuild/`, `.cxx/`, `*.apk`, `*.aab`, `*.ap_`,
  `*.dex`, `*.class`, `lint-results*.html/xml/txt`;
- **IDE:** `.idea/`, `*.iml`, `*.ipr`, `*.iws`, `captures/`;
- **Signing basics:** `*.jks`, `*.keystore`, `keystore.properties`;
- **OS/editor noise:** `.DS_Store`, `Thumbs.db`, `*.swp`;
- **Wrapper exception:** `!gradle/wrapper/gradle-wrapper.jar` (the wrapper JAR is currently
  not ignored and should be committed; this negation is harmless even though there is no
  broader `*.jar` rule).

Verified ignored/not-ignored behavior with `git check-ignore`:

- Ignored: `local.properties`, `app/build/outputs/apk/debug/app-debug.apk`, `.gradle/...`,
  `.kotlin/...`.
- Not ignored (correctly): `gradle/wrapper/gradle-wrapper.jar`,
  `app/schemas/.../RecallKitDatabase/4.json`, source/tests/docs/README.

### 4.1 Proposed `.gitignore` additions (not applied — awaiting approval)

```gitignore
# Environment files
.env
.env.*
!.env.example

# Additional secret / signing formats
*.p12
*.pfx
*.pem
*.key
*.cer
*.der
*.bks
*.mobileprovision
signing.properties
release-keystore.properties

# Optional service credential files (not used by this offline app)
google-services.json
GoogleService-Info.plist

# Local profiling / IDE artifacts
*.hprof
*.log
.navigation/
```

These rules would not hide source, Gradle wrapper JAR, Room schemas, docs, or build scripts.
Existing `.gitignore` rules for `*.jks`, `*.keystore`, `keystore.properties`, `local.properties`,
and build directories should remain. No `.gitignore` edit was made during this audit.

---

## 5. GitHub Actions audit

Workflow inspected: `.github/workflows/android-ci.yml` (57 lines).

| Area | Observation | Assessment |
|---|---|---|
| Triggers | `push` to `main`, `pull_request`, `workflow_dispatch` | Normal; no `pull_request_target` or privileged trigger. |
| Permissions | Top-level `permissions: contents: read` | **Least privilege, good.** No write permissions requested. |
| Secrets/token handling | No `${{ secrets.* }}` references; no token used in commands; checkout uses default token | No credentials exposed in workflow YAML or logs. |
| Actions used | `actions/checkout@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6`, `android-actions/setup-android@v4`, `actions/upload-artifact@v7` | **Mutable major-version tags, not SHA-pinned (Medium supply-chain risk).** Third-party actions `gradle/actions/...` and `android-actions/...` deserve particular pinning. |
| Checkout credentials | Default checkout behavior persists the GitHub token in local Git config inside the runner | Recommend `persist-credentials: false` for this read-only build job. |
| Build commands | Runs `lintDebug`, `testDebugUnitTest`, `assembleDebug` with `--stacktrace` | No secret inputs; `--stacktrace` output could contain paths but no secrets are configured. |
| Artifacts | Uploads only `app/build/outputs/apk/debug/app-debug.apk` as `recallkit-debug-apk`, `if-no-files-found: error`, retention 14 days | Reasonable for a debug artifact; no credentials. Do not treat debug artifact as production-signed release. |
| Other controls | Job timeout 30 minutes; concurrency cancel-in-progress; Gradle distribution checksum pinned in wrapper properties | Good hygiene. Consider adding Gradle wrapper validation if desired. |
| Execution status | Workflow has **not yet run** on GitHub (no commit/push yet) | First run must be verified after publication; docs currently state this accurately. |

Recommended workflow hardening (not applied; requires approval):

1. Pin every action to a full 40-character commit SHA, with a comment showing the intended
   release tag; verify the referenced action versions exist first. This applies to all five
   actions, including `actions/*`.
2. Add `persist-credentials: false` under `actions/checkout` (no step pushes to the repo).
3. Optionally enable Dependabot for GitHub Actions to keep pinned SHAs current.
4. Keep `permissions: contents: read`; do not add write permissions or repository secrets for
   this CI job. If production release signing is added later, keep keystore material in
   protected GitHub Actions secrets/environments and never in the repository.
5. Confirm the workflow's action versions resolve and the first run passes after the initial
   push; update README/DEVELOPMENT_SETUP CI statements only with observed results.

No credentials appear in logs or commands in the current workflow.

---

## 6. Documentation audit

Reviewed `README.md` (686 lines), `docs/ARCHITECTURE.md` (997 lines), and
`docs/DEVELOPMENT_SETUP.md` (287 lines), plus all 14 existing docs/reports for links and
privacy.

### 6.1 Verified accurate

| Documentation claim | Code/APK evidence |
|---|---|
| Project name **RecallKit** | Gradle `rootProject.name = "RecallKit"`, app label `RecallKit`, README title. |
| Package/application ID `com.berlin2100.recallkit` | Manifest namespace/application ID in `app/build.gradle.kts`; APK badging `package: name='com.berlin2100.recallkit'`. |
| Version `0.8.0` / versionCode `6` | Matches `app/build.gradle.kts` and debug APK metadata. |
| minSdk 26, targetSdk 37, compileSdk 37.1 | Matches Gradle/APK metadata and docs. |
| Offline app with zero permissions | Manifest has no `<uses-permission>`; APK badging has only AndroidX's auto-generated signature permission; no network/remote service dependencies or endpoints found. |
| Feature set (decks/flashcards/SM-2/documents PDF reader/quiz/statistics/settings/backup/search) | Matches source package structure, tests, and Phase reports; Phase 8 removal remains documented. |
| Test/build status | README/DEVELOPMENT_SETUP state 510 JVM tests, 56 instrumented tests (compile-only, not executed), pre-existing lint warning, and no physical-device verification; consistent with Phase 9 verification and docs. No false "device tested" claim found. |
| Build instructions | Wrapper commands (`lintDebug`, `testDebugUnitTest`, `assembleDebug`, `:app:compileDebugAndroidTestKotlin`) match Gradle modules and workflow steps; relative Markdown links checked: **0 broken links**, code fences balanced. |

### 6.2 Documentation findings

| ID | Severity | Finding and proposed correction (not applied) |
|---|---|---|
| DOC-1 | Publication / legal gap | **No `LICENSE` file** and no license section in README. Add an explicitly chosen license (or document proprietary terms) before public release. Requires product-owner decision. |
| DOC-2 | Low (privacy/hygiene) | **Local paths in public docs (resolved in Phase 10.2).** At audit time, `docs/DEVELOPMENT_SETUP.md:199` contained a local Termux home path, and the 12 historical reports contained 46 Termux path references and 44 shared-storage path references. They contained no secrets, emails, UIDs, or private IPs, but were machine-specific. Phase 10.2 sanitized repository paths to `<repo-root>`, shared-storage paths to `<downloads-dir>`, and other Termux paths to generic placeholders. Keep useful verification evidence; see §8. |
| DOC-3 | Low | **Stale status wording that should be refreshed after first push.** README "Repository status" says all files are untracked pending authorization, CI says "has not yet run on GitHub"; these are accurate today but become stale the moment the initial commit/push happens. Update after publication and only add a CI badge/claim once the workflow actually runs. |
| DOC-4 | Low | **Stale phase wording in DEVELOPMENT_SETUP:** says "current Phase 1–7 baseline (as in Phases 1–7)" after Phase 9 added the startup animation, and says "No commit or push is made by the Phase 1–8 work so far ... workflow file unchanged from Phase 0/1/2". Update to neutral/current wording. |
| DOC-5 | Low | **README project layout/docs list** predates this audit report; once approved/kept, add `docs/PHASE_10_1_GITHUB_AUDIT_REPORT.md` (and any new `LICENSE`/docs) to layout and Documentation links. README currently has no canonical GitHub repository URL; optionally add after publication. |
| DOC-6 | Low | **Stale XML comments:** `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml` still say "RecallKit stores no user data in Phase 0". Actual app later stores study data/settings and uses these Android backup rules. Updating these comments is comment-only and does not change behavior, but should be proposed/approved separately. |
| DOC-7 | Informational | Documentation is otherwise professional and transparent: it states no physical device/adb verification, compile-only instrumented tests, the pre-existing lint warning, and debug-only signing. No credentials, personal emails, or suspicious personal identifiers found in docs. |

---

## 7. APK and release audit

### 7.1 Current debug APK metadata (read-only inspection)

| Property | Value |
|---|---|
| Path | `app/build/outputs/apk/debug/app-debug.apk` (ignored, not in Git) |
| Size | `16,119,162` bytes |
| SHA-256 | `eb138d0bbb6fe8614784b6813a4fa0d0ec257b225a77ab44d76f87cad2cf7cb9` |
| Package / version | `com.berlin2100.recallkit`, versionName `0.8.0`, versionCode `6` |
| SDKs | minSdk 26, targetSdk 37, compileSdk 37 |
| Build type | `application-debuggable` (debug build) |
| Permissions | Manifest declares zero permissions; APK badging contains only AndroidX auto-generated `com.berlin2100.recallkit.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` signature permission |
| Signature | Verifies with APK Signature Scheme v2; signer certificate DN `C=US, O=Android, CN=Android Debug`; certificate SHA-256 `fb4136287e838ee6c31b15fd55372dd219f0dbdbfa00ff27f35851217a33ce82` |
| Secret material | No private key/keystore in repository; debug certificate is the public Android debug cert |

Checksum and size match the Phase 9 report. There are no other APK/AAB files outside ignored
build output (`*.apk`/`*.aab` are covered by `.gitignore`).

### 7.2 Recommendation

- **Do not commit debug APKs to Git.** The existing `.gitignore` rules (`*.apk`, `*.aab`,
  `build/`) are correct and should remain. Generated build output should only be a CI artifact
  or a release attachment.
- **Safe release asset strategy:** for public releases, attach binaries to a **GitHub Release**
  built from a tagged commit, publish a SHA-256 checksum alongside, and label debug artifacts as
  debug/pre-release. Keep the current 14-day CI artifact for development only. If a production
  release is needed later, configure a proper release signing key via protected GitHub Actions
  secrets/environment; never add keystores, passwords, or `keystore.properties` to Git.
- The current APK is debug-signed and debuggable, so it is suitable only as a development/test
  artifact, not a production-quality public release binary. No private signing credentials are
  present.

---

## 8. Privacy review

- **No secrets exposed** in docs or reports; no API keys/tokens/passwords found.
- **No personal emails, Android app UIDs, private IP addresses, or phone/contact details** were
  detected in the scanned repository files. `berlin2100` appears as the intended package/owner
  namespace.
- **Useful development documentation:** phase reports, architecture decisions, verification
  commands/results, limitations, schema/test evidence, and startup/UI notes are valuable public
  engineering records and contain no credentials or on-device user data.
- **Private/local details to sanitize:** 47 Termux path mentions and 44 shared-storage
  Downloads path mentions across 14 docs (12 historical reports plus DEVELOPMENT_SETUP), plus an
  ignored `local.properties` containing only a local SDK path. They are low-risk environment
  details rather than personal identifiers, but cleaning them improves public professionalism
  and avoids implying a specific developer machine layout. Internal "pending authorization" /
  "copy to Downloads" workflow wording in reports can also be generalized or clearly labeled as
  historical process notes.
- No real user databases, PDF documents, backups, or app-private data files exist in the
  repository working tree; only source, exported Room schema JSON, docs, and ignored build
  outputs are present.

---

## 9. Exact remaining steps before public publication

None of the following was executed in this audit; they require explicit approval/authorization
where noted.

1. **Approve and apply `.gitignore` hardening** (§4.1): add `.env*`, additional key/signing
   patterns, and local profiling/log ignores; verify `local.properties`, build dirs, and APK
   remain ignored, while wrapper JAR and Room schemas remain included.
2. **Resolve the license:** choose a license and add a `LICENSE` file plus a brief README
   license section (requires owner/legal decision).
3. **Approve and apply documentation cleanup:**
   - Sanitize local paths in `docs/DEVELOPMENT_SETUP.md` and the 12 historical reports per §6.2,
     preserving useful technical/verification content.
   - Update stale phase/status wording in `docs/DEVELOPMENT_SETUP.md`, and after the initial
     push update README "Repository status"/CI "has not yet run" statements with observed
     facts.
   - Add `docs/PHASE_10_1_GITHUB_AUDIT_REPORT.md` (and any new docs) to README layout/links.
   - Optionally update stale Phase 0 comments in `backup_rules.xml`/`data_extraction_rules.xml`
     (comment-only, no behavior change).
4. **Harden GitHub Actions** (§5): pin all five actions to verified full commit SHAs, add
   `persist-credentials: false` to checkout, keep `contents: read`, optionally add wrapper
   validation/Dependabot. Do not add release credentials for CI.
5. **Re-verify pre-commit hygiene:** with approval, inspect `git status --ignored`, confirm
   `local.properties`, `.gradle/`, `.kotlin/`, `build/`, `app/build/`, and debug APK are not
   staged; run a final secret scan; keep `gradle/wrapper/gradle-wrapper.jar` and Room schemas
   included.
6. **With explicit authorization only:** create the initial commit, configure the remote
   `https://github.com/berlin2100/RecallKit.git` (not configured now), and push `main` to the
   public target. Do not rewrite history (there is none) or force-add ignored files.
7. **Verify first publication states:** confirm the GitHub repository is the intended public
   target, confirm the first Android CI workflow run passes (lint/tests/assembleDebug), and then
   update README CI/repository-status claims only with real observed results. Do not claim
   instrumented/device tests were executed; they remain compile-only locally.
8. **Publish release assets safely if desired:** create a tagged GitHub Release with a clearly
   labeled debug artifact or separately signed release build and include its SHA-256. Current
   debug APK checksum if reused for a pre-release artifact: `eb138d0bbb6fe8614784b6813a4fa0d0ec257b225a77ab44d76f87cad2cf7cb9`.
9. **Optional ongoing repository settings:** enable GitHub secret scanning/push protection,
   dependency/action update monitoring, and branch protection as appropriate for a public repo.

---

## 10. Audit scope and artifacts

- **Repository state changed:** only added this audit report
  (`docs/PHASE_10_1_GITHUB_AUDIT_REPORT.md`). No source, build, resource, `.gitignore`, public
  documentation, or Git metadata modifications.
- **Downloads copy:** `RecallKit_Phase_10_1_GitHub_Audit_Report.md` created under a new
  non-overwriting name; existing Downloads artifacts were not modified or deleted.
- **Git operations performed:** read-only inspection only; no add/stage/commit/push/remote
  changes.
- **Verification commands performed:** read-only file/pattern scans, `git status`/`check-ignore`
  inspection, Markdown relative-link/fence checks, `aapt2 dump badging`/`permissions`, and
  `apksigner verify --print-certs`.

**Final status: AUDIT ONLY — NOTHING PUBLISHED.**

> **Post-audit update (Phase 10.2):** the MIT `LICENSE`, `.gitignore` hardening, verified
> GitHub Action SHA pins, local-path sanitization, documentation updates, and XML comment
> corrections have been applied. This document retains the Phase 10.1 audit snapshot.
