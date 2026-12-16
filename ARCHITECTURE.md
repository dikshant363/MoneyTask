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
| `core/security` | `DatabaseKeyManager` (Android Keystore AES-256-GCM wrapping random 256-bit DB key in `noBackupFilesDir`), `BackupCrypto` (passphrase-derived AES-256-GCM independent of Keystore) | Never store DB passwords in `DataStore` or `SharedPreferences`; zero sensitive logging |
| `core/notifications` | `ReminderPreferencesStore` (DataStore), `TaskReminderEvaluator`, `TaskNotificationDisplayer`, `WorkManagerTaskReminderScheduler`, `TaskReminderWorker` (12h periodic + one-shot delayed + immediate), `TaskBootAndUpdateReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`) | Never auto-create transactions on reminder fire; mask sensitive titles/amounts (`VISIBILITY_PRIVATE`) by default; no exact-alarm permissions |
| `core/formatting` | `InrFormatter`, strict `PaiseParser` (`BigDecimal` → `Long`) | Zero `Float`/`Double` arithmetic |
| `core/common` | `AppContainer` (manual DI wiring database + all 7 repositories), `MoneyTaskViewModelFactory`, `DispatcherProvider`, `ClockProvider`, `AppResult<T>` | Inject `ClockProvider` for deterministic tests |
| `data/local` | `data/local/entity/*` (10 Room entities), `data/local/dao/*` (9 DAOs + ledger/budget/goal projection POJOs) | All monetary columns are `INTEGER` (`Long` paise) |
| `data/mapper` | `EntityMappers.kt` converting between Room entities/rows and pure Kotlin domain models | Explicit, deterministic mapping |
| `data/repository` | `RoomRepositories.kt` implementing all 7 `domain/repository` interfaces using `database.withTransaction` | Atomic multi-record writes, auditable edit/void, `updateGoalFields` non-cascading goal updates, usage-aware delete guards |
| `domain/model` | Pure Kotlin immutable models, enums & deterministic calculators (`Account`, `Category`, `LedgerTransaction`, `MoneyTask`, `TaskPayment`, `RecurringRule`, `RecurrenceCalculator`, `Budget`, `BudgetCalculator`, `SavingsGoal`, `GoalAllocation`, `InsightsCalculator`, `FinancialCalendarCalculator`, `ImportBatch`) | Zero Android/Room dependencies; `Long` paise arithmetic (`BigDecimal` overflow-safe scaling, algebraic `CARRY_ALL` rollover, completed-unpaid calendar obligations) |
| `domain/repository` | Repository interfaces (`AccountRepository`, `CategoryRepository`, `LedgerRepository`, `TaskRepository`, `BudgetRepository`, `GoalRepository`, `ImportBatchRepository`) | Contract boundary between Domain and Data |
| `domain/usecase` | Planned standalone domain UseCases for cross-repository workflows (Phase 8+); pure planning/insights calculators live in `domain/model/PlanningCalculators.kt` behind repository contracts | Enforce all invariants before persistence |
| `feature/*` | Phase 5–7 live features: `home` (`HomeScreen`, `HomeViewModel`, `HomeUiState` w/ real obligation + budget/goal summaries), `activity` (`ActivityScreen`, `ActivityViewModel`, `ActivityUiState`), `transactions` (`TransactionEditorScreen`, `TransactionEditorViewModel`, `TransactionEditorUiState`), `tasks` (`TasksScreen`, `TasksViewModel`, `TasksUiState`, `TaskEditorScreen`, `TaskEditorViewModel`, `TaskEditorUiState`, `TaskPaymentSheet`), `budgets` (`BudgetsScreen`, `BudgetsViewModel`, `BudgetsUiState`), `goals` (`SavingsGoalsScreen`, `SavingsGoalsViewModel`, `SavingsGoalsUiState`), `calendar` (`FinancialCalendarScreen`, `FinancialCalendarViewModel`, `FinancialCalendarUiState`), `insights` (`InsightsScreen`, `InsightsViewModel`, `InsightsUiState`), `accounts` (`AccountsScreen`, `AccountDetailScreen`, `AccountsViewModel`, `AccountDetailViewModel`), `categories` (`CategoriesScreen`, `CategoriesViewModel`), `more` (`MoreScreen` w/ live Reminder & Privacy DataStore controls via `MorePreferencesViewModel`, `MoreDetailPlaceholderScreen` for Phases 8–11 sections) | Each feature owns its `Screen`, `ViewModel` (`StateFlow`), and immutable `UiState`, collected via `collectAsStateWithLifecycle()` |
| `navigation` | `TopLevelDestination`, `MoneyTaskRoutes` (`ACCOUNTS`, `ACCOUNT_DETAIL_PATTERN`, `CATEGORIES`, `BUDGETS`, `SAVINGS_GOALS`, `CALENDAR`, `TRANSACTION_EDITOR_PATTERN`, `TASK_EDITOR_PATTERN`, `MORE_DETAIL_PATTERN`), `MoneyTaskBottomBar`, `MoneyTaskAppShell` | Preserves top-level tab state (`saveState`/`restoreState`); primary Add action lives inside `MoneyTaskTopBar` (resolving `T-304` FAB overlap) |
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
