# Contributing to MoneyTask

Thank you for considering contributing to **MoneyTask**, a strictly local-only, offline-first personal finance ledger and financial task manager for Android.

Because MoneyTask handles sensitive personal financial calculations and local encrypted storage, every change must strictly preserve financial correctness, offline privacy, and schema safety.

---

## 1. Environment Setup

| Requirement | Verified Version / Setting |
|---|---|
| Operating System | macOS, Linux, or Windows |
| JDK | Java 17 (`javaVersion = 17`) |
| Gradle Wrapper | `8.13` (`./gradlew`) |
| Android SDK | `compileSdk = 36`, `targetSdk = 36`, `minSdk = 23` |
| Android Build Tools | `36.0.0` |
| Kotlin / AGP | Kotlin `2.2.21` / AGP `8.13.1` |

### Clone & Verify Local Build
```bash
git clone https://github.com/dikshant363/MoneyTask.git
cd MoneyTask
./gradlew --no-daemon compileDebugKotlin
./gradlew --no-daemon testDebugUnitTest
./gradlew --no-daemon lintDebug
./gradlew --no-daemon assembleDebug
```

If an Android emulator or device with USB debugging is connected:
```bash
./gradlew --no-daemon connectedDebugAndroidTest
```

> **Note:** No Google Services `google-services.json`, API keys, backend servers, or cloud accounts are needed to build or run tests.

---

## 2. Non-Negotiable Architecture & Financial Rules

Read [AGENTS.md](AGENTS.md), [ARCHITECTURE.md](ARCHITECTURE.md), [DATA_MODEL.md](DATA_MODEL.md), and [SECURITY.md](SECURITY.md) before modifying code:

1. **Zero Network / Cloud:** Never add `android.permission.INTERNET`, Firebase, analytics, crash reporting, ads, SMS permissions, or remote API clients.
2. **Integer Paise (`Long`) Only:** Store and calculate all currency amounts as `Long` minor units (paise, where `₹1 = 100 paise`). **Never use `Float` or `Double` for money.** Parse decimals via `BigDecimal` (`PaiseParser`) and format via `InrFormatter`.
3. **Derived Ledger Balances & Atomic Transfers:** Never store an independently mutable account `currentBalance` column. Balances must remain strictly ledger-derived, excluding voided (`voidedAt != null`) transactions. Transfers must execute inside `@Transaction` and never count as income, expense, or net-worth change.
4. **Task Completion != Payment:** Completing a `MoneyTask` must never automatically record a transaction or mark the bill `PAID`; `PAID` status derives strictly from linked `TaskPayment` allocations.
5. **Goal Allocations != Income/Expense:** `GoalAllocation` records earmark existing funds and must never double-count balances or net worth.
6. **Zero Sensitive Data in Logs:** Never log amounts, descriptions, account names, PINs, salts, hashes, database keys, or backup payloads via `Log.*`.
7. **Database Migrations:** Any Room `@Database` entity or column change requires bumping the version, writing an explicit `Migration`, exporting the Room schema JSON, and adding a `MigrationTestHelper` test (never use destructive migration).

---

## 3. Code Style & Quality Expectations

- Follow `.editorconfig` and official Kotlin coding conventions (`kotlin.code.style=official`).
- Respect strict layer boundaries (`feature/` Compose UI & ViewModels → `domain/` models & use cases → `data/` Room DAOs & repositories).
- Keep business logic out of composables and activities.
- Write deterministic JVM unit tests for financial math, parsing, recurrence, CSV/backup validation, and state reducers, and instrumentation tests for Room migrations, SQLCipher persistence, or critical UI flows.

---

## 4. Finding Work & Submitting Pull Requests

- Good starting areas:
  - Additional string translations (localized `values-*/strings.xml`; currently only English `values/strings.xml` exists)
  - JVM unit test coverage for UI state / preferences ViewModels (`MorePreferencesViewModel`, `AboutScreen`)
  - Compose TalkBack accessibility, font-scaling, and dark-theme verification tests
  - Documentation improvements (`ARCHITECTURE.md`, `DATA_MODEL.md`, developer setup tips)
- **Before opening a PR:**
  1. Discuss major features or schema changes in **GitHub Discussions** or an **Issue** first.
  2. Run `compileDebugKotlin`, `testDebugUnitTest`, `lintDebug`, and `assembleDebug` cleanly.
  3. Complete all items in `.github/PULL_REQUEST_TEMPLATE.md`.
  4. Never include release `.jks` files, `keystore.properties`, `.apk` binaries, or personal `.mtbackup`/`.db` files in any commit.
  5. Contributions submitted to this repository are licensed under the **Apache License, Version 2.0** (see [LICENSE](LICENSE) Section 5).
