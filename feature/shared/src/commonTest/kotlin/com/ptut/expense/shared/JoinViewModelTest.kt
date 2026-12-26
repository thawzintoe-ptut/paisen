package com.ptut.expense.shared

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.shared.GetSyncAccessUseCase
import com.ptut.expense.domain.shared.JoinGroupUseCase
import com.ptut.expense.domain.shared.OpenInviteUseCase
import com.ptut.expense.domain.shared.PreviewInviteUseCase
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

    private fun joinViewModel(sync: FakeSync, toasts: ToastMessages = ToastMessages()) =
        JoinViewModel("ABCDEFGHJ", GetSyncAccessUseCase(sync), OpenInviteUseCase(sync), JoinGroupUseCase(sync), PreviewInviteUseCase(sync), toasts)
}
