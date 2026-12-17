# MoneyTask — Master Implementation Tracker (`TASKS.md`)

**Allowed Statuses:** `NOT_STARTED` | `IN_PROGRESS` | `BLOCKED` | `REVIEW_REQUIRED` | `VERIFIED` | `DEFERRED`

---

## Phase 0 — Project Inspection & Reuse Audit
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-001 | Inspect empty workspace & local Android SDK/JDK toolchain | P0 | None | Workspace state, SDKs, and JDK 17/Gradle availability documented | VERIFIED | Inspected `~/Library/Android/sdk`, `/Users/dikshantagarwal/Desktop/MONEYTASK` |
| T-002 | Audit candidate OSS repos (`expensemanager`, `kaasu`, `xpense`, `ivy-wallet`) & libraries | P0 | T-001 | `REUSE_AUDIT.md` produced with commit hashes, licenses, entity checks, and decisions | VERIFIED | [REUSE_AUDIT.md](REUSE_AUDIT.md) |
| T-003 | Install/verify Android SDK 36 & Build-Tools 36.0.0 and confirm final decisions | P0 | T-001, T-002 | User decisions finalized (`36/36/23`, Room `2.8.5`, SQLCipher `4.21.0`); `platforms;android-36` & `build-tools;36.0.0` verified | VERIFIED | Verified `platforms/android-36`, `build-tools/36.0.0`, `build-tools/35.0.0` |

## Phase 1 — Requirements & Project Configuration
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-101 | Author & align `PRD.md`, `PROJECT_CONFIG.yaml`, `AGENTS.md`, `DECISIONS.md` | P0 | T-002 | Docs align on `36/36/23`, Room 2.8.5, SQLCipher 4.21.0, Keystore DB key, and zero-network rules | VERIFIED | [PROJECT_CONFIG.yaml](PROJECT_CONFIG.yaml), [DECISIONS.md](DECISIONS.md) |
| T-102 | Author `TEST_PLAN.md`, `THIRD_PARTY_NOTICES.md`, `README.md`, `CHANGELOG.md` | P0 | T-101 | Complete testing strategy and license inventory baseline created | VERIFIED | [TEST_PLAN.md](TEST_PLAN.md), [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) |

## Phase 2 — Architecture & Gradle Bootstrap
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-201 | Create Gradle Kotlin DSL project skeleton, wrapper, & verified `gradle/libs.versions.toml` | P0 | T-003 | Gradle config, dependency resolution, and zero-network manifest pass | VERIFIED | Gradle 8.13 + AGP 8.13.1 + Kotlin 2.2.21 resolved & ManifestSecurityTest PASS |
| T-202 | Implement `core/common` (`AppContainer`, `DispatcherProvider`, `ClockProvider`, `AppResult`) | P0 | T-201 | Pure DI container and clock abstraction compile and unit test cleanly | VERIFIED | `compileDebugKotlin` PASS; exercised in `MainActivity` |
| T-203 | Implement `core/formatting` (`InrFormatter`, `PaiseParser`, date formatters) | P0 | T-201 | Exact Indian grouping (`₹1,25,000`) & `BigDecimal`→`Long` paise parser unit tests pass | VERIFIED | `InrFormatterTest` (3/3) & `PaiseParserTest` (5/5) PASS |
| T-204 | Implement `core/security` (`DatabaseKeyManager` Keystore AES-GCM in `noBackupFilesDir`, `BackupCrypto`) & `core/database` minimal Room `2.8.5` + SQLCipher `4.21.0` shell w/ schema export & schema v1 creation test setup | P0 | T-201 | Zero DB passwords in DataStore/Prefs, SQLCipher logging disabled, schema exported to `app/schemas/`, tests & debug APK verified | VERIFIED | `BackupCryptoTest` (3/3), `DatabaseSchemaTest` (2/2), `DatabaseMigrationTest` schema v1 creation + SQLCipher open on `arf_api34` (2/2) PASS (Note: version-to-version migration `1 -> 2` begins in Phase 4) |
| T-205 | Implement minimal `MoneyTaskApplication` + `MainActivity` Compose shell, run compile, unit tests, lint, APK build & launch | P0 | T-202, T-203, T-204 | `testDebugUnitTest`, `lint`, `assembleDebug`, and emulator/device install/launch verified | VERIFIED | 14 unit tests, 2 androidTests, `lintDebug` (0 errors), `app-debug.apk` launched on `arf_api34` |

## Phase 3 — UI/UX Design System & Navigation Shell
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-301 | Implement Material 3 theme (`ui/theme`), color tokens, tabular typography, light/dark mode & adaptive launcher icon | P0 | T-205 | Theme renders light/dark cleanly with accessible contrast; adaptive + legacy launcher icons verified | VERIFIED | `Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt`, `Elevation.kt`, `Theme.kt`; adaptive + mipmap icons verified on `arf_api34` launcher |
| T-302 | Build shared components (amount display, status/empty/loading/error states, quick-add sheet) | P0 | T-203, T-301 | State components & `InrFormatter` UI rendering tested via Compose UI tests | VERIFIED | `MoneyTaskUiShellTest` (4/4 Compose UI tests PASS on `arf_api34`) |
| T-303 | Build 5-tab `MoneyTaskAppShell` (`Home`, `Tasks`, `Activity`, `Insights`, `More`) + sub-route & screen shells | P0 | T-301 | Navigation between all 5 tabs, `More` detail sub-route, and back stack works cleanly | VERIFIED | 20 unit tests + 6 connected Android tests PASS, `lintDebug` 0 errors, emulator visual check PASS |

## Phase 4 — Database Schema & Migrations
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-401 | Implement all 10 Room entities, `@TypeConverter`s, foreign keys, and indexes per `DATA_MODEL.md` | P0 | T-204 | Schema v2 exports to `app/schemas/` with zero warnings | VERIFIED | Exported `2.json` (`34K`, 11 tables incl. `schema_metadata`) via `kspDebugKotlin` |
| T-402 | Implement Room DAOs with derived ledger balance queries, domain models/interfaces, & `@Transaction` repositories | P0 | T-401 | Balance, transfer, partial/overpayment, budget, and goal queries pass tests | VERIFIED | `FinancialInvariantsTest` (7/7) & `DatabaseSchemaTest` (2/2) PASS |
| T-403 | Seed default India categories idempotently & verify encrypted DB persistence across reopen | P0 | T-402 | Encrypted DB seeds 18 defaults idempotently and survives close/reopen | VERIFIED | `DatabaseMigrationTest.encryptedSqlCipherDatabasePersistsAcrossReopenAndMigratesCleanly` PASS on `arf_api34` |
| T-404 | Implement `MIGRATION_1_2` and verify v1→v2 migration, SQLCipher upgrade, foreign keys, & constraints | P0 | T-402, T-403 | `MigrationTestHelper.runMigrationsAndValidate` (1→2) & encrypted v1→v2 upgrade pass | VERIFIED | `DatabaseMigrationTest` (4/4) PASS on `arf_api34`; `lintDebug` (0 errors); 27 unit tests PASS |

### Tracked Non-Blocking UI / Lint Items (Deferred from Phase 3)
- `T-304` Adjust `HomeScreen` / `ActivityScreen` unscrolled bottom-right row overlap with floating `+` FAB (`VERIFIED`, Phase 6 replaced the bottom-right overlay FAB across top-level tabs, `AccountsScreen`, and `CategoriesScreen` with `PrimaryTopBarAddButton` in `MoneyTaskTopBar`; visually verified zero overlap on `Home`, `Tasks`, and `Activity` emulator screenshots)
- `T-305` Address minor lint warnings (`MonochromeLauncherIcon`, `ModifierParameter`, `UnusedResources`, Gradle dependency/AGP hints; reduced from 34 to 8 in `lintDebug`) (`IN_PROGRESS`, Phase 6 resolved all 26 code/icon/manifest/resource warnings; 8 intentional Gradle/AGP version update hints remain deferred per Phase 6 dependency stability policy until Phase 11)

## Phase 5 — Financial Engine (Accounts, Transactions, Categories, Transfers)
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-501 | Extend Room v3 (`MIGRATION_2_3`), DAOs, & repositories for Account/Category CRUD, search/type filtering, & derived net worth | P0 | T-402 | Balance formula, `MIGRATION_2_3`, usage-aware delete, & filter queries pass unit + migration tests | VERIFIED | `DatabaseSchemaTest` (2/2), `FinancialInvariantsTest` (11/11), `DatabaseMigrationTest` (5/5) PASS |
| T-502 | Implement atomic Transfers, Voiding with reason, & auditable replacement-based Transaction Editing | P0 | T-501 | Transfers preserve net worth; edit voids original (`Replaced by edit`) & posts replacement atomically | VERIFIED | `FinancialInvariantsTest` & `TransactionEditorAndManagementViewModelTest` PASS |
| T-503 | Build `Accounts`, `AccountDetail`, `Categories`, `TransactionEditor` (`NumericAmountKeypad`), live `Activity` & live `Home` Dashboard UI | P0 | T-302, T-303, T-502 | UI tests + live emulator screenshots verify add/edit/void/transfer, filters, & dashboard reconciliation | VERIFIED | `MoneyTaskUiShellTest` (3/3) & `connectedDebugAndroidTest` (8/8) PASS on `arf_api34`; 13 emulator screenshots inspected |

## Phase 6 — Task & Notification Engine
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-601 | Implement `MoneyTask` CRUD, `TaskPayment` partial-payment allocation & status derivation | P0 | T-501 | Task stays `PARTIALLY_PAID` until linked non-void transactions reach expected paise | VERIFIED | `TaskLifecycleAndPaymentTest`, `MoneyTaskUiShellTest`, emulator partial/full/void walkthrough |
| T-602 | Implement idempotent `RecurringRule` generator (month-end & timezone/DST safe) | P1 | T-601 | Duplicate occurrences prevented via `occurrenceKey`; tests cover Jan 31/leap years/DST | VERIFIED | `RecurrenceAndNotificationTest`, anchor-preserving `RecurrenceCalculator`, double `Check Due Now` check |
| T-603 | Implement Notification channels, `WorkManager` local reminders, & boot/update reconciliation | P0 | T-601 | Reminders cancel on complete/delete, reconcile on reboot, never auto-post money | VERIFIED | `RecurrenceAndNotificationTest` (`WorkManager`, 3/3), live `NotificationRecord` + shade screenshot, `MY_PACKAGE_REPLACED` + real emulator `adb reboot` (`BOOT_COMPLETED` → `TaskBootAndUpdateReceiver` → `TaskReminderWorker` `SUCCESS`; 0 duplicate/stale notifications for completed/cancelled/archived/rescheduled tasks) |
| T-604 | Build `Tasks` screen (`Overdue`, `Today`, `Upcoming`, `Completed`) & `Home` Dashboard | P0 | T-503, T-601, T-603 | Dashboard totals match Room queries; "Pay" links transaction to task | VERIFIED | `TasksScreen`, `TaskEditorScreen`, `TaskPaymentSheet`, `HomeViewModelTest`, `TasksViewModelTest`, emulator screenshots |

## Phase 7 — Financial Management (Budgets, Goals, Calendar, Insights)
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-701 | Implement `Budget` engine & screen (monthly/weekly, rollover, category progress) | P1 | T-501 | Budget spent/remaining calculations verified by unit tests | VERIFIED | `BudgetCalculator` (BigDecimal overflow-free, unclamped algebraic `CARRY_ALL`, 2,000-cycle history), `RoomBudgetRepository`, `BudgetsScreen`, `BudgetsViewModel`, `PlanningCalculatorsAndPhase7Test`, `Phase7EdgeCaseAuditTest`, `MoneyTaskUiShellTest`, `p7_audit_budgets.png` |
| T-702 | Implement `SavingsGoal` & `GoalAllocation` (earmark without double-counting) | P1 | T-501 | Goal progress never inflates net worth or account cash balances | VERIFIED | `RoomGoalRepository` (`updateGoalFields` preserving allocations across target edits, `transferAndAllocateToGoal`, void-safe sums), `SavingsGoalsScreen`, `FinancialInvariantsTest`, `Phase7EdgeCaseAuditTest`, `DatabaseMigrationTest`, `p7_audit_goals_edited.png` |
| T-703 | Implement `Insights` charts (Income vs Expense, Category donut/bars, Monthly trends, Savings rate) | P0/P1 | T-501 | Charts reflect real Room queries and handle empty states | VERIFIED | `InsightsCalculator` (BigDecimal overflow guards, unclamped negative/>100% rates, `N/A` zero-income rate), `InsightsViewModel`, `InsightsScreen`, `ActivityAndInsightsViewModelTest`, `Phase7EdgeCaseAuditTest`, `p7_audit_insights.png` |
| T-704 | Implement `Calendar` screen plotting due tasks, upcoming bills, and daily cashflow | P1 | T-601, T-501 | Calendar displays accurate daily obligations & transactions | VERIFIED | `FinancialCalendarCalculator` (completed-unpaid + partial-remaining obligations, void/transfer exclusion), `FinancialCalendarViewModel`, `FinancialCalendarScreen`, `Phase7EdgeCaseAuditTest`, `MoneyTaskUiShellTest`, `p7_audit_calendar.png` |

## Phase 8 — Data Portability (CSV & Encrypted Backup/Restore)
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-801 | Implement SAF CSV Export & Configurable Column-Mapping CSV Import with preview & dedupe | P1 | T-501 | Invalid rows reported; valid rows import atomically inside transaction | VERIFIED | `CsvEngineTest`, `PortabilityIntegrationTest`, `BackupAndRestoreViewModelTest`, `MoneyTaskUiShellTest`, `p8_export.png`, `p8_import.png` |
| T-801.1 | Streaming UTF-8 CSV Export (`moneytask-csv-v1`, 250-row paged queries) | P1 | T-501 | Streams all transactions incl. transfers/opening/voided with exact INR paise | VERIFIED | `CsvEngine.writeExportHeader`, `RoomPortabilityRepository.exportTransactionsCsv`, `PortabilityIntegrationTest` (322-row export) |
| T-801.2 | RFC 4180 CSV parser & strict paise/date validator (`kcsv:2.2.0`) | P1 | T-801.1 | Quotes, commas, multiline UTF-8, BOM, precision `>2`, `NaN`/`Infinity`/overflow, binary/unclosed quotes handled cleanly | VERIFIED | `CsvEngineTest` (5,000-row + malformed/edge cases) |
| T-801.3 | Auto-detection presets & configurable column-mapping UI | P1 | T-801.2 | Supports MoneyTask v1, Indian bank Debit/Credit, and Signed-Amount CSVs with fallback account/category | VERIFIED | `CsvEngine.detectDefaultMapping`, `BackupAndRestoreScreen`, `MoneyTaskUiShellTest` |
| T-801.4 | Exact-ID & composite duplicate detection with interactive resolution | P1 | T-801.2 | Exact IDs always skipped; composite/intra-file duplicates presented for `Skip` / `Import anyway` decision | VERIFIED | `CsvEngine.evaluatePreview`, `CsvEngineTest`, `PortabilityIntegrationTest` |
| T-801.5 | Transactional CSV import (`ImportBatchEntity`) with rollback & integrity verification | P1 | T-801.4 | All valid rows + batch commit atomically; forced mid-tx failures roll back cleanly | VERIFIED | `RoomPortabilityRepository.commitCsvImport`, `FinancialIntegrityValidator`, `PortabilityIntegrationTest` |
| T-801.6 | Compose CSV Export/Import SAF UI under `More → Backup and restore` | P1 | T-801.3, T-801.5 | SAF `CreateDocument` / `OpenDocument` flows, preview cards, duplicate chips & invalid reasons accessible on 360dp | VERIFIED | `BackupAndRestoreScreen`, `MoneyTaskUiShellTest`, `p8_export.png`, `p8_import.png` |
| T-801.7 | CSV unit, integration & UI tests | P1 | T-801.6 | All CSV edge cases, rollback & UI flows pass | VERIFIED | `CsvEngineTest`, `PortabilityIntegrationTest`, `BackupAndRestoreViewModelTest`, `MoneyTaskUiShellTest` |
| T-802 | Finalize AES-256-GCM encrypted `.mtbackup` export & atomic validated restore with rollback | P1 | T-204, T-501 | Wrong passphrase / corrupt file fails safely preserving existing DB | VERIFIED | `BackupCryptoTest`, `PortabilityIntegrationTest`, `DatabaseMigrationTest` (SQLCipher close/reopen), `MoneyTaskUiShellTest` |
| T-802.1 | Versioned `.mtbackup` container v2 binary header & JSON schema v4 envelope spec | P1 | T-204 | Magic `MTBK`, metadata header (timestamp, app version, schema version, cipher/KDF IDs), SHA-256 payload digest | VERIFIED | `BackupCrypto.kt`, `BackupSerializer.kt`, `SECURITY.md` |
| T-802.2 | Passphrase-based AES-256-GCM (AAD-bound header) + PBKDF2-HMAC-SHA256 (`210,000` iters) | P1 | T-802.1 | Keystore-independent; v1 legacy readable; wrong pass/tampered AAD/ciphertext/future version rejected | VERIFIED | `BackupCrypto.kt`, `BackupCryptoTest` |
| T-802.3 | Transactional 11-table + `ReminderPreferences` consistent snapshot capture | P1 | T-802.1 | Captures `schema_metadata` + all 10 financial/task tables + notification prefs | VERIFIED | `RoomPortabilityRepository.capturePayloadSnapshot`, `BackupSerializer` |
| T-802.4 | Encrypted backup creation with policy check & memory round-trip self-verification | P1 | T-802.2, T-802.3 | Passphrase `>=8` chars confirmed, never saved/logged, container decrypted & decoded prior to SAF write | VERIFIED | `RoomPortabilityRepository.createEncryptedBackup`, `BackupAndRestoreScreen`, `p8_backup.png` |
| T-802.5 | Pre-passphrase `.mtbackup` signature/size/version/header inspection | P1 | T-802.1 | Rejects invalid magic, `>50 MiB`, truncated, and unknown future container versions before asking passphrase | VERIFIED | `BackupCrypto.inspectHeader`, `BackupCryptoTest` |
| T-802.6 | Decryption, SHA-256 check & isolated temporary SQLCipher Room staging validation | P1 | T-802.2, T-802.5 | Enforces SQLite `PRAGMA foreign_key_check`, schema bounds, and full ledger reconciliation in staging DB before touching live DB | VERIFIED | `RoomPortabilityRepository.validateInStagingDatabase`, `FinancialIntegrityValidator`, `PortabilityIntegrationTest` |
| T-802.7 | Recovery-protected atomic DB replacement & failure rollback + reminder rebuild | P1 | T-802.6 | Encrypted internal recovery point + transaction rollback preserves active DB on `ENOSPC`/error; `ReminderScheduler` reconciles post-restore | VERIFIED | `RoomPortabilityRepository.applyValidatedBackupRestore`, `PortabilityIntegrationTest` |
| T-802.8 | Full pre/post financial integrity reconciliation across all 11 tables | P1 | T-802.7 | Account balances, net worth, income, expense, transfers, budgets & goal progress match identically (`Long` paise incl. extreme `10^13` paise) | VERIFIED | `FinancialIntegrityValidator`, `PortabilityIntegrationTest`, `DatabaseMigrationTest` |
| T-802.9 | Compose Encrypted Backup & Restore UI with destructive confirmation dialog | P1 | T-802.4, T-802.7 | Transient passphrase fields (non-saveable), header/preview summary cards, AlertDialog confirmation, no cloud iconography | VERIFIED | `BackupAndRestoreScreen`, `MoneyTaskUiShellTest`, `p8_backup.png`, `p8_restore.png` |
| T-802.10 | Backup cryptography, staging restore, SQLCipher close/reopen & UI tests | P1 | T-802.9 | All crypto, tamper, rollback, cross-device, SQLCipher close/reopen & Compose UI suites execute and PASS | VERIFIED | `BackupCryptoTest`, `PortabilityIntegrationTest`, `DatabaseMigrationTest`, `BackupAndRestoreViewModelTest`, `MoneyTaskUiShellTest` |

## Phase 9 — Security & Privacy Hardening
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-901 | Implement `AppLock` (`BiometricPrompt` + PBKDF2 PIN + lock timeout + `FLAG_SECURE` option) | P1 | T-303 | Plaintext PIN absent; lock triggers reliably after timeout | VERIFIED | `PinHasher`, `AppLockStore`, `BiometricAuthenticator`, `AppLockManager`, `AppLockGate`, `SecuritySettingsScreen`, `MainActivity`; `AppLockSecurityTest` (3), `AppLockDatabaseSeparationAndPersistenceTest` (1), `DatabaseMigrationTest`, `MoneyTaskUiShellTest` (`p9_security_settings.png`, `p9_applock_screen.png`, `Window ... SECURE`) |
| T-902 | Execute manifest permission audit, dependency audit, log-redaction & R8 hardening | P0 | T-802, T-901 | Zero `INTERNET`/SMS/broad storage permissions; zero sensitive logs | VERIFIED | Merged debug & release manifests audited; `releaseRuntimeClasspath` telemetry-free; `assembleRelease` R8 (`11M`) PASS; `ManifestSecurityTest`, `lintDebug` (0 errors, 8 version warnings), zero `Float`/`Double`/`Log.*` in financial/app code, live `logcat` clean; fixed `DatabaseKeyManager` process lock + atomic `File.createTempFile` + `fd.sync()` + `renameTo` |

## Phase 10 — Quality Assurance
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-1001 | Complete QA baseline verification, test infrastructure reuse audit (`REUSE_AUDIT.md`), and requirement-to-test traceability matrix | P0 | T-902 | Clean `c2dee52` baseline confirmed; zero unnecessary test deps; Phase 10 plan traced | VERIFIED | [REUSE_AUDIT.md](REUSE_AUDIT.md), [TEST_PLAN.md](TEST_PLAN.md), [PHASE_10_QA_REPORT.md](PHASE_10_QA_REPORT.md) |
| T-1002 | Audit financial precision & overflow boundaries (`PaiseParser` scientific notation fix, `InrFormatter` `Long.MAX_VALUE`/`MIN_VALUE` guard, ledger/budget/goal/insights invariants) | P0 | T-1001 | Zero `Float`/`Double` arithmetic; `"1e5"` rejected cleanly; `Long` boundaries verified | VERIFIED | [PaiseParser.kt](app/src/main/java/com/moneytask/app/core/formatting/PaiseParser.kt), `PaiseParserTest` (5), `InrFormatterTest` (4), `FinancialInvariantsTest` (11), `Phase7EdgeCaseAuditTest` (5) |
| T-1003 | Execute cross-feature integration & regression QA (`CSV -> .mtbackup -> restore`, backup restore w/ active App Lock cooldown, exact timeout thresholds, isolated DataStore test seam) | P0 | T-1001 | Full cross-feature persistence, cooldown recovery, and `30s`/`1m`/`5m` thresholds pass cleanly | VERIFIED | [AppLockStore.kt](app/src/main/java/com/moneytask/app/core/security/AppLockStore.kt), `Phase10CrossFeatureQaTest` (2), `PortabilityIntegrationTest` (4), `AppLockSecurityTest` (3) |
| T-1004 | Audit full Room migration chain (`1 -> 4` continuous `MigrationTestHelper` + SQLCipher wrong-key rejection + 8-coroutine concurrent `DatabaseKeyManager` race test) | P0 | T-1001 | All `1..4` migrations, FK enforcement, wrong-passphrase denial, and key wrapping concurrency pass | VERIFIED | `DatabaseMigrationTest` (12/12 PASS on `arf_api34`) |
| T-1005 | Execute Compose UI, biometric lockout fallback, accessibility touch-target (`>=48.dp`), `MainActivity` configuration-recreation, and `FLAG_SECURE` instrumentation QA | P0 | T-1003 | All UI E2E flows, lockout fallback, `FLAG_SECURE`, and `scenario.recreate()` pass on emulator | VERIFIED | `MoneyTaskUiShellTest` (9/9), `MainActivityLifecycleQaTest` (1/1) PASS on `arf_api34` |
| T-1006 | Re-verify manifest permissions, `releaseRuntimeClasspath`, `Float`/`Double`/`Log.*` absence, R8 `assembleRelease`, and `lintDebug` | P0 | T-1002, T-1004 | Zero prohibited permissions/deps/logs; R8 `app-release-unsigned.apk` (`11M`) and `lintDebug` (0 errors) pass | VERIFIED | `ManifestSecurityTest`, `lintDebug` (0 errors, 8 advisories), `assembleRelease` (`11M`), `NO_PROHIBITED_DEPS` |
| T-1007 | Execute complete end-to-end verification suite cleanly after final code edit (`compileDebugKotlin`, `testDebugUnitTest --rerun-tasks`, `lintDebug`, `assembleDebug`, `assembleRelease`, `connectedDebugAndroidTest`) | P0 | T-1002..T-1006 | 65/65 unit + 22/22 Android instrumentation + lint + debug/release builds PASS | VERIFIED | 65/65 unit, 22/22 Android (`arf_api34`), 0 lint errors, `app-debug.apk` (`32M`), `app-release-unsigned.apk` (`11M`) |
| T-1008 | Synchronize Phase 10 documentation and author `PHASE_10_QA_REPORT.md` | P0 | T-1007 | All docs match actual test evidence and honest limitations | VERIFIED | [PHASE_10_QA_REPORT.md](PHASE_10_QA_REPORT.md), [CHANGELOG.md](CHANGELOG.md), [TASKS.md](TASKS.md) |

## Phase 11 — Release Packaging & Final Audit
| ID | Task | Priority | Dependencies | Acceptance Criteria | Status | Evidence |
|---|---|---|---|---|---|---|
| T-1101 | Add adaptive launcher icon, splash screen, release signing config, debug & release APKs | P0 | T-1001 | APK builds, installs on device/emulator, launches offline, final audit published | NOT_STARTED | — |

### Deferred (P2)
- `T-D01` On-device OCR receipt scanning (`DEFERRED`)
- `T-D02` Home-screen Glance widgets (`DEFERRED`)
- `T-D03` Transaction templates (`DEFERRED`)
- `T-D04` Advanced financial forecasting (`DEFERRED`)
- `T-D05` Advanced recurring rules (`DEFERRED`)
