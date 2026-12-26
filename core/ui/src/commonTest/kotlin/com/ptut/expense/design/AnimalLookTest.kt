package com.ptut.expense.design

import kotlin.test.Test
import kotlin.test.assertEquals

class AnimalLookTest {

    /** Every phone works the picture out for itself, so a new rule would give friends new faces. */
    @Test
    fun `a name has the same picture on every phone`() {
        assertEquals(PINNED, PINNED.mapValues { (name, _) -> animalLookFor(name) })
    }

    @Test
    fun `case and the spaces around a name do not change the picture`() {
        assertEquals(animalLookFor("Aye"), animalLookFor(" aye "))
    }

    @Test
    fun `every animal and every ground is given to someone`() {
        val looks = (1..400).map { animalLookFor("Person $it") }

        assertEquals(Animal.entries.toSet(), looks.map { it.animal }.toSet())
        assertEquals(animalGrounds.indices.toSet(), looks.map { it.ground }.toSet())
    }
}

private val PINNED = mapOf(
    "Ko Ko" to AnimalLook(Animal.Elephant, ground = 1),
    "Aye" to AnimalLook(Animal.Chick, ground = 4),
    "မြတ်" to AnimalLook(Animal.Bear, ground = 0),
    "สมชาย" to AnimalLook(Animal.Giraffe, ground = 1),
    "" to AnimalLook(Animal.Rabbit, ground = 4),
)
