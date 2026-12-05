# HerSafety (`HavenSafety`)

**HerSafety** is a personal safety Android application built with Kotlin and Jetpack Compose, paired with a lightweight Python telemetry relay server and a live web tracker for guardians.

## Features

- **SOS Alert (`SosScreen`)**: Trigger, confirm, or cancel emergency SOS broadcasts via an in-app button or shake detection (`ShakeDetector`), with persistent foreground monitoring (`EmergencyForegroundService`).
- **Deterrent & Escape Tools**:
  - **Siren & Strobe**: Audible emergency siren (`SirenTool`) and camera flashlight strobe (`FlashlightTool`).
  - **Fake Incoming Call (`FakeCallActivity`)**: Full-screen simulated incoming call (supports lock-screen display) to help exit unsafe situations.
  - **Quick Helpline Dial**: One-tap emergency helpline dial (`112`).
- **Safe Map (`SafetyMapScreen`)**: OpenStreetMap-based safety map powered by `osmdroid` and Google Play Services Location.
- **Evidence Vault (`VaultScreen`)**: Records and stores audio evidence (`.m4a`) and incident logs with cloud sync (`CloudVaultRepository`).
- **Trusted Circle (`ContactsScreen`)**: Manage emergency contacts for SMS alerts and call dispatch.
- **Live Guardian Relay (`server/relay.py` & `web/tracker.html`)**: Streams real-time GPS coordinates, battery level, SOS status, and audio evidence to a live web dashboard, with configurable support in `CloudBackendManager` for a custom relay, Firebase Realtime Database, or Supabase.

## Tech Stack

- **Android App**: Kotlin `2.2.10`, Jetpack Compose (Material 3), Android Gradle Plugin `9.3.3`, Min SDK `26` / Target SDK `36`, Java `17`
- **Libraries**: Navigation Compose, Play Services Location, OSMDroid, DataStore Preferences, OkHttp
- **Relay Server**: Python 3 standard library (`http.server.ThreadingHTTPServer`)
- **Web Tracker**: Standalone HTML/JS dashboard ([web/tracker.html](web/tracker.html))

## Project Structure

```text
HavenSafety/
├── app/                     # Android application module (com.haven.safety / com.hersafety.app)
│   └── src/main/
│       ├── java/com/haven/safety/
│       │   ├── data/        # Models & repositories (Emergency, Incident, CloudBackendManager, CloudVault)
│       │   ├── feature/     # Compose UI screens & tools (SOS, Map, Vault, Contacts, FakeCall, Siren, Flashlight)
│       │   ├── service/     # EmergencyForegroundService & ShakeDetector
│       │   └── ui/          # MainActivity & Material 3 theme
│       └── res/             # Resources & strings
├── server/
│   └── relay.py             # Zero-dependency Python HTTP telemetry & audio evidence relay (port 8080)
├── web/
│   └── tracker.html         # Live guardian tracking dashboard
├── gradle/                  # Gradle wrapper & version catalog (libs.versions.toml)
├── build.gradle.kts
└── settings.gradle.kts
```

## Getting Started

### 1. Android App

1. Open the project in **Android Studio** (or ensure Android SDK is configured in `local.properties`).
2. Sync Gradle and build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
3. Run on a physical Android device or emulator (grant Location, SMS, Phone, Contacts, Microphone, Camera, and Notification permissions when prompted).

### 2. Telemetry Relay & Web Tracker (Optional)

Start the local Python relay server (listens on port `8080`):

```bash
python3 server/relay.py
```

- **Guardian Live Tracker**: `http://localhost:8080/tracker.html`
- **Android Emulator Endpoint**: `http://10.0.2.2:8080`
- **API Endpoints**:
  - `GET /api/ping` — health check
  - `GET / POST /api/telemetry` — read or submit live location, battery, and SOS status
  - `POST /api/upload` — upload `.m4a` audio evidence
  - `GET /evidence/<filename>` — stream uploaded audio evidence (supports HTTP `Range` requests)

> **Note:** To expose your local relay over HTTPS to a physical phone outside your LAN, configure a tunnel URL (e.g., Cloudflare Tunnel) or point `CloudBackendManager` to your hosted relay / Firebase / Supabase URL.
