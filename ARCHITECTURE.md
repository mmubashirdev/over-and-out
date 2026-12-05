# Architecture

## Current shape

The Gradle build includes two modules:

- `:app` is the Android application. `MainActivity` sets Compose content using Material 3 and currently renders a `Surface` containing the app name.
- `:core` is configured as a Kotlin/JVM module with a Java 17 toolchain. It currently has no implementation source files.

There is not yet a project dependency from `:app` to `:core`. The intended boundary is for Android-specific UI and platform integration to stay in `:app`, while reusable domain logic can live in `:core` without importing Android APIs.

## Current UI flow

```text
Android launcher
  -> app.overandout.radio.MainActivity
    -> Compose MaterialTheme
      -> Surface
        -> Text("Over & Out")
```

No radio communication, channel management, persistence, or background service is implemented in the current source.

## Build configuration

- `settings.gradle.kts` includes `:app` and `:core`.
- Root plugins, module plugins, and dependency versions use the Gradle version catalog at `gradle/libs.versions.toml`.
- Android namespace and application ID are `app.overandout.radio`.
- Minimum Android API is 26; compile and target APIs are 36.
- Java source/target compatibility and the `:core` toolchain are set to Java 17.

Keep future architecture changes aligned with the project owner's confirmed requirements rather than inferring radio protocols or product behavior from reference materials.
