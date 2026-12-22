# Repository map

```
.
├── core/src/main/kotlin/app/overandout/core/     Pure Kotlin radio logic
│   ├── Packet, PacketType, PacketCodec           Packet format
│   ├── PeerInfo, PeerTable                       Who is in range
│   ├── PttStateMachine                           Talk button, busy lockout, time limit
│   ├── RadioReceiver, JitterBuffer               Receiving, scanning, playout order
│   ├── RadioSounds                               Tones, hiss, voice filter
│   ├── RoomCipher                                Locked-room encryption
│   └── RadioSettings                             Settings and mission presets
│
├── app/src/main/java/app/overandout/radio/
│   ├── MainActivity                              Permissions, service binding
│   ├── data/
│   │   ├── RadioForegroundService                Owns the radio
│   │   ├── RoomChannels                          Room code to channel
│   │   ├── audio/AudioPipeline                   Microphone and speaker
│   │   ├── device/DeviceSensors                  Battery, location, vibration
│   │   ├── repository/                           Peers and session log (Room)
│   │   ├── settings/SettingsRepository           Saved settings (DataStore)
│   │   └── transport/                            UDP, Wi-Fi Direct, Wi-Fi Aware, LoRa, relay
│   └── ui/
│       ├── RadioServiceViewModel                 Base class of all ViewModels
│       ├── components/                           Shared composables
│       ├── navigation/                           Routes, bottom bar, menu, app-wide dialogs
│       ├── screens/<name>/                       Screen, ViewModel and UiState per screen
│       └── theme/                                Colours (two themes) and type
│
├── app/src/main/res/                             Icons, launcher icon, colours
├── app/src/test/, core/src/test/                 Unit and end-to-end tests
├── design/reference/                             Reference screen designs
├── docs/                                         Project report, diagrams, decisions
├── gradle/libs.versions.toml                     All dependency versions
├── .github/workflows/ci.yml                      CI checks
└── */detekt-baseline.xml, app/lint-baseline.xml  Accepted findings
```

Screens: `radio`, `map`, `peers`, `settings`, `sessionlog`, `diagnostics`, `emergency`, `mission`.
