# SmartEdit

Android video editing MVP built with Kotlin, Jetpack Compose, and Media3.

## GitHub Actions

Push to `main` or `master` to build the debug APK automatically. You can also run the workflow manually from **Actions → Build SmartEdit APK → Run workflow**.

The workflow installs Gradle 8.7, JDK 17, and the required Android SDK packages, then runs the `core` unit tests and builds `app:assembleDebug`.

## Project layout

- `app/` — Android application
- `core/` — Kotlin core module and unit tests
- `.github/workflows/build-apk.yml` — GitHub Actions build

## Requirements for local Android Studio builds

- JDK 17
- Android SDK 34
- Android Studio with Kotlin/Gradle support
