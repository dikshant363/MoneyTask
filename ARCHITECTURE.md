# MoneyTask — System Architecture (`ARCHITECTURE.md`)

## 1. Architectural Style
MoneyTask uses a **single-module (`:app`), layered, offline-first architecture** following Unidirectional Data Flow (UDF) and Repository-based Single Source of Truth.

```
┌─────────────────────────────────────────────────────────────────────────┐
│                          PRESENTATION LAYER                             │
│  Jetpack Compose Screens · Material 3 Design System · Navigation        │
│  ViewModels (StateFlow<UiState>) · UI Event Handlers · InrFormatter     │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │ invokes UseCases / reads Domain Models
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                            DOMAIN LAYER                                 │
│  Pure Kotlin Domain Models · Ledger & Balance Calculators (Long paise)  │
│  Validation Rules · Recurrence Engine · Repository Interfaces           │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │ implemented by
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                             DATA LAYER                                  │
│  Repository Implementations · Room 2.8.5 DAOs · Entities · Mappers      │
│  Database @Transaction Coordinators · CSV & Encrypted Backup Engines    │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │ backed by
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                        CORE & DEVICE STORAGE                            │
│  Room 2.8.5 + SQLCipher 4.21.0 (SupportOpenHelperFactory)               │
│  Keystore-wrapped DB Key in noBackupFilesDir (NEVER DataStore/Prefs)    │
│  DataStore (non-sensitive prefs) · WorkManager 2.11.2 · BiometricPrompt │
└─────────────────────────────────────────────────────────────────────────┘
         NO SERVER  ·  NO API  ·  NO CLOUD  ·  NO INTERNET PERMISSION
```

---

## 2. Package Structure (`com.moneytask.app`)

| Package | Responsibility | Key Rules |
|---|---|---|
| `core/database` | `MoneyTaskDatabase` (Room 2.8.5, schema v4), `DatabaseMigrations` (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`), `DatabaseTypeConverters`, `IndiaDefaultSeedData`, `SqlCipherDatabaseFactory` (`SupportOpenHelperFactory`, SQLCipher logging disabled, `PRAGMA foreign_keys = ON`) | Export Room schemas (`app/schemas/`), enforce foreign keys & indexes, zero UI imports |
| `core/security` | `DatabaseKeyManager` (process-locked Android Keystore AES-256-GCM wrapping random 256-bit DB key in `noBackupFilesDir`), `BackupCrypto` (passphrase-derived AES-256-GCM Container v2 w/ AAD metadata header + v1 decrypt compat + PBKDF2-HMAC-SHA256 `210,000` iters), `PinHasher` (6–8 digit salted PBKDF2-HMAC-SHA256 + constant-time `MessageDigest.isEqual`), `AppLockStore` (`DataStoreAppLockRepository` w/ optional isolated test `DataStore` seam), `BiometricAuthenticator` (`BIOMETRIC_STRONG`), `AppLockManager` (`Mutex` + `AtomicLong` challenge + cooldown + lifecycle) | Never store DB passwords, raw PINs, or passphrases in `DataStore`, `SharedPreferences`, or `SavedState`; keep App Lock strictly decoupled from SQLCipher DB key; zero sensitive logging |
| `core/portability` | `CsvEngine` (streaming UTF-8 `kcsv:2.2.0` RFC 4180 CSV export/import, Indian bank presets, strict `PaiseParser`, composite duplicate fingerprints), `BackupSerializer` (SHA-256 canonical JSON across all 11 Room tables + `ReminderPreferences`), `FinancialIntegrityValidator` (`PRAGMA foreign_key_check` + full integer-paise reconciliation) | Bounded-memory paged CSV export (`250` rows/page), zero `Float`/`Double`, zero temp plaintext on disk |
| `core/notifications` | `ReminderPreferencesStore` (DataStore), `TaskReminderEvaluator`, `TaskNotificationDisplayer`, `WorkManagerTaskReminderScheduler`, `TaskReminderWorker` (12h periodic + one-shot delayed + immediate), `TaskBootAndUpdateReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`) | Never auto-create transactions on reminder fire; mask sensitive titles/amounts (`VISIBILITY_PRIVATE`) by default; no exact-alarm permissions |
| `core/formatting` | `InrFormatter` (guarded `Long.MIN_VALUE` check), strict `PaiseParser` (`BigDecimal` → `Long`, rejecting scientific `e`/`E` notation & overflow) | Zero `Float`/`Double` arithmetic |
| `core/common` | `AppContainer` (manual DI wiring database + all 7 repositories), `MoneyTaskViewModelFactory`, `DispatcherProvider`, `ClockProvider`, `AppResult<T>` | Inject `ClockProvider` for deterministic tests |
| `data/local` | `data/local/entity/*` (10 Room entities), `data/local/dao/*` (9 DAOs + ledger/budget/goal projection POJOs) | All monetary columns are `INTEGER` (`Long` paise) |
| `data/mapper` | `EntityMappers.kt` converting between Room entities/rows and pure Kotlin domain models | Explicit, deterministic mapping |
| `data/repository` | `RoomRepositories.kt` & `RoomPortabilityRepository.kt` implementing all 8 `domain/repository` interfaces using `database.withTransaction` + isolated staging SQLCipher Room DB validation + encrypted recovery point | Atomic multi-record writes, auditable edit/void, `updateGoalFields` non-cascading goal updates, usage-aware delete guards, staging DB restore validation |
| `domain/model` | Pure Kotlin immutable models, enums & deterministic calculators (`Account`, `Category`, `LedgerTransaction`, `MoneyTask`, `TaskPayment`, `RecurringRule`, `RecurrenceCalculator`, `Budget`, `BudgetCalculator`, `SavingsGoal`, `GoalAllocation`, `InsightsCalculator`, `FinancialCalendarCalculator`, `ImportBatch`, `PortabilityModels`) | Zero Android/Room dependencies; `Long` paise arithmetic (`BigDecimal` overflow-safe scaling, algebraic `CARRY_ALL` rollover, completed-unpaid calendar obligations) |
| `domain/repository` | Repository interfaces (`AccountRepository`, `CategoryRepository`, `LedgerRepository`, `TaskRepository`, `BudgetRepository`, `GoalRepository`, `ImportBatchRepository`, `PortabilityRepository`) | Contract boundary between Domain and Data |
| `domain/usecase` | Planned standalone domain UseCases for cross-repository workflows (Phase 9+); pure planning/insights calculators live in `domain/model/PlanningCalculators.kt` behind repository contracts | Enforce all invariants before persistence |
| `feature/*` | Phase 5–11 live features: `home`, `activity`, `transactions`, `tasks`, `budgets`, `goals`, `calendar`, `insights`, `accounts`, `categories`, `backup` (`BackupAndRestoreScreen`, `BackupAndRestoreViewModel`, `BackupAndRestoreUiState` via Android SAF), `security` (`AppLockGate`, `AppLockScreen`, `SecuritySettingsScreen`, `SecuritySettingsViewModel`, `SecuritySettingsUiState`), `more` (`MoreScreen` w/ live Reminder & Privacy DataStore controls via `MorePreferencesViewModel`, `AboutScreen` w/ `BuildConfig` version & Open-Source Licenses, and active `Settings` preference summary) | Each feature owns its `Screen`, `ViewModel` (`StateFlow`), and immutable `UiState`, collected via `collectAsStateWithLifecycle()`; `AppLockGate` unmounts protected screens when locked |
| `navigation` | `TopLevelDestination`, `MoneyTaskRoutes` (`ACCOUNTS`, `ACCOUNT_DETAIL_PATTERN`, `CATEGORIES`, `BUDGETS`, `SAVINGS_GOALS`, `CALENDAR`, `BACKUP_AND_RESTORE`, `SECURITY`, `TRANSACTION_EDITOR_PATTERN`, `TASK_EDITOR_PATTERN`, `MORE_DETAIL_PATTERN`), `MoneyTaskBottomBar`, `MoneyTaskAppShell` | Preserves top-level tab state (`saveState`/`restoreState`); primary Add action lives inside `MoneyTaskTopBar` (resolving `T-304` FAB overlap) |
| `ui/theme` | `Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt`, `Elevation.kt`, `Theme.kt` (`MoneyTaskTheme`, `ThemeMode`, `MoneyTaskThemeTokens`) | Light/Dark/System themes, `tnum` tabular figures, 4dp spacing grid |
| `ui/components` | `NumericAmountKeypad`, `AmountKeypadInput`, `MoneyAmountText`, `MoneyTaskCard`, `SectionHeader`, `StatusBadge`, `StateViews`, `MoneyTaskTopBar`, `QuickAddSheet` | Stateless reusable Compose building blocks |

---

## 3. Dependency Injection & Concurrency
- **Manual Constructor Injection via `AppContainer`** instantiated in `MoneyTaskApplication`.
- **SQLite / Room Initialization:**
  1. `System.loadLibrary("sqlcipher")` and `net.zetetic.database.sqlcipher.Logger.setTarget(NoopTarget())` before DB open.
  2. `DatabaseKeyManager` retrieves or generates a 32-byte `SecureRandom` database key wrapped with Android Keystore (`AES/GCM/NoPadding`) stored in `context.noBackupFilesDir`.
  3. `SupportOpenHelperFactory(dbKey, hook, true)` executes `PRAGMA cipher_log_level = NONE;` in `SQLiteDatabaseHook.postKey` and zeros the temporary key array after factory handoff where supported.
- **Reads & Writes:** Room DAOs expose `Flow<T>` mapped on `Dispatchers.IO`; writes validate domain invariants in UseCases before entering Room `withTransaction`.
