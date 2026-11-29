# Goal Jar: Ask at the First Slip — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** "Put money in" opens the money sheet straight away, and the jar's account is asked once, in Check slip, when the first self-transfer slip arrives.

**Architecture:** The importer queues a self-transfer slip with a new `ReviewReason.JarAccount` when an open jar has no account, and notes "slip id → account mask" in app settings (no DB schema change). Check slip reads that note and asks "Is this savings for <jar>?". Yes links the account and fills the jar from the slip; No remembers the mask and the slip goes on as a normal confirm.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, Koin, kotlinx-coroutines, Turbine, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-11-28-goal-jar-first-slip-design.md`

## Global Constraints

- No Room schema change: `./gradlew verifySchemaFrozen` must pass.
- A slip never fills a jar without the user tapping Yes.
- A shop payment never becomes savings: only `ownAccount(...) != null` slips are asked about.
- New copy in EN, MY and TH. MY keeps English terms the existing copy keeps.
- Code comments: two lines max, only a non-obvious why.
- Tests: `kotlin.test` + Turbine, fakes from `core/testing`; no `delay`; no test file for a model or a widget.
- Each commit passes `./gradlew spotlessCheck` and the touched modules' `testAndroidHostTest`.

## Review Focus

1. **A self-transfer while a jar already has an account (another mask)** → filed or queued as today, never asked. Test in Task 2.
2. **A mask the user said No to** → never asked again, even with a new jar. Test in Task 2.
3. **Self-transfer with an unclear amount** → stays `AmountUnclear`, the ask is still noted, and Yes is only enabled once an amount is typed. Tests in Task 2 and Task 3.
4. **The jar was archived between import and Check slip** → no question shows; the slip confirms as a normal one. Test in Task 3.
5. **The same transfer read twice (two pictures)** → the second Yes fills nothing (deposit id `slip:<reference>`). Test in Task 3.

---

### Task 1: The stored pieces — reason, settings, inbox

**Files:**
- Modify: `data/src/commonMain/kotlin/com/ptut/expense/domain/QueuedSlip.kt` (enum `ReviewReason`)
- Modify: `data/src/commonMain/kotlin/com/ptut/expense/domain/settings/AppSettings.kt` (`PlayChoices`, `AppSettings`)
- Modify: `feature/settings/src/androidMain/kotlin/com/ptut/expense/settings/SharedPreferencesAppSettingsStore.kt`
- Modify: `feature/settings/src/iosMain/kotlin/com/ptut/expense/settings/UserDefaultsAppSettingsStore.kt`
- Modify: `data/src/commonMain/kotlin/com/ptut/expense/domain/play/JarInbox.kt`
- Modify: `composeApp/src/commonMain/kotlin/com/ptut/expense/di/AppModule.kt:181`
- Modify: `feature/review/src/commonMain/kotlin/com/ptut/expense/review/ReviewView.kt:221` and `core/locale/.../SlipsCopy.kt` (reason line, so the `when` compiles)
- Test: none of its own (models and stores only, per the team test rule). Task 2 tests the inbox through the importer; Task 3 tests the settings fields through the ViewModel.

**Interfaces:**
- Produces:
  - `ReviewReason.JarAccount` (last entry; stored by name, additive)
  - `PlayChoices.jarAsks: Map<String, String> = emptyMap()` — queued slip id → account mask
  - `PlayChoices.notSavings: Set<String> = emptySet()` — masks the user said No to
  - `AppSettings.askJar(slipId: String, mask: String)`, `AppSettings.forgetJarAsk(slipId: String)`, `AppSettings.markNotSavings(mask: String)`
  - `JarInbox.openJarWithoutAccount(): Goal?` — newest open goal with `savingsAccount == null`
  - `JarInbox.isNotSavings(mask: String): Boolean`
  - `JarInbox.askJar(slipId: String, mask: String)`
  - `JarInbox.None` returns `null` / `false` / `Unit`
  - `PlayBookJarInbox(book: PlayBook, settings: AppSettings)`
  - `SlipsCopy.reasonJarAccount`: EN "Your savings?", MY "စုငွေလား?", TH "เงินออมของคุณ?"

- [ ] **Step 1: Add the enum value, the two `PlayChoices` fields and the three `AppSettings` setters.**
- [ ] **Step 2: Persist both fields on Android and iOS.** Keys `play_jar_asks`, `play_not_savings`. Encode the map as `id=mask` pairs joined by the existing `TIP_SEPARATOR`; reuse `toTipSet()` for the set.
- [ ] **Step 3: Add the three `JarInbox` methods; implement them in `None` and `PlayBookJarInbox`;** pass `get()` for settings in `AppModule.kt:181`.
- [ ] **Step 4: Add the `ReviewReason.JarAccount -> text.reasonJarAccount` branch** and the copy in three languages.
- [ ] **Step 5: Verify.** Run: `./gradlew :data:compileKotlinAndroid :feature:settings:compileKotlinAndroid :feature:settings:compileKotlinIosSimulatorArm64 :composeApp:compileKotlinAndroid verifySchemaFrozen spotlessCheck` → BUILD SUCCESSFUL.
- [ ] **Step 6: Commit** `feat: store the jar question for a slip and the accounts that are not savings`

---

### Task 2: The importer asks instead of filing

**Files:**
- Modify: `core/importer/src/commonMain/kotlin/com/ptut/expense/importer/SlipImporter.kt:300-312`
- Modify: `core/testing/.../FakePlayBook.kt` only if a fake `JarInbox` is needed; otherwise a local fake in the test
- Test: `core/importer/src/commonTest/kotlin/com/ptut/expense/importer/SlipImporterTest.kt`

**Interfaces:**
- Consumes: Task 1's `JarInbox` methods and `ReviewReason.JarAccount`.
- Produces: a queued row with `reason = JarAccount` and `jarAsks[slipId] = mask`.

Rule, after `noteOwnAccount`: let `asked = ownAccount != null && jar.goalFor(ownAccount) == null && !jar.isNotSavings(ownAccount) && jar.openJarWithoutAccount() != null`. When `asked`, call `jar.askJar(candidate.id, ownAccount)`. Then:
- `Complete` with an unclear amount → `AmountUnclear` (unchanged).
- `Complete` and `asked` → `queue(..., ReviewReason.JarAccount, direction)`.
- `Partial` → `AmountUnclear` (unchanged).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun aSelfTransferWithAJarThatHasNoAccountWaitsInCheckSlip()
// jar goal with savingsAccount = null; K PLUS self-transfer to ••4821, ฿500
// assert: queue has one slip with reason JarAccount, ledger has no row,
//         settings.choices.value.play.jarAsks == mapOf(<candidate id> to "••4821")

@Test fun aSelfTransferIsNotAskedAboutWhenEveryOpenJarHasAnAccount()
// jar with savingsAccount = "••9999"; self-transfer to ••4821
// assert: no JarAccount row; jarAsks empty

@Test fun anAccountTheReaderSaidIsNotSavingsIsNeverAskedAgain()
// notSavings = setOf("••4821"), jar with no account; self-transfer to ••4821
// assert: no JarAccount row; jarAsks empty

@Test fun aSelfTransferWithAnUnclearAmountStaysAmountUnclearButIsStillNoted()
// low-confidence amount; jar with no account
// assert: reason AmountUnclear; jarAsks contains the slip id
```

- [ ] **Step 2: Run** `./gradlew :core:importer:testAndroidHostTest --tests '*SlipImporterTest*'` → the 4 new tests FAIL.
- [ ] **Step 3: Implement the rule above in `importOne`.**
- [ ] **Step 4: Run the same command** → all PASS, older jar tests (fill by account) still PASS.
- [ ] **Step 5: Commit** `feat: a self-transfer asks about the jar before it is filed`

---

### Task 3: Check slip asks "Is this savings for <jar>?"

**Files:**
- Create: `domain/src/commonMain/kotlin/com/ptut/expense/domain/play/JarAskUseCases.kt`
- Modify: `feature/review/src/commonMain/kotlin/com/ptut/expense/confirm/ConfirmSlipViewModel.kt`
- Modify: `feature/review/src/commonMain/kotlin/com/ptut/expense/confirm/ConfirmSlipUiState.kt`
- Modify: `feature/review/src/commonMain/kotlin/com/ptut/expense/confirm/ConfirmSlipView.kt`
- Modify: `composeApp/src/commonMain/kotlin/com/ptut/expense/di/RecordModule.kt:68`
- Modify: `core/locale/src/commonMain/kotlin/com/ptut/expense/locale/SlipsCopy.kt`
- Test: `feature/review/src/commonTest/kotlin/com/ptut/expense/confirm/ConfirmSlipViewModelTest.kt`

**Interfaces:**
- Consumes: Task 1's settings fields and setters; `PlayBook.chooseAccount`, `PlayBook.deposit`; `SlipImporter.discard`.
- Produces (in `JarAskUseCases.kt`):
  - `data class JarAsk(val goal: Goal, val mask: String)`
  - `class ObserveJarAskUseCase(book: PlayBook, settings: AppSettings) { operator fun invoke(slipId: String): Flow<JarAsk?> }` — null when no note, or the newest open jar with no account is gone
  - `class PutSlipInJarUseCase(book: PlayBook, settings: AppSettings, importer: SlipImporter, clock: Clock) { suspend operator fun invoke(slip: QueuedSlip, ask: JarAsk, amount: Satang): Result<Boolean> }` — `chooseAccount(goal.id, mask)`, then `deposit(GoalDeposit(id = "slip:${slip.note}", source = Slip, account = mask, day = slip date in Home.zone))`, then `importer.discard(slip.id)`, then `forgetJarAsk`. Returns the deposit's `Boolean`.
  - `class NotSavingsUseCase(settings: AppSettings) { operator fun invoke(slipId: String, mask: String) }` — `markNotSavings(mask)` + `forgetJarAsk(slipId)`
- ViewModel:
  - new constructor params `observeJarAsk: ObserveJarAskUseCase`, `putSlipInJar: PutSlipInJarUseCase`, `notSavings: NotSavingsUseCase` (no defaults needed if RecordModule passes them; give defaults only if other call sites break)
  - `ConfirmSlipUiState.jarQuestion: JarQuestionUiModel?`
  - `data class JarQuestionUiModel(val question: String, val yes: String, val no: String, val canSayYes: Boolean)`
  - `fun putInJar()` — on success closes the screen like `save()` does and shows a toast
  - `fun notSavings()` — clears `jarQuestion`; the rest of the screen stays as a normal confirm
- Copy (`SlipsCopy`):
  - `jarQuestion: (amount: String, mask: String, jar: String) -> String` — EN "$amount to your account $mask. Is this savings for $jar?"
  - `jarYes` EN "Yes, put it in the jar"; `jarNo` EN "No, it's not savings"; `jarFilled: (jar: String) -> String` EN "Added to $jar"
  - MY and TH versions; flag them for the user's review in the commit body.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun aSlipWithAJarAskShowsTheQuestionWithTheJarAndAccount()
// queued JarAccount slip ฿500, settings jarAsks {id -> "••4821"}, open jar "New phone" with no account
// assert jarQuestion.question == "฿500 to your account ••4821. Is this savings for New phone?"

@Test fun yesLinksTheAccountAndFillsTheJarFromTheSlip()
// after putInJar(): book goal.savingsAccount == "••4821";
// one deposit id "slip:<ref>", source Slip, amount 500_00; queue empty; jarAsks empty

@Test fun noRemembersTheAccountAndLeavesANormalConfirm()
// after notSavings(): jarQuestion == null; settings notSavings == setOf("••4821"); slip still in queue

@Test fun anArchivedJarShowsNoQuestion()
// jar archived after the ask was noted → jarQuestion == null

@Test fun yesWaitsForAnAmountWhenTheSlipsAmountDidNotRead()
// AmountUnclear slip with amount null + ask → canSayYes == false; after type(500) → true

@Test fun aSecondPictureOfTheSameTransferFillsNothing()
// deposit "slip:<ref>" already present → putInJar() leaves deposits at one
```

- [ ] **Step 2: Run** `./gradlew :feature:review:testAndroidHostTest --tests '*ConfirmSlipViewModelTest*'` → new tests FAIL.
- [ ] **Step 3: Implement the use cases, the ViewModel state and actions, and wire them in `RecordModule.kt:68`.**
- [ ] **Step 4: Show the question in `ConfirmSlipView.kt`** above the category picker, styled like the debt-match question (`DebtMatchUiModel`), two buttons.
- [ ] **Step 5: Run** the test command → PASS; then `./gradlew :composeApp:compileKotlinAndroid spotlessCheck` → BUILD SUCCESSFUL.
- [ ] **Step 6: Commit** `feat: Check slip asks if a transfer to your own account is savings for the jar`

---

### Task 4: "Put money in" skips "Where do you save?"

**Files:**
- Modify: `feature/play/src/commonMain/kotlin/com/ptut/expense/play/GoalJarViewModel.kt:327` and `putInSheet` (`:380-405`)
- Modify: `core/locale/src/commonMain/kotlin/com/ptut/expense/locale/PlayExtrasCopy.kt`
- Test: `feature/play/src/commonTest/kotlin/com/ptut/expense/play/GoalJarViewModelTest.kt`

**Interfaces:**
- Consumes: nothing new.
- Produces: `Sheet.PutIn -> putInSheet(amount)` always. For `savingsAccount == null`:
  - `steps = listOf(text.putInStepMoveAny(amount), text.putInStepAskLater)`
  - `openBank = text.putInOpenBank`
  - `moved = text.putInSetAside`
- Copy (`PlayExtrasCopy`), EN:
  - `putInStepMoveAny: (amount) -> "Move $amount to your savings in K PLUS."`
  - `putInStepAskLater = "When the slip comes in, PaiSeN asks if it's for this jar."`
  - `putInSetAside = "I put it aside as cash"`
  - MY and TH versions.
- Unchanged: a cash jar (`CASH_ACCOUNT`) and a linked jar keep today's steps. "Change" still opens `Where`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun putMoneyInOnAJarWithNoAccountOpensTheMoneySheetNotWhereYouSave()
// goal savingsAccount null; openPutIn() → sheet is PutMoneyIn,
// steps == listOf("Move ฿500 to your savings in K PLUS.", "When the slip comes in, PaiSeN asks if it's for this jar."),
// openBank == "Open K PLUS", moved == "I put it aside as cash"

@Test fun settingMoneyAsideOnAJarWithNoAccountRecordsItAndKeepsTheAccountUnset()
// moved() → one Said deposit; goal.savingsAccount still null

@Test fun changeStillOpensWhereDoYouSave()
// changeAccount() → sheet is WhereDoYouSave
```

- [ ] **Step 2: Run** `./gradlew :feature:play:testAndroidHostTest --tests '*GoalJarViewModelTest*'` → new tests FAIL; update any existing test that expected `WhereDoYouSave` on first Put money in (that behaviour is now removed by design).
- [ ] **Step 3: Implement** the `when` change and the null-account branch of `putInSheet`; add the copy.
- [ ] **Step 4: Run** the test command → PASS.
- [ ] **Step 5: Commit** `feat: put money in opens the money sheet first; the account is asked at the slip`

---

### Task 5: Whole check

- [ ] **Step 1: Run** `./gradlew check testAndroidHostTest compileTestKotlinIosSimulatorArm64 verifySchemaFrozen verifySourceRules lintDebug` → BUILD SUCCESSFUL, 0 test failures. No emulator or iOS simulator run.
- [ ] **Step 2: Note what was not checked:** the flow on a phone with a real K PLUS slip; the Burmese and Thai copy.
