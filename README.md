# Family Safety — Transparent Parental Control (v3)

## What's new in v3 (Firebase remote sync)

- **Real pairing:** Parent Dashboard → Remote Pairing → "Create pairing
  code" shows a 6-digit code. Enter it in Child Setup on the child's
  phone; wrong codes are rejected with a clear error.
- **Live remote rules:** every parent toggle / slider / time change pushes
  to Firestore and is applied on the child phone immediately via a
  snapshot listener (Block NOW, night lock + times, reels-only, DM /
  story / call locks, daily limit). "Push Rules to Child Phone" button
  re-sends on demand.
- **Child alerts + status:** blocked attempts and safety events from the
  child phone appear in the parent dashboard (latest 10), with child
  last-seen, location, social minutes today and protection steps done
  (status updates throttled to every 2 minutes).
- Firebase project `webdat-10b4c`, free Spark plan, Anonymous Auth +
  Firestore (asia-south1). Initialized manually with `FirebaseOptions`
  in `Sync.kt` — **no `google-services.json` or plugin needed**.
- Offline-safe: if Firebase is unreachable, both phones keep working
  from local rules/reports exactly like v2.
- Still visible/transparent; still no chat/message/notification content
  reading or recording. Only rules, alert types, location and usage
  minutes are synced.
- Honest limits: no FCM push yet, so live sync needs the app process
  alive on the child phone (the foreground location service normally
  keeps it alive; rules also re-apply on app open/boot). Firestore rules
  currently allow any authenticated (anonymous) user — the random
  familyId + pairing code secrecy is what protects a family, so do not
  share pairing codes publicly.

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
- Pairing code entry (real Firebase pairing since v3)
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

## Firebase (v3 remote sync)

Already configured — nothing to set up. The app initializes Firebase
manually in `Sync.kt` (project `webdat-10b4c`, Spark/free, Anonymous
Auth, Firestore in asia-south1). Firestore layout:

- `pairing/{code}` → `{ familyId, createdAt }`
- `families/{familyId}` → family doc
- `families/{familyId}/rules/current` → rule fields
- `families/{familyId}/status/childStatus` → last seen/location/usage
- `families/{familyId}/alerts/{id}` → `{ type, detail, timeMillis }`

No billing is enabled. If you fork this, create your own Firebase
project, enable Anonymous Auth + Firestore, and replace the config
values at the top of `Sync.kt`.

## Setup on the child's phone (parent does this, child present)

1. Install APK. Note: Android 13+ may block Accessibility for sideloaded
   apps — go to Settings → Apps → Family Safety → ⋮ → **Allow restricted
   settings**, then enable Accessibility.
2. Open app → set Parent PIN → "This is the Child's Phone".
3. Parent phone: Parent Dashboard → Remote Pairing → Create pairing code.
   Child phone: enter that code in Child Setup, then complete the
   9-step permission checklist.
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
