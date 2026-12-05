# Copilot instructions

Read `CONTEXT.md`, `ARCHITECTURE.md`, and `REPO_MAP.md` for the verified project state and structure. The radio behavior is not implemented yet; do not infer requirements from the project name or reference materials.

## Stack

- Kotlin, Jetpack Compose Material 3, and Gradle Kotlin DSL.
- `:app` is the Android application; `:core` is pure Kotlin/JVM and must not import Android APIs.
- Dependency versions and plugin aliases belong in `gradle/libs.versions.toml`.
- Minimum Android API is 26; compile and target APIs are 36 unless explicitly updated.

## Build and test

- Build the debug app: `./gradlew assembleDebug`
- Run unit tests: `./gradlew test`
- Check Kotlin formatting: `./gradlew ktlintCheck`
- Run static analysis: `./gradlew detekt`
- Run the complete local CI task set: `./gradlew ktlintCheck detekt test assembleDebug`

## Conventions

- Keep changes focused and preserve the `:core` / `:app` boundary.
- Use Kotlin, Compose, and existing Gradle/catalog conventions; declare versions centrally.
- Add focused tests for new behavior and keep CI checks passing.
- Use Conventional Commits (for example, `feat: add radio connection model`).
- No secrets in the repo: never commit credentials, API keys, keystores, `.env`, or `local.properties`.
