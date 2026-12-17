## Summary
<!-- Concisely describe the problem solved and changes made. -->

## Related Issue / Discussion
<!-- Closes #<issue_number> -->

## Architecture & Financial Safety Checklist
- [ ] Zero network dependencies added (`INTERNET` permission remains absent from `AndroidManifest.xml`).
- [ ] All monetary amounts use integer `Long` paise (no `Float` or `Double` arithmetic).
- [ ] Derived account balances, atomic transfers, and task-vs-payment separation remain intact.
- [ ] Zero financial amounts, descriptions, PINs, hashes, keys, or passphrases added to `Log.*`.
- [ ] Any Room entity/schema change increments schema version, exports schema JSON, and includes a `MigrationTestHelper` test.
- [ ] No keystores (`.jks`), `keystore.properties`, APKs, or `.db`/`.mtbackup` files staged.

## Verification Run Locally
```text
./gradlew --no-daemon compileDebugKotlin   # PASS / NOT RUN
./gradlew --no-daemon testDebugUnitTest    # PASS / NOT RUN
./gradlew --no-daemon lintDebug            # PASS / NOT RUN
./gradlew --no-daemon assembleDebug        # PASS / NOT RUN
```
- Connected Android instrumentation tests (if UI, Room, or crypto touched): `PASS / NOT RUN`
