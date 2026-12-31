# Changelog

All notable versions of **Destination Alarm** are documented here. Each release is tagged in Git (`vX.Y.Z`) and matches `versionName` / `versionCode` in `app/build.gradle.kts`.

## [1.1.0] (`versionCode 2`)
- **In-App Versioning:** Displays `v1.1.0` on the OLED logo splash screen and in the Saved & Recent Stops header.
- **Interactive Center-Pin Map Picker:** Animated center pin (lifts while dragging, drops on release) with live Photon reverse geocoding and a clean **Confirm Destination** step.
- **Live Autocomplete Search:** Debounced Photon API suggestions (`limit=5`) in a dark frosted-glass dropdown.
- **Stop Naming & Renaming:** Edit/rename icon (`Edit`) on both the Map & Alarm card and Saved & Recent Stops cards, synced with Room.
- **ETA Trigger Info Dialog:** Plain-language `"What is ETA Trigger?"` explanation via the info (`i`) icon.
- **Logo Splash Screen:** Pure-black OLED launch splash screen (`res/values-v31/themes.xml` + `LogoSplashOverlay`).

## [1.0.0] (`versionCode 1`)
- Initial release with `osmdroid` map, Photon place search, Room saved stops, adaptive foreground GPS tracking (`5m` / `1m` / `20s`), offline distance calculation, `USAGE_ALARM` audio + escalating vibration, Earphone-Only routing, ETA trigger, overshoot detection, low-battery alert, and lock-screen **Slide to Dismiss** alarm.
