# Over & Out

Over & Out is a university Android project for an offline push-to-talk radio. It is built with Kotlin and Jetpack Compose, with a pure Kotlin/JVM `core` module separated from the Android `app` module. The current app is an early skeleton and displays only its name.

## Project guide

- [Project context](./CONTEXT.md): current status, technology, and working guidance.
- [Architecture](./ARCHITECTURE.md): module boundaries and current UI flow.
- [Repository map](./REPO_MAP.md): directory and key-file overview.
- [Project documents](./docs/README.md) and [design references](./design/reference/README.md).

## Build

Install JDK 25 and the Android SDK platform matching `compileSdk` (currently API 36), then build the debug APK. The app and core continue to target Java 17 bytecode:

```bash
./gradlew assembleDebug
```

## Run

Connect an Android device with USB debugging enabled and run:

```bash
./gradlew installDebug
```

The app launcher screen displays **Over & Out**.
