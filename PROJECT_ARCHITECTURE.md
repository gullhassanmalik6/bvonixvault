# Project architecture

Secure Vault is a local-first Android application. The user owns the records. This repository does not include an application server, account system, analytics SDK, or advertising SDK.

The current application id is still `com.example.bvonixvault`. That id is acceptable for development and is not a Play Store id. The launcher name is **Secure Vault**.

## What exists today

Implemented and covered by JVM unit tests where noted:

- Jetpack Compose Material 3 shell with Home, My Vault, Backup, and Settings.
- Onboarding that states what is and is not protected.
- Master-password creation and unlock. The password wraps a random 256-bit database key with AES-256-GCM. Argon2id derives the wrapping key. The password is not stored.
- In-memory session that wipes its copy of the database key on Lock.
- Non-secret preferences in DataStore: theme and the screen-capture switch.
- Android backup and device-transfer exclusion for app files.
- `FLAG_SECURE` by default, with a real settings switch.
- Records, categories (including custom ones), notes and documents, kept by `VaultRepository` in an AES-256-GCM encrypted file store (`data.vault`). See `DATABASE_SCHEMA.md`.
- Encrypted `.svbackup` files with read-back verification, a six-step restore with merge or replace, and readable JSON, CSV or TXT export behind a confirmation.
- Auto-lock after a chosen time away, sensitive clipboard copies that clear after 30 seconds, and a typed-confirmation "clear all vault data".
- A Room 3 schema and the SQLCipher dependency stay in the project but are unused. The store above replaced that plan.

Not implemented:

- Biometric unlock, changing the master password, and a recovery key.
- Including documents in backups.
- Google Drive. No Drive dependency is present, and the manifest has no `INTERNET` permission.

## Module layout

There is one Gradle module, `:app`. Packages keep the boundaries the product needs without a multi-module build:

| Package | Role |
| --- | --- |
| `ui` | Compose screens, ViewModels, Material 3 theme |
| `navigation` | Navigation 3 back stacks |
| `domain` | Password policy, use cases, repository contracts, session |
| `data` | File key repository and DataStore preferences |
| `core.security` | AES-GCM, Argon2id, Android Keystore probe |
| `core.database` | Room entities and DAOs |
| `di` | Hilt modules |

ViewModels call use cases and repositories. They do not construct `Cipher`, open files, or touch Room.

## Why one module

Hilt, Room, and SQLCipher are all Android-bound. Splitting them into Gradle modules before the database is open would add build wiring without a security boundary. The domain package still has no Android imports except through types that are pure Kotlin. `VaultSession`, the password policy, and the use cases can be unit-tested on the JVM.

## Navigation

Navigation 3 (`1.2.2`) holds one back stack per primary destination: Home, My Vault, Backup, and Settings. Nested screens, starting with Security limitations, are pushed on the current stack. The start destination is Home, and Back from another tab returns to Home before leaving the app.

`rememberViewModelStoreNavEntryDecorator` from `lifecycle-viewmodel-navigation3` 2.11.1 scopes ViewModels to entries. Hilt creates those ViewModels through `androidx.hilt:hilt-lifecycle-viewmodel-compose`.

## Data ownership

| Data | Where it lives | Secret |
| --- | --- | --- |
| Master password | Not stored. Used to derive a key, then the char array is cleared. | Yes |
| Database key | Random 32 bytes, wrapped in `noBackupFilesDir/vault-key/vault-key.bin` | Yes, at rest only as ciphertext |
| Unlocked database key | `VaultSession`, process memory only | Yes |
| Theme, screen capture | DataStore `vault_preferences` | No |
| Records | Room database, not opened yet | Will be inside SQLCipher |
| Android Auto Backup | Excluded | Must not receive vault files |

The wrapped key file is not encrypted to the Android Keystore. That is deliberate. A Keystore-only wrap cannot move to a new phone. Biometric unlock, when added, will wrap a second copy of the same database key with a Keystore key that requires biometric authentication. The password-wrapped copy remains the recovery path.

## Database encryption choice

Room 3 does not encrypt data. SQLCipher for Android 4.21.0 will be the encryption boundary for the database file. SQLCipher 4 encrypts pages with AES-256-CBC and authenticates them with HMAC-SHA512. That is authenticated encryption. It is not AES-GCM.

SQLCipher 5.0.0-rc does use AES-256-GCM, and it is a pre-release. This project stays on the 4.21.0 stable line.

Sensitive field values (passwords, recovery codes) will get a second AES-256-GCM layer when record persistence is connected. Titles and non-sensitive fields stay queryable inside the already-encrypted database so search and indexes work. They are still ciphertext on disk. Users should not put secrets in titles. That tradeoff is documented in `DATABASE_SCHEMA.md` and `SECURITY_ARCHITECTURE.md`.

## Runtime and versions

Versions were taken from the published Android, Kotlin, Dagger, SQLCipher, and Maven metadata current for this workspace, not invented:

- AGP 9.3.3 with built-in Kotlin. The Kotlin Android plugin is not applied. compileSdk is 37.1 because Compose BOM 2026.11.01 requires it. targetSdk stays 37.
- Kotlin 2.3.20, matching the Compose compiler plugin and the stdlib Room 3.0.3 declares.
- KSP 2.3.15. Dagger's stable KSP support requires KSP 2.3.9 or newer.
- Hilt 2.61 and AndroidX Hilt 1.4.0.
- Compose BOM `2026.11.01`.
- Room `androidx.room3:room3-runtime:3.0.3`.
- SQLCipher `net.zetetic:sqlcipher-android:4.21.0`, which depends on `androidx.sqlite:sqlite:2.7.0`. The app requests sqlite `2.7.1` because Room 3.0.3 does. Gradle resolves the higher patch.
- Navigation 3 `1.2.2`.
- DataStore preferences `1.3.0`.
- Coroutines `1.11.0`.
- Bouncy Castle `bcprov-jdk18on` 1.87, used only as the Argon2id implementation through the lightweight API. It is not registered as a JCA provider.
- MockK 1.14.13 for unit tests.

minSdk is 26 (Android 8.0). Keystore AES-GCM and the biometric library's API range are available, SQLCipher supports API 23 and up, and WorkManager 2.12 requires API 24. StrongBox is detected at runtime and is never assumed. compileSdk and targetSdk are 37, which this AGP version supports.

Coil, WorkManager, and the Google Drive client are not dependencies yet. They will be added only when attachment previews, a real background job, or an explicit Drive backup need them.

## Background work

Nothing currently requires WorkManager. Password derivation runs on `Dispatchers.Default` from a ViewModel. A later backup that must survive process death can use WorkManager. It should not be a permanent foreground service.

## Release build

The release build type still has R8 optimization disabled, matching the template. Turning R8 on is a release-prep task, not part of this slice. SQLCipher needs keep rules before that switch.
