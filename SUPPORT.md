# Support

Thank you for using **MoneyTask**.

Because MoneyTask is **100% local-only and has zero cloud backend**, neither the maintainer nor anyone else has access to your financial database, App Lock PIN, or `.mtbackup` recovery passphrases.

---

## Where to Get Help

| Need | Where to Go |
|---|---|
| Questions about workflows, budgets, CSV templates, or backups | Open or search **GitHub Discussions** (`Q&A`) |
| Reproducible bugs, UI glitches, or crash reports | Open a **Bug Report** issue using the repository template |
| Feature proposals or UX ideas | Open a **Feature Request** issue or **Discussions (`Ideas`)** |
| Missing/unclear docs | Open a **Documentation Improvement** issue |
| Suspected security vulnerability | **Do NOT open a public issue** — follow [SECURITY.md](SECURITY.md) Private Vulnerability Reporting |

---

## Important Recovery Limitations

- **Forgotten App Lock PIN:** There is no cloud password reset or universal recovery PIN. Do not attempt to clear app storage unless you hold a verified `.mtbackup` file and remember its recovery passphrase.
- **Lost `.mtbackup` Passphrase:** Encrypted `.mtbackup` files use AES-256-GCM derived via `PBKDF2WithHmacSHA256` (`210,000` iterations). A lost passphrase cannot be decrypted or recovered.
- **Keystore & App Upgrades:** Official signed builds (`com.moneytask.app`) preserve data across upgrades only if signed with the same release certificate (`f08fcfdd...`). Uninstalling wipes local app storage unless you first export a `.mtbackup` archive.

---

## Before Reporting a Bug

1. Verify you are on the latest version in **More → About**.
2. Never attach real `.db`, `.mtbackup`, personal bank CSV files, screenshots containing private account balances, or unredacted personal logs to public issues.
3. Include Android OS version, device/emulator model, app version, exact steps to reproduce, and expected vs actual behavior.
