package com.ptut.expense.domain.backup

/** The phone's own crypto, one block at a time. [SealedBackup] and [RescueFile] decide how they fit together. */

/** PBKDF2 with HMAC-SHA256 over the password's UTF-8 bytes. Every 32 bytes of [size] take all the [rounds] again. [password] is not empty. */
internal expect fun passwordKey(password: String, salt: ByteArray, rounds: Int, size: Int = 32): ByteArray

internal expect fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray

/** AES-256 in CBC mode with PKCS7 padding. */
internal expect fun aesCbcEncrypt(key: ByteArray, iv: ByteArray, plain: ByteArray): ByteArray

/** Null when the bytes do not decrypt. Check the HMAC first: this alone does not notice every change. */
internal expect fun aesCbcDecrypt(key: ByteArray, iv: ByteArray, locked: ByteArray): ByteArray?

internal expect fun secureRandom(size: Int): ByteArray

/** Unicode NFC, so one password typed on two keyboards is one password. */
internal expect fun composed(text: String): String
