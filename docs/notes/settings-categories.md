# Settings by category (task 007 A): for DECISIONS

Code: `settings/SettingsPages.kt` (pages, summaries), `settings/SettingsViews.kt` (views from the theme), `SettingsActivity.kt`
(navigation, dialogs, flows), `settings/SettingsModel.kt` (items, sections, search matcher). `SettingsCategoriesTest` checks the
table below against the sources (every setting of build e5f9212 in exactly one page).

## Setting-to-category table

| Category | Section (id) | Row (id) | Setting |
|---|---|---|---|
| Appearance | Theme (theme) | theme | theme (new, task 007 B3) |
| Appearance | Size (size) | size | size step |
| Home | Top area (top) | top_content | top area content |
| Home | Top area | top_widget | widget (only with content "widget") |
| Home | Top area | top_height | top area height (slider dialog with the snap) |
| Home | Gestures (gestures) | home_search | the Home button on Home opens search |
| Home | Gestures | swipe_down | swipe down on Home |
| Home | Media (media) | media | media controls on Home (task 006 B; explains and offers the access flow without notification access) |
| Clock, weather and agenda | Weather (weather) | weather_show, weather_where, weather_place, weather_unit | the weather settings |
| Clock, weather and agenda | Weather | weather_credit, weather_link_om, weather_link_met, weather_link_license | source credits and license link |
| Clock, weather and agenda | Agenda (agenda) | agenda_range, agenda_calendars | the agenda settings |
| App list and letter strip | App list (list) | order, applist_preview, applist_swipes | order inside a letter, preview style, the favorites' swipes |
| App list and letter strip | Letter strip (strip) | strip, strip_side, strip_both, strip_scrub | strip on Home, side, both edges, only the selected section while scrubbing |
| Dot button | Button (button) | dot_show, dot_with_strip | show, move with the strip |
| Dot button | Icon (icon) | dot_icon | the button's icon (new row; also still in the button's own menu) |
| Dot button | Gestures (gestures) | dot_gestures | gestures (disabled with the reason while the button is hidden) |
| Notifications | Notifications (access) | notif, notif_broken | the toggle and the "not reaching the launcher" row (spec 06 §1 item 7, shown only then) |
| Notifications | Previews and panel (text) | notif_hide, notif_group, notif_last | hide text, group preview text, last messages of conversations |
| Notifications | Calls and progress (ongoing) | notif_call | call and progress notifications |
| Search | Sources (sources) | contacts, device_settings, messages (only builds with SMS search) | search sources |
| Search | Web and store (web) | web, web_target, store | web row, where it goes, app-store row |
| Search | Results (results) | density | result density |
| About | The app (app) | about_version, about_license, about_license_link, about_source | name and version, GPL-3.0 with a link to the license text, source address (only when `projectUrl` is not the placeholder) |
| About | Credits (credits) | about_credits | third-party components (short text in strings; the full list stays in docs/CREDITS.md) |

## Rules

- **Settings added later** go into the category whose row in task 007 A1 names their feature, in the section about the same
  surface (a new section when none fits). Without a fitting feature: things shown on Home go to Home, look and size to
  Appearance. A setting that matters in a second category gets a link row there (`SettingsContext.open`), never a second copy.
  Every row has a stable id; ids and stored keys never change.
- A row for a multi-value setting is a Choice (the dialog lists every value, the current one marked), on/off is a Toggle,
  free values (height slider, place search, calendars) are Actions with their own controls.
- The first screen's summary of a category is one line of its main values, computed from the current settings.
- Settings search (A3) matches the words of a row's name, note, values and keywords;
  each query word must start a word of that text. Tapping a result opens the category scrolled to the row and marks it for 1.5 s (accent
  at 33 %, fading over the last 0.9 s; held still with animations off).

## Entry points (A4)

| From | Opens |
|---|---|
| App list's settings row, dot menu "Open launcher settings", dot button's built-in settings action | first screen |
| Search panel menu | Search |
| Weather card "Weather settings" | Clock, weather and agenda at the Weather section |
| Long press on the top area | Home at the Top area section |
| Message after hiding the dot button (names "Dot button", action "Open settings") | Dot button |
| Home hint "Turn on" (notifications flow) | Notifications, with the explanation dialog |
| Dot menu from settings ("Dot button gestures") | Home with the dot menu (as before) |

Intent extras: `Intents.EXTRA_CATEGORY` (category key) and `Intents.EXTRA_TARGET` (row or section id), built by
`Intents.settings(context, category, target)`. Back: category -> first screen (search text kept) -> a search is cleared -> leaves settings.

## About text

The credits are a short list in strings (`about_credits_text`, not translated); the full table is docs/CREDITS.md. Update both
when a dependency or data source changes.
