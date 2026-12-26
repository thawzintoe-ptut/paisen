package com.ptut.expense.domain.backup

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** PBKDF2 written out: Android's own `PBKDF2WithHmacSHA256` hashes in Java and takes twice as long. */
internal actual fun passwordKey(password: String, salt: ByteArray, rounds: Int, size: Int): ByteArray {
    val mac = hmac(password.encodeToByteArray())
    val blocks = (size + mac.macLength - 1) / mac.macLength
    return (1..blocks).fold(byteArrayOf()) { key, number -> key + mac.block(salt, rounds, number) }.copyOf(size)
}

private fun Mac.block(salt: ByteArray, rounds: Int, number: Int): ByteArray {
    update(salt)
    var last = doFinal(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(number).array())
    val key = last.copyOf()
    repeat(rounds - 1) {
        last = doFinal(last)
        for (index in key.indices) key[index] = (key[index].toInt() xor last[index].toInt()).toByte()
    }
    return key
}

internal actual fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray = hmac(key).doFinal(data)

internal actual fun aesCbcEncrypt(key: ByteArray, iv: ByteArray, plain: ByteArray): ByteArray = aesCbc(Cipher.ENCRYPT_MODE, key, iv).doFinal(plain)

internal actual fun aesCbcDecrypt(key: ByteArray, iv: ByteArray, locked: ByteArray): ByteArray? = try {
    aesCbc(Cipher.DECRYPT_MODE, key, iv).doFinal(locked)
} catch (failure: GeneralSecurityException) {
    null
}

internal actual fun secureRandom(size: Int): ByteArray = ByteArray(size).also(SecureRandom()::nextBytes)

internal actual fun composed(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

private fun hmac(key: ByteArray): Mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, algorithm)) }

// Java's name for PKCS7 at this block size.
private fun aesCbc(mode: Int, key: ByteArray, iv: ByteArray): Cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply { init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv)) }
