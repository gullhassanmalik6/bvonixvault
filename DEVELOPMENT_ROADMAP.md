# Development roadmap

This is the implementation sequence for Secure Vault. Status is for the workspace after the first implementation slice.

## Phase 1 — Inspect

Done. The repository was a new Android Studio template:

- One module, `:app`, package `com.example.bvonixvault`.
- AGP 9.3.3, Gradle 9.5.0, compileSdk 37, minSdk 26, targetSdk 37.
- A single `MainActivity` with the XML "Hello World" layout.
- No Compose, Hilt, Room, or crypto code.
- Backup rules were the empty template, and `allowBackup` was true.

The template activity and view dependencies were replaced. The application id and minSdk were kept.

## Phase 2 — Architecture

Done as `PROJECT_ARCHITECTURE.md`, `SECURITY_ARCHITECTURE.md`, `THREAT_MODEL.md`, `DATABASE_SCHEMA.md`, `UI_UX_GUIDELINES.md`, and this file.

## Phase 3 — Design system and shell

Done in code, not yet exercised on a device in this session:

- Material 3 light and dark theme, system theme, and a manual override.
- Buttons, password fields, cards, status lines, loading, empty, and error components.
- Navigation 3 shell with four destinations and a security-details page.
- Onboarding and the master-password screens.

An instrumented Compose test covers the onboarding path. It has not been run here.

## Phase 4 — Security foundation

Done for key wrapping. Not done for the encrypted database connection.

- `AesGcmCipher`, `Argon2idDeriver`, `FileVaultKeyRepository`, `VaultSession`.
- Create, unlock, and lock use cases.
- Keystore availability probe only.
- JVM tests for AES-GCM, Argon2id, the key file, the password policy, and create-vault orchestration.

The database must not be opened for user records until `gradlew :app:testDebugUnitTest` passes and `SQLCipherDriver` is wired from the published class, not from a guessed signature.

## Phase 5 — Vault records

Not started.

- Seed the six default categories inside the first SQLCipher transaction.
- Category rename and delete with confirmation.
- Record editor: text, multiline, password, date, URL, secret, custom fields.
- Mask sensitive fields. Reveal only after a deliberate tap.
- Search titles and non-sensitive values. Do not search ciphertext fields.
- Attachments as AES-GCM files, random names, cleanup in `finally`.
- Pagination or a bounded query before loading every row into memory.

## Phase 6 — Backup and recovery

Not started.

- Local encrypted export through the Storage Access Framework.
- Verification of the written file before showing success.
- Import preview, then one transaction. Failure leaves the current vault.
- Readable JSON, CSV, and text export with a warning and confirmation.
- Optional Drive upload of ciphertext only, behind an explicit user action.
- WorkManager only if a transfer must outlive the screen.

## Phase 7 — Hardening

Not started.

- Biometric Keystore wrap, with the password wrap kept as recovery.
- Auto-lock on timeout and when the app goes to the background.
- Clipboard clear.
- Instrumented tests on an emulator for onboarding, unlock, and a later record flow.
- Device backup test confirming vault files are absent.
- SQLCipher reopen test and a migration test.
- Dependency review and R8 rules for SQLCipher.

## Phase 8 — Release

Not started. R8 is off. The application id is still `com.example`. There is no privacy-policy text beyond the in-app explanation, no Play Data safety form, and no store listing. Those are required before calling a build release-ready. A successful debug compile is not that bar.

## Definition of done, scored now

| Requirement | State |
| --- | --- |
| Create a vault key bound to a master password | Implemented |
| Unlock and lock that key | Implemented |
| Store encrypted personal records | Implemented, in one AES-256-GCM file (see `DATABASE_SCHEMA.md`). Not SQLCipher. |
| Categories and custom fields | Implemented, including custom categories with their own fields |
| Mask sensitive values | Password and secret fields are masked until revealed. Copies are marked sensitive and cleared after 30 seconds while the app runs. |
| Store documents | Implemented. Each file is encrypted separately. Images preview in the app. |
| Offline core | Met. No network permission. |
| Encrypted local backup and restore | Implemented as `.svbackup` files with a passphrase. A backup is read back and checked after it is written. Records and categories only. |
| Readable export with confirmation | Implemented as JSON, CSV or TXT after a confirmation dialog |
| Failed restore preserves data | Implemented. A restore decrypts and checks the whole file first. Nothing is written until the user confirms merge or replace. |
| Auto-lock | Implemented. Choices from immediately to never, default 5 minutes. File pickers do not trigger it. |
| Change master password, Google Drive | Implemented. Drive is opt-in; only encrypted backups go to the app-data folder. |
| Automated tests | Written for crypto, password setup, the data codec, the encrypted stores, backups and readable export. See the test run recorded below. |
| Limitations documented | This set of documents |
| No application server | Met |

## Test run

`gradlew :app:testDebugUnitTest` completed successfully on 3 December 2026.

81 tests, 0 failures, 0 skipped:

- `AesGcmCipherTest` — 7
- `Argon2idDeriverTest` — 4, including one derivation with the production 19 MiB profile
- `FileVaultKeyRepositoryTest` — 5
- `MasterPasswordPolicyTest` — 3
- `CreateVaultUseCaseTest` — 2
- `DefaultCategoriesTest` — 3
- `VaultSnapshotCodecTest` — 6: round trip, photo and video details, version 1 data still opens, left-out documents and backups, garbage, truncation
- `EncryptedStoresTest` — 6: round trip, wrong key, flipped byte, overwrite, renamed document file, path-like names
- `BackupCodecTest` — 7: round trip, wrong passphrase, altered ciphertext, altered header, damaged file, newer version, two backups differ
- `BackupStreamTest` — 7: photos and videos round trip, wrong passphrase, key reuse, cut-short file, changed byte, older format unchanged, older reader refuses version 2
- `ReadableExportTest` — 3, including photos and videos listed by name and details
- `PasswordChecksTest` — 3

`assembleDebug` and `compileDebugAndroidTestKotlin` also succeed. The Compose instrumented tests were compiled but not run, and the screens were not looked at on a device or emulator, because none was connected.
