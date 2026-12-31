# Destination Alarm

**Destination Alarm** is a native Android application built with Kotlin and Jetpack Compose for overnight bus, train, and metro travelers. It monitors distance and estimated arrival time in the background and wakes the user before or upon reaching a selected stop—without relying on paid mapping or geocoding APIs.

---

## Overview

Overnight travelers frequently miss stops due to sleeping through alarms, poor cellular connectivity in highway/rail corridors, or aggressive OS background restrictions. Destination Alarm addresses these challenges through:

- **Zero-cost open mapping & geocoding:** OpenStreetMap (`osmdroid`) and the Photon API (`photon.komoot.io`) for interactive map selection, autocomplete search, and reverse geocoding.
- **Offline-capable tracking:** Active destination coordinates and minimum-distance state are persisted locally, and all distance calculations use Android's offline `Location.distanceBetween`.
- **Battery-aware adaptive GPS polling:** Polling frequency scales automatically based on remaining distance to the destination.
- **Fail-safe wake-up behavior:** High-priority `USAGE_ALARM` audio, escalating vibration, earphone routing with speaker fallback, overshoot detection, and a lock-screen **Slide to Dismiss** UI.

---

## Architecture & Project Structure

The project follows a single-activity MVVM + Foreground Service architecture under `com.destinationalarm.app`:

```text
app/src/main/java/com/destinationalarm/app/
├── DestinationAlarmApp.kt            # Application entry point, osmdroid cache setup, notification channels
├── data/
│   ├── local/
│   │   ├── AppDatabase.kt            # Room database definition
│   │   ├── SavedStopDao.kt           # Queries for saved/recent stops (observe, upsert, rename, favorite, delete)
│   │   ├── SavedStopEntity.kt        # Saved stop schema (coordinates, radius, earphone/ETA preferences)
│   │   └── TrackingPreferences.kt    # SharedPreferences offline cache for active target & overshoot state
│   ├── model/
│   │   └── DestinationModels.kt      # Domain models (DestinationTarget, TrackingStatus, PollingTier, etc.)
│   ├── remote/
│   │   ├── PhotonApiService.kt       # Retrofit client for Photon search (/api/) & reverse (/reverse)
│   │   └── PhotonResponse.kt         # GeoJSON DTOs and category/subtitle mapper
│   └── repository/
│       └── DestinationRepository.kt  # Unified repository for Room, Photon API, and offline preferences
├── service/
│   ├── TrackingService.kt            # Foreground location service (START_STICKY) + battery monitor
│   ├── TrackingEvaluator.kt          # Pure-Kotlin distance, polling tier, ETA, and overshoot evaluator
│   ├── AlarmAudioController.kt       # USAGE_ALARM MediaPlayer, escalating vibration, headset routing
│   ├── NotificationHelper.kt         # Ongoing tracking, full-screen alarm, and low-battery notifications
│   └── TrackingStateHolder.kt        # Shared StateFlow bridging service telemetry and Compose UI
└── ui/
    ├── MainActivity.kt               # Splash overlay, navigation scaffold, permission & name dialogs
    ├── MainViewModel.kt              # UI state management, debounced search & reverse geocoding
    ├── alarm/
    │   └── AlarmActivity.kt          # Lock-screen wake activity with Slide-to-Dismiss gesture
    ├── components/
    │   ├── OsmdroidMapView.kt        # Jetpack Compose wrapper for osmdroid MapView & overlays
    │   └── PermissionHelper.kt       # Runtime permission, battery optimization, and full-screen intent checks
    ├── screens/
    │   ├── HomeScreen.kt             # Animated center-pin picker, search dropdown, and alarm controls
    │   └── SavedStopsScreen.kt       # Saved & recent stops list with 1-tap reuse and rename
    └── theme/
        └── Theme.kt                  # Pure Black (#000000) OLED Material 3 dark theme
```

---

## Core Behavior

### 1. Destination Selection
- **Autocomplete Search:** Queries `https://photon.komoot.io/api/?q=<query>&limit=5` with a 350 ms debounce after 2+ characters.
- **Center-Pin Map Picker:** Panning or zooming updates the target under a fixed center pin (with lift-on-drag animation) and resolves the street/landmark name via `https://photon.komoot.io/reverse`.
- **Saved Stops:** Confirmed destinations are stored in Room for 1-tap reuse, favoriting, and custom renaming.

### 2. Adaptive Background Polling
`TrackingService` runs with `foregroundServiceType="location"` and dynamically adjusts `FusedLocationProviderClient` intervals (with a native `LocationManager` fallback if Google Play Services is unavailable):

| Distance Remaining | Polling Interval | Location Priority |
| :--- | :--- | :--- |
| `> 20 km` | 5 minutes | `PRIORITY_BALANCED_POWER_ACCURACY` |
| `5 km – 20 km` | 1 minute | `PRIORITY_HIGH_ACCURACY` |
| `< 5 km` | 20 seconds | `PRIORITY_HIGH_ACCURACY` |

### 3. Alarm Triggers & Edge Cases
- **Radius Trigger:** Fires when distance enters the user-configured radius (`1.0 km` – `15.0 km`), filtering out coarse cell-tower jumps (`accuracy > 1000 m`).
- **ETA Trigger (Optional):** Fires when estimated arrival time drops below the configured lead time (`3` – `30` minutes) based on live speed.
- **Overshoot Detection:** Arms once within `max(radius * 1.5, 3.5 km)` and triggers an immediate max-volume alarm if accurate GPS fixes (`accuracy <= 250 m`) show two consecutive distance increases beyond `minDistanceSeen + 250 m`.
- **Audio & Vibration:** Uses `AudioAttributes.USAGE_ALARM` (`STREAM_ALARM`) with escalating volume and waveform vibration. When **Earphone-Only Mode** is enabled, audio routes to connected wired, USB, or Bluetooth/BLE headsets via `setPreferredDevice` (API 28+) and falls back to the speaker if disconnected.
- **Low Battery Alert:** Monitors `ACTION_BATTERY_CHANGED` and posts a high-priority alert if unplugged battery drops below `15%`.

---

## Tech Stack

- **Language & UI:** Kotlin 2.0, Jetpack Compose (Material 3), Coroutines & StateFlow
- **SDK Targets:** Min SDK 26 (Android 8.0), Target/Compile SDK 34 (Android 14)
- **Maps:** `org.osmdroid:osmdroid-android`
- **Networking:** Retrofit 2, OkHttp 4, Gson
- **Location:** Google Play Services Location (`FusedLocationProviderClient`) + Android `LocationManager`
- **Persistence:** Room (`ksp`), `SharedPreferences`

---

## Build & Testing

### Prerequisites
- JDK 17
- Android SDK Platform 34 & Build-Tools `34.0.0`

### Commands

```bash
# Run JVM unit tests (TrackingEvaluator & Photon GeoJSON parsing)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

The debug APK output is written to:
`app/build/outputs/apk/debug/app-debug.apk`

---

## Versioning & Releases

- **Current Version:** `v1.1.0` (`versionCode 2`, defined in `app/build.gradle.kts` and displayed on the launch splash screen and Saved & Recent Stops header).
- **Release History:** See [`CHANGELOG.md`](CHANGELOG.md) for version-by-version changes and Git tags (`v1.0.0`, `v1.1.0`).
