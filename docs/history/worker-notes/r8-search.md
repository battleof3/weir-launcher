# Round 8 worker notes: search

| Item | What changed | Verified |
|---|---|---|
| 1 (T22) British spelling | Curated page title is "Battery optimization" (keywords keep "optimisation" so both spellings match). Base strings.xml and generated index titles were already US English. New `SpellingTest` scans res/values, search titles/keywords (curated + index) and Kotlin string literals; fails with file/key (checked by inserting "Colour" into strings.xml and CuratedPages: fails; clean: passes). Db.kt SQL table name exempt. | unit test |
| 2a RTL message rows | `SmsRow`: name (weight 1) at start, time at end, two TextViews; layout decides, not script. | emulator, Hebrew app language: Latin name, Hebrew name and number all at the right, time at the left (screenshots he-messages-rtl.png, en-messages-ltr.png) |
| 2b Spoken hints / buttons | Contact and message rows append "Press Go to open" to contentDescription when the hint shows; Call/Message buttons say "Call <name>" / "Message <name>" (strings_r8_search.xml). | code only; not checked with a screen reader |
| 2c Store-row setting text | Behaviour kept (no row when apps match, 04 §8 design choice); description now "When no app matches, a row that searches the app store for the query." DECISIONS entry. | text only |
| 2d RTL long query | Query ellipsized on its own and wrapped in FSI..PDI inside the template (AppRowView.bindCustom fmt/arg), cut is at the query's end and the closing quote stays. | emulator with long ASCII query in Hebrew (he-long-query-ellipsis.png); a mixed Hebrew/Latin query could not be typed (input text is ASCII only) |
| 3 12/24-hour | Search UI shows no clock time: message rows use DateUtils relative spans (locale date beyond a week). No hard-coded patterns found in search code. | code review |
| 4 Regression | English and Hebrew app language, animations off, 4 messages, store/web rows. Not re-run: system Hebrew, 3-button navigation, full spec 07 list. | partial |
