# Settings by topic: build plan

**Goal:** Settings is a short list of topics with search and a backup card; each topic opens its own page.
**Architecture:** `SettingsViewModel` builds every page from the same rows as today. The view draws the main list, one topic page or the search
results from that state. One new route carries the topic's name and the row a fix sent the reader for.
**Spec:** `docs/superpowers/specs/2026-12-25-settings-topics-design.md`
**Run by:** the session that wrote it. The user said "Yes, build it" to the spec and its file list.

## Global constraints

- Local `main`, no commit, no branch. Leave `firebase/hosting/` alone. `core/ui`, `domain` and `data` do not change.
- No setting is lost, and none is more than two taps away.
- Touch targets are 48dp or more. No raw `dp`, colour or duration (`verifySourceRules`).
- English, Thai and Burmese for every new word. "Shared group" stays English in Burmese.

## Review focus

- A search typed in Burmese, or in capitals with spaces around it, finds the row.
- A phone with no app lock, no schedule (iPhone) or no Play: the topic line does not mention it.
- A backup made 30 days ago is not due; 31 days ago is. A future export day (clock moved back) is not due.
- A route naming a topic this build no longer has opens Settings, not a blank page.
- The longest Burmese line at 2x text does not overlap the switch or the pill.

## Tasks

- [x] **1. Words.** `SettingsCopy.kt`, `NoteCopy.kt`, `SharedAccountCopy.kt`. The six topic lines are functions that take `null` for what the
      build does not have. Remove the group titles nothing reads any more.
- [x] **2. State.** `SettingsViewModel.kt`, `SettingsFocus.kt`, `SettingsViewModelTest.kt`.
      `SettingsAction` gains `Slips, Notifications, Money, Goals, Safety`. `SettingsUiState` has `groups`, `pages: Map<SettingsAction,
      List<SettingsGroupUiModel>>`, `help`, `backupDue: String?`. `withAccount(row)` puts the account under Language. `backupDue(...)` holds the
      30-day rule. Tests: screen order, each topic's rows, each line, the mark on the topic, the 10-entry and 30-day edges, every action on one page.
- [x] **3. Search.** New `SettingsSearch.kt` and `SettingsSearchTest.kt`: `SettingsUiState.found(query): List<SettingsGroupUiModel>`. Every typed word
      must be in the row's name, value or topic name. Each result group is titled with its topic; Language and the account with "Settings".
- [x] **4. Routes.** `PtutRoute.SettingsTopic(topic, focusRow)`, `SettingsRoutes.kt`, `SettingsGraph.kt`, `UsageScreens.kt`, `SettingsModule.kt`, and
      `SettingsDestinationTest`, `SettingsFocusTest`, `UsageScreensTest`.
- [x] **5. Screens.** `SettingsView.kt`: search field, navy card, rows with lilac circles, topic page, mascot at the foot. iOS UI tests
      `PtutAppTest` and `TouchTargetFloorTest` follow the rows.
- [x] **6. Checks.** All host tests, source checks, `spotlessCheck`, iOS tests for the changed modules, then the emulator in English and Burmese
      at 1x and 2x text. `docs/l10n` lists the new Thai and Burmese.
