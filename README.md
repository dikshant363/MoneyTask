# MoneyTask

**"Manage your money like you manage your tasks."**

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![Android CI](https://github.com/dikshant363/MoneyTask/actions/workflows/android-ci.yml/badge.svg)](https://github.com/dikshant363/MoneyTask/actions/workflows/android-ci.yml)
![Platform](https://img.shields.io/badge/Platform-Android%206.0%2B%20(API%2023--36)-3DDC84)
![Offline](https://img.shields.io/badge/Network-100%25%20Local--Only-1B5E20)

[![Architecture diagram of dikshant363/moneytask](https://gitdiagram.com/dikshant363/moneytask/diagram.png)](https://gitdiagram.com/dikshant363/moneytask?utm_source=readme&utm_medium=picture)


MoneyTask (`v1.0.0`, Build `1`) is a strictly local-only, offline-first native Android personal finance ledger and financial task manager built with Kotlin, Jetpack Compose, Material 3, Room, and SQLCipher.

---

## Download & Installation (`v1.0.0`)

1. Download **`moneytask-v1.0.0-release.apk`** from **[GitHub Releases](https://github.com/dikshant363/MoneyTask/releases/tag/v1.0.0)**.
2. Verify file integrity and release signature before installing:
   - **Expected APK SHA-256:** `cf7a2d4b60f9e3b65f4ca818c42afa8df1e9e8b824955c13b684f3ea7380ea07` (`11,721,131` bytes)
   - **Expected Signing Certificate SHA-256:** `f08fcfdd75b2ab263225062184b801b91181dae5f7be0669b3cb97eec442a994` (`CN=MoneyTask Release, OU=Mobile, O=MoneyTask, L=Local, ST=IN, C=IN`, RSA 4096-bit)
   ```bash
   shasum -a 256 moneytask-v1.0.0-release.apk
   $ANDROID_HOME/build-tools/36.0.0/apksigner verify --verbose --print-certs moneytask-v1.0.0-release.apk
   ```
3. Install on Android (`minSdk = 23` / Android 6.0 through `targetSdk = 36` / Android 16):
   ```bash
   adb install moneytask-v1.0.0-release.apk
   ```

---

## Core Guarantees

- **100% Local-Only:** Zero `INTERNET` permission, zero cloud servers, zero analytics, zero telemetry, zero ads, and zero bank credential collection or SMS reading (`android:allowBackup="false"`, `android:usesCleartextTraffic="false"`).
- **INR / Paise Precision:** Every monetary amount is stored and computed strictly in `Long` integer paise (`₹1 = 100 paise`) with Indian lakh/crore grouping (`₹1,25,000`) and zero `Float` or `Double` arithmetic.
- **Ledger + Tasks Integration:** Manage accounts, atomic transfers, income/expenses, categories, partial bill payments (`TaskPayment` decoupled from completion state), recurring obligations, local `WorkManager` reminders, budgets, savings goals, financial calendar, and insights in one unified SQLCipher-encrypted Room database.
- **User-Controlled Portability & Security:** Android Storage Access Framework (SAF) UTF-8 CSV export/import (`moneytask-csv-v1`), device-independent AES-256-GCM encrypted `.mtbackup` recovery archives, and optional salted PBKDF2 PIN + `BIOMETRIC_STRONG` Application Lock with `FLAG_SECURE`.

---

## Build & Verify From Source

Requires **JDK 17** and **Android SDK 36** (`build-tools;36.0.0`). No API keys, `google-services.json`, or backend configuration are needed.

```bash
git clone https://github.com/dikshant363/MoneyTask.git
cd MoneyTask
./gradlew --no-daemon compileDebugKotlin
./gradlew --no-daemon testDebugUnitTest
./gradlew --no-daemon lintDebug
./gradlew --no-daemon assembleDebug
```

To build a locally signed release APK, configure `MONEYTASK_KEYSTORE_PATH`, `MONEYTASK_KEYSTORE_PASSWORD`, `MONEYTASK_KEY_ALIAS`, and `MONEYTASK_KEY_PASSWORD` environment variables or a gitignored `keystore.properties` file (see [keystore.properties.example](keystore.properties.example) and [RELEASE_GUIDE.md](RELEASE_GUIDE.md)), then run:

```bash
./gradlew --no-daemon assembleRelease
```

---

## Known Limitations

- **Physical Biometric Hardware:** Real device fingerprint/face prompt hardware has not been verified on a physical device or enrolled biometric emulator (`arf_api34` reports `NONE_ENROLLED`; biometric outcomes were exercised via mocked `BiometricAuthenticator` tests).
- **Emulator-Only Device Validation:** Instrumented tests and interactive signed-APK verification were run on Android 14 emulator (`arf_api34`, API 34); physical OEM handset validation remains recommended before broad store distribution.
- **No Cloud Recovery:** Forgotten App Lock PINs or lost `.mtbackup` passphrases cannot be bypassed or reset remotely.

---

## Documentation & Community

- **Contributing:** [CONTRIBUTING.md](CONTRIBUTING.md) · [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) · [SUPPORT.md](SUPPORT.md) · [ROADMAP.md](ROADMAP.md)
- **Releases & Security:** [RELEASE_NOTES.md](RELEASE_NOTES.md) · [PRIVACY.md](PRIVACY.md) · [SECURITY.md](SECURITY.md) · [RELEASE_GUIDE.md](RELEASE_GUIDE.md) · [CHANGELOG.md](CHANGELOG.md)
- **Audits & Specs:** [PHASE_11_FINAL_AUDIT.md](PHASE_11_FINAL_AUDIT.md) · [PUBLICATION_SECURITY_AUDIT.md](PUBLICATION_SECURITY_AUDIT.md) · [REUSE_AUDIT.md](REUSE_AUDIT.md) · [PRD.md](PRD.md) · [ARCHITECTURE.md](ARCHITECTURE.md) · [DATA_MODEL.md](DATA_MODEL.md) · [UI_DESIGN.md](UI_DESIGN.md) · [TEST_PLAN.md](TEST_PLAN.md) · [DECISIONS.md](DECISIONS.md) · [TASKS.md](TASKS.md) · [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)

---

## License

Copyright © 2026 Dikshant Aggarwal.
Licensed under the **Apache License, Version 2.0** — see [LICENSE](LICENSE) and [NOTICE](NOTICE). Third-party open-source attributions are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
