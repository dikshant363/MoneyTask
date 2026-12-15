# MoneyTask — Security & Privacy Specification (`SECURITY.md`)

## 1. Threat Model & Privacy Posture
MoneyTask stores sensitive personal financial records strictly on the owner's Android device (`minSdk = 23`, `targetSdk = 36`).
- **No Network Surface:** `AndroidManifest.xml` MUST NOT declare `android.permission.INTERNET`. Note: `androidx.work:work-runtime` merges `ACCESS_NETWORK_STATE` (read-only connectivity check for WorkManager's internal constraint tracker) into the final manifest; MoneyTask never opens sockets, makes HTTP calls, or requests `INTERNET`.
- **No Data Harvesting:** Zero Firebase, Supabase, analytics, crash reporting, ad SDKs, SMS permissions (`READ_SMS`, `RECEIVE_SMS`), or bank credential fields.
- **Zero Financial Data in Logs:** ProGuard/R8 strips debug logs in release; developer rules prohibit logging amounts, descriptions, account names, database keys, PINs, or passphrases in any build.

---

## 2. Manifest & Backup Hardening
- `android:allowBackup="false"`
- `android:fullBackupContent="@xml/backup_rules"` (explicitly excludes all database, `no_backup`, Keystore metadata, and DataStore files)
- `android:dataExtractionRules="@xml/data_extraction_rules"` (disables both `cloud-backup` and `device-transfer` for API 31+)
- `android:usesCleartextTraffic="false"`
- Minimal permissions only:
  - `POST_NOTIFICATIONS` (API 33+, runtime-requested only from Tasks when the user grants reminders; graceful fallback when denied)
  - `RECEIVE_BOOT_COMPLETED` (used by `TaskBootAndUpdateReceiver` to reconcile `WorkManager` local reminders after `BOOT_COMPLETED` or `MY_PACKAGE_REPLACED`)
  - `USE_BIOMETRIC` (App Lock biometric unlock)
  - Exact-alarm permissions (`SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM`) are **not requested**; Phase 6 uses deferrable local `WorkManager` notifications (`VISIBILITY_PRIVATE` + `"Hide amounts in notifications"` ON by default masking task titles and ₹ amounts in notifications/lock-screen previews).

---

## 3. Local Database Encryption (SQLCipher 4.21.0 + Room 2.8.5)
- **Implementation:** `net.zetetic:sqlcipher-android:4.21.0@aar` integrated with Room `2.8.5` (`androidx.room`) via `SupportOpenHelperFactory` and `androidx.sqlite:sqlite:2.7.0`.
- **Verification Evidence (Phases 4–6):** Verified on Android 14 emulator (`arf_api34`) that SQLCipher v1 → v2 (`MIGRATION_1_2`), v2 → v3 (`MIGRATION_2_3`), and v3 → v4 (`MIGRATION_3_4`) preserve records, encrypted databases persist across DB close/reopen using `DatabaseKeyManager`, `ManifestSecurityTest` passes (`INTERNET`, `READ_SMS`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `SCHEDULE_EXACT_ALARM` absent; `allowBackup="false"`), privacy-masked live notifications post under `VISIBILITY_PRIVATE` without exposing task titles or ₹ amounts, real emulator `adb reboot` (`BOOT_COMPLETED`) and `adb install -r` (`MY_PACKAGE_REPLACED`) wake `TaskBootAndUpdateReceiver` → `TaskReminderWorker` (`SUCCESS`) with zero stale/duplicate reminders, and `adb logcat -d --pid` inspection during Phase 5 & Phase 6 workflows and cold boot showed zero financial amounts, task titles, notes, account names, or keys logged.
- **ABI Support:** Includes `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64` (verified inside `app-debug.apk`).
- **Database Key Protection:**
  - On first launch, `DatabaseKeyManager` generates a 256-bit (32-byte) random key via `SecureRandom`.
  - That raw key is encrypted using an **Android Keystore AES-256-GCM secret key** (`KeyGenParameterSpec`, `PURPOSE_ENCRYPT or PURPOSE_DECRYPT`, `BLOCK_MODE_GCM`, `ENCRYPTION_PADDING_NONE`, alias `moneytask_db_wrapping_key`).
  - The wrapped ciphertext + 12-byte IV are stored in an app-private binary file inside `context.noBackupFilesDir` (`moneytask_db_key.bin`).
  - **Strict Prohibition:** Database keys or passwords MUST NEVER be stored in `DataStore` or `SharedPreferences`.
  - **Key Rotation / Wipe Safety:** Wrapped key bytes are zeroed in memory after `SupportOpenHelperFactory` construction where possible.
- **SQLCipher Logging Disabled:**
  - Java wrapper logging disabled via `Logger.setTarget(NoopTarget())` prior to opening the database.
  - Native SQLCipher logging disabled via `SQLiteDatabaseHook.postKey` executing `PRAGMA cipher_log_level = NONE;`.
- **Separation from Biometric Authentication:**
  - The Android Keystore DB wrapping key does **not** require `setUserAuthenticationRequired(true)` or a `BiometricPrompt.CryptoObject`. Changing enrolled fingerprints/faces or disabling device lock MUST NEVER break database decryption or orphan local records.

---

## 4. App Lock Authentication (Separate from DB Key)
- **Options:** Biometric (`androidx.biometric.BiometricPrompt`) and/or 4–6 digit app PIN.
- **PIN Storage:** Derived via `PBKDF2WithHmacSHA256` with a 16-byte `SecureRandom` salt and `>= 100,000` iterations, compared via constant-time `MessageDigest.isEqual` (never plaintext).
- **Lock Behavior:** Configurable lock timeout (`Immediate`, `30s`, `1m`, `5m`); `FLAG_SECURE` support to mask app-switcher thumbnails.

---

## 5. Encrypted User-Controlled Local Backups
- **Independence from Device Keystore:** Encrypted `.mtbackup` exports derive their encryption key strictly from a **user-supplied recovery passphrase** (never the device Android Keystore), guaranteeing the backup can be restored on a different or reset Android device.
- **Cryptography:**
  - KDF: `PBKDF2WithHmacSHA256` with fresh 16-byte `SecureRandom` salt (`>= 210,000` iterations) → 256-bit AES key.
  - Cipher: `AES/GCM/NoPadding` with fresh 12-byte `SecureRandom` IV and 128-bit GCM authentication tag.
  - Format: Versioned header (`formatVersion`, `schemaVersion`, `kdfIterations`, Base64 `salt`, Base64 `iv`) + authenticated ciphertext of serialized JSON archive + SHA-256 payload digest.
- **Atomic Restore Protocol:**
  1. Validate container header & version, prompt for recovery passphrase, and authenticate/decrypt via AES-GCM (any wrong passphrase or tampering fails before DB mutation).
  2. Validate archive JSON schema, foreign keys, and `Long` paise invariants.
  3. Snapshot current DB to internal recovery file, ask user confirmation with summary counts, replace records atomically, run balance reconciliation, and roll back cleanly on any failure.
