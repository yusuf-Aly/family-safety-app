# Family Safety — Transparent Parental Control (v2)

## What's new in v2 (UI + live status)

- Polished navy/teal UI: cards, status chips (green ON / red ACTION NEEDED /
  amber warning), large tap targets, switch-style rule toggles.
- Home screen: Parent / Child mode cards + live protection summary
  (steps done, PIN, pairing, night lock, social minutes today).
- Parent flow fixed: first-time PIN creation (enter + confirm), then the
  dashboard stays fully locked/hidden until the correct PIN is entered;
  wrong PIN shows an error and is logged. Dashboard re-locks on exit.
- Rules: switch toggles that save immediately, night-lock start/end
  time pickers, daily-limit slider + stepper, Save button with confirmation.
- Child setup: step-by-step checklist with **live status** for Accessibility,
  Usage Access, Overlay, Device Admin, Location, Notifications, Battery
  exemption, VPN filter and Location service — each missing step shows a
  red warning and a button to the exact Android settings screen. A banner
  warns "Protection incomplete — X steps left". Status refreshes on resume.
- Prominent SOS button, website-filter and location start/stop with status,
  and Test buttons (open Instagram / open instagram.com) to verify blocking.
- Report in cards (social minutes, last location, blocked attempts, website
  domain names, alerts) with a Refresh button; refreshes on resume.
- Still visible/transparent, still no chat/message/notification content
  reading or recording, still no Firebase dependency required to compile.

Free parental-control app for a **minor child**, installed by a parent/guardian.
The app is **visible** on the child's phone. It does **not** hide itself, and it
does **not** read or record chats, messages, or notification content.

- **Package name (use this for Firebase registration): `com.nextgen.familysafety`**
- Min SDK 26, Target SDK 34, Kotlin, plain Android Views
- No factory reset needed. WhatsApp, browser (school work) and games keep working.
- Own system — no Family Link / Instagram supervision dependency.

## What v1 does

**Child phone**
- Pairing code entry (local placeholder until Firebase sync in v2)
- Permission checklist: Accessibility, Usage Access, Overlay, Device Admin,
  Notifications, Location, Battery exemption
- Blocks Instagram / Facebook / X / Twitter / Threads / Snapchat during
  night lock (default 23:00–06:00) or after the daily social limit
- Reels-only night mode flag: Instagram opens at night, but DM/story/call
  screens are blocked (best-effort UI-label detection; no message content)
- Local VPN DNS filter: blocks social + adult websites in **every** browser,
  including Incognito. Domain report = domain names only, no page content
- Location service (foreground), last location stored, geofence placeholder,
  SOS button that shares location
- Uninstall protection via Device Admin + Settings guard + parent PIN
- Boot receiver restarts the location service

**Parent mode (same app)**
- Parent PIN (stored SHA-256 hashed)
- Toggles: night lock, reels-only night, DM lock, story lock, call lock
- Daily social limit (minutes)
- Report: activity/blocked attempts, website domains, last location,
  queued alerts

## Build the APK on GitHub (free)

1. Create a GitHub repo (e.g. `family-safety-app`) and upload this folder's
   contents to the repo root (so `settings.gradle.kts` is at the top).
2. Push to `main`. The workflow `.github/workflows/build-apk.yml` runs
   automatically (or run it manually from the Actions tab).
3. Open the finished run → **Artifacts** → download
   `family-safety-debug-apk` → install `app-debug.apk` on the phones.

No Android Studio needed. Debug APK is for family testing; sign a release
build before wider distribution.

## Firebase (optional, v2 sync)

The app compiles and runs **without** `google-services.json`.
When ready for parent↔child sync (rules, alerts, location, instant commands):

1. Firebase Console → create project → Add Android app →
   package name **`com.nextgen.familysafety`**.
2. Download `google-services.json`, place it in `app/`
   (it is git-ignored — do not commit it to a public repo).
3. Add the google-services Gradle plugin + Firebase BOM dependencies.
4. Implement `SyncStub.kt` (Auth + Firestore + FCM). TODOs are marked there.

Firebase free (Spark) plan is enough for one family. No payment to
Android/WhatsApp is involved.

## Setup on the child's phone (parent does this, child present)

1. Install APK. Note: Android 13+ may block Accessibility for sideloaded
   apps — go to Settings → Apps → Family Safety → ⋮ → **Allow restricted
   settings**, then enable Accessibility.
2. Open app → set Parent PIN → "This is the Child's Phone".
3. Enter pairing code, then complete the 8-step permission checklist.
4. Keep the parent's Google account as the phone's main account so a
   factory reset hits FRP lock and the phone stays unusable until the
   parent signs in.
5. Optional strong step: revoke Instagram's microphone permission so
   Instagram calls carry no voice.

## Known limitations (honest list)

- **Safe Mode:** no parental app runs in Safe Mode. The gap is reported
  after normal restart.
- **Factory reset:** cannot be prevented with physical access; FRP lock
  (parent Google account) makes the reset phone unusable.
- **Instagram DM/story/call detection** is best-effort UI-label matching;
  Instagram updates can break it until the app is updated.
- **VPN filter:** another VPN/proxy or DNS-over-HTTPS in a browser can
  bypass DNS filtering; tamper alerts + app blocking are the backstop.
- **Location/data off:** cannot be physically prevented without Device
  Owner mode; the app alerts, keeps last location, and social rules keep
  running from local storage.
- Adult blocklist is a starter set — expand it from a maintained public
  family-filter list before release.

## Safety / misuse note

This is for a parent/guardian protecting a minor child, transparently.
Do not use it to monitor an adult. Chat/message content reading is
intentionally not implemented.
