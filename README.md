# MAP – Live Location Tracker

**Tagline:** Explore. Track. Connect.

A privacy-first Android live location tracker built with Kotlin, Jetpack Compose, Leaflet.js, OpenStreetMap Nominatim search, Fused Location Provider GPS, Firebase Authentication (Google Sign-In via Credential Manager), and Cloud Firestore.

## Features Implemented
- **Branding & UI:** Clean White, Cobalt Blue (`#1259CF`), and Black palette, custom adaptive launcher icon (location pin with concentric GPS signal rings), local bundled Google Fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`), and adaptive `NavigationBar` / `NavigationRail`.
- **Exactly 4 Bottom Navigation Tabs:** `Home`, `Sharing`, `Friends`, `Profile`. Secondary pages (`Location History`, `Settings`, `Help & Support`, `About MAP`, `Privacy Policy`, `Logout`) live inside the Profile three-dot (`⋮`) menu.
- **Interactive Leaflet.js Map & 5 Map Modes:**
  1. Default Map — OpenStreetMap
  2. Satellite Map — Esri World Imagery
  3. Terrain Map — OpenTopoMap
  4. Dark Map — CARTO Dark Matter
  5. Cycling Map — CyclOSM
  Includes Nominatim place search, zoom controls, live compass rotation, GPS permission handling, tile-provider error warnings with retry, and offline fallback.
- **Live Location Sharing:** Start/stop voluntary foreground GPS sharing, selectable expiry (`15 min`, `1 hour`, `4 hours`, `24 hours`), cryptographically random 8-character Share Codes (`SecureRandom`), Share Link copying, WhatsApp/system sharing, and immediate terminal revocation enforced by Firestore security rules.
- **Friends:** Add friends via active 8-character Share Code with client-side rate-limit cooldown, live authorized status (`Live`, `Waiting for GPS`, `Stopped / Expired`), View on Map, and Remove Friend.
- **Opt-In Location History:** Off by default, manual saving of current GPS coordinates with embedded Leaflet map preview, delete individual records, and Clear All.
- **Security Rules & Tests:** Hardened `firestore.rules` with zero-trust owner isolation, immutable history, terminal share-code revocation, expiry checks (`request.time.toMillis()`), and no global user/code enumeration. Tested in `firestore.test.js` (`5/5` passing) and deployed.

## Important Environment Notes & Limitations
- **Authentication:** This Android build uses real **Firebase Authentication with Google Sign-In** (Jetpack Credential Manager). Phone Number SMS OTP verification is not provisioned automatically in this environment and is therefore not faked; you can optionally store a contact phone number (India `+91` default) in Profile or enable Firebase Phone Auth directly in the Firebase Console.
- **Database:** Uses **Cloud Firestore** (provisioned database ID stored in `app/src/main/res/values/firebase_applet_config.xml`) rather than Firebase Realtime Database for real-time snapshot streaming.
- **Foreground GPS:** Live GPS updates run while the app is open in the foreground (no background location permission requested).
- **Web App / Firebase Hosting:** This project targets the native Android Jetpack Compose runtime. To deploy a companion web client sharing the same Firebase project, add a Web app in the Firebase Console and deploy it via Firebase Hosting using the same Firestore schema and `firestore.rules`.
- **Testing Scope:** Firestore security rules were verified locally (`firestore.test.js`, 5/5 passed). Physical device/emulator runtime testing (GPS fix, live WhatsApp handoff, Google Sign-In account prompt, and network tile rendering) should be performed on a real Android device or emulator.
