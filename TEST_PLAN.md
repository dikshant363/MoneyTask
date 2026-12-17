# MoneyTask — Test & Verification Plan (`TEST_PLAN.md`)

**Rule:** No test suite or check is marked `PASS` unless executed after the latest relevant edit with verified output.

---

## 1. Unit Tests (`app/src/test`)
- **Formatting & Paise Parsing:**
  - Exact `BigDecimal` → `Long` paise conversion (`"125.50"` → `12550L`, `"0.01"` → `1L`, `"1000000"` → `100000000L`).
  - Rejection of invalid inputs (`""`, `"12.345"`, `"-5"`, `"NaN"`, overflow beyond `Long.MAX_VALUE / 100`).
  - Indian numbering formatter (`50000L` → `"₹500"`, `1250000L` → `"₹12,500"`, `12500000L` → `"₹1,25,000"`, `100000000L` → `"₹10,00,000"`).
- **Ledger & Balance Accounting:**
  - Derived account balance = `opening + income - expense + transfersIn - transfersOut` (excluding voided entries).
  - Transfers do not change net worth, monthly income, or monthly expenses.
  - Voiding a transaction excludes it from balance/report totals while preserving record history.
- **Tasks, Partial Payments & Recurrence:**
  - Partial `TaskPayment` sum transitions task `PENDING` → `PARTIALLY_PAID` → `PAID` only when `allocated >= expectedAmountPaise`.
  - Duplicate `(taskId, transactionId)` link rejection.
  - Voiding a linked payment reverts task status accurately.
  - Idempotent recurrence generation across month-ends (Jan 31 → Feb 28/29), leap years, DST boundaries, and repeated invocations.
- **Budgets, Goals, Calendar & Insights (Phase 7):**
  - `BudgetCalculator` monthly anchor days 28–31 & leap-year clamping (Jan 31 → Feb 28/29), weekly cross-year boundaries, 150+ consecutive rollover cycles, closed-period voiding, `NONE`/`CARRY_UNUSED`/algebraic `CARRY_ALL` rollovers, `BigDecimal` overflow guards, and category archival/deletion protection.
  - `RoomBudgetRepository` expense-only validation & duplicate-key rejection; `RoomGoalRepository` atomic `transferAndAllocateToGoal` (`TRANSFER` + `GoalAllocation`), `updateGoalFields` preserving allocations on target reduction, partial release rejection, void-aware allocation reconciliation, multi-goal single-account transfers, and SQLCipher close/reopen verification (`DatabaseMigrationTest`).
  - `FinancialCalendarCalculator` (including completed-unpaid & partial remaining obligations, archived/void exclusion, due-date moves, timezone independence) & `InsightsCalculator` (zero income `"N/A"`, zero expense `100.0%`, unclamped negative/`>100%` rates, `10^15` paise overflow resistance, transfer/opening-balance/void exclusion) (`PlanningCalculatorsAndPhase7Test`, `Phase7EdgeCaseAuditTest`, `ActivityAndInsightsViewModelTest`, `HomeViewModelTest`, `MoneyTaskUiShellTest`: `47` JVM unit tests + `12` connected Android tests PASS).

## 2. Room Database & Migration Tests (`app/src/test` w/ Robolectric & `app/src/androidTest`)
- CRUD for all 10 entities.
- Foreign-key `RESTRICT` and `CASCADE` behavior verification.
- Atomic `@Transaction` rollback when transfer destination or task link fails mid-operation.
- Schema export verification (`1.json`..`4.json` on disk) and version-to-version migration tests (`MigrationTestHelper.runMigrationsAndValidate` for `1 -> 2`, `2 -> 3`, and `3 -> 4`, plus SQLCipher migration & reopen verification).
- SQLCipher database open/re-open with Keystore-wrapped key surviving app restart.

## 3. Integration Tests
- End-to-end "Pay Bill" & "Savings Transfer" flows: task → ledger transaction (`EXPENSE` / `TRANSFER`) → `TaskPayment` allocation → remaining balance & derived `PaymentStatus` update → void payment reconciliation.
- CSV import preview, duplicate detection (exact-ID + composite + intra-file), invalid-row error reporting, voided/transfer/missing-account handling, and atomic rollback on forced error (`CsvEngineTest`, `PortabilityIntegrationTest`).
- Encrypted backup export (`.mtbackup` Container v2 w/ AAD), wrong-passphrase / tampered tag / tampered header/salt/IV / truncated / future-version rejection (`BackupCryptoTest`), cross-device restore simulation, forced mid-restore `ENOSPC` failure rollback, full 11-table financial regression (`PortabilityIntegrationTest`), and SQLCipher close/reopen verification (`DatabaseMigrationTest`).
- Interactive Backup & Restore Compose UI workflows (`BackupAndRestoreViewModelTest`, `MoneyTaskUiShellTest`: `58` JVM unit tests + `15` connected Android tests PASS).
- Local reminder scheduling (`WorkManager` via `WorkManagerTestInitHelper` / `TaskReminderEvaluator`), edit rescheduling, completion/cancellation/archival cancellation, privacy masking, and real `MY_PACKAGE_REPLACED` + `adb reboot` (`BOOT_COMPLETED`) reconciliation (`TaskBootAndUpdateReceiver`) with deduplication verified (38 JVM unit tests + 10 connected Android tests PASS).

## 4. Compose UI & Accessibility Tests (`app/src/androidTest`)
- Bottom navigation across all 5 tabs (`Home`, `Tasks`, `Activity`, `Insights`, `More`) on compact `360dp` screen.
- Numeric keypad transaction entry, edit, void, and transfer flows.
- Task creation, completion, reschedule, and payment linking.
- Search, account/category filters, dark/light mode rendering, empty/error states, and touch-target / `contentDescription` semantics checks.

- App Lock & Security Hardening (Phase 9) & Cross-Feature QA (Phase 10):
  - `PinHasher` 6–8 digit validation, 16-byte random salt uniqueness, `210,000`-iteration PBKDF2-HMAC-SHA256 verification, and constant-time equality (`AppLockSecurityTest`).
  - `AppLockManager` state transitions, persisted cooldown throttling (`5->30s`..`8+->300s`) and exact boundary expiry recovery (`t+29,999ms` blocked vs `t+30,000ms` reset), exact `timeoutMillis - 1` vs `timeoutMillis` relock thresholds (`30s`, `1m`, `5m`, clock rollback), config-change preservation, stale biometric `AtomicLong` challenge rejection, and SQLCipher DB key + `.mtbackup` independence (`AppLockSecurityTest`, `AppLockDatabaseSeparationAndPersistenceTest`, `Phase10CrossFeatureQaTest`, `DatabaseMigrationTest`).
  - `PaiseParser` `Long.MAX_VALUE`/`-Long.MAX_VALUE` bounds, `"1e5"` scientific-notation & `"Infinity"` rejection, and `InrFormatter` `Long.MIN_VALUE` fast-fail (`PaiseParserTest`, `InrFormatterTest`).
  - Continuous `1 -> 4` `MigrationTestHelper` validation, wrong SQLCipher passphrase rejection, and 8-coroutine concurrent `DatabaseKeyManager` key-wrapping test (`DatabaseMigrationTest`).
  - Interactive `More → Security & app lock` setup/change/disable PIN, timeout selection, biometric cancellation & `UnavailableOrLockedOut` PIN fallback, biometric hardware-unavailable PIN-only UI, `48.dp` touch-target checks, `AppLockGate` unmount protection, and real `ActivityScenario<MainActivity>` configuration recreation + `FLAG_SECURE` window check (`MoneyTaskUiShellTest`, `MainActivityLifecycleQaTest`: `65` JVM unit tests + `22` connected Android tests PASS).

## 5. Security & Release Verification
- Merged `AndroidManifest.xml` (debug & release) inspection: zero `INTERNET`, `READ_SMS`, `RECEIVE_SMS`, `READ_CONTACTS`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `SCHEDULE_EXACT_ALARM`, or location permissions; `allowBackup="false"`, `usesCleartextTraffic="false"`. (`androidx.work` merges read-only `ACCESS_NETWORK_STATE` for WorkManager constraints; zero sockets/HTTP.)
- Gradle `releaseRuntimeClasspath` dependency audit: zero Firebase, analytics, crash telemetry, HTTP client, or advertising artifacts.
- Source & logcat grep check: zero `Float`/`Double` monetary fields, zero `Log.*` statements in `app/src/main/`, and clean emulator `logcat`.
- `./gradlew --no-daemon --offline compileDebugKotlin testDebugUnitTest --rerun-tasks lintDebug assembleDebug assembleRelease connectedDebugAndroidTest` executed cleanly after final code edits (`65/65` JVM unit PASS, `22/22` Android instrumentation PASS on `arf_api34` Android 14, `lintDebug` 0 errors / 8 intentional version advisories, `app-debug.apk` `32M`, `app-release-unsigned.apk` `11M` w/ `lintVitalRelease` PASS). Release signing deferred to Phase 11 (`T-1101`).
