package com.ptut.expense.domain.backup

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class RescueFileTest {

    /** Made by `openssl enc`, so a change that its own command could no longer open fails here. */
    @Test
    fun `a locked file is byte for byte what OpenSSL writes`() {
        val file = RescueFile.lock(PLAIN, PASSWORD, "c1225b5bb81be94f".hexToByteArray(), rounds = 1_000)

        assertEquals("53616c7465645f5fc1225b5bb81be94f5e720715c3ae83fe904e68609ac9da9a8464145cbb19ebe24db5e10d3a46a843", file.toHexString())
    }

    @Test
    fun `the same ledger locked twice shares nothing after its first word`() {
        val first = RescueFile.lock(PLAIN, PASSWORD)
        val second = RescueFile.lock(PLAIN, PASSWORD)

        assertContentEquals("Salted__".encodeToByteArray(), first.copyOf(8))
        assertNotEquals(first.drop(8), second.drop(8))
    }

    @Test
    fun `a password another phone cannot type or too short a one locks nothing`() {
        listOf("short", "ရွှေစကားဝှက်").forEach { password ->
            assertFailsWith<IllegalArgumentException>(password) { RescueFile.lock(PLAIN, password) }
        }
    }

    private companion object {
        val PLAIN = "a ledger PaiSeN could not open".encodeToByteArray()
        const val PASSWORD = "correct horse"
    }
}
