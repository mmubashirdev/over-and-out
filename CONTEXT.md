# Project context

Over & Out is a university Android project for an offline push-to-talk radio. The current application is an early skeleton: its launcher activity displays the text “Over & Out.” Radio transport, channels, persistence, and other product behavior are not implemented yet.

## Technology and modules

- Kotlin, Jetpack Compose Material 3, and Gradle Kotlin DSL.
- `:app` is the Android application (`app.overandout.radio`), with minimum API 26 and compile/target API 36.
- `:core` is a pure Kotlin/JVM module using the JDK 25 toolchain and targeting Java 17 bytecode. It must not depend on Android APIs.
- The app does not currently declare a dependency on `:core`.
- Dependency and plugin versions are centralized in `gradle/libs.versions.toml`.

## Project materials

- `docs/reports/Over & Out.pdf` is the semester project report.
- `docs/diagrams/Walkie-Talkie.pdf` contains class and sequence diagrams.
- `design/reference/images/` contains the supplied UI and product reference images.
- `docs/decisions/` is the place to record implementation decisions.

## Working guidance

Treat the current source as the authority for implemented behavior. Do not describe planned radio features as working or invent product requirements; ask the project owner for missing details. Preserve the `:app` / `:core` boundary and existing Gradle conventions. Never add credentials, signing keys, local SDK configuration, or other secrets to Git.

See [ARCHITECTURE.md](./ARCHITECTURE.md) for the current module relationships and [REPO_MAP.md](./REPO_MAP.md) for a directory overview.
