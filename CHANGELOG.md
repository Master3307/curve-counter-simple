# Changelog

## 1.2.0 – 2026-12-22

**Two editions.** The store edition (Google Play, App Store) has 2 free rides, then a one-time
unlock bought in the app (Google Play Billing / StoreKit). The dev edition ("Curve Counter Dev",
GitHub Releases, Android) is free, keeps the test rides and installs next to the store app.

- The screen turns with the phone, with its own landscape layout: tabs on the right under the thumb,
  counters and start button side by side, ride cards next to each other, map with the curve info
  beside it. Settings → "Screen rotation" keeps it in portrait or landscape. On Android the system's
  back/home bar hides in landscape on phones; a swipe from the edge shows it.
- New big map: tap a ride's picture to open it full screen. Two large buttons go from curve to curve,
  a fixed panel shows everything about the curve in large text, "Whole ride" brings you back.
  Arrows show left and right, and a tap near a curve is enough. The small map in the details, which
  caught the finger while scrolling, is gone.
- Share: a preview of the picture with one big button comes first; the file is separate, so friends no
  longer get a file they can't open. "Save" on Android now really saves into the Documents folder.
  The picture has a new look that matches the app, light or dark like your setting. File types, expert
  options and app guides are folded away, and the view closes after sharing.
- Settings: the marker of the choice buttons slides to your choice, and the choices stand in one row or
  one column. "Show mountain picture" now says what it does.
- Android: four home screen widgets that look like the app: start button, current ride, last ride, all
  curves. They resize from one cell to the whole screen and show more the larger they are.
  Text is never cut off: it shrinks, wraps or makes room for the numbers. Settings →
  "Widgets" shows previews, adds them, and changes each one (colours, background, text size, what it shows).
- Rides: "Import ride" moved to the bottom, next to "Export all", so your rides come first.
- Help: answers slide open softly, and the questions are bigger to tap. New road icon for the Ride tab.
- Android: the number of open settings sits on the Help icon again, not below it.
- Android recorder: picking up the phone while standing no longer spoils the gyroscope calibration.
- KML/KMZ exports now also carry the app version and curve settings (KML `ExtendedData`).
  CSV import skips `#` comment lines above the header.
- Curves are counted much closer to the road: false curves on straight roads and one "curve" over
  several kilometres are gone, sharp corners are no longer missed. The GPS course now replaces the
  gyroscope, which turned with the phone in the hand. Saved rides are recounted.
- Store edition: export and share are greyed out until unlocked; old rides stay viewable and
  deletable; "Restore purchase" in Settings; test rides removed.
- System look: iOS-style tab bar and sheets on iPhone, Material 3 navigation bar on Android, status
  bar follows light / dark mode.
- License: PolyForm Strict 1.0.0 (source available, no redistribution, no store uploads by others).
- Privacy policy (PRIVACY.md) linked in Help → About; publishing checklist in docs/store/.
- Credit fixed: Mario Koppe.
- Curve detection: circling a car park at the end of a ride no longer counts as one huge curve
  (more than a full circle below 30 km/h is dropped). Saved rides are recounted.
- CI compiles the Android (both editions) and iOS code on every push.

## 1.1.0 – 2026-12-02

Curve detection (checked on 7 real rides recorded with 1.0.0)
- No more giant "curves" (600–4000°) at the end of rides: the gyroscope was counting the phone
  being handled (pocket, hand, walking to the door) and a gyro whose bias drifted on a straight.
  Gyro turning is now capped to what the distance moved allows, a gyro that turns far more than the
  road loses trust, and a curve of more than a full circle at walking pace is dropped.
  Saved rides are recounted automatically.

Fixes
- The ride showed up as two notifications on the phone. The extra copy for Wear OS watches is now
  off by default (Settings → "Show ride on a watch").
- After importing a file, opening the app again from Recents offered the same import again.

New
- Exported files (GPX, GeoJSON) contain the app version and the curve settings they were counted
  with (`<scc:app>` in the GPX metadata), for bug reports.
- Thanks to Mario Koppe in Help → About.
- Calmer ride details list.

## 1.0.0 – 2026-11-24

**New name: Curve Counter Simple** – new app ID (`com.korbi.curvecountersimple`) and a new signing
key, so it installs next to the old "Simple Curve Counter". Move your rides over with GPX export → import.

Curve detection (tuned and checked on real rides, see docs/curve-detection.md)
- Sharp 90° junction corners and U-turns are no longer thrown away as "GPS glitches".
- Slow turns count (bus at a junction, into a driveway or parking lot); a stop at a traffic light
  inside a curve no longer cancels it.
- No more curves from GPS jitter while standing; after a long stop, movement must be confirmed.
- Three sources fused with trust levels: GPS position, GPS direction of travel and the gyroscope
  ("invisible compass", works with the phone in a pocket or flat on the dash, calibrates itself).
- S-bends with a big and a small half are split; long even sweepers are not; lane changes,
  overtakes and bus bays are removed after the ride. Every curve gets a confidence.
- Saved rides are recounted automatically.

New
- Map for every ride (preview, full screen, zoom, tap curves or any point of the track).
- Routes: rides with the same start and end, variants for other roads, merging with a distance check.
- Export / import GPX, KML, KMZ, CSV, GeoJSON; share with a rendered map picture; expert options;
  guides for Strava, Garmin, Komoot, AllTrails, Google Maps / My Maps, Google Earth, Gaia GPS, Wahoo,
  Suunto, BMW, calimoto / Kurviger. Extra data from files (heart rate, waypoints …) is shown.
- Ride details: braking / acceleration, stops, phone holder, measured tilt, sensors used.
- Settings and Help are separate tabs; swipe between tabs; About section.
- Setup check with severity, "can I skip this?", more checks (location off, background restricted,
  power saving, phone-maker autostart); warning before a ride when something important is missing.
- New first start (welcome + language, green tick after each step).
- Battery modes (accurate / normal / saver); ride shown on Wear OS watches.
- Undo for every destructive action (delete, delete all, import, routes, sensitivity).
- New icon (always dark, Android 13 themed icon, iOS dark / tinted), calm mountain scenery,
  simpler German and English texts.

## 0.9.0 – 2026-11-19

**German first.** The app starts in German with km/h on every phone; English and miles can be
chosen under Help. Dates and times use European formats in both languages.

New
- First start: at most three screens (location, battery, notifications), one big button each.
- Summary card right after Stop; "Details" per ride: curves per 100 km, strength classes,
  every curve with angle, speed and approx. lean angle, strongest curve.
- Height meter: highest point, climb / descent, height profile (Android 14+: height above sea level).
- GPX: save one or all rides, import GPX files (button or "Share to / Open with" on Android);
  planned routes are counted too, duplicates are recognised.
- Help: the setup check shows the real Android states and every "Fix" opens exactly the right
  page (also Xiaomi, Huawei, Honor, OPPO/realme, vivo, Samsung); simpler step texts, finished
  steps get a ✓.
- Reminders: "Still want to ride?" after 30 min ready, "Forgot to stop?" after 60 min standing
  still (never ends a ride by itself), banner when there is no GPS.
- Calm animations (screens, dialogs, details, counters); off when the phone asks for less motion.

Better counting
- Wide motorway sweepers are counted (second detector pass).
- Curve speeds come from the curve itself (not from the straight after it); S-bends get the
  right size. Saved rides are recounted automatically.

Fixes
- "Delete all rides" during a running ride no longer leaves the recorder running.
- Buttons are at least 64 px high everywhere (gloves).

## 0.2.0 – 2026-11-19

- Android: rides are recorded by a native foreground service (GPS keeps running with the
  screen off, permanent notification with live counts and speed).
- Rides are never lost: every GPS fix is written to a log right away; if the app is killed
  mid-ride, the ride is rebuilt from that log on the next start.
- The ride screen says so in plain words when location isn't allowed or GPS is weak.
- Release APKs are signed with the project key (fix: the keystore path was resolved in the wrong folder).

## 0.1.0 – 2026-11-19

- Project placeholder: Vite + React + Capacitor 8 (Android + iOS), German / English.
- Curve detector (GPS, distance-resampled, S-bend aware, 3 sensitivity levels) with tests.
- Ride detection: manual start waits until you are really moving; experimental automatic mode.
- Ride stats: ride time, moving time, distance, average and top speed, speed per curve.
- Screens: Ride (huge left/right counters), My rides (delete + undo), Help (settings check,
  per-brand battery guides, settings).
- Build pipelines: APK → GitHub Release, iOS → TestFlight.
