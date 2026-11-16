# Worker r2-search (round 2, spec 07)

Screenshots: docs/screenshots/r2-search-*.png. Build: `gradle testDebugUnitTest lintDebug assembleDebug` (wrapper cannot download Gradle through the proxy).

| QA item | Change | Evidence |
|---|---|---|
| Crit 22 NFC | FeatureGate (new) + hasSystemFeature check in SettingsSearch.canOpen; unit test FeatureGateTest | r2-search-nfc-store-row.png ("nfc": no settings section, emulator has no NFC) |
| Other 1 stale Display screen | NEW_TASK + CLEAR_TASK | r2-search-jump1-screen-timeout.png then jump2-autorotate-not-highlighted.png: second jump showed a fresh Display screen with no leftover "Screen timeout" highlight |
| Other 2 / crit 17 auto-rotate | Key is `auto_rotate` on Display, same code path as the working entries. Not highlighted by this system Settings build, not scrolled to either. NOT FIXED, system build (DECISIONS 3). Crit 17 untestable (no light sensor) | jump2 shot |
| Visual 1 columns | contact and message rows aligned to icon centre 43 dp / title 70 dp | r2-search-aligned-columns.png, show-more-chevron.png |
| Visual 2 store row | icon + standard row; hidden without handler, shown with the storehost sample (samples flavour `storehost`) | nfc-store-row.png (handler present), store-hidden-no-handler.png |
| Visual 3 menu to Search group | EXTRA_SHOW_SEARCH_GROUP + scroll | menu-search-group.png |
| Visual 4 show more | chevron-down | show-more-chevron.png |
| 3-button navigation | overlay enabled (Display screen reports "3-button navigation") but the headless emulator draws no bar, same as QA; the panel code already pads by the bottom bar inset. Not visually verifiable |
