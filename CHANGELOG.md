# Changelog

## [Unreleased] — Phase 7: Financial Management & Integrity Audit (2026-12-16)
### Added & Changed
- Implemented pure-Kotlin Phase 7 planning & analytics calculators (`PlanningCalculators.kt`: `BudgetCalculator`, `InsightsCalculator`, `FinancialCalendarCalculator`) preserving `Long` integer paise storage/arithmetic and zero-transfer/opening-balance/void exclusion invariants, using `BigDecimal` intermediate scaling for overflow-safe utilization, savings rate, and rollover additions.
- Extended `BudgetDao`, `SavingsGoalDao`, `BudgetRepository`, and `GoalRepository` (`RoomBudgetRepository`, `RoomGoalRepository`) on schema v4 with cycle/rollover budget evaluation, expense-category validation, void-safe goal allocation sums, SQL `UPDATE` goal edits (`updateGoalFields`, preventing `ON DELETE CASCADE` allocation loss), pause/achieve/archive/delete management, and atomic `transferAndAllocateToGoal`.
- Implemented live UI modules:
  - `BudgetsScreen` & `BudgetsViewModel`: Monthly/Weekly cycle limits, anchor start dates (days 28–31 & leap years), `NONE`/`CARRY_UNUSED`/algebraic `CARRY_ALL` rollover policies, rollover delta chips, archived category name preservation, and delete confirmation.
  - `SavingsGoalsScreen` & `SavingsGoalsViewModel`: Net worth vs Earmarked vs Unallocated integrity summary, manual Earmark/Release and atomic `Transfer & Earmark` sheet, goal detail allocation history, and Pause/Achieve/Archive/Delete controls.
  - `FinancialCalendarScreen` & `FinancialCalendarViewModel`: Month navigator, Mon–Sun dot-annotated cashflow/task grid, and selected-day transaction + obligation agenda (accounting completed-unpaid and partial remaining obligations).
  - Real `InsightsScreen` & `InsightsViewModel` (replacing Phase 3 preview placeholders): 5 period filters, Income/Expense/Net Cashflow/Savings Rate (`N/A` on zero income, unclamped negative/`>100%`), Top Spending Categories breakdown, 6-Month Cashflow Trend `Canvas` bar chart, Budget Performance, and Savings Goal Allocation summary.
  - Updated `HomeScreen` & `HomeViewModel` with live `Budgets & Savings Goals` summary card and archived category label support.
- Closed Phase 6 cleanly (`0a86e9ccfbf3bcebe1d32895e12520e6675f7708`, parent Phase 5 `b069af9f1f23405f2834b297c8ac217602bcde83`) after actual Android emulator cold-reboot (`adb reboot` -> `BOOT_COMPLETED` -> `TaskBootAndUpdateReceiver` -> `TaskReminderWorker` `SUCCESS`) verification.
- Verified Phase 7 audit with 47 JVM unit tests (`testDebugUnitTest`), 12 connected Android tests (`connectedDebugAndroidTest` on `arf_api34` incl. SQLCipher Phase 7 close/reopen test), `lintDebug` (0 errors, 8 intentional dependency version warnings), `assembleDebug`, post-fix emulator walkthrough screenshots (`p7_audit_budgets.png`–`p7_audit_home.png`), zero `Float`/`Double` in `domain`/`data`, and runtime logcat audit (`0` sensitive financial entries).

## [Unreleased] — Phase 6: Task & Notification Engine (2026-12-15)
### Added & Changed
- Upgraded Room schema to version 4 (`4.json`) via non-destructive `DatabaseMigrations.MIGRATION_3_4`, adding `archived_at` (with `index_money_tasks_archived_at`), `reminder_days_before`, and `last_reminded_stage` on `money_tasks`, plus `reminder_days_before` on `recurring_rules`.
- Implemented full MoneyTask obligation lifecycle (`PENDING`, `COMPLETED`, `CANCELLED`, reopen, archive/unarchive) decoupled from payment status (`NOT_APPLICABLE`, `UNPAID`, `PARTIALLY_PAID`, `PAID`) and atomic `TaskPayment` ledger integration (`EXPENSE` for payable obligations, `TRANSFER` for `SAVINGS` goals, overpayment/duplicate/linked-edit rejection, and payment voiding with remaining-balance reconciliation).
- Fixed `RecurrenceCalculator` month/year anchor preservation (preventing Jan 31 → Feb 28/29 → Mar 28 drift) and implemented idempotent recurring occurrence materialization (`UNIQUE(occurrence_key)`), rule pause/resume, and rule deletion preserving historical tasks.
- Implemented deferrable local `WorkManager` reminder engine (`TaskReminderEvaluator`, `TaskNotificationDisplayer`, `WorkManagerTaskReminderScheduler`, `TaskReminderWorker`, `TaskBootAndUpdateReceiver` for `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`), DataStore `ReminderPreferencesStore` (lock-screen privacy masking enabled by default), API 33+ `POST_NOTIFICATIONS` permission handling, and `MoreScreen` Reminder & Privacy toggles.
- Built live `TasksScreen`, `TaskEditorScreen`, `TaskPaymentSheet`, `TaskDetailSheet`, `RecurringRulesSheet`, and wired live `Obligations & Tasks` summaries onto `HomeScreen`.
- Resolved `T-304` by replacing the bottom-right overlay FAB with `PrimaryTopBarAddButton` in `MoneyTaskTopBar`, and addressed 26 of 34 `T-305` lint warnings (added adaptive `<monochrome>` icon, `ic_notification_moneytask`, `drawable-v24`, `Modifier` parameter fixes).
- Verified Phase 6 with 38 JVM unit tests (`testDebugUnitTest`), 10 connected Android tests (`connectedDebugAndroidTest` on `arf_api34`), `lintDebug` (0 errors, 8 intentional dependency version warnings), `assembleDebug` (`32 MB` APK), live `MY_PACKAGE_REPLACED` + actual `adb reboot` cold-boot `BOOT_COMPLETED` reconciliation (`TaskBootAndUpdateReceiver` -> `TaskReminderWorker` `SUCCESS`, zero duplicate/stale reminders across active/completed/cancelled/archived/rescheduled tasks, zero sensitive log entries), and 12 emulator screenshots (`p6_01`–`p6_12`).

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
