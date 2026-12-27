# LauncherWallPanel

Ultra-lightweight Android WallPanel / Launcher kiosk app designed specifically for **Home Assistant** dashboards and dedicated photo frames on older Android tablets (Android 8.0+ / API 26+, tested for Ghia Vector 3G on Android 8.1.0).

## Features

- **Immersive Fullscreen WebView** with optional **Launcher (`HOME`)** role and auto-start on boot.
- **Auto-reconnect** when Home Assistant restarts or Wi-Fi drops.
- **Zero-dependency Local HTTP API** (default port `8080`, optional API key) for direct Home Assistant control and telemetry — no MQTT broker required:
  - `GET /status` — Battery level, charging state, charge type, battery temp, screen state, brightness, current URL, Wi-Fi RSSI, and camera motion state.
  - `POST /screen/on` — Instant screen wake (no PIN/pattern required).
  - `POST /screen/off` — Instant screen lock/off via Device Admin (falls back to pure-black overlay + minimum brightness).
  - `POST /brightness` — Set screen brightness `0–100` (`{"level": 50}`).
  - `POST /reload` — Reload current dashboard.
  - `POST /url` — Navigate to another dashboard (`{"url": "http://...", "save": false}`).
  - `POST /overlay` — Toggle pure-black screensaver overlay (`{"enabled": true}`).
  - `POST /motion` — Configure front-camera motion detection remotely.
- **Front-Camera Motion / Presence Detection** (Camera2 + low-res YUV luma differencing): wakes the screen when someone approaches and exposes `motion_detected` to Home Assistant.
- **Hidden Settings Menu**: tap the top-left corner **5 times** quickly to open settings.

## Home Assistant Integration

See [docs/homeassistant_example.yaml](docs/homeassistant_example.yaml) for ready-to-use `rest` sensors, `rest_command` actions, Sonoff battery-protection automations (20%–80%), and presence-based screen control.

## Build

Requires JDK 17+ (e.g. Android Studio JBR) and Android SDK 35:

```powershell
.\gradlew.bat assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`
