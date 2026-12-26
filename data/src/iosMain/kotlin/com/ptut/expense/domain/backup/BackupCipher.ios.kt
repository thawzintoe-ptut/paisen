package com.ptut.expense.domain.backup

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CValuesRef
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import kotlinx.cinterop.value
import platform.CoreCrypto.CCCrypt
import platform.CoreCrypto.CCHmac
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.CCOperation
import platform.CoreCrypto.CCRandomGenerateBytes
import platform.CoreCrypto.kCCAlgorithmAES
import platform.CoreCrypto.kCCBlockSizeAES128
import platform.CoreCrypto.kCCDecrypt
import platform.CoreCrypto.kCCEncrypt
import platform.CoreCrypto.kCCHmacAlgSHA256
import platform.CoreCrypto.kCCOptionPKCS7Padding
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.CoreCrypto.kCCSuccess
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.precomposedStringWithCanonicalMapping
import platform.posix.size_tVar

@OptIn(ExperimentalForeignApi::class)
internal actual fun passwordKey(password: String, salt: ByteArray, rounds: Int, size: Int): ByteArray {
    val key = UByteArray(size)
    val status = CCKeyDerivationPBKDF(
        algorithm = kCCPBKDF2,
        password = password,
        passwordLen = password.encodeToByteArray().size.toULong(),
        salt = salt.asUByteArray().refTo(0),
        saltLen = salt.size.toULong(),
        prf = kCCPRFHmacAlgSHA256,
        rounds = rounds.toUInt(),
        derivedKey = key.refTo(0),
        derivedKeyLen = key.size.toULong(),
    )
    check(status == kCCSuccess) { "PBKDF2 failed: $status" }
    return key.asByteArray()
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray = ByteArray(HMAC_BYTES).also { out ->
    CCHmac(kCCHmacAlgSHA256, key.start(), key.size.toULong(), data.start(), data.size.toULong(), out.refTo(0))
}

internal actual fun aesCbcEncrypt(key: ByteArray, iv: ByteArray, plain: ByteArray): ByteArray = checkNotNull(aesCbc(kCCEncrypt, key, iv, plain)) { "AES failed" }

/** CommonCrypto drops a part block at the end and answers success, where Android refuses it. */
internal actual fun aesCbcDecrypt(key: ByteArray, iv: ByteArray, locked: ByteArray): ByteArray? = if (locked.isEmpty() || locked.size % kCCBlockSizeAES128.toInt() != 0) null else aesCbc(kCCDecrypt, key, iv, locked)

@OptIn(ExperimentalForeignApi::class)
internal actual fun secureRandom(size: Int): ByteArray = ByteArray(size).also { out ->
    val status = CCRandomGenerateBytes(out.refTo(0), size.toULong())
    check(status == kCCSuccess) { "No random bytes: $status" }
}

@OptIn(BetaInteropApi::class)
internal actual fun composed(text: String): String = NSString.create(string = text).precomposedStringWithCanonicalMapping

@OptIn(ExperimentalForeignApi::class)
private fun aesCbc(operation: CCOperation, key: ByteArray, iv: ByteArray, input: ByteArray): ByteArray? = memScoped {
    val out = ByteArray(input.size + kCCBlockSizeAES128.toInt())
    val written = alloc<size_tVar>()
    val status = CCCrypt(
        op = operation,
        alg = kCCAlgorithmAES,
        options = kCCOptionPKCS7Padding,
        key = key.refTo(0),
        keyLength = key.size.toULong(),
        iv = iv.refTo(0),
        dataIn = input.start(),
        dataInLength = input.size.toULong(),
        dataOut = out.refTo(0),
        dataOutAvailable = out.size.toULong(),
        dataOutMoved = written.ptr,
    )
    if (status == kCCSuccess) out.copyOf(written.value.toInt()) else null
}

/** An empty array has no first byte to point at. */
@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.start(): CValuesRef<ByteVar>? = if (isEmpty()) null else refTo(0)

private const val HMAC_BYTES = 32
