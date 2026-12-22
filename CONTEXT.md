# Project context

Over & Out is a university Android project: an offline push-to-talk radio for Lahore Garrison University's campus. It must work without internet.

Read this file, then [ARCHITECTURE.md](./ARCHITECTURE.md), then [REPO_MAP.md](./REPO_MAP.md).

## Status — 2026-12-23

All eight screens are connected to the live radio; none show sample data. The full CI task set passes, but this version has not yet been tried on real phones.

| Area | State |
|---|---|
| Voice, channels, scan, call tone, emergency | Done, tested with simulated audio and network |
| Locked rooms | Done, AES-GCM encryption |
| Shared Wi-Fi and hotspot (UDP) | Done, tested over real sockets on a computer |
| Wi-Fi Direct, Wi-Fi Aware, LoRa bridge | Written, **never run on hardware** |
| Settings and session log | Saved on the phone (DataStore and Room) |
| Squad map | Radar view; needs location sharing on both phones |

## Known limits

- Voice is uncompressed PCM, about 256 kbit/s before the extra copies. Fine for a squad on one network, heavy for a large one.
- Many campus routers keep clients apart. Use a hotspot, Wi-Fi Aware or Wi-Fi Direct there.
- A four-digit room code stops casual listeners, not a determined attacker. Open channels, call signs and emergency alerts are not encrypted, and nothing proves who a sender is.
- Signal strength is the phone's own Wi-Fi level. Android gives no figure per sender.
- LoRa carries alerts, calls and presence, not voice.
- There is no street map, only positions relative to you.

## Working guidance

1. CI runs `./gradlew ktlintCheck detekt test assembleDebug`. All four must pass before pushing.
2. ktlint is enforced everywhere. detekt has a baseline per module for accepted style findings; run `./gradlew detektBaseline` only to accept new ones on purpose.
3. Keep Android code out of `:core`. New radio logic belongs in `:core`, with a test.
4. Never fall back to sending a locked room unencrypted.
5. Under Robolectric, a focused text field inside a dialog never becomes idle. `AppTest` therefore sets the callsign and joins rooms through the service.
6. Use Conventional Commits. Never commit credentials, signing keys or `local.properties`.
