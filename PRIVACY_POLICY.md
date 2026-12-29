# Privacy Policy — Secure Vault

Last updated: 29 December 2026

Secure Vault (package `com.gullhassanmalik.bvonixvault`) is a local-first
Android vault developed by Gul Hassan Malik. This policy describes what the
app does with your information. The short version: **your vault lives on your
phone, encrypted — and nothing leaves it except an encrypted backup you
choose to make.**

## Internet access — only for optional Drive backups

Secure Vault is local-first: the vault itself works entirely on your device,
and the app has no servers of its own, no analytics, no advertising, and no
third-party tracking SDKs. The app requests the Android internet permission
for exactly one purpose: the **optional** Google Drive backup described
below. If you never connect Google Drive, the app never uses the internet.
There is no account to sign up for with us — Drive backup uses your own
Google account, only if you choose to connect it.

## Data stored on your device

Everything you store — records, notes, documents, photos and videos — is kept
in the app's private storage on your device, encrypted with AES-256-GCM using
a key derived from your master password (Argon2id) and protected with the
Android Keystore. Android cloud backup and device-to-device transfer of the
app's data are disabled.

Data leaves the app only when **you** send it out: by creating an encrypted
`.svbackup` backup file or a readable export and choosing where to save or
share it, or by using the optional Google Drive backup described below, which
uploads an encrypted backup file to your own Google Drive account. You
control those files; whoever has an encrypted backup still needs your backup
passphrase/master password to open it. A readable export is not encrypted —
keep it somewhere safe.

## Permissions and why they are used

- **Internet (`INTERNET`)** — used only for the optional Google Drive backup
  described below. If you never connect Google Drive, the app makes no
  network connections.
- **Fingerprint / biometric (`USE_BIOMETRIC`)** — optional unlock with your
  fingerprint. Biometric matching is done by Android; the app never sees or
  stores your fingerprint.
- **Photos and videos (`READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, and
  `READ_EXTERNAL_STORAGE` on Android 12 and older)** — only so you can pick
  photos/videos from your gallery to move into the vault, and optionally
  remove the originals afterwards (Android asks you to confirm any deletion).
  Media is copied into the encrypted vault on the same device; imported files may be included in automatic backups if you enable them.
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

Secure Vault does not collect, sell, or share personal data, and we never
receive your vault contents. The only transmission the app ever makes is the
optional Drive connection for authorization, account matching, listing, uploading, restoring, verifying and removing encrypted backups. We have no access to those backups.
There is no developer access to your vault contents. If you forget your master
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

Questions about this policy: bvonixsolutions@gmail.com


## Optional Google Drive backup

Google Drive backup is optional and off until you connect it. If you connect
Google Drive, Secure Vault uploads only backup files that are encrypted on
your device first, into this app's private Drive app-data folder (the
`drive.appdata` scope, which other apps cannot see). You can upload manually or explicitly enable automatic backup. Selected items and new items are included by default. You can exclude individual records and files before enabling backup. Changing selections does not remove older copies.
The app uses a Google Drive account identifier locally to prevent scheduled uploads going to a different account. It stores a password-derived backup credential encrypted under the vault key on this device. The background task receives an encrypted archive, not the credential. Uploads can finish on an unmetered connection while the vault is locked. The app attempts to retain the latest two verified automatic backups for each setup. Disable automatic backup to cancel pending work and remove the saved credential. Existing cloud copies remain until rotated or deleted. Google does not receive your master password,
recovery key, or unlocked vault contents — without your backup passphrase,
an uploaded backup cannot be opened. You can disconnect Drive and delete
Drive backups at any time. The vault works fully without Drive.
