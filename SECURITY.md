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
- **Verification Evidence (Phases 4–11):** Verified on Android 14 emulator (`arf_api34`) that SQLCipher v1 → v2 (`MIGRATION_1_2`), v2 → v3 (`MIGRATION_2_3`), v3 → v4 (`MIGRATION_3_4`), and continuous `1 -> 4` `MigrationTestHelper` preserve records and enforce FKs, wrong SQLCipher passphrases fail cleanly while Keystore-wrapped `DatabaseKeyManager` keys open intact data, 8-coroutine concurrent `DatabaseKeyManager` initialization produces an identical 32-byte key with zero file corruption, `ManifestSecurityTest` passes (`INTERNET`, `READ_SMS`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM`, location absent; `USE_BIOMETRIC` present; `allowBackup="false"`), signed R8 release APK (`release/moneytask-v1.0.0-release.apk`, `11,721,131` bytes, RSA 4096-bit v1+v2 `apksigner` verified) builds with zero debuggable flag and `NO_PROHIBITED_DEPS`, privacy-masked live notifications post under `VISIBILITY_PRIVATE`, real emulator `adb reboot` (`BOOT_COMPLETED`) and `adb install -r` (`MY_PACKAGE_REPLACED`) wake `TaskBootAndUpdateReceiver` → `TaskReminderWorker` (`SUCCESS`), `MainActivity` enforces `FLAG_SECURE` (`Window ... SECURE` + `ActivityScenario`), and source/runtime `logcat` audits on signed release `com.moneytask.app` show zero sensitive values logged. See [PHASE_11_SECURITY_AUDIT.md](PHASE_11_SECURITY_AUDIT.md).

---

## 6. Release Signing & Key Recovery
- **Signing Configuration:** `app/build.gradle.kts` reads signing credentials from `MONEYTASK_KEYSTORE_PATH` / `MONEYTASK_KEYSTORE_PASSWORD` / `MONEYTASK_KEY_ALIAS` / `MONEYTASK_KEY_PASSWORD` environment variables first, falling back to gitignored root `keystore.properties` (never committed).
- **Key Storage & Backup:** Production RSA 4096-bit PKCS12 keystore resides strictly outside the workspace (`0600` permissions). Owners must keep encrypted offline backups of the `.jks` keystore and credentials in a password manager / offline media — losing the release keystore prevents shipping seamless `adb install -r` or store upgrades under `com.moneytask.app`.
- **Release Security Audit:** Complete manifest, crypto, IPC, `PendingIntent`, and log-redaction audit published in [PHASE_11_SECURITY_AUDIT.md](PHASE_11_SECURITY_AUDIT.md).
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
- **Strict Layer Separation:** Application Lock (`AppLockManager`) protects interactive UI/navigation access and **never** replaces SQLCipher DB encryption (`DatabaseKeyManager`), **never** uses the app PIN as the database encryption key, and **never** allows disabling App Lock or changing the PIN to alter or re-encrypt `moneytask_ledger.db` / `.mtbackup`.
- **PIN Policy & Hashing (`PinHasher`):** Enforces a **6–8 digit** numeric PIN (rejecting shorter 4-digit PINs). Derived via `PBKDF2WithHmacSHA256` with a fresh 16-byte `SecureRandom` salt and **`210,000` iterations**, compared via constant-time `MessageDigest.isEqual` over zeroed `CharArray`/`ByteArray` buffers. Only salted hash, salt, and iteration count are stored in `DataStoreAppLockRepository` (`moneytask_applock_prefs`), and hash/salt are wiped immediately on `disableAppLock()`.
- **Biometric Authentication (`AndroidBiometricAuthenticator`):** Uses `androidx.biometric:biometric:1.1.0` (`BiometricManager.Authenticators.BIOMETRIC_STRONG`) with an explicit `"Use PIN"` negative button. Checks hardware/enrollment state (`AVAILABLE`, `NONE_ENROLLED`, `NO_HARDWARE`, `UNAVAILABLE`). Cancellation, hardware lockout, and unavailability fall back strictly to PIN without ever exposing PIN material or bypassing authentication. Each prompt binds a monotonic `AtomicLong` challenge ID to reject stale callbacks.
- **Brute-Force Throttling:** Persisted failure counter across restarts with exponential cooldown (`5` failures → `30s`, `6` → `60s`, `7` → `120s`, `8+` → `300s`).
- **Centralized Gate & Lifecycle Enforcement (`MainActivity`, `AppLockGate`):** `MainActivity` extends `FragmentActivity`, tracks `Process`/`DefaultLifecycleObserver` (`onStart`/`onStop`, ignoring `isChangingConfigurations` rotations), locks on cold launch and after configured timeout (`IMMEDIATE`, `30s`, `1m`, `5m`, plus backward clock jumps), and wraps `MoneyTaskAppShell` inside `AppLockGate`. When locked, `MoneyTaskAppShell` is unmounted from composition (zero sensitive data in composition/UI tree/saved state).
- **Screen & Recent-Apps Privacy:** Applies `WindowManager.LayoutParams.FLAG_SECURE` when enabled (defaulting ON when enabling App Lock, independently toggleable in `More → Security & app lock`), verified on Android 14 emulator (`Window ... SECURE` + `screencap` returning 0 bytes).
- **Honest Threat-Model Boundaries:** Local App Lock + `FLAG_SECURE` protect against casual shoulder surfing, recent-apps previews, unattended unlocked phones, and repeated PIN guessing. They **cannot** defeat a rooted/compromised OS, physical bootloader unlock without file-based encryption, or unrestricted physical access by a privileged attacker (disclosed transparently in UI).

---

## 5. Encrypted User-Controlled Local Backups
- **Independence from Device Keystore:** Encrypted `.mtbackup` exports derive their encryption key strictly from a **user-supplied recovery passphrase** (never the device Android Keystore), guaranteeing portability across different or reset Android devices. Passphrase fields use transient non-saveable Compose memory (`remember` only), are converted to `CharArray`s cleared right after crypto calls, and are never persisted or logged.
- **Container v2 Specification & Cryptography (`BackupCrypto`):**
  - Magic signature: `0x4D54424B` (`"MTBK"`), format version `2` (legacy v1 still decryptable; unknown/future versions rejected), max container size guard `50 MiB`.
  - Unencrypted AAD-authenticated JSON header: `formatVersion`, `createdAtEpochMillis`, `appVersionName`, `appVersionCode`, `schemaVersion`, `cipherAlgorithm = "AES-256-GCM"`, `kdfAlgorithm = "PBKDF2-HMAC-SHA256"`, `kdfIterations` (inspected safely before requesting passphrase).
  - KDF: `PBKDF2WithHmacSHA256` with fresh 16-byte `SecureRandom` salt (`210,000` default iterations, min `100,000`; backup creation enforces `>= 8` char confirmed passphrase) → 256-bit AES key.
  - Cipher: `AES/GCM/NoPadding` with fresh 12-byte `SecureRandom` IV, 128-bit GCM authentication tag, and entire header prefix (`magic + version + metaJson + salt + iv`) bound as GCM Additional Authenticated Data (`cipher.updateAAD`) so any metadata/salt/IV/tag tampering fails decryption immediately.
  - Payload integrity: canonical UTF-8 JSON (`BackupSerializer`) across all 11 Room tables + `ReminderPreferences` protected by an inner `dataSha256` constant-time digest check.
  - Round-trip verification: `createEncryptedBackup` decrypts and decodes the generated container in memory before streaming via SAF `ACTION_CREATE_DOCUMENT`.
- **Two-Stage Validated Restore Protocol (`RoomPortabilityRepository`):**
  1. Validate signature, size cap, format version, and header metadata (`inspectEncryptedBackupHeader`).
  2. Prompt for recovery passphrase, verify AES-GCM + AAD tag, verify `dataSha256`, enforce schema compatibility (`<= v4`), and load into an **isolated SQLCipher temporary Room staging DB** (`PRAGMA foreign_key_check` + `FinancialIntegrityValidator` ledger/transfer/task/goal reconciliation) before asking user confirmation.
  3. On explicit destructive confirmation dialog, encrypt an internal recovery point inside `noBackupFilesDir`, replace all 11 tables in FK-safe order inside `database.withTransaction`, re-verify post-restore snapshot reconciliation, update `ReminderPreferencesStore`, trigger `ReminderScheduler` reconciliation, and shred/delete staging & recovery files cleanly in `finally` (preserving existing data 100% if any error or simulated disk-space abort occurs).

---

## 7. Responsible Vulnerability Disclosure & Supported Versions

### Supported Versions
| Version | Status | Notes |
|---|---|---|
| `1.0.x` | Supported | Active local-only production branch (`main`) |
| `< 1.0.0` | Unsupported | Pre-release development baselines |

### Reporting a Vulnerability
- **Do NOT open a public GitHub Issue** for suspected security vulnerabilities (including flaws in PIN hashing/throttling, `BackupCrypto` AES-GCM/KDF handling, Keystore wrapping, Room/SQLCipher initialization, manifest export/permission exposure, or ZIP/CSV parsing).
- Report issues privately through **GitHub Private Vulnerability Reporting** (`Security` → `Advisories` → `Report a vulnerability` on `dikshant363/MoneyTask`).
- Include affected version, component/file path, reproduction steps, and potential impact. Do **not** attach personal `.mtbackup` archives or real financial databases.
- **Explicit Threat-Model Non-Goals:** Attacks requiring root/unlocked bootloader privileges, compromised Android OS/kernel access, physical memory dumping while unlocked, or forgotten offline passphrases/PINs cannot be prevented by local application-level controls.
