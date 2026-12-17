# MoneyTask — Relational Data Model (`DATA_MODEL.md`)

**Implemented Room Database Version:** `4` (`MoneyTaskDatabase`, `exportSchema = true`, schemas exported to `app/schemas/com.moneytask.app.core.database.MoneyTaskDatabase/1.json`, `2.json`, `3.json`, and `4.json`).

## 1. Core Financial Representation Rules
- **Monetary Unit:** All currency values are stored as `INTEGER` (`Long` in Kotlin) representing **paise** (`₹1.00 = 100 paise`). Zero `Float` or `Double` monetary fields exist.
- **Opening Balance Treatment (Auditable Ledger Entry):** Rather than storing an independently mutable `openingBalancePaise` column on `accounts`, opening funds are recorded atomically at account creation as an auditable `TransactionEntity` (`TransactionType.OPENING_BALANCE` for asset funds, `TransactionType.OPENING_LIABILITY` for opening credit-card/liability debt). Both types contribute to the derived account balance and net worth while remaining excluded from `INCOME` and `EXPENSE` totals.
- **Timestamps & Dates:**
  - Instant timestamps (`created_at`, `updated_at`, `archived_at`, `voided_at`, `completed_at`, `imported_at`) stored as UTC epoch milliseconds (`Long`).
  - Calendar dates (`transaction_date`, `due_date`, `start_date`, `end_date`, `next_occurrence`, `deadline`) stored as `LocalDate.toEpochDay()` (`INTEGER`) via `DatabaseTypeConverters`, preventing timezone shifts from moving transactions across calendar days.
- **Foreign Keys:** Enforced in SQLite via `PRAGMA foreign_keys = ON;` inside `SqlCipherDatabaseFactory.postKey`. Financial records use `RESTRICT` + `voided_at`/`archived_at` soft-lifecycle rather than destructive cascading deletes.

---

## 2. Implemented Entities (Schema v4 — 11 Tables Total)

### 2.0 `schema_metadata` (`SchemaMetadataEntity`, retained from v1)
- `meta_key` (`TEXT PK`), `meta_value` (`TEXT NOT NULL`), `updated_at_millis` (`INTEGER NOT NULL`).

### 2.1 `accounts` (`AccountEntity`)
- `id` (`TEXT PK`), `name` (`TEXT NOT NULL`), `account_type` (`TEXT NOT NULL`: `CASH`, `BANK`, `SAVINGS`, `WALLET`, `CREDIT_CARD`, `CUSTOM`), `currency_code` (`TEXT NOT NULL DEFAULT 'INR'`), `created_at` (`INTEGER NOT NULL`), `updated_at` (`INTEGER NOT NULL`), `archived_at` (`INTEGER NULL`).
- **Index:** `index_accounts_archived_at` on `(archived_at)`.

### 2.2 `categories` (`CategoryEntity`)
- `id` (`TEXT PK`), `name` (`TEXT NOT NULL`), `category_type` (`TEXT NOT NULL`: `INCOME`, `EXPENSE`), `icon_key` (`TEXT NOT NULL`), `color_key` (`TEXT NOT NULL`), `is_default` (`INTEGER NOT NULL`), `archived_at` (`INTEGER NULL`).
- **Index:** `index_categories_category_type_archived_at` on `(category_type, archived_at)`.
- **Seeding (`IndiaDefaultSeedData`):** 12 Expense + 6 Income India defaults seeded idempotently via `OnConflictStrategy.IGNORE` and deterministic IDs (`cat_exp_*`, `cat_inc_*`).

### 2.3 `transactions` (`TransactionEntity`)
- `id` (`TEXT PK`), `transaction_type` (`TEXT NOT NULL`: `INCOME`, `EXPENSE`, `TRANSFER`, `OPENING_BALANCE`, `OPENING_LIABILITY`), `amount_paise` (`INTEGER NOT NULL`, strictly `> 0`), `currency_code` (`TEXT NOT NULL DEFAULT 'INR'`), `account_id` (`TEXT NULL`, FK `accounts.id` `RESTRICT`), `from_account_id` (`TEXT NULL`, FK `accounts.id` `RESTRICT`), `to_account_id` (`TEXT NULL`, FK `accounts.id` `RESTRICT`), `category_id` (`TEXT NULL`, FK `categories.id` `RESTRICT`), `payment_method` (`TEXT NOT NULL DEFAULT 'OTHER'`), `upi_reference` (`TEXT NULL`), `description` (`TEXT NOT NULL DEFAULT ''`), `transaction_date` (`INTEGER NOT NULL`), `created_at` (`INTEGER NOT NULL`), `updated_at` (`INTEGER NOT NULL`), `voided_at` (`INTEGER NULL`), `void_reason` (`TEXT NULL`, added in v3), `replaced_by_transaction_id` (`TEXT NULL`, added in v3), `transfer_group_id` (`TEXT NULL`), `import_batch_id` (`TEXT NULL`, FK `import_batches.id` `SET_NULL`).
- **Indexes:** `(transaction_date)`, `(account_id, voided_at)`, `(from_account_id, voided_at)`, `(to_account_id, voided_at)`, `(category_id, voided_at)`, `(replaced_by_transaction_id)`, `(transfer_group_id)`, `(import_batch_id)`.

### 2.4 `recurring_rules` (`RecurringRuleEntity`)
- `id` (`TEXT PK`), `title` (`TEXT NOT NULL`), `description` (`TEXT NOT NULL DEFAULT ''`), `task_type` (`TEXT NOT NULL`), `expected_amount_paise` (`INTEGER NULL`), `currency_code` (`TEXT NOT NULL DEFAULT 'INR'`), `priority` (`TEXT NOT NULL DEFAULT 'MEDIUM'`), `default_category_id` (`TEXT NULL`, FK `categories.id` `SET_NULL`), `frequency` (`TEXT NOT NULL`: `DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`), `interval` (`INTEGER NOT NULL DEFAULT 1`), `start_date` (`INTEGER NOT NULL`), `next_occurrence` (`INTEGER NOT NULL`), `end_date` (`INTEGER NULL`), `timezone` (`TEXT NOT NULL`), `enabled` (`INTEGER NOT NULL DEFAULT 1`), `reminder_days_before` (`INTEGER NULL DEFAULT 1`, added in v4).
- **Indexes:** `(enabled, next_occurrence)`, `(default_category_id)`.
- **Recurrence Semantics (`RecurrenceCalculator`):** `nextDate(anchorStartDate, frequency, interval, occurrenceIndex)` computes month/year increments from `start_date` rather than iteratively from clamped intermediate dates, preventing Jan 31 → Feb 28/29 → Mar 28 drift and preserving leap-year anchors. Materialization runs idempotently using `UNIQUE(occurrence_key = "$ruleId:$dueDate")`. Editing/pausing/deleting a rule preserves already-generated `money_tasks` rows (`ON DELETE SET NULL` on `recurrence_rule_id`).

### 2.5 `money_tasks` (`MoneyTaskEntity`)
- `id` (`TEXT PK`), `title` (`TEXT NOT NULL`), `description` (`TEXT NOT NULL DEFAULT ''`), `task_type` (`TEXT NOT NULL`: `BILL`, `PAYMENT`, `SAVINGS`, `FINANCIAL_REVIEW`, `GENERAL`), `expected_amount_paise` (`INTEGER NULL`), `currency_code` (`TEXT NOT NULL DEFAULT 'INR'`), `due_date` (`INTEGER NOT NULL`), `reminder_at_millis` (`INTEGER NULL`), `reminder_days_before` (`INTEGER NULL DEFAULT 1`, added in v4), `last_reminded_stage` (`TEXT NULL`, added in v4), `use_exact_alarm` (`INTEGER NOT NULL DEFAULT 0`), `priority` (`TEXT NOT NULL DEFAULT 'MEDIUM'`), `workflow_status` (`TEXT NOT NULL DEFAULT 'PENDING'`: `PENDING`, `COMPLETED`, `CANCELLED`), `recurrence_rule_id` (`TEXT NULL`, FK `recurring_rules.id` `SET_NULL`), `occurrence_key` (`TEXT NULL`), `default_category_id` (`TEXT NULL`, FK `categories.id` `SET_NULL`), `completed_at` (`INTEGER NULL`), `archived_at` (`INTEGER NULL`, added in v4), `created_at` (`INTEGER NOT NULL`), `updated_at` (`INTEGER NOT NULL`).
- **Indexes:** `(workflow_status, due_date)`, `(recurrence_rule_id)`, `(default_category_id)`, `(archived_at)` (added in v4), `UNIQUE(occurrence_key)`.

### 2.6 `task_payments` (`TaskPaymentEntity`)
- `id` (`TEXT PK`), `task_id` (`TEXT NOT NULL`, FK `money_tasks.id` `CASCADE`), `transaction_id` (`TEXT NOT NULL`, FK `transactions.id` `RESTRICT`), `allocated_amount_paise` (`INTEGER NOT NULL`), `created_at` (`INTEGER NOT NULL`).
- **Indexes:** `(task_id)`, `(transaction_id)`, `UNIQUE(task_id, transaction_id)`.

### 2.7 `budgets` (`BudgetEntity`)
- `id` (`TEXT PK`), `category_id` (`TEXT NOT NULL`, FK `categories.id` `RESTRICT`), `limit_paise` (`INTEGER NOT NULL`), `currency_code` (`TEXT NOT NULL DEFAULT 'INR'`), `period` (`TEXT NOT NULL`: `MONTHLY`, `WEEKLY`), `start_date` (`INTEGER NOT NULL`), `rollover_policy` (`TEXT NOT NULL DEFAULT 'NONE'`).
- **Index:** `UNIQUE(category_id, period, start_date)`.

### 2.8 `savings_goals` (`SavingsGoalEntity`)
- `id` (`TEXT PK`), `title` (`TEXT NOT NULL`), `target_paise` (`INTEGER NOT NULL`), `currency_code` (`TEXT NOT NULL DEFAULT 'INR'`), `deadline` (`INTEGER NULL`), `status` (`TEXT NOT NULL DEFAULT 'ACTIVE'`).

### 2.9 `goal_allocations` (`GoalAllocationEntity`)
- `id` (`TEXT PK`), `goal_id` (`TEXT NOT NULL`, FK `savings_goals.id` `CASCADE`), `amount_paise` (`INTEGER NOT NULL`), `linked_transaction_id` (`TEXT NULL`, FK `transactions.id` `SET_NULL`), `created_at` (`INTEGER NOT NULL`).
- **Indexes:** `(goal_id)`, `(linked_transaction_id)`.

### 2.10 `import_batches` (`ImportBatchEntity`)
- `id` (`TEXT PK`), `source` (`TEXT NOT NULL`), `imported_at` (`INTEGER NOT NULL`), `record_count` (`INTEGER NOT NULL`), `import_status` (`TEXT NOT NULL`).

---

## 3. Financial Invariants & Migration Policy
1. **Derived Account Balance & Net Worth (`AccountDao` / `RoomAccountRepository`):** `AccountDao.observeAccountsWithBalances(includeArchived)` sums non-voided `OPENING_BALANCE`/`INCOME` (`+`), `OPENING_LIABILITY`/`EXPENSE` (`-`), incoming `TRANSFER` (`+`), and outgoing `TRANSFER` (`-`). `observeNetWorthPaise()` sums across all accounts (`includeArchived = true`) so archiving an account hides it from active pickers without altering net worth.
2. **Auditable Editing & Voiding (`RoomLedgerRepository`):** Posted transactions are never silently overwritten. `editTransaction` voids the original inside `database.withTransaction` with `void_reason = "Replaced by edit"` and `replaced_by_transaction_id` pointing to the newly inserted replacement row (blocked for already-voided, opening-balance, or `task_payments`-linked entries). `voidTransaction(id, reason)` marks `voided_at` and records `void_reason`.
3. **Task Completion vs. Payment Status (`MoneyTaskDao` / `RoomTaskRepository`):** `workflow_status` (`PENDING`/`COMPLETED`/`CANCELLED`) and `archived_at` are strictly independent of `PaymentStatus` (`UNPAID`/`PARTIALLY_PAID`/`PAID`/`NOT_APPLICABLE`), which is derived from non-voided `TaskPayment` allocations. Recording a payment executes atomically inside `database.withTransaction`: `BILL`/`PAYMENT` tasks insert an `EXPENSE` transaction, whereas `SAVINGS` tasks insert an account-to-account `TRANSFER` (`fromAccountId` -> `toAccountId`, zero expense/net-worth inflation). Overpayments (`allocated > remaining`), zero/negative amounts, archived/non-payable/cancelled tasks, and direct edits to task-linked transactions are rejected. Voiding a linked ledger entry recalculates the task's remaining payable balance.
4. **Budgets, Rollover & Savings Goal Integrity (`BudgetCalculator`, `RoomBudgetRepository`, `RoomGoalRepository`):**
   - `Budgets` reuse schema v4 without unnecessary migration: `BudgetCalculator.evaluate` computes non-overlapping `MONTHLY` (clamped to `startDate.dayOfMonth`, supporting anchor days 28–31 and leap years) and `WEEKLY` (7-day) cycles across up to `2,000` history cycles, counts only non-voided `EXPENSE` transactions in matching categories, uses `BigDecimal` intermediate scaling/additions to eliminate `Long` multiplication/rollover overflow, applies `NONE`, `CARRY_UNUSED` (surplus carries forward, overspending resets), or algebraic `CARRY_ALL` (cumulative surplus/deficit carries accurately across consecutive months, clamped at `>= 0` on final display allowance). Editing a budget's limit/policy evaluates historical rollover cycles under the current rule configuration because historical rule versions are not snapshotted separately.
   - `SavingsGoals` & `GoalAllocations` update metadata via SQL `UPDATE` (`SavingsGoalDao.updateGoalFields`, avoiding SQLite `REPLACE` cascade deletion of child `goal_allocations`), exclude rows whose `linked_transaction_id` points to a voided transaction (`t.voided_at IS NULL`), and offer atomic `transferAndAllocateToGoal` (`TRANSFER` + `GoalAllocation` inside `database.withTransaction`) without inflating expenses or net worth. Unallocated wealth equals `netWorthPaise - totalActiveGoalAllocatedPaise`.
5. **Migration Strategy:** `MIGRATION_1_2` upgrades v1 `schema_metadata` to v2 (`2.json`). `MIGRATION_2_3` adds `void_reason`, `replaced_by_transaction_id`, and `index_transactions_replaced_by_transaction_id` to `transactions` (`3.json`). `MIGRATION_3_4` adds `reminder_days_before`, `last_reminded_stage`, `archived_at`, and `index_money_tasks_archived_at` on `money_tasks` plus `reminder_days_before` on `recurring_rules` (`4.json`). All three migrations are verified via `MigrationTestHelper.runMigrationsAndValidate`. Destructive migrations (`fallbackToDestructiveMigration`) are prohibited.
6. **Portability & Full-Restore Dependency Order (Phase 8, Schema v4):** Phase 8 reuses schema v4 across all 11 Room tables (`schema_metadata`, `accounts`, `categories`, `import_batches`, `savings_goals`, `transactions`, `recurring_rules`, `money_tasks`, `budgets`, `task_payments`, `goal_allocations`). CSV export streams `TransactionDao.getTransactionsPage(limit = 250, offset)` inside a transaction snapshot (`moneytask-csv-v1`). Encrypted `.mtbackup` restoration validates decrypted archives in an isolated SQLCipher temporary Room DB (`PRAGMA foreign_key_check` + `FinancialIntegrityValidator`), captures an encrypted internal recovery file, then clears tables in reverse FK order (`goal_allocations` → `task_payments` → `budgets` → `money_tasks` → `recurring_rules` → `transactions` → `savings_goals` → `import_batches` → `categories` → `accounts` → `schema_metadata`) and re-inserts in forward FK order inside a single atomic `database.withTransaction` + balance reconciliation gate.
