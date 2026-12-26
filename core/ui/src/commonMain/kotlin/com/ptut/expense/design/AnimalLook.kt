package com.ptut.expense.design

import androidx.compose.ui.graphics.Color

/**
 * The animals a person can be drawn as. The list is part of the rule in [animalLookFor], so one more
 * gives everyone a new picture. None that is an insult in Thai or Burmese, such as a buffalo or a monkey.
 */
internal enum class Animal {
    Cat,
    Bear,
    Fox,
    Rabbit,
    Panda,
    Frog,
    Koala,
    Dog,
    Lion,
    Tiger,
    Elephant,
    Penguin,
    Chick,
    Owl,
    Deer,
    Sheep,
    Hedgehog,
    Giraffe,
    Raccoon,
    Hamster,
}

/** [ground] is a place in [animalGrounds]. */
internal data class AnimalLook(val animal: Animal, val ground: Int)

/** Behind the animal. Far enough apart that two cats in one group still look like two people. */
internal val animalGrounds = listOf(
    Color(0xFFD5D9FF),
    Color(0xFFFFE7AE),
    Color(0xFFCDEBD8),
    Color(0xFFFFD3C9),
    Color(0xFFC6EDF2),
    Color(0xFFFBD3EA),
)

/**
 * A person's picture, worked out from their name. Names sync and pictures do not, so every phone
 * has to reach the same one: change nothing here once it has shipped.
 */
internal fun animalLookFor(name: String): AnimalLook {
    val spread = name.trim().lowercase().fnv1a().mixed()
    val animals = Animal.entries.size.toUInt()
    return AnimalLook(
        animal = Animal.entries[(spread % animals).toInt()],
        ground = (spread / animals % animalGrounds.size.toUInt()).toInt(),
    )
}

private fun String.fnv1a(): UInt = fold(FNV_OFFSET) { hash, letter -> (hash xor letter.code.toUInt()) * FNV_PRIME }

/** Murmur3's last step: without it, names that differ in one letter land on neighbouring pictures. */
private fun UInt.mixed(): UInt {
    val first = (this xor (this shr 16)) * MIX_FIRST
    val second = (first xor (first shr 13)) * MIX_SECOND
    return second xor (second shr 16)
}

private const val FNV_OFFSET = 2_166_136_261u
private const val FNV_PRIME = 16_777_619u
private const val MIX_FIRST = 0x85EBCA6Bu
private const val MIX_SECOND = 0xC2B2AE35u
