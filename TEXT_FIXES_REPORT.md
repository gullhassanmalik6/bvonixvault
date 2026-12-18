# Text Truthfulness Fixes — BvonixVault (Secure Vault), `main`

Date: 2026-12-18. Approved by Gul on 2026-12-18 ("texts theek karo aur OAuth
URL main par shift karo" — the OAuth URL shift was handled separately in
Google Cloud Console; this report covers only the texts). Base: `main` at
`0294f7d`. Wording/copy only — no behaviour or feature changes.

## Facts the corrected wording rests on (verified in code before writing)

- `AndroidManifest.xml` declares `INTERNET`; comment in the manifest itself:
  "Optional Google Drive backups only."
- The only HTTP client in the app is `data/drive/DriveBackupClient.kt`
  (OkHttp). It requests **only** the `drive.appdata` scope and uploads into
  the app-private Drive app-data folder; `DriveBackupViewModel` encrypts on
  the phone first, so only encrypted `.svbackup` ciphertext is uploaded.
  Backups are user-initiated (connect + start a backup); disconnect and
  in-app deletion of Drive backups exist (`DriveBackupSection.kt`).
- Dependency check (`gradle/libs.versions.toml`, `app/build.gradle.kts`):
  **no analytics, crash-reporting, advertising or tracking SDKs** — beyond
  AndroidX/Kotlin libraries the only network-related dependencies are
  `play-services-auth` (Google sign-in/authorization for Drive) and `okhttp`
  (used solely by the Drive client). So "no ads, no analytics, no
  third-party tracking" remains true and was kept.
- `allowBackup="false"` / Android cloud backup of vault data stays disabled,
  so "Android backup is off" claims remain true and were kept.

## 1. PRIVACY_POLICY.md (commit `3760606`)

### 1a. Intro short version

- **Before:** "The short version: **your data stays on your phone.**"
- **After:** "The short version: **your vault lives on your phone, encrypted
  — and nothing leaves it except an encrypted backup you choose to make.**"

### 1b. The "No internet access" section — rewritten in full

- **Before:**
  > ## No internet access
  >
  > Secure Vault does **not** request the Android internet permission. The app
  > cannot connect to the internet, has no servers, no accounts, no analytics, no
  > advertising, and no third-party tracking SDKs. Nothing you put in the vault is
  > uploaded anywhere by the app.
- **After:**
  > ## Internet access — only for optional Drive backups
  >
  > Secure Vault is local-first: the vault itself works entirely on your device,
  > and the app has no servers of its own, no analytics, no advertising, and no
  > third-party tracking SDKs. The app requests the Android internet permission
  > for exactly one purpose: the **optional** Google Drive backup described
  > below. If you never connect Google Drive, the app never uses the internet.
  > There is no account to sign up for with us — Drive backup uses your own
  > Google account, only if you choose to connect it.

### 1c. "Data stored on your device" — how data leaves

- **Before:** "The only way data leaves the app is when **you** explicitly
  export it, for example by creating an encrypted `.svbackup` backup file or
  a readable export and choosing where to save or share it."
- **After:** "Data leaves the app only when **you** send it out: by creating
  an encrypted `.svbackup` backup file or a readable export and choosing
  where to save or share it, or by using the optional Google Drive backup
  described below, which uploads an encrypted backup file to your own Google
  Drive account."

### 1d. Permissions section — INTERNET bullet added (it was missing entirely)

- **Added:** "- **Internet (`INTERNET`)** — used only for the optional
  Google Drive backup described below. If you never connect Google Drive,
  the app makes no network connections."

### 1e. Media permission bullet

- **Before:** "Media is copied into the encrypted vault on the same device;
  it is not uploaded."
- **After:** "Media is copied into the encrypted vault on the same device;
  importing never uploads anything."

### 1f. "Data collection and sharing" — reconciled with the Drive section

- **Before:** "Secure Vault does not collect, transmit, sell, or share
  personal data. There is no developer access to your vault contents."
- **After:** "Secure Vault does not collect, sell, or share personal data,
  and we never receive your vault contents. The only transmission the app
  ever makes is the optional Google Drive backup you start yourself, and
  that sends only an encrypted backup file to your own Google account — we
  have no access to it. There is no developer access to your vault
  contents."

### 1g. "Optional Google Drive" section — retitled and made precise

- **Before:** "## Optional Google Drive — If you connect Google Drive,
  Secure Vault uploads only encrypted backup files into this app's private
  Drive app-data folder. Google does not receive your master password,
  recovery key, or unlocked vault contents. You can disconnect at any time.
  The vault works without Drive."
- **After:** "## Optional Google Drive backup — Google Drive backup is
  optional and off until you connect it. If you connect Google Drive, Secure
  Vault uploads only backup files that are encrypted on your device first,
  into this app's private Drive app-data folder (the `drive.appdata` scope,
  which other apps cannot see). Backups are uploaded only when you start
  one. Google does not receive your master password, recovery key, or
  unlocked vault contents — without your backup passphrase, an uploaded
  backup cannot be opened. You can disconnect Drive and delete Drive
  backups at any time. The vault works fully without Drive."

Also: "Last updated" bumped 15 → 18 December 2026. Contact email
(bvonixsolutions@gmail.com) and the file path/name are unchanged, so the
OAuth privacy-policy URL target is unaffected.

## 2. PLAY_STORE_LISTING.md (commit `c75bb6f`)

### 2a. Short description (line 15)

- **Before:** `Encrypted vault for passwords, notes, documents, photos. Works fully offline.` (79)
- **After:** `Encrypted vault for passwords, notes, documents, photos. Local-first, no ads.` (77)

### 2b. Full description intro (lines 20–25)

- **Before:** "Secure Vault keeps your private records, notes, documents,
  photos and videos in one encrypted vault on your phone — and only on your
  phone. The app has **no internet permission**. It cannot upload your data
  anywhere, has no account to sign up for, no ads, and no analytics."
- **After:** "Secure Vault keeps your private records, notes, documents,
  photos and videos in one encrypted vault on your phone. The vault is
  local-first: there is no account to sign up for, no ads, and no
  analytics, and your data is never uploaded anywhere unless you choose to
  back it up."

### 2c. App-lock paragraph (was line 52)

- **Before:** "…and nothing is recorded or sent anywhere (the app has no
  internet access)."
- **After:** "…and nothing about your app usage is recorded or sent
  anywhere — app lock itself never uses the internet." (Matches the
  already-corrected in-app AppLock consent copy.)

### 2d. "Backups you control" — Drive option now mentioned

- **Added sentence:** "If you prefer, you can also keep that encrypted
  backup in your own Google Drive (optional, in the app's private Drive
  folder) and restore from there."

### 2e. Data safety rationale (was line 78)

- **Before:** "Rationale: no internet permission; all data stays in
  on-device encrypted storage; exports happen only when the user explicitly
  saves/shares a file. The optional Accessibility service … transmits
  nothing."
- **After:** "Rationale: all vault data stays in on-device encrypted
  storage and the developer receives nothing. The only off-device transfer
  is the optional Google Drive backup the user starts themselves, which
  sends an encrypted backup file to the user's own Google Drive account
  (app-private folder) — user-directed storage, not collection by, or
  sharing with, us. Exports likewise happen only when the user explicitly
  saves/shares a file. The optional Accessibility service … transmits
  nothing. (If Play's form treats the user-directed Drive upload as a
  transfer to declare, declare exactly that — an encrypted backup sent to
  the user's own cloud storage — rather than claiming no data ever leaves
  the device.)"
- The form answer itself ("collect or share: **No**") is unchanged: the
  developer collects nothing; the Drive upload is user-directed storage in
  the user's own account. The added parenthetical covers the case where
  Play wants the transfer declared anyway.

### 2f. "Encrypted in transit" answer (was "N/A — no data is transmitted")

- **After:** "**Yes** — the only data ever transmitted is the optional
  Google Drive backup, which is encrypted on the device with its own
  passphrase before upload and sent over HTTPS. Nothing else leaves the
  device."

### 2g. Data-deletion answer

- **Before:** "Data is only on the device: deleting items in the app,
  clearing app storage, or uninstalling removes it. (…; there is no account
  to delete.)"
- **After:** "Vault data lives on the device: deleting items in the app,
  clearing app storage, or uninstalling removes it. Drive backups can be
  deleted from inside the app (Backup & Restore → Google Drive) or from
  the user's own Drive. There is no developer-side account or copy to
  delete. (Answer the form's deletion question accordingly.)"

### 2h. Accessibility declaration (was line 107)

- **Before:** "No recording of history (last-seen package kept in memory
  only), no transmission (no internet permission), no sharing."
- **After:** "No recording of history (last-seen package kept in memory
  only); the Accessibility service transmits nothing and shares nothing
  (app lock itself never uses the internet)."

### 2i. App access / reviewer instructions (was lines 143–144)

- **Before:** "…(e.g. "Create any master password on first launch; no
  account exists. App lock is optional under Settings → Lock other apps.")
  No test credentials exist because there is no account system."
- **After:** "…(e.g. "Create any master password on first launch; no
  account is required. App lock is optional under Settings → Lock other
  apps. An optional Google Drive backup under Backup & Restore asks you to
  sign in with your own Google account — that feature is optional and the
  vault works fully without it.") No test credentials exist because there
  is no account system of ours; the only sign-in is the optional Google
  sign-in for Drive backup, which uses the reviewer's own Google account
  if they choose to try it."

## 3. SecurityInfoScreen.kt (commit `73e05df`)

In-app Privacy explainer, second section:

- **Before:** title "No internet permission", body "The app cannot send
  your records anywhere over the network. Files leave the app only when you
  export or back up."
- **After:** title "Internet only for Drive backups", body "Your records
  stay on this device. The only network use is the optional Google Drive
  backup: if you connect Drive and start a backup, the app uploads a backup
  file that was encrypted on this device first. Nothing else is sent
  anywhere."

## 4. ScreenPreviews.kt (commit `73e05df`)

Preview-only Security settings row (line 355):

- **Before:** `SettingRow(title = "No network access", subtitle = "No internet permission", …)`
- **After:** `SettingRow(title = "Network use", subtitle = "Only for optional Google Drive backups", …)`

## 5. UI_UX_GUIDELINES.md (commit `73e05df`)

Same class of claim in the design doc that describes the app-lock screen
copy (fixed so it can't propagate back into UI text):

- **Before:** "…can't read the screen, and the app has no internet access."
- **After:** "…can't read the screen, and app lock itself never uses the
  internet."

## Grep sweep — remaining hits, reviewed

Sweep patterns: `no internet`, `no network`, `fully offline`, `cannot
upload`, `never leaves`, `not uploaded`, `no transmission`, `no internet
access/permission`, `no network permission/client` across `*.md`, `*.kt`,
`*.xml` (excluding `build/` and the historical audit/reconciliation
reports). After the fixes:

**Reviewed and TRUE — left unchanged:**
- `DriveBackupSection.kt:101` "Secure Vault still works fully offline" —
  the vault does work fully offline; Drive is an opt-in extra. True.
- `PasswordScreens.kt:377` and its preview mirror `ScreenPreviews.kt:128`
  "AES-256-GCM · Argon2id · Works fully offline" — capability claim about
  the vault, true for the same reason. (If Gul ever wants belt-and-braces
  wording, "Works offline" as on the Welcome pill is the softer variant.)
- `README.md:3` — already accurate: local-first, "Internet is used only if
  you opt in to Google Drive backups".
- `SettingsScreen.kt:214–215` "Offline by default" / "Internet is used only
  if you opt in to Google Drive backups" — already accurate.
- `strings.xml` `app_lock_service_description` and `AppLockScreen.kt`
  consent copy — already corrected in the Drive merge ("Internet is used
  only if you opt in to Google Drive backups" / "App lock itself does not
  use the internet").
- `AndroidManifest.xml:4` comment, `HomeScreen.kt:182` ("Stored only on
  this device. No account needed."), `DriveBackupClient.kt:205` ("No
  internet connection…" error string), `PassphraseDialog.kt` KDoc (about
  the passphrase) — none is a false claim.

**Still false, but internal docs only — NOT edited (not user-facing):**
- `THREAT_MODEL.md:34` — "Silent upload. There is no network permission and
  no network client." Now wrong (Drive client exists; uploads are
  user-initiated encrypted backups only). Worth a proper threat-model
  update by whoever maintains it.
- `SECURITY_ARCHITECTURE.md:108` — "No network permission" in the
  MASVS-PLATFORM row. Stale for the same reason.
- `DEVELOPMENT_ROADMAP.md:92` — "Offline core | Met. No network
  permission." Stale status line.

**Out-of-scope observation:** `SecurityInfoScreen.kt`'s Security section
says "There is no password reset and no recovery key in this version",
while the privacy policy and listing describe a recovery key. Not a
network claim, so not touched here — flagged for Gul to reconcile.

## Build result

Sandbox recipe from `UI_IMPLEMENTATION_REPORT.md` (Gradle 9.5.0, JDK 17
client / JDK 25 daemon, `GRADLE_OPTS="-Djava.net.preferIPv4Stack=true"`,
dedicated Gradle home `~/workspace/.gradle-bvonixvault`, loopback Maven
mirror):

```
gradle :app:testDebugUnitTest :app:lintRelease :app:bundleRelease
```

**BUILD SUCCESSFUL in 7m 6s** (2026-12-18) on the tree containing all text
fixes above.

- Unit tests: **81 run, 0 failures, 0 errors, 0 skipped**.
- Lint (release): **0 errors, 14 warnings** — identical warning profile to
  the reconciliation build (ModifierParameter ×4, EmptySuperCall ×2,
  ExifInterface ×2, SelectedPhotoAccess ×2, GradleDependency ×2,
  ObsoleteSdkInt ×1, UseKtx ×1); all minor/cosmetic.
- Bundle: `app/build/outputs/bundle/release/app-release.aab`,
  10,170,712 bytes (~10.2 MB), **unsigned**, R8 ran.
- Instrumented tests still not run — they need a real device.

## Commits

- `3760606` Fix privacy policy: internet access is only for optional Drive backups
- `c75bb6f` Fix Play listing draft: remove false no-internet / fully-offline claims
- `73e05df` Fix in-app privacy copy: internet is only for optional Drive backups
- (this report's commit — see `git log`)
