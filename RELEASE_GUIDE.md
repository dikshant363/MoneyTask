# MoneyTask — Release Build & Signing Guide (`RELEASE_GUIDE.md`)

## 1. Prerequisites
- **JDK:** OpenJDK 17 (`JAVA_HOME` pointing to JDK 17; tested with OpenJDK `17.0.21.1`)
- **Android SDK:** `compileSdk = 36`, `targetSdk = 36`, `minSdk = 23`, Build-Tools `36.0.0`
- **Offline Build Cache:** All approved dependencies are declared in [gradle/libs.versions.toml](gradle/libs.versions.toml).

## 2. Release Keystore Configuration (Never Commit Keys)
`app/build.gradle.kts` reads signing credentials in this order:
1. Environment variables: `MONEYTASK_KEYSTORE_PATH`, `MONEYTASK_KEYSTORE_PASSWORD`, `MONEYTASK_KEY_ALIAS`, `MONEYTASK_KEY_PASSWORD`
2. Gitignored root `keystore.properties` (see [keystore.properties.example](keystore.properties.example))

### Keystore Backup & Recovery Policy
- Store the production `.jks` keystore and credentials strictly outside the Git repository (`chmod 600` / offline encrypted vault + secondary offline backup).
- **Recovery Limitation:** Android requires identical signing certificates for in-place app updates (`adb install -r` or store updates). Losing the production signing keystore or its passwords breaks in-place upgrades for existing installations (`uninstall` or creating a new `.mtbackup` first would be required unless Play App Signing is enrolled).

## 3. Standard Verification & Build Commands
```bash
# Run full JVM unit & Robolectric suites
./gradlew --no-daemon --offline testDebugUnitTest --rerun-tasks

# Run Android Lint static analysis
./gradlew --no-daemon --offline lintDebug

# Build debug & signed release APKs
./gradlew --no-daemon --offline assembleDebug assembleRelease

# Run Android instrumentation & Room/SQLCipher migration tests (with emulator/device)
./gradlew --no-daemon --offline connectedDebugAndroidTest
```

## 4. Signature & Checksum Verification
```bash
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --verbose --print-certs release/moneytask-v1.0.0-release.apk
shasum -a 256 release/moneytask-v1.0.0-release.apk app/build/outputs/apk/debug/app-debug.apk
```

## 5. Rollback & Data Safety Guidance
- Never downgrade Room `version` across releases. Create periodic `.mtbackup` encrypted backups before testing upgrades on real user data.
- `app/build/outputs/apk/release/app-release.apk` and `release/moneytask-v1.0.0-release.apk` both require signing certificate continuity for upgrades.
