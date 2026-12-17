# MoneyTask — Third-Party Notices & Dependency Inventory (`THIRD_PARTY_NOTICES.md`)

This file tracks every third-party library and open-source notice planned or integrated into MoneyTask. MoneyTask itself is licensed under the **Apache License, Version 2.0** ([LICENSE](LICENSE); `Copyright 2026 Dikshant Aggarwal`). All runtime and test dependencies below have been verified compatible with Apache License 2.0. No source code is copied without verified license compatibility.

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

## 1.1 Verified Test-Only Dependencies (`testImplementation` / `androidTestImplementation` — Not Packaged in Release APK)
| Library | Group / Artifact | Version | License | Purpose | Packaged in APK |
|---|---|---|---|---|---|
| JUnit 4 | `junit:junit` | `4.13.2` | Eclipse Public License 1.0 (EPL-1.0) | JVM & Android unit test runner | No |
| Robolectric | `org.robolectric:robolectric` | `4.16` | MIT License | JVM Android lifecycle & DataStore testing | No |
| AndroidX Test & Espresso | `androidx.test.*`, `androidx.test.espresso:espresso-core`, `ui-test-junit4` | Core `1.7.0`, Ext JUnit `1.3.0`, Espresso `3.7.0` | Apache License 2.0 | Instrumentation & Compose UI tests | No |
| Room & WorkManager Testing / Coroutines Test | `androidx.room:room-testing`, `androidx.work:work-testing`, `org.jetbrains.kotlinx:kotlinx-coroutines-test` | Room `2.8.5`, Work `2.11.2`, Coroutines `1.10.2` | Apache License 2.0 | Migration testing, worker verification & coroutine test dispatchers | No |

## 1.2 Apache License 2.0 Compatibility Verification
- **Apache-2.0 (`androidx.*`, Jetpack Compose, Kotlin, kotlinx, AndroidX Test):** Identical license family.
- **Zetetic BSD-style (`net.zetetic:sqlcipher-android:4.21.0`):** Permissive BSD-style license; compatible with Apache-2.0 distribution when copyright, conditions, and disclaimer are preserved (fulfilled in `NOTICE`, `THIRD_PARTY_NOTICES.md`, and `AboutScreen.kt`).
- **MIT (`net.codinux.csv:kcsv:2.2.0`, `Robolectric`):** Permissive license; compatible with Apache-2.0 with attribution preserved.
- **GPL-2.0 with Classpath Exception (`com.android.tools:desugar_jdk_libs:2.1.5`):** Standard Classpath Exception allows linking/combining into Apache-2.0 Android binaries without copyleft propagation.
- **EPL-1.0 (`junit:junit:4.13.2`):** Used strictly in unshipped unit test scopes (`testImplementation` / `androidTestImplementation`).

## 2. Candidate Repositories Audited (No Code Copied)
- `nkuppan/expensemanager` (Apache-2.0) — Studied migration testing and notification channel/WorkManager structure only; **no code copied**.
- `vanterx/kaasu` (**No license file**) — Studied manual DI / SAF architecture concepts only; **strictly zero code copied**.
- `TheHassanBukhari/xpense` (MIT, metadata-only repo) — Studied product scope only; **no source available**.
- `Ivy-Apps/ivy-wallet` (GPL-3.0, unmaintained) — Studied UX/domain concepts only; **strictly zero code copied** to avoid GPL-3.0 copyleft contamination.
