# Architecture

## Module structure

```
:app    — Android application (Jetpack Compose UI, ViewModels, navigation)
:core   — Pure Kotlin/JVM module (no Android APIs; intended for domain logic)
```

`:app` does not yet depend on `:core`. The `:core` module has no implementation source files yet.  
The planned boundary: Android-specific UI and platform integration stay in `:app`; reusable domain logic (channel management, packet encoding, session state machines) will live in `:core` without importing Android APIs.

---

## UI layer structure (`:app`)

```
app.overandout.radio
├── MainActivity                   Single-activity host; calls setContent { OverAndOutTheme { AppScaffold() } }
│
└── ui/
    ├── theme/
    │   ├── Color.kt               Full tactical dark palette
    │   ├── Type.kt                OverAndOutTypography (Material 3 TextStyles)
    │   └── Theme.kt               OverAndOutTheme / darkColorScheme
    │
    ├── navigation/
    │   ├── Screen.kt              Sealed class with 8 route destinations
    │   ├── OverAndOutNavHost.kt   NavHost wiring all 8 screens
    │   └── AppScaffold.kt         Bottom nav bar (4 root tabs) + scaffold
    │
    ├── components/                Shared composables used across screens
    │   ├── OooTopBar.kt
    │   ├── SignalBars.kt
    │   ├── SectionCard.kt
    │   ├── SettingsRow.kt
    │   └── RadioTitleIcon.kt
    │
    └── screens/
        ├── radio/                 Screen 01 — Radio Main
        │   ├── RadioUiState.kt
        │   ├── RadioMainViewModel.kt
        │   ├── RadioMainScreen.kt
        │   └── components/
        │       ├── LcdDisplay.kt
        │       ├── PttButton.kt
        │       ├── ChannelSelector.kt
        │       ├── RadioControlButton.kt
        │       └── RadioStatusRow.kt
        │
        ├── map/                   Screen 02 — Squad Map
        │   ├── SquadMapUiState.kt
        │   ├── SquadMapViewModel.kt
        │   ├── SquadMapScreen.kt
        │   └── components/
        │       └── MapCanvas.kt
        │
        ├── peers/                 Screen 03 — Peers
        │   ├── PeersUiState.kt
        │   ├── PeersViewModel.kt
        │   ├── PeersScreen.kt
        │   └── components/
        │       └── PeerListItem.kt
        │
        ├── settings/              Screen 04 — Settings
        │   ├── SettingsUiState.kt
        │   ├── SettingsViewModel.kt
        │   └── SettingsScreen.kt
        │
        ├── sessionlog/            Screen 05 — Session Log
        │   ├── SessionLogUiState.kt
        │   ├── SessionLogViewModel.kt
        │   └── SessionLogScreen.kt
        │
        ├── diagnostics/           Screen 06 — Diagnostics
        │   ├── DiagnosticsUiState.kt
        │   ├── DiagnosticsViewModel.kt
        │   ├── DiagnosticsScreen.kt
        │   └── components/
        │       ├── LatencyChart.kt
        │       └── MetricChip.kt
        │
        ├── emergency/             Screen 07 — Emergency Alert
        │   ├── EmergencyAlertUiState.kt
        │   ├── EmergencyAlertViewModel.kt
        │   ├── EmergencyAlertScreen.kt
        │   └── components/
        │       └── CountdownRing.kt
        │
        └── mission/               Screen 08 — Mission Profiles
            ├── MissionProfilesUiState.kt
            ├── MissionProfilesViewModel.kt
            ├── MissionProfilesScreen.kt
            └── components/
                └── ProfileCard.kt
```

---

## Navigation flow

```
Android launcher
  → MainActivity
    → OverAndOutTheme
      → AppScaffold
          Bottom nav bar: Radio | Map | Peers | Settings
          └─ OverAndOutNavHost
               ├── radio          → RadioMainScreen
               │     └── (top bar) → session-log   → SessionLogScreen
               ├── map            → SquadMapScreen
               │     └── (action) → diagnostics     → DiagnosticsScreen
               ├── peers          → PeersScreen
               └── settings       → SettingsScreen
                     └── (action) → mission-profiles → MissionProfilesScreen
                                  → emergency-alert  → EmergencyAlertScreen
```

Secondary screens (Session Log, Diagnostics, Mission Profiles, Emergency Alert) navigate without the bottom bar.

---

## State management pattern

Every screen follows a strict three-layer model:

| Layer | Responsibility |
|---|---|
| `*UiState.kt` | Immutable `data class`; sealed enums for variants (e.g. `SquelchLevel`, `LogFilter`) |
| `*ViewModel.kt` | Holds `MutableStateFlow<UiState>`; exposes `StateFlow<UiState>`; mutates via `update {}` |
| `*Screen.kt` | Collects `uiState.collectAsState()`; calls ViewModel functions; no business logic |

Shared sub-composables accept only plain data parameters (not ViewModels), keeping them reusable and testable in isolation.

---

## Build configuration

| Property | Value |
|---|---|
| `compileSdk` | 36 |
| `minSdk` | 26 |
| `targetSdk` | 36 |
| Java source/target | 17 |
| Kotlin JVM target | 17 |
| Gradle | 9.5.0 |
| AGP | 8.13.x |
| JDK (host) | 25 |
| Compose BOM | 2025.10.00 |

Version catalog: `gradle/libs.versions.toml`

---

## Planned next-phase additions

```
:app
└── data/
    ├── repository/            Repository interfaces consumed by ViewModels
    ├── room/                  Room database, DAOs, entities (Session Log, Peers)
    ├── datastore/             DataStore-backed settings and mission profile persistence
    ├── transport/
    │   ├── wifi/              WifiP2pManager peer discovery + UDP voice packets
    │   └── bluetooth/         BLE advertising + GATT fallback
    └── audio/                 AudioRecord/AudioTrack PTT pipeline + background service
```

Keep all Android-dependent code in `:app`.  
Pure domain logic (packet encoding, channel state machine, session model) will migrate to `:core` once the transport interfaces are stable.
