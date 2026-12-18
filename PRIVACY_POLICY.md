# Privacy Policy — Secure Vault

Last updated: 15 December 2026

Secure Vault (package `com.gullhassanmalik.bvonixvault`) is a local-first
Android vault developed by Gul Hassan Malik. This policy describes what the
app does with your information. The short version: **your data stays on your
phone.**

## No internet access

Secure Vault does **not** request the Android internet permission. The app
cannot connect to the internet, has no servers, no accounts, no analytics, no
advertising, and no third-party tracking SDKs. Nothing you put in the vault is
uploaded anywhere by the app.

## Data stored on your device

Everything you store — records, notes, documents, photos and videos — is kept
in the app's private storage on your device, encrypted with AES-256-GCM using
a key derived from your master password (Argon2id) and protected with the
Android Keystore. Android cloud backup and device-to-device transfer of the
app's data are disabled.

The only way data leaves the app is when **you** explicitly export it, for
example by creating an encrypted `.svbackup` backup file or a readable export
and choosing where to save or share it. You control those files; whoever has
an encrypted backup still needs your backup passphrase/master password to open
it. A readable export is not encrypted — keep it somewhere safe.

## Permissions and why they are used

- **Fingerprint / biometric (`USE_BIOMETRIC`)** — optional unlock with your
  fingerprint. Biometric matching is done by Android; the app never sees or
  stores your fingerprint.
- **Photos and videos (`READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, and
  `READ_EXTERNAL_STORAGE` on Android 12 and older)** — only so you can pick
  photos/videos from your gallery to move into the vault, and optionally
  remove the originals afterwards (Android asks you to confirm any deletion).
  Media is copied into the encrypted vault on the same device; it is not
  uploaded.
- **Accessibility service (optional, "Lock other apps")** — if you turn this
  feature on, the service receives window-change events only, so the app can
  notice the name (package) of the app that comes to the front and ask for
  your fingerprint, phone lock or master password before an app you chose to
  lock is used. The service is configured so it **cannot read screen content**
  (`canRetrieveWindowContent` is off), it does not record a history of apps
  you open (the most recent app name is held in memory only, for the
  "check that it works" status), and nothing is shared with anyone. You can
  turn the service off at any time in Android's Accessibility settings.

## Data collection and sharing

Secure Vault does not collect, transmit, sell, or share personal data. There
is no developer access to your vault contents. If you forget your master
password and your recovery key, your data cannot be recovered by us — by
design, we have no copy and no back door.

## Children

Secure Vault is a general-purpose utility and is not directed at children.

## Changes

If a future version changes any of the above (for example by adding an
optional online feature), this policy and the Google Play Data safety section
will be updated before that version is released, and the change will be
described in the release notes.

## Contact

Questions about this policy: <!-- TODO(Gul): add a public contact email before publishing -->


## Optional Google Drive

If you connect Google Drive, Secure Vault uploads only encrypted backup files into this app's private Drive app-data folder. Google does not receive your master password, recovery key, or unlocked vault contents. You can disconnect at any time. The vault works without Drive.
