# MoneyTask — Pre-Publication Security Audit (`PUBLICATION_SECURITY_AUDIT.md`)

**Date:** 2026-12-17  
**Version Audited:** `1.0.0` (Build `1`, `applicationId = "com.moneytask.app"`)  
**Target Public Repository:** `https://github.com/dikshant363/MoneyTask` (intended visibility: Public)  
**Baseline Commit Inspected:** `f28e20e2a45c74efd901e123e52e8dd5d420a1ce` (`feat(phase-10): Comprehensive Quality Assurance`, branch `main`) + uncommitted Phase 11 release changes

---

## 1. Executive Summary
A full pre-publication audit was executed across the Git object database (all 6 commits `b069af9`..`f28e20e`), `.gitignore`, Gradle release signing configuration, local release artifacts, GitHub Actions workflow definitions, and all documentation files prior to creating the public GitHub repository.

- **Credentials, Keys, Databases, and Binaries in Git History:** **CLEAN (`PASS`)** — zero `.jks`, `.keystore`, `.p12`, `.pepk`, `.db`, `.mtbackup`, `.apk`, `.env`, `keystore.properties`, or API tokens were ever committed.
- **Local Filesystem Username Exposure:** **FOUND & REMEDIATED IN WORKING TREE (`HEAD`)** — `/Users/<username>/...` absolute path strings were discovered in 5 markdown reports/docs; all 6 occurrences were replaced with repository-relative placeholders (`<REPO_ROOT>` / `~/.moneytask-release/...`). Three earlier committed files retain that directory string in immutable history and are disclosed below for owner decision prior to pushing.
- **License Decision Resolved (`Phase 12.3`):** Owner approved **Apache License, Version 2.0** (`Copyright 2026 Dikshant Aggarwal`) and instructed preserving Git history `b069af9`..`f28e20e` without rewriting history. Official [LICENSE](LICENSE), [NOTICE](NOTICE), and updated [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) verify compatibility across all runtime and test dependencies.

---

## 2. Git History & Repository Object Audit

| Check | Command / Evidence | Result |
|---|---|---|
| Branch & Ancestry | `git log --format="%H %an <%ae> %s"` (`b069af9` → `0a86e9c` → `b184d34` → `82b579c` → `c2dee52` → `f28e20e`) | **PASS** — clean linear 6-commit history |
| Binary / Secret Object Scan | `git rev-list --objects --all` filtered for `jks\|keystore\|p12\|pepk\|db\|mtbackup\|apk\|aab\|env\|keystore\.properties\|DS_Store` | **PASS** — `NO_SUSPECT_BINARY_IN_HISTORY` |
| Secret Content Diff Scan | `git log --all -p` scanned for `BEGIN RSA`, `BEGIN PRIVATE KEY`, `storePassword=`, `ghp_`, `github_pat_` | **PASS** — zero secrets in history |
| Working-Tree Secret Scan | `rg` across workspace excluding `.git/`, `release/`, `app/build/` | **PASS** — only `keystore.properties.example` placeholders (`REPLACE_WITH_SECURE_PASSWORD`) |
| Workspace Binary Sweep | `find` across workspace excluding `.git/` and `app/build/` | **PASS** — zero `.png`/`.jpg`/`.jks`/`.db`/`.mtbackup`; only gitignored `release/moneytask-v1.0.0-release.apk` |

---

## 3. Release Signing & `.gitignore` Audit

- **Keystore Location:** Stored strictly outside the repository at `~/.moneytask-release/moneytask-release.jks` (`0600` file permissions).
- **Gradle Configuration (`app/build.gradle.kts`):** Resolves signing credentials from environment variables (`MONEYTASK_KEYSTORE_PATH`, `MONEYTASK_KEYSTORE_PASSWORD`, `MONEYTASK_KEY_ALIAS`, `MONEYTASK_KEY_PASSWORD`) first, falling back to gitignored root `keystore.properties`.
- **`.gitignore` Coverage Verified:** Explicitly excludes `*.iml`, `.gradle/`, `.kotlin/`, `.idea/`, `/build/`, `*/build/`, `*.apk`, `*.aab`, `/captures/`, `.DS_Store`, `/local.properties`, `.env`, `.env.*`, `*.jks`, `*.keystore`, `*.p12`, `*.pepk`, `key.properties`, `keystore.properties`, `*.db*`, `*.mtbackup`, and `*.bin`.
- **Signed Release APK Verified Locally (`release/moneytask-v1.0.0-release.apk`):**
  - Size: `11,721,131` bytes
  - SHA-256: `cf7a2d4b60f9e3b65f4ca818c42afa8df1e9e8b824955c13b684f3ea7380ea07`
  - `apksigner verify`: **PASS** (`v1 = true`, `v2 = true`, `v3 = false`, RSA 4096-bit)
  - Signing Cert SHA-256: `f08fcfdd75b2ab263225062184b801b91181dae5f7be0669b3cb97eec442a994` (`CN=MoneyTask Release, OU=Mobile, O=MoneyTask, L=Local, ST=IN, C=IN`)
  - Excluded from Git commits via `*.apk` in `.gitignore`; intended exclusively for GitHub Release attachment upload (`gh release create v1.0.0`).

---

## 4. Application Security & CI Workflow Audit

- **Manifest & Privacy:** No `INTERNET` permission, no `READ_SMS` / contacts / broad storage permissions, `android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, `android:debuggable` absent in release builds, `FLAG_SECURE` enforced on `MainActivity` when enabled.
- **GitHub Actions Workflows (`.github/workflows/`):**
  - Declared minimal `permissions: contents: read`.
  - Pinned all third-party actions (`actions/checkout`, `actions/setup-java`, `gradle/actions/setup-gradle`, `actions/upload-artifact`) to verified 40-character commit SHAs.
  - Zero signing secrets, passphrases, or keystores referenced in CI workflows; CI validates debug compilation, JVM unit tests, Android Lint, debug APK build, and manifest safety without simulating physical hardware tests or publishing unsigned builds.

---

## 5. Findings, Remediation & Immutable History Disclosure

### Finding 1 — Local Workstation Username Path in Markdown Docs (Low / Privacy)
- **Observation:** Local path prefix `/Users/<username>/Desktop/MONEYTASK` (and `~/.moneytask-release` expanded in `PHASE_11_FINAL_AUDIT.md`) appeared in:
  1. `PHASE_11_INITIAL_AUDIT.md` (uncommitted)
  2. `PHASE_11_FINAL_AUDIT.md` (uncommitted, 2 occurrences)
  3. `TASKS.md` (committed in prior history + uncommitted changes)
  4. `REUSE_AUDIT.md` (committed in `b069af9`..`f28e20e`)
  5. `PHASE_10_QA_REPORT.md` (committed in `f28e20e`)
- **Action Taken:** Replaced all 6 occurrences across those 5 files in the current working tree with `<REPO_ROOT>` and `~/.moneytask-release/moneytask-release.jks`. Post-edit `rg '/Users/'` returned **0 matches**.
- **Remaining History Note (Disclosed):** Commits `b069af9`..`f28e20e` still retain the prior non-secret directory path line in `REUSE_AUDIT.md`, `TASKS.md`, and `PHASE_10_QA_REPORT.md`, and Git author metadata across all 6 commits records `Dikshant Aggarwal <dikshant@example.com>`. Because no passwords, tokens, keys, or private financial files exist in history and Phase 12 explicitly prohibits rewriting Git history without owner approval, commits `b069af9`..`f28e20e` remain preserved intact unless the owner explicitly directs a pre-push history rewrite.

---

## 6. Publication Gate Checklist

- [x] Git history clean of binaries, `.jks` keys, `.db` files, backups, `.env`, and secrets
- [x] `.gitignore` blocks signing credentials and generated APKs
- [x] Working-tree absolute local user paths sanitized (`0` remaining matches)
- [x] Signed release APK verified (`cf7a2d4b...`, RSA 4096-bit, v1+v2)
- [x] CI workflows SHA-pinned with read-only permissions
- [x] **Owner Decision Approved (`Phase 12.3`):** Apache License 2.0 (`Copyright 2026 Dikshant Aggarwal`), Git history `b069af9`..`f28e20e` preserved intact, authorized to publish `dikshant363/MoneyTask` and `v1.0.0` Release
