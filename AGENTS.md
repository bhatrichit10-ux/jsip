# Repository Guidelines

## Project Structure & Module Organization

This repository is an Android SIP client built with Kotlin, Jetpack Compose, and PJSIP. The Android app lives in `app/`: Kotlin sources are under `app/src/main/java/com/example/jiosip/`, the manifest is in `app/src/main/AndroidManifest.xml`, and native PJSIP outputs are generated under `app/src/main/jniLibs/`. `scripts/build_pjsip.sh` builds the native dependencies. `.github/workflows/build.yml` defines the CI APK build. The `JioSip/` subdirectory contains a nested project snapshot; use the top-level project files for normal development.

## Build, Test, and Development Commands

Use JDK 17, Android SDK platform 34, and Android NDK 25.2.9519653, as configured in CI.

- `bash scripts/build_pjsip.sh` builds OpenSSL/PJSIP for the configured Android ABI and generates JNI sources/libraries. Run this before the Gradle build when those outputs are missing or the script changes.
- `gradle assembleDebug --no-daemon` builds the debug APK at `app/build/outputs/apk/debug/app-debug.apk`.
- `gradle clean` removes generated Gradle outputs before a clean build.

There is no Gradle wrapper or separate automated test suite in the repository. CI builds the debug APK on pushes and manual workflow runs.

## Coding Style & Naming Conventions

Follow the existing Kotlin style: four-space indentation, `UpperCamelCase` for classes and composables, and `lowerCamelCase` for functions, properties, and local variables. Keep Android UI in Compose and place SIP, router provisioning, contacts, and configuration logic in their corresponding focused files under the app package. Keep Gradle configuration in Kotlin DSL (`*.gradle.kts`). Avoid committing generated build output, signing keys, or credentials.

## Testing Guidelines

No unit or instrumentation tests are currently present. For changes, build with `gradle assembleDebug --no-daemon`; manually exercise affected app flows on a compatible Android device, especially router provisioning and SIP registration for networking changes. Add tests alongside the relevant code when introducing behavior that can be tested independently.

## Commit & Pull Request Guidelines

Recent commits use short, imperative subject lines (for example, `Material 3 phone UI` and `Remove early libRegisterThread`). Keep commit subjects concise and focused. Pull requests should describe the behavior change, list validation performed, link related issues when applicable, and include screenshots for UI changes. Never include signing materials, SIP credentials, or other secrets in commits.

## Security & Configuration

Signing is optional locally and configured through `KEY_PASS` plus `app/jiosip.keystore`; CI obtains signing values from GitHub Actions secrets. Keep these values out of source control. Router provisioning uses credentials returned by the user's router, so do not log or expose credentials in UI, logs, or build artifacts.
