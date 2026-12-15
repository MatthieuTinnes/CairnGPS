<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="15%" alt="Logo CairnGPS" />
</p>
<h1 align="center">CairnGPS</h1>
<p align="center">
<b>Android app displaying</b> real-time GPS/GNSS information, with a gamification
layer (achievements, records, levels) to make it fun.
<br />
Get it now from <a href="https://github.com/MatthieuTinnes/CairnGPS/releases">Releases</a>
or on F-Droid and Google Play.
</p>
<p align="center">
  <a href="https://f-droid.org/packages/app.matthieu.cairngps/">
    <img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" height="90" alt="Get it on F-Droid" />
  </a>
  <a href="https://play.google.com/store/apps/details?id=app.matthieu.cairngps">
    <img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" height="90" alt="Get it on Google Play" />
  </a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/MatthieuTinnes/CairnGPS">
    <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" height="90" alt="Get it on Obtainium" />
  </a>
</p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="30%" alt="Position screen showing coordinates, speed, altitude and accuracy" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="30%" alt="3D globe and skyplot of satellites in view" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="30%" alt="Recorded track with altitude and speed profiles, and the logbook" />
</p>

## Features

- **Position**: GPS coordinates (decimal and DMS), altitude, speed,
  horizontal/vertical accuracy, real-time updates.
- **Compass**: magnetic and true heading (locally computed declination),
  navigation to a waypoint.
- **Satellites**: raw GNSS status (`GnssStatus`) — satellites in view/used,
  2D sky plot and 3D globe, constellation info (GPS, GLONASS, Galileo,
  BeiDou, QZSS, IRNSS).
- **Logbook**: waypoints (with icons) and recorded tracks (sessions),
  altitude and speed profiles, GPX export.
- **Track recording**: background tracking via a foreground service
  (distance, duration, average/max speed, elevation gain/loss).
- **Gamification**: unlockable achievements, personal records, levels based
  on accumulated XP.
- **Backup/restore**: export/import all app data into a single file.
- Light and dark themes, French and English.

## Tech stack

- **Kotlin** + **Jetpack Compose** (Material 3)
- **MVVM architecture**: `Repository` (data access) → `ViewModel`
  (state exposed via `StateFlow`) → `Composable` (display, no business logic)
- **Coroutines + Flow** for async operations
- **Room** (via KSP) for persisted business data (waypoints, tracks,
  achievements, records), **DataStore Preferences** for user settings
- **LocationManager / `GPS_PROVIDER`** — deliberately not FusedLocationProvider,
  since the app needs raw satellite data (`GnssStatus`)
- minSdk 26 · targetSdk 37 · compileSdk 37

## Requirements

- Recent Android Studio (AGP 9.3, Kotlin 2.4)
- JDK 17+ (the JBR bundled with Android Studio works)
- A device or emulator with a GPS chip to test location features
  (an emulator can simulate a mock position/route)

## Build

```bash
./gradlew assembleDebug
```

On Windows (PowerShell), make sure `JAVA_HOME` points to the Android Studio
JBR before calling `gradlew`:

```powershell
$env:JAVA_HOME = "<path to Android Studio>\jbr"
.\gradlew.bat assembleDebug
```

## Tests

```bash
./gradlew test
```

## Project structure

```
app/src/main/java/app/matthieu/cairngps/
├── data/         Repositories, Room entities, DAOs, data models
├── domain/       Pure business logic (geodesy, formatting, gamification)
├── service/      Foreground service for track recording
└── ui/           Compose screens and ViewModels, by feature
    ├── location/     Position screen (home)
    ├── compass/      Compass
    ├── satellites/   GNSS status, 3D globe, constellation info
    ├── history/      Logbook (waypoints, tracks)
    ├── waypoints/
    ├── gamification/ Achievements, records, levels
    ├── profile/      Profile hub
    ├── settings/
    └── permission/   Location permission request screen
```

The Room database (`AppDatabase`, file `cairn.db`) and the repositories are
instantiated once and exposed by `CairnApplication`.

## License

CairnGPS is free software, licensed under the
[GNU Affero General Public License v3.0](LICENSE) (`AGPL-3.0-only`).

The app contains no Google Play Services, no Firebase and no third-party
tracking: it relies solely on the Android platform APIs and on AndroidX
(Apache-2.0).

## Credits

Third-party data and assets used by the app:

- **[Natural Earth](https://www.naturalearthdata.com/)** — 1:110m cultural
  vector data (world landmasses), public domain.
- **[EGM96 geoid grid](https://earth-info.nga.mil/)** (NGA) — used for
  altitude correction, public domain.
- **[Roboto Mono](https://fonts.google.com/specimen/Roboto+Mono)** and
  **[Material Symbols](https://fonts.google.com/icons)** (Google) —
  licensed under [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

Tools used around the project:

- **[Roborazzi](https://github.com/takahirom/roborazzi)** with Robolectric —
  generates the store screenshots in `fastlane/metadata/android/*/images/`
  from the app's real screens (see [docs/store-screenshots.md](docs/store-screenshots.md)).
