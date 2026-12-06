<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/header-dark.png">
  <img src="docs/images/header-light.png" width="290" alt="Weir">
</picture>

> **weir** /wɪər/ *noun*: a low wall built across a river that holds the water back and lets it spill
> over evenly along its whole length.

A fast, lightweight Android home-screen launcher. GPL-3.0, no ads, no tracking, and no network access
unless you turn weather on.

Home is a short list of favorite apps. Everything else is one thumb gesture away: a letter strip on the
screen edge for the full app list, search that matches as you type, and a configurable button for the
actions you use most.

Weir is a clean-room reimplementation of the behavior of the Niagara Launcher. It is not affiliated with
or endorsed by the makers of Niagara Launcher, and it contains none of its code, resources, text or
artwork.

Status: early, usable daily, still changing.

<p>
  <img src="docs/images/home.png" width="19%" alt="Home with clock, weather and favorites">
  <img src="docs/images/app-list.png" width="19%" alt="App list with the letter strip">
  <img src="docs/images/search.png" width="19%" alt="Search with apps and device settings">
  <img src="docs/images/notifications.png" width="19%" alt="Notification panel">
  <img src="docs/images/settings.png" width="19%" alt="Settings by category">
</p>

## Features

- Favorites list placed low on the screen, in thumb reach
- Letter strip on either edge; only the selected letter's apps show while you scrub
- Search across apps, shortcuts, contacts and device settings
- Notification previews on app rows, with a swipe-out panel and swipe to dismiss
- A gesture button: tap, double tap, long press and swipes, each assignable to an app, shortcut or action
- Clock and date, optional weather and agenda, or one widget above the favorites
- Manual weather refresh with short condition animations
- Slim media controls on Home while something plays
- Work profile support, right-to-left layouts, screen-reader actions
- Size setting; follows the system language and 12/24-hour format

## Install

No release builds yet. Build it yourself:

1. Install JDK 21 and the Android SDK (platform `android-36`, build-tools `37.0.0`).
2. Point Gradle at the SDK: set `ANDROID_HOME`, or put `sdk.dir=/path/to/sdk` in `local.properties`.
3. `./gradlew assembleDebug`
4. `adb install -r app/build/outputs/apk/debug/app-debug.apk`

Requires Android 8.0 (API 26) or later. The build expects a development signing key at
`keystore/debug.keystore`, which is not in this repository. Create your own before the first build:

```
mkdir -p keystore && keytool -genkeypair -keystore keystore/debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug"
```

A build signed this way is a development build, not a release.

## Usage

- Set Weir as the Home app when Android asks, or under Settings > Apps > Default apps > Home app.
- Touch the screen edge and slide to a letter to open the app list there.
- Swipe down on Home, or press Home again, to search.
- Long-press an app for its options: add to favorites, shortcuts, app info.
- Swipe a row with a notification preview right to open its notifications, left to dismiss.
- Hold the button for its menu, and assign its gestures there.
- Launcher settings are in the button's menu and at the end of the app list.

## How it was built

Weir was written from a functional specification by an implementation team that never had access to the
original app. Every document that reached that team passed an automated leak scan and an independent
review, and was logged. How the separation works, and its limits: [docs/CLEANROOM.md](docs/CLEANROOM.md).

## Roadmap

- [x] App list, letter strip, favorites, search
- [x] Gesture button with assignable actions
- [x] Notification previews and panel
- [x] Search sources: shortcuts, contacts, settings
- [x] Top area: clock, date or one widget
- [x] Motion, size setting, US English base, right-to-left
- [x] Built-in agenda and weather
- [x] Weather refresh and media controls
- [x] Settings by category, and a theme engine
- [ ] Themes and color schemes
- [ ] Speed, memory and stability pass, with published targets
- [ ] Security review and signed release builds
- [ ] Icon packs
- [ ] More widgets
- [ ] Wallpaper options

## License

GPL-3.0-or-later. See [LICENSE](LICENSE). Third-party components: [docs/CREDITS.md](docs/CREDITS.md).
