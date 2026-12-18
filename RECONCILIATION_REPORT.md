# Reconciliation Report — BvonixVault (Secure Vault), merged `main`

Date: 2026-12-18. Prepared after Gul confirmed he merged PR #2 himself on
GitHub and approved processing this repo.

## What happened

- PR #1 (`launch-ready`) was merged into `main` on 2026-12-16 (`c49abb5`).
- `main` then gained `af23713` "Add optional Google Drive backups and change
  master password" (INTERNET permission, play-services-auth, okhttp).
- The launch-ready Phase 1 fixes + Phase 2 Figma UI were merged back into
  `launch-ready`, `main` was merged into `launch-ready` (`6e3e305`), and
  PR #2 merged `launch-ready` into `main` (`73aee1b`) — done by Gul on GitHub.
- So no manual port was needed. This pass **verified** the merged result,
  fixed the one merge casualty and the one known copy problem, and **built
  `main`**.

## Merged-state verification (at origin/main `73aee1b`)

### From the Drive commit — all present ✅

- `AndroidManifest.xml` line 5: `INTERNET` permission declared.
- Dependencies: `play-services-auth` and `okhttp` 4.12.0 in
  `gradle/libs.versions.toml`; okhttp wired in `app/build.gradle.kts`.
- Drive backup code: `data/drive/DriveBackupClient.kt` (scope
  `drive.appdata` only, encrypt-before-upload, Google never sees the
  passphrase), `data/drive/PendingRestoreUri.kt`,
  `ui/backup/DriveBackupSection.kt`, `ui/backup/DriveBackupViewModel.kt`.
- Change master password: `ChangeMasterPasswordUseCase`
  (`domain/usecase/VaultUseCases.kt`), wired in `SettingsViewModel` and
  `SettingsScreen`.

### From launch-ready — present ✅ (one exception, fixed below)

- AppLockScreen compile fix: the Accessibility consent `AlertDialog` is
  inside the `AppLockScreen` composable (`ui/settings/AppLockScreen.kt`,
  dialog at line 181). Bonus: main's consent copy was already corrected by
  the Drive-side author ("App lock itself does not use the internet").
- Biometric lint fix: `BiometricVaultKey.kt` line 79 carries
  `@RequiresApi(Build.VERSION_CODES.R)` guarding the API-30 call.
- Welcome/Unlock UI: dark gradient hero on Welcome; Unlock has
  "Welcome back" (`PasswordScreens.kt:327`) and the `FingerprintPill`
  (defined `:524`, used `:365`).
- `ScreenPreviews.kt`: identical to the launch-ready version (no diff).
- ❌ **Privacy-policy contact email was lost in the merge** — see below.

### Merge issues found

1. **`OnboardingScreen.kt` did not compile (fixed).** The GitHub merge
   dropped launch-ready's `benefitPills` definition and left in its place
   main-side dead code: a `benefits` list of an undefined `Benefit` type,
   used nowhere — while the screen body still calls
   `benefitPills.forEach { … }`. Two unresolved references. Mechanical fix:
   restored launch-ready's `benefitPills` list (with the copy fix below).
2. **Privacy-policy contact email reverted (fixed).** `af23713` had kept
   the `<!-- TODO(Gul): add a public contact email -->` placeholder, and
   the merge kept that version, undoing the Phase 1 fix (`c2eec61`/
   `4b7eb83`). Restored: `Questions about this policy:
   bvonixsolutions@gmail.com` (file path/name unchanged, so the Google
   Cloud OAuth privacy URL stays valid).
3. No conflict markers (`<<<<<<<`/`>>>>>>>`) anywhere in `app/src/main`.
   No other mangling found in the checked files (AppLockScreen,
   PasswordScreens, Backup/Drive files, AndroidManifest, build.gradle).

## Copy fix — Welcome pill

- **Before:** "No internet. No accounts, no ads"
- **After:** "Works offline. No ads"
- **Why:** on merged `main` the app holds the INTERNET permission and can
  upload an encrypted backup to Google Drive when the user starts one, so
  "No internet" is false; "No accounts" is also shaky because Drive backup
  requires a Google sign-in. What remains true: the vault itself is fully
  local and works offline, and there are no ads. The replacement says
  exactly that, and is short enough not to clip (the original Figma fix).

## Other now-false absolute claims — LISTED, not fixed (Gul's call)

The Drive feature makes several pre-Drive texts false. They were **not**
edited in this pass:

1. **`PRIVACY_POLICY.md`, section "No internet access"** — claims the app
   "does not request the Android internet permission", "cannot connect to
   the internet" and that nothing "is uploaded anywhere by the app". All
   false now. The "Data collection and sharing" section ("does not
   collect, transmit…") also sits awkwardly next to the appended
   "Optional Google Drive" section — the policy contradicts itself and
   needs a proper rewrite before publishing. This file is also the OAuth
   privacy-policy URL target, so it matters doubly.
2. **`PLAY_STORE_LISTING.md`** —
   - Short description (line 15): "Works fully offline."
   - Line 22–23: "The app has **no internet permission**. It cannot upload
     your data anywhere, has no account to sign up for, no ads, and no
     analytics."
   - Line 52: "(the app has no internet access)".
   - Line 78 (Data safety rationale): "no internet permission; all data
     stays in on-device encrypted…".
   - Line 107: "no transmission (no internet permission)".
   - Lines 143–144 (app-access instructions): "no account exists… there
     is no account system."
3. **`SecurityInfoScreen.kt`** (in-app Privacy explainer) — section titled
   "No internet permission": "The app cannot send your records anywhere
   over the network." False now (optional Drive backup can).
4. **`ScreenPreviews.kt:355`** — preview-only settings row "No network
   access / No internet permission", mirroring the item above.

## Build evidence (merged main + the two fixes above)

Sandbox recipe from `UI_IMPLEMENTATION_REPORT.md` (Gradle 9.5.0, JDK 17
client / JDK 25 daemon, `GRADLE_OPTS="-Djava.net.preferIPv4Stack=true"`,
dedicated Gradle home `~/workspace/.gradle-bvonixvault`, loopback Maven
mirror):

```
gradle :app:testDebugUnitTest :app:lintRelease :app:bundleRelease
```

**BUILD SUCCESSFUL in 15m 29s** (2026-12-18).

- Unit tests: **81 run, 0 failures, 0 errors, 0 skipped** (fresh results,
  this run).
- Lint (release): **0 errors, 14 warnings** — all minor/cosmetic
  (ModifierParameter ×4, EmptySuperCall ×2, ExifInterface ×2,
  SelectedPhotoAccess ×2, GradleDependency ×2, ObsoleteSdkInt ×1,
  UseKtx ×1). Fewer than launch-ready's 19.
- Bundle: `app/build/outputs/bundle/release/app-release.aab`,
  10,170,657 bytes (~10.2 MB — larger than launch-ready's 9.5 MB because
  of the Drive/play-services dependencies), **unsigned**, R8 ran.
- Instrumented tests still not run — they need a real device.

## Push status

- Fixes committed on top of `73aee1b` and pushed to `origin main`
  (see the commit hash recorded in the delivery message / `git log`).
- No branch was deleted; `launch-ready` is untouched.

## Remaining follow-ups

1. **Google Cloud OAuth privacy-policy URL** still points at
   `PRIVACY_POLICY.md` on the **`launch-ready`** branch. Now that the
   fixes are on `main`, update it to the `main` branch URL in project
   `bvonixvault-517902` (Google Cloud Console → Branding). Flagged only —
   not done here (separate browser task).
2. **Rewrite the false claims** listed above (privacy policy first, then
   the Play listing draft and the in-app Security info screen) before
   anything is published.
3. Gul-only launch steps (unchanged):
   - Create the upload keystore, fill `keystore.properties`, build the
     signed AAB, enrol in Play App Signing.
   - Play Console: finish contact-phone verification, create the app,
     submit declarations (Accessibility use + demo video, photo/video
     permissions), content rating, target audience 18+, final store
     title decision.
   - Register the upload-key and Play App Signing SHA-1 Android OAuth
     clients in project `bvonixvault-517902`; test Drive connect on a
     Play-installed build.
   - Closed testing: 12 testers for 14 days before production (new
     personal developer account rule).
