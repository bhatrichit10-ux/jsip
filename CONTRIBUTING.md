# Contributing to JSIP

Thanks for helping improve this independent Android SIP client.

## Before opening a pull request

- Open an issue for major changes. Describe the expected behavior, Android version and router model/firmware if relevant.
- Never share SIP credentials, API tokens, phone numbers, signing keys or raw diagnostic logs with personal information.
- Keep changes focused and preserve attribution and GPL-3.0 licensing.

## Build and test

Use JDK 17, SDK 36, NDK 25.2.9519653 and the included Gradle wrapper (8.11.1). On Linux install SWIG, make and Perl, then run:

```sh
bash scripts/build_pjsip.sh
./gradlew testDebugUnitTest assembleDebug --build-cache
````

Check affected screens, registration, incoming/outgoing calls on your own line, and audio routing on a real device. Include screenshots for UI changes and explain what was tested. Never commit generated PJSIP output or keystores.

## Releases

Only the main branch and version tags publish signed releases. Development branches build downloadable artifacts. The maintainer reviews changes before merging.
