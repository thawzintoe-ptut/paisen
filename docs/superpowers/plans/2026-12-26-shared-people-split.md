# Shared tab and Split a bill Implementation Plan

> **For agentic workers:** built natively in one session with superpowers:test-driven-development. Steps use checkbox syntax.

**Goal:** People is one short row, every person has an animal picture, and the usual bill is split without a second sheet.

**Architecture:** One new drawing in `core/ui` turns a name into a picture. `MemberAvatar` takes a name in place of a letter, so all
its callers change with it. The Shared, Split a bill and "who with" screens then share one `PersonFace` cell. No domain, data or sync change.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, kotlin.test, `runComposeUiTest` on iOS. No new library.

**Spec:** `docs/superpowers/specs/2026-12-26-shared-people-split-design.md`

## Global Constraints

- No raw colour, `N.dp`, `TextStyle(` or duration in a feature. Comments two lines at most. No comma in a backtick test name.
- Direction of money in words as well as colour. Settled is a word, not ฿0.00. Two currencies are never summed.
- Nothing copied from Behance. New Burmese or Thai words are drafts; reuse existing copy where it fits.
- Checks after every task: `./gradlew spotlessCheck verifySourceRules verifyFeatureImports verifyNativeNames :core:ui:testAndroidHostTest :feature:shared:testAndroidHostTest`

## Review Focus

1. A blank name, or a member who has gone: still a picture, never a crash. Task 1.
2. " Aye " and "aye": the same picture, since groups spell one person differently. Task 1.
3. One person in two moneys: two faces, each with its own amount. Task 2.
4. A tap on Equally while someone is out: they stay out. Task 3.
5. A split set by hand (Exact): the faces show its parts and a tap does not wipe it. Task 3.

### Task 1: The animal picture

**Files:** Create `core/ui/.../design/AnimalAvatar.kt`, test `core/ui/src/commonTest/.../design/AnimalAvatarTest.kt`. Modify `SkySizes.kt`, `SharedUi.kt`
and every `MemberAvatar` caller with its UI model and mapper.

**Produces:** `internal enum class Animal`, `internal data class AnimalLook(val animal: Animal, val ground: Int)`, `internal fun animalLookFor(name: String): AnimalLook`,
`@Composable fun AnimalAvatar(name: String, modifier: Modifier = Modifier)`, and
`@Composable fun MemberAvatar(name: String, modifier: Modifier = Modifier, size: Dp = SkySizes.rowCircle, ringed: Boolean = false)`; `ringed` marks you where no name stands beside it.

- [x] Tests: pinned looks for five names; case and outer spaces do not matter; blank name has a look; 400 names use every animal (20, at the user's ask)
- [x] Models: `initial`/`label` go; "You" carries the stored member name as `avatarName`. The wheel keeps `Member.initial()`
- [x] The "+9" circle in a group's header stays text

### Task 2: People row and settled pill

**Files:** Create `feature/shared/.../PersonFace.kt`. Modify `SharedView.kt`, `SharedViewModel.kt`, `SharedHomeCopy.kt` (drop `andOthers`), `SharedViewModelTest.kt`.

**Produces:** `@Composable fun PersonFace(name: String, avatarName: String, modifier: Modifier = Modifier, ticked: Boolean = false, faded: Boolean = false, spoken: String = name, below: @Composable ColumnScope.() -> Unit = {})`.

- [x] Test: settled people follow everyone with money open, and nobody is left out
- [x] `otherPeople`, `PEOPLE_SHOWN` and `othersLine` go
- [x] A settled group shows the green "settled up" pill

### Task 3: Split a bill

**Files:** `AddExpenseUiState.kt`, `AddExpenseUiMapper.kt`, `AddExpenseViewModel.kt`, `AddExpenseView.kt`, new `PaidAndSplitCard.kt`, `SharedExpenseCopy.kt` (drop `whoIsIn`, `splitBetween`), their tests.

**Produces:** sealed `QuickSplitUiModel`: `Rows` for a group of two, `Faces(mode, payerAvatar, people)` for three or more; `AddExpenseViewModel.pickMode(mode: SplitMode)`.

- [x] Mapper tests: a person out reads as Equally with no amount; Exact shows its parts and nobody can be toggled; a group of two has rows and no people
- [x] ViewModel tests: Equally keeps who is out; Exact opens Split options; the last person stays in
- [x] Order: group, amount, currency, card, what for, category, date, note, Save

### Task 4: Who is it with

**Files:** `SplitWithViewModel.kt`, `SplitWithSheet.kt`, `SplitWithViewModelTest.kt`.

**Produces:** `SplitGroupUiModel.faces: List<String>`: up to three names of the others in it, never you.

- [x] Test: a group of five gives three faces, without you
- [x] People grid first with "Someone new" as its last circle, then groups

### Task 5: Checks

- [x] `./gradlew testAndroidHostTest` and `:feature:shared:iosSimulatorArm64Test`, every source rule
- [x] Another emulator: Burmese, Thai, English, largest text
- [x] Self-review with clean-code-refactor and codebase-alignment-review
