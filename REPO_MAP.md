# Repository map

```text
.
├── app/                         Android application and Compose UI
├── core/                        Pure Kotlin/JVM module
├── design/reference/images/     Supplied UI and product references
├── docs/
│   ├── decisions/               Architecture and implementation decisions
│   ├── diagrams/                Walkie-Talkie class/sequence diagram PDF
│   └── reports/                 Semester project report PDF
├── gradle/                      Version catalog and wrapper configuration
├── .github/                     Copilot guidance, PR template, and CI workflow
├── ARCHITECTURE.md              Current module relationships and UI flow
├── CONTEXT.md                   Project status and contributor context
├── README.md                    Project overview and build instructions
└── settings.gradle.kts           Gradle project and module declarations
```

## Key files

- `app/src/main/java/app/overandout/radio/MainActivity.kt`: current launcher UI.
- `app/src/main/AndroidManifest.xml`: app label and launcher activity.
- `app/build.gradle.kts`: Android SDK levels and app dependencies.
- `core/build.gradle.kts`: pure Kotlin/JVM module configuration.
- `gradle/libs.versions.toml`: centralized plugin and dependency versions.
- `.github/workflows/ci.yml`: CI checks and debug assembly.
