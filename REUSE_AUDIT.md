# MoneyTask — Reuse-Before-Build Audit (`REUSE_AUDIT.md`)

**Audit Date:** 2026-12-13  
**Workspace Inspected:** `/Users/dikshantagarwal/Desktop/MONEYTASK` (empty directory at project start; no existing source code)  
**Prior User Project Check:** Checked `~/Desktop` and `~/Projects` for `Dikshant FinanceOS`; no local `FinanceOS` repository was found on disk. Prior FinanceOS domain terminology (INR/paise ledger concepts, accounts, categories, goals) is incorporated conceptually without importing any Claude, INDmoney MCP, cloud, or remote workflows.

---

## 1. Candidate Repository Audits

### 1.1 Expense Manager (`nkuppan/expensemanager`)
- **Repository URL:** `https://github.com/nkuppan/expensemanager`
- **Inspected Commit:** `90eac2b` (2026-12-13, `"Updating the lent and borrowed screen"`)
- **License:** Apache License 2.0 (`LICENSE`)
- **Maintenance Status:** Actively maintained (commits as of Dec 2026).
- **Architecture & Dependencies (`gradle/libs.versions.toml`, `app/build.gradle.kts`):**
  - Kotlin Multiplatform + Android multi-module (`core/*`, `feature/*`, `shared`, `iosApp`).
  - Uses Koin, Room 3 (`androidx.room3:3.0.3`), Compose Multiplatform (`1.12.2`), `opencsv:5.12.0`, `cryptography:0.6.0`, `androidx.work:2.12.0`, `androidx.biometric:1.1.0`, `androidx.datastore:1.3.0`.
  - **Prohibited / Heavy Dependencies:** Includes `firebase-bom:35.2.0` (`firebase-analytics`, `firebase-crashlytics`, `firebase-perf`, `firebase-config`, `firebase-messaging`), `com.google.gms.google-services`, Play Services Auth, ML Kit, and `<uses-permission android:name="android.permission.INTERNET" />` in `app/src/main/AndroidManifest.xml`.
- **Database Entities & Migrations:**
  - `core/database/src/commonMain/kotlin/com/naveenapps/expensemanager/core/database/entity/TransactionEntity.kt`
  - `core/database/src/commonMain/kotlin/com/naveenapps/expensemanager/core/database/entity/RecurringTransactionEntity.kt`
  - `core/database/src/commonMain/kotlin/com/naveenapps/expensemanager/core/database/DatabaseMigrations.kt` & `core/database/src/commonTest/kotlin/com/naveenapps/expensemanager/core/database/MigrationSqlTest.kt`
- **Financial Precision & Recurring Logic Findings:**
  - **CRITICAL INCOMPATIBILITY:** `TransactionEntity`, `AccountEntity`, `BudgetEntity`, and `RecurringTransactionEntity` store `amount: Double` (floating-point). Only `DebtEntryEntity` uses `amountMilli: Long` (with `MilliAmountsEquivalenceTest.kt`). Reusing its core transaction/account entities would violate MoneyTask's strict `Long` paise rule.
  - **CRITICAL POLICY VIOLATION:** `RecurringTransactionWorker.kt` calls `ProcessRecurringTransactionsUseCase` in the background to **auto-create transactions** ("Logs recurring transactions that came due while the app wasn't opened") and logs Firebase analytics events. MoneyTask forbids auto-creating financial transactions from background reminders.
- **Files Worth Studying (Patterns Only):**
  - `DatabaseMigrations.kt` & `MigrationSqlTest.kt` (golden SQL migration testing pattern).
  - `core/notification/src/main/kotlin/com/naveenapps/expensemanager/core/notification/NotificationScheduler.kt` (channel setup, WorkManager `ExistingPeriodicWorkPolicy.KEEP`, permission checks).
- **Security & Dependency Risks:** `INTERNET` permission, Firebase telemetry/crashlytics/messaging, `Double` monetary fields, KMP/Koin multi-module overhead unsuitable for MoneyTask's single-app manual-DI architecture.
- **Legal/Technical Reuse:** Direct code copy is legally allowed under Apache-2.0 with attribution, **but technically rejected** because of `Double` amounts, Firebase/network coupling, and KMP multi-module complexity.
- **Decision:** **STUDY ONLY** (study migration testing and notification channel/WorkManager patterns; reject codebase as a foundation).

---

### 1.2 Kaasu (`vanterx/kaasu`)
- **Repository URL:** `https://github.com/vanterx/kaasu`
- **Inspected Commit:** `63c31fa` (2026-05-11, `"chore: bump version to 1.8.1"`)
- **License:** **NO LICENSE FILE FOUND** (`LICENSE` absent; no license headers found in inspected Kotlin files, `README.md`, `CONTRIBUTING.md`, or `AGENTS.md`). Under default copyright law, all rights remain reserved by the author.
- **Maintenance Status:** Maintained as of May 2026 (`v1.8.1`).
- **Architecture & Dependencies (`gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml`):**
  - Clean single-app / modular Android-only Kotlin + Jetpack Compose + Material 3 + Room (`2.6.1`) + DataStore (`1.1.1`) + manual DI (`ExpenseApp.kt`, `DataModule.kt`).
  - Zero `INTERNET` permission, zero Firebase, zero analytics. Uses Android SAF for CSV export.
  - Older toolchain (`agp = "8.4.0"`, `kotlin = "1.9.24"`, `composeBom = "2024.05.00"`).
- **Database Entities & Features:**
  - `core/database/.../entity/ExpenseEntity.kt` (`amount: Double`), `CategoryEntity.kt`, `ExpenseDatabase.kt` (`exportSchema = false`, migrations `1->2` and `2->3`).
  - `feature/export/.../CsvExporter.kt`: manual CSV writer via `ContentResolver.openOutputStream(uri)`.
  - Only 3 domain use-case unit tests (`SaveExpenseUseCaseTest`, `DeleteExpenseUseCaseTest`, `GetFilteredExpensesUseCaseTest`); no database migration tests, no tasks, no transfers, no budgets, no encrypted backup.
- **Security & Legal Risks:**
  - **BLOCKING LEGAL RISK:** Absence of an open-source license prohibits copying source files.
  - **Technical / Financial Risks:** `amount: Double`, `android:allowBackup="true"` in `AndroidManifest.xml` (violates MoneyTask backup rule), `exportSchema = false` in Room, expenses-only (no income, transfers, tasks, partial payments, or encryption).
- **Decision:** **STUDY ONLY** (study manual DI `AppContainer`/`DataModule` structure and SAF picker flow; **do not copy code** due to missing license).

---

### 1.3 Xpense (`TheHassanBukhari/xpense`)
- **Repository URL:** `https://github.com/TheHassanBukhari/xpense`
- **Inspected State:** Repository contains only `README.md`, `LICENSE`, `privacy-policy.html`, and `.gitignore`. **No Kotlin or Android source code is published in the repository** (only release APK binary / Play Store link).
- **License:** MIT License (`LICENSE`, 2026 Syed Hassan Ali Bukhari).
- **Maintenance Status:** Metadata/release repo (`v2.0.2` referenced in `README.md`).
- **Features Worth Studying (Concept Only):**
  - Strict local-only privacy stance (no internet, no accounts, no ads).
  - Monthly/weekly budget cycle toggle.
  - Receivables and payables tracking alongside regular spending.
- **Risks & Limitations:** Zero source code available to inspect, audit, compile, or test.
- **Decision:** **STUDY ONLY / REJECT FOR CODE REUSE** (source unavailable; product concept aligned with offline privacy).

---

### 1.4 Ivy Wallet (`Ivy-Apps/ivy-wallet`)
- **Repository URL:** `https://github.com/Ivy-Apps/ivy-wallet`
- **Inspected Commit:** `eb08c93` (2026-10-22, automated release bot commit; `README.md` prominently declares **"Project No Longer Maintained"** as of Nov 5th, 2024).
- **License:** GNU General Public License v3.0 (`LICENSE`).
- **Maintenance Status:** **Unmaintained / Archived stance** by original authors since Nov 2024.
- **Architecture & Dependencies:**
  - Large multi-module Android project with `INTERNET` permission, Ktor client (`2.3.12`), Firebase Crashlytics (`19.0.3`), and Firestore (`25.1.4`) dependencies in `gradle/libs.versions.toml` and `AndroidManifest.xml`.
  - `shared/data/core/.../TransactionEntity.kt` and `PlannedPaymentRuleEntity.kt` use `amount: Double` and carry legacy `@Deprecated` cloud-sync fields (`isSynced`, `isDeleted`).
- **Legal & Security Risks:**
  - **GPL-3.0 Copyleft:** Copying or linking Ivy Wallet code requires relicensing MoneyTask under GPL-3.0.
  - **Maintenance & Privacy Risks:** Unmaintained core, legacy cloud-sync fields, `INTERNET` + Firebase + Ktor dependencies, and `Double` monetary storage.
- **Decision:** **STUDY ONLY (UX/Concepts)** — study planned payments, loan/transfer separation, and category/account flows; **reject source code**.

---

## 2. Additional Open-Source & Library Discovery

| Candidate / Library | Category | License | Maintenance / Status | Decision | Rationale |
|---|---|---|---|---|---|
| `darkvortex144/Expenso`, `UsmanAnsari/ExpenseFlow`, `abhishekraj099/NewExpenseTracker` | Reference OSS Compose finance apps | MIT / Various | Community sample apps | **Study Only** | Useful for Compose/Room patterns, but lack hybrid money-task linking, partial payments, encrypted local backup, and `Long` paise rigor. |
| **SQLCipher for Android** (`net.zetetic:sqlcipher-android:4.21.0`) | Encrypted Room DB | BSD-style (Community Edition) | Active (supports Room 2.8.x & Room 3 / `androidx.sqlite:2.7.x` + 16 KB page sizes) | **Integrate (Preferred, gated on verification)** | Industry-standard SQLite AES-256 encryption; requires attribution notice in About screen and verification against local SDK/Gradle build. |
| **Google Tink / Android Keystore + `datastore-preferences` / `datastore-tink`** (`1.3.0`) | Key wrapping & encrypted prefs / backup crypto | Apache-2.0 | Active (AndroidX / Google) | **Integrate** | Modern vetted replacement for deprecated `EncryptedSharedPreferences`; avoids custom cryptography. |
| **kCSV** (`net.codinux.csv:kcsv:2.2.0`) or **kotlin-csv** (`com.github.doyaaaaaken:kotlin-csv-jvm`) | CSV parsing & generation | MIT (`kCSV`) / Apache-2.0 (`kotlin-csv`) | Active, pure Kotlin/JVM | **Integrated (`kCSV` 2.2.0)** | Verified in Phase 8 (`kCSV-jvm-2.2.0.jar`, MIT): streaming `CsvReader` + `CsvWriter` with `QuoteCountingReader` + NUL-byte binary rejection and 250-row paged Room export (`zero` new dependencies added). |
| **Compose Calendar** (`com.kizitonwose.calendar:compose:2.x` / `compose-multiplatform:2.10.1`) | Financial Calendar UI | MIT | Active | **Integrate (or lightweight custom grid)** | MIT-licensed, customizable month/week calendar for upcoming bills and cashflow dates; zero network dependencies. |
| **Jetpack Compose Material 3 + Canvas** | Charts & Financial UI | Apache-2.0 | Official AndroidX | **Integrate** | Native Material 3 + custom Canvas charts keep APK lean, offline, and free of third-party telemetry. |
| **AndroidX WorkManager** (`2.11.x` / `2.12.0`) + **BiometricPrompt** (`1.1.0`) | Reminders & App Lock | Apache-2.0 | Official AndroidX | **Integrate** | Platform-standard deferrable work + Keystore-backed biometric/device-credential lock. |

---

## 3. Reuse Decision Gate Summary

1. **No candidate repository is suitable as a direct fork or foundation** due to:
   - Floating-point (`Double`) money representation (`expensemanager`, `kaasu`, `ivy-wallet`).
   - Network / Firebase / analytics coupling (`expensemanager`, `ivy-wallet`).
   - Licensing gaps or copyleft constraints (`kaasu` has no license; `ivy-wallet` is GPL-3.0).
   - Missing source code (`xpense`).
   - Lack of MoneyTask's core hybrid **MoneyTask <-> TaskPayment <-> Transaction** ledger model.
2. **Decision:** Build MoneyTask cleanly from first principles with a single-app layered Kotlin/Compose architecture, reusing **vetted permissively-licensed libraries** (AndroidX Jetpack, Room, DataStore, WorkManager, Biometric, SQLCipher Community Edition, Tink/JCA Keystore, `kCSV`, and `kizitonwose/Calendar` if needed for the P1 calendar).
3. All third-party licenses will be tracked in `THIRD_PARTY_NOTICES.md` and surfaced in the app's **More → About → Open-Source Licenses** screen.

---

## 4. Phase 10 QA Test Infrastructure Reuse Audit (`T-1001`)

| Component | Existing Infrastructure | Reuse Decision | Gaps & Resolution |
|---|---|---|---|
| **Unit / Robolectric Suite** | `junit:4.13.2`, `robolectric:4.16`, `androidx.test:core-ktx:1.7.0`, `kotlinx-coroutines-test:1.10.2`, `androidx.room:room-testing:2.8.5`, `androidx.work:work-testing:2.11.2` across 19 test classes | **Reused 100%** (zero new test dependencies added) | Added boundary/overflow specs to `PaiseParserTest` + `InrFormatterTest`; added cross-feature regression tests in [Phase10CrossFeatureQaTest.kt](app/src/test/java/com/moneytask/app/qa/Phase10CrossFeatureQaTest.kt) (reusing existing Room in-memory + Fake `ReminderPrefs`/`ReminderScheduler` pattern) and isolated `DataStore` test injection via `DataStoreAppLockRepository.overrideDataStore` |
| **Room Schema & Migration Harness** | `MigrationTestHelper` + `app/schemas/1.json..4.json` + SQLCipher `DatabaseMigrationTest` (`1->2`, `2->3`, `3->4`) | **Reused & Extended** | Added continuous multi-hop `1->4` validation (`migrate1To4ContinuousChainPreservesV1DataAndValidatesAllV4Constraints`), wrong SQLCipher key rejection, and 8-coroutine concurrent `DatabaseKeyManager` race verification in [DatabaseMigrationTest.kt](app/src/androidTest/java/com/moneytask/app/core/database/DatabaseMigrationTest.kt) |
| **Compose UI & Activity Lifecycle Tests** | `androidx.compose.ui:ui-test-junit4`, `androidx.test.ext:junit:1.3.0`, `androidx.test.espresso:espresso-core:3.7.0` (`MoneyTaskUiShellTest`) | **Reused & Extended** | Added `BiometricAuthOutcome.UnavailableOrLockedOut` fallback & `48.dp` touch-target checks in [MoneyTaskUiShellTest.kt](app/src/androidTest/java/com/moneytask/app/ui/MoneyTaskUiShellTest.kt); added real `ActivityScenario<MainActivity>` + `createEmptyComposeRule()` configuration-recreation & `FLAG_SECURE` test in [MainActivityLifecycleQaTest.kt](app/src/androidTest/java/com/moneytask/app/ui/MainActivityLifecycleQaTest.kt) |
| **Static Security & Release Pipeline** | `ManifestSecurityTest`, `./gradlew lintDebug`, `assembleDebug`, `assembleRelease` (R8) | **Reused** | Executed full offline Gradle build/lint/R8/manifest/dependency/logcat audit with zero extra CI tools or Gradle plugins required |
