# Building Weir

Weir is an open-source Android home-screen launcher built around one idea: opening an app should take one thumb
and a second. Home shows a short list of favourite apps; every other app is one gesture away through a
letter strip on the screen edge, and a search panel that matches as you type covers the rest. No pages,
no icon grids, no app-drawer button.

This is a clean-room implementation written from a behavioural specification only.

## Licence

GPL-3.0-or-later. See [LICENSE](../LICENSE). Third-party components and data sources are listed in [CREDITS.md](CREDITS.md).

## Build

Requirements: JDK 21, the Android SDK with platform `android-36` and build-tools `37.0.0`.

1. Tell Gradle where the SDK is, either by creating `local.properties` (not committed):

   ```
   sdk.dir=/opt/android-sdk
   ```

   or by exporting `ANDROID_HOME=/opt/android-sdk`.
2. Build: `./gradlew assembleDebug` (or `gradle assembleDebug` with a local Gradle 8.14.3) (the APK is `app/build/outputs/apk/debug/app-debug.apk`).
   After one online run the build also works offline: `./gradlew --offline assembleDebug`.
3. Unit tests: `./gradlew test`. Lint: `./gradlew lint`.
4. Release build: `./gradlew assembleRelease`. Release builds always talk to the real weather services;
   only debug builds can be pointed at the local stand-in (see "Test helpers" below).

The application id/package (`dev.cleanroom.launcher`) is set in `app/build.gradle.kts`; the user-visible
name is `app_name` in `app/src/main/res/values/strings.xml`. Each lives in one place.

## Install and set as the home app

```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Press the Home button; Android offers the launcher in its home-app chooser. Choose it and pick "Always".
On its first start the launcher also offers (once, dismissible) to become the default home app. It has
no launcher-icon entry of its own: it is started by the Home button, or with
`adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME`.

## Using it

* **Letter strip** (right edge): touch or slide along it to jump through the app list; the top marker (★)
  returns to Home, the bottom marker (…) goes to the end of the list, which holds the settings entry and
  recently installed apps.
* **Long-press** any app for details, uninstall and favourite actions.
* **Swipe down on Home** opens search (changeable in settings to the notification shade).

## Signing

Every module (launcher, `:samples`, `:notifier`) and every build type is signed with the committed throwaway
development key `keystore/debug.keystore` (password `android`, alias `androiddebugkey`). It is not a secret and not a
release key; it only makes each new APK install over the previous one (`adb install -r`).
