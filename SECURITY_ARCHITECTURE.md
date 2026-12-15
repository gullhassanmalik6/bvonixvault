# Security architecture

This document describes the threat boundary the code actually implements. It is not a claim that the application is immune to attack.

## Cryptography in use

| Purpose | Algorithm | Implementation |
| --- | --- | --- |
| Wrap the database key | AES-256-GCM, 96-bit random nonce, 128-bit tag | Platform JCA, `AES/GCM/NoPadding` |
| Derive the wrapping key | Argon2id, version 1.3 | Bouncy Castle 1.87 lightweight API |
| Database pages (planned) | SQLCipher 4: AES-256-CBC + HMAC-SHA512 | `net.zetetic:sqlcipher-android:4.21.0` |
| Sensitive fields and attachments (planned) | AES-256-GCM under a data key stored inside SQLCipher | `AesGcmCipher` |
| Portable archives (planned) | Argon2id + AES-256-GCM with a separate export passphrase | Not the device Keystore key |

No custom cipher, mode, or password hash is implemented.

Bouncy Castle is maintained by the Legion of the Bouncy Castle. Version 1.87 was published on 11 November 2026. It is used because the JDK and Android do not ship Argon2. The library is large. That size is accepted so the KDF is a maintained implementation and can be tested on the JVM. It is not installed with `Security.addProvider`, so AES continues to use Conscrypt on device and the default JCE provider in unit tests.

SQLCipher is maintained by Zetetic. Version 4.21.0 was published on 1 December 2026. The project uses the community build from Maven Central. Review the SQLCipher license before distribution. The 5.0.0 release candidate is not used.

## Argon2id parameters

Production parameters are `memory = 19456 KiB` (19 MiB), `iterations = 2`, `parallelism = 1`. This is the OWASP Password Storage Cheat Sheet minimum Argon2id profile. The larger 46 MiB profile is more likely to fail on low-RAM phones. The chosen profile is stored in the key file and authenticated as AES-GCM associated data, so it can be raised later without making old vaults unreadable.

The salt is 16 random bytes from `SecureRandom`. The output is 32 bytes.

These parameters do not make a short or reused password safe. The UI requires 12 characters, rejects a single repeated character, and rejects a small local blocklist. A 12-character lowercase passphrase is accepted on purpose. The strength label is an estimate, and the screen says so.

## Key file

Path: `context.noBackupFilesDir/vault-key/vault-key.bin`.

Layout version 1:

```
magic "SVLT"
version = 1
kdf id = 1 (Argon2id)
memory KiB, iterations, parallelism (uint32 each)
salt length + salt
nonce (12 bytes)
ciphertext || tag (32 + 16 bytes)
```

The header through the salt is AES-GCM associated data. Changing the KDF parameters or salt fails authentication. A wrong password and a flipped ciphertext byte produce the same `InvalidCredentialException`, with no provider message attached. A file that is not this format fails before the KDF runs and is reported as damaged.

The file is written to a temporary sibling and renamed into place. A second create does not overwrite an existing key. A failed unlock does not modify the file.

The raw database key and the raw password are cleared in `finally` blocks after use. That reduces how long those arrays hold the secret. The runtime may already have copied them. Compose still holds the password in a `String` while the field is on screen. That limitation is stated in the threat model.

## Session

`VaultSession` keeps one copy of the database key after a successful create or unlock. Lock replaces it with null and wipes the array. Process death drops it. The app does not write the unlocked key to DataStore, SharedPreferences, the database, or source code.

The session key is not the Android Keystore key. Portable backup must use an export passphrase. That export is not built yet.

## Android Keystore

`AndroidKeystoreManager` only reports whether the AndroidKeyStore provider loads and whether the device reports the StrongBox feature (API 28+). It does not generate a key in this slice, so it does not claim a hardware security level for a vault key. The Home screen says the wrapping key is not enrolled.

When biometrics are added:

1. Generate an AES-256 Keystore key with `setUserAuthenticationRequired(true)`.
2. Read `KeyInfo.getSecurityLevel()` on API 31+, or `isInsideSecureHardware()` on older APIs.
3. Wrap the same database key. Store that ciphertext separately from the password wrap.
4. If the Keystore key becomes permanently invalidated, password unlock must still work.

## Database

Room alone does not encrypt. The intended open path is SQLCipher's Room 3 `SQLCipherDriver`, after `System.loadLibrary("sqlcipher")`, with the unwrapped database key as the passphrase. SQLCipher then runs its own KDF on that passphrase. The driver retains key material for the life of the connection. That is a known property of the SQLCipher Room integration and is an accepted residual risk while the database is unlocked.

The database file will live in the app database directory, which backup rules exclude. Migrations must be non-destructive. Version 1 has no migration yet because the database is not opened.

## Platform controls in this build

- `android:allowBackup="false"`.
- `backup_rules.xml` and `data_extraction_rules.xml` exclude root, file, database, sharedpref, and external domains for cloud backup and device transfer.
- No `INTERNET` permission.
- `FLAG_SECURE` on the activity window unless the user turns on "Allow screenshots and app preview".
- No analytics SDK and no crash-reporting SDK, so records are not attached to a vendor report by this app.
- Crypto failures do not include key bytes or the password in exception messages.
- Security classes do not log plaintext, ciphertext, or passwords.

## Clipboard, attachments, and exports

Not implemented. When they are:

- Copy puts one field on the clipboard and schedules a clear.
- Attachments are AES-GCM files under internal storage with random names. Temporary plaintext files are deleted in `finally`.
- Readable export shows a warning, requires confirmation, and writes only to a user-selected URI.
- Encrypted export uses a fresh salt and nonce, stores KDF parameters in the header, authenticates the header, and does not embed the Keystore key.
- Import verifies the tag and the payload schema before a transaction. A failed import must not commit.

## MASVS checklist

Status means what was done in this workspace, not a third-party audit.

| Control | Status |
| --- | --- |
| MASVS-STORAGE: no plaintext password in preferences or the key file | Implemented. Unit test checks the key file does not contain the password or the raw key. |
| MASVS-STORAGE: backup exclusion | Implemented in the manifest and XML rules. Not verified on a device backup. |
| MASVS-STORAGE: encrypted database | Dependency present. Database is not opened, so this is not met yet. |
| MASVS-CRYPTO: AES-GCM with unique nonces and tag checks | Implemented. Unit tests cover round trip, tamper, wrong AAD, wrong key, and 1,000 unique nonces. |
| MASVS-CRYPTO: vetted KDF | Argon2id via Bouncy Castle. Fast-parameter round trip tested. Production parameters are asserted and one production derivation is tested. |
| MASVS-CRYPTO: no custom crypto | Met for this slice. |
| MASVS-AUTH: password required to unwrap the key | Implemented. Wrong password test does not modify the file. |
| MASVS-AUTH: biometric bound to Keystore | Not implemented. |
| MASVS-PLATFORM: no cleartext network, exported component review | No network permission. Only the launcher activity is exported. |
| MASVS-PLATFORM: screenshot and recents | `FLAG_SECURE` default on, with an explicit user switch. Not verified on a device. |
| MASVS-CODE: no secrets in source | Met. No hardcoded key. |
| MASVS-RESILIENCE: rooted device | Not defended beyond the OS. Documented as out of scope. |

Tests listed above are JVM tests. They were not claimed as passing until `gradlew :app:testDebugUnitTest` was run. See the roadmap for the command result from this session. Instrumented UI tests are written and were not run, because no device or emulator was required for the crypto tests and none was confirmed here.
