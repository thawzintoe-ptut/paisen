package com.ptut.expense.domain.backup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SealedBackupTest {

    private val plain = LedgerBackup.encode(LedgerBackup(format = LedgerBackup.FORMAT, exportedAtEpochMillis = 0, transactions = emptyList()))

    @Test
    fun `a locked file opens with its password`() {
        assertEquals(plain, sealed(lock()).open(PASSWORD))
    }

    @Test
    fun `a wrong password opens nothing`() {
        val file = sealed(lock())

        assertNull(file.open("correct horsf"))
        assertNull(file.open(""))
    }

    /** Made with Python and OpenSSL, not by this app, so a change to the file shape on either platform fails here. */
    @Test
    fun `a file made outside the app opens on both platforms`() {
        val file = sealed(MADE_OUTSIDE)

        assertEquals("""{"format":9,"exportedAtEpochMillis":0,"transactions":[],"homeCurrency":"THB"}""", file.open("Café รหัสผ่าน ရွှေ"))
    }

    @Test
    fun `an accent typed as its own letter is the same password`() {
        assertNotNull(sealed(MADE_OUTSIDE).open("Cafe\u0301 รหัสผ่าน ရွှေ"))
    }

    @Test
    fun `half an emoji left by a cut note does not stop the lock`() {
        val cut = "note \uD83D"

        assertEquals(cut.encodeToByteArray().decodeToString(), sealed(lock(cut)).open(PASSWORD))
    }

    @Test
    fun `nothing of the ledger shows outside the locked part`() {
        val ledger = """{"format":9,"exportedAtEpochMillis":1234567,"transactions":[],"homeCurrency":"THB"}"""

        val file = lock(ledger)

        assertFalse("1234567" in file)
        assertFalse("THB" in file)
    }

    @Test
    fun `two files with one password share nothing a reader could match`() {
        val first = MAC.find(lock())?.value
        val second = MAC.find(lock())?.value

        assertNotNull(first)
        assertNotEquals(first, second)
    }

    @Test
    fun `a changed file does not open`() {
        listOf(
            "\"rounds\":100000" to "\"rounds\":100001",
            "\"salt\":\"AAEC" to "\"salt\":\"AQEC",
            "\"iv\":\"EBES" to "\"iv\":\"ERES",
            "\"data\":\"dYOc" to "\"data\":\"AYOc",
            "\"mac\":\"B8ZS" to "\"mac\":\"A8ZS",
        ).forEach { (was, now) ->
            assertNull(sealed(MADE_OUTSIDE.replaceOnce(was, now)).open("Café รหัสผ่าน ရွှေ"), "opened with $now")
        }
    }

    /** A made-up number of rounds would hold the phone for hours, so it is refused before any work. */
    @Test
    fun `a file asking for a silly amount of work is refused`() {
        listOf("99999", "2000001", "999999999", "-1").forEach { rounds ->
            assertEquals(BackupProblem.NotReadable, refused(MADE_OUTSIDE.replaceOnce("\"rounds\":100000", "\"rounds\":$rounds")), rounds)
        }
    }

    @Test
    fun `a locked part with pieces missing or cut short is refused`() {
        assertEquals(BackupProblem.NotReadable, refused(MADE_OUTSIDE.replaceOnce("\"kdf\":\"PBKDF2-HMAC-SHA256\"", "\"kdf\":\"none\"")))
        assertEquals(BackupProblem.NotReadable, refused(MADE_OUTSIDE.replaceOnce("AAECAwQFBgcICQoLDA0ODw==", "AAEC")))
        assertEquals(BackupProblem.NotReadable, refused(MADE_OUTSIDE.replaceOnce("AAECAwQFBgcICQoLDA0ODw==", "not base64!")))
        assertEquals(BackupProblem.NotReadable, refused(MADE_OUTSIDE.replaceOnce("\"salt\":\"AAECAwQFBgcICQoLDA0ODw==\",", "")))
    }

    @Test
    fun `a lock from a later app says to update`() {
        assertEquals(BackupProblem.OtherVersion(SealedBackup.FORMAT), refused(MADE_OUTSIDE.replaceOnce("\"v\":1", "\"v\":2")))
    }

    /** Builds up to 1.4.1 know nothing of locks: they read the file as a plain one, and its format as newer than theirs. */
    @Test
    fun `an app from before locks reads the file as a newer version`() {
        val refusal = assertFailsWith<BackupUnreadable> { LedgerBackup.decode(lock()) }

        assertEquals(BackupProblem.OtherVersion(SealedBackup.FORMAT), refusal.problem)
    }

    @Test
    fun `a file with no lock is not one`() {
        assertNull(SealedBackup.of(plain))
        assertNull(SealedBackup.of("not json"))
        assertNull(SealedBackup.of("""{"hello":"world"}"""))
        assertNull(SealedBackup.of(MADE_OUTSIDE.dropLast(40)))
    }

    @Test
    fun `a new password is eight characters typed the same twice`() {
        assertTrue(SealedBackup.accepts("correct horse", "correct horse"))
        assertTrue(SealedBackup.accepts("12345678", "12345678"))
        assertFalse(SealedBackup.accepts("1234567", "1234567"))
        assertFalse(SealedBackup.accepts("correct horse", "correct Horse"))
        assertFalse(SealedBackup.accepts("", ""))
    }

    @Test
    fun `a new password keeps to letters every phone can type`() {
        assertFalse(SealedBackup.accepts("รหัสผ่านยาว", "รหัสผ่านยาว"))
        assertFalse(SealedBackup.accepts("ရွှေငွေစာရင်း", "ရွှေငွေစာရင်း"))
        assertTrue(SealedBackup.typable("aZ09 ~!@#"))
    }

    @Test
    fun `a password under eight characters locks nothing`() {
        assertFailsWith<IllegalArgumentException> { SealedBackup.seal(plain, "1234567") }
    }

    private fun lock(text: String = plain): String = SealedBackup.seal(text, PASSWORD, rounds = 100_000)

    private fun sealed(text: String): SealedLedger = assertNotNull(SealedBackup.of(text))

    private fun refused(text: String): BackupProblem = assertFailsWith<BackupUnreadable> { SealedBackup.of(text) }.problem

    private fun String.replaceOnce(was: String, now: String): String {
        check(was in this) { "$was is not in the file" }
        return replaceFirst(was, now)
    }

    private companion object {
        const val PASSWORD = "correct horse"
        val MAC = Regex("\"mac\":\"[^\"]+\"")

        const val MADE_OUTSIDE = """{"format":10,"exportedAtEpochMillis":0,"transactions":[],"sealed":{"v":1,"kdf":"PBKDF2-HMAC-SHA256",""" +
            """"rounds":100000,"salt":"AAECAwQFBgcICQoLDA0ODw==","iv":"EBESExQVFhcYGRobHB0eHw==",""" +
            """"data":"dYOcylDwP9rbOzzK8kPq3cFm7Ej+TUNvIPjr+AWY5Ksrc9fkF+65syQ7m8EzJX9LCCPPxvwUCbY5Lb+AOByShL1drBg4IWszrOlqy+UNkv4=",""" +
            """"mac":"B8ZSP9w0lzX9o9i+41zPj2cB9c8hgiznB+oQbGAItww="}}"""
    }
}
