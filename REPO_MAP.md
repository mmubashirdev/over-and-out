# Repository map

```
.
├── app/                                Android application module
│   ├── build.gradle.kts                AGP config: compileSdk 36, minSdk 26, jvmTarget 17
│   └── src/main/
│       ├── AndroidManifest.xml         Permissions + single-activity declaration
│       ├── res/drawable/               28 vector XML icons (see list below)
│       └── java/app/overandout/radio/
│           ├── MainActivity.kt         Single-activity host
│           └── ui/
│               ├── theme/
│               │   ├── Color.kt        Tactical dark palette + semantic colour tokens
│               │   ├── Type.kt         OverAndOutTypography (Material 3)
│               │   └── Theme.kt        OverAndOutTheme / darkColorScheme
│               ├── navigation/
│               │   ├── Screen.kt       Sealed class — 8 named routes
│               │   ├── OverAndOutNavHost.kt  NavHost for all screens
│               │   └── AppScaffold.kt  Bottom-nav scaffold (4 root tabs)
│               ├── components/         Shared composables
│               │   ├── OooTopBar.kt
│               │   ├── SignalBars.kt
│               │   ├── SectionCard.kt
│               │   ├── SettingsRow.kt
│               │   └── RadioTitleIcon.kt
│               └── screens/
│                   ├── radio/          Screen 01 — Radio Main
│                   │   ├── RadioUiState.kt
│                   │   ├── RadioMainViewModel.kt
│                   │   ├── RadioMainScreen.kt
│                   │   └── components/
│                   │       ├── LcdDisplay.kt
│                   │       ├── PttButton.kt         Press/release with scale+glow animation
│                   │       ├── ChannelSelector.kt   [<] Ch 03 ▾ [>] with real clickable
│                   │       ├── RadioControlButton.kt
│                   │       └── RadioStatusRow.kt    Squelch / TOT / Busy Lockout chips
│                   ├── map/            Screen 02 — Squad Map
│                   │   ├── SquadMapUiState.kt
│                   │   ├── SquadMapViewModel.kt
│                   │   ├── SquadMapScreen.kt        Zoom +/− buttons are clickable
│                   │   └── components/
│                   │       └── MapCanvas.kt         BoxWithConstraints fractional offsets
│                   ├── peers/          Screen 03 — Peers
│                   │   ├── PeersUiState.kt
│                   │   ├── PeersViewModel.kt
│                   │   ├── PeersScreen.kt
│                   │   └── components/
│                   │       └── PeerListItem.kt
│                   ├── settings/       Screen 04 — Settings
│                   │   ├── SettingsUiState.kt
│                   │   ├── SettingsViewModel.kt
│                   │   └── SettingsScreen.kt
│                   ├── sessionlog/     Screen 05 — Session Log
│                   │   ├── SessionLogUiState.kt
│                   │   ├── SessionLogViewModel.kt
│                   │   └── SessionLogScreen.kt
│                   ├── diagnostics/    Screen 06 — Diagnostics
│                   │   ├── DiagnosticsUiState.kt
│                   │   ├── DiagnosticsViewModel.kt
│                   │   ├── DiagnosticsScreen.kt
│                   │   └── components/
│                   │       ├── LatencyChart.kt      Canvas sparkline
│                   │       └── MetricChip.kt
│                   ├── emergency/      Screen 07 — Emergency Alert
│                   │   ├── EmergencyAlertUiState.kt
│                   │   ├── EmergencyAlertViewModel.kt  Live 30s countdown coroutine
│                   │   ├── EmergencyAlertScreen.kt     Gradient from real canvas size
│                   │   └── components/
│                   │       └── CountdownRing.kt     Canvas arc ring
│                   └── mission/        Screen 08 — Mission Profiles
│                       ├── MissionProfilesUiState.kt
│                       ├── MissionProfilesViewModel.kt
│                       ├── MissionProfilesScreen.kt
│                       └── components/
│                           └── ProfileCard.kt
│
├── core/                               Pure Kotlin/JVM module (no sources yet)
│   └── build.gradle.kts
│
├── design/
│   └── reference/
│       ├── images/                     8 PNG reference screen designs
│       │   └── over_and_out_screens_fixed/  Fixed-layout screen exports
│       └── README.md
│
├── docs/
│   ├── decisions/README.md             Architecture decision records (empty)
│   ├── diagrams/Walkie-Talkie.pdf      Class and sequence diagrams
│   └── reports/Over & Out.pdf          Semester project report
│
├── gradle/
│   ├── libs.versions.toml              Version catalog (AGP, Kotlin, Compose BOM, Room, Hilt…)
│   └── wrapper/                        Gradle 9.5.0 wrapper
│
├── .github/
│   ├── copilot-instructions.md
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── workflows/ci.yml                CI: assembleDebug
│
├── ARCHITECTURE.md                     Module structure and UI flow
├── CONTEXT.md                          Full project status (read this first)
├── README.md                           Build and run instructions
└── settings.gradle.kts                 Module declarations (:app, :core)
```

---

## Drawable icons (`app/src/main/res/drawable/`)

| File | Used for |
|---|---|
| `ic_nav_radio.xml` | Bottom nav — Radio tab |
| `ic_nav_map.xml` | Bottom nav — Map tab |
| `ic_nav_peers.xml` | Bottom nav — Peers tab |
| `ic_nav_settings.xml` | Bottom nav — Settings tab |
| `ic_radio_waves.xml` | Title bar icon (radio waves) |
| `ic_mic.xml` | PTT button microphone |
| `ic_lock.xml` | Lock / channel-lock control |
| `ic_headphones.xml` | Monitor / headphone control |
| `ic_call.xml` | Call control button |
| `ic_log.xml` | Session Log access |
| `ic_scan.xml` | Channel scan control |
| `ic_warning.xml` | Emergency alert icon |
| `ic_share.xml` | Share / broadcast action |
| `ic_delete.xml` | Delete / clear log |
| `ic_search.xml` | Search in peers |
| `ic_waveform.xml` | Audio waveform indicator |
| `ic_volume.xml` | Volume / audio settings |
| `ic_appearance.xml` | Theme / appearance settings |
| `ic_network.xml` | Network settings section |
| `ic_device.xml` | Device settings section |
| `ic_transport.xml` | Transport / location settings |
| `ic_helmet.xml` | Mission / squad profile |
| `ic_menu.xml` | Navigation drawer hamburger |
| `ic_settings.xml` | Settings gear |
| `ic_arrow_left.xml` | Channel decrement |
| `ic_arrow_right.xml` | Channel increment |
| `ic_arrow_up.xml` | Scroll / direction up |
| `ic_arrow_down.xml` | Scroll / direction down |
