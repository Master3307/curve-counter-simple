# Publishing: Google Play and App Store

What the code already does, and what only you can do in the two consoles. Work top to bottom.

## Editions

| Edition | Where | App ID | Paywall | Test rides |
| --- | --- | --- | --- | --- |
| **Store** | Google Play, App Store | `com.korbi.curvecountersimple` | 2 free rides, then the one-time unlock | no |
| **Dev** | GitHub Releases (Android APK) | `com.korbi.curvecountersimple.dev` | none | yes |

Both are built from the same code (Android product flavors `store` / `dev`; iOS has only the store
edition). The dev app is called "Curve Counter Dev" and installs next to the store app.

The in-app product is the same on both stores:

- **Product ID:** `unlock`
- **Type:** Google Play "one-time product" · App Store "Non-Consumable"
- **Price:** set in the consoles, not in the app (see [Prices](#prices)). The app shows the price the
  store gives it.

## Before you start (one time)

1. **Trader status (EU).** A paid app makes you a trader under the Digital Services Act. Both stores
   then show your **name, address, phone number and email** on the store page. Decide this first.
2. **Taxes / Gewerbe.** Selling an app is usually a commercial activity in Germany. Check Gewerbe and
   tax registration (Finanzamt or Steuerberater) before the first sale.
3. **Accounts.** Google Play Console (25 $ once), Apple Developer Program (99 $ per year). Both need
   your bank account and tax forms before paid apps or in-app purchases go live.
4. **Privacy policy URL:** <https://github.com/Master3307/curve-counter-simple/blob/master/PRIVACY.md>
   (fill in the TODO with your full name and postal address first).

## Google Play

1. **Create the app** (default language German, "App", "Free" – the app is free to download, the
   unlock is an in-app product).
2. **Upload** `CurveCounterSimple-vX.Y.Z.aab` from the GitHub release to **Testing → Internal
   testing**. Accept **Play App Signing**; your existing release key becomes the upload key.
3. **Monetize → Products → In-app products → Create:** ID `unlock`, name "Freischaltung / Unlock",
   price (see below), **Activate**.
4. **License testing** (Settings → License testing): add your Google account. Purchases by testers
   are free and refunded automatically. Install the app through the internal testing link (not the
   GitHub APK – Billing only works for apps installed from Play).
5. **App content** – answers that match the app:
   - **Ads:** no ads.
   - **Data safety:** **No data collected, no data shared.** Location and sensor data are only
     processed on the device (Google doesn't count that as "collected"); files leave the device only
     when the user shares them. Encryption in transit: yes (HTTPS map tiles).
   - **Location permissions declaration (background location):** core feature "Counts curves of a
     motorcycle / car ride while the screen is off or the phone is in a pocket". You need a short
     video (screen recording: start a ride, lock the phone, ride, unlock, curves counted).
   - **Foreground service:** type `location`, "records the GPS track of a ride the user started".
   - **`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`:** Play restricts this permission. Justification:
     "Some manufacturers kill the location service during a ride; the app asks once so the ride
     isn't cut off." If Play rejects it, remove the permission from `AndroidManifest.xml`; the app
     then only opens the battery settings page.
   - **Content rating:** questionnaire → no violence, no user content → rated for everyone.
   - **Target audience:** 18+ (vehicle drivers); not designed for children.
6. **Store listing:** texts and graphics below.
7. Promote internal → closed → production when it works. New personal developer accounts must run
   a **closed test with at least 12 testers for 14 days** before production.

## App Store (iPhone, iPad)

1. **App Store Connect → Apps → +:** bundle ID `com.korbi.curvecountersimple`, SKU
   `curvecountersimple`.
2. **In-App Purchases → +:** Non-Consumable, product ID `unlock`, reference name "Unlock", price
   (see below), display name + description in German and English, and a **review screenshot** of
   the unlock screen (`?shot=paywall&edition=store` in the screenshot tool, see below).
3. **Builds:** pushing a version tag runs `.github/workflows/testflight.yml` and uploads to
   TestFlight (secrets listed in that file).
4. **App Privacy:** "Data Not Collected" (nothing reaches you or a partner; map tiles go to
   OpenStreetMap only to display the map).
5. **App Review notes:** "Background location is used only while a ride the user started is being
   recorded, to count curves with the screen locked. The first 2 rides are free; the unlock is the
   non-consumable `unlock`. Demo: start a ride and walk/drive; or import a GPX file under Rides."
6. Add the in-app purchase to the version before **Submit for Review** (first IAP is reviewed with
   the app).

## Prices

You can't force exactly 2 € everywhere: each country pays in its own currency, EU prices include VAT
and US prices don't. What works:

- **Google Play:** set **1,99 € (or 2,00 €)** as default price, then *Set prices → Edit* and adjust
  countries by hand where the converted price looks odd (e.g. 1,99 $ US, 1,99 £ UK, 2 CHF).
- **App Store:** choose the **1,99 €** price point with Germany as base country. Apple fills the
  other countries with equivalent price points (e.g. 1,99 $). You can override single countries
  under *Price Schedule → Manual prices*.

## Store texts

**Name (≤ 30):** Curve Counter Simple

**Subtitle / short description**
- DE (≤ 80): Zählt deine Links- und Rechtskurven – einfach starten und losfahren.
- EN (≤ 80): Counts your left and right curves – just press start and ride.

Leave out the line about widgets in the App Store; they exist only on Android.

**Description (DE)**

> Wie kurvig war deine Tour? Curve Counter Simple zählt beim Motorrad-, Roller- oder Autofahren
> jede Links- und Rechtskurve – mit großen Knöpfen, die auch mit Handschuhen gehen.
>
> • Fahrt starten, Handy in die Tasche oder Halterung, losfahren
> • Zählt weiter bei gesperrtem Bildschirm
> • Karte jeder Fahrt mit allen Kurven, Höhenprofil, Tempo in Kurven
> • Strecken vergleichen: dieselbe Runde, mehrere Fahrten
> • Widgets für den Startbildschirm: Fahrt starten und Kurven sehen, ohne die App zu öffnen (nur Android)
> • Import und Export: GPX, KML, KMZ, CSV, GeoJSON
> • Deine Fahrten bleiben auf deinem Gerät. Kein Konto, keine Werbung, kein Abo
>
> Die ersten 2 Fahrten sind gratis. Danach schaltest du die App einmal frei.

**Description (EN)**

> How twisty was your ride? Curve Counter Simple counts every left and right curve on a motorcycle,
> scooter or car ride – with big buttons that work with gloves.
>
> • Press start, phone in your pocket or mount, ride off
> • Keeps counting with the screen locked
> • A map of every ride with all curves, height profile and speed in curves
> • Compare routes: the same loop, several rides
> • Home screen widgets: start a ride and see your curves without opening the app (Android only)
> • Import and export: GPX, KML, KMZ, CSV, GeoJSON
> • Your rides stay on your device. No account, no ads, no subscription
>
> The first 2 rides are free. After that, you unlock the app once.

**Keywords (App Store, ≤ 100):** Kurven,Motorrad,Kurvenzähler,Tour,GPS,Roller,curves,motorcycle,ride,counter

**Category:** Navigation (Play: Maps & Navigation) · **Content rating:** everyone / 4+

## Screenshots

`pnpm screenshots` photographs every screen (`docs/screenshots/`). Extra URL parameters:
`&platform=ios|android` for the platform look and `&edition=store` for the store edition; `shot=paywall`
shows the unlock screen. Stores need: Play ≥ 2 phone screenshots; App Store 6.9" iPhone
(1320 × 2868) and 13" iPad (2064 × 2752) – change `width`, `height` and `deviceScaleFactor` in `scripts/screenshots.mjs`.

## Testing on your iPad (from Linux)

iOS apps can only be built on a Mac, but GitHub's Macs do it for you. You don't need to connect the
iPad to your PC.

1. Join the Apple Developer Program and add the four secrets listed in `testflight.yml`.
2. Push a version tag (`pnpm release patch`). The TestFlight workflow builds and uploads the app.
3. App Store Connect → your app → **TestFlight** → *Internal Testing* → add yourself (your Apple ID).
4. On the iPad: install **TestFlight** from the App Store, sign in with the same Apple ID, open the
   invitation, tap **Install**.
5. Purchases in TestFlight use Apple's **sandbox**: you are asked to confirm, but nothing is charged.
   *Settings → App Store → Sandbox Account* (appears after the first test purchase) lets you
   manage the test account; to test the paywall again, delete the app and clear purchase history for
   the sandbox tester in App Store Connect.

GPS, background recording and the purchase work on the iPad. For curve counting, take it in the
car with location services on (iPads without cellular have no GPS chip and only use Wi-Fi
positioning – that's too coarse for curves; a cellular iPad works).
