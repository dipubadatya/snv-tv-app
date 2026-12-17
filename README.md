# SNV TV (`snv-tv-app`)

Cross-platform live TV streaming client designed for **Mobile**, **PC / Desktop**, and **Smart TVs (Android TV / Google TV / Firestick)** with full **D-pad / TV remote navigation**, low-latency live playback, and silent background playlist refresh.

---

## Features

- **Main TV Dashboard (Launcher Hub)**: MagentaTV-inspired dark studio launcher (`MainTvDashboardScreen`) with D-pad boundary clamping, smooth 60fps focus transitions, real-time clock, network status badge, and quick routing to Live TV, TV Shows, TV Guide, and Settings.
- **3-Column Live TV Experience**: Category sidebar (Recently Viewed, Favourites, All Channels, Languages, Genres), fast virtualized channel list (1-click preview, double-click / 2nd-OK fullscreen), and rich channel preview + now/next EPG pane.
- **Dual Playback Engine & Auto-Recovery**:
  - Primary **AndroidX Media3 / ExoPlayer (`1.5.1`)** supporting HLS, MPEG-TS, DASH, SmoothStreaming, RTSP, and RTMP with OkHttp networking and DNS-over-HTTPS (`DoH`).
  - Automatic **LibVLC (`3.6.0`)** fallback engine when streams require software/legacy container handling.
  - Tuned live buffer limits, back-buffer eviction (`10s`), dead-stall watchdog nudge/recovery, and automatic token/stream URL refresh on playback failure.
- **Silent Automatic Playlist & EPG Refresh**: Periodic background refresh keeps M3U, Xtream Codes, and Stalker Portal playlists, stream tokens, and XMLTV guides fresh without interrupting live video, resetting scroll/focus, or showing loading spinners.
- **Full TV Remote (D-Pad) Support**:
  - Up / Down channel zapping in fullscreen playback.
  - OK / Center quick channel list drawer without stopping playback.
  - Left / Right seek or category cycling and layered Back closing overlays cleanly.
- **Low-RAM & Thermal Optimization**: Adaptive `LoadControl` memory budget per device tier, pre-computed channel priority sorting, trimmed downsampled logo LRU caching, and periodic EPG SQLite pruning.

---

## Platform Support

| Platform | Support Status | Input & Display Notes |
| :--- | :--- | :--- |
| **Smart TV / Android TV / Firestick** | Supported (Primary) | Fixed 16:9 landscape launcher, Leanback support (`androidx.tv:tv-material`), full D-Pad & numeric channel tuning (`0-9`). |
| **Mobile (Android Phones & Tablets)** | Supported | Adaptive responsive Live TV layout, touch controls, PiP support, and mini-player. |
| **PC / Desktop (Android Subsystem / Wide Screen / ChromeOS / Emulator)** | Supported | Wide 3-column split desktop UI, mouse + keyboard arrow/Enter/Escape/Back shortcuts. |

---

## Tech Stack

- **Language & Compiler**: Kotlin `2.0.21`, Java `17`, KSP `2.0.21-1.0.26`
- **UI**: Jetpack Compose (`compose-bom:2024.11.00`), Material 3, Android TV Material (`1.0.0`), Coil (`2.7.0`)
- **Media & Streaming**: AndroidX Media3 (`1.5.1`), LibVLC (`3.6.0`)
- **Networking & Storage**: OkHttp (`4.12.0`), OkHttp DoH (`4.12.0`), Room (`2.6.1`), Kotlinx Serialization JSON (`1.7.3`), Tukaani XZ (`1.10`)
- **Build System**: Gradle `9.3.0`, Android Gradle Plugin `8.5.2` (`minSdk 24`, `targetSdk 35`, `compileSdk 35`)

---

## Setup Instructions

1. **Prerequisites**
   - Android Studio (Ladybug or newer) or JDK 17 + Android SDK (`Platform 35`, `Build-Tools 35`)

2. **Clone the repository**
   ```bash
   git clone https://github.com/dipubadatya/snv-tv-app.git
   cd snv-tv-app
   ```

3. **Configure local SDK & optional signing**
   - Open the project in Android Studio (it will auto-generate `local.properties` with your `sdk.dir`), or create `local.properties`:
     ```properties
     sdk.dir=/path/to/your/Android/Sdk
     ```
   - Never commit `local.properties`, `.env`, or any `*.jks` / `*.keystore` files.

4. **Build & Run**
   - Windows:
     ```powershell
     .\gradlew.bat :app:assembleDebug
     .\gradlew.bat :app:testDebugUnitTest
     ```
   - macOS / Linux:
     ```bash
     ./gradlew :app:assembleDebug
     ./gradlew :app:testDebugUnitTest
     ```

5. **Install on Android TV / Firestick / Phone via ADB**
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

---

## Screenshots

> _Screenshots coming soon._

| Dashboard Launcher | Live TV 3-Column View | Fullscreen Player & Quick Guide |
| :---: | :---: | :---: |
| _Placeholder_ | _Placeholder_ | _Placeholder_ |

---

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.
