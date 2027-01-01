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

## Add or update a library

Gradle checks every library and plugin it downloads, and the build fails with `Dependency verification failed` if one isn't trusted. The rules are in two files in `mobile/gradle/`:

- `verification-metadata.xml` lists the signing keys trusted for each library, and a checksum for each library that isn't signed.
- `verification-keyring.keys` holds the public keys, so builds don't depend on a key server.

If the build fails after you add or update a library, first check that you have the right name and version. Then update both files, from the `mobile` folder:

```bash
./gradlew --write-verification-metadata pgp,sha256 --export-keys testDebugUnitTest assembleDebug assembleRelease assembleDebugAndroidTest lintDebug --continue
```

This trusts whatever it downloads, so review the change to `verification-metadata.xml` before you commit it:

- It should only mention libraries you meant to change, and the libraries they need.
- For a new key, check that it belongs to the library's developers, for example on the project's website or in another project's `verification-metadata.xml`.
- If the build failed when you hadn't changed a library, don't update the files. Someone may have tampered with a download, so report it.

## What CI runs

When a pull request changes `mobile/`, the `mobile-app` job in [`.github/workflows/test.yml`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/test.yml) checks the Gradle wrapper, then runs the same command as [Test and build](#test-and-build).

It keeps the debug APK for 14 days. To try a pull request's version of the app, download `mobile_debug_apk` from the run's page. It contains whatever code the pull request does, so review the changes first and install it only on an emulator. Each run signs it with a different debug key, so uninstall the previous one first.

When a change to the app reaches `dev`, the [Release Android App](releasing.md#android-app) workflow builds the release APK and signs it with the app's own key. To test it before a release, [download the snapshot APK](verifying-images.md#snapshot-wars-and-apks).
