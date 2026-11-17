# Worker notes r5-search (task 003 Part C, feedback FAIL 7 and the "No apps match" row)

## Built (files)
- C07.1 Enter on first non-app row: `search/SearchLayout.kt` (`build` marks the hint row, `enterTarget`), `search/SearchItems.kt` (enterTarget flags on Contact, Setting, Sms, WebRow), `search/SearchController.kt` (`go()`), hint display in `ui/SearchAdapter.kt` (contact, setting, message rows).
- C07.2 web search: deleted `WebEngine.kt`, `Settings.webEngine`, K_WEB; `search/WebOpener.kt` rewritten (ACTION_WEB_SEARCH + SearchManager.QUERY, restriction rule in pure `WebOpener.decide`); `webSearchRow`, `webTarget` wired in controller; row shows the target app label (or "Web").
- C07.3 call: `SearchController.onCall`, CALL_PHONE in the manifest, `search/PermissionRules.kt`.
- C07.4 contacts first-use request: `SearchController.refresh` (once, `SettingsStore.contactsPermissionAsked`), re-run on grant.
- C07.5 store row setting, C07.6 density caps (layout, `SettingsSearch.search(q, limit)`, `MessagesSource.search(q, limit)`), C07.7 `AddressDetector.kt` and address row deleted.
- FAIL 7: see below. Visual: "No apps match" is now a normal `AppRowView` row (blank icon column, title column, 150 px high).
- Test helper: `:samples` flavours `webA`, `webB` (test browsers handling https and the web-search action; signed with the shared key).
- Tests: `SearchSourcesTest.kt` (layout, enter target, density caps, store row, web plan, permission rule); removed address and engine tests.

## FAIL 7 root cause and fix
Root causes: (1) `refresh()` deleted the "refused permanently" flag on every refresh while the permission was missing, so the flag never survived until the next tap; (2) the instant check (350 ms) was the only signal. Now: per permission an "asked" flag (`PermissionRules`, prefs `search_permissions`, cleared on grant and once per process kill with reason PERMISSION_CHANGE), "asked and no rationale" = refused permanently.
- Contacts / messages rows: the tap always asks the platform; an answer that returns within 700 ms as denied without rationale (no dialog was possible) opens App info at once, in the same tap (`FLAG_ACTIVITY_NEW_TASK | CLEAR_TASK`, so a stale Settings sub-page can't show). If the platform state was reset from outside (pm clear-permission-flags) the dialog shows normally.
- Call: asked and no rationale -> dialer with the number, without asking.
- Run counts (permission reset, tap row + deny, tap row + deny with "don't ask again", then tap row): contacts row 12 runs with the final build (6 with `pm revoke` + `clear-permission-flags` only, 6 with grant first), App info opened on the first tap after the permanent refusal in 12 of 12; messages row 6 of 6 (plus 16 earlier runs on intermediate builds, all first tap). Screenshots: docs/screenshots/r5/search-contacts-permission-appinfo.png, search-contacts-permission-second-dialog.png.

## Verification table
| Criterion | Result |
|---|---|
| T44 | emulator: T44-contact-hint.png, T44-enter-opens-contact.png |
| T45 | emulator: T45-setting-hint.png, T45-enter-opens-setting.png |
| T46 | emulator: T46-web-row-enter-hint.png, T46-T48-web-search-opened-google-app.png |
| T47 | emulator: T47-enter-launches-top-app.png (top app opened) |
| T48 | emulator: T48-web-row-last.png; with a default browser handling the action: T48-default-browser-restricted.png (Test Browser A opened, label on row). Chrome (default on the image) does not handle the web-search action, so the unrestricted fallback went to the Google app: as specified |
| T49 | emulator: T49-T60-web-off-no-address-row.png (no web row, Enter does nothing, keyboard stays) |
| T50 | emulator: T50-chooser.png (Google, Test Browser A, B) |
| T51 | emulator: T51-web-target-choices-google-offered.png, T51-web-row-google-app.png (opens the Google app), T51-google-not-installed-not-offered.png (Google app disabled: only "Default browser" offered) |
| web row hidden when nothing handles the action | emulator: C07.2-nothing-handles-web-search-row-hidden.png |
| T52 | emulator: T52-call-permission-dialog.png |
| T53 | emulator: T53-granted-call-placed.png (in-call screen, "network not available" from the emulator) |
| T54 | emulator: T54-denied-dialer-filled.png |
| T55 | emulator: T55-one-char-no-dialog.png, T55-second-char-dialog.png |
| T56 | emulator: the contacts appear after Allow (T56-granted-contacts-shown.png shows the list for "al"; contacts lie below the 50 app rows) and the "bluetooth" runs |
| T57 | emulator: T57-denied-permission-row.png, T57-reopened-row-no-dialog.png |
| T58 | emulator: T58-store-off-nomatch.png, T58-store-off-apps-match.png |
| T59 | emulator: T59-density-fewest-a/b.png (2 contacts + "Show 4 more", 3, 2), T59-density-standard.png (3, 5, 4), T59-density-most-a/b.png (5 + "Show 1 more", 8, 6); data: 6 contacts, 8+ settings, 7 messages for "bluetooth"; unit test `densityCaps` |
| T60 | emulator: T60-example-com-no-address-row.png |
| Visual: No apps match row | emulator: docs/screenshots/r5/search-no-apps-match-aligned.png (title at x 175, 150 px row) |

## Known gaps
- Settings screen row texts for the new settings were done in the groundwork; the web-target row falls back to "Default browser" when Google is unusable (stored value kept).
- The web row subtitle shows the target app name (Chrome as default browser which does not handle the action leads to the unrestricted path, so the row says the handler's name only if exactly the plan resolves a package, else "Web").
- Call permission "refused permanently" uses the asked flag alone (no instant probe), as C07.3 says "without asking"; if the platform state is reset from outside while the process lives, the first call tap goes to the dialer instead of asking.

## Questions for the spec team
None blocking. (Chrome and similar browsers may not handle ACTION_WEB_SEARCH; the spec's fallback then hands the search to the system/Google app.)

## CREDITS
No new dependencies or assets.

## DECISIONS (new)
- Web search: no search engine or URL of our own; `ACTION_WEB_SEARCH` with `SearchManager.QUERY` (trimmed). Default browser found with the https view probe (browsable, default activities); restricted to it only if it handles the web-search action; Google app target restricted to its package when installed and handling the action, else same as the browser path. Row hidden when no activity handles the action (`<queries>` already lists the action). Row subtitle: target app label ("Web" when unrestricted).
- Enter with no app results: the hint sits on the first Contact, Setting, Message or Web row in display order and Enter performs that row's tap; computed from the rows on screen at the time of the press (never waits).
- Permission memory: per permission "asked" flag (prefs `search_permissions`, key `asked/<permission>`); permanent refusal = asked and no rationale. Contacts/messages rows: request, and a denial that returns within 700 ms (`INSTANT_MS`) without rationale opens App info in the same tap. Call button: permanent refusal goes to the dialer without asking. Flags are dropped on grant and once per process end with reason PERMISSION_CHANGE (API 30+). App info is opened with CLEAR_TASK.
- First-use contacts request: when the query reaches 2 characters, contact search is on, permission missing and `contactsPermissionAsked` false: set the flag, request; on grant the search re-runs with the current text; the permission row is shown meanwhile and afterwards.
- "No apps match" is a regular row with an empty icon column (same 150 px height, title column).
- Hint on contact, setting and message rows is a second text line "Press Go to open" in the accent colour; contact rows grow by one line when carrying it.

DECISIONS.md edit made in place: the line 'Permission "refused permanently": an instant answer without rationale goes to app details; else the next tap does.' replaced by a pointer to the new rule. Entry 16's "optional extra app-store row ... not shown" is unchanged (the store-row setting concerns the row at the end of the apps area for no-match; with matches the row is still not shown, see T58 apps-match shot).
