package com.ptut.expense.domain.shared

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SharedUseCasesTest {

    private val repository = RecordingSharedRepository()

    @Test
    fun aPersonBecomesAnOtherGroupNamedAfterThemWithThemAsItsMember() = runTest {
        val id = CreatePersonGroupUseCase(repository)("  Aye  ", personId = "p1", icon = "person")

        assertEquals("new-group", id)
        assertEquals(listOf(Triple("Aye", GroupType.Other, listOf(NewMember("  Aye  ", "p1")))), repository.createdGroups)
        assertEquals(listOf("person"), repository.createdIcons)
    }

    @Test
    fun aPromptPayIdIsSavedForTheGroupAndNullTakesItOff() = runTest {
        val save = SavePromptPayUseCase(repository)

        save("g1", "pp-id")
        save("g1", null)

        assertEquals(listOf("g1" to "pp-id", "g1" to null), repository.promptPays)
    }

    /** Aye, joined with Snow and then Snow with Frost; Bo is joined with someone else. */
    private val joined = SharedSnapshot.Empty.copy(
        people = listOf("aye", "snow", "frost", "bo", "bob").map { Person(it, it) },
        personMatches = listOf(PersonMatch("aye", "snow", same = true), PersonMatch("frost", "snow", same = true), PersonMatch("bo", "bob", same = true)),
        hiddenPeople = mapOf("frost" to 1L, "bo" to 1L),
    )

    @Test
    fun `separating a person says no to every pair behind them and touches no one else`() = runTest {
        repository.snapshot.value = joined

        SeparatePersonUseCase(repository)("frost")

        assertEquals(setOf(setOf("aye", "snow"), setOf("aye", "frost"), setOf("snow", "frost")), repository.savedMatches.map { setOf(it.one, it.other) }.toSet())
        assertEquals(setOf(false), repository.savedMatches.map { it.same }.toSet())
    }

    @Test
    fun `a person hidden under one name shows again under any of them`() = runTest {
        repository.snapshot.value = joined
        val setHidden = SetPersonHiddenUseCase(repository)

        setHidden("aye", hidden = true)
        setHidden("aye", hidden = false)

        assertEquals(listOf("hidePerson aye", "showPeople [frost]"), repository.calls)
    }
}
