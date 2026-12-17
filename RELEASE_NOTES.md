# MoneyTask v1.0.0 — Release Notes

**Release Version:** `1.0.0` (Build `1`)  
**Release Date:** 2026-12-17  
**Platform:** Android (`minSdk = 23` / Android 6.0 through `targetSdk = 36` / Android 16)  
**License:** Apache License, Version 2.0 ([LICENSE](LICENSE)) — `Copyright 2026 Dikshant Aggarwal`

---

## Download Verification (`moneytask-v1.0.0-release.apk`)
- **Size:** `11,721,131` bytes
- **APK SHA-256:** `cf7a2d4b60f9e3b65f4ca818c42afa8df1e9e8b824955c13b684f3ea7380ea07`
- **Signing Scheme:** APK Signature Scheme v1 + v2 (`apksigner verify`: PASS)
- **Signing Certificate SHA-256:** `f08fcfdd75b2ab263225062184b801b91181dae5f7be0669b3cb97eec442a994` (`CN=MoneyTask Release, OU=Mobile, O=MoneyTask, L=Local, ST=IN, C=IN`, RSA 4096-bit)

---

## Highlights
1. **Strictly Local-Only Personal Finance & Task Workstation:** Zero `INTERNET` permission, zero accounts, zero cloud synchronization, zero telemetry, and zero ads.
2. **Ledger & Derived Accounting (`INR` / `Long` Paise):** Multi-account balances (Cash, Bank, Savings, Wallet, Credit Card, Custom), atomic account transfers, custom categories + 18 India defaults, fast numeric keypad, auditable transaction editing/voiding, and real-time net worth & Home reconciliation.
3. **Money Tasks, Partial Payments & Reminders:** Manage bills, savings targets, and financial reviews separately from ledger payments (`UNPAID` / `PARTIALLY_PAID` / `PAID`), idempotent recurring task generation, and local `WorkManager` bill reminders with lock-screen amount privacy by default.
4. **Budgets, Savings Goals, Calendar & Insights:** Monthly/Weekly category budgets with `NONE`/`CARRY_UNUSED`/`CARRY_ALL` rollovers, wealth-earmarking savings goals without double-counting, daily cashflow/obligation calendar, and multi-period ledger insights.
5. **CSV & Encrypted Recovery Backups:** Storage Access Framework UTF-8 CSV export/import (`moneytask-csv-v1` with configurable bank-statement mapping and duplicate handling) plus passphrase-encrypted AES-256-GCM `.mtbackup` Container v2 export & two-stage validated atomic restore.
6. **Security & Privacy Hardening:** SQLCipher Community Edition `4.21.0` AES-256 encrypted storage (Android Keystore-wrapped random DB key), optional 6–8 digit PBKDF2-HMAC-SHA256 App Lock PIN with `BIOMETRIC_STRONG` fallback, brute-force cooldowns, and `FLAG_SECURE` screen privacy.
7. **Branding & Splash Experience:** Resolution-independent adaptive vector icon + Android 13+ monochrome icon, Light/Dark native SplashScreen across API 23–36, and in-app Open-Source Licenses viewer (`More → About`).

## Upgrade & Recovery Notes
- Signed `v1.0.0` installs cleanly over prior compatible builds with the same signing key via `adb install -r` without wiping Room/SQLCipher records (`1 -> 2 -> 3 -> 4` non-destructive schema migrations preserved).
- **Important:** Create periodic `.mtbackup` exports if switching devices or before clearing app data. Forgotten App Lock PINs or lost `.mtbackup` passphrases cannot be bypassed or reset remotely.

## Known Limitations
- Physical device biometric sensor verification was not run on enrolled hardware (`arf_api34` emulator reports `NONE_ENROLLED`; biometric outcomes were exercised via mocked `BiometricAuthenticator` tests).
- Full device testing in this release cycle was conducted on Android 14 emulator (`arf_api34`, API 34); physical OEM handset validation is recommended before wide Play distribution.
