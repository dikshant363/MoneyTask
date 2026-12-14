# Changelog

## [Unreleased] — Phase 5: Financial Engine & Core Ledger UI (2026-12-13)
### Added
- Upgraded Room schema to version 3 (`3.json`) via non-destructive `DatabaseMigrations.MIGRATION_2_3`, adding `void_reason`, `replaced_by_transaction_id`, and `index_transactions_replaced_by_transaction_id` on `transactions` for immutable audit history across transaction edits and voids.
- Implemented Phase 5 repository operations (`RoomAccountRepository`, `RoomCategoryRepository`, `RoomLedgerRepository`), `MoneyTaskViewModelFactory`, and live MVVM + UDF flows:
  - `AccountsScreen` & `AccountDetailScreen`: derived balances, opening balance/liability creation, metadata editing, archive/unarchive, usage-guarded delete, and per-account ledger activity.
  - `CategoriesScreen`: segmented Income/Expense view, India defaults (`Default` badge + transaction usage counts), custom category creation/editing, archive/restore, and usage-guarded deletion.
  - `TransactionEditorScreen` + `NumericAmountKeypad`: Expense, Income, and Transfer recording with `Long` paise validation (`PaiseParser`), `PaymentMethod` & manual UPI reference, `DatePickerDialog`, and auditable replacement-based editing.
  - Live `ActivityScreen`: date-grouped ledger history, search by note/UPI ref, type/date-range/account/category/`includeVoided` filters, detail sheet, and void confirmation with reason.
  - Live `HomeScreen`: real Room-backed net worth (`includeArchived = true` for total wealth preservation), privacy mask toggle, current-month Income/Expense totals (excluding transfers & opening balances), active account balances, and recent activity.
- Verified with 33 JVM unit tests (`testDebugUnitTest`), 8 connected instrumentation & Compose UI tests (`connectedDebugAndroidTest` on `arf_api34`), `lintDebug` (0 errors, 34 warnings), `assembleDebug`, and live APK screenshot inspection.

## [Unreleased] — Phase 4: Database Schema, DAOs & Migrations (2026-12-13)
### Added
- Implemented Room schema version 2 (`MoneyTaskDatabase`) with all 10 financial/task entities (`accounts`, `categories`, `transactions`, `recurring_rules`, `money_tasks`, `task_payments`, `budgets`, `savings_goals`, `goal_allocations`, `import_batches`) alongside retained `schema_metadata`, exported to `app/schemas/com.moneytask.app.core.database.MoneyTaskDatabase/2.json`.
- Implemented `DatabaseTypeConverters`, 9 Room DAOs with derived ledger balance queries (`AccountDao`), period income/expense totals excluding transfers and opening balances (`TransactionDao`), non-voided task payment totals (`MoneyTaskDao`, `TaskPaymentDao`), budget spend queries (`BudgetDao`), and goal allocation totals (`SavingsGoalDao`).
- Implemented pure-Kotlin domain models (`domain/model/*`), repository interfaces (`domain/repository/*`), mappers (`EntityMappers.kt`), transactional Room repositories (`RoomRepositories.kt`), and idempotent India default category seeding (`IndiaDefaultSeedData` — 12 Expense + 6 Income).
- Implemented non-destructive `DatabaseMigrations.MIGRATION_1_2` preserving v1 `schema_metadata` rows, verified with `MigrationTestHelper.runMigrationsAndValidate` and encrypted SQLCipher v1 → v2 migration + reopen tests on Android 14 (`arf_api34`).
- Verified with 27 JVM unit tests (`testDebugUnitTest`), 8 connected instrumentation tests (`connectedDebugAndroidTest`), `lintDebug` (0 errors), and `assembleDebug`.

## [Unreleased] — Phase 3: UI/UX Design System & Navigation Shell (2026-12-13)
### Added
- Implemented Material 3 design system (`ui/theme/`), adaptive & legacy launcher icons, reusable UI components (`ui/components/`), and 5-tab Navigation Compose shell (`Home`, `Tasks`, `Activity`, `Insights`, `More` + `QuickAddSheet`).

## [Unreleased] — Phase 2: Architecture & Gradle Bootstrap (2026-12-13)
### Added
- Bootstrapped Gradle `8.13` Kotlin DSL project (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 23`), Room `2.8.5` + SQLCipher `4.21.0`, Keystore AES-256-GCM DB key wrapping in `noBackupFilesDir`, `InrFormatter`, `PaiseParser`, and `BackupCrypto`.
