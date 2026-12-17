# MoneyTask — Phase 11 Release Security Audit (`PHASE_11_SECURITY_AUDIT.md`)

**Date:** 2026-12-17  
**Application ID:** `com.moneytask.app` (`minSdk = 23`, `targetSdk = 36`, `compileSdk = 36`)  
**Audited Source:** [AndroidManifest.xml](app/src/main/AndroidManifest.xml), [proguard-rules.pro](app/proguard-rules.pro), `core/security/*`, `core/notifications/*`, `core/portability/*`, `feature/security/*`

---

## 1. Encryption & Key Lifecycle Review

| Control | Implementation Audited | Verification & Findings |
|---|---|---|
| **SQLCipher Database Encryption** | `net.zetetic:sqlcipher-android:4.21.0@aar` + Room `2.8.5` (`SupportOpenHelperFactory`), Java `Logger.setTarget(NoopTarget())`, native `PRAGMA cipher_log_level = NONE;` | **PASS** — Opening DB with wrong 32-byte passphrase fails cleanly (`DatabaseMigrationTest.wrongSqlCipherPassphraseCannotOpenEncryptedDatabase`); schema migrations `1->2`, `2->3`, `3->4`, and `1->4` preserve encryption and data. |
| **Database Key Management (`DatabaseKeyManager`)** | 32-byte `SecureRandom` DB key wrapped via Android Keystore `AES/GCM/NoPadding` (`256-bit`, `setUserAuthenticationRequired(false)`), persisted in `noBackupFilesDir/moneytask_db_key.bin` under companion `processLock` + unique `File.createTempFile` + `fd.sync()` + POSIX `renameTo` | **PASS** — Zero DB passphrases in `DataStore` or `SharedPreferences`. Biometric enrollment changes cannot orphan DB access. 8-coroutine concurrency race test passes (`DatabaseMigrationTest`). |
| **Backup Cryptography (`BackupCrypto`)** | Container v2 (`MTBK` magic, 50 MiB cap), unencrypted header authenticated via GCM AAD, `PBKDF2WithHmacSHA256` (`210,000` iterations, min `100,000`, 16-byte `SecureRandom` salt), `AES/GCM/NoPadding` (12-byte random IV, 128-bit tag), inner SHA-256 canonical JSON check (`BackupSerializer`) | **PASS** — Keystore-independent portable recovery passphrase. Verified tampering on header/AAD/salt/IV/tag and wrong passphrases fail immediately before touching live DB. |
| **App Lock Credentials (`PinHasher`, `AppLockStore`, `AppLockManager`)** | 6–8 digit numeric PIN hashed with `PBKDF2WithHmacSHA256` (`210,000` iterations, fresh 16-byte salt), constant-time `MessageDigest.isEqual`, zeroed `CharArray`/`ByteArray` buffers, persisted cooldown (`30s..300s`), monotonic `AtomicLong` biometric challenge ID (`BIOMETRIC_STRONG` + PIN fallback), `AppLockGate` unmounts protected shell while locked + optional `FLAG_SECURE` | **PASS** — Strictly separate from SQLCipher DB key (`DatabaseMigrationTest`, `AppLockDatabaseSeparationAndPersistenceTest`). Verified `Window ... SECURE` and `screencap` blocking on Android 14 emulator. |

---

## 2. Manifest, Components, IPC & Transport Review

| Control | Audited Result | Status |
|---|---|---|
| **Network Permissions & Cleartext** | `INTERNET` absent; `android:usesCleartextTraffic="false"`; zero HTTP/socket clients in `releaseRuntimeClasspath`; `ACCESS_NETWORK_STATE` merged read-only by `androidx.work` constraint tracker | **PASS** |
| **Backup & Device Transfer Exclusion** | `android:allowBackup="false"`, `fullBackupContent="@xml/backup_rules"` (excludes all domains), `dataExtractionRules="@xml/data_extraction_rules"` (excludes cloud-backup & device-transfer on API 31+) | **PASS** |
| **Exported Components & Intent Filters** | Only `MainActivity` (`LAUNCHER` / `MAIN`, `exported="true"`) and `TaskBootAndUpdateReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED` system-protected broadcasts, `exported="true"`, strictly checks exact action string before re-enqueuing WorkManager) | **PASS** |
| **PendingIntent Security** | Single usage in `TaskNotificationDisplayer`: explicit `Intent(context, MainActivity::class.java)` with `PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE` (immutable explicit intent) | **PASS** |
| **FileProvider & Storage** | No `FileProvider` declared; zero `READ_EXTERNAL_STORAGE`/`WRITE_EXTERNAL_STORAGE`/`MANAGE_EXTERNAL_STORAGE`; all CSV/`.mtbackup` I/O uses Android Storage Access Framework (`OpenDocument`/`CreateDocument`) | **PASS** |
| **Release Debuggability & Log Redaction** | `android:debuggable` absent in release manifest; zero `Log.*` statements in `app/src/main/`; `proguard-rules.pro` strips `Log` `v/i/w/d/e/wtf`; live emulator `logcat` free of PINs, keys, passphrases, and financial data | **PASS** |
| **Signing Secrets Hygiene** | `.gitignore` excludes `*.jks`, `*.keystore`, `*.p12`, `*.pepk`, `key.properties`, `keystore.properties`, `local.properties`, `*.db*`, `*.mtbackup`, `*.bin`; no credentials in committed code | **PASS** |

---

## 3. Honest Limitations & Non-Claims
- **Code Obfuscation ≠ Security Boundary:** R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) shrinks binary size and strips debug logs; it does not provide encryption or protect against rooted OS memory inspection.
- **Device Threat Boundary:** SQLCipher + Android Keystore + local App Lock protect data at rest and casual physical access on non-compromised Android devices; they cannot defeat a rooted/compromised kernel, unlocked bootloader without hardware-backed Keystore/FBE, or unrestricted privileged device access.
- **Physical Biometric Hardware:** Real device fingerprint/face hardware authentication requires physical or enrolled biometric hardware validation (mocked outcomes verified UI/state fallback on `arf_api34`, which has `NONE_ENROLLED`).
