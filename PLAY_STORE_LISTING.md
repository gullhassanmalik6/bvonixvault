# Google Play listing draft — Secure Vault

Draft for Play Console. Nothing here is published yet. Character counts are
for the text as written.

## App name / title (max 30 chars)

`Secure Vault: Password & Media` (30)

Alternative if a more distinctive brand is wanted: `Bvonix Vault: Secure Storage` (28).
Note the in-app name is currently "Secure Vault" (`app_name`).

## Short description (max 80 chars)

`Encrypted vault for passwords, notes, documents, photos. Works fully offline.` (79)

## Full description (max 4000 chars)

Secure Vault keeps your private records, notes, documents, photos and videos
in one encrypted vault on your phone — and only on your phone.

The app has **no internet permission**. It cannot upload your data anywhere,
has no account to sign up for, no ads, and no analytics. Everything is
encrypted on the device with AES-256-GCM, with a key derived from your master
password using Argon2id and protected by the Android Keystore.

**What you can store**
• Passwords and private records, organised in categories you create
• Secure notes
• Documents, imported and exported through Android's file picker
• Photos and videos, moved from your gallery into the vault (with the option
  to remove the originals from the gallery afterwards)

**Security features**
• Master password with Argon2id key derivation
• Optional fingerprint unlock (Android 11+, strong biometric); your password
  always still works
• Recovery key you can use to set a new password without losing your data
• Auto-lock when you leave the app
• Screenshot and screen-recording blocking, and hiding from the recent-apps
  preview (can be turned off in settings)
• Optional clipboard clearing after copying
• Android cloud backup of vault data is disabled, so your vault is not copied
  to a cloud account behind your back

**Lock other apps (optional)**
Choose apps — for example your gallery — that must ask for your fingerprint,
phone lock or master password before they open. To notice when a locked app
comes to the front, Secure Vault uses an Android Accessibility service. It
only sees the name of the app in front; it cannot read your screen, what you
type, or the contents of other apps, and nothing is recorded or sent anywhere
(the app has no internet access). This keeps casual snoopers out; it does not
encrypt the other apps' files, and someone who controls your unlocked phone
could turn the service off.

**Backups you control**
Create an encrypted backup file and keep it wherever you like, then restore it
on a fresh install. Photos and videos can be included in the encrypted backup
(off by default). A readable export is also available if you ever want your
records in plain form — treat that file as sensitive.

**Honest limits**
Secure Vault is designed to reduce risk; no app can promise to be
"unhackable". If you forget both your master password and your recovery key,
your vault cannot be recovered — there is no server copy and no back door.
Keep your recovery key somewhere safe.

## Category / tags

- Category: **Tools** (alternative: Productivity)
- Tags: password manager, vault, privacy, encryption, app lock
- Contains ads: **No**
- In-app purchases: **No**

## Data safety form answers

- Does your app collect or share any of the required user data types? **No**
  - Rationale: no internet permission; all data stays in on-device encrypted
    storage; exports happen only when the user explicitly saves/shares a file.
    The optional Accessibility service reads the foreground app's package name
    on-device only, holds the most recent one in memory for a status line,
    and transmits nothing.
- Is all of the user data collected by your app encrypted in transit?
  N/A — no data is transmitted.
- Do you provide a way for users to request that their data be deleted?
  Data is only on the device: deleting items in the app, clearing app
  storage, or uninstalling removes it. (Answer the form's deletion question
  accordingly; there is no account to delete.)
- Privacy policy URL: **required** — host `PRIVACY_POLICY.md` at a public URL
  (e.g. GitHub Pages / repo raw link) and add a contact email first.

## Permissions declarations (Play Console)

1. **AccessibilityService API declaration** (required, app is NOT an
   accessibility tool — `isAccessibilityTool` is explicitly `false`):
   - Core feature: optional "Lock other apps" — when a user-chosen app comes
     to the front, show a lock cover and require fingerprint / device
     credential / master password.
   - Why Accessibility API: it is the only Android API that reliably notifies
     an app in real time when another app's window comes to the foreground;
     Usage Access polling is delayed and unreliable for a lock screen, and
     would still need an overlay permission.
   - Data accessed: foreground app package name from
     `TYPE_WINDOW_STATE_CHANGED` events only.
     `canRetrieveWindowContent=false`; no screen content, no text, no
     keystrokes. No recording of history (last-seen package kept in memory
     only), no transmission (no internet permission), no sharing.
   - Prominent disclosure + consent: in-app banner on the App lock screen
     plus an explicit consent dialog ("Before you turn on app lock") with
     "I understand, continue" / "Not now" before opening Accessibility
     settings. The use is also documented in the full description above.
   - Demo video: **TODO(Gul)** — record a short video showing: opening the
     app, the disclosure/consent dialog, enabling the service in Android
     Accessibility settings, locking an app, and the lock prompt appearing.
     Play asks for this link in the declaration form.
2. **Photo and video permissions** (`READ_MEDIA_IMAGES`/`READ_MEDIA_VIDEO`):
   Play restricts broad media access. Justification: core feature is moving
   photos/videos from the gallery into the encrypted vault and optionally
   deleting the originals, which needs to enumerate the gallery and request
   deletion of the selected items — the system Photo Picker alone cannot
   support the delete-originals flow. Expect a declaration form and possible
   pushback; fallback plan if rejected: switch import to the Photo Picker
   and drop the permissions (losing in-app gallery browsing/delete-originals),
   or keep broad access only behind the "remove originals" action.
   `READ_EXTERNAL_STORAGE` is capped at API 32.

## Content rating questionnaire notes

- Violence, sexual content, language, gambling, drugs: **None** — the app
  ships no content of its own.
- User-generated content: users store their own private records/media
  on-device only; nothing is shared with other users, no social features, no
  communication between users.
- Shares location: **No**. Digital purchases: **No**.
- Expected rating: Everyone / PEGI 3 (utility), subject to questionnaire.

## Other Console items

- Target audience: 18+ recommended (password/security utility; avoids
  Families policy obligations). Not designed for children.
- App access: reviewers need to get past the master-password gate — provide
  instructions in "App access" (e.g. "Create any master password on first
  launch; no account exists. App lock is optional under Settings → Lock
  other apps.") No test credentials exist because there is no account system.
- Release: upload an Android App Bundle (`.aab`) signed with the upload key;
  enrol in Play App Signing. versionCode 1, versionName 1.0.0.
- Screenshots/feature graphic: **TODO(Gul)** — phone screenshots (min 2),
  512×512 icon (export from the new shield vector), 1024×500 feature graphic.
  Use dummy data in screenshots, never real vault contents.
