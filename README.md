<p align="center">
  <img src="docs/screenshots/banner.png" alt="HomeTV Banner" width="520" />
</p>

<h1 align="center">HomeTV</h1>

<p align="center">
  A fast, 10-foot, TV-remote-friendly <strong>Android TV</strong> dashboard for <strong>Home Assistant</strong>.<br/>
  Built with Kotlin, Jetpack Compose, and <code>androidx.tv:tv-material</code>.
</p>

<p align="center">
  <img src="https://github.com/roieeedouek/hometv/actions/workflows/android-ci.yml/badge.svg" alt="Android CI" />
  <img src="https://img.shields.io/badge/Platform-Android%20TV%20(API%2026%2B)-38BDF8?style=flat-square&logo=android" alt="Android TV" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20for%20TV-0284C7?style=flat-square&logo=jetpackcompose" alt="Compose for TV" />
  <img src="https://img.shields.io/badge/Home%20Assistant-WebSocket%20%2B%20REST-41BDF5?style=flat-square&logo=homeassistant" alt="Home Assistant" />
</p>

---

## Screenshots

### Living Room Dashboard
Hero AC card with inline temperature & power controls, glowing active light tiles, live outdoor temperature, and one-click room actions (`Lights Off`, `ACs Off`).

<img src="docs/screenshots/living-room.png" alt="HomeTV Living Room Dashboard" width="100%" />

### House Controls & Built-In Customizer

| House Tab (Shutters, Vacuum, Switches, Scripts) | Customize Screen (On-TV Entity & Tab Manager) |
| :---: | :---: |
| <img src="docs/screenshots/house.png" alt="House Tab" /> | <img src="docs/screenshots/customize.png" alt="Customize Screen" /> |

---

## Features

- **10-Foot Tabbed Navigation** — Designed for couch viewing on 1080p/4K TVs with clear D-pad focus rings, dark living-room contrast, and zero dead-ends.
- **Tactile Climate Hero Cards** — Inline `-` / `+` temperature steppers, quick `On`/`Off`, plus a full modal for HVAC modes (`Cool`, `Heat`, `Dry`, `Fan`, `Auto`, `Off`) and fan speeds.
- **Instant Entity Controls** — Optimistic toggle for lights & switches, shutter position bars & `Open / Stop / Close / 0–100%` modal, vacuum controls (`Start`, `Pause`, `Dock`, `Locate`), scripts, scenes, and media players.
- **Fast & Lightweight (~2.2 MB Release APK)** — Local state caching for sub-second cold starts, pre-warmed zero-rebuild tab switching, and sensor-tick throttling so high-frequency Home Assistant sensors never lag D-pad scrolling.
- **Auto-Discovery Out of the Box** — Discovers Home Assistant servers on your local network via mDNS (`_home-assistant._tcp.`) and automatically generates room, Climate, Lights, and House tabs + ambient outdoor temperature from your live entities on first launch.
- **Two Ways to Customize What's Shown**:
  - **On the TV**: Click the top-right **Settings gear** or **Edit Tab** to add/reorder/delete tabs and toggle entities with Type & Room filters.
  - **From Phone or PC**: Open **Settings → Phone / PC Setup** and scan the QR code (`http://<tv-ip>:8765`) to edit tabs, search all Home Assistant entities, or update credentials from any browser on your network.

---

## Remote Control Shortcuts

| Remote Key | Action |
| :--- | :--- |
| **D-Pad Left / Right / Up / Down** | Navigate tabs, cards, and inline AC buttons |
| **OK / Select** | Toggle light/switch, run script, or open AC / Shutter / Vacuum controls |
| **Hold OK (Long Press)** | Open brightness & color-temperature controls for dimmable lights |
| **Channel Up / Down** | Cycle through your home tabs from anywhere |
| **Back** | Close control overlays or exit Customize back to your dashboard |

---

## Quick Start

### Prerequisites
- JDK 17+
- Android SDK (API 35)
- `adb` for installing to your Android TV
- A Home Assistant **Long-Lived Access Token** (*Home Assistant → Profile → Security → Long-lived access tokens*)

### 1. Configure `local.properties` *(optional — can also be configured in-app or via web UI)*
Create `local.properties` in the repo root (gitignored):

```properties
sdk.dir=/path/to/Android/Sdk
HA_DEFAULT_URL=https://your-home-assistant:8123
HA_DEFAULT_TOKEN=your_long_lived_access_token
```

### 2. Build & Test
```bash
./gradlew testDebugUnitTest assembleRelease
```
The R8-optimized APK is generated at `app/build/outputs/apk/release/app-release.apk`.

### 3. Install on Your Android TV via ADB
Enable **USB debugging** on your TV (*Settings → Device Preferences → Developer options*), then:

```bash
adb connect <tv-ip>:5555
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell cmd package compile -m speed -f com.douek.hometv
adb shell am start -n com.douek.hometv/.MainActivity
```

---

## Phone / PC Web Configurator

While HomeTV is running on your TV, it hosts a lightweight local setup page on port **`8765`**:

1. Click the **Settings gear** in the top-right corner of HomeTV.
2. Select **Phone / PC Setup** to view the URL and scannable QR code (e.g. `http://192.168.1.50:8765`).
3. Create or reorder tabs, search/filter all Home Assistant entities by area or type, and click **Save to TV** — changes apply immediately without restarting the app.

---

## 1-Button Remote Launch from Any App (Sony Bravia / Android TV)

Want to open HomeTV in under a second while watching TV, YouTube, or Kodi?

1. Install **Button Mapper** or **tvQuickActions** from the Google Play Store on your TV and enable its Accessibility Service.
2. Add a spare button on your remote (for example, a **Color button** — Red/Green/Yellow/Blue — or **HELP** / **Long-press Home**).
3. Set its action to **Launch Application → HomeTV** (`com.douek.hometv/.MainActivity`).
4. Press **Back** inside HomeTV when you're done to jump right back to what you were watching.

---

## CI & Automated Releases

Every push to `main` runs unit tests and builds an R8-optimized `HomeTV.apk` artifact via [android-ci.yml](.github/workflows/android-ci.yml).

To cut a GitHub Release with a downloadable APK attached:

```bash
git tag v1.0.0
git push origin v1.0.0
```

*(Optional: add `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` in GitHub Repository Secrets to sign CI releases with a persistent keystore.)*

---

## Project Structure

| Path | Purpose |
| :--- | :--- |
| `app/src/main/java/com/douek/hometv/MainActivity.kt` | TV activity, top-level navigation, Channel Up/Down tab shortcuts |
| `data/HomeAssistantClient.kt` | WebSocket live sync, REST fallback, area/device registry, instant disk cache |
| `data/ConfigRepository.kt` | Atomic JSON persistence for tabs, entity lists, and preferences |
| `data/LocalConfigServer.kt` | Embedded LAN HTTP configurator (`:8765`) for phone/PC setup |
| `ui/HomeTvViewModel.kt` | Scoped `StateFlow` state, optimistic toggles, climate/cover/light/vacuum actions |
| `ui/screens/DashboardScreen.kt` | 4-column adaptive TV grid with 2-column Climate Hero cards & room actions |
| `ui/screens/SettingsScreen.kt` | Remote-friendly tab/entity customizer, QR web setup, and connection settings |
| `ui/components/` | `TopBar`, `EntityCards`, `ControlDialogs`, and `QrCodeView` |
