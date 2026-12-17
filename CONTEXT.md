# Project context

Over & Out is a university Android project for an offline push-to-talk (PTT) radio application targeting Lahore Garrison University's internal network.  
The app is intended to work **fully offline** — no internet required — using the local Wi-Fi network, and eventually Bluetooth for areas where Wi-Fi does not reach.

---

## ⚠️ Handoff note for future sessions

**This note exists because the previous AI session hit its monthly token limit mid-work.**  
Before continuing any task, read this file and `ARCHITECTURE.md` and `REPO_MAP.md` in full.  
Always commit small changes to git frequently so progress is not lost.

---

## Current status — 2026-12-17

### Phase completed: PTT audio pipeline + transport layer

The build compiles cleanly (`./gradlew assembleDebug` + `testDebugUnitTest` → `BUILD SUCCESSFUL`).  
The push-to-talk loop is wired end-to-end: PTT press → `AudioRecord` (16 kHz/16-bit/mono, 20 ms frames) → `Packet` (AUDIO) → `TransportManager` → peers' `AudioTrack` playback.  Real radio transport (Wi-Fi Direct P2P, UDP multicast/broadcast mesh with TTL relay, Bluetooth LoRa bridge, Wi-Fi Aware/NAN discovery, phone-relay store-and-forward) is implemented in `data/transport/`.

There are also uncommitted UI changes in progress (nav reorder to Radio/Map/Peers/Settings, radio screen header redesign) — not part of the PTT commit.

### What is fully implemented

#### Foundation
- `ui/theme/Color.kt` — full tactical dark palette (background, surface levels, neon green PTT, LCD colours, alert red, peer blue, range ring green)
- `ui/theme/Type.kt` — `OverAndOutTypography` with all Material 3 text styles set
- `ui/theme/Theme.kt` — `OverAndOutTheme` / `darkColorScheme` wired to the palette
- `ui/navigation/Screen.kt` — sealed class with all 8 route destinations
- `ui/navigation/OverAndOutNavHost.kt` — `NavHost` composable wiring all screens
- `ui/navigation/AppScaffold.kt` — bottom-nav bar (Radio / Map / Peers / Settings) + scaffold; secondary screens navigate without the bar

#### Shared components (`ui/components/`)
- `OooTopBar` — reusable `TopAppBar` with optional back arrow and action slots
- `SignalBars` — 1–5 bar signal strength indicator (Canvas-drawn)
- `SectionCard` — labelled card with optional icon for settings groups
- `SettingsRow` — toggle row (Switch), drill-down row (chevron), or info row
- `RadioTitleIcon` — the radio-waves icon used in every top bar

#### Screen 01 — Radio Main (`ui/screens/radio/`)
- `RadioUiState.kt` + `RadioMainViewModel.kt` — channel (1–11), PTT state, Scan/Lock/Monitor flags, squelch level, TOT, busy lockout
- `components/LcdDisplay.kt` — green LCD panel showing channel number, name, signal bars, lock/scan/monitoring indicators
- `components/PttButton.kt` — 140 dp circular button; `detectTapGestures` for press/release; animates scale + colour + glow ring; shadow placed before clip/background so it renders correctly
- `components/ChannelSelector.kt` — `[<] Channel 03 ▾ [>]` row; arrow buttons are `CircleShape` boxes with real `clickable` modifier; fills width via `Arrangement.Center`
- `components/RadioControlButton.kt` — small labelled icon button used for Scan, Lock, Monitor, Headphones, Call, Log
- `components/RadioStatusRow.kt` — three equal-weight `StatusChip`s for Squelch / TOT / Busy Lockout; each chip is tappable

#### Screen 02 — Squad Map (`ui/screens/map/`)
- `SquadMapUiState.kt` + `SquadMapViewModel.kt`
- `components/MapCanvas.kt` — `BoxWithConstraints` resolves actual layout size; range rings drawn on `Canvas` as 3 concentric translucent circles; peer markers positioned via `Modifier.offset(x = canvasWidthDp * peer.offsetX, y = canvasHeightDp * peer.offsetY)` — no hardcoded pixel values, scales on every screen density
- `SquadMapScreen.kt` — tab row (Squad Map / Signal Heatmap), full-bleed map area, compass button, **working** zoom +/− buttons (`clickable` applied), squad info card at bottom

#### Screen 03 — Peers (`ui/screens/peers/`)
- `PeersUiState.kt` + `PeersViewModel.kt`
- `components/PeerListItem.kt` — avatar initial, callsign, role, signal bars, online/last-seen badge
- `PeersScreen.kt` — Peers / Squad tab row, online member list, last-seen list, Radio Check stub button

#### Screen 04 — Settings (`ui/screens/settings/`)
- `SettingsUiState.kt` + `SettingsViewModel.kt`
- `SettingsScreen.kt` — scrollable sections (Radio, Audio, Appearance, Network & Transport, Device, Transport) built with `SectionCard` + `SettingsRow`; toggles are live (Channel Scan, Busy Lockout, Voice Filter, Vibration, Phone Relay, Wi-Fi Aware); Cue Volume has a live `Slider`; Network & Transport shows current Wi-Fi SSID, Wi-Fi Aware status, and Phone Relay toggle

#### Screen 05 — Session Log (`ui/screens/sessionlog/`)
- `SessionLogUiState.kt` + `SessionLogViewModel.kt`
- `SessionLogScreen.kt` — All / Transmit / Receive filter tabs; `LazyColumn` log entries with TX↑ / RX↓ / ALERT direction badges; Clear Log action; emergency entries shown in red

#### Screen 06 — Diagnostics (`ui/screens/diagnostics/`)
- `DiagnosticsUiState.kt` + `DiagnosticsViewModel.kt`
- `components/LatencyChart.kt` — Canvas sparkline chart of latency samples with filled-area gradient
- `components/MetricChip.kt` — small chip showing a metric value and label
- `DiagnosticsScreen.kt` — network status (connected dot, type, packet loss, jitter, latency), device info, transport info, latency chart

#### Screen 07 — Emergency Alert (`ui/screens/emergency/`)
- `EmergencyAlertUiState.kt` + `EmergencyAlertViewModel.kt` — live 30-second countdown driven by a `viewModelScope` coroutine; `onAlertExpired` callback auto-navigates when timer hits 0; `cancelAlert()` stops the coroutine
- `components/CountdownRing.kt` — Canvas arc ring; sweep angle decreases as countdown runs
- `EmergencyAlertScreen.kt` — radial gradient centre computed from actual canvas size (`size.width * 0.5f`, `size.height * 0.3f`); hazard stripes drawn only on a 40 dp top banner, not the full screen; Cancel button wired to both ViewModel and navigation

#### Screen 08 — Mission Profiles (`ui/screens/mission/`)
- `MissionProfilesUiState.kt` + `MissionProfilesViewModel.kt`
- `components/ProfileCard.kt` — tappable card with green selection highlight, profile name, description; active profile shows filled circle indicator
- `MissionProfilesScreen.kt` — scrollable list of preset profiles (Emergency, Patrol, Stealth, Training), animated feature-list expand/collapse, Apply button

#### Drawables (`res/drawable/`)
28 vector XML icons: `ic_nav_radio`, `ic_nav_map`, `ic_nav_peers`, `ic_nav_settings`, `ic_radio_waves`, `ic_mic`, `ic_lock`, `ic_headphones`, `ic_call`, `ic_log`, `ic_scan`, `ic_warning`, `ic_share`, `ic_delete`, `ic_search`, `ic_waveform`, `ic_volume`, `ic_appearance`, `ic_network`, `ic_device`, `ic_transport`, `ic_helmet`, `ic_menu`, `ic_settings`, `ic_arrow_left`, `ic_arrow_right`, `ic_arrow_up`, `ic_arrow_down`

#### Manifest (`AndroidManifest.xml`)
Permissions declared: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`, `CHANGE_WIFI_STATE`, `CHANGE_NETWORK_STATE`, `ACCESS_FINE_LOCATION`, `NEARBY_WIFI_DEVICES` (neverForLocation), `BLUETOOTH` (≤30), `BLUETOOTH_ADMIN` (≤30), `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `VIBRATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`

#### Build configuration
- `app/build.gradle.kts` — `compileSdk 36`, `minSdk 26`, `targetSdk 36`, `jvmTarget = "17"`, `kotlinOptions { jvmTarget = "17" }` (fixes JVM/Kotlin target mismatch warning)
- `gradle/libs.versions.toml` — Compose BOM 2025.10.00, Navigation 2.9.0, Lifecycle 2.9.1; Room, DataStore, Hilt entries ready for the next phase

---

## What is NOT implemented yet (next phase)

| Area | Work needed |
|---|---|
| Audio / PTT | Done: `AudioPipeline` + `RadioForegroundService`; remaining — hardware testing on real devices, VAD/squelch gating, PTT keying packets |
| Transport layer | Done: `TransportManager` + Wi-Fi Direct / UDP mesh / relay / LoRa / Wi-Fi Aware; remaining — field-test AP-isolation behaviour, adaptive bitrate |
| Bluetooth fallback | Done: `LoRaBridgeTransport` (SPP); needs a paired LoRa bridge device address in Settings to activate |
| Persistence | Room database for session log; DataStore for settings and mission profiles (deps declared, not wired) |
| Real map | Replace the placeholder `Box` with an OSMDroid `MapView` using an offline LGU campus tile file |
| Peer discovery | UDP-mesh PING/PONG heartbeat works; Wi-Fi Direct `WifiP2pManager` discovery implemented but needs on-device validation |
| Dependency injection | Hilt wiring for repositories into ViewModels |
| Testing | Unit tests exist for ViewModels + core packets; add transport/instrumented tests |

---

## Technology stack

| Layer | Library / Tool |
|---|---|
| Language | Kotlin 2.2.x |
| UI | Jetpack Compose + Material 3 (BOM 2025.10.00) |
| Navigation | Navigation Compose 2.9.0 |
| State | ViewModel + StateFlow (Kotlin coroutines) |
| Build | Gradle 9.5, Android Gradle Plugin 8.13.x, JDK 25 (host), JVM 17 (bytecode) |
| Future | Room, DataStore, Hilt, OSMDroid |

---

## Architecture pattern

Each screen follows a strict three-layer split:

```
Screen.kt          ← composable only; calls ViewModel functions, reads UiState
  ↕
ViewModel.kt       ← holds and mutates UiState via MutableStateFlow; no Android UI imports
  ↕
UiState.kt         ← immutable data class; sealed enums for variants
```

Shared/reusable composables live in `ui/components/`.  
Screen-specific sub-composables live in `ui/screens/<screen>/components/`.  
No business logic bleeds into composables. No Android platform code in ViewModels yet (will be injected via Repository interfaces).

---

## Working guidance for the next session

1. CI (`.github/workflows/ci.yml`) runs `./gradlew ktlintCheck detekt test assembleDebug` — all four must pass before pushing. ktlint is enforced repo-wide (`.editorconfig` allows PascalCase `@Composable` names); detekt uses `detekt-baseline.xml` per module for pre-existing issues — regenerate with `./gradlew detektBaseline` only when intentionally accepting new debt.
2. Run `./gradlew assembleDebug` first to confirm the build is green before touching anything.
2. Commit after every logical unit of work: `git add -A && git commit -m "..."`.
3. The ViewModel stub comments (`// TODO: inject Repository`) mark every injection point for the transport and persistence layers.
4. When adding Room, create a `:data` module or add Room to `:core` — keep Android-specific Room annotations out of `:core` if it stays pure JVM.
5. OSMDroid map tile file for LGU campus goes in `app/src/main/assets/` and is loaded via `OfflineTileProvider`.
6. Never add credentials, signing keys, or local SDK paths to git.

See [ARCHITECTURE.md](./ARCHITECTURE.md) for module relationships and [REPO_MAP.md](./REPO_MAP.md) for a full file listing.
