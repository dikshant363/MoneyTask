# MoneyTask Roadmap

This roadmap cleanly separates **what is already built and verified in `v1.0.0`** from **planned maintenance, quality improvements, and future community enhancements**.

Every future item must preserve MoneyTask's core invariants: zero network permissions, integer `Long` paise arithmetic, SQLCipher + Keystore isolation, and strict task-vs-payment separation.

---

## Released — `v1.0.0` (Build `1`)

Already implemented and verified in the codebase:
- **Core Financial Ledger:** Multi-account management (cash, bank, savings, credit, wallet), custom & seeded Indian categories, income/expense entry with fast numeric keypad, atomic transfers, editing, and soft-voiding with audit history.
- **Tasks & Bill Reminders:** Pending/completed/cancelled tasks separated from `UNPAID`/`PARTIALLY_PAID`/`PAID`/`NOT_APPLICABLE` payment states, partial `TaskPayment` ledger allocations, idempotent recurring rules (daily, weekly, monthly, yearly), and privacy-masked local `WorkManager` notifications reconciled across reboot and app updates.
- **Planning & Reporting:** Category budgets with `NONE` / `CARRY_UNUSED` / `CARRY_ALL` rollover, savings goals with non-double-counting account allocations, financial calendar, and ledger-derived insights/cash-flow metrics.
- **Data Portability:** Streaming UTF-8 CSV export (`moneytask-csv-v1`), configurable bank statement column-mapping import with duplicate review, and device-independent AES-256-GCM `.mtbackup` encrypted backup & validated two-stage restore.
- **Security & App Lock:** Salted `PBKDF2WithHmacSHA256` 6–8 digit PIN (`210,000` iterations), brute-force cooldown, `BIOMETRIC_STRONG` unlock with PIN fallback, `FLAG_SECURE`, adaptive vector icon, and Light/Dark SplashScreen.

---

## Near-Term Quality & Maintenance (`v1.0.x` / `good first issue` Candidates)

Verified gaps and improvement opportunities surfaced during Phase 11 auditing:

1. **Physical Handset Biometric & OEM Verification**
   - Verify end-to-end hardware `BiometricPrompt` UX (fingerprint/face cancel, lockout, enrollment transitions) on physical Android devices across API 23–36 (`v1.0.0` automated tests covered emulator `NONE_ENROLLED` + mocked `BiometricAuthenticator`).
2. **Localization (`i18n`) Support**
   - Add regional Indian & international string translations alongside existing `app/src/main/res/values/strings.xml`. *(Great `good first issue` once hardcoded UI strings are audited.)*
3. **Expanded UI & Preferences Unit Test Coverage**
   - Add dedicated tests for `AboutScreen`, `MorePreferencesViewModel`, Dark Theme rendering, TalkBack semantics, and font-scaling layouts.
4. **Signing & Dependency Maintenance (`T-305`)**
   - Evaluate enabling APK Signature Scheme v3 (`enableV3Signing = true`) and validate minor dependency updates currently pinned for release stability.

---

## Longer-Term P2 Exploration (Unscheduled — Feedback Welcome)

- Custom recurring interval step support (e.g., every *N* weeks or *N* months) with Room migration tests
- Curated offline Indian bank CSV preset templates (user-selectable column presets)
- Local multi-month comparison charts and exportable summary statements (offline PDF/CSV)
- Tablet / foldable multi-pane adaptive layouts

> Ideas may be proposed and discussed in **GitHub Discussions** (`Ideas`) without introducing cloud sync, accounts, telemetry, or network access.
