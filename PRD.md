# MoneyTask — Product Requirements Document (`PRD.md`)

## 1. Vision & Core Philosophy
**"Manage your money like you manage your tasks."**

MoneyTask is a private, local-only Android application that unifies personal ledger accounting (INR / paise) with an actionable financial to-do workflow. It answers seven core owner questions offline, instantly, and without external accounts:
1. How much money is available (across accounts and net total)?
2. How much money was earned this period?
3. How much money was spent this period?
4. What financial obligations are pending or overdue?
5. What bills/payments are upcoming?
6. How much money is being saved toward goals?
7. Whether financial goals and budgets are on track.

---

## 2. Scope & Prioritization

### P0 — Initial Usable Product (MVP)
1. **Dashboard (Home):** Total balance, privacy hide/show toggle, monthly income, monthly expenses, savings summary, today's tasks, overdue obligations, upcoming bills, budget progress snapshot, recent transactions, quick-add actions.
2. **Income & Expense Tracking (Activity):** Fast numeric keypad entry, UPI/manual payment method tag, category, account, date, description, edit, and void/reversal.
3. **Multiple Accounts & Transfers:** Cash, Bank, Savings, Wallet, Credit Card, Custom; derived ledger balances; atomic account-to-account transfers that do not inflate income/expense/net worth.
4. **Money Task Management (Tasks):** Create/edit/delete (with confirmation)/complete/reschedule tasks across types (`BILL`, `PAYMENT`, `SAVINGS`, `FINANCIAL_REVIEW`, `GENERAL`), priorities, due dates, Today/Upcoming/Overdue/Completed sections.
5. **Bill Reminders:** Notification channels (`Due` default, `Overdue` high), runtime API 33+ `POST_NOTIFICATIONS` permission handling with graceful denial state, deferrable `WorkManager` background scheduling & periodic/boot/package-update reconciliation, lock-screen privacy masking (`Hide amounts in notifications` default ON), and automatic cancellation on completion/cancellation/full payment (without requesting `SCHEDULE_EXACT_ALARM`).
6. **Transaction History:** Date-grouped list, account/category filters, search, transaction detail sheet.
7. **India-Ready Categories & Formatting:** Pre-seeded INR (`₹`) categories (12 Expense, 6 Income), Indian lakh/crore formatting (`₹1,25,000`).
8. **Local Encrypted Database:** Room + SQLCipher (Android Keystore-backed key) in app-private storage.
9. **Basic Financial Reports (Insights):** Income vs. expenses, category breakdown, monthly trends, top spending categories driven by live Room queries.

### P1 — Complete Personal Finance Product
10. **Budgets:** Category budgets (monthly/weekly/custom start date, rollover policy) with real-time progress and alerts.
11. **Savings Goals:** Target amount, deadline, wealth earmarking via `GoalAllocation` (no double-counting).
12. **Recurring Obligations:** Idempotent rule engine (`DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`, custom interval) with month-end & DST safety.
13. **Financial Calendar:** Monthly/weekly calendar plotting due tasks, upcoming bills, and daily cashflow totals.
14. **Partial Payment Tracking:** Link one or more `Transaction` rows to a `MoneyTask` via `TaskPayment`; bill marks `PAID` only when `allocatedSum >= expectedAmountPaise`.
15. **Search & Filters:** Multi-facet filtering by date range, type, account, category, UPI tag, void status.
16. **CSV Import & Export:** SAF-based export and configurable column-mapping CSV import with preview, duplicate detection, invalid row reporting, and atomic commit.
17. **Encrypted Backup & Restore:** Manual SAF AES-256-GCM passphrase-encrypted full-archive export and validated atomic restore with rollback safety.
18. **App Lock:** Optional `BiometricPrompt` + PBKDF2-hashed PIN with configurable lock timeout.
19. **Advanced Analytics:** Savings rate, multi-month trend comparisons, budget variance.

### P2 — Deferred Enhancements (Post-MVP / Post-P1)
20. On-device OCR receipt scanning (strictly offline only; no Google cloud ML).
21. Home-screen Glance widgets.
22. Transaction templates.
23. Financial forecasting.
24. Complex recurrence rules (e.g., last business day of month).

---

## 3. Explicit Exclusions (Non-Negotiable)
- No internet permission, cloud sync, user accounts, subscriptions, or remote APIs.
- No SMS reading (`READ_SMS`) or automated bank/UPI scraping.
- No bank credential entry or storage.
- No advertisements, analytics, crash telemetry, or AI chatbots.
- No auto-posting financial transactions when a reminder notification triggers.

---

## 4. MVP Release Acceptance Criteria & Phase Progress
- **Delivered through Phase 9:** Local encrypted Room/SQLCipher ledger (schema v4), derived account balances, Account & Category management, Expense/Income/Transfer entry with numeric keypad, auditable Edit (void+replace) & Void workflows, multi-facet Activity search/filters, Money Task lifecycle (`PENDING`/`COMPLETED`/`CANCELLED`, archive, reopen) decoupled from `TaskPayment` status (`UNPAID`/`PARTIALLY_PAID`/`PAID`/`NOT_APPLICABLE`), idempotent `RecurringRule` occurrence generation, privacy-masked `WorkManager` local notifications (`TaskBootAndUpdateReceiver` verified across real emulator cold reboot), Category Budgets (`MONTHLY`/`WEEKLY`, anchor dates, `NONE`/`CARRY_UNUSED`/`CARRY_ALL` rollover), Savings Goals (`recordAllocation` + atomic `transferAndAllocateToGoal` without double-counting), Financial Calendar, live Ledger Insights, live Home Dashboard reconciliation, streaming SAF CSV Export/Import (`moneytask-csv-v1` with column mapping & duplicate resolution), AES-256-GCM encrypted `.mtbackup` Backup & Restore (`More → Backup and restore`), and optional Application Lock & Privacy Hardening (`More → Security & app lock`: 6–8 digit salted PBKDF2 PIN, `BIOMETRIC_STRONG` + PIN fallback, auto-lock timeouts, brute-force cooldowns, `AppLockGate` unmount-when-locked protection, `FLAG_SECURE`, and manifest/dependency/R8 audit).
- **Pending Phases 10–11:** Full QA & Release Signing (Phases 10–11).

1. Installs and launches offline on Android 8.0+ (API 26+) with zero registration.
2. All balances and report figures reconcile deterministically in `Long` paise.
3. Transfers update source and destination accounts atomically with zero net-worth change.
4. Tasks, partial `TaskPayment` links, and reminders behave deterministically across edits, completions, voids, and app/device restarts.
5. Encrypted local backup/restore and CSV export/import pass round-trip integrity tests.
6. Manifest audit confirms zero `INTERNET`, `READ_SMS`, or broad storage permissions.
7. Unit, Room migration, integration, UI, and security tests execute and pass; debug & release APKs build cleanly.
