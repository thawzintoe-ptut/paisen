package com.ptut.expense.shared

import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.Person
import kotlin.test.Test
import kotlin.test.assertEquals

class NewMembersTest {

    private val mali = Person(id = "p1", name = "Mali", archived = false)

    @Test
    fun `a name still in the field joins the ones picked`() {
        assertEquals(listOf(NewMember("Mali", "p1"), NewMember("Bo")), listOf(NewMember("Mali", "p1")).withTyped(" Bo "))
    }

    @Test
    fun `a name still in the field that is already picked is not added again`() {
        val picked = listOf(NewMember("Mali", "p1"))

        assertEquals(picked, picked.withTyped("mali "))
    }

    @Test
    fun `picking a person takes the place of their typed name`() {
        val chosen = mutableListOf(NewMember("mali"), NewMember("Bo"))

        chosen.toggle(mali)

        assertEquals(listOf(NewMember("Bo"), NewMember("Mali", "p1")), chosen)
    }

    @Test
    fun `picking a person twice takes them out`() {
        val chosen = mutableListOf<NewMember>()

        chosen.toggle(mali)
        chosen.toggle(mali)

        assertEquals(emptyList(), chosen)
    }
}
