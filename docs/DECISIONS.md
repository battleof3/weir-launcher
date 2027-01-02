# Decisions in force

Choices where the spec left room, grouped by area. Only what is true now; superseded entries are gone (git keeps
them, and the full round-by-round log of rounds 1 to 14 is in `docs/history/DECISIONS-r1-r14.md`). Task, spec and
answer numbers name what an entry implements; later answers and tasks win over earlier specs.

## Project, build, signing
- **UI toolkit:** Android Views with custom-drawn views, no Compose, no Material library (per-frame control, cheap long lists). minSdk 26, targetSdk 36.
- **Name:** "Weir" (answer 005), only in the `app_name` string resource; package stays `dev.cleanroom.launcher`. No launcher-icon entry, so the launcher does not list itself.
- **Signing (011 C4):** no key is in the repository. The build creates two development keys per machine in `~/.weir-dev-keys` (one for every module, one for the test packs) with random passwords and keeps them. A release build is signed only with a key the owner supplies (`releaseStoreFile` and so on, docs/BUILDING.md) and comes out unsigned without one; measurements use a third key (`tools/sign-measure.sh`).
- **Release builds are shrunk but not renamed** (`-dontobfuscate`): the code is open, and crash reports stay readable. Shrinking took the APK from 4.37 MB to about 2 MB.
- **Package visibility:** a `<queries>` entry for MAIN/LAUNCHER activities (plus web search, `market://`, system UI). `QUERY_ALL_PACKAGES` is deliberately not used.
- **Message search is a build switch:** `-PnoSms` removes `READ_SMS` (separate manifest overlay) and hides the setting.
- **Persistence:** SQLite (favorites, launch history, search history, dot assignments) written by one IO thread right after each change; settings in SharedPreferences, read live without restart. Home's first frame waits for settings and favorites (see Performance).
- **Single Home activity:** `singleInstance`, portrait only, handles its own configuration changes. A density, font-scale or size-step change calls `recreate()` and restores an open list (section) or search (query).
- **Settings are a task of their own** (012 D): `SettingsActivity` is `singleTask` with the affinity `<package>.settings`, started by `Intents.settings()`; the Icons screen and the theme page share the affinity. It is a standard task, listed in the recent apps as "Weir settings". Until round 24 it was a task of Home's type, because a per-app language change threw an exception while settings sat in the background; with the separate affinity that did not happen in more than 15 changes in different states. Back on the first screen ends the task with `finishAndRemoveTask()`.
- **American spelling** (owner's decision, round 31) in names, comments, documents and file names. `tools/spelling.py` lists British spellings outside the exceptions; `SpellingTest` guards the texts users see. What stays, and why:
  - the SQL table `favourites` (`Db.kt`, its test and the tools that fill it): it exists on every device under this name;
  - the texts in `values-en-rGB`: for phones set to British English;
  - search words such as `optimisation`, `colour` and `aeroplane` in `CuratedPages.kt` and the settings index from Android's sources: a page is found by either spelling;
  - the word lists of `SpellingTest` and `tools/spelling.py`: the words they look for;
  - license texts, an address in CREDITS and one quotation from the specification: not our words;
  - raw logs and measurements under `docs/history/worker-notes` and `docs/screenshots`, with the platform's own names (`onCancelled`, `isResizeable`);
  - four places in `docs/history` whose subject is the spelling itself;
  - earlier commit messages, and the files' old names in them: history is not rewritten.
  "Ochre", "disc" and "sideways" are American too; the first two are also parts of stored ids.

## App list and sorting
- **Row geometry:** fixed-height rows so the strip can center sections exactly (`CompactRows`, 012 H; base values at the 1.00 size step): app list 39.6 dp rows, 27 dp icons, 15.1 sp labels; search results 54 dp (messages 57.6 dp); action picker 50.4 dp with 32.4 dp icons. That is 10 % less than before, and labels about 1 sp less. At the default step an app-list row is about 45.5 dp high, just under 48 dp, as the task asks for. Favorites (44 dp base), the panel and the reorder screen are unchanged. 34 dp letter column, 16 dp start padding. Section letters sit beside the first row of each section, not in header rows.
- **Normalization (spec 01 §2):** ICU `Any-Latin` (API 29+), lower-case with `Locale.ROOT`, NFD accent stripping plus a small table (ß, ø, æ, œ, đ, ð, ł, þ, ı). Accent folding applies even without transliteration. On API 26-28 non-Latin labels go under `#` and match on their own characters.
- **Cyrillic and Han (answers 001, 003):** the platform transliteration is accepted as is: "Яндекс" files under `A`; Han characters use the pinyin reading whatever the device language ("東京" under D); no Japanese dictionary or hand-made table. Hebrew labels are transliterated (a label that transliterates to a non-letter goes to `#`; the Camera app with a Hebrew label sits under M).
- **Extra section (spec 01 §3/§6):** first row is the launcher-settings entry (sliders icon, marked "..."), then up to 10 newly installed apps (first seen in the last 3 days, newest first, personal before work on ties).
- **Newly installed (answers 011 §1 and 012 §1):** new for 3 days. In the launcher's own profile that counts from the system's first install time. In any other profile it counts from the moment the launcher learned of the package: the install callback, or the read that met it first. `InstallTimes` keeps every package seen per profile in `files/profile-packages.tsv`; what is in it is not new when it comes back. It leaves the record when the system reports its removal or a read finds it not installed. Disabled, suspended, paused and unmounted packages stay. The first read of a profile lists nothing as new.
  - A read that returns no app at all is not taken as a read: no managed profile is without apps, and it would make everything new later.
  - Work apps that were disabled at a profile's first read can't be seen by a launcher. Enabled later, they are met for the first time and so count as new.
  - Installed into both profiles within a minute, both copies take the system's time, so they stay a pair in the list.
  - Update from an older build: its few stored times are kept, and the next read counts as the profile's first.
- **Is a package gone?** `notInstalled` asks with `MATCH_UNINSTALLED_PACKAGES` and looks at the installed flag, so an app on unmounted storage is not taken for uninstalled (favorites and the dot button use this too).
- **Section gap (answer 006 S1, answer 023):** 32 dp at the default size step, 25 dp at the smallest and 41.7 dp at the largest, above the first row of every section including `#` and the extra section, as an item decoration; the same gap in the action picker between letters.
- **Most-used ordering:** the usage snapshot is taken when the list opens; it never reorders on screen. Package changes while open animate as row insert/remove (120 ms) and keep the snapshot. Usage = 28-day counts with the 60 s rule; search history is a separate table; rows older than 30 days are pruned.
- **Package changes:** every callback or profile broadcast triggers a debounced (120 ms) re-read of all profiles; a profile that fails to read keeps its previous entries. What is remembered for an entry that isn't listed: "Unavailable apps".
- **Work profile:** a locked profile is treated like an unavailable one; a paused profile's entries are drawn dimmed. Tapping a dimmed row launches through `LauncherApps.startMainActivity` (the system's own unpause prompt); not recorded in usage. Dimmed launches never call `requestQuietModeEnabled`.
- **Caching:** labels and normalized forms cached on disk per component (APK stamp); icons of all entries likewise (24 MB memory cache, about 430 icons at 400 dpi, demand-first queue, failed loads retry after 1, 2, 3 s; availability callbacks do not evict icons). The entry list itself is never cached (live query every start).
- **Pull-down at the top of the list** (more than 1/8 of the list's height) returns to Home; so does a quick flick down there (released within 300 ms after at least 1/16 of the height, `PULL_FLICK_MS`), however few move events the drag delivers (QA r19 part 1, 001 #29).
- **Options sheet:** bottom dialog; Uninstall for system apps shown disabled with an explanation; uninstall uses `ACTION_DELETE` with `EXTRA_USER` for work apps. The header icon is the button for the icon choice (task 024 F1, below).
- **Loading:** a strip touch before the entries are loaded shows a skeleton list (`ListSkeleton`, "Loading apps" for screen readers) that cross-fades (140 ms) to the rows at the touched section (matched by letter; letter gone: next section, or the end).
- **Package replaced while scrubbing:** the new model is held (`heldModel`) and applied after release.

## Letter strip and scrubbing
- **Glyphs:** favorites marker star, more marker "...". Hysteresis 15 % of a slot; haptic tick (`CLOCK_TICK`) at most every 30 ms. The bulge in use: "Task 026". Magnification keeps its own fall-off (3.5 slots, 100 ms in, 225 ms out); its size is under "The selected letter" in task 013 C.
- **Geometry:** see "Task 020". The compact strip's band is 75 % of the original one (its top moves down a quarter). Either size ends above the navigation area, the dot button's band (only on the edge the button shares) and 24 dp. Gesture exclusion: one rect per edge, 200 dp at most each (API 29+).
- **Both edges (task 004 B1):** setting "Letter strip from both edges" (on). A touch on the button's edge never starts inside the button's area. The rest strip fades out/in during the 225 ms relax while used from the other edge.
- **Release:** ACTION_UP's own y decides the selected item. Opening from Home jumps; with the spotlight setting off, a target within one screen scrolls smoothly (90-140 ms), further jumps. Home/list change is a 150 ms fade.
- **Placement (answer 009 §2):** one pure function (`SectionPlacement.firstEntryTop/layoutOffset`, unit-tested) puts the first entry's top at the placement line, one third of the visible area's height from its top (`SectionPlacement.line`, `LINE_FRACTION`), clamped to the list's top and end. The more marker always uses the list-at-end position (`toEnd`). The action picker uses the same line (`DotPicker.scrubTo`; the built-in actions keep it at its top).
- **Spotlight (answer 006 S2-S7):** setting "Show only the selected section while scrubbing" (key `scrub_only_section`, default on, read at touch-down). The full list is jumped to the section's final position at every selection change, rows outside the section drawn at alpha 0, section change instant; release fades the others back in over 140 ms (decelerating), nothing scrolls. Same mechanism in the action picker.
- **Highlight while scrolling by hand (answer 009 §2):** the strip item of the section at the placement line is bold in the accent color (when the line falls into a section gap, the row just above it decides); the more marker once the end with the extra section is visible. The picker's resting highlight uses the same line.
- **Second edge:** the indicator sits on the screen-center side of the selected letter there too, and the action picker keeps its rows clear of both strips at rest (190 px).
- **Fresh install (answer 007 §3):** with no saved letters and no loaded list the strip is not drawn and not touchable; Home is revealed once the favorites are ready; when the apps are known the strip and the empty-state hint fade in over 220 ms (`STRIP_FADE_MS`). Later starts draw the saved letters from the first frame. `pendingSelect`/`stripIndexAfter` handle a touch on cached letters during the load.
- **Warm-up** of the glyphs runs on a hidden twin view, so the visible strip is never dimmed.
- **Strip band end:** `keepAtEnd()` scrolls any remaining distance after centering so the list ends at its true end.

## Home, favorites and top area
- **Favorites (spec 03):** not pre-filled; soft limit hint toast when an add moves the count from 9 to above 9; hint when none saved ("No favorites yet") or all temporarily unavailable ("Your favorites are unavailable ..."; stored favorites untouched). The empty-state hint hides while the list loads. Favorite icons are persisted (`files/fav-icons`) and read at process start; Home is revealed once every visible favorite has its icon, or after a 600 ms grace. Favorites use the app list's column geometry (16 dp + 34 dp letter column).
- **Unavailable apps (answer 021):** an entry that isn't listed while its app is installed is remembered for 14 days, whatever other entries the app has; its favorite, dot button actions and icon come back with it.
  - **Gone** means that the system, asked for the app itself, says twice, at least a second apart, that it isn't installed in an unlocked, running profile (`GoneLooks`). One look isn't enough: during an update or right after a start it can be wrong. An empty or short list deletes nothing.
  - **Moving:** if exactly one entry is left and it is no favorite, the first remembered favorite takes it and keeps the entry the user chose as its way back for 14 days, over several moves (`FavoritesLogic`, `WayBack`). Dot button actions do the same, whatever else uses the entry.
  - **After a favorite that had moved is removed,** none of the app's other remembered favorites takes the freed entry: to the user it would look as if the removal had failed. They still return with their own entries.
  - **Stored** in tables of their own (`favorite_ways`, `assignment_ways`), and icons on loan as lines that older builds skip. The old tables keep their form, so 0.8.0 can still read them.
  - Assignments of a profile that no longer exists are cleared at once.
- **Default placement (answer 007 §1):** with the top-area height on automatic the favorites sit low: the bottom edge of the last row is at `min(0.9 x full screen height, top of the dot button's band)` (`LowPlacement`), the list stacks from the end and grows upward, scrolling from its first row when it no longer fits. Nine rows fit with "Nothing". A set height uses the older placement directly below the top area (0 dp starts them just under the status bar).
- **Heads-up room:** upper limit with "Nothing" = status bar + system UI's `heads_up_status_bar_padding` + `notification_min_height` (read by name at run time on a worker thread started 1.5 s after Home; fallbacks 8 dp and 88 dp) + 36 dp per unit of font scale above 1 + an 8 dp margin (320 px on the emulator). With a clock or widget the limit is directly below it. The hint card still pushes the list below it. Only verified on the emulator image.
- **Top area (task 004 B4):** content nothing (default) / clock / widget; height automatic (default) or set. Clock (answer 009 §1): 76 sp time on one line (`FitTextView`, shrinks to fit, at least 24 sp; day period at 40 %), 19 sp date 2 dp under it; time and date are not scaled by the size step (as before), the padding is; locale patterns from `getBestDateTimePattern`; refreshes on time, zone and locale changes and the 12/24 h setting. Widget: one; automatic height = max(minHeight, minResizeHeight); the size is pushed to the provider on creation, layout and size change; choosing "Widget" keeps a valid stored widget, otherwise starts the picker; a broken widget acts as "nothing" while the setting stays. A set height is capped at 85 % of the usable height and leaves one row plus the dot band.
- **Height below the clock's size:** the clock is scaled 30-100 % (pivot at its start edge) to the area's height and not drawn below that; the area keeps exactly the height set; 0 dp hides it. The clock is clipped to the area and, while favorites slide, to the first row's top (`clipTopAboveRows`).
- **Height control (answer 007 §1, §2):** slider in 1 dp steps. On automatic it is disabled and shows the height the content has by itself; unticking "Automatic" keeps that height and moves to the placement directly below the area.
- **Snap (answer 007 §2):** only in the settings slider. The point is the clock's natural height rounded up to whole dp (106 dp on the emulator; the widget's default height for a widget; none for "nothing"); range +-10 dp (`HeightSnap.RANGE_DP`); a tick mark, the label "106 dp - Clock's full height", a haptic tick on arrival; a key/screen-reader step that starts on the point jumps past the range.
- **Top-area changes** (content or height, also automatic/set): while Home is covered only `pendingTop` is kept; when Home is back (after 160 ms) the old area leaves as a picture (fades, rises 16 dp), the new one fades in and the favorites, hint card and empty hint slide with `translationY` over 220 ms with the spring. Cold start animates nothing; animations off apply at once. Favorite adds/removes made while Home is covered also play when it is back.
- **Settings from Home:** long press on the top area; with nothing + automatic there is no area (use the list's settings row or the dot menu). No edit mode.
- **Reorder screen:** an overlay inside Home (so Home and Back leave it correctly); rises 24 dp and fades in with Home fading under it; takes no touches while leaving; opens at the top, or three and a half rows above the chosen favorite if it would be off screen; a row that moves more than 1.5 rows fades in at its new place. Leaving it puts the list back at its top.
- **Plain Home** = started, window focused, mode Home, nothing else open ("started", not "resumed"). Home resets to plain Home when it stops after launching something and on a Home press.
- **Legibility:** a soft black veil (`HomeScrim`) behind the status-bar zone, top area and favorites (to the last row, then ending along a soft curve over 160 dp, without a visible edge; strength 25-55 % from the brightest of the wallpaper's three main colors, `WallpaperTone.scrimAlpha`); status-bar icons stay white; labels have a wide soft halo under two dense shadows.
- **Taps after a swipe:** a row ignores an UP far from its DOWN with no MOVE between, unless it ends a clearly sideways swipe on a row with a preview; Home's root recognizes such a DOWN-UP pair by its travel. Touches pass through while the list warms up invisibly.
- **Home messages** use the launcher's own pill (`HomeSnack`, 2.5 s; it can be swiped away, task 024 F2). On Home it is centered in the dot button's band below the last favorite row, keeping the button's column free on the button's side only and centered in the remaining width (QA r19 part 1: a two-line message grew upward over the last favorite); a message still taller than the band first gets smaller text (14 sp down to 12 sp), and only then grows upward. The tenth-favorite message is shorter ("Over 9 favorites may need scrolling"), so it fits on one line. With the keyboard up it sits above the search field. Search and the notification panel use the same pill (task 007: no system toasts on the launcher's own surfaces).
- **Home prompt:** shown once, only if the launcher lacks the home role; `RoleManager` (API 29+) or `ACTION_HOME_SETTINGS`. Touches are swallowed for 400 ms after its dialog closes.
- **Cold-start reveal:** favorites, strip and dot button are revealed together with one 150 ms fade once ready; With notifications on the reveal also waits for the first notification snapshot. After a 600 ms grace the icons alone are waited for, up to 2.5 s in all, while any favorite's icon is still being drawn (the first start after an update or a change of look): Home comes a little later, but no row shows a blank disc (QA r25 p3 F1). An icon that can't be drawn is not waited for. The rows' low place is worked out with the first placement; before round 28 the first frame of every start had them at the top. The favorites list has no item animator until the reveal has finished.
- **Swipe down (task 004, spec 04):** notification shade (default, 024 B1) or search. The swipe that opens search is decided as the finger lifts ("Task 031"); the one for the shade or the quick settings triggers during a drag of more than 1/8 of the screen height or a fling above the platform minimum (after 2x touch slop), anywhere except the strip, and on the favorites only when the list is at its top. Shade uses reflection on the status-bar service (`EXPAND_STATUS_BAR`, toast on failure); in shade mode swipe up on Home opens search (when favorites cannot scroll further). Setting "Home opens search by typing" (`homeOpensSearch`, on); the hardware search key and hardware-keyboard typing also open search.
- **Display size / look:** see "Size, look and motion".
- **Home press closes every dialog (QA r10 part 4 FAIL):** dialogs Home shows (number picker, contact menu, panel chooser, dot explanations, weather card) are registered in `HomeDialogs`; a Home press dismisses them all, and a number lookup that finishes after the press shows nothing.
- **Return from the launcher's settings (QA r10 part 4 obs. 1):** where the system resumes Home with a HOME intent when settings end, one arriving within 1.5 s of settings finishing itself is not taken as a Home press: search opened before settings stays open with its query. A real Home press from settings still gives plain Home.

## Dot button
- **Look:** 52 dp drawn / 56 dp touch, 12 dp from edge and insets, dark disc (#EB262B33) with a 1 dp light ring, white symbols; icons by their drawn shape (see "Task 027"); not scaled by the size step. Halo: soft 2x / 80 % / 520 ms, bright 3x / 85 % / 680 ms, the ring keeps 55 % opacity to 70 % of its width. Shake 3 swings, 380 ms; fade 150 ms; icon cross-fade 140 ms; flash 450 ms; hold after release 350 ms.
- **Gestures (spec 05, task 004 A3):** thresholds 150/300/1300 ms from the MotionEvent's own `eventTime`; after the long press registers the finger may go anywhere, release runs the long-press action, hold-for-menu opens the menu wherever the finger is (no far-distance rule). An early long press (150-300 ms) runs at release with no added delay. Swipe commit by speed uses the average over the last 100 ms or the VelocityTracker value if higher, above the platform minimum fling velocity.
- **Unassigned tap** opens the picker for tap and returns to plain Home (from the menu: back to the menu). A screen-reader double tap behaves like a tap (answer 002). The options menu stays on top of the button and halo (answer 002 item 6); the halo fades within 80 ms when an assigned action starts.
- **Assigned app in a paused work profile (answer 004 item 2):** launches exactly like a tap on the list entry (the system's unpause prompt); assignment kept. "Does nothing, with a short message" applies only to other temporarily unavailable cases.
- **Fast start:** each assignment's icon is saved in `cacheDir/dot-pictures` at its final size, read synchronously at the next start and re-resolved once per process; resolving and launching go straight to `LauncherApps`. The button is not shown until the stored assignments are read and the tap face is known, and only after Home is revealed.
- **Menu:** rows "Gesture, Action" (work copies add ", work profile"), then change icon, open settings, hide the button, leaving the button's band free; hide shows a message (9 s with an action, 4 s without). The assignment text wraps to two lines (max 200 dp).
- **Icon chooser:** "Follow the tap action" (default) plus 10 symbols (dot, ring, plus, star, heart, bolt, diamond, moon, sun, drop), stored in `dot.db` table `meta`; the label stays the tap action's; spoken names with ", Current" on the chosen one.
- **Picker:** search field, apps expand to show shortcuts (one background pass per open finds which apps have shortcuts, cached; unknown = no expand control; DiffUtil keeps the control's view), "Remove assignment" on top; strip with a diamond top marker for the built-in actions, then `#` and letters, no end marker, hidden while the search field has text, releasing only scrolls. Rows 56 dp, icon 36 dp, 12 dp start padding, names up to two lines; the 190 px beside the rows (touch width + 4 dp) is the strip's touch area on both edges while both edges is on; the picker's strip declares its own exclusion rect and follows strip settings live. A row taller than its view after layout is measured again once per bind. Labels take the paragraph direction of their first strong letter.
- **Built-in actions:** open app list, search, agenda (task 005 C1), settings, camera, notification shade, quick settings (by reflection), lock screen, flashlight, work-profile pause/resume, plus apps, shortcuts. Not offered: recents, assistant, freeing memory (no API can do what the name promises, A05.5).
- **Flashlight:** `CameraManager.TorchCallback`; listed only with a flash unit; message "The flashlight isn't available right now" on failure.
- **Lock:** accessibility service (`LockService`, Android 9+) with no window content, events or gestures; explanation dialog at assignment (kept if "Not now"); at gesture time without access a message with "Open settings". Device-admin route rejected (forces PIN over biometrics).
- **Work-profile action:** `UserManager.requestQuietModeEnabled` (API 29+), listed only with a managed profile; with several, any running means pause all, all paused means resume all; the system unlock screen handles credentials; not recorded as usage.
- **Button side and room (A05.2/A05.3):** `dotLeft = dotWithStrip && stripLeft`; favorites keep a 68 dp side column on the button's edge and 48 dp on the strip's (40 with the compact one); the strip band shortening and shared exclusion apply only on the edge the button is on (`ScrubberView.reserveLeft`, per-edge geometry: the other edge's band has its full length, QA r11 F1). In the app list: same edge widens the side column; opposite edge adds bottom padding of the button column + 4 dp. Sections stay centered in the whole area (`centerExtra`). Built-in actions run from the current view. Menu/picker return reopens the menu in the view it was opened from.
- **Modal accessibility:** while a full-screen panel is open, every root child below it gets NO_HIDE_DESCENDANTS (`applyModalA11y`), restored on close.
- **Fading (011 A2, QA r26 p3):** on Android 10 and later the button's face fades as one picture that is 24 dp larger than the button on every side, so the tips of Glass's diamond stay whole. Fading each shape by itself had them all drawn again in every frame, and the first search after a start stood still for a quarter of a second. Android 9 and earlier fade the shapes.

## Notifications (spec 06, task 003)
- **Eligibility:** never shown: system-hidden (suppressed list effect, suspended app), auto-summary, media, empty summaries, ongoing and foreground-service notifications; call and progress notifications unless "show call and progress" is on. Background (panel only, never the preview): navigation, importance <= MIN, channels/apps with badges off. Do Not Disturb filtering is not applied beyond the suppressed list effect.
- **Order:** conversation first, then importance, then newer first, then stable key; groups stay adjacent where their best child sits. The preview is the best by that order; after the panel was opened, notifications posted afterward beat ones already seen.
- **Groups (B06.4):** group-preview setting (summary default / newest / oldest child) with at least two eligible children; with one the child is shown. Swiping an app-defined group's preview dismisses summary and all children; an automatic group only the shown notification.
- **Swipes (B06.1):** screen directions, also in right-to-left: right opens the panel, left dismisses; commit past one third of the row width or a fling of at least 4x the minimum fling velocity; judged from where the finger ended (`SwipeRule`, `HorizontalSwipe`). A non-dismissable preview resists a left swipe (25 %). Indicator: dark disc + light ring before the commit point, accent disc at it; symbol drawn only on the side last moved to; colors clamped.
- **Rows:** expand control 52 dp wide, full row height, in its own column left of the strip's touch area (`endInsetFor`); favorites rows have no expand control (task 003); on app-list rows the chevron is part of the row's view and its function is the row's "Open notifications" accessibility action. App-list rows: swipes setting; preview setting full or indicator (accent dot, 52 dp rows). Hide-notification-text silences spoken text; the keyguard keeps row heights but shows no content.
- **Row height changes:** a row grows with its own 160 ms animation when Home is in front; changes on return from background apply in one frame; rows on screen update in place (`AppRowView.setPreview`); `PreviewItemAnimator` turns change animations off. A dismissed row's icon and label return at once (140 ms fade); only the notification text stays hidden until the next preview or 1.5 s.
- **Panel:** solid 0xFF262B32 with elevation; card anchored to the row, or directly above the keyboard (max 60 % of the height); never covers the dot button (its band is added to the bottom inset); no item animator; opens at the top; stable order while open; Dismiss is the standard accessibility dismiss action, "Channel settings" and "Snooze" are custom actions; text aligns to the layout start edge.
- **Actions and reply (B06.5):** hidden: actions without title/intent, contextual actions, choice-only remote inputs. Reply field with Send IME action; success toast "Sent", failure "Could not send the reply" (text kept); a canceled intent shows "That action is no longer available". Sending uses `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` on API 34+.
- **Long press (B06.8):** system dialog "Channel settings" / "Snooze" (1 min, 15 min, 1 h, 4 h), omitting what cannot be done.
- **Last messages:** optional setting (default off) showing the last three messages with senders; picture thumbnails are not built (answer 004 item 3).
- **Times:** "now" / "Nm" under an hour, system-format clock time for the rest of today (12/24 h aware), "Nd" for earlier days; Hebrew short forms in `values-iw`. One timer set to the earliest change among visible rows and panel entries (`RelativeTime.nextChange`); the minute tick is a safety net; `refreshTimes()` runs in `onConfigurationChanged`.
- **Store:** coalesces changes (250 ms quiet, at most 700 ms after the first); a snapshot on connect, settings changes and the launcher's own dismissals publish at once. After an unannounced listener disconnect previews clear after 1.2 s unless it reconnects (answer 011 §2 allows about 1.5 s). The wait is for a listener that may return only: turning the feature off or revoking access clears at once. Access is asked of the notification manager (`isGrantedNow`), because the listener is unbound before the setting that lists the listeners changes.
- **After a profile is removed (QA r22 p2):** Android 14 then empties its list of listeners to serve and does not refill it. The listener stays connected but gets no posts, and its snapshots are empty. The list is rebuilt when a package with a listener changes, so the launcher switches its own settings screen between "enabled" and "enabled by default" (no difference in effect, the process keeps running) and reads the snapshot again. `requestUnbind`/`requestRebind` was not tried. It is done when the profile leaves the list, 2.5 s and 8 s later, and when the system has finished the removal, which took up to 36 s on a busy emulator. Posts are missing for about 1 to 1.5 s after the removal and then appear. Meanwhile an empty snapshot does not clear the rows, for at most 6 s.
- **An empty answer for the shade counts only when it stays empty (QA r23 p1):** around a profile's removal the system may answer with nothing before the launcher knows of the removal, and a post already on its way arrives after the cut. While notifications are held, an empty snapshot is looked at again every 0.3 s and believed after 1.5 s, or after the recovery time of a known removal. Removals reported one by one act at once, as before.
- **Listener health:** on each Home resume with the feature on and access granted, wait 4 s (`WAIT_BIND_MS`), `requestRebind`, wait 6 s more, then mark broken; settings shows "Notifications are not reaching the launcher. Tap to open notification access." One attempt per resume. `NotificationAccess.openAccessScreen` picks the detail or the general list screen beforehand; nothing observes the user on that screen.
- **Keyguard:** previews are hidden only while `isKeyguardLocked`, re-evaluated on resume, window focus, USER_PRESENT/SCREEN_OFF and a 150 ms poll while still reported.
- **Home hint:** one-time card below the top area; "Turn on" re-checks access at the tap (granted: switch on, no dialog; answer 002); marked done once the feature has been on by any route. The settings switch reverts at once when the explanation opens and turns on only after access exists.
- **Screen readers:** actions on panel entries and on favorite and app-list rows are the view's own `onInitializeAccessibilityNodeInfo`/`performAccessibilityAction`, not a delegate, recomputed from the current preview.
- **Debug-only `:notifier` app** posts the scenarios for 06 §13, including `headsup` (id 801).

## Search and search sources (specs 04, 07, task 003)
- **Layout (answer 004 item 1):** the field is at the top of the screen with the results below it, or at the bottom above the keyboard with the results running up from it ("Task 031", "Task 021"); from the top: apps (best first), contacts, device settings, messages, web last. No app match: the "no apps match" message only if no section but web has rows, then the app-store row, then the other sections, then web. Long lists scroll and the keyboard hides on scroll (from the bottom it stays). Not implemented: swipe down on results to close; the optional extra store row with matching apps stays hidden. The search panel's menu button opens launcher settings scrolled to the Search group.
- **Matching:** typo tier compares prefixes (from the start and each word start) of length query +- allowed edits, smallest distance ("spotfy" finds "Spotify"; answer 001); non-Latin queries match on the transliteration and on the lower-cased original (CJK: 1 edit from 4 characters); best tier wins ("map" in "Google Maps" is word start). Ranking inside a tier: 28-day usage, then fewer edits (typo tier), then alphabetical; capped at 50.
- **Debounce:** slower sources 150 ms; settings search is immediate. SearchState keeps contact rows whose name still matches while typing and for same-text refreshes.
- **Settings index (07 §3.2):** generated by `tools/settings-index/generate.py` from the AOSP Settings tag android-14.0.0_r75; 70 screens in `assets/settings_index/settings_index.json` (entries needing extras a launcher cannot supply were dropped); Apache-2.0 license ships with it. Sub-screens: link graph up to 3 levels; entries matching only via their summary are shown. `canOpen` hides what does not resolve; NFC-related entries need `android.hardware.nfc`. Screens open with NEW_TASK|CLEAR_TASK. `auto_rotate` highlights `device_state_auto_rotate` where the framework uses per-device-state rotation.
- **Web (task 003 C07.2):** no engine setting; `ACTION_WEB_SEARCH` with `SearchManager.QUERY`, restricted to the default browser only if it handles the action, or to the Google app if installed and handling it, else unrestricted. Row subtitle: target label ("Web" when unrestricted); hidden when nothing handles it. Titles wrap the typed query in FSI..PDI.
- **App-store row:** a standard row shown only when no app matches, hidden when nothing handles `market://search` (answer 002 item 8). Whether a store exists is checked when search opens and again on a keystroke at most once a second, so a store installed while search is open counts at once (QA r19 part 1).
- **Contacts:** on by default (key `search_contacts_v2`); the first permission request (07 §2.1) is made once the query has reached 2 characters and the typing has paused for 600 ms (`ASK_PAUSE_MS`; each keystroke restarts the wait, a shorter query or closing search cancels it), because the system dialog takes the keyboard's input: letters typed while it came up were lost (QA r18/r19). The request still comes in the first search that reaches the length; call button request is made in the tap, the number lookup runs after the answer; with several numbers the picker follows the permission answer. Contact photos 30 dp (icon center 43 dp, title at 70 dp), one icon column for every row type.
- **Permissions:** per-permission "asked" flag; permanent refusal = asked and no rationale; contacts/messages: an answer within 700 ms (`INSTANT_MS`) without rationale opens App info in the same tap, later taps go to App info (call: the dialer) without asking. Flags are dropped on grant and once per process end with PERMISSION_CHANGE (API 30+).
- **Enter with no app result:** acts on the first Contact, Setting, Message or Web row in display order, computed at the press; that row shows "Press Go to open" in the accent color.
- **Messages:** SMS search behind a setting (default off); rows show name at the start and time at the end by layout direction.
- **Restore:** the open query is saved in `onSaveInstanceState` (only when search is open and nothing launched) so search returns after the Activity was destroyed under launcher settings.
- **Number of results** (024 F5; before: result density): few / medium / many for contacts, settings and messages counts.
- **Device-dependent index items (QA r10 part 4 obs. 2):** "Adaptive brightness" items are left out unless the framework's `config_automatic_brightness_available` is true (read through the app's resources, so a runtime overlay that enables it counts).
- **Web row with a browser that lacks the web-search action** (e.g. Chrome as default): the row uses the unrestricted web-search path (system chooser); viewing a search URL instead is ruled out by 003 C07.2.

## Settings (task 007 A)
- **Structure (task 025 A):** a first screen with the search field, the Simple / Advanced switch and nine pages in three groups, each page of cards with rows. `settings/SettingsTable.kt` is the list of settings with row, page, card and mode; `settings/SettingsPages.kt` and the files it calls build the rows; `settings/SettingsModel.kt` (`Shown`) leaves out what a mode doesn't show; `SettingsActivity.kt` shows it.
- **Every setting (task 025, "Every setting").** `SettingsTableTest` compares this table with the code, `tools/settings_check.py` with the built pages. Row: the row that holds the setting ("9b" is the second line of number 9). Values and defaults are those of 0.9.0. Behind counts from 025b on.

| # | Id | Row | Page | Card | Name | Values, default in bold | Was (0.9.0) | Shows in | Behind |
|---|---|---|---|---|---|---|---|---|---|
| 1 | theme | theme | Appearance | Theme | Theme | the twelve themes; **Default** | Theme | both | own page |
| 2 | light_dark | light_dark | Appearance | Theme | Light or dark | Light, Dark, Follow the system (Android 10 and later), Day and night. Kept per theme. **Dark**, but Light in Daylight, Paper and Cat café | Light or dark | both | Home |
| 3 | day_times | light_dark | Appearance | Theme | Light or dark › Times | Sunrise and sunset, Fixed hours. **The sun if weather has a place, otherwise fixed hours** | – | both | – |
| 4 | light_from | light_dark | Appearance | Theme | Light or dark › Light from | a time in steps of 5 minutes; **7:00 AM** | – | both | – |
| 5 | dark_from | light_dark | Appearance | Theme | Light or dark › Dark from | a time in steps of 5 minutes; **7:00 PM** | – | both | – |
| 6 | wallpaper | wallpaper | Appearance | Theme | Wallpaper | the theme's wallpapers, your photos, more on this phone; **nothing is set until the user chooses** | Matching wallpaper | both | own page |
| 7 | accent | accent | Appearance | Theme | Accent color | **the theme's own**, or a color as today (012 B, 014 D). Always usable; a note where the theme uses none (B3) | Accent color | both | Home |
| 8 | size | size | Appearance | Size | Size of text and icons | Smaller, Small, **Default**, Large, Largest | Size | both | Home |
| 9 | companion | companion | Appearance | Companion | Companion | on, **off** | Strip companion | both | Home |
| 9b | companion_same | companion | Appearance | Companion | Companion › Always use the same one | on, **off**; on: Bee, Pencil, Bubble, Needle and thread, Paw print, Sun, Cat, Moon, Kite, Spark | Strip companion | Advanced | Home |
| 10 | companion_animate | companion_animate | Appearance | Companion | Companion moves | **On**, Off | Animate | Advanced | Home |
| 11 | companion_follow | companion_follow | Appearance | Companion | Companion can be dragged anywhere | **On**, Off | Follow my finger | Advanced | – |
| 12 | parallax_scroll | parallax_scroll | Appearance | Movement | Depth while scrolling | On, **Off**. Kept per theme | Parallax while scrolling | Advanced | List |
| 13 | parallax_tilt | parallax_tilt | Appearance | Movement | Depth when you tilt the phone | On, **Off** | Parallax with tilt | Advanced | Home |
| 14 | tilt_strength | parallax_tilt | Appearance | Movement | Depth when you tilt the phone › Strength | **Subtle**, Full | Tilt strength | Advanced | Home |
| 15 | springy_ends | springy_ends | Appearance | Movement | Springy list ends | **On**, Off | Springy list ends | Advanced | List |
| 16 | icons | icons | Icons | Icon pack | Icon pack | **System icons**, or an installed pack; packs are downloaded, updated and removed there | Icons | both | Home |
| 17 | icons_uncovered | icons_uncovered | Icons | Icon pack | Icons for apps the pack misses | The app's own icon, The app's monochrome icon (Android 13 and later), A gray version, **An icon for the app's category** | Apps without a pack icon | both | List |
| 18 | icon_color | icon_color | Icons | Icon pack | Icon color | **As the pack draws it**, Match the theme | Icon color | Advanced | Home |
| 19 | icons_updates | icons_updates | Icons | Icon pack | Check for icon pack updates | **On**, Off | Check for icon pack updates | Advanced | – |
| 20 | show_arcticons | show_arcticons | Icons | Icon pack | Show icon packs in the app list | On, **Off** | Show Arcticons in the app list | Advanced | List |
| 21 | icon_plate | icon_plate | Icons | Background | Background behind icons | **The theme's own**, None, Disc, Outline, Frosted, Sticky note, Lens ring, Gloss orb, Beveled tile, Hexagon cell, Eared tile | Icon plate | Advanced | Home |
| 22 | plate_shape | plate_shape | Icons | Background | Shape of the background | **The theme's own**, Circle, Squircle, Square, Hexagon | Icon plate shape | Advanced | Home |
| 23 | note_color | note_color | Icons | Background | Sticky note color | **Paper**, Yellow, Mixed | Note color | Advanced | Home |
| 24 | note_mixed | note_color | Icons | Background | Sticky note color › Mixed notes | **Patterned**, Random (with a Shuffle button) | – | Advanced | Home |
| 25 | picks_reset | picks_reset | Icons | Icons you chose | Reset the icons you chose | a button that asks first, with the number | Reset chosen icons | Advanced | – |
| 26 | clock_layout | clock_layout | Clock and weather | Clock | Clock layout | **Standard**, Big, One line, Analog, Glance | Clock layout | both | Home |
| 31 | clock_alarm | clock_show | Clock and weather | Clock | Clock contents › Next alarm | On, **Off** | Show next alarm | both | Home |
| 32 | clock_battery | clock_show | Clock and weather | Clock | Clock contents › Battery | On, **Off** | Show battery | both | Home |
| 33 | clock_steps | clock_show | Clock and weather | Clock | Clock contents › Steps | On, **Off**. Glance layout only, asks for access | Show steps | both | Home |
| 34 | clock_screen_time | clock_show | Clock and weather | Clock | Clock contents › Screen time | On, **Off**. Glance layout only, asks for access | Show screen time | both | Home |
| 27 | clock_size | clock_size | Clock and weather | Clock | Clock size | 60% to 140% in steps of 10%, **100%** | Clock size | both | Home |
| 28 | clock_align | clock_align | Clock and weather | Clock | Clock alignment | **The layout's own**, Left, Center, Right | Alignment | both | Home |
| 29 | clock_weight | clock_weight | Clock and weather | Clock | Clock weight | **The theme's own**, Thin, Light, Regular, Medium, Bold, Extra bold | Clock weight | Advanced | Home |
| 30 | clock_date_weight | clock_date_weight | Clock and weather | Clock | Weight of the date and other text | the same as Clock weight; **the theme's own** | Date weight | Advanced | Home |
| 35 | weather_show | weather_show | Clock and weather | Weather | Weather | On, **Off** | Show weather | both | Home |
| 36 | weather_where | weather_where | Clock and weather | Weather | Weather for › this phone's location or a place | **A place you name**, Device location | Weather location | both | – |
| 37 | weather_place | weather_where | Clock and weather | Weather | Weather for › Place | A search for a town, **none chosen** | Place | both | – |
| 37a | weather_every | weather_every | Clock and weather | Weather | Update weather automatically | Off, 30 minutes, 1, 2, **4**, 6, 12, 24 hours | – | Advanced | – |
| 38 | weather_tap | weather_tap | Clock and weather | Weather | Tapping the weather opens | **Automatic** (the phone's weather app), An app you pick, The weather card | Tapping the weather | Advanced | – |
| 39 | weather_unit | weather_unit | Clock and weather | Weather | Temperature unit | **Automatic**, Celsius, Fahrenheit | Temperature unit | Advanced | Home |
| 40 | agenda_calendars | agenda_calendars | Clock and weather | Agenda | Calendars shown | A check mark per calendar, **those visible in the system** | Calendars shown | both | Home |
| 41 | agenda_range | agenda_range | Clock and weather | Agenda | How far ahead | Today, 3, **7**, 14 or 30 days | Agenda range | Advanced | Home |
| 42 | favorites | favorites | Home | Favorites | Favorites | opens the page of 024 A; **none chosen** | Favorites | both | own page |
| 43 | top_height | top_height | Home | Favorites | Favorites position | **Low on the screen**, In one block with the clock, Below a top area of a set height | Favorites position | both | Home |
| 44 | top_height_value | top_height | Home | Favorites | Favorites position › Height | a slider from 0 to 80% of the screen; **not set**, starts at the height the content needs | – | both | Home |
| 45 | top_content | top_content | Home | Top of Home | Top of Home | **Nothing**, Clock and date, Clock with agenda, Widget | Top area | both | Home |
| 46 | top_widget | top_content | Home | Top of Home | Top of Home › Widget | the picker of 024 E1; **none** | Choose widget | both | – |
| 47 | swipe_down | swipe_down | Home | Gestures | Swipe down | open search, **notification shade** | Swipe down on Home | both | – |
| 48 | quick_side | quick_side | Home | Gestures | Swipe down at the screen's edge on the letter strip's side opens quick settings | **On**, Off | Quick settings from the strip's side | Advanced | – |
| 49 | lock_empty | lock_taps | Home | Gestures | Double tap to lock › Empty space | On, **Off** | Double tap to lock | both | – |
| 50 | lock_strip | lock_taps | Home | Gestures | Double tap to lock › Letter strip | On, **Off** | Double tap to lock | both | – |
| 51 | lock_edge | lock_taps | Home | Gestures | Double tap to lock › Top edge | On, **Off** | Double tap to lock | both | – |
| 52 | home_search | home_search | Home | Gestures | Home button opens search | **On**, Off | Home button on Home opens search | Advanced | – |
| 52a | lock_anim | lock_anim | Home | Lock animation | Animation | **None**, CRT, CRT sideways, Fade, Shrink, Iris, Shutter, Tiles, Blinds, Random | – | both | Home |
| 52b | lock_speed | lock_speed | Home | Lock animation | Speed | **Quick**, Relaxed | – | both | Home |
| 52c | lock_length | lock_length | Home | Lock animation | Exact length | 0.15 to 1.5 s, **0.3 s** | – | Advanced | Home |
| 53 | media | media | Home | Media | Media controls | **On**, Off. Needs notification access | Media controls on Home | both | Home |
| 53a | media_pause | media_pause | Home | Media | Pause when swiped away | **On**, Off (026 D2) | Pause when swiped away | Advanced | – |
| 54 | recent_apps | recent_apps | App list and letters | App list | Recently installed apps at the end | **On**, Off | Recently installed apps | both | List |
| 55 | order | order | App list and letters | App list | Order under each letter | **Strictly alphabetical**, Most-used first | Order inside a letter | Advanced | List |
| 56 | strip_side | strip_side | App list and letters | Letter strip | Letter strip side | **Right**, Left | Letter strip side | both | List |
| 57 | strip | strip | App list and letters | Letter strip | Letter strip on Home | **Shown**, Hidden (still works by touch) | Letter strip on Home | Advanced | Home |
| 58 | strip_size | strip_size | App list and letters | Letter strip | Letter size | Larger, **Compact** | Letter strip size | Advanced | Strip |
| 59 | strip_both | strip_both | App list and letters | Letter strip | Use the strip from both edges | **On**, Off | Letter strip from both edges | Advanced | – |
| 60 | strip_scrub | strip_scrub | App list and letters | Letter strip | Show one letter at a time while scrubbing | **On**, Off | Show only the selected section while scrubbing | Advanced | Strip |
| 61 | letter_travel | letter_travel | App list and letters | Letters under your finger | How far letters come out | 22% to 75% of the screen's width in steps of 1, **29%** | Letter travel | Advanced | Strip |
| 62 | letter_distance | letter_distance | App list and letters | Letters under your finger | Distance from your finger | 10 to 90 dp in steps of 1, **26 dp** | Distance from your finger | Advanced | Strip |
| 63 | letter_tilt | letter_tilt | App list and letters | Letters under your finger | Letter tilt | 0° (upright) to 36° in steps of 2, **24°** | Letter tilt | Advanced | Strip |
| 64 | dot_show | dot_show | Dot button | Button | Show the dot button | **On**, Off | Show the dot button | both | Home |
| 65 | dot_position | dot_position | Dot button | Button | Position | **Right corner**, Left corner, Follows the letter strip | Dot button position | both | Home |
| 66 | dot_gestures | dot_gestures | Dot button | Button | What each gesture does | 7 gestures: tap, double tap, long press, 4 swipes. **None set** | Dot button gestures | both | the button's menu |
| 67 | dot_icon | dot_icon | Dot button | Button | Button icon | **Follow the tap action**, or one of 10 symbols | Button icon | Advanced | Home |
| 68 | contacts | search_what | Search | What to search | What to search › Contacts | **On**, Off. Needs access | Search contacts | both | Search |
| 69 | device_settings | search_what | Search | What to search | What to search › Phone settings | **On**, Off | Search device settings | both | Search |
| 70 | messages | search_what | Search | What to search | What to search › Text messages | On, **Off**. Needs access | Search text messages | both | Search |
| 71 | web | search_what | Search | What to search | What to search › The web | **On**, Off | Web search row | both | Search |
| 72 | store | search_what | Search | What to search | What to search › The app store, when no app matches | **On**, Off | Show the app-store search row | both | Search |
| 73 | web_target | web_target | Search | What to search | Search the web with | **Default browser**, Google app | Web searches go to | Advanced | – |
| 74 | result_order | result_order | Search | Results | Search field | **At the top**, At the bottom | Result order | both | Search |
| 75 | density | density | Search | Results | Number of results | Fewest, **Standard**, Most | Number of results, Result density | Advanced | Search |
| 76 | notif | notif | Notifications | Notifications | Show notifications | On, **Off**. Needs access | Show notifications in the launcher | both | Notice, Home |
| 77 | notif_hide | notif_hide | Notifications | Notifications | Hide their text | On, **Off** | Hide notification text | both | Notice, Home |
| 78 | applist_preview | applist_preview | Notifications | In the app list | Notifications in the app list | **Text**, Only a mark | App-list preview style | Advanced | Notice, list |
| 79 | applist_swipes | applist_swipes | Notifications | In the app list | Swipe apps in the list to open or dismiss notifications | On, **Off** | Use the favorites' swipes in the app list | Advanced | – |
| 80 | notif_group | notif_group | Notifications | Details | Text shown for a group | **The group's summary**, The newest message, The oldest message | Group preview text | Advanced | Notice, Home |
| 81 | notif_last | notif_last | Notifications | Details | Last three messages of a conversation | On, **Off** | Show last messages of conversations in the panel | Advanced | – |
| 82 | notif_call | notif_call | Notifications | Details | Calls and progress | On, **Off** | Show call and progress notifications | Advanced | Notice, Home |

- **Rows that aren't settings (task 025 A5)** show in both modes: notif_broken (first in Notifications while notifications don't arrive), quick_access (below quick_side while the access is missing), and all of About: about_version, about_license, about_license_link, about_source, report and report_crash (task 035), about_network, the credits and the weather data's links.
- **Search finds rows that are there.** "All settings" (025 C1) means also those the mode hides and those without effect. A row that only exists for a reason (Reset the icons you chose, Help open the quick settings, the note about missing notifications) is found only
  while it exists: with no icon chosen neither "Reset the icons you chose" nor "Reset chosen icons" finds a row (QA r40 part B).
- **Plain names and other spellings (QA r41 part C, `settings/SearchWords.kt`).** A word that is the plain name of a thing puts its main setting first,
  before matches in names; so does a beginning of three letters that can mean only one of them. Each word of the index also stands there as it is
  spelled in British English, made by rule, so that either spelling, and every beginning of it, finds the row. A plural that no row has finds its singular. No text on
  screen changes. "strip" and "sidebar" mean the strip's side, because Letter strip on Home shows in Advanced only.

<details><summary>The plain names by setting</summary>

| Main setting | Plain names |
|---|---|
| theme | theme |
| wallpaper | wallpaper, background, picture, photo |
| accent | color, accent |
| size | size, font, text |
| light_dark | dark, light |
| companion | companion, cat, pet |
| parallax_scroll | parallax |
| parallax_tilt | tilt |
| icons | icon |
| show_arcticons | arcticons |
| clock_layout | clock, time |
| clock_alarm | alarm |
| clock_battery | battery |
| clock_steps | step |
| clock_screen_time | screen time |
| weather_show | weather, show weather, temperature |
| agenda_calendars | calendar, agenda |
| favorites | favorite |
| top_content | widget |
| media | music, media |
| swipe_down | gesture |
| lock_taps | lock |
| order | sort |
| strip_side | strip, letter strip, sidebar |
| dot_show | button, dot, dot button |
| contacts | contact |
| messages | message |
| web | web |
| store | store |
| notif | notification, badge |

</details>

- **Everyday words (QA r40 part B, `settings/EverydayWords.kt`).** Words people type that neither a row nor the words of 0.9.0 have. They count like a note's words, after names and values. None was added where the word led to that setting first already, or where it would have put another row
  before the right one ("style", for "clock style"). "handed" serves "left handed", "right handed" and "one handed"; "play" the "play store". The row Weather for is found by its whole name in the table, "Weather for this phone's location or a place".

<details><summary>The words by setting</summary>

| Id | Everyday words |
|---|---|
| theme | skins design |
| light_dark | schedule bedtime |
| wallpaper | photos pictures images gallery |
| accent | hue |
| size | fonts bigger zoom scale enlarge tiny huge |
| companion | animals buddy |
| companion_animate | animated |
| companion_follow | move |
| parallax_scroll | 3d effects |
| parallax_tilt | shake 3d effects wobble |
| springy_ends | bouncy elastic rubber |
| icons | logos symbols |
| icons_uncovered | fallback |
| icon_color | themed |
| icons_updates | wifi automatically |
| show_arcticons | visible |
| icon_plate | frames borders |
| plate_shape | rounded |
| note_color | stickers |
| picks_reset | restore undo |
| clock_layout | digital watch |
| clock_alarm | wake |
| clock_battery | percentage |
| clock_steps | pedometer walking fitness |
| clock_screen_time | wellbeing |
| clock_size | bigger |
| clock_align | centered middle |
| clock_weight | thickness thicker |
| clock_date_weight | thickness thicker |
| weather_show | rain degrees |
| weather_where | this phone s or gps |
| weather_every | frequency hourly sync |
| weather_tap | click |
| weather_unit | degrees metric imperial |
| agenda_calendars | events appointments meetings schedule |
| agenda_range | upcoming events week month |
| favorites | pinned dock |
| top_height | handed reachable higher lower |
| top_content | header widgets |
| top_widget | widgets |
| swipe_down | slide |
| quick_side | toggles bluetooth |
| lock_taps | power |
| home_search | key |
| lock_anim | television shut closing |
| lock_speed | duration faster slower |
| lock_length | duration timing |
| media | songs audio podcasts |
| media_pause | silence |
| recent_apps | latest newest downloaded |
| order | sorting usage frequent |
| strip_side | handed sidebar |
| strip | hide remove alphabet sidebar |
| strip_size | bigger |
| strip_both | sides |
| strip_scrub | filter |
| letter_travel | wave curve |
| letter_distance | covers |
| letter_tilt | rotation crooked |
| dot_show | hide remove floating |
| dot_position | handed move |
| dot_gestures | actions shortcuts |
| dot_icon | symbols |
| contacts | people friends address book |
| device_settings | options |
| messages | chats |
| web | internet |
| web_target | engine |
| store | play install download |
| result_order | bar |
| density | more less amount |
| notif | badges alerts unread |
| notif_hide | privacy private sensitive secret |
| applist_preview | badges unread |
| applist_swipes | slide |
| notif_group | bundle stack |
| notif_last | chats history |
| notif_call | incoming downloads |

</details>

- **Search words of 0.9.0 (task 025 C1).** The names, values, notes and search words that found a setting in 0.9.0 go on finding it (`settings/OldWords.kt`; each word once, folded):

<details><summary>The words by setting</summary>

| Id | Words |
|---|---|
| theme | theme default daylight night pure black wallpaper tint paper frosted glass aero skeuomorphic hive cat cafe the launcher s own dark look light and calm for bright wallpapers warm evening all screens that turn pixels off its colors come from your ink on strongest text sunlight translucent colorful clear thin panes with a prism edge glossy like sky leather metal flip clock muted plum honey hexagons table rounded type fonts shapes of home every screen |
| accent | accent color the theme s own from wallpaper colors strip highlight dot button mark unread marks and switches default keeps its setting applies to daylight night pure black frosted glass aero skeuomorphic hive cat cafe no effect while paper is chosen always ink tint comes blue teal green amber orange red pink purple terracotta rust ochre wheat olive moss clay umber white silver gray graphite swatch earth mono |
| size | size icons text and rows on home in lists panels smaller small like the first versions default large largest |
| parallax_scroll | parallax while scrolling layers behind the text shift as you move through apps kept for each theme a matching wallpaper set before this update stays still until it again nothing can with and from here panels or icon plates moves system animations are off depth motion |
| parallax_tilt | parallax with tilt the same layers shift a little as you phone this device has no sensor that can tell how it is tilted nothing move theme and wallpaper matching set from here panels or icon plates moves while system animations are off depth motion gyroscope |
| tilt_strength | tilt strength subtle full turn on parallax with first this device has no sensor that can tell how it is tilted nothing move theme and wallpaper a matching set from here panels or icon plates depth motion |
| favorites | favorites none chosen choose the apps on home and their order reorder add remove |
| top_content | top area nothing clock and date agenda widget |
| top_widget | choose widget change the chosen is not available top area stays empty until you another |
| top_height | favorites position long press the top area on home to come here low screen in one block with clock below a of set height automatic is as high its content needs and stand together free space dp size widget |
| home_search | home button on opens search pressing while plain is showing |
| swipe_down | swipe down on home search then opens with a up pull the notification shade open |
| quick_side | quick settings from the strip s side this phone opens only with accessibility access until then notifications open a swipe down that starts near letter edge panel tiles |
| quick_access | allow opening the quick settings |
| media | media controls on home what is playing with above your favorites needs notification access tap to allow it music player |
| media_pause | pause when swiped away swiping the media controls sideways removes them this also pauses player turn on home first music dismiss swipe |
| order | order inside a letter strictly alphabetical most used first |
| applist_preview | app list preview style full text indicator only |
| applist_swipes | use the favorites swipes in app list swipe right opens a row s notifications left dismisses them |
| recent_apps | recently installed apps lists them after the launcher settings at end of app list new more |
| springy_ends | springy list ends a pulled past its top or bottom follows your finger and springs back nothing moves while system animations are off bounce overscroll stretch spring scroll parallax |
| strip | letter strip on home shown hidden still works by touch |
| strip_side | letter strip side right left |
| strip_size | letter strip size compact larger small letters that take less room as easy to read a label big |
| letter_travel | letter travel how far out the letters can go before they stop strip bulge reach distance width |
| letter_distance | distance from your finger how far beyond the letters start strip bulge letter spread space gap thumb |
| letter_tilt | letter tilt the letters stay upright while system s animations are off how far lean toward finger a little differently each time strip angle slant |
| strip_both | letter strip from both edges start the either side edge |
| strip_scrub | show only the selected section while scrubbing list shows current strip |
| dot_show | show the dot button a round at bottom that runs your gestures |
| dot_position | dot button position the sits on side set for letter strip right corner left follows |
| dot_icon | button icon also changeable from the s own menu follow tap action |
| dot_gestures | dot button gestures choose what each gesture does turned off switch the on to set up its |
| notif | show notifications in the launcher previews on app rows text stays this device |
| notif_broken | notifications are not reaching the launcher tap to open notification access |
| notif_hide | hide notification text rows only show that an app has notifications |
| notif_group | group preview text the s summary newest message oldest |
| notif_last | show last messages of conversations in the panel list their three |
| notif_call | show call and progress notifications these are normally left to the system shade |
| contacts | search contacts needs access turning it off keeps the permission |
| device_settings | search device settings jump straight to a system setting |
| messages | search text messages needs sms access turning it off keeps the permission |
| web | web search row a that searches the in your browser |
| web_target | web searches go to turn on the search row choose where default browser google app |
| store | show the app store search row when no matches |
| result_order | result order from the top bottom best match is row right above search field others it sort upward thumb reach |
| density | number of results few 2 contacts 3 settings messages medium 5 4 many 8 6 density |
| about_version | version weir name |
| about_license | license gnu general public version 3 gpl |
| about_license_link | read the license text opens in your browser |
| about_source | source code opens in your browser |
| clock_layout | clock layout used when the top area shows home standard big one line analog glance time face |
| clock_alarm | show next alarm day and time of the when one is set |
| clock_battery | show battery charge in percent and whether it is charging power |
| clock_steps | show steps not available in this build device has no step counter access is missing turn on to allow it today s count the glance layout shown only clock walk health |
| clock_screen_time | show screen time not available in this build needs android 9 or later access is missing turn on to allow it today s the glance layout shown only clock usage |
| companion | strip companion system animations are off so it is a still figure that can t be dragged small drawn character rides beside the letter you scrub to now theme s own bee pencil bubble needle and thread paw print sun cat moon kite spark pet mascot |
| companion_animate | animate it moves reacts to taps and does little things now then choose a strip companion first system animations are off character pet mascot |
| companion_follow | follow my finger drag it off the strip starting up or down and put anywhere never leaves with hidden on home shows there only while scrubbing choose a companion first system animations are character pet mascot |
| lock_taps | double tap to lock two quick taps the screen locking needs android 9 or later rests while a reader is on means activate there accessibility access missing off until empty space anywhere home where does nothing letter strip twice same and in app list top edge status bar would be don t reach launcher this phone gesture sleep |
| icon_plate | icon plate plates are drawn behind line icons sticky notes every the theme s own none disc outline frosted lens ring gloss orb beveled tile hexagon cell eared note background shape |
| plate_shape | icon plate shape unavailable no is in use the theme s own circle squircle square hexagon background |
| note_color | note color paper yellow mixed random patterned sticky plate shuffle |
| light_dark | light or dark follow the system day and night while s mode is on by at now theme sunrise sunset times fixed hours tile flip |
| wallpaper | matching wallpaper to choose from your device does not allow changing the background picture lock screen |
| weather_show | show weather the only feature that uses internet while on forecast temperature |
| weather_where | weather location a place you name device approximate position read only while home is open access missing tap to allow it |
| weather_place | place not chosen type a city or town turn on show weather to choose |
| weather_unit | temperature unit automatic follows the system s preference celsius c fahrenheit f |
| weather_credit | weather data forecasts by open meteo com with met norway as a fallback place names from s geocoding under cc 4 0 temperatures are rounded to whole degrees and converted your unit nothing else is changed |
| weather_link_om | open meteo com opens in your browser |
| weather_link_met | met norway no opens in your browser |
| weather_link_license | license cc by 4 0 opens in your browser |
| weather_tap | tapping the weather automatic an app you pick card it from list below with place last update and refresh opens a long press no was found so there are several apps none is default picked yet can t be opened now open |
| agenda_range | agenda range how far ahead the looks counting today days |
| agenda_calendars | calendars shown which the agenda lists needs access to your calendar tap allow |
| icons | icons use an installed icon pack for app system update available is not using arcticons |
| show_arcticons | show arcticons in the app list on hidden icon pack |
| picks_reset | reset chosen icons apps have an icon you chose custom change |
| icon_color | icon color match the theme draws every pack in s as it tint tinted |
| icons_uncovered | apps without a pack icon monochrome keep their own needs android 13 the app s gray version of an for category missing uncovered |
| icons_updates | check for icon pack updates once a week on wi fi or another unmetered network arcticons installed here |
| about_network | network use weather only while it is on api open meteo com geocoding met no icon packs when you appearance icons start a download or update and once week an arcticons variant can installed github release assets githubusercontent other file hosts nothing else contacted privacy internet |
| about_arcticons | arcticons the launcher can download app gpl 3 0 icons cc by sa 4 from its github releases it contains none of artwork get opens on f droid credits |
| about_arcticons_link | github com arcticons team opens in your browser |
| clock_size | clock style weight size and alignment font bold thin large small center left right date drawn how is the |
| clock_align | clock style weight size and alignment font bold thin large small center left right date how the is drawn |
| clock_weight | clock style weight size and alignment font bold thin large small center left right date how the is drawn |
| clock_date_weight | clock style weight size and alignment font bold thin large small center left right date how the is drawn |
| companion_same | strip companion system animations are off so it is a still figure that can t be dragged small drawn character rides beside the letter you scrub to now theme s own bee pencil bubble needle and thread paw print sun cat moon kite spark pet mascot |
| note_mixed | note color paper yellow mixed random patterned sticky plate shuffle |
| top_height_value | favorites position long press the top area on home to come here low screen in one block with clock below a of set height automatic is as high its content needs and stand together free space dp size widget |
| lock_empty | double tap to lock two quick taps the screen locking needs android 9 or later rests while a reader is on means activate there accessibility access missing off until empty space anywhere home where does nothing letter strip twice same and in app list top edge status bar would be don t reach launcher this phone gesture sleep |
| lock_strip | double tap to lock two quick taps the screen locking needs android 9 or later rests while a reader is on means activate there accessibility access missing off until empty space anywhere home where does nothing letter strip twice same and in app list top edge status bar would be don t reach launcher this phone gesture sleep |
| lock_edge | double tap to lock two quick taps the screen locking needs android 9 or later rests while a reader is on means activate there accessibility access missing off until empty space anywhere home where does nothing letter strip twice same and in app list top edge status bar would be don t reach launcher this phone gesture sleep |
| day_times | light or dark follow the system day and night while s mode is on by at now theme sunrise sunset times fixed hours tile flip |
| light_from | light or dark follow the system day and night while s mode is on by at now theme sunrise sunset times fixed hours tile flip |
| dark_from | light or dark follow the system day and night while s mode is on by at now theme sunrise sunset times fixed hours tile flip |

</details>

- **Rows:** on/off is a switch row (one stop for screen readers: name, "switch", state); a setting with several values, a free value (height, place) or a small group (calendars) opens below its row ("Task 012", C). A section that brings up further settings or holds check marks stays open after a choice (025 A2).
- **Cards (025 A3):** `theme/HomeKit.kt` (`settingsCard`) computes the card's color and edge from the theme's own colors. A card stands at least 1.12:1 off the page, or has an edge of at least 1.5:1; `ThemeContrastTest.settingsCardsReadAndStandOut` checks every theme, light and dark.
- **Simple and Advanced (025 B):** one stored value, `settings_mode`. It is decided once: Simple for a launcher that was never updated and has no stored settings yet, Advanced otherwise. A value that can't be read counts as Advanced. The mode only chooses which rows show; no other stored value depends on it.
- **Rows without effect (025 B3):** Advanced dims them with the reason; Simple leaves them out, except a row marked for both modes that a search result or a link leads to. A dimmed row is one stop for screen readers: name, "disabled", reason.
- **"More in Advanced"** counts the rows marked Advanced on the page; "changed" are those whose stored value differs from the default. Rows left out for both modes aren't counted.
- **Custom (025 B):** where Simple has one row for several stored values and they fit none of its choices, it says "Custom" and what is set. A change asks in place; canceling keeps the values.
- **The strip companion (025 E):** the switch, "Always use the same one" and the choice write the stored value of 0.9.0 (off, the theme's own, a name). What was chosen before switching off is kept beside it and comes back.
- **Small room:** when the screen's width divided by the font scale is under 240 dp, the wallpaper's accents on a line of their own. The mode's two buttons stack when they don't fit side by side.
- **Summaries:** the first screen says for each page what is set in a few words, for example "Top: Clock · Swipe down: Notifications". They wrap and are never cut off.
- **Settings added later** get an entry in `settings/SettingsTable.kt` (page, card, mode, default) and a line in the table above; `SettingsTableTest` fails without them. A setting that matters on a second page gets a link there (`SettingsContext.open`), never a second copy. Every row has a stable id; ids and stored keys never change.
- **Search (007 A3, 025 C):** `settings/SettingsIndex.kt` matches the words of a name, its note, its values, its search words and those of 0.9.0; each word typed must start a word of that text, and names come first. Results name page and card, and "Advanced" in Simple where it applies. A tap opens the page at the row and marks it for 1.5 s (still with animations off). The index is built 50 ms after the field gets the focus, so that opening settings doesn't wait for it.
- **Entry points (A4):**

| From | Opens |
|---|---|
| App list's settings row, dot menu "Open launcher settings", dot button's built-in settings action | first screen |
| Search panel menu | Search |
| Weather card "Weather settings" | Clock and weather, at the weather's rows |
| Long press on the top area | Home, at Top of Home |
| Message after hiding the dot button (names "Dot button", action "Open settings") | Dot button |
| Home hint "Turn on" (notifications flow) | Notifications, with the explanation open in the page |
| Dot menu from settings ("Dot button gestures") | Home with the dot menu (as before) |

  A link to a row that Simple would show in a short form, or not at all, shows the row itself (025 C3).
  Intent extras `Intents.EXTRA_CATEGORY` (page key) and `Intents.EXTRA_TARGET` (row or section id), built by `Intents.settings(context, category, target)`. Back: page → first screen (search text kept) → a search is cleared → leaves settings (back to where it was opened from). Home from any settings screen returns to plain Home (task 004).
- **About:** name and version, GPL-3.0 with a link to the license text, the source address only when `projectUrl` is not the placeholder, and a short credits text in strings (`about_credits_text`, not translated; the full table stays in docs/CREDITS.md; update both when a dependency or data source changes).
- **Stored values:** keys unchanged (SharedPreferences `settings`, `dot.db`); the new `theme` key defaults to Default. T6: all 34 keys of e5f9212 set to non-default values survived the update unchanged. `sizeStep` is also read straight from the file by `onCreate` (`sizeStepNow()`). Settings text follows the system font scale, not the launcher's size step (as before).
- **Messages on the settings screens** use a themed bar at the bottom (no system toasts).

## Theme engine (task 007 B)
- **One definition:** `theme/Theme.kt` (fields: `Palette`, `Typography`, `Shapes`, `Effects`), `theme/Themes.kt` (Default = the look of the baseline 6dfef8b; debug-only test theme), `ThemeManager` (current theme, system dark mode, wallpaper colors, listeners), `ThemeKit` (applies a theme to platform views: switches, check marks, fields, buttons, dialogs). Full field list and how to add a theme: docs/THEMES.md.
- **Reading it:** the theme is resolved from the settings already read at start (no extra disk read); surfaces read it when built and re-apply on change (`ThemeManager` listeners), so a switch needs no restart or recreate (pid unchanged, no blank frame in a recording; one frame may show the sheet still in the old theme while Home behind it is already in the new one).
- **Default** keeps platform looks where the baseline had them (button look, check marks, field underline): a theme field that is null means "the platform's look". A field with its own filled shape takes no control tint (round 18: the settings search field turned orange in the test theme).
- **Test theme (debug builds only):** serif fonts, square-ish corners, translucent and blurred sheets, a cream light variant and a deep purple dark variant following the system, accent and Home veil from the wallpaper colors. Release builds offer Default and the six themes of task 008, never this one.
- **Wallpaper colors:** only `WallpaperManager.getWallpaperColors` (primary, secondary, tertiary), listened to while the launcher runs; no image is read.
- **Hard-coded look check (B2/T9):** `NoHardcodedLookTest` scans Kotlin outside `theme/` and every XML resource (except `values/colors.xml` and `values/themes.xml`, the window styles drawn before code runs, holding Default's values) for color literals, `Color.*` constants, font families and typefaces, corner radii and round-rect calls. It runs in the unit tests and, as `lookCheck`, before every `assembleDebug`/`assembleRelease`, so the build itself fails. Shown failing once each for a color, a font family and a corner radius in code, and for a color, a font family and `<corners>` in XML (round 18).
- **Exceptions (`// theme-ok: <reason>` on the line):** artwork colors of the weather symbols (rain, snow, the sun's glow); the generated per-name avatar color and its letter (search contacts); the calendar's fallback event color; bit masks and a widget host id that look like colors; radii computed from theme values (dot shape, artDp, barDp). Other apps' icons are drawn as they are.
- **Contrast (B7/T11):** `ThemeContrastTest` checks every built-in theme in both variants and with sample wallpaper colors for 4.5:1 (body and secondary text, accent, links against every surface, translucent ones over black and over white); it includes a deliberately weak pair that must fail, and a weakened test-theme color made it fail (round 18, then reverted).
- **Fonts:** platform families, and three bundled ones for the task 008 themes (Inter, DM Sans, Atkinson Hyperlegible), read only when a theme that uses them is shown; never downloaded.

## Size, look and motion
- **Size steps (task 004 B6):** factors 0.90, 1.00, **1.15 (default)**, 1.30, 1.50 (`UiScale.STEPS`) scale row height, icon size and row text (`sdp`/`sdpi`); the system font scale applies on top, and rows grow where their lines need it (task 020). A change recreates Home.
- **Motion (task 004 D2):** `Motion.FAST` 140 ms (fades), `ENTER` 220 ms (slides and pops, overshoot interpolator tension 1.1), `EXIT` 150 ms, `ROW` 200 ms; scaled by the animator duration scale, so animations off is instant (`Motion.enabled()` for code with its own delays). Options sheet 220 ms up with overshoot, 150 ms down; favorites rows 200 ms add/move, 150 ms remove, 28 dp slide along the start side; panel pops from the row (140 ms scrim fade + 220 ms pop, 150 ms leave); picker enter 220 ms spring, 40 dp rise, exit 150 ms; menu sheet 220 ms spring 72 dp rise. Home/list/search transitions stay a quick fade.
- **Colors:** from the theme (see Theme engine). Default: white text with shadow over the wallpaper and a 60 % black scrim in the app list; sheets, settings and reorder screens in one dark style in light and dark system modes.
- **Heads-up and wallpaper:** see "Home, favorites and top area".
- **Gray veil fix:** `defaultFocusHighlightEnabled = false` on every RecyclerView; `settle()` resets fades on onStop, onResume, onNewIntent and focus.
- **Row lists** clip at top and bottom padding only (`RowRecyclerView`), so a dragged row slides to the screen edge.

## Language and right-to-left
- **Convention:** every view follows the layout direction (rows, panels, headers, text aligned to the start edge, chevrons at the end) EXCEPT the letter strip and the dot button, which sit on the physical edge named by their setting ("right"/"left" are screen directions), and swipe gestures (screen directions). The launcher's own list is not mirrored.
- **Bidirectional text:** picker rows and the menu's assignment name use the text's first strong letter for paragraph direction; the typed query in titles is isolated with FSI..PDI; the search field bar follows layout direction; message rows put name/time by layout direction.
- **Languages:** base US English, `values-en-rGB` (British spellings), `values-iw` (complete Hebrew, round 15). The launcher follows the platform language, including the platform's per-app language setting (there is no language screen of its own in `SettingsActivity` and no `localeConfig`).
- **Section indexing** of Hebrew labels follows spec 01 transliteration (see App list).

## Performance
- **Start-up (011 A1). Home's first frame is Home:** the window's first draw is held until settings, favorites, their icons, labels and plates, the strip's letters, the dot button's face and the top area's height are there; all are read side by side from the process's start on. The hold ends after 0.5 s for each thing that does not answer (a broken disk), and Home then comes as far as it is ready. 0.5.0 showed the bare wallpaper first and Home 0.3 to 0.7 s later.
- **What the last run leaves for the first frame** (`files/home.bin`, with a check sum): the favorites' entries, labels and icon stamps. It decides nothing: which apps are favorites comes from the database, and the live list replaces it a moment later. Also the strip's letters and the top area's height.
- **Held top height (011 T2):** agenda lines, weather and tiles that come later must not move the favorites, so the top area keeps the height it had with everything in it until Home has been out of sight once. A line that is gone since leaves its room empty until then.
- **Previews and media controls** are not waited for. They come after the first frame and move only what 06 §6 and 09 §2 allow.
- **The first frame as a picture:** where the platform has not yet saved the app's GPU programs (the first start after an install, and always on this emulator), Home is laid out and drawn into a bitmap by the processor before the window exists, and the next frame is drawn normally. Building the programs took 0.3 s and more. The only difference is the dot button's soft shadow, which is missing for that frame. On Android 10 and older the picture is drawn with the window.
- **Icons for the other variant:** 4 s after a start, a new style or an app change, the favorites' icons for the theme's other variant are drawn to disk when they differ, so that a variant that changed while the launcher was not running (5c) starts complete.
- **After the first frame** come: the platform's app list, label cache, transliteration, usage counts, companion (180 ms), parallax and tilt (500 ms).
- **Given back (011 A3, B3):** the theme page lets its tiles, wallpapers and the photo go when it is left and draws them again when it is back. After a new style the list's icons are drawn ahead 15 s later, as at a start, when the old ones are gone. A stopped observer keeps nothing: the system may hold its side of one for long, and with it an old Home (`ui/SettingWatch.kt`).
- **One collection after a screen was left (011 A3, B1):** pictures no longer used are native memory, which the runtime frees only when it collects, and an idle Home gives it no reason to. Four seconds after a settings screen was left, Home was built again or the icons changed, the launcher asks for one collection, off the main thread. Nothing of this runs at idle.
- **The strip's letters grow in whole pixels (011 B1):** the platform cuts and keeps every letter for each size it is drawn in. With a size of its own for every frame, scrubbing filled over 20 MB with them.
- **Memory over a session (011 T5):** measured between rounds of one process, as answer 019 says. What a session fills and keeps is the app icons (24 MB at most) and the platform's caches for letters, text layouts and drawing; an app can't empty those. A surface that closes lets its pictures go; a list does that with `dropCells()`, because a hidden list isn't laid out and otherwise keeps the cells it showed last. Lists with a few rows (search, options, reorder) keep them on purpose, for the next opening.
- **The strip's letters lean by whole degrees (011 T5):** the platform keeps an entry for every letter at every size and angle it was drawn at, for as long as the process lives, and an app can't empty that store. With an angle of its own for each letter and frame it grew by about 330 KB with every scrubbing. Rounding moves a letter's edge by a quarter of a pixel at most. The same goes for anything new: text isn't scaled or turned freely in an animation.
- **Asking for Home (011 B3):** "Dot button gestures" starts Home by the bare Home request when Weir is the Home app. With the package named, the platform made a second Home beside the first, which took over the app's callbacks; with the component named, one outside the home task.
- **What the app should hold from now on (011 A2), a proposal:** compared on the same machine with the build before, no median reaction more than 5 % longer and no share of missed frames more than one point higher. On this emulator, as `tools/speed_bench.py` measures it: 60 ms to the first frame for returning Home, the list, search, the picker, the panel, a settings category and a section in Default, 80 ms with everything on; 420 ms for the options sheet (390 of it is the long press itself); 140 ms for the variant flip. Values under 60 ms differ by up to 10 % between runs of 20; a decision needs 40 or more.
- **Killed or changed with a surface open (011 B2):** Home comes back as Home after its process was killed, without the list, search text, panel, sheet, picker or icon chooser that was open. Settings, the Icons screen and the theme page come back from the recent apps where they were. A change of font or display size builds Home again: an open list or search stays, sheets, the panel, the picker and the icon chooser close. The language, light or dark and the tile change every surface in place.
- **Strict checks (011 B3), what stays:** at a process's start one look each at whether the folders for settings, files and caches exist (the platform makes it on the first use, on whichever thread that is); a bundled font is mapped when the first view needs it (the text would be drawn in another font otherwise); wallpaper colors are asked for with the application's context, which the check for display contexts reports and which has no display-bound result. Reports of unreleased surfaces name the platform's own objects only.
- **Memory (011 A3):** the list's icons are kept up to 24 MB instead of 40. With more apps than that (over 400 at 400 dpi, over 200 at 560) the ones used longest ago are read from disk again when they come into view.
- **Bad data (011 B4):** a value that is missing, of the wrong kind, out of range or unknown falls back to that setting's default; the others stay. A size step out of range counts as the default step (it was clamped before). Text from outside is cut at 200 characters (labels), 500 (titles), 2,000 (texts) and 5,000 (long texts). A corrupt database is made anew; in one with missing or later tables, the rows that can be read stay.
- **Also at a start:** `Perf.once` markers (logcat tag `LauncherPerf`) stay in the code. Opening the list from the strip does not rebuild and re-sort the model when nothing changed. `HeadsUp` reads system UI resources off the main thread.
- **Crash guards:** the notification panel list has no item animator or predictive animations; preview changes on visible favorite rows go through `setPreview`, not `notifyItemChanged`; the strip-inset change avoids `notifyDataSetChanged` (fixes "Called attach on a child which is not detached").
- **Round 15 size:** the debug APK grows by 169 KB (4.6 %) for the weather and agenda features (code, Hebrew strings, symbols); accepted, as task 005 asks for these features. With weather and agenda off nothing of them runs at start beyond creating two idle objects; debug-only knobs are read on a spare thread.

- **Round 17 size and start-up:** the release APK grows by 33.8 KB (+1.2 %, 2,869,742 to 2,903,582 bytes) for the media controls, the refresh animations, their symbols and texts; accepted, as task 006 asks for these features. With weather off and nothing playing nothing of them runs at start: the media controller registers 450 ms after Home starts and only with notification access and the setting on; the card is built only when something plays. Cold start ("Displayed", 20 interleaved runs each): 325 ms before, 331.5 ms after; the second block of 10 + 10 alone gave 330 / 328.5 ms, so the difference is within the run-to-run spread (Perf markers: first draw +9 ms, favorites in final look equal).

- **Round 18 size, memory and start-up (task 007):** the release APK grows by 91.7 KB (2,903,582 to 2,995,274 bytes, +3.2 %) for the settings categories and search, the theme engine with the debug test theme's code (its values are a few hundred bytes; the code paths are shared), the category icons and the new strings; accepted, as task 007 asks for these. Memory after Home settles: 115.5 / 120.5 MB against 114.5 / 115.9 MB for the baseline (two samples each, interleaved, first sample after install left out): within the run-to-run spread, at most a few MB for the theme objects and listeners. Cold start with Default is not slower (see STATUS).
- **Round 22 size:** the release APK grows from 3,004,722 to about 3,579,000 bytes (+19 %): the Inter font (345 KB), the rest themes, clock layouts, icon packs and the Arcticons installer. Accepted, as tasks 008 and 010 ask for them; Default reads neither font nor themes nor pack code at start.
- **Round 23 size:** the release APK grows by 193 KB (3,579,266 to 3,772,120 bytes, 5 %): 183 KB of it the two fonts that answer 011 §6 asks for. Default does not read them. Settled memory of the release build read about 1.4 MB (1 %) higher in four readings each, and the same in the debug build; no cause was found in this round's code, and it is accepted as within what readings of the same build differ by (up to 1.8 MB).
- **Round 24 size:** the release APK grows by 4 KB (0.1 %) for the package record, the listener refresh and the layout fixes. Accepted. Cold start and memory show no difference (STATUS).
- **Round 25 size:** tasks 012 and 013 add about 148 KB to the release APK (3,776,184 to 3,924,648 bytes). Leaving out the libraries' texts in the roughly 80 languages the launcher doesn't have (`localeFilters`: en, en-GB, iw) takes off 263 KB, so the APK ends up smaller than before. 012 T9 allows 100 KB for task 012; the two tasks were not built separately, but the result is below the limit. Memory with Default is level; with Glass it reads about 1.7 MB (2 %) more in six readings each. The likely reason, not proven, is that app-list rows now have their own height and text size beside Home's, so a second plate picture and second set of letter shapes are kept. Accepted, as 012 H asks for the smaller rows.
- **Round 26 size:** the release APK grew by 95,724 bytes: about 48 KB for the theme variants, the legibility rule and its color library, about 28 KB for the plates (015 E allows 50 KB; no image files), the rest for the settings, the tile and six wallpapers drawn in code.
- **Round 27 size and memory:** the release APK grows by 491,710 bytes: 401,756 of it the two fonts task 016 asks for, 89,954 the five themes, five plates and ten wallpapers drawn in code (T21 allows 150 KB). Memory with Default reads 0.4 to 0.5 MB (0.5 %) more in three readings each, probably the added code and theme values. Accepted, as the task asks for them. The new themes keep panel and button pictures while they are shown; Skeuomorphic's leather is the largest (about 20 MB more than Default).
- **Round 28 size:** the release APK grows by 116,828 bytes: about 50 KB for the springy ends and the parallax, 62 KB for the ten companions, all drawn in code, and 5 KB for answer 016 and the QA fixes. Each task may add 100 KB. Memory with Default reads at most 0.4 MB more, within what readings of one build differ by; cold start is level.
- **Round 29 size:** the release APK shrinks from 4.37 to 2.03 MB (signed): the libraries' and the app's code and resources that nothing uses are taken out by the shrinker. Names in the code are kept, so that a stack trace in a report can be read.
- **Size of 0.9.0:** the release APK grows by about 70 KB (3.4%) over 0.8.0 for task 024: the favorites page, the weather card, the widget picker, the clock's settings, the gestures and their texts. No pictures or libraries.
- **Size of 0.10.0, first part (task 025 A to E, M):** the release APK grows by 31 KB (1.4%): the pages' and modes' code, their texts, and the words of 0.9.0 for the search. Cold start and memory are level (STATUS).
- **Size and memory of 0.10.0, second part (task 025 F to I, 032):** the release APK grows by 53 KB (2.4%), 16 KB of it for the lock animation (its limit is 30 KB): new pages, the preview, eight styles drawn in code, and texts. No pictures or libraries. Memory after Home settles reads 77.2 MB against 76.4 (+1.1%). The cause was not measured apart; the added code and texts are the likely one. Nothing of the preview, the theme page or the lock animation is made before it is used. Accepted.
- **Opening settings (025 J)** takes about 10 to 20 ms longer than in 0.9.0, and Appearance about 40 ms to 70 ms: a page builds all its rows, also those the mode leaves out, so that the counts, links and the switch of the mode need no second build. Far below the task's 300 ms.
- **Memory after scrubbing:** the runtime is asked once, 4 s after the strip was used, to give back pictures no longer used.
- **Typing with results from the bottom** is left as it is: no cost of its own was found, and the difference is within what runs of the same build differ by.
- **Size of 0.8.0:** the release APK grows by 34 KB (1.7%) over 0.7.0 for tasks 020 to 023; no new pictures or libraries.
- **Size of 0.9.0:** 74 KB (3.6%) over 0.8.0 for tasks 024 and 026, of which 026 is 4 KB; no new pictures or libraries.
- **Cold start of 0.8.0:** its median is 3.5 to 7 ms (1 to 2%) above 0.7.0's on the emulator, with equal means in one of the runs. Task 023 adds nothing to it: a build from the middle of round 35 is as slow. Which part of tasks 020 to 022 it comes from was not looked for: it is less than one start differs from the next (270 to 339 ms). Accepted for that reason.
- **Round 32 size:** the release APK grows by 7,412 bytes (0.4 %) for the fixes of QA rounds 28 and 29; no new pictures or libraries.
- **Round 42 size:** the release APK grows by 5,168 bytes (0.2%) over round 41 for the way to the quick settings, the everyday words of the settings search and one explanation.
- **Round 44 size:** the release APK grows by 28,728 bytes (1.3%), nearly all for Report a problem; no new pictures or libraries.
- **Debug builds store their code uncompressed:** it was unpacked at every start, which made debug cold start grow with the code (393 to 417 ms; 382 against 403 ms after the change). The debug APK is therefore about 11 MB. Release is not changed.

## Testing tools
- **`tools/state.py`** writes the favorites in one step and waits for a locked database. Row by row, a start of the launcher in between (the system starts it for notification access) may have left a list without its last rows: seen twice in round 35, not repeated in 68 tries, so the cause isn't proven.
- `:samples` builds tiny labeled test APKs; `:notifier` (debug) posts notification scenarios, runs media sessions, the test calendar and (round 18) test wallpapers (`wallpaper --es color RRGGBB --es color2 RRGGBB`, `wallpaper_clear`); `:a11yprobe` reads accessibility nodes (with `heading=` since round 18); all signed with the development key. Debug knob `--es theme default|test` on `DEBUG_WEATHER` switches the theme setting.
- Scripts in `tools/` (cold start `coldstart.sh`, per-round `r*_*.sh`, UI dump helpers); unit tests cover sorting, matching, placement (`SectionPlacement`, `LowPlacement`, `HeightSnap`), `SwipeRule`, relative times, spelling.
- **Robolectric, for tests only:** `StoredNamesTest` needs the platform's own SQLite and preferences to read files written by 0.6.1. Gradle resolves the Android runtime it uses (Robolectric's own download is off). Other tests don't use it. The files in `app/src/test/resources/stored-0.6.1` must not be written anew.

## Task 005: clock padding, weather, agenda

### A. Clock padding and layout (task 005 A as amended by answer 009 §1)
- Padding around the clock: start 44, top 56, end 16, bottom 32 dp, each times the size step's factor (465a291/e5f9212: 64/24/24/36). The start padding lines the time up with the favorites' icon column at the default step; the top padding gives clearly more room under the status bar (about 169 px at the default step instead of 72). The automatic height and the answer 007 snap point measure the content with it.
- **Width:** with the clock the top area has equal side margins (the smaller of the two side reserves; the strip's band starts below the top area's content), so the content spreads across the screen.
- **Arrangement:** with weather, the time (date in a smaller line under it) sits at the start side and the weather level with the time at the far side (`WeatherBadge(large = true)`: 40 dp symbol, 30 sp number, not scaled by the size step, 16 dp × factor gap). When time and weather don't fit side by side at full size (large steps with the 12-hour format), the time shrinks (`FitTextView`); nothing overlaps. Without weather, time, date and agenda lines are centered across the width; no room is kept for the weather. Right-to-left mirrors it (the time and date take the layout direction, `TEXT_DIRECTION_LOCALE`, so digits no longer stay at the left, QA r15 part 1). At a set height below the content the clock scales from its start edge (centered content: from the center).
- Order: time, date, then the next events (answer 009: "clock, date and agenda" uses the same layout with the agenda below).
- The weather counts in the automatic height (005 B1 choice), also in the height slider's snap point: settings measures it at the width Home gave the top area (`LauncherApp.topAreaWidthPx`), so both agree (QA r12 T14); at a set height that is too small it scales with the clock (answer 007 §2 rule).
- At a set height below the content, `TopArea.fit` drops agenda rows from the end (whole rows only), keeping clock and date. Below the clock's natural height the whole clock (padding included) scales down to 60 %; below that the padding gives way first (the time and date keep 60 % until only a 2 dp margin is left, then shrink with the height), the date is left out where it would be under 45 % of its size, and only where the time alone would be under 15 % (about 11 sp) is nothing drawn. The scale is continuous in the height. At the default step this shows the time at 20 dp and 40 dp and time and date from about 60 dp (QA r19 part 4 V2/O5: nothing was drawn below about 62 dp). A fixed height in dp gives a smaller clock at larger steps, since the padding scales with the step (O13, kept).

### B. Weather
- **Sources:** Open-Meteo forecast (`current=temperature_2m,weather_code,is_day`) as primary, MET Norway Locationforecast 2.0 compact as fallback (only when the primary fails or has no data, and only with a project address set at build time: while `projectUrl` is still the placeholder the real MET Norway service is never contacted, `Identity.fallbackAllowed`; a debug build pointed at the stand-in may still use it; answer 008 §1), Open-Meteo geocoding for the place search (`name`, `count=8`, `language` = the UI language, `format=json`). Temperatures are stored in Celsius; the unit is applied when shown.
- **Network:** `net/Http` is the only network path: the platform's HttpURLConnection, HTTPS only in release (network security config without cleartext), no cookies or caches, `User-Agent: Weir/<version> (open-source launcher; <projectUrl>)` (the owner supplies `projectUrl` at build time, see BUILDING.md; it is not stored in the repository). `NetGate` allows forecasts only while weather is on and place searches only while the place dialog is open (or weather is on). No other request exists in the app.
- **Display durations:** normal for 60 min after a fetch, faded (alpha 0.45, spoken "not up to date") until 6 h, then hidden. No error dialog anywhere.
- **When it updates by itself:** see "Task 029". Only while Home is started and the screen is interactive, a requirement from MET Norway's terms ("must not retrieve new data as long as the application is not in use", answer 008 §2) (Handler timer + SCREEN_ON receiver while Home is started; no service, alarm or job). The last attempt is stored, so a process restart adds none. Each automatic attempt: one Open-Meteo request, plus at most one MET Norway request (its `Expires` cache may answer without one).
- **Storage:** `files/weather.json` (last observation, MET Norway cache headers, last attempt, last rounded device reading). Turning weather off deletes it at once. The named place is kept in settings, so turning weather on again doesn't ask again.
- **Location:** default "a place you name" (search in the settings page, debounced 400 ms, from 2 letters; results "name, region, country"; stored as fixed coordinates). "Device location" asks ACCESS_COARSE_LOCATION when chosen (refused: stays on the place), reads it only for an attempt that is due or asked for (029 D2; providers tried in turn: fused, network, passive), rounds to one decimal before storing or sending. No background location permission is requested.
- **Units:** automatic = `LocalePreferences.getTemperatureUnit()` (Android 14 regional preference, else the locale's usual unit); override Celsius / Fahrenheit. Shown as "12°" without a unit letter, isolated (LRI/PDI) so the minus sign stays with the number in right-to-left text. Locale and setting changes apply without restart.
- **Card and credit links:** what a tap and a long press do, and the card, are in "Task 024 D". Settings list links to Open-Meteo, MET Norway and the CC BY 4.0 license text; links go to the user's browser (`WeatherLinks`), the launcher makes no request itself (answer 008 W3). Names: neither "Yr" in a name or logo.
- **Terms (Open-Meteo, MET Norway):** see CREDITS.md. From general knowledge only: the terms pages could not be read in this environment (no web access); the owner checks them (QUESTIONS).
- **Testing aids:** `tools/weather-standin.py` (both services and geocoding, request log, per-service ok/fail/block/refuse/empty), debug-only knobs by broadcast (`net/DebugKnobs`: stand-in base URL, one factor `weather_speed` that shortens all of the weather's times), `tools/net-traffic.sh` (all traffic of the app's UID). The emulator reaches the stand-in through `adb reverse` as 127.0.0.1 (10.0.2.2 is not reachable behind the build host's proxy); the debug network config allows cleartext to 127.0.0.1/localhost/10.0.2.2 only.
- **The place search while weather is being turned on (answer 020 §2)** is the one request with weather off. The row says "Type a city or town" meanwhile. What was typed but not yet sent is dropped when the settings pause or the section
  closes; coming back to the same page keeps the field, and only new typing asks again.

### C. Agenda
- **Data:** `AgendaRepository` reads `CalendarContract.Instances` on a background dispatcher, keeps the result in memory and publishes it. It is active only with the permission granted and the agenda in use (an agenda dot assignment or top content "clock, date and agenda"). The first read is 500 ms after process start (not on the start-up path). Then it re-reads on provider change notifications (debounced 300 ms), date/time/zone changes, settings changes, and a non-waking alarm at the next midnight or at the end of the earliest shown event. It never polls.
- **Range:** day-aligned: from now to local midnight after today + N−1 days (choices Today, 3, 7 (default), 14, 30 days). Events in progress are shown; ended events are not. Order within a day: all-day first, then by start, then by title.
- **Calendars shown:** an explicit per-calendar choice overrides the system's visible flag; calendars without a choice follow it (so the default is "the visible calendars" and new ones appear). A list of check boxes in the page, with name and account.
- **Sheet:** a view over Home or the app list (not an Activity), bottom sheet on a dim scrim, clear of the navigation bar; heights, rows and texts as in 012 F below. It lies over the dot button's band (the button is under the sheet anyway); QA r15 part 3 saw that band as about 235 px of empty sheet above the 3-button bar. It has a header ("Agenda", the range, "Open calendar") and is grouped by day ("Today", "Tomorrow", then e.g. "Thu, Nov 19"). Times follow 12/24 h; all-day events say "All day"; an event that began on an earlier day shows "Until …". Closed by Back, a tap on the scrim, a swipe down with the list at its top, or Home (then plain Home; a further Home opens search, 005 T16). Motion per Motion (instant with animations off).
- **No frame without events (T11):** the sheet is filled before it is shown. If the data were not read yet, opening waits for them up to 400 ms and only then shows a quiet "Loading events…".
- **Permission:** asked when the agenda action is assigned (after the assignment, the picker waits for the answer) or when "clock, date and agenda" is chosen. Refused: the sheet explains and offers "Allow". After a permanent refusal it offers "Open app settings". The top area then shows clock and date only.
- **Top area:** up to 3 next events, one line each (bold time or "All day", then the title), as wide as their text; a tap on a row opens that event, a tap elsewhere in the list opens the sheet. Labels are refreshed with the clock's minute tick (so "Tomorrow" moves on at midnight).
- **Opening events:** VIEW on the event's content URI with begin/end extras; "Open calendar" = MAIN + APP_CALENDAR; neither available → a short snack message.
- **The calendar's start screen beneath a day or an event (030 item 2):** `CalendarStack` goes by what the app declares, never by what is open. The start screen is opened with the request of a tap in the app list, and the day or the event goes on top. Alone, as before, when the start screen can exist only once, clears others (`clearTaskOnLaunch`, a document mode), is refused, is missing, or when the system would ask which app to use; also when both are one entry that isn't opened twice while on top, and when the day's screen would land in another task (two calendars in the recent apps).
  - Two entries, and a day or an event that covers the screen: both in one request. The start screen isn't even created before Back leads to it, so it can't flash.
  - One entry for everything, or a see-through one that may only forward: one after the other. The day or the event is sent when Home is covered (`onStop`), when the start screen has gone away again (`onResume`), or after 3 s. The start screen is seen for a moment: the system has no other way to keep a forwarding entry in order.
  - The start screen beneath counts as no use of the app: only starts from the list, favorites, search and the dot button do.
- **Work-profile calendars:** left out. The enterprise calendar URI needs the work profile's admin to allow cross-profile calendar access (extra setup), and the emulator's work profile has no profile owner to test with.
- **Nothing leaves the device:** the agenda code has no network path.

### Hebrew
- Round 15 adds a full Hebrew translation (`values-iw`) of the launcher's own text, including the 005 strings (QA r10 part 4 obs. 3). Device-settings titles in search come from the shipped English index and stay English.

## Fixes from QA (rounds 16 to 18)
- **Scrub placement edges (QA r16, answer 009 L4):** the first letter (strip index 1) leaves the list at its top (its first entry sits below the line there because the favorites rows come first). The last two letters, and any letter whose rest of the alphabetical part fits below the line, scroll the list to its end so the settings entry and the recent apps show; every other letter is placed at the one-third line. (`SectionPlacement.firstEntryTop`: `stayTop`, `alphaEnd`.) The action picker keeps its plain line (L6 passed).
- **Dialogs under force-RTL (QA r16):** `ThemeKit.style` gives a dialog window the direction of the activity's window, applied after the window's first pass (the window root resets it to the configuration's direction first). This covers the weather card and every other dialog on Home; settings have none.
- **Options sheet and the 3-button bar (QA r16):** the floating sheet window is moved down by the bar's height and its bottom padding grows by the same amount, so the surface reaches the screen's bottom edge behind the bar (animated and no-animation branches).
- **Test theme Home accent (QA r16):** with wallpaper colors the Home accent is the wallpaper's primary color lightened 35 percent and moved until it reads on the veil and on black.
- **Centered clock without weather (QA r16):** the end padding equals the start padding while centered, so the time, date and agenda are centered on the screen, not on the padded width.
- **Kept as is (QA r16):** the time's digit height shrinks at the two largest size steps (the clock block scales to fit its space; larger steps need the room for the favorites); in force-RTL the time block's edge and the favorites' icons differ as in left-to-right by the same paddings; the summary line of Home lower-cases the top area value so both values read alike; the contacts permission prompt on the first search stays the platform's; the live theme switch may show the sheet one or two frames after the screen behind it.
- **Cold-start swipe guard (005 T11):** `DotGestureRecognizer.onUp` treats a release more than a touch slop from the down point as a swipe whenever no move reached it, whatever the held time (round 17: under host load the down was handled about 1 s late and then the release came alone; held time said "long press", so the menu opened). Timer decisions (long press, register, hold for menu) run through `DotScheduler.afterInput` (the next frame, after its input phase) and belong to the touch they were set for, so queued moves of a late-delivered swipe are seen first. Timers count from when the down was handled; the release still judges by the events' own times.
- **Language change:** the dot resolver's names and saved faces are keyed by the locale and cleared on a live locale change; the agenda sheet's title and control are set at each render; the picker is rebuilt when the layout direction changed since it was last open; the picker's row side where rows begin has 40 dp more room so the letter indicator does not cover icons.
- **Agenda sheet viewport:** never ends on a day header with less than 32 dp of its first event in view (it ends above the header instead).
- **Menu rows:** the gap between symbol and label is a margin (shown in both directions).
- **Previews on every row of an app (06 §9, QA r14 FAIL):** an app can have two app-list rows (its section and the extra section's "new" block); preview refresh finds what changed per app and then updates all of its rows (also the favorites' adapter).
- **Favorites hint (001 38):** the Home message sits above the search field while the keyboard is up (it was hidden behind the keyboard after the first time).
- **Second strip edge (QA r13/r14 observation):** a touch on the edge that is not the strip's own side starts scrubbing on a vertical move, a 120 ms hold (`SECOND_EDGE_HOLD_MS`) or a release (tap); a clearly sideways move (dx > 1.2 x dy past the touch slop) hands the touch to the rows underneath (`ScrubberView.forward`), so a right swipe on a row from x 100-150 opens its panel. The strip's own edge starts at once as before. The action picker's second edge is 44 dp wide (own edge 72 dp) and its row-start extra room 24 dp, so rows keep their width.
- **Strip moves unbuffered:** the strip requests unbuffered dispatch at touch-down (no per-frame batching or resampling, which at very fast slides could predict the last position letters beyond the finger). Not reproduced here (needs ~20 px/ms injection).
- **Gesture exclusion:** the platform honors at most 200 dp of exclusion per edge; the strip keeps its lower part (where the dot button's band is). The rest of the band is still usable because the system back gesture takes only horizontal swipes from the edge; a vertical strip drag is not taken.
- **Faded weather:** gray (desaturated) symbol, light-weight number and alpha 0.5, so an old value is distinct from a fresh one at a glance (QA r14 part 4).
- **Agenda sheet viewport:** also never ends on a half-cut event row: it ends at the top of the row that would be cut (or above its day header); a 20 dp fading edge shows the list goes on.
- **Agenda tap area:** a tap anywhere across the top area's width at the agenda's height opens the sheet (also in the column's side padding, wide at large steps).
- **App list from the dot:** "Open app list" always opens at the list's top (cancels a pending end-of-list correction).
- **Back from app details:** details opened from the app list (or search) return to that view; only from the favorites does coming back mean plain Home.
- **Settings screen** opened from Home starts fresh at its top (`FLAG_ACTIVITY_CLEAR_TASK`); returns from system screens it opened go back to the same instance.
- **Options sheet direction (QA r15 part 3):** the sheet takes the layout direction of Home's window explicitly (it stayed left-aligned under force-RTL in QA's run; not reproduced here, where it mirrored already).
- **Options sheet with animations off** draws its own 50 % scrim at once (the platform's window dim still ramped up over about 0.3 s).
- **Small items:** indicator-only app-list rows speak "has notifications" only; snooze shows "Snoozed for …"; the picker's search hint follows a language change; the bright halo reaches most of its size within about 120 ms (before the menu rises over it); the dot's message with a control stays 9 s; a stored setting of the wrong type falls back to its default instead of a crash loop.
- **Not changed (by design):** the fresh-install phase with only wallpaper while the apps are first read (answer 007 §3: hint and strip appear together once the apps are known); search results that overflow scroll above the field with the web row last (answer 004 item 1); the end-of-list "new" block repeats rows of the main list (spec 01 §3/§6).

### QA r15 items handled in round 18 (besides those noted under their features)
- **Dot button messages** ("Button hidden…", the lock-screen action message) sit in the dot button's band below the last favorite row like the Home messages, keeping the button's column free on its side (they covered the last row; found in round 18 while checking 007 A4).
- **Set top-area height with the media card:** the favorites' scroll end stays above the dot button's band (QA r15 part 2: the last row reached the screen's bottom edge at 400 dp).
- **Media card on the lock screen:** at screen off the card is hidden at once and its texts, artwork and descriptions are dropped, so no stale title stays in the view tree; sessions are neither registered nor read while the keyguard is locked, and are registered right after unlock (USER_PRESENT, or a 250 ms retry when the unlock finished before Home restarted); a later Home start registers after 30 ms instead of 450 ms. Card shown about 1.5 s after the PIN in the worker's run (QA saw 2.4 s).
- **Manual weather refresh with the primary unreachable:** a manual request gives up after 6 s (2 s connect, 4 s read; automatic ones keep 10 s); the message came 4.6 s after the tap (was 10 s).
- **Force-RTL, step 0, weather close to the time:** not reproduced with the answer 009 layout (about 55 px gap at steps 0 and 1). Weather beside the date at step 0: superseded by answer 009 (the weather sits level with the time).
- **Kept by design:** the notifications toggle stays off after access is revoked and granted again (spec 06 §1 item 6: the toggle shows off and turning it on again runs the grant flow), while the media controls return by themselves (they follow access, not the toggle); a swipe from inside the strip's second touch area (x < about 70 px) on a row does nothing; a favorite whose app is disabled is hidden silently (spec 03: a temporarily unavailable app disappears from favorites and its slot is remembered); the contacts permission dialog on the first search is task 003 C07.4's ask on first use; swipes sent before the first frame under heavy load are lost (no frame to touch yet).

- **Round 20 (QA r17):** the first letter after `#` (strip index 2 when the first section is `#`) leaves the list at its top, like `#` itself. A letter's scroll to the list's end is limited so its first entry never goes above the area's top (V, W with a long tail). The weather card's text lines follow the window's direction. The test theme's strip letters, highlighted letter, row sublines, placeholder and the dark dot button fill derive from the wallpaper-based Home accent (dot symbol moved until it reads). **Kept:** the app list and the picker scroll their rows behind the translucent 3-button bar (edge-to-edge, as the system's own lists do); at the list's end the last row stays above the bar, and sections are placed in the area above it. The rule for "the last letters" stands (owner's word).

### QA r18 part 1 and r19 parts 1 to 4 (round 21), against edition 2
Fixed (details under the features above where they change a rule):
- **Action picker, stationary press (05 §9, 02 §4a):** the spotlight is applied again after the layout that the jump causes (`onScrolled(0, 0)`), so rows kept or rebound by that layout get the hidden/shown state of their new positions. A press that does not move made only one `scrubTo`, before the layout, and the whole list stayed visible.
- **Action picker with 3-button navigation:** the rows end at the bar's top (`clipToPadding`), like the app list (QA r18/r19: rows were drawn behind the bar).
- **Test theme sheets (debug only):** the see-through sheet color is 95 % opaque (was 85 % dark, 90 % light), so Home content (media card, clock) no longer shows through the agenda sheet's text. The emulator image draws no cross-window blur.
Kept, with the reason:
- **Action picker's first letter at the placement line:** 02 §4 ("The action picker uses the placement line with only the two general exceptions") and 05 §9; the built-in actions sit above the first letter, so the list can scroll there.
- **The extra section repeats newly installed apps after the more marker** (01 §3 "Extra section", 02 §2a): the extra section lists the settings entry and the newly installed apps, which also stay in their own letter sections. QA's 50-entry set is all "new", so the tail is long there.
- **Y, Z and the more marker give the same view on a fast fling:** 02 §4, 009 L4 as the owner confirmed it (the last two letters scroll the list to its end).
- **Partial row at the top with the list at its end (3-button):** the end position is set by the list's end; whatever row is then at the top is cut where the area begins (natural scroll position). The selected letter's first entry never goes above the area's top.
- **Gesture exclusion on the second edge reaches lower than the visible strip's band:** the second edge has no dot button, so its own band (the one its touches use) ends lower; the exclusion covers the lowest 200 dp of that band, where scrubbing from that edge happens (QA r19 part 1, "Other notes").
- **Strip letter after its only app is disabled:** not reproduced: with the bulk sets disabled so that "Quiz" is the only Q, the Q went away and came back within the first screenshot (about 1.05 s, the capture time) in 9 of 9 disables and 10 of 10 enables, and about 0.2 to 0.4 s after the command in 3 screen recordings. Reload is 120 ms after the platform's callback; QA's one 2 s case was on a host with load 13 to 16.
- **Removed app visible for about 0.8 s on a loaded host:** within 001 #16's "about 1 second"; same path as above.
- **Pull-down on fast drags:** not reproduced (7 of 7 fast drags of 600 to 800 px over 150 to 400 ms returned, with `input swipe` and with raw three-step motion events); the flick rule above was added so a short fast drag returns too.
- **Settings text does not follow the size step:** 10 §1 lists what the size scales (rows on Home, list, search, picker, panel, plus the clock, media controls and theme text sizes); 11 §A asks that settings work at every step. Settings follow the system font size.
- **Notification panel over part of the strip while open:** the panel is a modal card that closes on a tap outside; the strip is not usable while it is open anyway.
- **Expand chevron on "indicator only" app-list rows:** it is how the panel opens without the swipe setting (06 §7).
- **Short panel open animation:** within 10 §3 ("short, fast"); about 150 ms.
- **Hint card pushes the favorites down at height "none" (V1/O9):** no favorite row may lie under the card (06 §1, 08 §2); the space returns when the card is dismissed.
- **Weather description in English under an Arabic launcher locale (V3):** no Arabic translation exists; new languages are not in scope (10 §2). Digits follow the locale.
- **Platform and image behavior (O1 to O4, O6 to O8):** adaptive brightness entry hidden where the image has no automatic brightness, the platform's choosers with two handlers, the quick-contact card's form, the platform's "don't ask again" after a second refusal, a dialer's own state.
- **Snap travel (O10, 08 §2 "keep it small"), Refresh animation (O11, 08 §5.4), Home on Home opens search (O14, 00, default on):** as specified.
- **Weather location shown as "device" (O12):** the setting is stored as "device" only in the permission's granted callback; "location read: none" is the emulator without a last known location (with the permission granted).
- **Test theme row title and "now" in cream (QA r18):** titles use the primary text color; the wallpaper accent is for sublines, strip and the dot button (007 T10).

### QA r38 (round 39), kept as they are
- **Agenda at a set height of 250 dp:** no row is drawn, because whole rows only are kept and the room left is smaller than one.
- **A row faintly visible through Glass's sheets:** they are 94% opaque, see "Glass and Aero".
- **Skeuomorphic's rows below the 90% line:** its panel cuts them at the stitch line ("Task 026 B").
- **Letters close to each other, or over icons, at the bulge:** the owner approved the look.

### QA r22 parts 1 to 3 (round 24)
Kept as they are:
- **Light status icons over the dimmed sheet, faint strip letters over a busy wallpaper in Default, One line at the start side, 40 dp clocks, high and low after choosing Glance, steps from 0, contacts question:** as in "QA r21" below.
- **One line looks the same at all size steps with everything on:** it then fills the width at every step, and task 008 asks for one line. With fewer items it grows.
- **"Match the theme" orange on cream:** the test theme exists in debug builds only.
Changed:
- **Side space of Big, Analog and Glance** stops growing at the standard size step, so their small texts grow with every step. Big's small line may shrink to stay on one line, but not below its size at the standard step.
- **Glance's alarm tile** stays on one line and its text gets smaller where it has to, down to 9 sp (QA r28 p4b).
- **Unusable switches** are a little brighter than in round 23, still fainter than a switch that is off.
- **Focus mark:** screens, panels and lists do not take the platform's focus veil, only controls do. The mark is a 2 dp line in the text color with a 1 dp line in the background color inside it (`FocusRing`), in every theme, along the surface's own shape; the ripple's faint fill is left out.
- **Fading the dot button** fades each thing it draws, not a layer of its size, which cut off the tips of Glass's diamond.
- **Very short screens:** the strip's band reaches higher when its letters would otherwise touch.
- **The dot button's menu from settings** is asked for inside the process (`LauncherApp.askDotMenu`), not by an extra of Home's intent.
- **Icons cards:** an update shows the installed version too. Each variant keeps its own failure line until its next attempt, also after the screen was closed; it is not stored, so it goes with the process.
- **Theme previews** are mirrored in right-to-left layouts.

### QA r21 parts 1 to 4 (round 23), kept as they are
- **Default over a light wallpaper (QA r27 p1 V5, V6):** the veil goes on to the screen's bottom edge, the more the lighter the wallpaper is, and the strip's letters are opaque there and drawn twice, so that their shadow is denser (4.8:1 on white); the star is halfway between the accent and the letters' color (3.5:1). Over other wallpapers, also busy ones, Default looks as before (008 T2), so its letters stay faint over light spots of a busy picture.
- **Light status icons over the dimmed options sheet in Daylight and Paper:** the system draws them while a window dims the screen; the launcher asks for dark ones.
- **One line at the start side with only time and date:** items come and go at its end, so its start stays put as in the other layouts. Centering is Standard's rule (answer 009 §1).
- **Analog, Big and One line at 40 dp:** see "A top area set to 40 dp" in task 008.
- **Glance's high and low come with the next allowed refresh:** 08 §5.3 lets a request ask only for what is shown, and choosing a layout is no reason for a request. A manual refresh brings them at once.
- **Steps read 0 at first:** the sensor counts from the first reading. The explanation before turning it on now says so.
- **Contacts question at the first search:** 07 §2.1, asked once.
- **NullPointerException while `adb install -r` replaces the running launcher (QA, 1 of 56):** platform start-up only, no launcher code in it.
- **Fixed cause, row bump at the first preview update:** Home estimated the first row's place before the new preview was laid out, and the next update slid all rows by one preview (10 of 10 restarts, 0 of 10 now). The place is read after each layout pass.
- **Fixed cause, media title:** a text view skips measuring when the new text has the same height, so one or two lines was not decided again. The title now asks for it.

### QA r20 parts 1 and 2 (round 22), against edition 2
- **Weather symbol and number change in one frame at a manual refresh (O5):** kept. The specified motion (08 §5.4) is the symbol's animation, which follows the change; fading the value as well would add a second motion.
- **Date left out and small time at 20 to 40 dp (O6, V1):** kept. The user chose that height; the time stays readable the longest (08 §2 "Below the full height").
- **Clock padding grows with the size step (O13):** kept, as in round 21 (10 §1).
- **Strip stays on the right in right-to-left layout:** kept. Its side is a setting that names a screen edge.
- **Contacts and web rows move down when the store row arrives:** kept. The order of groups is fixed (07 §1.3).
- **Gray background on the first favorite:** kept. It is the keyboard focus mark, shown after a key press only; without it keyboard users can't see where they are.
- **Track change:** a true cross-fade, the old content fading out as a picture. The same track reported again does not restart it.
- **Media title:** whether it takes one or two lines depends on the text and size only, not on the track before.
- **Tenth-favorite message:** waits until Home is in front.

## Task 006: manual weather refresh, media controls on Home

### A. Manual refresh
- **Start:** the arrow on Home or in the card (029) asks `WeatherRepository.requestManual()`; the card stays open. The animation plays on the card's symbol and on Home's.
- **Limits:** one manual attempt per 5 minutes (`WeatherSchedule.MANUAL_LIMIT_MS`, last manual time stored in `weather.json`): one Open-Meteo request, never the fallback. A manual attempt that fails does not start the window (QA r15 part 1): the stored time goes back to the previous manual attempt, so another tap tries again at once. Within the limit: no request, the animation plays over the stored value (normal or faded by its age). A manual attempt also counts as the automatic schedule's last attempt (the next automatic one is a full interval later). If an automatic attempt is already running, its answer is the manual one's. Debug knob: `--ez manual true` asks for one.
- **One connection for each forecast** (029): it is closed after the answer. The platform repeats a request by itself when a kept connection turns out to be closed, and one tap then counted as two at the service.
- **Signs:** the arrow turns while a request runs (029 C); where Home has no room for the arrow, the symbol pulses gently in alpha (0.55-1, at least 300 ms, at most 15 s). On failure (no connection, failed fetch) the stored value stays and "Couldn't refresh the weather. Showing the last update." shows in the card, or as a Home message with the card closed. No dialog.
- **Animations (1.4 s, Canvas and ValueAnimator only, `WeatherAnim`; the moving drops and flakes use the symbol's own colors and stroke, and its gray filter when faded, QA r15 part 1):** clear day: sun turns ±28° and swells 8 %; clear night: moon tilts ±12°; partly cloudy, cloudy, fog: the cloud drifts out and back; rain, drizzle: three drops fall and fade; snow: three flakes drift with a sway; thunder: two soft glows and a short shake; unknown: a scale pulse. Applied to the symbol only (no relayout); they take no touches and are canceled when Home stops. Animations off: no pulse, no animation, the value simply updates. Automatic refreshes never animate.
- **Evidence format:** the task asks for a short recording of each animation group. The standing rule is to keep recordings out of the repository, so the recordings stay under /tmp (described in STATUS) and the repository has a frame sheet per group (`docs/screenshots/006/wx-anim-groups-sheet.png`).

### B. Media controls on Home
- **Source:** `MediaSessionManager` sessions through the launcher's notification-listener component (spec 06 §1 item 1; the notifications toggle need not be on). Registered only between Home's onStart and onStop, 450 ms after onStart (never on the start-up path), and only with the setting on and access granted; with either missing nothing runs.
- **Which session** (one that was swiped away is passed over, "Task 026"): the playing one (also buffering, connecting, skipping) with the latest "went to playing" time, per session token in memory; a session first seen while playing ranks by the platform's order. Otherwise the most recently paused one within the grace.
- **Times:** after a pause the element stays 10 minutes with play shown (debug knob `--el media_grace_ms N`); a stopped, errored or gone session removes it at once.
- **Place:** directly above the first favorite row, never above the favorites' upper limit (below the top area, the heads-up room or the hint card). While shown it counts as content: on automatic height the favorites' bottom edge stays and they may scroll; with a set height they move down by its height (answer 007 §1 as amended by 006 B2). The picture starts where "Task 026 A" says and the buttons end before the strip's touch area. In right-to-left the places mirror with the rows. Not shown in the app list or search.
- **Look and measures:** see "Task 019".
- **Actions:** controls call the session's transport controls; a tap elsewhere on the controls, the gaps included, opens the session's activity (background start allowed on API 34+), else the app's launch intent.
- **Motion:** fades with `Motion.FAST`/`EXIT`, track change cross-fades the content; instant with animations off. While it fades out the slot keeps the card's height (`mediaSlotH`) and follows the rows as they slide up (004 T27 FAIL in QA r19 part 2: the slot shrank to 1 px at once, so the fade was clipped and the card vanished in one frame).
- **Privacy:** what plays is kept in memory only, never logged or written, hidden while the keyguard is locked or the screen is off; artwork only from the session's bitmap (no network).
- **Setting:** "Media controls on Home" (default on) in Home › Media (task 007); without notification access its summary says access is needed and a tap offers the grant flow (its own explanation, which does not switch notification previews on).
- **Test helper:** `notifier` `MediaService`, shell-controlled sessions "A" and "B" (play, pause, stop, track with title/artist, a long title, artwork of five shapes, from a file or none, any mix of previous, next, rewind and fast forward, tracks that change by themselves), every received control logged under `NotifierMedia`.

## Task 008: themes and clock layouts

### Themes
- **Where they live:** Default is in `Themes`; the six are in `theme/ThemesNew.kt`, loaded only when one is chosen or the theme setting opens. A theme's extra values (veil, edge, plate, weights, marks) are its `Look`; Default has none and takes the old drawing paths.
- **Changed from the owner's values:** Night's strip letters are `#b3a595` instead of `#9d9083`, for contrast. The own accents of today's variants are fixed colors, drawn exactly as before task 014 (014 E2); a chosen accent goes through the legibility rule, so it can look lighter or darker from one surface to the next.
- **Veil** (alpha over the darkest / the lightest wallpaper, in between by the wallpaper's brightness): Daylight 80 / 45 % (light), Night 50 / 78 %, Wallpaper tint 35 / 74 %, Frosted glass 25 / 71 %. Pure black and Paper cover the wallpaper instead. For the six, the veil runs to the bottom edge under the navigation bar.
- **Frosted glass on Home has no blur.** Android can blur behind a window, not the wallpaper behind part of the app's own window, so the row, strip and dot plates are see-through dark plates always: `#101418` at 62 %, 4.5:1 for the text over white; radius 18 dp, gap 3 dp, 25 % white edge. Each plate is painted once and drawn as a stretched picture. While the strip is used its plate becomes a curved ribbon under the letters (013 C). Press and focus marks on a row have the plate's shape. Nine favorites still fit.
- **Blur is used for dialog and options-sheet windows only,** where the device allows it: 16 dp (Daylight, Night, Wallpaper tint), 24 dp (Frosted glass).
- **Strip letters** in Night, Wallpaper tint and Daylight have a denser shadow (halo in Daylight) for busy wallpapers. Default is unchanged (T2).
- **Switches:** Paper has one color, so its switch is drawn by the launcher (`ThemeKit.inkSwitch`): on = filled track with a paper knob, off = outline with an ink knob. In every theme a switch that can't be used is fainter than one that is off.
- **Paper:** dots every 18 dp, 1.6 dp wide, ink at 18 %; edges 2 dp; the time in previews is ink; the charging bolt is cut out of the battery symbol because there is no second color.
- **System bars:** dark status and navigation icons in every light variant, on Home, sheets, dialogs and settings. A small dialog that dims or blurs makes the system draw the navigation icons white, whatever the windows ask for; so in light variants an empty panel window over the whole screen, below the dialog, dims and blurs instead (`DialogScrim`, QA r25 p1). The system's own light band behind a 3-button bar is switched off: the page's color goes on under the bar.
- **Accent palette:** blue `#3D7BD9`, teal `#139C93`, green `#4CA64C`, amber `#E8A33A`, orange `#EF6C33`, red `#E5484D`, pink `#E8559A`, purple `#9B6AE8`. The setting shows the adjusted color. Default, Paper and Wallpaper tint ignore it and the setting says so.

### Fonts
- **Inter** 3.18 variable, cut to the needed characters (`tools/fonts/make-inter.sh`), OFL 1.1, `assets/fonts/inter_var.ttf`, 344,708 bytes; read only when a theme that uses it is chosen. Missing characters fall back to the platform font.
- **DM Sans** (Wallpaper tint): the variable file from the handoff at optical size 14, weights 300 to 700, `dm_sans_var.ttf`, 84 KB. **Atkinson Hyperlegible** (Paper): Regular and Bold, 49 KB each; it has no weights between, so `FontSpec.variable` is false and a medium weight shows as Regular or Bold. Both keep the same characters as Inter, OFL 1.1, made by `tools/fonts/make-theme-fonts.sh`, which checks every handoff file against MANIFEST.md first. Neither has Greek or Cyrillic; those characters come from the platform font.

### Clock
- **Standard stays in `TopArea`;** the other four are `ClockBody` classes in `ui/clock/`, created only when chosen.
- **Too little room:** One line lowers a common text size to 10 sp, then drops items from the end. Big shrinks its date to fit. Glance drops its tiles together with the high/low line when a set height is too small for them.
- **Extras in Standard** sit on a line under the date, so the weather keeps its place.
- **Battery:** a tap does nothing. Charging is shown only with power connected.
- **High/low:** appears after the next allowed weather refresh once Glance is chosen (no extra request); MET Norway, the fallback source, gives none, and then the line is left out.
- **Screen readers:** one stop per Glance tile.
- **Glance** is the layout task 008 calls "Dashboard" (answer 010). A stored `dashboard` is read as Glance and written back as `glance`. Its tiles share one height.
- **Big:** the time grows until it fills the width (with AM/PM, up to 200 sp times the size step), whatever the number of digits.
- **One text size on a line:** extras beside each other (Analog, Standard, Big, Glance, One line) shrink together, never one alone. One line keeps its side padding at every size step, so its text never gets smaller at a larger step.
- **Order of time and AM/PM:** "7:00 PM" in every layout in right-to-left too, as in the alarm beside it; the text's own first strong letter decides.

### Steps, screen time, manifest
- **Steps:** the step counter sensor with ACTIVITY_RECOGNITION. One stored value, the day's starting reading (`steps_base`). Limits: steps before the first reading of a day are missed, unless the phone was started that day; a restart loses that day's earlier steps.
- **Screen time:** usage events of today, screen on and unlocked, Android 9 and newer; nothing stored.
- **New manifest entries:** `ACTIVITY_RECOGNITION` and the step counter feature (not required) from `src/steps`; `PACKAGE_USAGE_STATS` from `src/screentime`. `-PnoSteps` and `-PnoScreenTime` leave them out. The notifier test helper gets `USE_EXACT_ALARM` for the alarm fixture.
- **Frosted glass while scrolling:** each row is painted once into a layer while the favorites scroll, so scrolling is as smooth as in Default on the emulator (39.2 % against 39.7 % slow frames, four paired runs).
- **Big's digits and the analog face are painted into a bitmap** once a minute (software layer): their shadows need extra GPU programs, which made Home's first full frame 0.6 s longer on the emulator.
- **A top area set to 40 dp** still shows the chosen layout, so Analog becomes too small to read there; the automatic height is right for every layout.

## Task 010: icon packs

### Reading a pack
- **Index:** a pack's appfilter is read once per pack version into `files/iconpacks/<package>.idx`, and the rows of the installed apps into a small `.sel` file beside it, so later starts do not scan the index. Files of packs that are gone are deleted. Malformed rows and rows that name a missing drawable count as "not covered". Calendar rows win over item rows.
- **Pack state at process start:** only "installed and enabled" is asked, because Home's first frame waits for the answer.
- **Single color or not:** up to 24 of the pack's drawables are drawn at 24 px with day and with night resources. More than 3 % of pixels off the main color by more than 48 (of 255) makes an icon many-colored, as an adaptive one is. The pack is judged icon by icon: up to one in eight of the drawables looked at may be many-colored in a single-color pack, so one odd icon doesn't take the Icon color row away (QA r28 p4). A pack judged by the older rule is judged again once after the update.
- **Light or dark:** mean luminance of the same samples, light from 0.5; "follows the theme" when day and night samples differ in this. What happens to the wrong lines is under task 015.

### Drawing
- **Style key:** every cached or saved icon carries a key of pack, pack version, theme dark value, the plate it is drawn on with its line color, the family variant used instead, treatment of uncovered apps, system palette and day. A change of any of them makes a new key, so an old icon cannot be served. With System icons and no sticky note the key is empty and file names are as before. Icons chosen for single apps add their own part (013).
- **Saved pictures:** written beside their place and moved there when complete; a cut-off file counts as missing and is made again. An icon drawn while the pack is changing is not saved.
- **Going back to the earlier style** cancels the one still being drawn, so its icons cannot arrive later.
- **First key at start:** no icon is drawn or saved before the style is known (waits up to 3 s, off the main thread).
- **Shapes:** without a plate, adaptive pack icons get the device's icon mask and line icons are drawn as they are, with the theme's shadow. With one, see task 015.
- **Monochrome for uncovered apps:** the app's monochrome layer in the plate's line color, on the plate. With the plate None: a 22 % wash of that color fills the icon shape for adaptive packs, no wash for line packs. An app without such a layer (and every app below Android 13) keeps its own icon, as B3 asks.
- **Paused work apps:** the remembered work icon is always the system's; pack icons are drawn anew.
- **Not styled:** notification icons, contact photos, app shortcuts, device-settings rows, the dot button's gesture previews.

### Choice and messages
- **Returning to a pack:** an uninstalled or disabled pack stays the saved choice and its icons return with it. "System icons" is marked meanwhile; tapping it lets the pack go for good.
- **Loss of the pack:** at once if settings are open, else at the next opening.
- **Marked variant:** exactly one. On a dark theme Arcticons, on a light one Arcticons Black; Day & Night suits both but is not marked.
- **Cards on the Icons screen** have the theme's edge (a line in Paper, none in Default). A download, or the missing install permission, is scrolled into view when its state changes.
- **Size steps:** the Icons screen, like every settings screen, does not scale with the launcher's size step; it follows the system font size.

### Installer (default build)
- **Transfer:** one thread owns a job from the request to the install session. Progress is shown at most once a second. A part file is continued with a range request; size, `Content-Length` and `Content-Range` are checked; a wrong size is a safety failure, not a dropped connection.
- **Checks before install:** size, SHA-256 from the release listing, package name, pinned signing certificate. Any failure deletes the file. A release file without a digest is not offered.
- **Storage margin:** three times the file size plus 50 MB must be free.
- **Updatable:** a variant signed with the pinned certificate, whoever installed it. Any other signature reads "Updated by the store it came from".
- **Versions (answer 011 §7):** release and installed version are compared part by part as numbers, a missing part is 0; an update is offered only for a greater one. With anything but numbers and dots in either, no offer and no error.
- **Whose listing:** a listing speaks only for its own variants. A test pack in a debug build that reads the real release gets no update from it, nor Arcticons from the stand-in's.
- **On the cards:** a variant that is not installed shows the version it would get; after a failed safety check or install the card says so until the next try (not kept across a restart of the screen).
- **Weekly check:** 2.5 s after Home comes to the front, on an unmetered connection, only with an updatable variant installed.
- **Undo** after an install returns to what was shown before it (System icons if the previous pack was unavailable).
- **Stand-in:** debug builds only, and only 127.0.0.1, localhost or 10.0.2.2.
- **Manifest:** `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION` (update without a second confirmation) and `ACCESS_NETWORK_STATE` (metered or not) are only in the `*-installer` overlays under `app/src/overlay/`. The main manifest gets the queries for the two icon-pack actions and for f-droid.org, and `IconsActivity`.
- **APK size:** the release grows by 129 KB (4.3 %): 84 KB code, 45 KB resource table. No library was added.
- **Saved icon pictures** are written beside their place and moved there when complete; one that is cut off is made again.
- **Memory:** settled memory is about 1 MB (1 %) higher than before the round with Default and System icons. Accepted: code and strings of the two tasks; no theme, font or pack is loaded.

## Task 012: wallpapers, accent grid, settings in place, agenda, small layout changes

### A. Matching wallpapers
- **Drawn, not stored:** the twelve pictures are code (`Wallpapers`, `WallpaperRenderer`): layers in floating point with ordered noise before rounding, so the slow gradients show no bands. A render takes 0.1 to 1.0 s on a worker; nothing runs before the screen is opened.
- **Setting one:** see Task 025 G, H. The "Wallpaper set" message survives the page's rebuild that the platform starts when its colors change.
- **Previews** draw a small Home with Home's own veil on top, so they show what Home will look like. Those of Wallpaper tint take the colors each wallpaper would give the theme.
- **Size:** the picture is made at the display's full size and set with the full crop. The emulator's system (Android 14) shows every wallpaper enlarged 1.1 times at rest; answer 014 accepts that, so nothing is drawn smaller to make up for it.

### B, C, D. Settings
- **Sections in the page (C):** `ExpandBox` animates the height over 200 ms; the page scrolls with it so the section stays in view, and one taller than the screen starts at its row. One open at a time; Back closes it, then the category or search, then settings. Explanations and questions (notification access, screen time, downloads, resets) are sections too, on the Icons screen inside the variant's card. No dialog is left in settings.
- **Recent apps (D):** the state saved is category, search text, open section and scroll position, on the Icons screen too; an answer the user had not yet given (an open question) is open again. Opening settings from the launcher goes to the requested place in the same task; screens opened above the settings page are closed then.
- **Swatches that look alike are offered once (answer 020 §1):** in each group, by the plain distance in CIE L*a*b* (CIE76, white point D65), at least 6 apart, the chosen color kept first. The set is decided for a theme, its
  variant and the colors shown, kept while the settings are open (also when the system recreates them), and made anew when they are opened again. Paper, Wallpaper tint and Default leave none out. The limit stays at 6: Terracotta and Rust in Frosted glass dark are close, but told apart.
- **Accent grid (B):** eight swatches in a row at the default step, 40 dp in 48 dp targets; the check mark and ring of the chosen one share a gray with 3:1 against both the swatch and the page. Swatches of middle lightness leave no such gray: ring and check mark then have two tones each, one with 3:1 against the swatch and one with 3:1 against the page (QA r24 p1). The keyboard's focus mark is a square outline with 4.5:1 on the page. With Paper and Wallpaper tint the note is the section's first line.

### E. Arcticons in the app list
- Hidden by package name (`Families`), whoever signed them; debug builds hide the test packs. In search they follow all visible apps, with "Hidden from the app list" under the name. Their options sheet does not offer adding to the favorites; one that already is a favorite stays there.
- App info and Uninstall: an arrow beside each installed variant in the pack list, and two buttons on its card in Get Arcticons.

### F. Agenda sheet
- Opens at three fifths of the screen, or at its content's height when that is less. Dragged up, or by a tap or Enter on the handle, it grows to just below the status bar, or to its content.
- One 48 dp line per event: start time and title. The full span and the place are spoken and shown in the calendar app. Day headings are 48 dp buttons, their text set low so that a day reads as one group; they open the calendar at noon of that day, so that a zone or clock change cannot move it to the day before.
- Keyboard focus stays in the sheet while it is open (Tab used to reach Home behind it).

### G. Dot button
- Key `dot_position`; without it the old `dot_with_strip` decides (on: follows the strip, off: right). Right and left are the screen's edges, not mirrored.

### H. Layout
- **Status bar:** hidden while Home is at rest and its favorites are at their top (`HomeActivity.updateStatusBar`, checked before each draw). Insets are read "ignoring visibility", so nothing moves. While the bar is hidden, a touch that starts in its strip is left to the system: the first swipe from the top edge brings the bar back, the second opens the shade. (Without this, Home took the swipe and opened search.) The hide is asked again when the window gets the focus: once, a start in a test series showed the bar at rest; not seen in 75 later starts (35, and 40 in round 32, half of them with every processor busy). The dot button's menu and picker, the panel, sheets, the list, search and the icon chooser show the bar.
- **Below the clock:** 8 dp more between any clock layout and the first favorite, at automatic and set heights.

## Task 013: icons for single apps, the reaching strip

### A. Chosen icons
- **The chooser is a layer in Home's window,** not an activity: leaving it shows the list, search or Home exactly as it was. Home closes it.
- **Kept** in `files/chosen-icons.tsv` by entry (component and profile): pack and drawable, "own icon", or a calendar row's prefix. Choosing a suggestion that is a pack's calendar icon goes on following the date; choosing a day's picture in the grid keeps that day.
- **Keys:** a chosen icon adds pack, pack version, drawable, theme dark value, tint and palette to the entry's cache key; "own icon" is the system's file. All choices together add a hash to the key of the favorites kept for the first frame. A choice therefore goes through the same redraw as a change of pack (010 E3).
- **Gone and back:** pack not installed or disabled, or drawable missing: drawn as if nothing were chosen, the choice stays, and the chooser's "Use the launcher's icon setting" is not offered while nothing is in effect. Choices go with the app by the rules for favorites, but without their time limit for apps that are only out of reach. An update that renames the app's only activity takes the choice along.
- **Catalog:** headings and rows show as soon as the pack's list is read; names that turn out to have no picture leave afterward. Resource names are listed once by id (`PackCatalog.resolve`), because looking up 16,000 names one by one takes the platform far longer. The catalog is read each time a pack is opened and let go with the screen. Without a catalog the drawables of the appfilter's item rows are listed; calendar prefixes are not drawables and are left out. A long press shows an icon's name.
- **On loan (answer 021):** while an entry with a chosen icon isn't listed and one entry of the app is left, that one shows the icon if it has none of its own. The loan ends when the entry returns, however long it was away (025 M2; 0.9.0 forgot it after 14 days, and such an icon can't be told from a choice, so it stays); the count on the Icons screen leaves it out.
- **Names** are the drawable's, without a leading `ic_`, with spaces and a capital first letter.
- **Icons screen:** the count and the reset are one row; settings search finds it as "Reset chosen icons".

### Icons by category
- Ten line icons drawn for this project (48 grid, stroke 2), in the theme's icon color with the line packs' shadow; on the device's icon shape with the 22 % wash when the pack is adaptive, as for the monochrome value. The category comes with the app's other data and is kept for paused work apps.

### C. The strip's reach
- **Values:** see "Task 026"; P grows by 1.15 times the finger's distance d up to the limit.
- **Indicator:** apart from the letters, beside the selected one toward the screen's center on either edge; out of the finger's way as in "Task 020".
- **Animations off:** no lean, no growing or relaxing; the bulge still follows the finger's distance.
- **Frosted glass:** the plate becomes a curved ribbon under the letters, without its outline.
- **The selected letter (answer 015)** is 2 times its rest size. With the finger on the strip the space between two letters near it is the mean of their heights plus 1.5 dp wherever that is more than a slot, added up from the finger outward, and fades out over the next 4 slots or more. It depends only on a letter's rest place and the finger.
- **Very short screens:** at P0 the letters may leave the band by 14 dp at each end. Where 2 times would need more (all 29 entries on slots under about 9.5 dp, a screen about 650 dp high or less), the size is the largest that fits, in steps of 0.05.
- `StripGeometry` (at rest) and `StripBulge` (in use) are tested without a screen.

## Task 014: light and dark, the legibility rule, wallpaper accents

### Variants
- **Where they are:** each theme's second variant is a function beside its first in `ThemesNew.kt`; `Variants` says which one shows, from the settings, the system's dark mode and the time alone, so the first frame, previews, the tile and the tests agree. Daylight and Night share one stored value (`daylight_night`).
- **Today's variants don't change:** `TodayLookTest` compares every value with a table written by the build before. In Wallpaper tint the rule moves a few texts: for the red test wallpaper the strip letters `#d3b1b1` to `#d8b5b5`, the accent on Home (dot ring, preview time) `#85b3f5` to `#97bfff`; for blue the strip letters `#b1bbd3` to `#b5bfd7`; for white and black the accent on Home `#f2af5f` to `#fcb867`. The dot button's disc is mixed from that accent and follows it. Its veil is as before.
- **Veils of the light variants** (alpha over a black / a white wallpaper): Default and Wallpaper tint 80 / 50 %, Frosted glass 74 / 25 %. Their strength follows the wallpaper, so D3's third reason applies to them.
- **Default light:** strip letters `#505358`; the accent is Default's own, moved by the rule.
- **Daylight's own strip letters** are 3.3 to 4.5:1 on Home. They are a fixed color of 008 and stay (014 E2).
- **The device's last place** (rounded, as the weather feature read it) is mirrored to the settings for sunrise and sunset, and forgotten when weather is turned off.
- **Day and night while on screen:** one timer to the next change, at most a quarter of an hour ahead because it doesn't count sleep, and the system's time broadcasts. Both exist only while a screen of the launcher is in front. A change waits for the finger to lift.
- **A change of look** is one 250 ms cross-fade from a picture of the window; on a see-through window the two are added, so it doesn't darken in between.

### The rule
- **Tone and hue** are the library's (HCT). Steps of 0.1 tone in both directions; the nearest that passes wins. Near black and white eight bits per channel can turn the hue; tones where it turns by more than 4.5 degrees are passed over.
- **Grounds:** see-through surfaces are laid straight over a white and a black wallpaper, which is stricter than over the veil; texts on Home over the veil at the strength used for that wallpaper.
- **No tone passes on both:** this happened in no theme for texts and marks; only the plate of 015 below needed a layer.
- **Results are remembered** (up to 400, stored with the settings), so a start neither searches nor loads the library. With Default's dark variant it is never loaded.
- **Colored lines without a plate (answer 016):** the grounds are the theme's screen, sheet and raised surface, opaque, and in Skeuomorphic the ends of its leather's gradient (`Plates.lineGrounds`). In every theme and variant a tone passes against all of them, so there is no exception to record. The dot button's symbols keep the look they had. After the update these icons are drawn once more.
- **Pack icons:** a foreground in one color is moved against the darkest and lightest of its own background; one in several colors is drawn as it is and noted in the list.

### Accents from the wallpaper
- **Candidates:** the colors the platform reports, chroma at least 12 and hue at least 20 degrees from an earlier one. The palette's chroma is raised to 40 so that a pale wallpaper still gives an accent. Tone 40 on light, 80 on dark variants, then the rule.
- **Their mark** is a small landscape on the swatch.
- **After a start** the wallpaper is read at once on a spare thread, and the new look is worked out there. It is put on right after Home's first frame, which has the kept color, or after 0.7 s if no Home comes (014 T18). With Default's dark variant nothing is read.
- **Wallpaper tint's own colors over the busy wallpaper** are moved by the rule: strip letters `#d3b1b8` to `#d7b5bc`, the accent on Home and in lists `#5fbaf2` to `#6ec7ff`.

### Settings, flip and tile
- **The two hours** are set with Hour and Minute buttons in place, five minutes a step; a step that would make the two times equal is refused with the reason. With Sunrise and sunset the section shows today's two times.
- **The tile** is only mentioned in a line of text; Android 13's request to add it isn't used. It writes its change to disk at once, as the system may end the process after the tap.
- **A second flip** takes the "go back" message away.
- **Wallpapers:** in the stored lists the light ones come first; the screen puts the group of the variant shown first. Each preview is drawn in the variant its wallpaper is for.

## Task 015: icon plates

- **Where they are drawn:** Disc, Outline and Frosted are part of the saved icon picture. A sticky note is drawn under the icon when the row is drawn, because its tilt and color belong to the row and not to the app; note and icon are turned as one, and the work badge is drawn upright on top. The few note pictures in use (color, shape, size) are kept.
- **A layer under a plate (C2):** only one is needed. Default's dark variant with Frosted has black at 12 of 255 (4.7 %) under the gradient; with it the white lines are at 3:1 over a white wallpaper. `PlatesTest` finds every value again for each theme, variant and eight wallpaper hues, and fails if it isn't the lowest. No light plate had to become more opaque.
- **Grounds** of see-through plates are all places icons are shown: Home's veil (or cover), the list's and the panels' scrims, sheets and the picker.
- **Line art** takes 60 % of the plate, 56 % in a hexagon. A pack's own reach is measured once per version from 16 of its icons; the middle value sets one scale for the pack. Category icons are drawn for 84 % of their box.
- **An app's monochrome layer** fills the plate as it fills an app icon's window; it isn't scaled further.
- **A pack's line color** is measured icon by icon. A difference of more than 24 (of 255) between its channels makes it a color with a hue: it only moves in tone. White, black and gray lines that are the wrong ones come from the family's other variant or take the plate's line color; right ones that fall short of 3:1 take it too.
- **With the plate None** white, black and gray lines (for colored ones see answer 016 above) are checked only where the theme covers the wallpaper; elsewhere the theme's shadow does its part (C2), and tinted lines get it.
- **Outline** counts as no plate for the choice of lines and for the shadow.
- **Place of a row:** in search and in the action picker only app rows are counted, so tilts and patterned colors go round without gaps. The settings entry has its place like any row.
- **A note's shadow** reaches over the edge of its row; lists don't cut their rows off while notes are in use.
- **"Paper" notes in other themes** use the theme's surface, made opaque, also for the fold of the colored notes.
- **Category icons are the default** for apps a pack leaves out (answer 013). Once, at the update, a stored "own icon" or no choice becomes the category icon; mono and gray stay, and so does every choice made later.
- **"Mixed notes"** (Patterned or Random) stands under the note colors; Shuffle shows with Random only.
- **Test packs:** the sibling lacks an icon only when it has no drawable of that name; its appfilter doesn't matter (C1).

## Task 016: five new themes

### Shared
- **Identifiers:** Frosted glass keeps the stored id `glass`, so every stored choice stays with it; the new Glass is `clear_glass`.
- **Structure:** a theme's materials are values (`Materials.kt`, `ThemesFive.kt`); `CoolPainters.kt` draws Glass and Aero, `WarmPainters.kt` the other three. Nothing of it is loaded while another theme is shown. Default's drawing paths are unchanged.
- **Veils** (alpha over the darkest / the lightest wallpaper), found by the test over every gray, no stronger than needed. Dark variants: Glass 25 / 66 %, Aero 25 / 71 %, Skeuomorphic 25 / 67 %, Hive 30 / 73 %, Cat café 45 / 79 %. Light variants: Glass 72 / 25 %, Aero 78 / 25 %, Skeuomorphic 71 / 25 %, Hive 78 / 28 %, Cat café 82 / 28 %.
- **Sheets** of Glass and Aero are 94 % opaque: room for the 4.5:1 of the secondary text over any wallpaper.
- **Aero's tint** is raised to 80 % on the rows and 90 % on the strip. The task estimates about 87 % for the strip; the first letters need 90 % for 4.5:1 over white.
- **Cat café, light:** text in the accent is `#8f432d` everywhere, also on sheets, so one accent serves all text; marks and controls are `#a8553d`.
- **Saturation 140 % behind Aero's sheets is left out.** Android's blur behind a window has no saturation; the blur of 10 is there where the device can.
- **Frosted icon plate borrowed by Skeuomorphic, dark:** one step of black (of 255) under it, as 015 C2 allows.

### Glass and Aero
- **Gradients of more than two colors on round shapes are never drawn straight to the screen.** They crash the Android emulator's software renderer (the whole emulator, exit 139; found by switching parts off one by one). Glass's fill is a flat opacity with a two-color gradient at either end, which adds up to the same picture; Aero's orb and the flip cards are drawn once into a picture, and the dot button's halo into a small one for each frame (QA r26 part 4: the halo's five-color gradient ended the emulator after 1 to 4 long presses). Real devices were not affected as far as known, but testers use emulators.
- **Sheets and cards** are drawn 1 unit inside their bounds, so that fringes and outer line have room.
- **Gloss on sheets** covers the top 48 units, on lower cards the top half.
- **The strip's bent panel** has flat ends and the panel's corners. In Aero its shadow is five steps instead of a blur, and its inner highlight lies along the top only: both are rebuilt every frame while the finger moves.
- **Aero's row shadow** reaches below the last favorite while the list doesn't scroll; a scrolling list cuts it at its ends. Paper's notes stay as they were (016 T3).
- **Diamond button:** 48 dp a side. Its touch target is the 56 dp square every theme's button has; the outermost 4 dp of the four tips lie outside it.
- **Beam's pane** has sharp corners, and its fringes turn with it.
- **Orb icon pictures** take about 1.9 times the area of the plain ones, for the shadow around them.

### Skeuomorphic
- **Leather panel:** from 12 units before the icons' plates (2 dp wider than the icons) to the rows' end, at least 8 from the screen's edge. Its lower padding shrinks (2 at the least) to stay clear of the dot button, the upper one below a media or notification card. Grooves end 4 units inside the padding. Pressed and focused marks have rounded corners inside the stitches.
- **Stitches:** dashes and gaps 6 to 4, fitted so that the seam is even all around. On a bottom sheet the seam runs off the screen's lower edge. Surfaces under 96 dp have none.
- **No favorites:** the hint stands on a card in this theme; in the others it stays plain text over the veil.
- **Flip clock:** the cards fill the width, so three are larger than four, up to 2.2 dp a unit. AM or PM stands small beside the last card. The clock is one spoken text.

### Hive and Cat café
- **Ears of the eared tile** on a chosen shape: the shape is 80 % of the plate, its middle at 59 % of the height; the ears are those of C1, joined to it as one outline.
- **Analog in Cat café:** the date's number on the dial is Quicksand; the hour numbers count as the clock's digits.
- **Fonts:** Quicksand and Nunito are read when Cat café or its preview is shown and let go when it leaves the screen. Debug builds log both under `WeirFonts`.

### Plates
- **Room for shadows and fringes:** what reaches beyond a plate's square (the lens ring's fringes, the orb's and the tile's shadow) is part of the icon's picture, which then is a little larger than the icon; the icon and the row keep their places.

## Task 017: parallax and springy list ends

### Springy ends
- **A pull starts** at the platform's touch slop; the distance counts from where the finger went down. Favorites never stretch at the top, and at the bottom only while a swipe up there has no use of its own (B1).
- **A tap while a list springs back** opens the row drawn under the finger. Only within about 30 ms of a fast flick's end does the platform still take a touch as stopping the fling.
- **Pulling down at the top of search results closes search,** with springy ends on or off. 04 §9 asked for this and it had not been built.
- **A finger held on a pulled list** (QA r27 p2, answer 018 §2): with springy ends off the platform's edge effect asks for a frame for as long as the finger holds a pull, about 1,000 in 30 s. `RestingEdge` lets it ask only when the pull has changed: 0 frames. The settings screens' ScrollViews keep the platform's effect.
- **ScrollViews** move their one child, lists are drawn shifted; layout never changes. With the setting off the platform's own edge effect is put back.
- **A pull that catches a list on its way back:** the stretch takes the whole movement, so the list would see a still finger, and a tap when it leaves. Once the finger has moved past the touch slop the list is shown it a slop farther out, where there is nothing to scroll, and takes it as a drag.

### Layers
- **The art layer** draws each run of wallpaper layers that moves together as one cropped picture: soft layers at a quarter or an eighth of the size, layers in one color as coverage only. That keeps a frame to moving pictures and memory at 26 MB or less more. At rest it is within 3 of 255 levels of the renderer's own picture.
- **It appears 500 ms after Home's first frame,** and the sensor isn't asked before that either, for cold start.
- **It is checked again** after a change of configuration and once a set wallpaper's id is stored: the platform's "wallpaper changed" can come before the id.
- **Default with another theme's matching wallpaper:** its art moves; the amounts come from the wallpaper's theme.
- **Glass's pane:** at rest the renderer's own fringes, moved they are drawn as shapes, because the edges differ by up to 31 of 255.
- **Plates** are drawn apart from the icons only while a parallax switch is on, and only under icons that have one (line icons, category icons): a picture made for a separate plate is one row of pixels taller, which marks it also in the saved files (QA r27 p1). Their shift is kept within 2 units, and Cat café's eared plate doesn't move: icon lines fell to 1.0 to 2.5:1 where a plate's edge came near them (T24).
- **Strip panel and row panels** move only as far as they still enclose the letters, text and icons, and the icons' plates, with 2 units to spare. In Glass and Aero the rows' panels fit their icons closely, so with full-color icons, and at the largest sizes, they move little or not at all. Linen moves by whole pixels, never by a multiple of its thread spacing.
- **A veil behind Glass's pane (T24):** with the pane drawn by the launcher its outline runs through the date. In dark variants with a veil, black at 35 % lies behind the top area then; it fades with the art layer. Nothing is added while the switches are off.
- **Tilt** is smoothed critically damped, 18 a second while following and 12 on the way back.
- **Frame-time limits missed (T19, T20):** any full-screen layer costs more than the limits allow with the emulator's software graphics; an opaque base alone added about 16 ms. Drawing without filtering gained 8 of 40 ms and looks worse. Nothing was simplified further; a real phone has to decide (T20a). Both switches are off by default.

## Task 018: strip companions

- **At the strip:** 8 dp from the letters or the indicator, pushed aside at 6 dp, and at least 24 dp from the finger after 200 ms. At rest 7 dp above the favorites marker, or 2 dp above the strip's panel where the theme has one (about 11 dp from the marker: B3's 4 to 8 dp would put it on the panel's edge, QA r27 p3 V2; half a dp where an agenda leaves little room; answer 018 §1; the last 8 dp of the empty margin below the clock or agenda count as room), 32 dp high (24 at the least).
- **The Pencil** rests 8 dp below the last letter, beside it, or above the marker where neither fits. With a panel it keeps 2 dp below its end and 1.5 dp clear of its side (answer 018 §1); where that would put it more than 12 dp from the letter, as in Glass, Frosted glass and Aero, the place beside doesn't fit. It goes to the bottom only with movement on; with the dot button on the other edge or off there is no room below on a 1080 x 2400 screen. It can be picked up from 12 dp of height outside the strip's touch area, not 16: with the gesture bar only 24 dp lie between the letters and the bottom.
- **Picking up and letting go:** snaps to a finger within 72 dp and leaves at 88; its lower edge is 28 dp above the finger; dragged it is 34 dp aside and 38 up. A companion lying over a row is not picked up there: the row gets the touch.
- **The way round the finger (T5):** where the companion changes from above the finger to below it, it goes aside, past the finger and back within 0.36 s, at least 24 dp clear of it. It changes back only 6 dp later, so a finger at the limit doesn't make it flicker. When it is picked up it eases to the finger with at most 24 dp a frame. The Cat takes its own steps round. B2's push, sideways and in the same frame, stays.
- **A drag that began in the system's back area** and is taken by the system puts it back where it was. No area is excluded from the system's gestures.
- **Top edge:** the status bar's height counts even while Home hides it. A touch there is the system's, so a companion there could not be picked up again.
- **Movement:** follows with a time constant of 75 ms. The Pencil falls to 44 dp above the bottom, or higher for the navigation bar; the Bubble rises to 70 dp below the top.
- **The Cat** walks 14 dp every 130 ms, arrives at 44 dp and starts again at 56; it is startled for 400 ms after a rest of 1 s and sleeps after 15 to 25 s.
- **Colors** keep 3:1 on every theme's grounds; one that falls short moves in tone (on Default dark the Bee and the Paw print). No edge had to be added.
- **Not drawn** in search, while reordering or under sheets. It is built 180 ms after Home is revealed, and nothing is built while the setting is off.
- **With the parallax** it stays where it is, like the letters: neither tilt, scrolling nor a pull moves it.
- **At the first and the last item** there is no outline to move along; without room beside the letter the companion stays above or below the bulge's peak, not at the strip's edge (QA r27 p3).
- **The Needle** shows its own short thread only at rest; while the dashed thread is behind it there is one thread (QA r27 p3 V1).
- **No idle acts** while the strip, and with it the companion, is hidden on Home.
- **The Pencil's scribble** is a smooth curve through the tip's places, in pieces of about 4 dp whose waver and weight depend on the distance drawn, not on the frame rate (T11). It is drawn in 15 groups with flat ends; one call for each piece cost 8 ms a frame.

## Task 024 D: weather
- **Setting:** `weather_tap` (auto, app, card; default auto, so an update gets it) and `weather_tap_app` (`serial;component;name`; the name is for the row while the app can't be found). The choice is kept when the app goes away.
- **Automatic** (`WeatherTap`, unit-tested): the activities that answer `CATEGORY_APP_WEATHER` (manifest `<queries>`). One package: that one. Several packages: only what the platform resolves to, if it is one of them, so the system's chooser never counts. Asked at each tap. Older Android versions are asked the same way; only an Android 14 image was available, so what they answer isn't recorded.
- **Picked app:** `LauncherApps` in its profile, like a favorite; an answering activity that isn't in the app list is started directly (this profile only). Not openable: the card. In the list, an answering app is stored with its answering activity, any other with its app-list activity. Work profile apps are under "All apps" only: the platform answers the category for this profile.
- **Launch:** scales up from the weather, counts no usage, asks nothing from the network.
- **What takes the touches (025 M1):** a view of its own over the weather (`ui/TouchRoom.kt`, `TouchRoomTest`), at least 48 by 48 dp where the neighbors leave room, laid out right before each draw, so nothing drawn moves. It grows first into empty space, then into the empty edges of the clock's own texts; never over a favorite's row, an agenda line, the strip or the dot button. Where less is left it stays smaller (cases in STATUS).
- **Long press** on the weather opens the card in every clock layout (in Glance also on the high and low), named "Show the weather card" for screen readers.
- **Card** (`WeatherCard`): a bottom card in the options sheet's window (`SheetWindow`, shared, so surface, edge, corners, dim, blur, swipe down and the 3-button bar are the same). Top to bottom: place, time of the update, symbol and temperature, condition, high and low if stored, a failed refresh, credit link, "Open weather app" (with its name) or "Choose a weather app", "Weather settings". Too tall (large text): it scrolls, and a swipe down closes it only from the top. Old data: gray, half-strong symbol and the temperature in the secondary color and light face, not faded text (contrast).
- **"Open weather app"** opens what the setting names; with the tap set to the card, the picked app if there is one, else the automatic answer.
- **A refresh without daily values** (every layout but Glance) stores no high and low, so the card drops them then: it asks the service for nothing new.

## Task 024 B: gestures on Home
- **Swipe down (B1):** the default is the notification shade. 0.8.0 and earlier wrote `swipe_down` with every change of any setting, so a stored "search" doesn't tell a choice from the old default: that key isn't read any
  more. `swipe_down_v2` holds the choice from now on. The shade is the first option in the list.
- **Zone (025 M3):** the outer 24 dp of the screen on the strip's side, compared with where the finger went down; it was the outer quarter in 0.9.0. The strip's touch area, the dot button and a companion with Follow on are asked first, as for every swipe.
  On Home the strip's area starts at its first entry's upper edge. The half slot above it belongs to the strip only while the app list is shown; on Home a swipe down from there opens the quick settings (T7).
- **Way to the quick settings (answer 022, `ui/QuickWay.kt`):** `expandSettingsPanel` of the status-bar service, for the swipe and the dot button's action alike. If Home keeps the window focus for 1.5 s, the fallback opens: the accessibility
  service's action if it is on, else the shade. Before that Home lets three turns of its queue pass, so that a loss of the focus that has already arrived is taken in. A fallback that needs more than 500 ms for the focus says "busy", and nothing is counted.
  An error counts at once. What the user opens ends the wait: whatever covers Home is compared at every frame, and an activity that starts, a pause or the chosen shade end it directly. Something that was open at the request and is closed doesn't.
- **Until the fallback is there** (at most another 1.5 s) it is still the same request, so asking again brings nothing new. If Home has no focus at the request and gets none, nothing is concluded and no fallback opens.
- **The mark:** two counted failures in a row, not cleared by requests that aren't counted; kept with its time and `Build.FINGERPRINT` as `quick_settings_mark` in the preferences file `routes`, one memory for the process. Tried again at the first
  request after a start until one is counted or works, and once it is 24 hours old or dated in the future; never while the access is on. If the access is taken away, a retry that was due after the start is still due. The count of versions up to 16 (`quick_settings`) is removed a few seconds after Home's first start.
- **The access row (B2, answer 022 §3):** the switch's row says that the quick settings didn't open lately; a row of its own below it, "Help open the quick settings", offers the access with an explanation of its own. Both show only while a mark younger than 24 hours is stored and the access is missing. The old words of both still find them.
- **Accessibility service:** renamed "Lock the screen, open quick settings", because it is no longer the dot button's alone. Its Hebrew texts, and the Hebrew explanation, said that it only locks; they were removed and fall back to English.
- **Double tap (B3):** `ui/DoubleTap.kt` only watches the touches Home gets, so a single tap is never held back. The switches store the wish; they show as on, and count, while the access is there. "Not now" takes the wish back.
- **Empty space** is what is left when nothing below the finger can be tapped. Rows count over the whole width, a widget and the media controls over their whole area. In the agenda's column only the part from the agenda down counts, as for its tap.
- **"Home appears"** is the moment Home has the window focus and nothing lies over it; that includes the shade closing and the return from an app.
- **After unlocking:** what was there before the first tap (Home, or the list with its place and letter) is put back while the screen is off.
- **Top edge:** disabled where the window has no status-bar inset or shares the screen with another. No public call says whether taps there arrive; STATUS lists what was tried.
- **A tap within 150 ms after the list closed** started the app whose row was still fading out; the list takes no new touches once it is closing.

## Task 024 A: the favorites page
- **`favorites/`:** `FavoritesPick` holds what the page shows and remembers (unit-tested), `FavoritesActivity` draws it, a screen of its own in the settings' task. From the empty Home it opens a task of its own, so that Back returns there.
- **A row** is at least 56 high: section letter, icon 40, name, handle, check mark; the check marks stand in one column. Colors are the settings screens', the icons Home's, with their plates.
- **What keeps its place** is the tapped row: the list is laid out around it. Rows don't animate then; while a row is dragged the others move aside as on the reorder screen.
- **A slip** (an app unchecked and checked again) goes back behind the favorite it followed. Unchecked rows leave the favorites part when a drag ends, not when it begins, so that nothing moves under the finger.
- **While a row is dragged** apps that come or go show after the drop.
- **Unavailable favorites** stay behind the one they followed after every reorder, on the reorder screen too (`FavoritesLogic.reorder`); they went to the end before.
- **Suggestions** are made once per visit; ties go by the alphabet.
- **Check boxes** drawn from a theme's control colors have a tick in the page's background color (at least 3:1, a unit test); they were filled squares before.
- **Keyboard:** the arrow toward the row's end leads to the handle, up and down on it move the row. The screen reader has the same as actions of the row.
- **The hint on the empty Home** has a new text; its Hebrew text was about the app list and is gone, so Hebrew shows the English one.

## Task 024 C: the clock's look
- **One place:** `Theme.forClock(look)` copies the theme with other fonts; the clock and what belongs to it (date, weather, chips) are drawn from the copy, the agenda from the theme itself.
- **Weights** are those of 200, 300, 400, 500, 700 and 900 that look different in the theme's font, each once. A stored one that a font lacks shows as the nearest; the stored value stays. Before Android 9 the platform's
  named families stand in.
- **Default** draws the texts beside its clock light (300) from now on; every other theme keeps its own weights until the owner of the phone picks one.
- **The weekday,** where a theme makes it bolder, stays bolder: by 200 or more if the font has that, else its boldest.
- **Shadow under thin letters, four dark themes:** in Wallpaper tint, Aero, Skeuomorphic and Hive in dark the thinnest weight stayed under the target over a busy wallpaper (024 T14). Its shadow is drawn four times under the time and six times under the other texts there. The agenda's lines keep the theme's own weight (C1), so they keep their shadow too, although QA read some of them below the target.
- **Shadow under thin letters:** a clock text thinner than the theme's own casts a weaker shadow and lost up to 17% contrast over a busy wallpaper. Its shadow is drawn twice, below 300 three times. Contrast is then what it was (1% less at most).
- **Size** is 60 to 140% of the size drawn before, in steps of 10. Above 100% the width is the limit, measured with the small day period; the panel says when it was reached. The One line layout scales everything on its line.
  Analog's face takes at most 0.46 of the width. The first favorite stays where it is.
- **Alignment:** left and right are the screen's sides, also from right to left; "own" is what the layout did before and is mirrored as before. Glance has none, its tiles fill the width.
- **Centered Standard** has date and weather on one line below the time (short date, symbol 24, number 19 sp, 48 high for the finger), since a weather badge at the side would leave the time off center.
- **The panel's preview** is drawn by the clock itself in the current theme.

- **A line of the clock is fitted once more as it is drawn** (`FitTextView`, round 41): with its spans, in px, and below its least size if it must. With a
  large system font a smaller sp can be nearly as large (Android 14), and a line a little too wide broke: at 140% on a 320 dp screen 15:27 read 15:2.

## Task 024 E: widgets
- **Frame (`WidgetFrame`):** a cell is a square, a fifth of the screen's width, at most 90 dp; the same size in the block, whose area is narrower. Cells come from the widget's own target or from its minimum size by the platform's guide (70 n - 30 dp).
  Default sizes include the platform's padding, so the minimum fits inside it. A minimum height for resizing counts no more: it can be larger than the widget's own height.
- **Sizes told:** the view's, and only after it was laid out. From Android 12 through the list of sizes, which sets the older options too.
- **Beside a narrower widget** Home is empty space: it takes long presses, swipes and double taps.
- **Picker (`WidgetPicker`, `WidgetPreview`):** a section of its own in the settings; Back asks the section first (`PanelScope.back`). App names are those of the app list. Previews are built on two background threads that end by themselves, when
  their app is open. Their room is the widget's default frame, at most 200 dp high; a widget that offers nothing but its app's icon gets room for the icon.
- **A preview layout that reaches far out of its frame** doesn't count as working (the platform's own clock has two that rely on the app's code); the picture is next.
- **Preview pictures** are decoded at no more than twice the size shown.

## Task 024 F: small things

- **Pencil on the sheet's icon:** our own drawing (`PencilBadge`): a 16 dp disc in the theme's text color, the pencil in the sheet's solid color, a 1.5 dp ring of the latter around it, so it stands out of any icon (at least 3:1 in every theme, a unit
  test). Upper corner at the end side; the work badge is at the lower one. The button is the icon with at least 48 dp around it (4 dp beyond it on each side or more); the header's spaces are that much smaller, so nothing moved.
- **Messages** (`SwipeAway`): the direction, sideways or down, is settled at the touch slop. Gone past a third of the width or height, or flung at 4 times the platform's minimum fling speed the way it was moved (150 ms out); else back with the usual spring.
  Its time stops at the finger's DOWN and what was left goes on at UP. A moved finger takes the touch from the message's button. Screen readers get "dismiss" on the message, its text and its button. Home's swipes and the companion leave a
  touch that starts on a message alone. A swiped wallpaper message counts as seen.
- **Room under a message** (settings pages, Icons, Wallpapers): while it shows, the page gets bottom padding up to 8 dp above its top; it goes with the message.
- **The system toast** for a message over another app (the calendar opened on a wrong day) stays the platform's: it can't be swiped.
- **Recently installed apps:** stored as `recent_apps_at_end`, default on; read straight from the preferences, since the list's model is also built before the settings arrive.
- **Pure black's dot button:** Default's plate (`#EB262B33`, white symbol, no ring); light: `#E4E6EA` with Default light's `#1B1B1B`. The accent ring mark is gone from the themes; in the previews the mark takes the symbol's color.
- **Number of results:** the values are Few, Medium and Many; the stored values are unchanged, and "density" is a keyword of the row.

## Task 027: one size for the dot button's icons
- **The rule** is `IconShape`, a pure function over a picture's alpha: what is at least 40 % as opaque as the most opaque part counts; separate spots under 0.02 % of the box outside the rest's bounds are erased; under one eighth of the box a picture counts as missing. `IconSize` holds the lengths: button 25.5 dp (solid full-color 23), menu 20 (18), picker 28 (25) at the default size step, chooser 23.
- **Measured on a probe of 256 px** of the picture as it is shown today, once per picture, off the main thread; the picture is then drawn again from its source at its final size. The shape found is saved with it (`cacheDir/dot-shapes` for the picker's rows and the menu).
- **The launcher's own drawings** aren't measured on the phone: `OwnArt` holds their shapes, so the first frame needs no measuring. `OwnArtTest` fails when a drawing changes; `DEBUG_DOT --es op own_art` writes the new lines to the cache folder.
- **Faint parts** from 10 % up stay within 32 dp on the button (24 dp in the menu, 37.26 dp in the picker, the rows' icon place); a picture whose halo is larger is drawn smaller as a whole. What reaches farther is cut at the button's edge.
- **Next source** when a picture is missing: a chosen icon, then the pack's, then the app's own; in the previews as in 05 §8. The last one is the launcher's symbol for apps of no category.
- **Older pictures:** `cacheDir/dot-faces` of earlier versions is deleted unread. The saved name holds the screen's density, so a changed display size makes them anew.
- **Picker with plates** (015): app rows keep their size as in the list; built-in actions and shortcuts have the task's size either way.
- Tested with the samples flavor "shapes" and `tools/dot_icons.py`.

## Task 029: refreshing the weather
### The arrow
- **Files:** `weather/ArrowPlace.kt` (where it can stand; plain numbers, unit-tested), `weather/RefreshArrow.kt` (the view, which is also its touch target), `HomeActivity` (what is around it).
- **Size:** 70% of the height of the weather symbol's box, 8 to 14 dp, 4 dp from the weather as drawn. The box is the same for every weather, so the arrow stands still when rain turns into sun.
- **Color:** the theme's secondary text color, strengthened as far as 3:1 over the wallpaper asks for and never stronger than the temperature (`HomeKit.quietMark`, `ThemeContrastTest`). In Glance the contrast is measured on the tile.
- **Place:** the order is lower end, upper end, lower start, upper start (answer 025: the owner wants it at the bottom right); at each one beside the weather first, then above or below. It is worked out off the screen for each layout, alignment, size and placement of the favorites, with -23° and 5° and with the next alarm, battery and agenda lines all there; a place counts only if it has room every time. Rows of favorites count by their number, not by which apps they are. The twelve newest answers are kept in `files/arrow-corners.txt` (the file of the earlier order is deleted at the start), so the arrow is right in the first frame that has the weather. That frame is a picture drawn before the window exists, and the arrow is placed for it too. Where the place isn't stored yet, on the first start after an update, it is worked out before the first frame: 25 ms in the debug build, once.
- **Touch:** the weather keeps what 025 M1 gives it up to 48 by 48 dp; the arrow takes its 48 by 48 dp from the rest. The border between the two is sharp.
### Automatic updates
- **Rules in one place:** `WeatherSchedule`, unit-tested. Stops 0, 30, 60, 120, 240, 360, 720 and 1440 minutes, 240 by default, stored as `weather_every`; an unknown value reads as 240. After a failure the next attempt comes after 30 minutes or the interval, whichever is shorter.
- **Looks:** faded from the interval plus 30 minutes, at least 1 hour, with Off 4 hours; the dash from 24 hours, if overdue. For a dash the symbol is a thermometer of our own, and its animation is the plain swelling of an unknown weather.
- **The slider** stores when the finger lifts; the summary follows the finger before that. "Back to every 4 hours" is its reset.
- **A clock set back** more than 5 minutes behind the last attempt makes one attempt, with Off none. The launcher hears of the change at once while Home shows, otherwise when Home is back.

## Task 031: the search field's place, and the swipe that opens search
### The field at the top (`SearchPanel`)
- **Same views in both places:** only the layout differs, so a change of the setting keeps the text, the cursor and the focus. The order for keyboards and screen readers follows from the places on the screen.
- **Measures:** field 8 dp below the status bar or the cutout; first row 12 dp below the field (4 and 8). In windows under 600 dp high: 4, 2 and 2. The list ends where `KeyboardEdge` says, 8 dp of room below its last row.
- **Rows are cut at the edges of the list's room** in both places, also while an end stretches; before, they reached up to 8 dp past it.
- **Down, Up and Tab** go by the same code as from the bottom, turned over. Left and right reach a contact's buttons.
- **Messages** stand 12 dp above the keyboard or the navigation bar.
- **A keyboard of 420 dp on a screen 569 dp high** leaves 55 dp for the list, less than one row of 60 dp; the rows are cut there. 021 asks for whole rows with 300 dp.
### The swipe (`HomeSwipe` the touch, `HomePull` the numbers, `HomeMotion` what moves)
- **Values of C:** 16 dp, 300 dp per second forward or back, a quarter of the farthest way back, an eighth of the screen height.
- **The speed** is measured over the last 50 ms of the touch's own times. A lift within 20 ms at the last place counts as the end of the last movement, not as a pause.
- **The pull begins** at 16 dp from where the finger went down (twice the touch slop, the rule from before), and counts from that point also when it lies between two events.
- **What moves** is one container with everything on Home but the veil, the strip and the button. The veil reaches as far down as the content that is pulled down.
- **All touches pass through `HomeSwipe` first.** At the start of the pull the views under the finger get a cancel. Favorites that were being scrolled are kept waiting instead, and go on from the same place when the finger comes back.
- **A view that keeps a touch for itself** (a row swiped sideways) ends the watching for that touch, by the platform's own request not to be interrupted.
- **A widget that scrolls** at the place of the finger keeps up and down swipes from the first touch, at its ends too (`TopArea.widgetScrolls`). Before
  this round the swipe that opens search won there. Beside the list, or on a widget that doesn't scroll, the swipe opens search.
- **A second swipe right after a small one** counts while the favorites still settle from the first: a list that is stopped by a finger asks for the touch
  before it says that it is being scrolled (`RootLayout.listMoves`).
- **A finger on Home while it springs back** holds it where it is until the finger lifts or pulls on, as the lists' ends do. Otherwise the row would leave from under a tap.
- **The opening:** Home out in 100 ms and back on its spring meanwhile, search in within 100 ms of fading and 180 ms of moving over 24 dp. All of it goes by one clock and by the real time, so a slow first frame doesn't make it longer.
- **Search is prepared during the pull** (031 B): its sources are looked up and its first layout is made while it is invisible, one step a frame. It has no focus and asks for nothing; what isn't used is dropped when Home springs back, and the lookups are good for 5 seconds.
- **What was tried for E's limits and left out** (round 41, software-drawn emulator): Home as one hardware layer while it moves made late frames more (48%
  against 41% in the pull); fading Home and search part by part, without a picture of the whole screen, made the first opening of a process later (the
  painting step 164 to 177 ms against 95 to 109). The launcher's own work is about 1 ms a frame; painting a full screen takes the emulator 22 to 29 ms,
  so every frame there misses 16.7 ms and the shares tell only how the misses are counted. The first opening of a process has one frame of about 100 ms
  while the drawing programs are built; later ones 24 to 35 ms.
- **A keyboard that arrives after search was closed** (closed in the moment in which it opened) is sent away again.
- **The system's assist request** doesn't open search: the launcher has never offered itself for it. Typing, the dot button, the search key and Home pressed on Home do, as before.
- **Home pressed during a pull** may reach the launcher after the pull has ended: a HOME intent within 700 ms of it opens nothing.
- **The dot button fading out** takes no touches any more, also where it hides for the strip.

## QA round 36 (round 37)
- **Memory after a scrub:** what differed from one start to the next was not memory in use but pictures no longer used, native memory the runtime frees only when it collects: after a forced collection 0.8.0
  holds the same 57 MB after an install and after a restart, and without one up to 5 MB more. So the collection of 011 B1 is asked for 4 s after the strip was used, too.
- **The strip's letters over the bare wallpaper** (both sizes since task 026) have their shadow four times instead of three: they stand lower than the labels, where the veil is thinner. They are then at most 2% below the lower of two labels.
- **A weather symbol that begins a line in the block** is moved by its own empty margin, read from the drawing (`WeatherSymbols.margins`), so that what is drawn begins at the shared edge.
- **The hint about notifications** gets smaller rather than break inside a word (`WholeWords`).
- **Kept from the reports:** the media picture's size at 320 dp (69 against 68 dp: rounding of the size step); the room below Analog and Big with the weather (the symbol counts with its whole picture, see "The block"); Skeuomorphic's panel 6 dp
  lower with media (it belongs to the controls' own room, T6 of 019); a downward swipe that starts on the media controls doesn't scroll the favorites (the controls are not part of the list, and a swipe there is one on Home); short labels cut at
  320 dp with font 2.0 and the largest step (three choices for larger text at once); the small preview of the strip's sliders (true to scale); the web row cut on a screen of 640 dp under a
  keyboard of 420; a suggestions bar that a keyboard doesn't declare.

## QA round 30 parts 2 and 4, round 32 (round 35)
- **A title never breaks inside a word** (r32 O1): where the first line would cut a word, the title is one line with an ellipsis. `WordBreaks` asks the platform's rules, so a script without spaces still wraps.
- **Right-to-left, one strip edge** (r32 O2): the controls end 12 dp before the screen's edge, as a row's label does, where neither strip nor button keeps the end free.
- **Tab, first press** (r32 O3): out of touch mode the focus goes to the controls. **Kept:** started without touch mode, Android puts the focus on the first row with Home's first frame, before the controls are there,
  and Tab goes on from that row. Taking the focus away from it a moment later would surprise more than the order does.
- **The agenda's timer** (r30 p2 O2) is taken back when Home goes out of sight, also with the screen off, and set again on the return; what passed meanwhile is read then.
- **Kept:**
  - The Cat isn't drawn at rest where 24 dp don't fit between the agenda and the strip (r30 p2): 018 B3 says so.
  - Agenda, controls and previews arrive after Home's first frame following a kill (r30 p2): Home doesn't wait for other apps' data (011 A1); its favorites and their places are in the first frame.
  - The empty Home of F1 (0.6.2, seen once): 0 of 36 on 0.7.0, no cause known, so nothing to change.
  - A long artist ends with an ellipsis (r32 part B): the texts give way before the targets do.

## QA round 30 (round 33), kept
- **A long name beside a preview's time** is shortened on narrow screens ("Messa..." at 540 dpi): name and time share the line, both stay, and the icon and a screen reader give the whole name. The same rule as in 0.6.2.
- **The weather card without a temperature:** it stands on Home beside the card. **A small clock at a set height of 70 dp:** the height is the user's choice and the clock follows it.
- **The Pencil below the strip's last sign:** its resting place, 8 dp below the last letter ("Task 018"). **The Cat between two steps** slides while its legs move (018 B4). **The panels' small movement** is 017 A4's.
- **The contacts question over the first results:** see QA round 25. **A second update check on the first return to Home:** the check after an install and the weekly one both ask once; one small request, on an unmetered connection only.

## Task 019: larger media controls without a background
Numbers are dp at the default size step (1.15) and scale with the step, except the touch targets.
- **No background:** no card, blur, border or panel, in no theme. At rest nothing is drawn around a button either. Pressed or focused, the theme's mark lies over the whole area, 6 wider on both sides of
  the picture and the buttons; its ring is a light and a dark line, so one of them has 3:1 anywhere.
- **Colors:** title and symbols in the theme's text color over the wallpaper, the artist in its preview color. In themes with row panels the artist takes the color preview lines have without panels.
- **Shadow (T2):** symbols as a favorite's label: a halo of 10 and the label's shadow twice. The title has that shadow three times: its letters are smaller than a label's, so the same shadow
  adds up to less around them, and over the same pixels it could read a little lower (12.9 against 13.1, QA r31 p2 F2). Dark variants of themes with panels, whose veil is the lightest, have it four times, and nine rims for the artist instead of seven; light variants lay the artist's soft halo three times. The artist's letters are fainter, so in dark variants over the wallpaper seven passes
  of 2.5 in the label's shadow color lie close to them, on a soft halo; without them it stayed under 4.5:1 over the busy wallpaper in nine themes. A wide dense shadow (10 passes of 5) reached it too, but read as a dark label. In Paper the page's plain color lies 2 around the artist's letters, because the ink dots took it under 7:1.
- **Texts over the wallpaper draw themselves** (`HomeTextView`): a text view cuts its shadow at its own edges.
- **Measures (A2, A3, A4):** picture box 96 x 72; 12 to the text; symbols 30 and 23 (task 022); targets 56 and 48; gaps up to 16; height 116 and 8 to the first favorite, 124 in all. The part
  of the height the targets take doesn't scale. Title 14 sp, artist 13 sp. A second title line shows where it fits the height as measured, so letters of a script with higher lines may leave one.
- **Short width (A2):** the gaps shrink, then the box, then the controls start before the icons. "Not narrower than before this task" is a square picture 4 larger than the one of 0.6.2 at that step.
- **When the width runs out (QA r31 p1):** if the picture would be smaller than the one of 0.6.2 even after A2's three steps, the picture gives up its place beside the buttons, not its size: it stands beside the
  title and artist only, as high as their room (55 at the default step), and the buttons have the whole width below, with gaps again where there is room. A3's order, targets and height stay. What gives way is the texts' width: they
  keep at least 3.5 title lines' height (about six letters), and with a very large system font the picture goes back to 0.6.2's size for them. A wide picture is up to 4:3 of that height. The same where it makes
  a square picture more than 2 dp larger (020 T10): 020 leaves the controls a little more width, with which a small picture just fitted beside the buttons again (56 instead of 72 at 340 dp, largest step). A square cover, button on the right, at the smallest,
  default and largest step: 43 / 55 / 72 at 320 dp, 55 / 55 / 72 at 340, 56 / 72 / 72 at 360, 56 / 72 / 94 at 432, with the strip on one edge or both.
- **Right-to-left with the strip on the right** has narrower controls than left-to-right (O3 of QA r31 p2): the icons start 40 inside the rows there, and the other edge's touch area takes 44 at the far side. Step 3 would give the room back, but only a picture under 0.6.2's size plus 4 may ask for it. Kept.
- **Skeuomorphic's panel and the controls (T1):** next to the controls the panel's shadow starts lower, so that it fades out below their area instead of being cut along a line. Pulled past its end, the panel is cut off at that line. With the controls on, the panel's
  padding above is smaller (2 instead of 8), so its border lies lower than without them: with the setting off it is where the area would be, and a comparison of the two pictures shows that.
- **Artwork** is scaled by halves to the shown size on a thread of its own (`MediaArt`); only that size is kept. Until it is ready the text stands without it, for some milliseconds.
- **Track changes** cross-fade from a picture of the old texts and artwork, kept for the fade only.
- **A text that has no place yet draws nothing:** nothing cuts it off, so it would show in the screen's corner.
- **The artist's shadow is blurred in every frame:** keeping it as a picture was tried and changed neither the first drawing nor the frames that could be measured, so the simpler way stays.
- **APK size:** +4 KB for the controls' own shapes and layout, the accent choice and the texts' shadows. No library was added.

## Task 022: jumps and dimmed buttons beside play/pause
- **Sizes (B):** play/pause 30 dp, the symbols beside it 23 dp at the default step (the longer side of the shape). Targets, gaps and places are 019's: at 320 and 432 dp, five steps, they are 0.7.0's to the pixel.
- **The jumps (A2)** are most of a circle that ends in an arrowhead and turns back or forward: no triangle with a bar, so it can't be taken for previous or next at
  the smallest step. Names: "Jump back" and "Jump forward", without a number of seconds.
- **How a button is dimmed (A4):** the symbol is drawn at half its strength and its shadow or halo stays whole. Measured in 12 themes, both variants, over a white, a black and a busy wallpaper: 2.22:1 or more,
  and never over A4's upper limits.
- **What each place shows** is decided for each place alone, in `SidePlaces.kt`, without a clock of its own, so the times of A5 (1 s, at most 5 s) are tested without waiting.
- **A dimmed button takes its touches** and does nothing with them, so they don't reach the controls behind it, which would open the player. A scroll that begins on it goes on as on the others.

## Task 020: roomier Home, the block, the larger strip
Numbers are dp at the default size step (1.15) unless marked as fixed.

### Rows (`HomeRows`)
- **Favorites** have the app list's rows ("Task 026"). Icons stand on the center line of a square of 40 that starts 48 (fixed) from the screen's edge, 40 (fixed) after the strip's or the button's column.
- **App list** 48, **search** 52, 60 and 80, **options sheet** 52 and 60; search and sheet never under 48 (fixed). The icon-pack rows keep their sizes.
- **Previews:** 24 more for the title and one line, 20 for each further line, and more where the lines need it at a large system font. The label, title and text stand in the row's middle as one group.
- **The section letters** fade with the strip over them, in `Motion.FAST`, and return on release.
- **The other edge's touch area** is 44 (fixed) with both strip sizes. Its gesture exclusion is no taller than the compact strip's.
- No clock layout began at the favorites' icons before, so none had to follow them (A3).

### The block (`BlockPlacement`, `Ink`)
- **Setting:** "Favorites position": "Low on the screen", "In one block with the clock", "Below a top area of a set height". "Top area height" stays a search word.
- Places are taken from what is drawn, not from the views' edges: the first line's top, the last line's bottom, and each text's first letter at the start edge. A weather symbol counts with its whole picture, which leaves up to 2 more
  below Analog and Big with the weather on.
- **A widget:** its frame starts at the icons' line and ends 24 above the first icon. What the widget draws stands 8 inside it: the platform's own padding around widgets.
- **After a start** the agenda's lines keep the room they had last time, as in the low placement, so nothing moves when they come. The first start after a change of theme or layout can move once.

### The strip (`StripGeometry`)
- **Larger:** line 28 from the edge. **Compact** (default): 18. Both fixed. The magnification keeps 3.5 slots. The bulge itself: "Task 026".
- **The band's upper end** stops 8 below what the top area draws in the strip's own column, line by line: beside a centered clock or Glance's tiles the strip may reach higher.
- **The indicator** leaves for a place above the finger, or below it near the top, in 120 ms.
- **The favorites marker** gets no dot in themes where the current letter does: its shape and color stand out.
- **Letter sizes** are drawn in steps of 2 px while they grow, so the platform's store of letter pictures stays small.
- **Letters in use are drawn from pictures** (T25): each letter with its shadow is drawn once at its size at rest, and that picture is moved, turned and enlarged; an enlarged letter is drawn sharp over it, after
  all shadows. The platform blurred every shadow anew for each size and angle, which cost 10 points more missed frames than 0.7.0. The sharp letter comes from a mask made once at the largest size (whole degrees and any size need no new picture). An enlarged letter's shadow is now as much wider as the letter is. The pictures are made at the first touch, four a frame. The unseen copy that warms the letters after a start draws only the letters themselves: it neither makes the pictures (2.6 MB) nor blurs shadows nobody would see (1.9 MB); the first touch is as fast without.
- **Glass's bent panel** (T25): from Android 10 on its fill is a strip of triangles instead of three outlines, because an outline costs the whole box around the bulge, which is mostly empty. Its sides lie under the edge line. The bend goes through every measured point (about 2.7 dp) where it is narrow, every third where it is wide, and every fifteenth where the sides are straight.
- **Panels:** 32 wide around the line, the leather's groove 28.
- **Letter size and pitch with a full strip** (T17; dp, all 29 entries selectable in order): 13.0 and 15.0 on 360 x 640 with 3 buttons; 13.9 and 15.9 on 360 x 800; 17.7 and 19.7 at the largest step; 16.0 and 18.0 with Glance and an agenda, low
  and in the block, and with the button on either edge or off. Compact: 11.0 and 15.6.

## Task 026: Home like the list, the letters' curve, media controls that swipe away
### A. Rows
- **The app list's rows are the measure:** row 48, icon about 31, label at 112 at the default step; the five steps give 37.6, 41.6, 48, 54.4 and 62.8 dp. At the two smaller steps rows on Home are under the usual 48 dp for touch, as in the list; the task asks for
  it. The reorder screen, the favorites page and search keep 48 at the least.
- **The media controls keep their size** (T6). Their picture starts at the icons' edge only where that is at most 1 dp later than before 026, else where it started then (48 dp at the default step, the icons at 52.4), so that title and artist keep their width.
- **More rows are on screen,** so a scroll of Home draws more: with 20 favorites 95% of the frames within 57 to 61 ms instead of 48 on the emulator. Accepted, because it comes from the sizes asked for: with as many rows on screen (the largest step
  against ea13a43's default) both builds have 48, and ea13a43 at its smallest step has 57. Painting every row into a layer while it scrolls, as Glass does, was tried in round 39 and changed nothing beyond the spread between runs.

### B. The ends of the list
- **One lower edge for every placement:** 90% of the screen or the upper edge of the dot button's band, whichever is higher. At a set height the list reached the bottom bar before.
- **Touches beyond the cut** go to Home, not to a row that can't be seen there.
- **Skeuomorphic's leather panel** stays in place while a springy end moves the rows and their grooves in it.

### C. The letters (`ui/StripTuning.kt` holds every number that may be adjusted, `StripBulge` works them out once per frame for letters, panel, companion and previews)
- **A letter's own share** is drawn when the bulge reaches it and at touch-down, and kept until the bulge has left it. A letter skipped between two frames has had a pass. The previews and `op shares --es draws fixed` use a table in which neighbors differ by 0.24 or more.
- **No overlap:** two neighbors whose turned boxes would come nearer than 0.5 dp both turn less. Smoother rules were tried; each broke T9's least tilt of 7 degrees. So the angle can change by up to 7 degrees over a twentieth of a slot at the defaults on 432 dp, and up to 14 with a wide
  letter (W, X) on small screens, at larger steps or at 36 degrees. In recordings of a slow scrub no jump was seen.
- **Whole degrees at every setting;** past the first or last letter the bulge stays at that letter; the left edge is a mirror image, the own shares too.
- **Stored names:** `letter_lean`, `letter_limit`, `letter_distance`, `strip_letters_larger` are new, so what 0.8.0 stored (`letter_tilt_most`, `letter_travel`, `letter_spread`, `strip_larger`) is never read and goes at the next change of a setting. That makes "once" hold without a
  mark of its own. Going back to 0.8.0 gives its defaults.

### D. Media controls that swipe away (`SwipedAway` the rules, `SwipedPlayers` the players)
- **At the moment of the swipe** a player that buffers, connects or skips counts as playing, so that what it does next doesn't bring the controls back at once.
- **What the player does is told when the finger lets go,** not after the controls have left: leaving Home at once can't lose it.
- **Under 1 second** means the time spent paused; buffering after the pause isn't counted. A player that paused because it was told to is not given that second: any play after it is a new start.
- **A pause found on return to Home** counts as a long one, since nobody saw when it began. A session that is missing from the system's list counts as stopped.
- **A new session of an app whose controls were swiped away** shows once it plays; found paused, it stays away. A paused session of another app that appears later shows as before.
- **The dismiss sign** is the rows' own (`SwipeSign`). The press mark ends at once when the swipe begins. While they move, the controls are drawn past their slot, below the strip and the dot button.
- **A fling is judged by the speed on the screen.** Before, the speed was read relative to the row, which moves with the finger, and came out near 0 or backward: a short fling on a notification row dismissed in 1 of 20 tries, now in 28 of 30. The rows and the
  notification panel gain from it too.

## Task 021: search results from the bottom
The setting is `results_from_bottom` (Search, Results, "Search field": At the top, At the bottom); the default is the top. What follows is for the bottom unless it says "both".
- **One list, turned:** `SearchLayout.build` makes the same rows for both orders; `fromField` then moves each heading behind its rows, and the list's layout manager runs
  in reverse, so that item 0 is the row at the field. The best row ends 12 dp above the field, as from the top.
- **The step (B4):** `Answers` holds what the slower sources bring until all have answered or 300 ms after the last change of the query (`WAIT_MS`). Till then a section shows what it showed when the
  query changed, as far as it still fits. The app-store row and the web row come at once. While the step is waited for, the web row carries no hint, unless it carried it before.
- **Late rows** wait for `SearchList.atRest`: no finger, no scrolling, no stretch, and the tap of a lifting finger done. A tap that began before the query changed is canceled. The place kept is the lower edge of
  the lowest row in full view, or of the next one up that is still in the list. The same query again (a permission given, back from settings) counts as late rows, so the list stays where it is.
- **The room (C1), both places of the field:** `KeyboardEdge` takes the highest of the navigation bar, the keyboard's reported height and the lower end of the visible area. While search is open it
  reads the visible area before each drawn frame on Android 11 and later (nobody outside the process is asked there), before that after each layout.
- **A suggestions bar is only seen where the platform reports it.** On the Android 14 image a bar in the platform's candidates view is left out of the visible area when the keyboard's window begins exactly
  at the bar: a keyboard's inset of 0 px is dropped, and the visible area then ends at the keys. No public call tells an app about such a bar. With a window that begins above the bar (the
  test keyboard's `--ez tall true`) the area ends above the bar, and the field stands there. **Known limit, accepted (spec team, round 36):** no fixed room is left for a bar nobody reports; the field is then behind it, as in every app.
- **Movement (C2):** on Android 11 and later the field goes by the animation's height in every frame and the rows with it, as the list's lower end is the field's upper edge. Earlier, and for keyboards that
  change without an animation, all go to the place in one step.
- **With 3 buttons** the field stands 12 dp higher than needed when no keyboard is up, as before; a closing keyboard now ends at that place without a jump.
- **Low screens (C1), both places of the field:** in a window under 600 dp high the spaces around the field shrink from 8, 4 and 8 dp to 2, 2 and 4. On 320 x 569 dp with 300 dp of keys and the navigation bar
  below them, the largest font and the default size step, two results are whole. It goes by the window, not by the keyboard, so nothing shifts during its movement.
- **The web and store rows' titles** take a short form ("App store: “al”", "Web: “al”") where the sentence leaves no room for the query, and then the query alone.
- **Rows of the same query again** stay, the messages too, until the new ones are there; before, the messages section went and came back.
- **Short messages** stand at the top of the list's room in this order, 12 dp below the status bar.
- **Arrows and Tab** go by the rows' order from the field; presses that are faster than the layout add up. Left and right reach a contact's buttons. **A screen reader** gets the order through "traverse after" on each row and forward/backward scroll actions that are swapped, so that forward leads away from the field.
- **Tilts and patterns** of a theme go by a row's place in the list, which is now its place counted from the field in both orders.
- **Missed frames while typing (T20):** search rows have two heights since task 020 (60 for the best match with its second line, 52 for the others), so a reused row is laid out once more, about 50 frames more in 80 letters typed and deleted. With one height for all the frames go away but the share of missed ones stays, so the heights stay.

## QA round 30 part 3 and round 31 (round 34)
- **The strip's warm-up copy is never seen:** 0.7 s after a start a copy of the strip draws the large letters once, so that the first touch doesn't pay for them. It was opaque for its first 60 ms and its last 200, and it didn't know on which side the dot button is, so with the button on the left its letters stood elsewhere: the second strip of QA r30 p3. It is now made with 1/255 of opacity, keeps it until it is removed, and has the strip's places.
- **An unknown strip companion means off** as soon as the settings are read (011 B4), so the rows below it say so too, and Home builds nothing for it. The next change of any setting writes "off".
- **The notification hint** has its buttons below the text where it is narrower than 240 dp (times the font size): beside them, "notifications" broke in the middle at 320 dp.
- **Tab** goes from the media controls to the rows and the dot button. The list behind both starts farther out, so the platform took it first.
- **Observations of the three files that stay as they are:**
  - Few letters of title and artist with the system font at 2.0 (O1), and "The Quiet Orcha..." at the largest step with the button on the left (O2): the targets don't shrink and the picture has its size from A2; a screen reader has the full texts.
  - The picture sits a few dp higher or lower with the texts' height (O4): it stands at the middle of what is seen beside it. The buttons don't move.
  - "This launcher" in the first-run question: the name is a working one (answer 005) and stays in one string.
  - A download that goes on after the install permission was taken away ends in Android's own question: seen once, nothing is left behind, and the system's text is right.
  - The agenda sheet says "No events" a few seconds after a developer-tool refusal was lifted: seen by QA with a developer tool only. Not looked into.
- **What our own start could add to "not responding" on an overloaded machine (QA r31 p3; no investigation, no fix).** In all 36 traces the main thread waits in `HardwareRenderer.setStopped` for the render thread, which waits for the emulator's graphics. What we already know that gives the render thread work in the first seconds:
  - the first normal frame builds all GPU programs of Home at once, up to 1.5 s in Glass drawn in software. The first frame drawn as a picture puts that off by a frame, it doesn't save it. A start right after an install, as measured there, always pays it;
  - `RenderWarmUp` opens a second drawing surface at the process's start and closes it after the first frame, on the same render thread;
  - 0.7 s after Home the list and the strip's large letters are drawn once, unseen: five frames in 0.3 s;
  - springy ends, the companion, parallax and the tilt sensor's registration (a call into the system on the main thread, in one trace of QA r30 p3) follow within half a second;
  - 0.7.0's titles and artists are drawn with several blurred shadows in every frame, but nothing was playing there.
  Moving the unseen drawing later, or leaving it out while frames are late, would be the first thing to try.

## QA round 28 and 29 (round 32)
- **Windows are held weakly by a list that is made for it (011 T8):** `WeakSet` keeps the open dialogs and the icon users. The crash was Kotlin's `toList()` on a weak set: with one element it looks at the size and then takes the first element, and the collector can remove it in between. `snapshot()` asks before every step.
- **Weather off asks nobody (011 T17):** with weather off the place can't be searched for; its row is disabled and says why. What was typed before the switch went off is not sent.
- **The Cat, snapped, goes on to its place** beside the letters also while the finger rests: its walk is asked for by the clock, not by the finger's next movement (018 T5).
- **Home's first frame has the top area's height of last time:** the height is stored with what it was measured for, and stored weather is read before the settings ask for it. Agenda lines come a moment later, in space already held.
- **The top area fades in only after the frame that laid it out,** so the fade is seen and not skipped.
- **Rows and media card move with one animation** when a favorite is added or removed: with rows only added below, the list slides; else the rows do.
- **A paused player's ten minutes** count from the pause, also over a restart: from the player's last position update where it gives one.
- **The dot button's menu and the icon chooser** are solid in every theme but the see-through ones, for legible texts.
- **Animations of rows ask `Motion.enabled`** and end at the resting size, so no row can stay enlarged with system animations off (004 T29).
- **Touch areas without a name:** `TouchShield` views only swallow touches and are hidden from screen readers; with touch exploration Home has a button "Open app list" (`ListOpener`), because a swipe on the strip is not theirs then.
- **What Home notes about its layers** for screen readers and the keyboard is held weakly. Every trail a companion had drawn stayed in memory through those notes, about 0.2 MB in three minutes of use (QA r28 p1).
- **Android's debug knobs and `IconDebug`** are read on a thread (three strict-mode lines at a debug start before).
- **Kept:** the settings' app picker without letter headings (no text asks for them); Glass's pane outline crossing the date (QA r29 visual 2: the pane belongs to the wallpaper, 016 B1, and the veil behind the area is T24's remedy); the weather card without a temperature (it stands on Home beside it).

## QA round 27
- **The clock's width (V3):** clock, date, weather and agenda use the whole width between the insets on whichever edges the strip and the dot button are, because both are below the top area. Before, the strip on one edge and the button on the other took 40 dp from both sides.
- **Light cards with 3-button navigation (014 T2):** the bar's strip under a card in a light variant is painted in the theme's sheet color, so the dark buttons don't lie on the dimmed Home. Taps there still close the card.
- **The strip's star is a mark, not a text:** 014 E1's 3:1 counts for it. The contrast helper uses that, and reads only icons that have a plate.
- **Companion over app names during a scrub, and not picked up over a row:** as 018 B2 and B4 say. Kept.

## QA round 25
- **A lower navigation bar counts only once it has stayed for 0.5 s:** when its dark mode changes, the system builds a 3-button bar anew and reports a lower one for a moment, which moved Home by 70 px and back.
- **The media card is drawn only above the rows** while they make room for it, so it opens like a drawer and never crosses one.
- **Icon chooser:** the icons for three quarters of a screen below the visible ones are drawn half a second after a list opens, so a scroll doesn't begin with empty cells.
- **Home seen twice at a start:** after its process ended, the system may show its own last picture of Home (with the time and accent of then) before the launcher's first frame, with one frame of bare wallpaper between. Seen in 2 of 9 recorded starts. The launcher doesn't draw it. The platform's switch against such pictures puts, by its documentation, a picture without content in their place; it was not tried.
- **Kept (again in QA r27 p2):** colored icon lines are 3:1 on the theme's own colors, not over every real wallpaper (answer 016 §2); Night's faint strip letters over light wallpapers (fixed colors of 008, 014 E2); focus going to the chosen option when a section opens (012 C); "Paper" as a note's name on dark themes (015 D2); the contacts question while searching (07 §2.1). Search results can show gray discs for a moment on the first start after an update: search doesn't wait for icons.

## QA round 24
- **Home from settings** is started without the component's name. Only then does the platform treat a Home that isn't running as the home task; by name it became a task of its own and stayed in the recent apps (012 T12). A Home that has to be made anew gets up to 1.9 s before the dot button's menu is given up.
- **3-button navigation in Default:** over a light wallpaper the bar has a short dark veil of its own (up to 47 %), about 3:1 for the white buttons on white. Over a dark wallpaper and with gestures nothing is drawn. This is the one change to Default's look in this round (T3), made for QA r24 p1 visual 2.
- **Setting only Home's wallpaper** can change the lock screen too while that one has none of its own; the platform decides this, so the question says so then. Setting a lock wallpaper nobody asked for would be worse.
- **White, Silver and Gray on Daylight** look alike: 012 B asks to show the adjusted color. Kept.
- **White or black pack icons under System icons** can vanish on some themes: they are drawn as the pack draws them (013). Kept.
- **Agenda sheet:** Home's faint shapes behind it stay; the sheets of four themes are see-through by their texts (008 A) and the event text keeps its contrast.

## QA round 23

- **Glance's date** keeps two lines when it is long: with the time beside it, a full weekday, day and month can be wider than the screen. It wraps after the weekday, never between day and month.
- **Side space** of Big, Analog and Glance stays as it is (p2 usability 3); 005 T1 was written for Standard.
- **Previews in right-to-left:** the dot button and the strip keep their screen edges, as on Home.
- **Keyboard:** views that only swallow touches are no stops. One place in Home keeps the focus out of everything behind an open panel.
- **Typed text** in every search field reads in its own order, at the start edge.

## Task 028: a custom accent color
- **Stored:** `accent` = `custom` while it is chosen, and the color beside it in `accent_custom` as `#RRGGBB` in capitals. It stays when another accent is chosen. A value that can't be read gives the theme's own accent; no other setting changes, and accents stored before are untouched. "Stored exactly as typed" is read as the same color, written in that one form.
- **Model:** HSL. The wheel is drawn at middle lightness with gray in the middle. A gray keeps the last hue, black and white also the last saturation, while the page is open.
- **Readability (014 E):** the chosen color is stored; each theme draws it adjusted where needed. Every color chosen in the accent setting, picked or fixed (Bright, Earth, Mono), gets two more checks (`theme/PickedAccent.kt`, answer 024): marks are fitted against Home, the list, rows, the strip and the plate over every wallpaper (3:1), and the fill of a chosen tile is thinned until its text reads (4.5:1). A color that meets both limits on a theme and variant is drawn there exactly as in 0.10.0's version code 16 (`FixedAccentsTest`); STATUS lists the others. The stored choice doesn't change, nor do the circles, which show the accent for text and controls. The themes' own accents and those taken from the wallpaper don't get these checks.
- **Picker:** wheel 244 dp; the circle stands 12 dp apart from the last Mono circle, on a row of its own where it doesn't fit. Room for the second color chip and for the lines under the chips and the field is kept from the start. A drag that starts within the wheel's radius plus 14 dp belongs to the wheel; on the slider a horizontal drag does.
- **While dragging:** the page recolors from a theme built off the main thread (the newest color wins, nothing is kept in the color memo); the setting is stored when the finger lifts, from the field or from a key. The row's summary follows at the lift.
- **Keys:** arrows and + or - step 5 degrees or 5%. Right raises hue and saturation also in right-to-left (the wheel is not mirrored); the slider is mirrored, and so are its arrows.
- **Hex field:** a complete value applies at once. The line about what is expected shows as soon as the entry can't become right, or on leaving the field (Done, Enter or focus lost) with a wrong or unfinished one; the field then shows the present color, and the line stays until the next change.
- **Spoken:** the three controls are sliders with a name and value (hue with one of 11 color words). The "made lighter" or "made darker" line is announced 700 ms after the color comes to rest.
- **Search:** the row is found by "custom", "color picker", "color wheel" and "hex"; the picker opens with it only if the custom color is chosen.

## Task 025 F: the live preview
- **How it is built (`preview/LivePreview.kt`, `HomeBehind.kt`):** the settings window holds three layers: this launcher's real Home (`PreviewHome`, a `HomeActivity` with `inert` set, kept in the window by the platform's `LocalActivityManager`), the page, and the control in use, drawn once more from the page. Nothing is rebuilt: the page fades as a whole. Where a device doesn't let Home be hosted, the page stays opaque.
- **Inert** means: no touch, focus, screen reader, sensor, request, count, update or stored value of its own. It reads the same settings, favorites and wallpaper as Home and is thrown away when settings is left.
- **Made ready** once a page that uses it is open and the user pauses, never at the launcher's start. What a value needs first (an icon pack) is waited for; after a moment the row says "Preparing".
- **Times:** 0.6 s after a finger leaves a slider, 1.5 s after a choice, 3 s for tilt; a longer "time to take action" in the system counts. The same control again keeps the page away.
- **Opaque always:** with touch exploration, in a window that doesn't fill the screen, for what can't be seen on Home ("–" in the table), for a value that changes nothing there, and for movements while system animations are off.
- **The faded page has an alpha of 0.001, not 0**, and is clipped to the control: at 0 the accessibility services would lose the control in use.
- **Where the open section stands (F5):** in the lower part of the screen; for the strip's sliders as low as it goes, and narrower on the strip's side, so that the letters stay free. What shows an example on the favorites opens at the top instead, because the favorites are low themselves.
- **While a value changes again and again (round 44):** a Home that is only seen through the settings redoes its rows' previews when a setting about notifications changed, not at each step of a slider; and "The time already fills its width" is worked out 0.15 s after the last step.
- **The Home behind** knows nothing of the settings' keyboard: its insets and their animations end at the layer that holds it. Laying it out again for each of them held up letters typed right after a page was left (QA r42 part B).
- **A touch counts for the control where it was last seen:** while the page comes back, the check marks are still where the finger saw them. A panel of check marks changes its marks only, never its rows (QA r42 part A).
- **Examples:** notices use invented ones ("sample" texts); weather, agenda and media show only what there is.

## Task 025 G, H: the theme page
- **`settings/ThemeActivity.kt`** is a page of its own for the rows Theme and Wallpaper. Each tile is drawn in its theme's own look with its own wallpaper, 1.5 times as high as wide, at fixed heights, so that fonts of different height don't move the grid.
- **Back ends the card or the question in front first,** then the page. A tap on the chosen theme does nothing (a screen reader's double tap arrives as one).
- **A wallpaper is only set by the confirmation's button.** It shows Home with the picture behind it before; "Both", "Home screen" and "Lock screen" as 012 A. The mark "on Home" means: set by this launcher and still the system's current one.
- **Photos** come through the system's picker, which needs no permission. The picture is turned as its file says, fitted to the screen, moved by the finger, and never copied into the launcher's storage. Its longer side is read at 8,192 px at most.
- **"More on this phone"** opens the system's chooser of wallpaper apps. What is set there is the other app's doing.
- **The tile of Wallpaper tint** takes its colors from the wallpaper that is set.

- **Beside an open question** the wallpapers keep their names and the headings above them; where the height isn't there for that, the question stands beside them.

## Task 025 I: the companion offer
- **Once, whatever happens:** `companion_offered` is stored when the card is drawn for the first time, or when the Companion switch is used. Not offered while a companion is on or the theme has none.

## Kept after the checks of round 42
- **A swipe up at the edge opposite the letter strip** goes to the strip: "Use the strip from both edges" (on by default) makes that edge a second strip. With the switch off the same swipe opens search.
- **Two cards in the recent apps after a tap on an event:** the calendar app that was tried hands the event to a screen of its own with a task of its own, and drops the launcher's wish to leave it out of the recent apps. The launcher can't reach that. **The owner's answer:** it stays so; a tap on an event keeps opening the event, not its day.
- **Back from a day opened in the calendar** leads Home in one step, because that calendar keeps one screen for all its days.

- **The symbols of Android's three buttons** are dark gray (#666666) on a light ground, as the platform draws them, also over the picture of the lock animation alone: an app can only choose between its light and its dark set. Hiding the bar would move Home.

## Task 035: Report a problem (`report/`)
- **The text is made once** (`Report`): the page, Share and Copy use the same call. What the address carries are blocks of that text. The report's own words are constants in the code, in US English; names and values of settings come from the US English resources, whatever the app's language is.
- **A setting's mark** is in `ReportSettings`, one line for each entry of the settings table, with what may be said of it. "Never": favorites, chosen icons, the two times of day, and the theme, which has the line above the settings. A name that says little by itself has its card or page before it ("Dot button › Position"). Light or dark and Depth while scrolling are the chosen theme's.
- **A custom accent** shows its color; a color says nothing about the user.
- **"own photo"** needs to know that a photo was set by this launcher: the platform's id of that wallpaper is kept beside the one of the launcher's own (`wallpaper_own.xml`), nothing of the photo.
- **Shown in the report with no mark of its own:** the exact length of a lock animation beside its speed, and that it also plays beside the phone's own.
- **Characters** are counted with the platform's rules for what a user sees as one. Since one of them can consist of any number of marks, 30,000 units is a second limit, for the saved state.
- **Cutting the user's words** goes back to the end of a word if one ends within the last 100 characters, else it cuts right there: a text with one space near its beginning would lose nearly all. A title is cut at a word wherever that is, as the task says.
- **Shortening** counts the report's lines: the theme's line is the first of the settings and goes last of them. When a part is gone, so is its heading.
- **"What won't fit"** appears 0.12 s after the last letter.
- **A browser** is what answers `https://any-address.invalid/`; an app that names its sites doesn't. Opening goes to that browser by name, so no other app can step in. With several and no default the page itself lists them; the system's chooser would offer GitHub's app too.
- **With an empty field** Share's subject is the kind of report.
- **What was written** is an object of the process, cleared when the settings' first screen is finished, and in the saved state of both screens, since either may be the one that is left when the system ends the process.
- **The crash** is written by a thread of its own, for which the crashing one waits 200 ms at most; first into `last-crash.part`, then renamed. Its last line says "end": without it the file counts as none. The date has no time of day. Names longer than 200 characters are cut.
- **That a report with the crash went out** is a second small file with the crash's time, so that the catcher never has to look at it.
- **A full report is long** and its buttons are below it, as the task orders them.
- **The switch rows of settings** are one stop for the keyboard; before, the switch in them was a second one that did nothing by itself.

## Task 032: the lock animation (`lock/`)
- **`LockStyle`/`LockMath`** hold every number as a function of t, `LockCurtain` draws one frame, `LockPlayer` runs one lock, `LockAnimation` decides whether it plays. With None none of them is touched: the lock is the line it was.
- **CRT:** the line draws in with (1 − u)^2.6, u the share of the time after t = 0.58; its glow is 16% of white, 3 dp wide. **Tiles** and bands stand on whole pixels, so that no thread of light is left between two black ones.
- **CRT and Shrink** squeeze the launcher's root view; the other styles only draw black. In all of them that view is kept in a layer of the GPU from the first changed frame on: without it the other styles lost 2 to 4 of 18 frames on the emulator, with it none or one.
- **The request** goes out when the first black frame has been handed to the screen (`registerFrameCommitCallback`; two frames' callbacks before Android 10). **The watchdog** is a thread of its own that asks 180 ms after the end if nobody has. Whoever is first asks; the other does nothing.
- **The icons of the bars** turn as dark as the ground instead of being hidden: hiding them would move Home, and the system could show its hint about full screen.
- **No wallpaper while it is black:** from the first black frame until the screen is off, Home's window doesn't ask for the wallpaper. Otherwise Android shows the bare wallpaper for one or two frames while the lock screen comes up (seen with None and in the build before, too). The system's own lock screen can still show for one frame before the display goes dark; the launcher has no part in it, and it is there with None too.
- **Home is put back** when the display reports that it is off (or dozing), when it is in front or the screen is on again, or a second after a request without effect.
- **What ends it early:** loss of the window's focus or a stopped Home. With the screen still on, Home is whole at once; with the screen on its way off, the black stays until it is.
- **The process ends meanwhile:** a small file marks a lock under way. When the system starts the accessibility service again within 15 s, it asks for the lock. Nothing is read from that file on the main thread.
- **Keys** do nothing during the animation but for the volume keys. A finger that was down stays without effect until it lifts.
- **The phone's own animation (E)** is looked for when the page Home opens and 2 s after Home's first frame if a style is chosen. Before that it counts as absent, so that no lock waits. With the line showing and None chosen, the line has no button: choosing a style does the same.
- **Settings:** the two reasons with a way out are rows that open in place. The preview, the help and the reasons are not in the table. "More in Advanced" counts Exact length only where it isn't one of the two speeds. With system animations off Preview stays, dimmed, in Simple too.
- **The preview** always leaves the phone's own animation out of account: it shows what was chosen.

## Security and privacy (task 011 C; details in SECURITY.md)

- Debug-only aids live in `app/src/debug`; `app/src/release` has counterparts of constants and empty calls. Debug receivers,
  also those registered at run time, require `android.permission.DUMP`.
- Receivers registered at run time are `RECEIVER_NOT_EXPORTED`, for system broadcasts too. On Android 8 to 12 the platform
  has no such flag: the filters of `HomeActivity`'s and the other plain registrations hold only protected broadcasts, which
  no app can send.
- A pack's picture: up to 2048 x 2048 decoded pixels as the platform loads it; larger, up to 8192 a side, decoded down to at
  most 1024 a side; beyond that not used. An XML drawable that refers to a larger picture, or names a class, is not used.
- The agenda on a locked device is made fully transparent and hidden from screen readers; the rows keep their room. It
  looks again every 150 ms only while Home is started.
- The device's rounded location is stored once, in the settings (`device_place`); `weather.json` holds no copy of it.
- A contact photo is opened only if its address is `content://` with the contacts provider's authority.

