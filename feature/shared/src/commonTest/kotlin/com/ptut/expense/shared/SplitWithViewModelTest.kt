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
        val viewModel = SplitWithViewModel(
            observeSnapshot = ObserveSharedSnapshotUseCase(repository),
            createGroup = CreateGroupUseCase(repository),
            createPersonGroup = CreatePersonGroupUseCase(repository),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val opened = mutableListOf<String>()

        viewModel.splitWithNew(listOf(NewMember("tom")), name = "tom") { opened += it }
        viewModel.splitWithNew(listOf(NewMember("Tom", personId = "p-tom")), name = "Tom") { opened += it }
        runCurrent()

        assertEquals(listOf("tom", "tom"), opened)
    }
}
