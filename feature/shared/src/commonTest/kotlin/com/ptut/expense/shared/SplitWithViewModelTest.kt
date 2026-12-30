package com.ptut.expense.shared

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.shared.CreateGroupUseCase
import com.ptut.expense.domain.shared.CreatePersonGroupUseCase
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.Person
import com.ptut.expense.domain.shared.SharedSnapshot
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SplitWithViewModelTest : ViewModelTest() {

    /** "Tom": the group of two that a first bill with Tom made. */
    private val withTom = flat12.copy(
        id = "tom",
        name = "Tom",
        type = GroupType.Other,
        members = listOf(
            Member(id = "me", groupId = "tom", name = "Ko Ko", personId = null),
            Member(id = "tom-member", groupId = "tom", name = "Tom", personId = "p-tom"),
        ),
    )

    @Test
    fun `a name typed again opens the group you already share`() = runTest {
        val repository = FakeSharedRepository()
        repository.snapshot.value = SharedSnapshot(
            groups = listOf(withTom, flat12),
            people = listOf(Person(id = "p-tom", name = "Tom")),
            expenseVersions = emptyList(),
            payments = emptyList(),
            links = emptyMap(),
        )
        val viewModel = viewModel(repository)
        val opened = mutableListOf<String>()

        viewModel.splitWithNew(listOf(NewMember("tom")), name = "tom") { opened += it }
        viewModel.splitWithNew(listOf(NewMember("Tom", personId = "p-tom")), name = "Tom") { opened += it }
        runCurrent()

        assertEquals(listOf("tom", "tom"), opened)
    }

    /** Tom typed here has a group of two; the Tom one account claims in two groups of two is offered once. */
    @Test
    fun `an account is offered once however many groups of two it is in`() = runTest {
        val claimed = withTom.members.last().copy(personId = null, claimedByUid = "uid-1")
        val second = withTom.copy(id = "tom2", meMemberId = "me9", members = listOf(withTom.members.first().copy(id = "me9", groupId = "tom2"), claimed.copy(id = "tom-again", groupId = "tom2")))
        val repository = FakeSharedRepository()
        repository.snapshot.value = repository.snapshot.value.copy(groups = listOf(withTom.copy(members = listOf(withTom.members.first(), claimed)), second))
        val viewModel = viewModel(repository)
        runCurrent()

        assertEquals(listOf("Tom"), viewModel.uiState.value.people.map { it.name })
    }

    @Test
    fun `two people to split with who start alike take two letters`() = runTest {
        val repository = FakeSharedRepository()
        repository.snapshot.value = repository.snapshot.value.copy(groups = listOf(withTom), people = listOf(Person(id = "p-tom", name = "Tom"), Person(id = "p-tim", name = "Tim")))

        assertEquals(mapOf("Tom" to "To", "Tim" to "Ti"), viewModel(repository).uiState.value.people.associate { it.name to it.face.letters })
    }

    @Test
    fun `a group shows up to three of the others and never you`() = runTest {
        val names = listOf("Aye", "Mali", "Ken", "Nok")
        val five = flat12.copy(members = flat12.members.filter { it.id == "me" } + names.map { Member(id = it.lowercase(), groupId = "g1", name = it, personId = null) })
        val viewModel = viewModel(FakeSharedRepository(five))

        assertEquals(listOf("Aye", "Mali", "Ken"), viewModel.uiState.value.groups.single().faces.map { it.name })
    }

    private fun TestScope.viewModel(repository: FakeSharedRepository): SplitWithViewModel {
        val viewModel = SplitWithViewModel(
            observeSnapshot = ObserveSharedSnapshotUseCase(repository),
            createGroup = CreateGroupUseCase(repository),
            createPersonGroup = CreatePersonGroupUseCase(repository),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }
}
