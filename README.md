<p align="center">
  <img src="docs/assets/icon.png" alt="LauncherWallPanel Icon" width="140" />
</p>

<h1 align="center">LauncherWallPanel</h1>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Home%20Assistant-HACS%20Ready-41BDF5?style=flat-square&logo=homeassistant&logoColor=white" alt="Home Assistant HACS" />
  <img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT License" />
</p>

Ultra-lightweight **Android WallPanel / Launcher** app + **native Home Assistant (HACS) integration** with automatic **Zeroconf / mDNS** discovery.

Built specifically for turning older Android tablets (Android 8.0+ / API 26+, tested on Ghia Vector 3G Android 8.1.0) into fast, zero-bloat Home Assistant dashboards and digital photo frames.

## Highlights

- **Plug & Play Home Assistant Integration (HACS-ready)** — No MQTT broker or `configuration.yaml` editing required:
  - **Auto-discovery via Zeroconf (`_launcherwallpanel._tcp.local.`)** right inside *Settings → Devices & Services*.
  - Creates a native Home Assistant **Device** with:
    - **Switches:** Screen ON/OFF, Black Overlay, Camera Motion Detection
    - **Sliders (`number`):** Screen Brightness (`0–100%`), Motion Sensitivity (`1–100`)
    - **Button:** Reload Dashboard
    - **Sensors:** Battery %, Battery Temperature, Charge Type, Wi-Fi Signal (dBm), Current URL
    - **Binary Sensors:** Charging, Camera Motion, Camera Active
    - **Action:** `launcher_wallpanel.load_url`
- **Ultra-lightweight Android App (~3 MB):**
  - Immersive fullscreen WebView + optional Launcher (`HOME`) mode + auto-start on boot + automatic reconnect when HA restarts.
  - Instant screen off/lock via Device Admin (`lockNow()`) with pure-black overlay fallback, and instant wake (`setTurnScreenOn`) without PIN.
  - Native Camera2 front-camera motion detection at minimal YUV resolution (~600 ms sampling) to wake the screen on approach without overheating older tablets.
  - Hidden Settings menu: **5 quick taps** on the top-left corner.

## Installation

### 1. Android Tablet
Build or download the APK and install it on your tablet:

```powershell
.\gradlew.bat assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

Open **LauncherWallPanel**, tap **Configurar**, set your Home Assistant dashboard URL, and enable the optional permissions (**Device Admin** for instant screen off, **Write Settings** for brightness, and **Camera** for presence detection).

### 2. Home Assistant (HACS)
1. Open **HACS → Custom repositories**, add this repository URL (`https://github.com/DiegoDPD/LauncherWallPanel`) as category **Integration**, and download **LauncherWallPanel**.
2. Restart Home Assistant.
3. Your tablet will be **automatically discovered** under *Settings → Devices & Services* (or add it manually via **Add Integration → LauncherWallPanel**).

> Prefer manual YAML without HACS? See [docs/homeassistant_example.yaml](docs/homeassistant_example.yaml).

## Local HTTP API Reference

Default port: `8080` (optional `X-API-Key` / `Authorization: Bearer` header).

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/status` | Full JSON telemetry (battery, screen, brightness, Wi-Fi, camera motion, device metadata) |
| `POST` | `/screen/on` | Wake screen and bring dashboard to front |
| `POST` | `/screen/off` | Lock/turn off screen (Device Admin or black overlay fallback) |
| `POST` | `/brightness` | Set brightness `{"level": 0..100}` |
| `POST` | `/reload` | Reload current WebView page |
| `POST` | `/url` | Open dashboard URL `{"url": "http://...", "save": false}` |
| `POST` | `/overlay` | Toggle pure-black overlay `{"enabled": true}` |
| `POST` | `/motion` | Configure camera motion `{"enabled": true, "sensitivity": 50, "wake_screen": true}` |

## Transparency & Credits

This project was **conceived, directed, tested on real hardware, and is maintained by [@DiegoDPD](https://github.com/DiegoDPD)**, with the code implemented in collaboration with **Google Gemini**.

All product ideas, real-world requirements (lightweight Android 8.1 kiosk performance, instant Device Admin screen control, front-camera presence wake, battery protection workflow, and plug-and-play HACS Zeroconf integration), architecture direction, and hardware validation come from human guidance — using AI as an engineering copilot transparently.

## License

MIT License — see [LICENSE](LICENSE).

