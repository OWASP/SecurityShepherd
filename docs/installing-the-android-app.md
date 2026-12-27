# Installing the Android app

The [mobile levels](mobile-levels.md) are in one Android app. Players install it on an emulator or a test device, and sign in to their Security Shepherd server from it.

**The app is vulnerable on purpose.** Never install it on a phone you use for anything else.

## What you need

- **An Android emulator or a test device**, with Android 7.0 or newer. The [Android Emulator](https://developer.android.com/studio/run/emulator) comes with Android Studio. On a device, [turn on USB debugging](https://developer.android.com/studio/debug/dev-options).
- **`adb`**, from Google's [Platform Tools](https://developer.android.com/tools/releases/platform-tools). It installs the app, and several levels need it too.
- **A server with a certificate that the device trusts.** The app only connects over HTTPS, and the certificate must match the server's name. The self-signed certificate of the quick start setup doesn't work, so whoever runs the server needs to [use their own TLS certificate](deploying-into-production.md#use-your-own-tls-certificate).

## Install the app

1. Download `SecurityShepherdMobile-X.Y.Z.apk` from the [releases page](https://github.com/OWASP/SecurityShepherd/releases). Use the same version as your server. You can [check where it came from](verifying-images.md#the-android-app) first.
2. Start the emulator, or connect the device. It should be listed as `device`:
   ```bash
   adb devices
   ```
3. Install the app, from the folder you downloaded it to:
   ```bash
   adb install -r SecurityShepherdMobile-X.Y.Z.apk
   ```
   The same command updates an older version.

If `adb` reports `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, the installed app was signed with a different key, for example because it's a pre-release or you built it yourself. Uninstall it, then install again:

```bash
adb uninstall org.owasp.mobileshepherd
```

You can also open the APK on the device to install it, but Android may warn about an app from outside Google Play, or block it. [Google's developer verification](https://developer.android.com/developer-verification) rules don't apply to `adb`.

## Sign in

Open the app and enter your server's address, such as `https://shepherd.example.com`, with your Security Shepherd username and password. The keys you submit in the app then count towards your score.

You can also continue without signing in. The app then checks your keys itself, and nothing is scored.
