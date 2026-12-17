# MoneyTask — Phase 11 Initial Release Readiness Audit (`PHASE_11_INITIAL_AUDIT.md`)

**Date:** 2026-12-17  
**Workspace:** `<REPO_ROOT>`  
**Verified Baseline HEAD:** `f28e20e2a45c74efd901e123e52e8dd5d420a1ce` (`feat(phase-10): Comprehensive Quality Assurance`, branch `main`, clean working tree)

---

## 1. Baseline Discrepancy Reconciliation
- The Phase 11 prompt references `"58 JVM tests passed"` (historical Phase 8 count); direct inspection of HEAD `f28e20e` (`PHASE_10_QA_REPORT.md` and `app/src/test/`) confirms **65 JVM tests** across 20 test classes and **22 connected instrumentation tests** across 3 classes (`0` failures, `0` skipped in the latest verified Phase 10 run).

---

## 2. Current Configuration & Readiness Findings

| Area | Current State Observed | Release Readiness | Required Phase 11 Action |
|---|---|---|---|
| **Application ID & SDKs** | `com.moneytask.app`, `minSdk = 23`, `targetSdk = 36`, `compileSdk = 36`, JDK 17 (`desugar_jdk_libs:2.1.5`) | Ready | Keep unchanged |
| **Version Metadata** | `versionCode = 1`, `versionName = "0.1.0-alpha"` (`app/build.gradle.kts`, `PROJECT_CONFIG.yaml`) | Needs release bump | Bump `versionName` to `"1.0.0"` for first production release (`versionCode = 1`) |
| **App Branding & Adaptive Icons** | `mipmap-xxxhdpi/ic_launcher_foreground.png` has a baked-in rounded-square tile with a faint white outer fringe overlapping `ic_launcher_background.xml`; `<monochrome>` reuses `ic_notification_moneytask.xml` (`24dp` filling edge-to-edge past `66/108` safe zone) | **Needs improvement (`Task 11.2`)** | Replace adaptive foreground/monochrome with resolution-independent `108dp` vectors strictly respecting the Android `66/108` safe zone while retaining legacy mipmaps |
| **Splash Screen** | `values/themes.xml` uses plain `Theme.Material.Light.NoActionBar` with zero `values-night`, `values-v31` SplashScreen attributes, or API 31+ `setKeepOnScreenCondition`; `androidx.core:core-splashscreen` is not in local offline Gradle cache | **Needs implementation (`Task 11.3`)** | Implement native Android 12+ SplashScreen theme (`values-v31`, `values-night-v31`) + `MainActivity` `setKeepOnScreenCondition` until `AppLockManager` initializes + `<layer-list>` pre-API-31 `windowBackground` (`values`, `values-night`) with zero extra offline-breaking dependencies |
| **About & Open-Source Licenses** | `MoreSection.ABOUT` and `MoreSection.SETTINGS` still route to `MoreDetailPlaceholderScreen` ("verifies Navigation Compose routing... in Phase 3"); `THIRD_PARTY_NOTICES.md` requires in-app Zetetic SQLCipher BSD attribution | **Release Blocker (`Task 11.1`/`11.6`)** | Implement real `AboutScreen` (version + privacy guarantees + full SQLCipher BSD / kCSV MIT / Apache-2.0 / GPL-2.0+CE notices) and replace placeholder `Settings` copy cleanly |
| **Release Signing** | `signingConfigs.release` absent; `assembleRelease` emits `app-release-unsigned.apk`; no release keystore exists in workspace or `~/.android/` | **Release Blocker (`Task 11.5`)** | Generate dedicated RSA 4096-bit keystore outside repo + gitignored `keystore.properties` (`chmod 600`) + env-var/Gradle signing config fallback; verify via `apksigner` |
| **ProGuard / R8 & Optimization** | `isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-rules.pro` strips `android.util.Log` `v/i/w/d` and keeps `net.zetetic.database.**`; `app-release-unsigned.apk` = `11M` with 4 SQLCipher ABIs | Ready for audit/tightening (`Task 11.6`) | Audit VCS info / `Log.e`/`wtf` stripping / native libs packaging & verify release R8 build runs cleanly |
| **Manifest & Security** | Zero `INTERNET`, `READ_SMS`, location, exact-alarm, or broad storage permissions; `allowBackup="false"`, `usesCleartextTraffic="false"`, `PendingIntent.FLAG_IMMUTABLE`; no `FileProvider`; Room schemas `1.json..4.json` exported | Ready for formal release security sign-off (`Task 11.4`) | Produce `PHASE_11_SECURITY_AUDIT.md` covering every runtime, manifest, key-lifecycle, and exported-component control |

---

## 3. Identified Blockers & Execution Plan
1. **Signing Blocker (`Task 11.5`):** Configure env-var + gitignored `keystore.properties` signing in `app/build.gradle.kts`, generate an external release keystore via `keytool` (never committed, never printed), and verify signed `app-release.apk` with `apksigner`.
2. **Branding / Splash Gaps (`Tasks 11.2`, `11.3`):** Upgrade adaptive foreground/monochrome icons to clean safe-zoned vectors and add light/dark SplashScreen themes (`API 23–36`).
3. **In-App Attribution & Placeholder Removal (`Tasks 11.1`, `11.6`):** Implement real `AboutScreen` (with required SQLCipher BSD / kCSV MIT / Apache-2.0 licenses) and remove `"Phase 3 placeholder"` copy from `Settings` route.
4. **QA, Emulator Validation, Docs & Release Artifacts (`Tasks 11.7`–`11.10`):** Run all unit, migration, instrumentation, lint, and signed-APK checks; verify fresh install + upgrade + live walkthrough on `arf_api34`; author `RELEASE_NOTES.md`, `PRIVACY.md`, `RELEASE_GUIDE.md`, `PHASE_11_FINAL_AUDIT.md`, `release/` SHA-256 checksums, and verification reports.
