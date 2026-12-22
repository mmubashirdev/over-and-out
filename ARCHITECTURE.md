# Architecture

## Modules

- `:core` is pure Kotlin/JVM: packets, peers, the talk-button state machine, the receiver, room encryption and settings. It must not import Android APIs, so it is tested without a phone.
- `:app` depends on `:core` and holds everything that touches Android: microphone, speaker, network links, storage and the Compose UI.

## Overview

`RadioForegroundService` owns the radio. It keeps running when the screen is off. `MainActivity` starts it, binds to it, and attaches it to every ViewModel. ViewModels read its state flows and call its methods; screens only talk to their ViewModel.

```
Screens ── ViewModels ── RadioForegroundService
                           ├── AudioPipeline         microphone, speaker, talk button
                           │     ├── PttStateMachine   (core)
                           │     ├── RadioReceiver     (core) jitter buffer, squelch, scan, tones
                           │     └── RoomCipher        (core)
                           ├── TransportManager      all network links as one stream
                           │     ├── UdpMeshTransport      shared Wi-Fi or hotspot
                           │     ├── WifiDirectTransport   optional, off by default
                           │     ├── WifiAwareTransport    Android 10+ with hardware support
                           │     ├── LoRaBridgeTransport   paired Bluetooth bridge
                           │     ├── RelayPhoneTransport   removes copies, passes packets on
                           │     └── PeerTable (core)      who has been heard
                           ├── PeerRepository        heartbeat and presence
                           ├── SessionLogRepository  Room database
                           ├── SettingsRepository    DataStore
                           └── BatteryMonitor, LocationTracker, Haptics
```

There is no dependency-injection framework: the service creates its parts itself.

## How voice travels

1. Holding the talk button starts `AudioPipeline.startTransmit()`. It refuses when the channel is busy, a phone call is active, or the microphone is not allowed, and shows why.
2. A `START` packet goes out, then one `AUDIO` packet every 20 ms: 640 bytes of 16 kHz, 16-bit mono PCM. In a locked room the payload is encrypted.
3. `TransportManager` sends each packet on every link that is up. UDP sends it as multicast, as broadcast, and directly to each known phone, because routers differ in what they pass on.
4. The receiving phone drops duplicates, updates its peer list, and passes voice for its channel to `RadioReceiver`.
5. The jitter buffer puts packets in order and hides small gaps. The playout thread takes a frame every 20 ms.
6. `END` is sent three times so that a lost packet does not leave the channel open. The log then gets one entry for the whole transmission.

A phone may pass a packet on up to its hop limit (TTL). The sender and packet ID stay the same, so copies are recognised.

## Packet types

| Type | Purpose |
|---|---|
| `START`, `AUDIO`, `END` | One transmission |
| `PING`, `PONG` | Presence (callsign and optional location) and round-trip time |
| `CALL` | Call tone on one channel |
| `EMERGENCY` | Alert on or off; heard on every channel |
| `RELAY`, `ACK` | Reserved, not used |

Channels 1–11 are open. Channels 16–255 on the wire are locked rooms, derived from the room code.

LoRa is too slow for voice, so it carries only the small control packets.

## Screens

Each screen has a `*Screen.kt` (UI only), a `*ViewModel.kt` and an immutable `*UiState.kt`.

- Bottom bar: Radio, Map, Peers, Settings.
- From the menu: Session Log, Diagnostics, Mission Profiles, Emergency Alert.

ViewModels belong to the activity, not to a navigation entry, so the service is attached to the same instances the screens use. `OverAndOutNavHost` passes that owner explicitly; without it, screens would show a second, disconnected ViewModel.

## Testing

- `:core` tests cover the receiver, jitter buffer, encryption, peers and packets.
- `AppTest` runs the real activity, service and storage under Robolectric. Only the network and audio hardware are simulated (`FakeAir.kt`).
- `UdpMeshLoopbackTest` uses real sockets on the build machine.

Not covered by automated tests: real microphones and speakers, Wi-Fi Direct, Wi-Fi Aware and LoRa hardware.
