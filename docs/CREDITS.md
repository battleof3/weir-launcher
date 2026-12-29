# Credits

## Dependencies (all resolved through Gradle; versions pinned in the build files)

Everything in the release build's runtime classpath (`gradle :app:dependencies --configuration releaseRuntimeClasspath`,
2026-12-25, task 011 C4). All are under the Apache License 2.0. The `-bom` rows only fix versions and hold no code.

| Component | Version | License |
|---|---|---|
| androidx.activity:activity-ktx | 1.10.1 | Apache-2.0 |
| androidx.activity:activity | 1.10.1 | Apache-2.0 |
| androidx.annotation:annotation-experimental | 1.4.1 | Apache-2.0 |
| androidx.annotation:annotation-jvm | 1.9.1 | Apache-2.0 |
| androidx.annotation:annotation | 1.9.1 | Apache-2.0 |
| androidx.arch.core:core-common | 2.2.0 | Apache-2.0 |
| androidx.arch.core:core-runtime | 2.2.0 | Apache-2.0 |
| androidx.collection:collection-jvm | 1.4.2 | Apache-2.0 |
| androidx.collection:collection | 1.4.2 | Apache-2.0 |
| androidx.concurrent:concurrent-futures | 1.1.0 | Apache-2.0 |
| androidx.core:core-ktx | 1.16.0 | Apache-2.0 |
| androidx.core:core-viewtree | 1.0.0 | Apache-2.0 |
| androidx.core:core | 1.16.0 | Apache-2.0 |
| androidx.customview:customview-poolingcontainer | 1.0.0 | Apache-2.0 |
| androidx.customview:customview | 1.0.0 | Apache-2.0 |
| androidx.interpolator:interpolator | 1.0.0 | Apache-2.0 |
| androidx.lifecycle:lifecycle-common-jvm | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-common | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-livedata-core | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-runtime-android | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-runtime-ktx-android | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-runtime-ktx | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-runtime | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-viewmodel-android | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-viewmodel-ktx | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-viewmodel-savedstate-android | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-viewmodel-savedstate | 2.9.2 | Apache-2.0 |
| androidx.lifecycle:lifecycle-viewmodel | 2.9.2 | Apache-2.0 |
| androidx.profileinstaller:profileinstaller | 1.4.0 | Apache-2.0 |
| androidx.recyclerview:recyclerview | 1.4.0 | Apache-2.0 |
| androidx.savedstate:savedstate-android | 1.3.1 | Apache-2.0 |
| androidx.savedstate:savedstate-ktx | 1.3.1 | Apache-2.0 |
| androidx.savedstate:savedstate | 1.3.1 | Apache-2.0 |
| androidx.startup:startup-runtime | 1.1.1 | Apache-2.0 |
| androidx.tracing:tracing | 1.2.0 | Apache-2.0 |
| androidx.versionedparcelable:versionedparcelable | 1.1.1 | Apache-2.0 |
| com.google.guava:listenablefuture | 1.0 | Apache-2.0 |
| org.jetbrains.kotlin:kotlin-stdlib | 2.2.20 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-coroutines-android | 1.10.2 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-coroutines-bom | 1.10.2 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm | 1.10.2 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-coroutines-core | 1.10.2 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-serialization-bom | 1.7.3 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-serialization-core-jvm | 1.7.3 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-serialization-core | 1.7.3 | Apache-2.0 |
| org.jetbrains:annotations | 23.0.0 | Apache-2.0 |
| org.jspecify:jspecify | 1.0.0 | Apache-2.0 |
| `:color` (part of Material Color Utilities, below) | commit 8c8ceee | Apache-2.0 |

Build and tests only, not distributed:

| Component | Version | License |
|---|---|---|
| Kotlin compiler plugin | 2.2.20 | Apache-2.0 |
| Android Gradle Plugin | 8.13.0 | Apache-2.0 |
| JUnit | 4.13.2 | EPL-1.0 |
| org.json:json | 20240303 | Public domain |
| Robolectric (one unit test) | 4.14.1 | MIT |
| Android runtime for Robolectric (`android-all-instrumented`) | 15-robolectric-12650502-i7 | Apache-2.0 |

Apache-2.0 is compatible with GPL-3.0. No vulnerability database is reachable from the build environment, so these versions
have not been checked for known vulnerabilities: that check is left to the spec team (SECURITY.md).

**License texts in the app (release APK, `assets/`).** One per font (`fonts/inter_LICENSE.txt`, `fonts/dm_sans_OFL.txt`,
`fonts/atkinson_OFL.txt`, `fonts/quicksand_OFL.txt`, `fonts/nunito_OFL.txt`), the color library's Apache-2.0
(`licenses/material_color_utilities_LICENSE.txt`) and the settings index's (`settings_index/LICENSE`, `NOTICE`). Assets are not
touched by code or resource shrinking.

**Cut-down fonts.** Inter, DM Sans and Atkinson Hyperlegible are subsets (below). Their OFL headers declare no Reserved Font
Name, so a modified copy may keep the name ("Inter" is a trademark of Rasmus Andersson; the font is used under its own name,
unchanged in design). Quicksand's OFL does reserve its name; Quicksand and Nunito are shipped unmodified.

## Material Color Utilities (task 014)

The Gradle module `:color` holds a part of Google's Material Color Utilities (Copyright Google LLC, Apache License 2.0), copied
unchanged from the Android Open Source Project, `platform/external/libmonet`
(https://android.googlesource.com/platform/external/libmonet), commit `8c8ceee765eead7e58387dda333c44a9e5f94c17`: `hct`,
`palettes/TonalPalette`, `contrast` and `utils`. License text: `color/LICENSE`; the list of files: `color/NOTICE.md`.

## Weather data (task 005 B)

Used only while the user has weather turned on. The terms below were checked by the spec team on 2026-11-17 against
`https://open-meteo.com/en/terms`, `https://open-meteo.com/en/licence` and `https://api.met.no/doc/TermsOfService`
(answer 008): data licenses, the non-commercial condition, request limits, the identifying User-Agent, `Expires` and
`If-Modified-Since`, and at most 4 decimals in coordinates match this table.

- **The weather feature depends on Open-Meteo's non-commercial condition.** The free API is for non-commercial use, and its
  terms count apps with subscriptions or advertising as commercial. The launcher has neither; if that ever changes, the
  weather source must change too.
- **Credit next to the data.** Open-Meteo's license asks for a link next to any location where its data are displayed
  ("Weather data by Open-Meteo.com"). The credit is in the weather card (a long press on the value on Home, and a tap where
  the tap doesn't open a weather app; task 024 D1 releases the "one tap" rule) and in the rows in
  settings. Both are links that open the source's site (and the CC BY 4.0 license text) in the user's browser; the launcher
  makes no request for them. Data are shown as received except rounding to whole degrees and unit conversion (stated in
  settings).
- **Not in use.** MET Norway: no new data while the application is not in use. A refresh attempt is made only while the
  launcher is in the foreground with the screen on (both sources).
- **Direct connections.** MET Norway recommends a server of the project's own for mobile apps; the direct fallback stays
  until the owner decides otherwise, and is used only when the primary fails or has no data, and only with a project address
  set at build time (BUILDING.md).
- **Name.** "Yr" is not used in any name or logo.

| Source | Used for | License of the data | What the terms ask | How the app meets it |
|---|---|---|---|---|
| Open-Meteo (open-meteo.com), forecast API | current temperature and condition (primary) | CC BY 4.0 | attribution with a link; the free API is for non-commercial use within its rate limits | credit line "Weather data by Open-Meteo.com" in the weather card while its value is shown and in the settings' "Weather data" note; at most one forecast request per 30 min plus event attempts |
| Open-Meteo geocoding API | the place search | CC BY 4.0, place data from GeoNames (CC BY 4.0) | attribution | the settings note says place names come from Open-Meteo.com's geocoding; this file credits GeoNames |
| MET Norway (api.met.no), Locationforecast 2.0 compact | fallback when Open-Meteo fails or has no data | CC BY 4.0 and the Norwegian License for Open Government Data (NLOD) 2.0 | identify the client with a User-Agent naming the application and a contact (website or e-mail); honor `Expires` and send `If-Modified-Since`; at most 4 decimals in coordinates; credit MET Norway | `User-Agent: Weir/<version> (open-source launcher; <projectUrl>)` (names the app and the project, never the user or device; the project URL is a placeholder until the owner names it); requests are skipped before `Expires` and send `If-Modified-Since`; coordinates are cut to 4 decimals; credit line "Weather data from MET Norway" while its value is shown |

No SDK of either service is used; requests go through the platform's own HTTPS stack.

## Arcticons (task 010)

The launcher can use, download and install the icon pack Arcticons, by the Arcticons Team
(https://github.com/Arcticons-Team/Arcticons): app code GPL-3.0, icons CC BY-SA 4.0. **Nothing of it is included** in this
repository or in the app: the pack stays a separate app, installed by the user from the project's own releases (or, in the build
without the installer, from F-Droid). The app credits the project in Settings › About. The repository holds only facts about it:
the package names, the release file names and the SHA-256 of its signing certificate.

The test packs (`testpacks/`, art generated by `tools/gen-testpack-art.py`), the "Monogram" sample and the release-listing
stand-in are original work made for this project (GPL-3.0). The test packs' two signing keys are throwaway keys generated for it.

## Device settings search index (task 002)

Generated from the Android Open Source Project Settings app (https://android.googlesource.com/platform/packages/apps/Settings,
tag android-14.0.0_r75) and strings from platform/frameworks/base (same tag). Copyright The Android Open Source Project,
licensed under the Apache License 2.0. The license text and NOTICE ship in `app/src/main/assets/settings_index/` and inside the
app package (`assets/settings_index/`). Generator: `tools/settings-index/`. Regenerated in round 3 from the same tag with six extras-needing entry points left out.

## Icons (task 002)

Dot-button, picker and search-row symbols are original vector drawings made for this project (GPL-3.0). No third-party
artwork was added.

## Assets

* Round 2: the app-store row symbol `ic_store.xml` and the "show more" chevron are original vector drawings made for this project, GPL-3.0. No new third-party material.

* App icon and the settings-row glyph (`res/drawable/ic_launcher_foreground.xml`, `ic_settings.xml`):
  original vector drawings made for this project, GPL-3.0.
* The strip's favorites (★) and more (…) markers are ordinary text glyphs from the system font.
* No third-party images or icon sets are used. The bundled fonts are listed under "Fonts".

## License text

`LICENSE` contains the GNU General Public License version 3 as published by the Free Software Foundation
(copied verbatim from the license file shipped inside the JDK installation's `legal` folder, since
downloading was not available).

## Round 3
No new third-party code or artwork.

## Round 4
No new third-party code or artwork. New original test helpers: `:a11yprobe` (debug-only accessibility-service probe), `bulk1`-`bulk3` sample flavors
(generated by `tools/gen-bulk.sh`) and the measuring scripts `tools/coldstart.sh`, `tools/firsttouch.sh`.

## Round 5
No new third-party code, dependency or artwork. New original assets: 14 vector drawables for the dot button (`ic_sym_*` x10 symbols for the icon chooser, `ic_dot_flashlight`, `ic_dot_lock`, `ic_dot_work`), drawn for this project.
New original test helpers: `:samples` flavors `webA` and `webB` (two browsers that handle the web-search action), notifier scenarios (action buttons, reply, call, progress, groups), an a11yprobe `perform` command and
`tools/r5_coldrun.sh`, `tools/r5_rowgrowth.py`.

## Round 6
No new third-party code, dependency or artwork. New original code: loading skeleton, snack pill, install-time store, label/icon disk caches, panel ordering helper.

## Round 7
No new third-party material: the swipe indicator symbols, the picker's top-marker glyph and the test widgets are drawn in code or original vectors.

## Round 8
No new third-party code, dependency or artwork. New original code: section placement function, scrub spotlight, row clip view, hint state helper, layout-direction sync, spelling test; APKs signed with the development key.

## Round 12
No new third-party code, artwork or libraries. The Hebrew relative-time strings (`values-iw`), the swipe rule, the top-area and reorder motion and the test scripts (`tools/r12_*.sh`, `tools/r12_ui.py`) are our own work.

## Round 13
No new third-party code, dependency, artwork or library. New original code: the scrub-time model hold, the hidden warm-up twin of the strip, the picker's indicator placement, label direction handling, widget size push, halo gradient and the scripts `tools/r13_*`. Two sample flavors (`tags`, `athome`) were added to `samples/`; all APKs are signed with the development key.

## Round 14
No new third-party code, dependency, artwork or library. New original code: `LowPlacement`, `HeadsUp` (reads two dimensions of the platform's system UI at run time by name; no code or resources copied), `HeightSnap`, `TickSeekBar`, the first-launch fade, the dismissal and top-area clipping fixes, the `headsup` scenario of the test helper and `tools/r14_*.sh` / `tools/r14_ui.py`. The emulator's AOSP system UI resources were only looked at on the device to measure the heads-up card (`aapt2 dump` of the image's own APK, outside the repository); nothing from them is included.

## Round 15
No new third-party code, dependency or artwork in the app. New: the weather condition symbols (`ic_wx_*`) and the agenda
action symbol (`ic_dot_agenda`) are original vector drawings made for this project (GPL-3.0); the Hebrew translation is our
own. Test-only dependency: `org.json:json` (released into the public domain by its author since late 2023; unit tests only, not distributed). New original tools: `tools/weather-standin.py`, `tools/net-traffic.sh`, `tools/net_traffic_poll.py`
and the calendar fixture of `:notifier`. Weather data: see "Weather data" above.

## Round 17 (task 006)
No new third-party code, dependency, library or artwork. New original work made for this project (GPL-3.0): the media symbols
(`ic_media_play`, `ic_media_pause`, `ic_media_prev`, `ic_media_next`, `ic_media_note`), the weather refresh animations
(`WeatherAnim`, drawn with the platform's Canvas and animators), the media card and controller, and the test helper's
`MediaService` (its artwork is generated in code).

## Fonts (task 008)

| Font | Version | License | Files |
|---|---|---|---|
| Inter, by The Inter Project Authors (https://github.com/rsms/inter) | 3.18 | SIL Open Font License 1.1 | `app/src/main/assets/fonts/inter_var.ttf`, license text `inter_LICENSE.txt` beside it |
| DM Sans, by The DM Sans Project Authors (https://github.com/googlefonts/dm-fonts) | Google Fonts repository, commit ba5b6e57 | SIL Open Font License 1.1 | `app/src/main/assets/fonts/dm_sans_var.ttf`, license text `dm_sans_OFL.txt` beside it |
| Quicksand, by The Quicksand Project Authors (https://github.com/andrew-paglinawan/QuicksandFamily) | Google Fonts repository, commit ba5b6e57 | SIL Open Font License 1.1 | `app/src/main/assets/fonts/Quicksand[wght].ttf`, license text `quicksand_OFL.txt` beside it |
| Nunito, by The Nunito Project Authors (https://github.com/googlefonts/nunito) | Google Fonts repository, commit ba5b6e57 | SIL Open Font License 1.1 | `app/src/main/assets/fonts/Nunito[wght].ttf`, license text `nunito_OFL.txt` beside it |
| Atkinson Hyperlegible, by the Braille Institute of America | Google Fonts repository, commit ba5b6e57 | SIL Open Font License 1.1 | `app/src/main/assets/fonts/atkinson_regular.ttf`, `atkinson_bold.ttf`, license text `atkinson_OFL.txt` beside them |

Quicksand and Nunito (Cat café) are shipped as the spec team supplied them, unmodified; their SHA-256 sums are those of the manifests
(`39c9b642…77e1cc` and `bb55a5ca…e85207`).

Inter is used by Daylight, Night, Pure black, Frosted glass, Glass, Aero, Skeuomorphic and Hive. The file was taken from the Maven Central artifact
`org.webjars.npm:typeface-inter:3.18.1`, cut to weights 200 to 700 and to Latin, Greek, Cyrillic and common symbols with
`tools/fonts/make-inter.sh`. The OFL allows bundling with GPL-3.0 software.

DM Sans (Wallpaper tint) and Atkinson Hyperlegible (Paper) come from the files the spec team supplied, whose MANIFEST.md names each
file's origin and SHA-256. `tools/fonts/make-theme-fonts.sh` checks the sums, cuts DM Sans to optical size 14 and weights 300 to 700,
and keeps the same characters as for Inter.

## Task 008
Everything else is original work for this project (GPL-3.0): the six looks, the theme previews, the clock layouts, the alarm,
steps, screen-time and battery symbols, and the test helper's wallpapers.

## Icons by app category (task 013 A5)

`ic_appcat_*.xml` (game, audio, video, image, social, news, maps, productivity, accessibility, general) are original line art
drawn for this project, GPL-3.0 like the rest. They are not taken from any icon pack.

## Tasks 014 and 015
Apart from the color module above, everything is original work for this project (GPL-3.0): the second variants, the six new
wallpapers (drawn in code from the task's description), the plates and sticky notes (drawn in code, no image files), the symbols of
the flip action and the quick settings tile, and the new test pack icons.

## Strip companions (task 018)
The ten companions (bee, pencil, bubble, needle and thread, paw print, sun, cat, moon, kite, spark), every cat pose, their
movements, the cat's timing and the code are original line art and original work of this project (GPL-3.0), made from the task's
description only. Nothing is copied, traced or converted from any existing picture, sprite sheet or program. They are drawn as
shapes in code (`companion/Art.kt`, `companion/CatArt.kt`); no image files are bundled.

## Tasks 020 to 022
Original work for this project (GPL-3.0): the jump symbols, the letters' tilt, and the test helpers (the test keyboard with its plain drawn keys and
the sample app "Weather and Calendar").
