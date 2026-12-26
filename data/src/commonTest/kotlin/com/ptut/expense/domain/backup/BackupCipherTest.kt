package com.ptut.expense.domain.backup

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** Published answers, so both platforms' own crypto is held to the same numbers. */
class BackupCipherTest {

    @Test
    fun `the password key matches RFC 7914`() {
        assertEquals("55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc", passwordKey("passwd", "salt".encodeToByteArray(), 1).toHexString())
        assertEquals("4ddcd8f60b98be21830cee5ef22701f9641a4418d04c0414aeff08876b34ab56", passwordKey("Password", "NaCl".encodeToByteArray(), 80_000).toHexString())
    }

    @Test
    fun `a key longer than one hash matches RFC 7914`() {
        val key = passwordKey("passwd", "salt".encodeToByteArray(), 1, size = 64).toHexString()

        assertEquals("55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783", key)
        assertEquals(key.take(96), passwordKey("passwd", "salt".encodeToByteArray(), 1, size = 48).toHexString())
    }

    @Test
    fun `the check matches RFC 4231`() {
        val check = hmacSha256("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray())

        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", check.toHexString())
    }

    /** F.2.5's first block, then the padding block OpenSSL adds to it. */
    @Test
    fun `the cipher matches NIST SP 800-38A`() {
        val key = "603deb1015ca71be2b73aef0857d77811f352c073b6108d72d9810a30914dff4".hexToByteArray()
        val iv = ByteArray(16) { it.toByte() }
        val plain = "6bc1bee22e409f96e93d7e117393172a".hexToByteArray()

        val locked = aesCbcEncrypt(key, iv, plain)

        assertEquals("f58c4c04d6e5f1ba779eabfb5f7bfbd6485a5c81519cf378fa36d42b8547edc0", locked.toHexString())
        assertContentEquals(plain, aesCbcDecrypt(key, iv, locked))
    }

    @Test
    fun `bytes that were never locked do not open`() {
        assertNull(aesCbcDecrypt(ByteArray(32), ByteArray(16), ByteArray(15)))
    }

    @Test
    fun `random bytes are the length asked for and not the same twice`() {
        assertEquals(16, secureRandom(16).size)
        assertNotEquals(secureRandom(16).toHexString(), secureRandom(16).toHexString())
    }

    @Test
    fun `a letter and its accent typed apart are one letter`() {
        assertEquals("Caf\u00e9", composed("Cafe\u0301"))
    }
}
