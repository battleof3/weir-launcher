<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/header-dark.png">
  <img src="docs/images/header-light.png" width="290" alt="Weir">
</picture>

> **weir** /wɪər/ *noun*: a low wall built across a river that holds the water back and lets it spill
> over evenly along its whole length.

A fast, lightweight Android home-screen launcher. GPL-3.0, no ads and no tracking. It goes online only for
weather and icon packs ([details](#privacy)).

Home is a short list of favorite apps. Everything else is one thumb gesture away: a letter strip on the
screen edge for the full app list, search that matches as you type, and a configurable button for the
actions you use most.

## Why Weir exists

I like the way Niagara Launcher feels to use, but it had stopped growing in the directions I wanted. So I made my own: a launcher that feels complete to me, set up the way I like it. Configurability is important to me, so hopefully you find a setup you like too.

Weir is an independent, clean-room project. It isn't affiliated with or endorsed by the makers of Niagara Launcher, and it contains none of its code, text or artwork.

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
- Search across apps, contacts and device settings
- Notification previews on app rows; swipe a favorite to open its notifications or dismiss them
- A gesture button: tap, double tap, long press and swipes, each assignable to an app, an app's shortcut or an action
- Optional clock and date, weather and agenda, or one widget above the favorites
- Twelve themes with light and dark variants, matching wallpapers and accent colors
- Icon packs, with Arcticons available from inside the launcher, and an icon choice for each app
- Optional companions on the letter strip, such as a cat or a bee, and optional parallax
- Media controls on Home while something plays, with the cover, title and artist; swipe them away like a notification
- Swipe down for notifications or quick settings; double tap to lock, if you turn it on
- Work profile support, right-to-left layouts, screen-reader actions
- Size setting; follows the system's 12/24-hour format. The app is in English, with a partial Hebrew translation

## Install

1. Download the APK from the [latest release](https://github.com/battleof3/weir-launcher/releases/latest). One file fits all
   phones with Android 8.0 or later.
2. Open it on your phone and allow the install. Android may warn about an unknown developer, because Weir isn't in an app store.

A newer release installs over an older one and keeps your settings. Earlier versions are on the
[releases page](https://github.com/battleof3/weir-launcher/releases); to go back to one, uninstall Weir first, which removes its
settings.

### Build it yourself


1. Install JDK 21 and the Android SDK (platform `android-36`, build-tools `37.0.0`).
2. Point Gradle at the SDK: set `ANDROID_HOME`, or put `sdk.dir=/path/to/sdk` in `local.properties`.
3. `./gradlew assembleDebug`
4. `adb install -r app/build/outputs/apk/debug/app-debug.apk`

This is a development build, signed with a key that belongs to your own computer. It can't replace a release, or the other way
around, without uninstalling first. More options, such as builds without the icon pack installer or message search, are in
[docs/BUILDING.md](docs/BUILDING.md).

## Usage

- Set Weir as the Home app under Settings > Apps > Default apps > Home app. Weir has no icon of its own in other launchers.
- Turn on the clock, weather or a widget under Settings > Home > Top area.
- Touch the screen edge and slide to a letter to open the app list there.
- Swipe down on Home to open the notifications, or on the letter strip's side to open the quick settings. Swipe down can
  search instead; a setting chooses. Pressing Home again searches too.
- Tap the weather for its card, with a refresh and a link to your weather app.
- Long-press an app for its options: add to favorites, change its icon, app info, uninstall.
- Swipe a favorite with a notification preview right to open its notifications, left to dismiss. A setting turns this
  on in the app list too.
- Hold the button for its menu, and assign its gestures there.
- Launcher settings are in the button's menu and at the end of the app list.

## Privacy

No accounts, ads, analytics or crash reports. Weir contacts only these services:

- **Weather**, off until you turn it on: Open-Meteo, or MET Norway if it can't be reached, gets the coordinates the forecast is for. When you
  choose a place, what you type goes to Open-Meteo to find it.
- **Icon packs:** GitHub, when you open the Icons screen or download a pack. While an Arcticons pack that Weir can
  update is installed, it also looks for updates once a week on unmetered networks; you can turn that off. A build made
  with `-PnoInstaller` never contacts GitHub.

Permissions are asked for only when a feature needs them. The full list is in [docs/SECURITY.md](docs/SECURITY.md).

## How it was built

Weir was written from a functional specification by an implementation team that never had access to the
original app. Every document that reached that team passed an automated leak scan and an independent
review, and was logged. How the separation works, and its limits: [docs/CLEANROOM.md](docs/CLEANROOM.md).

## Roadmap

Last updated December 30, 2026. Plans can change.

**Done**

- [x] App list, letter strip, favorites, and search in apps, contacts and device settings
- [x] Gesture button with assignable actions
- [x] Notification previews and panel
- [x] Clock, date, agenda, weather, or one widget at the top of Home
- [x] Media controls on Home
- [x] Gestures for notifications, quick settings and locking the screen
- [x] Twelve themes with light and dark variants, color schemes and wallpapers
- [x] Icon packs, and an icon choice for each app
- [x] Companions on the letter strip, and parallax
- [x] Size setting, right-to-left layouts, screen-reader actions
- [x] Any accent color you like, a quick weather refresh, and a search field at the top or bottom that moves with your finger (in the code, not in a release yet)
- [x] First security review
- [x] Signed releases for every version
- [x] "Report a problem" in settings: you read the report and send it yourself (in the code, not in a release yet)

**In progress**

- [ ] Simpler settings with a Simple and an Advanced mode, live preview, a theme page and better search (built, being tested)

**Next**

- [ ] Lock animations, such as the classic CRT effect (built, being tested)
- [ ] Optional Shizuku support: lock without accessibility access, close floating videos, pause or force-stop apps, real switches for Wi-Fi and more
- [ ] More icon styles, and a Home without icons
- [ ] Edit Home directly, with widgets between favorites
- [ ] Livelier companions
- [ ] Weir's own theme with nature photos, and a full weather page
- [ ] Speed, memory and stability pass, with published targets
- [ ] Tests on 50 common screen sizes and 5 foldables
- [ ] Backup and restore: all settings, themes and app list changes in one file you keep
- [ ] A place inside Weir to find and use open-source icon packs
- [ ] Animated wallpapers

**Before the big release**

- [ ] A couple of months of everyday use on real phones
- [ ] A full security and quality audit

**Later**

- [ ] A way to share wallpapers
- [ ] Weir's own app switcher

## License

GPL-3.0-or-later. See [LICENSE](LICENSE). Third-party components: [docs/CREDITS.md](docs/CREDITS.md).
