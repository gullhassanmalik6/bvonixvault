# Threat model

Secure Vault is designed for a person protecting records on their own Android phone against another person who picks up an unlocked-at-rest device, a lost backup file, or a copy of the app's stored files. It is not designed to resist a compromised operating system.

## Assets

1. The master password.
2. The random database key.
3. Future vault records and attachments.
4. Future export files.
5. The fact that a vault exists on the device. This is not hidden. The app icon and the key file reveal it.

## Actors

| Actor | Assumed capability | In scope |
| --- | --- | --- |
| Opportunistic finder of a locked phone | Can open the app UI, cannot guess a strong password | Yes |
| Thief with a copy of app files from an unlocked disk image | Can read the key file and, later, the database file | Yes, for data at rest |
| Another app without root | Sandbox isolation | Yes, by the platform |
| Holder of an Android backup or a transferred device image | Should not receive vault files | Yes, by backup exclusion |
| Person who receives a readable export | Has the plaintext the user chose to export | Yes, once export exists |
| Person who receives an encrypted export without the passphrase | Has ciphertext | Yes, once export exists |
| Malware running as the user, or a rooted device | Can read process memory and hook APIs | No reliable defense |
| Compromised OS or bootloader | Can read Keystore use and memory | Out of scope |
| Physical attacker with chip equipment | Can attack hardware | Out of scope |

## What this build resists

- A copy of `vault-key.bin` without the master password. The file holds AES-GCM ciphertext. The password is not in the file. Unit tests check that.
- A flipped bit in that ciphertext. Authentication fails and the file is left as it was.
- A second setup overwriting an existing key. Create refuses.
- Android Auto Backup and device-to-device transfer of app storage, as declared in the manifest. This has not been proven by taking a backup on hardware in this session.
- Screenshots and the recents thumbnail while the screen-capture switch is off.
- Silent upload. There is no network permission and no network client.

## What this build does not resist

- The user choosing a password that an attacker can guess. Argon2id slows guessing. It does not make `correct horse` safe, and that example is shorter than the 12-character minimum anyway. A 12-character password from a small dictionary can still be guessed offline by someone who copied the key file.
- Anything that can read the process after unlock. The database key is in memory on purpose so later database access does not ask for the password on every query.
- A user who reveals the password with Show password, or who leaves it on screen. The field is masked until they choose to reveal it.
- Compose and the JVM retaining `String` copies of the password until garbage collection. The code clears its `CharArray` copies. It cannot clear every `String`.
- A compromised Android build, accessibility malware the user enabled, or a debugger attached to a debuggable build.
- Forensic recovery of wiped arrays. Wiping is best-effort.
- An attacker who watches the user enter the password.

## Database and backup, once connected

The vault's storage boundary is `vault.svdb` plus the files under `vault-data/documents/`. Both are AES-256-GCM ciphertext. Extracting them without the master password yields data that is only protected by that password's strength and the Argon2id cost. Titles, field values, document names and sizes are all inside the encrypted payload, but file sizes and modification times are visible to anyone with file access. The data is not bound to the Android Keystore, so malware running as the app, or a compromised operating system, can read it while the vault is unlocked.

Planned portable backups are encrypted with an export passphrase, not with the Android Keystore key. A backup that only the original phone can decrypt fails the recovery requirement. Google Drive, if added, will be opt-in and will receive that ciphertext only. A compromised Google account should not reveal records without the export passphrase. A user who picks a weak export passphrase is outside the cryptographic guarantee.

A failed restore must roll back. That rule is not testable until import exists.

## Honest product language

The interface does not say the vault is 100 percent secure. The home screen reports the AES-GCM self-test, whether a key file exists, whether the Keystore provider loads, and whether the device reports StrongBox. It also says record counts are unavailable because the database is not open. Those sentences are the security indicator. A green badge is intentionally absent.


## Lock other apps

The list of locked package names is stored unencrypted in app preferences, so someone with root access can see which apps are locked. The Accessibility service has canRetrieveWindowContent turned off and listens to window-state events only. The lock is a screen shown over the other app, not encryption, so it can be bypassed by turning the service off, force-stopping or uninstalling the app, or by reaching the other app's files some other way. A locked app can show for a moment before the lock screen covers it.

The cover window is drawn by the accessibility service (TYPE_ACCESSIBILITY_OVERLAY) so it does not depend on the phone allowing a background app to start a screen. It is hidden while the lock screen is open.
