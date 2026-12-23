# Credits

## Dependencies (all resolved through Gradle; versions pinned in the build files)

| Component | Version | Licence |
|---|---|---|
| Kotlin standard library / compiler plugin | 2.2.20 | Apache-2.0 |
| kotlinx-coroutines-android | 1.10.2 | Apache-2.0 |
| androidx.core:core-ktx | 1.16.0 | Apache-2.0 |
| androidx.activity:activity-ktx | 1.10.1 | Apache-2.0 |
| androidx.recyclerview:recyclerview | 1.4.0 | Apache-2.0 |
| androidx.lifecycle:lifecycle-runtime-ktx | 2.9.2 | Apache-2.0 |
| Android Gradle Plugin (build only) | 8.13.0 | Apache-2.0 |
| JUnit (tests only) | 4.13.2 | EPL-1.0 |
| org.json:json (tests only) | 20240303 | Public domain (the 2024 releases of the reference implementation) |

Apache-2.0 and EPL-1.0 (test-only, not distributed) are compatible with GPL-3.0 use here.

## Weather data (task 005 B)

Used only while the user has weather turned on. The terms below were checked by the spec team on 2026-11-17 against
`https://open-meteo.com/en/terms`, `https://open-meteo.com/en/licence` and `https://api.met.no/doc/TermsOfService`
(answer 008): data licences, the non-commercial condition, request limits, the identifying User-Agent, `Expires` and
`If-Modified-Since`, and at most 4 decimals in coordinates match this table.

- **The weather feature depends on Open-Meteo's non-commercial condition.** The free API is for non-commercial use, and its
  terms count apps with subscriptions or advertising as commercial. The launcher has neither; if that ever changes, the
  weather source must change too.
- **Credit next to the data.** Open-Meteo's licence asks for a link next to any location where its data are displayed
  ("Weather data by Open-Meteo.com"). The credit in the weather card (one tap from the value on Home) and the rows in
  settings are links that open the source's site (and the CC BY 4.0 licence text) in the user's browser; the launcher
  makes no request for them. Data are shown as received except rounding to whole degrees and unit conversion (stated in
  settings).
- **Not in use.** MET Norway: no new data while the application is not in use. A refresh attempt is made only while the
  launcher is in the foreground with the screen on (both sources).
- **Direct connections.** MET Norway recommends a server of the project's own for mobile apps; the direct fallback stays
  until the owner decides otherwise, and is used only when the primary fails or has no data, and only with a project address
  set at build time (BUILDING.md).
- **Name.** "Yr" is not used in any name or logo.

| Source | Used for | Licence of the data | What the terms ask | How the app meets it |
|---|---|---|---|---|
| Open-Meteo (open-meteo.com), forecast API | current temperature and condition (primary) | CC BY 4.0 | attribution with a link; the free API is for non-commercial use within its rate limits | credit line "Weather data by Open-Meteo.com" in the weather card while its value is shown and in the settings' "Weather data" note; at most one forecast request per 30 min plus event attempts |
| Open-Meteo geocoding API | the place search | CC BY 4.0, place data from GeoNames (CC BY 4.0) | attribution | the settings note says place names come from Open-Meteo.com's geocoding; this file credits GeoNames |
| MET Norway (api.met.no), Locationforecast 2.0 compact | fallback when Open-Meteo fails or has no data | CC BY 4.0 and the Norwegian Licence for Open Government Data (NLOD) 2.0 | identify the client with a User-Agent naming the application and a contact (website or e-mail); honour `Expires` and send `If-Modified-Since`; at most 4 decimals in coordinates; credit MET Norway | `User-Agent: Weir/<version> (open-source launcher; <projectUrl>)` (names the app and the project, never the user or device; the project URL is a placeholder until the owner names it); requests are skipped before `Expires` and send `If-Modified-Since`; coordinates are cut to 4 decimals; credit line "Weather data from MET Norway" while its value is shown |

No SDK of either service is used; requests go through the platform's own HTTPS stack.

## Device settings search index (task 002)

Generated from the Android Open Source Project Settings app (https://android.googlesource.com/platform/packages/apps/Settings,
tag android-14.0.0_r75) and strings from platform/frameworks/base (same tag). Copyright The Android Open Source Project,
licensed under the Apache License 2.0. The licence text and NOTICE ship in `app/src/main/assets/settings_index/` and inside the
app package (`assets/settings_index/`). Generator: `tools/settings-index/`. Regenerated in round 3 from the same tag with six extras-needing entry points left out.

## Icons (task 002)

Dot-button, picker and search-row symbols are original vector drawings made for this project (GPL-3.0). No third-party
artwork was added.

## Assets

* Round 2: the app-store row symbol `ic_store.xml` and the "show more" chevron are original vector drawings made for this project, GPL-3.0. No new third-party material.

* App icon and the settings-row glyph (`res/drawable/ic_launcher_foreground.xml`, `ic_settings.xml`):
  original vector drawings made for this project, GPL-3.0.
* The strip's favourites (★) and more (…) markers are ordinary text glyphs from the system font.
* No third-party images or icon sets are used. The one bundled font is listed under "Fonts".

## Licence text

`LICENSE` contains the GNU General Public License version 3 as published by the Free Software Foundation
(copied verbatim from the licence file shipped inside the JDK installation's `legal` folder, since
downloading was not available).

## Round 3
No new third-party code or artwork. The committed `keystore/debug.keystore` is a throwaway key generated for this project.

## Round 4
No new third-party code or artwork. New original test helpers: `:a11yprobe` (debug-only accessibility-service probe), `bulk1`-`bulk3` sample flavours
(generated by `tools/gen-bulk.sh`) and the measuring scripts `tools/coldstart.sh`, `tools/firsttouch.sh`; all signed with the committed debug keystore.

## Round 5
No new third-party code, dependency or artwork. New original assets: 14 vector drawables for the dot button (`ic_sym_*` x10 symbols for the icon chooser, `ic_dot_flashlight`, `ic_dot_lock`, `ic_dot_work`), drawn for this project.
New original test helpers: `:samples` flavours `webA` and `webB` (two browsers that handle the web-search action), notifier scenarios (action buttons, reply, call, progress, groups), an a11yprobe `perform` command and
`tools/r5_coldrun.sh`, `tools/r5_rowgrowth.py`; all signed with the committed debug keystore.

## Round 6
No new third-party code, dependency or artwork. New original code: loading skeleton, snack pill, install-time store, label/icon disk caches, panel ordering helper; all signed with the committed debug keystore.

## Round 7
No new third-party material: the swipe indicator symbols, the picker's top-marker glyph and the test widgets are drawn in code or original vectors.

## Round 8
No new third-party code, dependency or artwork. New original code: section placement function, scrub spotlight, row clip view, hint state helper, layout-direction sync, spelling test; all APKs signed with the committed debug keystore.

## Round 12
No new third-party code, artwork or libraries. The Hebrew relative-time strings (`values-iw`), the swipe rule, the top-area and reorder motion and the test scripts (`tools/r12_*.sh`, `tools/r12_ui.py`) are our own work.

## Round 13
No new third-party code, dependency, artwork or library. New original code: the scrub-time model hold, the hidden warm-up twin of the strip, the picker's indicator placement, label direction handling, widget size push, halo gradient and the scripts `tools/r13_*`. Two sample flavours (`tags`, `athome`) were added to `samples/`; all APKs are signed with the committed debug keystore.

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

Used by Daylight, Night, Pure black and Glass. The file was taken from the Maven Central artifact
`org.webjars.npm:typeface-inter:3.18.1`, cut to weights 200 to 700 and to Latin, Greek, Cyrillic and common symbols with
`tools/fonts/make-inter.sh`. The OFL allows bundling with GPL-3.0 software. DM Sans and Atkinson Hyperlegible, which the task
names for Wallpaper tint and Paper, are not bundled: the platform's own font stands in for them.

## Task 008
Everything else is original work for this project (GPL-3.0): the six looks, the theme previews, the clock layouts, the alarm,
steps, screen-time and battery symbols, and the test helper's wallpapers.
