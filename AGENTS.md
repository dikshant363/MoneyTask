# AGENTS.md — MoneyTask Engineering Operating Manual

## 1. Project Purpose
**MoneyTask** is a strictly local-only, offline-first native Android application combining personal finance ledger tracking (INR / paise) with actionable financial task management ("Manage your money like you manage your tasks").

## 2. Non-Negotiable Architecture & Privacy Rules
1. **Zero Network / Cloud:** No `INTERNET` permission in `AndroidManifest.xml`. No Firebase, Supabase, Retrofit, Ktor, analytics, crash reporters, ads, or remote APIs.
2. **Zero Sensitive Permissions:** No SMS reading, no contacts, no broad external storage permissions (`READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE`). Use Android Storage Access Framework (SAF) for file import/export.
3. **Layered Architecture (`presentation` → `domain` → `data` / `core`):**
   - **Composables** never access Room DAOs, repositories, or `Context` database handles directly.
   - **Activities** contain zero financial or business logic.
   - **ViewModels** expose immutable `StateFlow<UiState>` and delegate business logic to domain use cases.
   - **Domain** uses pure Kotlin models and deterministic calculations (no Android framework imports where avoidable).
   - **Data** encapsulates Room entities, DAOs, database transactions, mappers, and repository implementations.
   - **Manual DI** via an `AppContainer` in `MoneyTaskApplication`; no Hilt/Dagger/Koin unless explicitly approved.
   - Single-app module (`:app`) unless future scale strictly requires split modules.
4. **No Blocking Main Thread:** All Room queries, file I/O, crypto, and CSV parsing must run on `Dispatchers.IO` or `Dispatchers.Default`.

## 3. Financial Correctness Rules (Strict)
1. **Integer Paise Only:** All monetary amounts in entities, domain models, calculations, and UI state MUST use `Long` representing **paise** (1 INR = 100 paise). **Never use `Float` or `Double` for money.**
2. **Exact Parsing:** Convert user-entered or CSV decimal strings to `Long` paise using `BigDecimal` with exact scale validation (reject >2 decimal places unless explicitly rounded/flagged on import, reject overflow, reject NaN/Infinity).
3. **Derived Account Balances:** Account balance is ALWAYS computed from ledger state:
   `openingBalancePaise + incomePaise - expensePaise + incomingTransferPaise - outgoingTransferPaise`
   excluding voided transactions (`voidedAt == null`). Never store an independently mutable `currentBalance` column.
4. **Transfer Invariants:** Transfers move value between `fromAccountId` and `toAccountId` atomically inside `@Transaction`. Transfers NEVER count as income, expense, or net-worth change.
5. **Immutable Audit Trail:** Never hard-delete posted financial transactions; void/reverse with `voidedAt` (and compensating entry if needed) so history is never silently lost.
6. **Task vs. Payment Separation:** Marking a `MoneyTask` completed does NOT create a transaction. Bill/payment obligations only become `PAID` when linked `TaskPayment` allocations equal or exceed `expectedAmountPaise`. Partial payments are first-class.
7. **Goal Allocations:** `GoalAllocation` tracks earmarked allocation of existing wealth and must never double-count balances or net worth.
8. **Recurring Rules:** Generate task occurrences idempotently using deterministic period keys; handle month-end clamping (e.g., Jan 31 → Feb 28/29) and device timezone/DST cleanly; never auto-create financial `Transaction` records from a background reminder.

## 4. Security & Logging Rules
1. **Zero Financial Data in Logs:** Never log amounts, descriptions, account names, passphrases, PINs, or backup payloads in `Log.*` (even in debug builds).
2. **Encryption:** Use vetted platform crypto (`Android Keystore`, `AES/GCM/NoPadding`, `PBKDF2WithHmacSHA256`, `SQLCipher` or explicitly documented fallback, `BiometricPrompt`). Never write custom crypto primitives.
3. **Backup Safety:** `android:allowBackup="false"` and restrictive `data_extraction_rules.xml` / `backup_rules.xml`. Restores must validate schema/integrity, create an internal recovery snapshot, and roll back cleanly on failure.

## 5. Coding Conventions
- Language: Kotlin (strict null-safety, immutable `val` data classes, sealed UI states/results).
- Formatting: Indian numbering format (`₹1,25,000` / `₹12,500.50`) via centralized `InrFormatter` in `core/formatting/`.
- Dates/Times: `java.time` (`LocalDate`, `Instant`, `YearMonth`, `ZoneId`) stored in Room as epoch millis (`Long`) or ISO-8601 strings via audited `@TypeConverter`s.
- Dependencies: All dependency versions MUST live in `gradle/libs.versions.toml` and be documented in `THIRD_PARTY_NOTICES.md`.

## 6. Testing & Definition of Done
A task in `TASKS.md` may transition to `VERIFIED` ONLY when:
1. Code is implemented according to architecture and financial rules.
2. Unit/integration/UI tests covering the behavior are written and **actually executed with PASS** (never mark verified without running).
3. Android Lint (`./gradlew lint`) and compilation (`./gradlew assembleDebug`) pass with zero critical issues.
4. Documentation (`TASKS.md`, `DATA_MODEL.md`, `CHANGELOG.md`, etc.) reflects actual behavior.
5. Security invariants (no `INTERNET` permission, no `Float`/`Double` money, no sensitive logs) are verified.
