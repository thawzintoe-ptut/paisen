package com.ptut.expense.shared

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.shared.GetSyncAccessUseCase
import com.ptut.expense.domain.shared.JoinGroupUseCase
import com.ptut.expense.domain.shared.OpenInviteUseCase
import com.ptut.expense.domain.shared.PreviewInviteUseCase
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageValue
import com.ptut.expense.sync.JoinChoice
import com.ptut.expense.sync.JoinException
import com.ptut.expense.ui.ToastMessages
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class JoinViewModelTest : ViewModelTest() {

    @Test
    fun `an invite in a build without sync says there is nothing to join and asks no sign-in`() = runTest {
        val viewModel = JoinViewModel("ABCDEFGHJ", GetSyncAccessUseCase(), OpenInviteUseCase(), JoinGroupUseCase())

        viewModel.retry()
        viewModel.pick(memberId = null)
        runCurrent()

        assertEquals(JoinUiState.Unavailable, viewModel.uiState.value)
    }

    @Test
    fun `a signed-in phone sees the group's names and joins as the one it picks`() = runTest {
        val sync = FakeSync()
        val toasts = ToastMessages()
        val viewModel = joinViewModel(sync, toasts)
        runCurrent()

        val choose = assertIs<JoinUiState.Choose>(viewModel.uiState.value)
        assertEquals(listOf(JoinNameUiModel("m2", "Aye")), choose.names)

        viewModel.pick("m2")
        runCurrent()

        assertEquals(listOf<String?>("m2"), sync.joins)
        assertEquals(JoinUiState.Done("g1"), viewModel.uiState.value)
        assertEquals("You joined ${choose.groupName}", toasts.messages.first().text)
    }

    @Test
    fun `two names alike on an invite are told apart by id as the group tells them apart`() = runTest {
        val sync = FakeSync().apply { choice = Result.success(JoinChoice("g1", "Trip", names = listOf("thaw2" to "Thaw", "aye" to "Aye", "thaw1" to "Thaw"))) }
        val viewModel = joinViewModel(sync)
        runCurrent()

        val names = assertIs<JoinUiState.Choose>(viewModel.uiState.value).names
        assertEquals(mapOf("thaw2" to "Thaw (2)", "aye" to "Aye", "thaw1" to "Thaw"), names.associate { it.memberId to it.name })
        assertEquals(listOf("Thaw", "Aye", "Thaw"), names.map { it.avatarName })
    }

    @Test
    fun `two fast taps on a name claim it once`() = runTest {
        val sync = FakeSync().apply { joinGate = CompletableDeferred() }
        val viewModel = joinViewModel(sync)
        runCurrent()

        viewModel.pick("m2")
        viewModel.pick("m2")
        runCurrent()
        sync.joinGate?.complete(Unit)
        runCurrent()

        assertEquals(listOf<String?>("m2"), sync.joins)
    }

    @Test
    fun `a signed-out phone asks to sign in and opens the invite once it has`() = runTest {
        val sync = FakeSync(signedIn = false)
        val viewModel = joinViewModel(sync)
        runCurrent()
        assertEquals(JoinUiState.NeedsSignIn(), viewModel.uiState.value)

        sync.signedInNow.value = true
        runCurrent()

        assertIs<JoinUiState.Choose>(viewModel.uiState.value)
    }

    @Test
    fun `a signed-out phone sees the group's name when the invite has a preview`() = runTest {
        val sync = FakeSync(signedIn = false).apply { preview = "Trip" }
        val viewModel = joinViewModel(sync)
        runCurrent()

        assertEquals(JoinUiState.NeedsSignIn("Trip"), viewModel.uiState.value)
    }

    @Test
    fun `an invite that cannot open says why and joins nothing`() = runTest {
        val sync = FakeSync().apply { choice = Result.failure(JoinException("This invite has expired.")) }
        val viewModel = joinViewModel(sync)
        runCurrent()

        assertIs<JoinUiState.Failed>(viewModel.uiState.value)
        viewModel.pick("m2")
        runCurrent()
        assertEquals(emptyList(), sync.joins)
    }

    @Test
    fun `joining by invite is counted and opening a group already joined is not`() = runTest {
        val usage = CountedUsage()
        val joining = joinViewModel(FakeSync(), usage = usage)
        runCurrent()
        joining.pick("m2")
        runCurrent()

        val mine = JoinChoice("g1", "Trip", names = emptyList(), mine = "m2" to "Aye")
        val already = joinViewModel(FakeSync().apply { choice = Result.success(mine) }, usage = usage)
        runCurrent()
        already.openGroup()
        runCurrent()

        assertEquals(JoinUiState.Done("g1"), already.uiState.value)
        assertEquals(listOf(UsageEvent.GroupJoined to emptyMap<UsageKey, UsageValue>()), usage.events)
    }

    /** The server took the name and only the download after it failed, so opening the invite again finds me in the group. */
    @Test
    fun `a join that went through but failed to download is counted when the invite opens again`() = runTest {
        val usage = CountedUsage()
        val sync = FakeSync().apply { joinFailure = JoinException("No connection.") }
        val joining = joinViewModel(sync, usage = usage)
        runCurrent()
        joining.pick("m2")
        runCurrent()
        assertIs<JoinUiState.Failed>(joining.uiState.value)
        assertEquals(emptyList(), usage.events)

        sync.joinFailure = null
        sync.choice = Result.success(JoinChoice("g1", "Trip", names = emptyList(), mine = "m2" to "Aye"))
        joining.retry()
        runCurrent()
        joining.openGroup()
        runCurrent()

        assertEquals(JoinUiState.Done("g1"), joining.uiState.value)
        assertEquals(listOf(UsageEvent.GroupJoined to emptyMap<UsageKey, UsageValue>()), usage.events)
    }

    @Test
    fun `a join the group refused is counted once the next one goes through`() = runTest {
        val usage = CountedUsage()
        val sync = FakeSync().apply { joinFailure = JoinException("Someone took that name.") }
        val joining = joinViewModel(sync, usage = usage)
        runCurrent()
        joining.pick("m2")
        runCurrent()

        sync.joinFailure = null
        joining.retry()
        runCurrent()
        assertEquals(emptyList(), usage.events)
        joining.pick("m2")
        runCurrent()

        assertEquals(1, usage.events.size)
    }

    private fun joinViewModel(sync: FakeSync, toasts: ToastMessages = ToastMessages(), usage: UsageLog = UsageLog.None) =
        JoinViewModel("ABCDEFGHJ", GetSyncAccessUseCase(sync), OpenInviteUseCase(sync), JoinGroupUseCase(sync), PreviewInviteUseCase(sync), toasts, usage = usage)
}
