# Launch audit — Secure Vault (bvonixvault)

Date: 15 December 2026 · Branch: `launch-ready` · Auditor: Muse (subagent for Gul)

## Verdict

**Code-complete and launch-ready pending three things only Gul/Play Console
can do:** (1) create the upload keystore and build the signed AAB in Android
Studio (the sandbox here could not run Gradle — see Build), (2) complete the
Play Console declarations (Accessibility API + photo/video permissions, incl.
demo video), and (3) host the privacy policy at a public URL with a contact
email, plus screenshots. No stubbed features, no TODOs, no dead flows were
found in the code.

## What the app is (verified in code)

98 Kotlin files, ~16,100 lines in `app/src/main`. Compose + Material 3, Hilt,
Room/SQLCipher, DataStore. Features are implemented end-to-end, not stubbed:

- Master-password setup/unlock (Argon2id + AES-256-GCM), fingerprint unlock
  (Android 11+ strong biometric), recovery key, forgot-password "set aside
  vault" flow that does not erase data.
- Records/categories, secure notes, documents (SAF import/export), photos &
  videos library (in-app gallery import + Photo Picker path, optional
  delete-originals via Android's confirmation).
- Encrypted `.svbackup` backup/restore (media optional, off by default),
  readable export, fresh-install restore path.
- Settings: auto-lock, `FLAG_SECURE` screenshot blocking, clipboard clearing,
  theme (light/dark/system).
- "Lock other apps" via AccessibilityService (see policy section).
- 81 unit tests across 10 test files (crypto, backup codec/stream, recovery
  key, app-lock policy, set-aside vaults) + 3 instrumented tests. No
  `TODO`/`FIXME`/`NotImplemented` in main sources; only two `!!` (parentFile
  in SetAsideVaults, on paths the app itself created).

## Privacy / data safety (verified)

- **No `INTERNET` permission**, no network code, no analytics/ads SDKs.
  This is a genuine, strong selling point and is used in the listing draft.
- `allowBackup="false"`, backup + data-extraction rules exclude everything.
- Permissions: `USE_BIOMETRIC`; `READ_MEDIA_IMAGES`/`READ_MEDIA_VIDEO`;
  `READ_EXTERNAL_STORAGE` capped at API 32. Cleartext traffic now explicitly
  disabled. Only `MainActivity` is exported; `AppLockActivity` is not.
- Data safety answers drafted in `PLAY_STORE_LISTING.md`: no data collected
  or shared.

## AccessibilityService app-lock — Play policy assessment

**Recommendation: keep the feature, ship it disabled-by-default (it already
is — nothing happens until the user enables the service in Android settings),
and complete the declaration.** Removing it would gut a headline feature;
the compliant path is well-trodden (other app-lock/blocker apps ship this
way), provided the disclosure/consent/declaration work is done properly.

Why it is defensible:

- Minimal data: `typeWindowStateChanged` events only,
  `canRetrieveWindowContent="false"` — it cannot read screen content, text,
  or keystrokes. It learns only the foreground app's package name.
- Nothing is recorded as history (last-seen package is in-memory only for a
  diagnostics line), nothing transmitted (no internet permission), nothing
  shared.
- It does not change settings, block uninstall, or bypass security controls;
  the user can disable it anytime in Accessibility settings. The in-app copy
  honestly states it stops casual snoopers, not someone controlling an
  unlocked phone.
- No narrower API achieves real-time foreground detection: Usage Access
  polling is delayed/unreliable for a lock cover and would still need an
  overlay. This is the justification to put in the declaration form.

What Play requires (per Play Console Help, "Use of the AccessibilityService
API", checked Dec 2026):

1. The app is **not** an accessibility tool (not disability support), so it
   must **not** set `isAccessibilityTool=true` — now set explicitly to
   `false` in `res/xml/app_lock_service.xml`.
2. **Prominent in-app disclosure + affirmative consent** before enabling:
   already had a clear banner on the App lock screen; this branch adds an
   explicit consent dialog ("Before you turn on app lock" → "I understand,
   continue" / "Not now") that must be accepted before Android's
   Accessibility settings are opened. Disclosure states what data (foreground
   app name), why, that it stays on-device, and that it can be turned off.
3. **Accessibility declaration form** in Play Console, including a **demo
   video** link showing disclosure → enabling → lock prompt. Draft answers
   are in `PLAY_STORE_LISTING.md`; recording the video is a Gul task.
4. **Document the use in the store listing** — done in the full-description
   draft.

Residual risk: review of accessibility declarations is known to be
inconsistent; a rejection would most likely ask for clearer video/disclosure
rather than removal. Fallback if Play refuses outright: ship v1 with the
service removed (vault-only) and re-add after appeal — the code is isolated
in `applock/` + one settings screen, so that is a small change. Do not ship
with the service hidden/undeclared: that risks account-level action.

## Other policy risk: photo/video permissions

`READ_MEDIA_IMAGES`/`READ_MEDIA_VIDEO` are restricted permissions on Play.
Justification (core gallery-import + delete-originals flow; Photo Picker
cannot delete originals) and fallback (Photo-Picker-only import, drop the
permissions) are drafted in `PLAY_STORE_LISTING.md`. Expect a declaration
form; possible pushback. This is the second-most-likely review friction
after the accessibility declaration.

## Fixes made on this branch

| Area | Before | After |
|---|---|---|
| applicationId / namespace | `com.example.bvonixvault` | `com.gullhassanmalik.bvonixvault` (manifest components fully qualified; Kotlin source package unchanged — cosmetic only, noted in manifest comment) |
| Version | 1.0 (code 1) | **1.0.0** (code 1) |
| Release optimization | R8 off (`optimization.enable=false`) | **On** |
| Signing | none | `keystore.properties` (gitignored) read in `app/build.gradle.kts`; `keystore.properties.example` added; unsigned if absent |
| App icon | default Android robot + green grid template | navy shield-with-keyhole adaptive icon (vector foreground/background), matching in-app branding |
| Accessibility consent | banner only | banner + explicit consent dialog before Settings; `isAccessibilityTool="false"` explicit |
| Cleartext | default | `usesCleartextTraffic="false"` explicit |
| Instrumented test | asserted example package | asserts new applicationId |
| Docs | README said "not release-ready" | `PRIVACY_POLICY.md`, `PLAY_STORE_LISTING.md`, this audit; README updated |
| Store assets | none | `store-assets/play-icon-512.png`, `store-assets/feature-graphic-1024x500.png` (generated from the new mark; replace with designed assets if desired) |

Note on legacy `mipmap-*/ic_launcher*.webp`: still the template robot, but
unreachable — minSdk 26 always uses the adaptive icon. Regenerate them in
Android Studio (Image Asset) when convenient; they were left untouched here
because the GitHub snapshot push used for this branch cannot carry binary
file replacements reliably.

targetSdk/compileSdk 37(.1), minSdk 26 — comfortably above Play's API 35+
requirement for new apps.

## UI/UX polish pass

The app already had a real design system; this pass verified and extended it
rather than replacing it.

**Before (already present, verified):** navy/teal brand palette with
light+dark schemes and custom success/warning/hero/icon-tile roles
(`ui/theme/Color.kt`), type scale 28/22/18/16/14/12 sp with nothing under
12 sp, radius scale 12/16/24, 52 dp primary buttons, 48 dp minimum touch
targets on interactive rows/buttons checked, skeleton loading, error states,
`EmptyState` component (88 dp icon disc + title + body + optional action),
onboarding with benefits list, home dashboard with greeting, navy
"Security overview" hero card, backup nudge, quick-access grid, vault
summary stats, empty-vault first-run banner + CTA, dark mode throughout
(system/light/dark setting), headings semantics, colour never the only
signal.

**Contrast (computed WCAG ratios):** body/secondary text 5.07:1 (light) and
7.15:1 (dark); primary button 5.47:1; hero accent on navy 9.38:1; hero
secondary text 9.9:1; warning/success containers 7.79:1 / 8.3:1. All pass
AA for text.

**After (this branch):**

- New launcher icon + Play icon/feature graphic in the same navy/teal shield
  identity (was: stock Android robot — the single most "unfinished-looking"
  element).
- Onboarding hero is now a navy→teal gradient (`heroGradientEnd` token added
  to `VaultColors`, light `Teal700`, dark deep teal, so white/mint hero icons
  keep contrast in both themes).
- Onboarding benefits fade/slide in on first composition (450 ms,
  `AnimatedVisibility`) — subtle, no layout shift, no security-flow impact.
- Accessibility consent dialog styled as a standard Material 3 dialog,
  consistent with existing dialogs.

**Screenshot-ready screens for the listing** (use dummy data; FLAG_SECURE
blocks screenshots by default — temporarily enable "allow screen capture" in
Settings, or use previews in `ui/preview/ScreenPreviews.kt`):
1. Onboarding ("Your data stays yours") — hero + benefits.
2. Home dashboard with a few records (security overview + quick access).
3. My Vault category/record list.
4. Photos & Videos grid with sample images.
5. Lock other apps screen (also reusable as declaration evidence).
6. Backup screen / encrypted-backup explainer.
7. Unlock screen with fingerprint prompt.
8. Dark-mode home (shows the dark theme is first-class).

## Build

Attempted in this sandbox: installed Temurin JDK 17 + 25 and Android SDK
(platform 37.1, build-tools 37.0.0) under `~/workspace/android-sdk`, Gradle
9.5.0. **Gradle could not run here**: every invocation, including
`gradle help` in an empty directory, fails with "Could not dispatch a message
to the daemon" (client↔daemon loopback socket reset; daemon log shows it
exiting as if interrupted). This is an environment limitation, not a project
error — it reproduces with JDK 17 and 25, daemon/no-daemon, detached
sessions. The Gradle wrapper also cannot download through the sandbox's
authenticated proxy (Java proxy-auth), so the distribution was fetched with
curl instead.

Static verification that did pass: `aapt2 compile` over all resources
(including the new icon vectors and accessibility-service XML), XML
well-formedness for all main-source XML, and consistency greps for the new
applicationId. **The Kotlin compile, unit tests, lint, and release bundle
still need one run in Android Studio / a normal CI machine** — expected to
be routine, but until then "builds green" is unproven. First commands to run:

```
./gradlew :app:testDebugUnitTest :app:lintRelease :app:bundleRelease
```

(with `keystore.properties` filled in for a signed bundle).

## Remaining — only Gul can do

1. Create upload keystore, fill `keystore.properties` (never commit either),
   build signed AAB, enrol in Play App Signing.
2. Run the Gradle commands above once; fix anything that surfaces (none
   expected beyond possible lint warnings).
3. Host `PRIVACY_POLICY.md` at a public URL; add a contact email (marked
   TODO in the file).
4. Play Console: listing text (draft ready), screenshots + feature graphic,
   Data safety (answers drafted), content rating (notes drafted), target
   audience 18+, app-access reviewer instructions (drafted).
5. Accessibility declaration form + demo video; photo/video permission
   declaration.
6. Decide final store title ("Secure Vault: Password & Media" vs a more
   distinctive brand) — generic names are crowded on Play.
7. Optional later: rename Kotlin source package from `com.example.*`,
   regenerate legacy mipmap webps, closed testing track before production
   (new personal developer accounts may require a closed test period first).
