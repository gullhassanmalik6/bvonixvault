# UI and UX guidelines

Secure Vault should look like a financial or identity product: quiet, specific, and readable. It should not look like a hacking tool, and it should not borrow a generic purple sample theme.

## Visual system

- Light surfaces are cool gray (`#F4F7FA`) with white cards and ink text (`#1A2330`).
- Dark surfaces are navy (`#0E1520`, `#151D2B`) rather than pure black.
- The accent is teal (`#0F5C59` on light, `#7FCDC8` on dark). It marks actions and the product name, not a security score.
- Type uses the system font at Material 3 sizes so font scaling keeps working.
- Corners are 12–20 dp. Elevation stays at 1 dp. Motion is limited to Material's defaults.
- Icons come from the core Material set: Home, Lock, Refresh for Backup, Settings, and Back. The core set does not include a dedicated backup glyph, so the Backup tab uses Refresh rather than adding the extended icon library.

Theme follows the system unless the user picks Light or Dark in Settings. That choice is stored in DataStore and applied before the vault is unlocked.

## Language

Every security sentence names the thing it refers to.

- Say "AES-256-GCM self-test passed on this run."
- Do not say "100% secure" or "unbreakable."
- Say "Not available yet" when a screen is a placeholder.
- Do not show sample records, sample balances, or a fake last-backup time. "None" means no backup has been confirmed.

Buttons say what will happen: "Create vault key", "Unlock", "Lock", "Create master password".

## Screens

The visual design follows the Secure Vault mockups: navy and teal, a light and a dark theme, 16 dp margins, radii of 12, 16 and 24 dp, and a 28 / 22 / 18 / 16 / 14 / 12 type scale. Icons are drawn in `VaultIcons` as outline vectors. Sample data from the mockups is never hard-coded. Every number on screen comes from the vault, or the screen shows an empty state.

Welcome is one screen: five plain benefits, Get started, Learn about security, and a Privacy overview link. The master password screen has masked fields, a three-part strength meter labeled as an estimate, a live checklist, and an amber note that the password can't be reset. Creating the key shows progress because Argon2id takes a moment.

Unlock is always dark. A wrong password gets an inline error. Forgot password explains that the vault can't be recovered, and offers Start over, after typing START OVER and confirming with the phone's own screen lock. Start over never deletes anything: the old vault is moved aside, still encrypted, and opens again if its password is typed on the lock screen or the setup screen. Up to five can be set aside. An earlier vault can be deleted only from inside an unlocked vault, and only a week after it was set aside. Clear all vault data in Settings is the one real deletion, and it needs the vault to be unlocked.

Home shows a navy Security overview card with only facts the app knows: the encryption self-test, the screenshot setting, the last real backup, and storage used. It warns when there is no backup or the last one is 30 days old or more. Quick access, then a summary of record, document and category counts.

My Vault has search, sort and filter chips, a category grid, Add new category, and an Add record button. Documents and Private Notes open their own screens. Records open a detail screen where passwords stay hidden until revealed and copies clear after 30 seconds. Notes list titles only and show "Protected · open to read". The note editor autosaves.

Photos & Videos is a default category that opens a library, not a record list. "Add photos" and "Add videos" open the phone's own gallery picker, where several items can be selected at once. Everything chosen is encrypted straight into the vault, with progress and a summary. The library is a thumbnail grid with All, Photos and Videos filters, and long-press to select and delete several. Tapping an item opens a full-screen viewer with swipe between items. Photos show upright, using their EXIF orientation. Videos play inside the app from memory, and nothing decrypted is written to disk. Optional details (date taken, location, people or album, notes) can be added to any item and are stored as a record in this category. Deleting those details never deletes the photo or video.

After an import, on Android 11 and newer, the app offers to remove the originals of what was stored. Android shows its own confirmation, so nothing leaves the gallery without the user agreeing, and the app can never do it silently. The user chooses how to pick. "Add photos" and "Add videos" open the phone's gallery inside the app: a grid of every photo or video, newest first, with several selectable at once. The app asks for Android's photo or video permission the first time, and says in plain words why. Items picked this way are real gallery items, which Android lets the app offer to delete afterwards. If the permission is refused, a dialog offers the Photo Picker instead. "Use the Photo Picker instead" opens the gallery-style Photo Picker, where Android usually refuses to let the app delete originals. When it does refuse, the app says so and the user deletes the originals in the gallery app. On Android 10 and older the app can't offer this, and the summary tells the user to delete the originals in their gallery app. Each file can be up to 50 MB, because a file is encrypted in memory. Larger files are skipped with a message. Backups and encrypted exports include the photo and video files only when the user ticks "Include photos and videos", which is off by default. On restore, the user can choose whether to bring them back, and ones already in the vault are skipped. In Import / Export, Photos & Videos is a row in the checklist with its item count. A readable export lists each photo and video by name and details, and "Save copies to a folder" writes the files themselves as unencrypted copies after a warning. Vaults created before this category existed gain it the next time they open.

Backup & Restore creates `.svbackup` files with a passphrase, reads each one back to check it, and lists history. Restore is a six-step flow that never changes the vault until the user confirms merge or replace. Google Drive is shown as not available. Import / Export offers an encrypted file or a readable JSON, CSV or TXT file, by category, with a confirmation for readable files.

Settings has Security, Storage, Appearance, Backup, Import / Export, and the two explanation screens. Security separates always-on protections from optional ones, and holds the Recovery key and Fingerprint unlock rows. Changing the master password is listed as not available yet. Clear all vault data needs a typed confirmation. Storage shows real sizes and can verify the vault file.

## States

Each primary surface has a loading, empty, error, or success condition that matches reality:

- Splash while the key file is checked.
- Home loading and error while the self-test runs, with Try again.
- Password and unlock progress while Argon2id runs, and an error that does not claim success.
- Empty states for the vault, a category, notes, documents and search results.
- Backup progress, a "checked" or "not checked" result, and a failed-restore screen that says nothing was changed.
- Settings controls that persist.

Destructive confirmation dialogs exist for delete record, note, document and category, replace on restore, discarding edits, saving a readable export, and clearing all vault data.

## Accessibility and layout

- Interactive controls use Material components, which meet the 48 dp target.
- Radio rows and the screen-capture switch have visible labels.
- Back is an icon button with the content description "Back". Navigation labels are text plus icon.
- Scroll columns are used so large fonts and small screens can reach the last action.
- Edge-to-edge insets are handled by the scaffold.
- Copy does not depend on color alone. Failed checks are sentences, not only a red dot.

Tablet and landscape use the same single column. A list-detail layout can wait until records exist. A two-pane vault on a tablet with no records would only stretch the empty state.


## Recovery key

Security questions are not used, because answers such as a pet's name or a birth city are easy to guess or look up, and they would become the weakest way into the vault. Instead, Settings > Security > Recovery key makes a random 25-character code (125 bits, shown as five groups of five, without 0, O, 1 or I). The master password is asked for first. The code is shown once, with a tick box to confirm it was stored, and the app keeps no readable copy. A new code replaces the old one. On the lock screen, Forgot password > Use my recovery key asks for the code and a new master password, and opens the vault with all data intact. Anyone who has the code can open the vault, so the screen says to keep it on paper away from the phone.


## Fingerprint unlock

Settings > Security > Fingerprint unlock turns on opening the vault with a strong biometric (fingerprint or equivalent). Turning it on asks for the master password, then the system fingerprint prompt. It needs Android 11 or newer, a sensor the system rates as strong, and at least one saved fingerprint; otherwise the row says why it isn't available. The lock screen shows the system prompt on its own and keeps an Unlock with fingerprint button and the password field. Any fingerprint saved on the phone works, which the setup dialog says. If a fingerprint is added to the phone later, Android discards the key, fingerprint unlock switches itself off and the password is needed. The master password and recovery key always keep working.


## Lock other apps

Settings > Security > Lock other apps lets the user pick installed apps, such as the gallery, that must be unlocked before they open. It needs one permission, an Accessibility service named Secure Vault app lock. The screen says so in plain words before sending the user to Android's settings: the service receives window-change events only, can't read the screen, and app lock itself never uses the internet. It also says that Android may call the setting restricted and how to allow it, and that this keeps casual snoopers out but can't stop someone who controls an unlocked phone, since they could turn the service off, and that it doesn't encrypt the other app's files. When a locked app opens, a lock screen appears over it with the fingerprint or phone-lock prompt (Android 11 and newer, when the phone has a screen lock) and a master password field. The app stays open while the user stays in it, and locks again when they leave it or the screen turns off. The lock screen shows briefly after the app, so the locked app may flash for a moment. The list of locked apps is stored in plain preferences, because it must work while the vault is locked.

The lock first covers the app with a full-screen window that an accessibility service may draw (Unlock and Go to home screen buttons), and also tries to open the lock screen. The cover steps aside while the lock screen is in front. The Lock other apps page shows whether the service is running and the last app it saw, so a user can tell whether detection works on their phone.


## Google Drive and change password

Backup & Restore includes an optional Google Drive section: Connect, upload encrypted backup, list, restore, delete, disconnect. Consent uses Google AuthorizationClient with drive.appdata. Change master password lives under Settings > Security and turns fingerprint unlock off until set up again.
