# Secure Vault (BvonixVault)

A privacy-first, **local-first** Android vault for personal data: records, notes, documents, and photos/videos. Everything is encrypted on the device. The vault works fully offline. **Internet is used only if you opt in to Google Drive backups**, which upload encrypted `.svbackup` files only.

> Secure Vault is designed to reduce risk. It is **not** claimed to be hack-proof, unbreakable, or “100% secure.”

---

## Features

### Vault
- Encrypted storage for categories, records, notes, and documents
- Default **Photos & Videos** library with multi-select import from the phone’s gallery
- Optional offer to **remove originals** from the gallery after import (Android 11+, with Android’s own confirmation)
- In-app media viewer (photos and videos), with optional “Save copy” export

### Security
- **Master password** with Argon2id key derivation and AES-256-GCM encryption
- **Fingerprint unlock** (Android 11+, strong biometric) — password still works
- **Recovery key** — random code shown once; use it to set a new password without deleting data
- **Forgot password → Start over** does **not** erase data; the old vault is set aside and can be opened again with its password
- Auto-lock, screenshot blocking (`FLAG_SECURE`), optional clipboard clearing
- Android backup of vault files is disabled (`allowBackup="false"`, `noBackupFilesDir`)

### Lock other apps
- Lock apps such as your gallery so they ask for fingerprint, phone lock, or master password first
- Uses an Accessibility service that only sees which app is in front (it does not read screen content)
- Keeps casual snoopers out; it does **not** encrypt other apps’ files and can be turned off from phone settings

### Backup & restore
- Encrypted `.svbackup` files you control (Storage Access Framework)
- Local encrypted backups include documents. Photos and videos are selected by default and can be omitted.
- In Backup & Restore, connect Drive, choose individual records and files, then upload once or enable automatic backup with a separate passphrase.
- Automatic copies are prepared while unlocked. WorkManager can finish encrypted uploads while locked on an unmetered connection. If preparation was interrupted, unlock again. A changed selection or vault creates a full replacement snapshot, so allow free space for staging. The app attempts to retain the two latest verified automatic copies per setup. Manual backups are separate.
- On a new phone create a vault, choose Restore from Google Drive, connect the same account, select Restore beside the desired copy, enter its backup passphrase and review before merging. The recovery key for the local vault cannot unlock backups.
- Readable export (checklist includes media records)
- Fresh-install path: create a vault, then restore from an existing backup

### UI
- Jetpack Compose Material 3, light / dark / system theme
- Four tabs: **Home**, **My Vault**, **Backup**, **Settings**
- Compose `@Preview` gallery in `ui/preview/ScreenPreviews.kt`

---

## Requirements

| Item | Value |
|------|--------|
| Min SDK | 26 (Android 8.0) |
| Target / Compile SDK | 37 |
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| DI | Hilt |
| Build | Android Gradle Plugin 9.x / Gradle 9.x |

Fingerprint unlock needs **Android 11+** and a strong biometric enrolled on the device.

---

## Getting started

### Clone and open

```bash
git clone https://github.com/gullhassanmalik6/bvonixvault.git
cd bvonixvault
```

Open the project in **Android Studio** (Ladybug or newer recommended), sync Gradle, then run the `:app` configuration on a device or emulator.

### Build from the command line

```bash
# Windows
.\gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

Debug APK:

`app/build/outputs/apk/debug/app-debug.apk`

### Unit tests

```bash
.\gradlew.bat :app:testDebugUnitTest
```

---

## How encryption works (high level)

1. At setup, a random **vault key** is created.
2. That key is wrapped with a key derived from your **master password** (Argon2id) and stored in private app storage.
3. Records, notes, documents, and media are encrypted with **AES-256-GCM**.
4. Unlocking unwraps the vault key in memory for the session; locking wipes the session key.
5. An optional **recovery key** wraps the same vault key a second time (separate file). Losing both the password and the recovery key means the data cannot be recovered.
6. Encrypted backups use their **own passphrase**, independent of the master password.

For deeper detail see:

- [`SECURITY_ARCHITECTURE.md`](SECURITY_ARCHITECTURE.md)
- [`THREAT_MODEL.md`](THREAT_MODEL.md)
- [`DATABASE_SCHEMA.md`](DATABASE_SCHEMA.md)
- [`PROJECT_ARCHITECTURE.md`](PROJECT_ARCHITECTURE.md)
- [`UI_UX_GUIDELINES.md`](UI_UX_GUIDELINES.md)

---

## App permissions

| Permission | Why |
|------------|-----|
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` (or storage on older Android) | Show your gallery inside the app so photos/videos can be moved into the vault |
| `USE_BIOMETRIC` | Fingerprint unlock |
| Accessibility service (**optional**, user-enabled) | Lock other apps when they come to the front |

Internet access is for optional Google Drive backups. Automatic uploads require separate opt-in.

---

## Project structure

```
app/src/main/java/com/example/bvonixvault/
├── applock/          # Lock other apps (service, cover, unlock screen)
├── core/security/    # AES-GCM, Argon2id, biometric wrap, Keystore probe
├── data/             # Encrypted vault files, backups, preferences, gallery query
├── domain/           # Models, use cases, session, password policy
├── di/               # Hilt modules
├── navigation/       # Navigation 3 shell (four tabs)
└── ui/               # Compose screens (gate, home, vault, backup, settings, previews)
```

Key encrypted files live under `Context.noBackupFilesDir` (not included in Android cloud backup):

- `vault-key/vault-key.bin` — wrapped vault key  
- `vault-key/recovery-key.bin` — optional recovery wrap  
- `vault-key/biometric-key.bin` — optional fingerprint wrap  
- `vault-data/vault.svdb` — encrypted snapshot  
- `vault-data/documents/` — encrypted document/media blobs  
- `set-aside/slot-N/` — vaults set aside by “Start over”

---

## Important limits (read before relying on this app)

- **Forgotten password with no recovery key and no backup:** data on that device cannot be opened.
- **Fingerprint unlock:** any fingerprint enrolled on the phone can unlock; adding a new fingerprint may invalidate the biometric key.
- **Lock other apps:** not a hard security boundary; someone with the unlocked phone can disable the Accessibility service. Locked apps may flash briefly before the cover appears.
- **Gallery original removal:** works for items imported via the in-app gallery path on Android 11+; Photo Picker items usually cannot be deleted by the app; Android always shows its own delete confirmation.
- **Play release:** application id `com.gullhassanmalik.bvonixvault`, version 1.0.0, R8
  optimization on for release. See `LAUNCH_AUDIT.md`, `PRIVACY_POLICY.md` and
  `PLAY_STORE_LISTING.md`. Release signing is read from a gitignored
  `keystore.properties` (see `keystore.properties.example`).

---

## Screenshots / UI previews

Compose previews (light and dark where applicable) live in:

`app/src/main/java/com/example/bvonixvault/ui/preview/ScreenPreviews.kt`

Open that file in Android Studio and use **Split** or **Design** to browse Splash, Onboarding, Unlock, Home, My Vault, Photos & Videos, Backup, Settings, Security, and App lock.

---

## Contributing

1. Fork or branch from `main`.
2. Keep changes focused; match existing Compose and security patterns.
3. Run unit tests before opening a PR:
   ```bash
   .\gradlew.bat :app:testDebugUnitTest
   ```
4. Do not commit secrets, `local.properties`, or signing keystores.

---

## License

No license file is included in this repository yet. All rights reserved by the repository owner unless a license is added.

---

## Disclaimer

This software is provided as-is for personal use and development. Cryptography and device security depend on the OS, hardware, and how you use the app (password strength, backups, recovery key storage). The authors do not guarantee that data cannot be lost, stolen, or recovered by a determined attacker with physical or privileged access to the device.
