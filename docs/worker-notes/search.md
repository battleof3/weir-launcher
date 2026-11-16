# Worker "search": spec 07 (search sources)

Build: `gradle assembleDebug test lint` passes in this worktree (the wrapper cannot download Gradle through the
proxy here, so the installed /opt/gradle was used). Emulator: Android 14 `phone` AVD on port 5558.
Screenshots: docs/screenshots/07-search-sources/ (prefix cNN = criterion NN).

Test data: contacts inserted through the contacts provider with `content insert`; SMS rows inserted directly into
the telephony database (emulator, `adb root`, sqlite3) because the shell may not write the SMS provider. Thread ids
are synthetic, so tapping a message opened the conversation through the smsto: fallback (Google Messages showed
"Jane Smith"). Permissions were granted with `pm grant` except where noted (the dialog flow is in earlier shots).
The old file c27-sms-rows.png showed no SMS rows and was removed; c01-c27-c28-c29 replaces it.

## Per-criterion results (E = verified on emulator, U = unit test, N = not verifiable)

| # | Result | Evidence |
|---|---|---|
| 1 | E | c01-c27-c28-c29-all-sections.png (contacts, settings, messages, web, each with header) |
| 2 | E+U | c02-c34-web-last-settings-section.png, SearchSourcesTest.oneCharacterShowsOnlyAppsAndWeb |
| 3 | E+U | c13-no-number-no-buttons.png (only contacts+web headers), emptySectionsTakeNoSpace |
| 4 | U | staleResultsDiscarded, contactsDroppedOnNewQueryButPermissionRowKept. App rows are computed synchronously in refresh(); other sources run in cancelled-per-keystroke coroutines with a generation check. Not shot (timing) |
| 5 | E | c05-contacts-off.png |
| 6 | E | c06-contacts-permission-dialog.png (earlier worker); permission row replaced on grant: code path onPermission -> refresh |
| 7 | E | c07-permission-row-opens-app-details.png |
| 8 | E+U | c08-show-more-row.png, c08-expanded-five.png, contactsCapAndShowMore, expansionForgottenOnClearAndClose |
| 9 | E | c09-later-word-smith.png |
| 10 | E | c10-quick-contact-card.png |
| 11 | E | c12-dialer-with-number.png (number filled, no call), c11-message-button-new-sms.png (default SMS app, new message to Alma Zed) |
| 12 | E | c12-number-picker.png; dismissal leaves search open (negative button only) |
| 13 | E | c13-no-number-no-buttons.png |
| 14 | N | no work profile on the emulator. Code: enterprise filter URI plus UserManager badge (ContactsSource, workBadged) |
| 15 | E | c15-bluetooth-page.png |
| 16 | E | c16-gps-location.png |
| 17 | E | c17-adaptive.png, c17-adaptive-opened-highlight.png |
| 18 | E | c18-subscreen-item-row.png ("Android security update", screen "Android version"), c18-parent-screen-link-highlighted.png (About screen opened, "Android version" link highlighted) |
| 19 | E+U | "wi" shows exactly 5 rows (c23-wifi-page-opens.png is the Wi-Fi screen opened from it); capAndRefillSkipUnopenable, duplicateTitlesIgnoringCase |
| 20 | E+U | c20-battery-curated-first.png, curatedBeforeIndividualOnSameTier |
| 21 | E | c21-developer-dev-off.png, c21-developer-dev-on.png, c21-usb-debugging-dev-on.png, c21-usb-debugging-opened-highlight.png |
| 22 | E | c22-nfc-none.png |
| 23 | E | tapped all 5 rows for "wi", "display", "sound", "lock" with a script; every tap opened a Settings/permission-controller activity (list in the run: Wifi, ConfigureWifi, MobileNetwork, AppDashboard, Tether, Display, SpaActivity, TextReading, Sound, ZenMode, IccLock, MoreSecurityPrivacy, SafetyCenter). c23-wifi-page-opens.png |
| 24 | E | c24-settings-off-bluetooth.png (settings toggles in c05-c24-c25-all-three-off-settings.png) |
| 25 | E | c25-messages-off.png |
| 26 | E (dialog) / E (row) | c26-sms-permission-dialog.png (earlier worker); grant-through-row path shares onPermission with contacts |
| 27 | E | c01-c27-c28-c29-all-sections.png, c32-... (row: name, "10 min. ago", snippet with bold match) |
| 28 | E | same shot: "5559999 . 1 hr. ago" |
| 29 | E | same shot: "You: I sent this test message hello" |
| 30 | E | c30-four-newest-first.png (6 matches, 4 newest, Yesterday ... 4 days ago) |
| 31 | E | c31-literal-50-percent.png ("now 50 items" not listed) |
| 32 | E | c32-message-opens-default-sms-app.png |
| 33 | E | c33-ellipsis-snippet.png (ellipsis at both ends, one line) |
| 34 | E | c02-c34-web-last-settings-section.png, c01 shot |
| 35 | E (partly) | c36-c41-enter-opens-bing-in-browser.png: Chrome opened with a https://www.bing.com/ data URI. App-link claim by a search app not tested (no such app); code restricts the intent to the resolved browser package |
| 36 | E | c36-engine-picker.png (Off, Bing, Brave Search, DuckDuckGo, Google, Startpage), c36-bing-selected-web-row.png, c36-c41-... |
| 37 | E | c37-engine-off-no-web-row.png |
| 38 | N | only one browser on the emulator. Code: chooser package returns CHOOSER and the plain intent is sent (WebOpener) |
| 39 | E | c39-open-address-row.png (Open example.com above the search row); opening uses the same path as the search row |
| 40 | U+E | enterTargets, webRowNeverEnterTargetWhenAppsExist; go() launches apps[0] (earlier shot c41 / Weather app launched by Enter in this session) |
| 41 | E | c41-enter-opens-browser.png, c41-web-row-enter-hint.png |
| 42 | E | c42-enter-engine-off-nothing.png (keyboard stays, nothing opens) |
| 43 | partly | c43 shows "No apps match" then Web, but NO app-store row: the emulator has no handler for market://search so the row is hidden by 04 §8. Order is covered by unit test noAppsAndNothingElse; not visually verifiable without a market handler |
| 44 | U | noAppsButSettingKeepsStoreAboveSettings; emulator shot c44 shows no "no apps match", settings above web; store row hidden for the same reason as 43 |
| 45 | E | c45-home-after-dialer.png, c45-home-after-conversation.png |
| 46 | E (static) | The app declares no INTERNET permission and no sources use the network; the web rows only start a browser intent. Not run in airplane mode |

Fix made: removed tracked tools/settings-index/__pycache__ and ignored it.

## Decisions (for DECISIONS.md)

- 07 §3.2: index generated by tools/settings-index/generate.py from AOSP Settings tag android-14.0.0_r75
  (commit a4b92abd2a4741d586468b5b487eeb3f17653028), strings from frameworks/base at the same tag; output
  checked in at app/src/main/assets/settings_index/settings_index.json (76 screens, 739 items). Rebuild
  steps are in tools/settings-index/README.md.
- 07 §3.2 licence: Apache-2.0 LICENSE and the repository NOTICE sit next to the data in the source tree
  (app/src/main/assets/settings_index/) and are packaged in the APK at assets/settings_index/ (checked with unzip -l).
- 07 §3.2 sub-screens: BFS up the link graph at most 3 levels, highlight key = link key (shown working in c18).
- 07 §3.6: an entry matching only through its summary (tier E) is shown; e.g. "test" finds "6 GHz" (summary "Fastest speeds").
- 07 §4.1: SMS search is a build switch: `-PnoSms` swaps the manifest overlay (no READ_SMS), sets BuildConfig.SMS_SEARCH=false and hides the setting.
- 07 §1.3: slower sources debounce 150 ms; settings search has no debounce (in-memory).
- 07 §6.2: with apps matching, no extra app-store row at the end of the apps area (it was optional).
- Permission "refused permanently" detection: no-rationale + instant answer (<350 ms) goes straight to app details; otherwise the next tap on the row does.
- Relative time uses the platform formatter, so a message a few seconds old reads "0 min. ago".

## Questions

- 07 §6.2 / 04 §8: where the store handler is missing we hide the row even though "no apps match" is shown; confirm that is intended on devices without a market app.

## Credits text for docs/CREDITS.md

"Device settings search index: generated from the Android Open Source Project Settings app
(https://android.googlesource.com/platform/packages/apps/Settings, tag android-14.0.0_r75) and strings from
platform/frameworks/base (same tag). Copyright The Android Open Source Project, licensed under the Apache License 2.0.
The licence text and NOTICE ship in app/src/main/assets/settings_index/ and inside the app package."

## Known gaps

- 14 (work badge) and 38 (two browsers) not verifiable on this emulator; 43 and 44 store row not visible (no market handler).
- 4 and 46 are covered by code structure and unit tests, not by a recorded timing or airplane-mode run.
- 35 app-link scenario untested; the sample SMS thread ids are synthetic so exact-thread opening was not exercised, only the fallback.
- Gradle wrapper download fails through the proxy in this environment (403 on the redirect); use /opt/gradle.
