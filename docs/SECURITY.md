# Security and privacy (task 011 C)

State on 2026-12-25. Checked by reading the sources, the merged release manifest and the release APK, and by unit tests
(`SecurityRulesTest`, `SourceRulesTest`, `LicenseAssetsTest`, `ReleaseRulesTest`). Checks on a device are listed at the end.

## Found and changed

| Found | Changed |
|---|---|
| Two debug receivers (`DEBUG_WEATHER`, `DEBUG_ICONS`) were open to every app, in debug builds | They require `android.permission.DUMP` (shell and system only), as the other debug receivers do |
| Debug-only code was in the main sources, present but unreachable in release | Moved to `app/src/debug`; `app/src/release` has constant or empty counterparts: knobs, stand-ins, test theme, test pack family, load delay, debug logs, stand-in values for time, wallpaper colors, steps and network, plain HTTP |
| `net_debug.xml` (plain HTTP to the emulator's host) was among the release resources | Moved to `app/src/debug/res` |
| Several receivers were registered as exported or without a flag | All registrations pass `RECEIVER_NOT_EXPORTED` (debug commands: exported, with `DUMP`) |
| A log line held a row's label; debug logs held whole request addresses; installer logs held whole download addresses; several logs wrote a whole error | Labels removed; addresses cut to the host; errors logged by class; the system's install message is not logged |
| The device's rounded location was stored twice (and a third time in the fallback's cache) | One copy: settings `device_place`. An existing copy in `weather.json` is carried over and removed |
| Device-to-device transfer was not excluded | `dataExtractionRules` and `fullBackupContent` exclude everything; `allowBackup` stays false |
| Agenda rows in the top area were readable while the keyguard was up (unlock animation) | Invisible and hidden from screen readers while locked; they keep their room |
| A contact's photo address was opened whatever its scheme | Only `content://` of the contacts provider |
| A pack's picture was decoded at any size | Bounded (`icons/PackPictures.kt`); a drawable naming a class is refused |
| The color library's license text was not in the APK | `assets/licenses/material_color_utilities_LICENSE.txt` |

## Permissions

| Permission | Feature | When asked |
|---|---|---|
| `REQUEST_DELETE_PACKAGES` | "Uninstall" in a row's options and on the Icons screen | at install (normal); the system confirms each uninstall |
| `EXPAND_STATUS_BAR` | swipe down or a dot button action opens the notification shade or quick settings | at install (normal) |
| `SET_WALLPAPER` | matching wallpapers (012 A), only on the user's confirmation | at install (normal) |
| `INTERNET` | weather; pack listing and downloads | at install (normal) |
| `ACCESS_NETWORK_STATE` (installer builds) | metered-connection note, weekly check on unmetered networks | at install (normal) |
| `REQUEST_INSTALL_PACKAGES` (installer builds) | installing the pack the user chose (010 D4) | system screen on the first download |
| `UPDATE_PACKAGES_WITHOUT_USER_ACTION` (installer builds) | updating a pack the launcher installed | at install (normal) |
| `READ_CONTACTS` | contact results in search | when a search could first show contacts (once), or from search or settings |
| `CALL_PHONE` | call button on a contact row | first tap on it |
| `READ_SMS` (not with `-PnoSms`) | message results in search | when the user turns it on |
| `ACCESS_COARSE_LOCATION` | weather for the device's location | when the user picks "device location" |
| `READ_CALENDAR` | agenda | when the agenda is assigned or chosen for the top area |
| `ACTIVITY_RECOGNITION` (not with `-PnoSteps`) | steps tile | when "Show steps" is turned on |
| `PACKAGE_USAGE_STATS` (not with `-PnoScreenTime`) | screen time tile | system "usage access" screen when turned on |
| `<applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | added by androidx.core: closes receivers on Android 12 and earlier | signature permission of the app itself |

Access that is not a permission: notification access (previews, media controls; system screen, from the Home hint or
settings), accessibility service (locking the screen from the dot button or a double tap, and the quick settings where the ordinary way fails; reads no window content), widget binding (the
system's dialog, for a top-area widget), the home role. Every permission has a feature; tasks 013 to 018 add none. Release
builds declare nothing for debug helpers (the debug manifest adds receivers only).

Refused or withdrawn: each use checks the grant at the moment (contacts, calls, messages, location, calendar, steps, usage
access, notification access, install) and catches the platform's exceptions; checked by reading the code, see the device
checks.

## Components (merged release manifest)

| Component | Open to other apps | Why, and what it does with what it is sent |
|---|---|---|
| `HomeActivity` | yes (home) | Reads only the action and the HOME category; no extras. The dot button's menu is asked for inside the process, never by an extra |
| `notif.LauncherNotificationListener` | bound by the system only (`BIND_NOTIFICATION_LISTENER_SERVICE`) | notification mirror |
| `dot.LockService` | system only (`BIND_ACCESSIBILITY_SERVICE`) | global lock and quick settings actions |
| `tile.FlipTileService` | system only (`BIND_QUICK_SETTINGS_TILE`) | a tap flips light and dark; shows its label and state only; opens nothing |
| `SettingsActivity`, `icons.IconsActivity`, `report.ReportActivity`, `wallpaper.WallpaperActivity` | no | the icon chooser is a view inside these and Home |
| `androidx.startup.InitializationProvider` (library) | no | |
| `androidx.profileinstaller.ProfileInstallReceiver` (library) | shell and system only (`DUMP`) | writes and saves startup profiles |

Widget hosting uses the platform's `AppWidgetHost`. Debug builds add five receivers in `app/src/debug/AndroidManifest.xml`
and two registered at run time, all requiring `DUMP`. Run-time receivers in release builds: none is exported. They listen
for system broadcasts (time, packages, screen, profiles, battery, alarm, wallpaper, power save) and the installer's own
status. On Android 13 and later `ACTION_USER_PRESENT` is sent by the system UI, which is not the system user, so it may not
reach a closed receiver; the launcher does not depend on it (it looks again while the keyguard is up).

**Intents and pending intents.** The one pending intent the launcher makes is the installer's status (package set; mutable
because the package installer fills in the result). Notification and media intents are the other app's own; the launcher
adds only the typed reply to a reply action. Intents built from other apps' data carry ids, numbers or encoded text, with no
URI grant flags.

**Icon packs** are read as resources and XML only; no pack code is loaded (no `createPackageContext` with code).

## Package visibility (`<queries>`)

| Entry | Feature |
|---|---|
| MAIN/LAUNCHER, MAIN/HOME | app list; knowing whether the launcher is the default home |
| `com.android.systemui` | the heads-up card's size (answer 007) |
| `com.google.android.googlequicksearchbox`, WEB_SEARCH, VIEW https (browsable) | web search row and its target; the browsers a report can open in (035) |
| VIEW `market` (plain, search, details; browsable) | app store row |
| IMAGE_CAPTURE, DIAL, SENDTO smsto/mailto, VIEW https/geo | the dot button's role symbols and camera action |
| `com.android.settings`, the settings actions | settings results in search (curated pages and the index) |
| VIEW `time/epoch`, `content://com.android.calendar`, MAIN/APP_CALENDAR | opening events and the calendar |
| `org.adw.launcher.THEMES`, `com.novalauncher.THEME` | finding icon packs |
| VIEW `https://f-droid.org` | the pack's F-Droid page |
| `com.zst.xposed.screenoffanimation` | whether an add-on plays its own animation when the screen goes off (032 E); looked at on the device, never stored or sent |
| photo picker, SET_WALLPAPER | the theme page's "Your photo" and "More on this phone" (025 G) |

Every action listed is used by the code or the settings index; none was removed.

## What is stored

All in the app's private storage. Backups and device transfer: none of it.

| File or preference | What it says about the user | In backups |
|---|---|---|
| `shared_prefs/settings.xml` | choices; weather place chosen by name (name, coordinates); `device_place` (rounded device location, one decimal); widget provider; calendars switched on or off (ids only); wallpaper colors; color memo; companion | no |
| `shared_prefs/icons.xml`, `files/chosen-icons.tsv`, `files/iconpacks/` | the icon pack, icons chosen per app | no |
| `shared_prefs/wallpaper_own.xml` | which matching wallpaper was set, its id, screen size; the system's id of a photo that was set (035: a report says "own photo") | no |
| `no_backup/last-crash.txt`, `last-crash.told` | the last crash without any message: date, version, types of the errors, places in the code (at most 8 KB, 30 days); that a report with it went out (035) | no |
| `files/arrow-corners.txt` | at which corner of the weather the refresh arrow stands, for the last clock layouts | no |
| `no_backup/lock-under-way` | empty; there only while a lock animation plays, so that the lock still comes if the process ends (032) | no |
| `shared_prefs/steps.xml` | one step counter value (day and count at its start) | no |
| `shared_prefs/agenda.xml`, `search_permissions.xml` | that a permission was asked or refused | no |
| `shared_prefs/pack_installer.xml`, `cache/packdl/` | listing version, weekly check time; a download in progress | no |
| `databases/launcher.db` | favorites; which apps were started and when | no |
| `databases/dot.db` | what the dot button does (apps, shortcut ids), its symbol | no |
| `files/weather.json` | last weather value, attempt times, the fallback's cache (for the device's place without coordinates); for a chosen place its coordinates | no |
| `files/home.bin`, `top-height.txt` | the favorites as last shown (labels, package names, when installed), so that Home's first frame is complete; how high the top area was | no |
| `files/label-cache.tsv`, `strip-letters.txt`, `fav-icons/`, `cache/icon-cache/`, `cache/dot-faces/` | installed apps' labels and icons, favorites', shortcut icons on the dot button | no |
| `files/work-entries.tsv`, `cache/work-icons/`, `files/profile-packages.tsv`, `install-times.tsv` | apps of other profiles (labels, icons, package names, when installed) | no |

Never stored or logged: notification content, what is playing, message text, contact data and photos (memory only),
calendar entries, screen time, tilt readings, finger positions, sunrise and sunset times of the user's place. The wallpaper's
image is never read. The system may add its own records about the app; they are not the launcher's.

**Typed search text** is not written to disk: Home's and settings' search text go only into saved instance state, which the
platform keeps in memory. The keyboard's own learning is the keyboard's.
The same holds for what is written under About > Report a problem (035 B3), and its field asks the keyboard not to learn from it.

## What leaves the device

| To | When | What |
|---|---|---|
| `api.open-meteo.com`, `geocoding-api.open-meteo.com`, `api.met.no` (HTTPS) | weather on; place search while typing a place | rounded or chosen coordinates, or the typed place; a User-Agent naming app, version and project page |
| `api.github.com`, `github.com`, `*.githubusercontent.com` (HTTPS; installer builds) | the cases of 010 D6 | the request for the listing and files; the same User-Agent |

Nothing else opens a connection (`net/Http.kt` and the installer are the only two users). Links opened in a browser are the
browser's traffic. Wallpapers, plates, companions, sunrise and sunset are computed on the device.

**Report a problem (035)** sends nothing. The page shows the whole report; "Open on GitHub" hands it to a browser in an address (`<projectUrl>/issues/new?...`), "Share another way" to
the app the user picks, "Copy" to the clipboard. There is no token and no server of ours. What a report can hold of each setting is a list in the code (`report/ReportSettings.kt`) with a unit test that fails
for a setting without a mark. Never in it: the phone's own name, serial numbers or other identifiers, the build's fingerprint, accounts, the list of apps, names of apps, places, calendars or widgets.
A crash is kept without its messages, because those can hold anything.

**Installer path.** Each address, also each redirect, must be HTTPS to the hosts above without a user part or other port; the
listing only offers assets with the exact expected name, a positive size and a SHA-256; a download longer or shorter than
listed is refused; before the install session: size, digest, package name, pinned certificate, higher version code. Files are
in the private cache and deleted on every way out. A stored record of a stand-in download is discarded by a release build.

## Release builds and dependencies

Debug-only aids are in `app/src/debug` only. A few test accessors remain as members of main classes that nothing in a
release build calls (`debug*` functions, the tilt sensor's scripted poses, frame counters, `live` references); they are for
the shrinker to remove. Signing: see BUILDING.md; a build signed with a development key proves nothing about who made it.

Dependencies with licenses: CREDITS.md. **No vulnerability database is reachable from the build environment: the check of
the exact versions below is left to the spec team.** On 2026-12-26 QA looked these 47 versions up in the OSV database; no
known vulnerability was returned.

The 47 runtime dependencies of the release build (`gradle :app:dependencies --configuration releaseRuntimeClasspath`; the
color library is the module `:color` of this repository, see CREDITS.md):

- `androidx.activity`: activity 1.10.1, activity-ktx 1.10.1
- `androidx.annotation`: annotation 1.9.1, annotation-experimental 1.4.1, annotation-jvm 1.9.1
- `androidx.arch.core`: core-common 2.2.0, core-runtime 2.2.0
- `androidx.collection`: collection 1.4.2, collection-jvm 1.4.2
- `androidx.concurrent`: concurrent-futures 1.1.0
- `androidx.core`: core 1.16.0, core-ktx 1.16.0, core-viewtree 1.0.0
- `androidx.customview`: customview 1.0.0, customview-poolingcontainer 1.0.0
- `androidx.interpolator`: interpolator 1.0.0
- `androidx.lifecycle`: lifecycle-common 2.9.2, lifecycle-common-jvm 2.9.2, lifecycle-livedata-core 2.9.2, lifecycle-runtime 2.9.2, lifecycle-runtime-android 2.9.2, lifecycle-runtime-ktx 2.9.2, lifecycle-runtime-ktx-android 2.9.2, lifecycle-viewmodel 2.9.2, lifecycle-viewmodel-android 2.9.2, lifecycle-viewmodel-ktx 2.9.2, lifecycle-viewmodel-savedstate 2.9.2, lifecycle-viewmodel-savedstate-android 2.9.2
- `androidx.profileinstaller`: profileinstaller 1.4.0
- `androidx.recyclerview`: recyclerview 1.4.0
- `androidx.savedstate`: savedstate 1.3.1, savedstate-android 1.3.1, savedstate-ktx 1.3.1
- `androidx.startup`: startup-runtime 1.1.1
- `androidx.tracing`: tracing 1.2.0
- `androidx.versionedparcelable`: versionedparcelable 1.1.1
- `com.google.guava`: listenablefuture 1.0
- `org.jetbrains.kotlin`: kotlin-stdlib 2.2.20
- `org.jetbrains.kotlinx`: kotlinx-coroutines-android 1.10.2, kotlinx-coroutines-bom 1.10.2, kotlinx-coroutines-core 1.10.2, kotlinx-coroutines-core-jvm 1.10.2, kotlinx-serialization-bom 1.7.3, kotlinx-serialization-core 1.7.3, kotlinx-serialization-core-jvm 1.7.3
- `org.jetbrains`: annotations 23.0.0
- `org.jspecify`: jspecify 1.0.0

## Left as it is

- On Android 8 to 12 the platform has no "not exported" flag for plain registrations; their filters hold only protected
  broadcasts, which apps cannot send.
- The recent-apps picture of the settings screens is taken by the system, not the launcher (not examined here).
- A pack's own application icon (shown in the Icons screen) is loaded like any app's icon.

## Checked on the device

Emulator, Android 14, version 0.6.0.

| Check | Result |
|---|---|
| Other apps (T14) | a helper app sent every reachable component empty, malformed and odd intents and tried the closed ones (`tools/security_check.sh`): refused, no crash, no setting changed |
| Quick settings tile on a locked screen (T14a) | 3 taps flip light and dark; the lock screen stays and nothing opens |
| Permissions (T15) | each taken away while the launcher ran, and all refused from the start (`tools/permission_check.sh`): no crash, each feature shows its refused state. Found by this: calendar access given in the system's settings did not reach Home until a restart; fixed |
| Logs (T16) | `tools/log_check.py` finds none of the test data's names, messages, events, searches or places in the logs of three release sessions and one debug session |
| Agenda while locked (T16b) | frame by frame, no row before the unlock is complete; a screen reader finds none while locked |
| Traffic (T17) | weather off: no packet and no connection in 30 observed minutes. Weather on, with the stand-in: weather requests only. With an updatable icon pack: the weekly check only. Nothing identifies the user or the device in the requests |
| Debug commands (T18) | not in the release APK; in debug builds they need a permission that only the shell and the system hold |

Not checked here: the real weather services and GitHub (the emulator can't reach them), and Android versions other than 14.
