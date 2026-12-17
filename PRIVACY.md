# MoneyTask — Privacy Commitment (`PRIVACY.md`)

**Effective Version:** `v1.0.0` (Build `1`)

1. **Zero Network Access:** MoneyTask declares **zero `android.permission.INTERNET`** in its Android manifest, contains zero HTTP/socket clients, zero cloud APIs, zero analytics, zero crash reporting SDKs, and zero advertisements. All data stays strictly on your Android device.
2. **Zero Sensitive Device Permissions:** MoneyTask never requests `READ_SMS`, `RECEIVE_SMS`, `READ_CONTACTS`, location permissions, exact-alarm permissions (`SCHEDULE_EXACT_ALARM`/`USE_EXACT_ALARM`), or broad external storage permissions (`READ_EXTERNAL_STORAGE`/`MANAGE_EXTERNAL_STORAGE`). File exports and imports use the user-initiated Android Storage Access Framework (SAF).
3. **Encrypted Local Storage:** Your financial database (`moneytask_ledger.db`) is encrypted with SQLCipher AES-256 using an app-generated random 256-bit key wrapped by Android Keystore in `noBackupFilesDir`.
4. **Cloud Auto-Backup Disabled:** `android:allowBackup="false"`, `backup_rules.xml`, and `data_extraction_rules.xml` disable Android Auto Backup and device-transfer backups of database files, key files, and DataStore preferences.
5. **User-Controlled Recovery Exports:** CSV exports and `.mtbackup` encrypted archives are created only when explicitly triggered by you, saved to the location you choose via SAF. `.mtbackup` files use AES-256-GCM encrypted with your own recovery passphrase (never stored or transmitted).
6. **Zero Sensitive Logging:** Financial amounts, account names, descriptions, passphrases, and PINs are never logged (`Log.*` is absent in application source and stripped by R8 in release builds). Lock-screen notification privacy masking defaults ON.
