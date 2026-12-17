# MoneyTask — Third-Party Notices & Dependency Inventory (`THIRD_PARTY_NOTICES.md`)

This file tracks every third-party library and open-source notice planned or integrated into MoneyTask. No source code is copied without verified license compatibility.

---

## 1. Verified Runtime Dependencies (`gradle/libs.versions.toml`)
| Library | Group / Artifact | Version | License | Purpose | Attribution Required in App |
|---|---|---|---|---|---|
| AndroidX Core, Lifecycle, Activity, Biometric, WorkManager, DataStore, Room, Navigation, SQLite | `androidx.*` | Room `2.8.5`, Work `2.11.2`, DataStore `1.2.1`, SQLite `2.7.0`, Nav `2.9.7`, Lifecycle `2.9.4`, Activity `1.11.0`, Core `1.17.0`, Biometric `1.1.0` | Apache License 2.0 | Core Android Jetpack platform stack | Standard Apache-2.0 notice |
| Jetpack Compose & Material 3 | `androidx.compose.*` | BOM `2026.01.00` | Apache License 2.0 | Declarative UI & Material 3 design system | Standard Apache-2.0 notice |
| Kotlin Stdlib, Coroutines & Serialization | `org.jetbrains.kotlin*`, `org.jetbrains.kotlinx*` | Kotlin `2.2.21`, Coroutines `1.10.2`, Serialization JSON `1.8.1` | Apache License 2.0 | Language runtime, reactive `Flow`, & schema/backup JSON | Standard Apache-2.0 notice |
| Core Library Desugaring | `com.android.tools:desugar_jdk_libs` | `2.1.5` | GPL-2.0 w/ Classpath Exception | `java.time` support on Android API 23–25 | Standard classpath exception |
| SQLCipher for Android (Community Edition) | `net.zetetic:sqlcipher-android` | `4.21.0` | BSD-style License (Zetetic LLC) | AES-256 SQLite database encryption (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`) | **Yes** — include Zetetic BSD license notice in More → About → Open-Source Licenses |
| kCSV | `net.codinux.csv:kcsv` | `2.2.0` | MIT License | RFC 4180 streaming CSV parsing & writing (integrated in Phase 8 `CsvEngine`) | Include MIT notice |
| Compose Calendar *(optional for P1 Calendar)* | `com.kizitonwose.calendar:compose` | `2.x` *(not added; custom grid built in Phase 7)* | MIT License | Custom Compose grid rendered directly in `FinancialCalendarScreen` | Not used in binary |

## 2. Candidate Repositories Audited (No Code Copied)
- `nkuppan/expensemanager` (Apache-2.0) — Studied migration testing and notification channel/WorkManager structure only; **no code copied**.
- `vanterx/kaasu` (**No license file**) — Studied manual DI / SAF architecture concepts only; **strictly zero code copied**.
- `TheHassanBukhari/xpense` (MIT, metadata-only repo) — Studied product scope only; **no source available**.
- `Ivy-Apps/ivy-wallet` (GPL-3.0, unmaintained) — Studied UX/domain concepts only; **strictly zero code copied** to avoid GPL-3.0 copyleft contamination.
