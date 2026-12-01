# PRIORIVIO – Prioritize Smart. Achieve More.
*A product by Compsavvy Solutions · `com.compsavvy.priorivio`*

Native Android app (Kotlin, Jetpack Compose, Material 3, Room). Offline-first, with the user always in control of priorities.
Phones and tablets are both supported: a bottom bar on compact screens, a navigation rail on wide screens (≥600 dp), content capped at 860 dp, edge-to-edge, portrait and landscape.

## Get the APK (no local setup)
1. Create a GitHub repo and push this folder to `main`.
2. Open **Actions → Android CI**. It runs the unit tests and builds the APK and AAB.
3. Download **priorivio-debug-apk** from the run's *Artifacts* and install it on a device.

## Build locally
Open the folder in Android Studio (Koala or newer, JDK 17). If there is no Gradle wrapper, run `gradle wrapper --gradle-version 8.9` once.
`./gradlew :app:assembleDebug` · `./gradlew :app:testDebugUnitTest`

## Release signing
Set `PRIORIVIO_KEYSTORE`, `PRIORIVIO_KEYSTORE_PASSWORD`, `PRIORIVIO_KEY_ALIAS`, `PRIORIVIO_KEY_PASSWORD` as environment variables (or GitHub secrets). Never commit keystores.

## What is implemented in v1.0
See [docs/STATUS.md](docs/STATUS.md) for the honest, feature-by-feature status, including what is **not** built yet.

## Architecture
`data/` Room entities, DAOs, repository, prefs · `domain/` scoring, planner, voice parser, stats (pure Kotlin, unit-tested) · `notify/` AlarmManager scheduler and receivers · `ui/` Compose screens and a single ViewModel.
