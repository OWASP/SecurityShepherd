# The Android app

The [mobile levels](mobile-levels.md) are in one Android app, in [`mobile/`](https://github.com/OWASP/SecurityShepherd/tree/dev/mobile). It is a Gradle project of its own and isn't part of the Maven build, so you can work on it without building the web app.

The app is vulnerable on purpose. Install it only on an emulator or a test device.

## Prerequisites

- Git
- JDK 17
- The Android SDK, with Android 15 (API level 35) installed. Android Studio includes the SDK.

Set `ANDROID_HOME` to the SDK's folder, or open `mobile/` in Android Studio, which sets the path for you. The Gradle wrapper in `mobile/` downloads the right version of Gradle.

## Test and build

Run the unit tests and build a debug APK from the `mobile` folder:

```bash
./gradlew testDebugUnitTest assembleDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`. The APK is `mobile/app/build/outputs/apk/debug/app-debug.apk`.

## What CI runs

When a pull request changes `mobile/`, the `mobile-app` job in [`.github/workflows/test.yml`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/test.yml) checks the Gradle wrapper, then runs the command above.

It keeps the debug APK for 14 days. To try a pull request's version of the app, download `mobile_debug_apk` from the run's page. It contains whatever code the pull request does, so review the changes first and install it only on an emulator. Each run signs it with a different debug key, so uninstall the previous one first.
