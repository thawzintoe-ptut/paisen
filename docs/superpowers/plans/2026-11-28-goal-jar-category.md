# Goal Jar Filled by a Category — Implementation Plan

> Executed inline (superpowers:executing-plans). No branch, no worktree, no commits: the user commits.

**Goal:** A jar is filled by a category picked at setup; rows in that category are a third money kind, Saving, that no spending total counts.

**Architecture:** `Direction.Saving` joins Income and Expense (stored by name, no schema change for rows or categories). A seeded "Savings" category has that kind. Every write path that pairs a row with a category files it as Saving when the category is a saving one. The jar stores its category (schema 32, nullable column) and counts Saving rows in it from its start day, plus the old deposits.

**Spec:** `docs/superpowers/specs/2026-11-28-goal-jar-category-design.md`

## Global Constraints

- Released schemas never change; schema 32 is an `AutoMigration(31, 32)` adding nullable `play_goal.categoryId`.
- Saving never counts in any spending total, leftover, usual day, weekly target or report.
- Copy in EN, MY, TH; the user reviews MY and TH.
- Tests: kotlin.test + Turbine, fakes from `core/testing`; no model-only test files; no emulator or simulator runs.
- No commits, no branch.

## Review Focus

1. A slip whose shop rule points at Savings is filed by the importer as Saving, not Expense.
2. Editing a Saving row into Food makes it Expense again, and the other way round.
3. Two open jars with one category: the newest jar takes the rows; an archived jar takes none.
4. A row in Savings dated before the jar started does not fill it.
5. An old jar with deposits and no category keeps its total and still opens.

---

### Task 1: The Saving kind and the Savings category
- `core/util/.../Money.kt`: `enum class Direction { Income, Expense, Saving }`; `sign()` gives Saving the minus.
- Fix every exhaustive `when` the compiler reports (`Transaction.summarise`: Saving counts in neither income nor expense; `iconName`: Saving uses the category icon).
- `Category.seed()`: `+ saving`, `val saving = listOf(Category("savings", "Savings", "account_balance", Direction.Saving, sortOrder = 7))`; seed names in MY/TH where `seedNames` lives.
- `forDirection(Expense)` also returns Saving categories (money out offers Savings); `forDirection(Saving)` returns only them.
- `fun Direction.filedUnder(category: Category?): Direction` — Income stays Income; otherwise Saving when `category?.direction == Saving`, else Expense.
- Tests: `summarise` leaves Saving out (existing Transaction test file if one exists, else the first ViewModel test that totals a day); Home "spent today" leaves a Saving row out (HomeViewModelTest).

### Task 2: Every write path files a saving row as Saving
- Add: the saved row's direction is `kind.filedUnder(chosen category)` (AddViewModel / RecordTransactionUseCase).
- Check slip: `SlipConfirmation` → `ConfirmedSlip.direction = slip.direction.filedUnder(category)`; the rule is saved with that direction.
- Importer: `RuleEngine.ruleFor(..., Expense)` also matches a Saving rule; `file()` files with the rule's direction.
- Edit: `applyEdit` gains `direction`; the edit use case passes `current.direction.filedUnder(new category)`.
- Category delete moving rows to another category: `direction` becomes Expense when the target is not a saving one.
- Tests: AddViewModelTest, ConfirmSlipViewModelTest, SlipImporterTest (rule to Savings files Saving), EditTransactionViewModelTest.

### Task 3: The jar keeps its category
- `PlayGoalEntity.categoryId: String? = null`, `Goal.categoryId: String? = null`, RoomPlayBook both ways, `BackupGoal.categoryId: String? = null` both ways, schema 32 + exported `32.json`.
- Run `./gradlew :data:copyRoomSchemas verifySchemaFrozen`.

### Task 4: The jar counts Saving rows
- `ObserveGoalJarUseCase`: ledger rows with `direction == Saving`, `categoryId == goal.categoryId`, date ≥ `goal.start`, and this goal the newest open one with that category, become `GoalDeposit(id = "row:<id>", source = DepositSource.Ledger, account = null)`; merged with stored deposits before pace, list and this-week.
- `DepositSource.Ledger` added.
- Tests (GoalJarViewModelTest or the use case test): Review Focus 3, 4, 5.

### Task 5: Jar screens
- Editing form: **Fill from** picker of saving categories, defaulting to Savings; `SaveGoalUseCase` stores it.
- Put money in sheet: amount choices stay; steps/openBank go; one button "Save ฿500 to Savings" → records a Saving row (jar's category, today, name = jar name) via the Add write path.
- Jar screen: "Saves to"/"Change"/Where sheet go; a Ledger deposit row has no Take out (it is a ledger row).
- Copy EN/MY/TH; remove unused J03/J04 strings.
- Tests: GoalJarViewModelTest rewritten for the new sheet.

### Task 6: Remove the old account flow
- Importer: drop `jar.goalFor` fill and `noteOwnAccount`; `JarInbox` and its wiring go. Seen accounts stop being written.
- `PlayBook.chooseAccount` and `ObserveOwnAccountsUseCase` go if unused. Tables and columns stay.
- Today nudges (J05) that mention accounts: reword or drop.
- Tests: delete the importer jar tests that no longer apply (BIG: tell the user).

### Task 7: Whole check and review
- `./gradlew check testAndroidHostTest compileTestKotlinIosSimulatorArm64 verifySchemaFrozen lintDebug --continue` → BUILD SUCCESSFUL.
- One fresh reviewer over the diff with the Review Focus list.
