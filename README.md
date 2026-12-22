# Over & Out

Over & Out turns Android phones into walkie-talkies. It works fully offline: phones talk to each other over a shared Wi-Fi network, one phone's hotspot, or directly, with no internet and no server. It is a university project built with Kotlin and Jetpack Compose.

## Features

- **Push to talk** on 11 open channels, with busy lockout, a talk time limit, squelch and radio tones.
- **Locked rooms**: a room name and 4-digit code open a private, encrypted channel.
- **Channel scan** with a scan list, a priority channel and hang time.
- **Peers**: who is in range, by callsign, with signal and last-seen time.
- **Squad map**: a radar view of phones that share their location, and a signal heatmap. No map tiles are needed.
- **Emergency alert**: sounds an alarm on every phone in range, on all channels.
- **Call tone, session log, diagnostics, mission profiles** and two themes.
- Keeps receiving with the screen off, through a foreground service.

## Build and install

You need JDK 25 and the Android SDK (platform API 36, build tools 37.0.0). The phones need Android 8.0 or newer.

```bash
./gradlew assembleDebug     # APK in app/build/outputs/apk/debug
./gradlew installDebug      # install on a phone with USB debugging enabled
```

## Try it with two phones

1. Turn on the hotspot on one phone and connect the other phone to it. Internet is not needed.
2. Open the app on both, allow the permissions, and enter a different callsign on each.
3. Wait about 10 seconds. Each phone appears on the other's **Peers** screen.
4. Stay on the same channel. Hold the talk button on one phone, wait for the tone, and speak. Keep the phones a few metres apart, or they will howl.

If the phones do not find each other on a shared Wi-Fi, the router is probably keeping its clients apart, as many campus networks do. Use a hotspot, or turn on Wi-Fi Direct in **Settings**.

With only one phone, turn on **Echo Test** in **Settings**: it plays your own transmission back when you release the button.

## Checks

```bash
./gradlew ktlintCheck detekt test assembleDebug   # what CI runs
```

## Documentation

- [Project context](./CONTEXT.md): status, known limits and working guidance.
- [Architecture](./ARCHITECTURE.md): how a voice packet travels, and who owns what.
- [Repository map](./REPO_MAP.md): where to find things.
- [Project documents](./docs/README.md) and [design references](./design/reference/README.md).
