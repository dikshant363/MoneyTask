# MoneyTask

**"Manage your money like you manage your tasks."**

MoneyTask is a strictly local-only, offline-first Android personal finance and financial task management application built with Kotlin, Jetpack Compose, Material 3, and Room.

## Status
**Current Phase:** Phase 10 (Comprehensive Quality Assurance & System Verification) complete (`65/65` unit, `22/22` instrumentation, `0` lint errors, R8 release verified) — awaiting commit approval and Phase 11 authorization.

## Core Guarantees
- **100% Local-Only:** Zero `INTERNET` permission, zero cloud databases, zero analytics, zero telemetry, zero ads.
- **INR / Paise Precision:** All monetary values stored and computed as `Long` paise (`₹1 = 100 paise`) with Indian number formatting (`₹1,25,000`).
- **Task + Ledger Integration:** Manage bills, due dates, partial payments, recurring obligations, budgets, and savings goals in one unified ledger.
- **User-Controlled Portability:** SAF-based CSV import/export and passphrase-encrypted AES-256-GCM local backups.

## Documentation Index
- [REUSE_AUDIT.md](REUSE_AUDIT.md) — Open-source candidate & library audit
- [PRD.md](PRD.md) — Product requirements & MVP/P1/P2 scope
- [ARCHITECTURE.md](ARCHITECTURE.md) — Layered Android architecture & package map
- [DATA_MODEL.md](DATA_MODEL.md) — Room schema, foreign keys, and financial invariants
- [UI_DESIGN.md](UI_DESIGN.md) — Material 3 design system & 5-tab navigation spec
- [SECURITY.md](SECURITY.md) — Privacy, Keystore, SQLCipher, App Lock, and backup cryptography
- [TEST_PLAN.md](TEST_PLAN.md) — Verification matrix
- [DECISIONS.md](DECISIONS.md) — Architecture Decision Records (ADRs)
- [TASKS.md](TASKS.md) — Master task tracker
- [PROJECT_CONFIG.yaml](PROJECT_CONFIG.yaml) — Project & SDK configuration
- [AGENTS.md](AGENTS.md) — Engineering operating rules
- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) — Dependency & license inventory
