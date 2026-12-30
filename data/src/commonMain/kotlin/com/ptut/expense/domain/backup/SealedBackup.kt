package com.ptut.expense.domain.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64

/**
 * A ledger file locked with a password. The text inside is what [LedgerBackup.encode] wrote.
 *
 * The password makes a slow key, and that key makes two more: one for AES-256-CBC, one for an HMAC over
 * every other field. The HMAC is checked first, so a wrong password and a changed file both open nothing.
 */
object SealedBackup {

    /** The outer file's format. Builds that know no locks read it as a newer version and say to update. */
    const val FORMAT: Int = 10

    const val MIN_PASSWORD: Int = 8

    /** Typed twice, since a slip in the one that locks the file is found only when the file is needed. */
    fun accepts(password: String, again: String): Boolean = password.length >= MIN_PASSWORD && typable(password) && password == again

    /** iPhone's password keyboard has no Thai or Burmese, so a password with either could never be typed there. */
    fun typable(password: String): Boolean = password.all { it in ' '..'~' }

    /** Slow on purpose, so guessing is slow too. It is written in the file, so a later app can raise it. */
    const val ROUNDS: Int = 600_000

    /** @param password [MIN_PASSWORD] characters or more. */
    fun seal(plain: String, password: String, rounds: Int = ROUNDS): String {
        require(password.length >= MIN_PASSWORD) { "The password is too short" }
        val salt = secureRandom(BLOCK)
        val iv = secureRandom(BLOCK)
        val keys = LockKeys.of(password, salt, rounds)
        val bytes = plain.encodeToByteArray()
        val data = aesCbcEncrypt(keys.encryption, iv, bytes)
        val lock = Lock(
            v = VERSION,
            kdf = KDF,
            rounds = rounds,
            salt = Base64.encode(salt),
            iv = Base64.encode(iv),
            data = Base64.encode(data),
            mac = Base64.encode(keys.sign(rounds, salt, iv, data)),
        )
        val file = codec.encodeToString(SealedFile(FORMAT, exportedAtEpochMillis = 0, transactions = emptyList(), sealed = lock))
        // A file that does not open would be found only when it is needed. Same keys: making them again doubles the wait.
        // Against the bytes, since half an emoji in a cut note does not come back as it went in.
        check(of(file)?.open(keys) == bytes.decodeToString()) { "The locked file does not open" }
        return file
    }

    /**
     * Null when [text] has no lock on it, so it is a plain ledger file or not one at all.
     *
     * @throws BackupUnreadable when it has a lock this build cannot open with any password.
     */
    fun of(text: String): SealedLedger? {
        val found = try {
            codec.decodeFromString<MaybeSealed>(text).sealed ?: return null
        } catch (failure: SerializationException) {
            return null
        }
        return try {
            // Before the rest: a later lock may hold other fields.
            if ((found["v"]?.jsonPrimitive?.intOrNull ?: 0) > VERSION) throw BackupUnreadable(BackupProblem.OtherVersion(FORMAT))
            codec.decodeFromJsonElement<Lock>(found).opened()
        } catch (refusal: BackupUnreadable) {
            throw refusal
        } catch (failure: IllegalArgumentException) {
            throw BackupUnreadable(BackupProblem.NotReadable)
        }
    }

    private fun Lock.opened(): SealedLedger {
        val ledger = SealedLedger(rounds, Base64.decode(salt), Base64.decode(iv), Base64.decode(data), Base64.decode(mac))
        // A made-up number of rounds would hold the phone for hours.
        require(v == VERSION && kdf == KDF && rounds in READABLE_ROUNDS)
        require(ledger.salt.size == BLOCK && ledger.iv.size == BLOCK && ledger.mac.size == MAC_BYTES)
        require(ledger.data.isNotEmpty() && ledger.data.size % BLOCK == 0)
        return ledger
    }

    internal const val VERSION = 1
    internal const val KDF = "PBKDF2-HMAC-SHA256"
    private const val BLOCK = 16
    private const val MAC_BYTES = 32
    private val READABLE_ROUNDS = 100_000..2_000_000

    private val codec = Json { ignoreUnknownKeys = true }
}

/** A locked file, read and checked for shape. Only [open] says what is in it. */
class SealedLedger internal constructor(
    private val rounds: Int,
    internal val salt: ByteArray,
    internal val iv: ByteArray,
    internal val data: ByteArray,
    internal val mac: ByteArray,
) {
    /** The ledger file inside, or null for a wrong password or a file changed since it was locked. Slow on purpose. */
    fun open(password: String): String? {
        if (password.isEmpty()) return null
        return open(LockKeys.of(password, salt, rounds))
    }

    internal fun open(keys: LockKeys): String? {
        if (!keys.sign(rounds, salt, iv, data).sameAs(mac)) return null
        return aesCbcDecrypt(keys.encryption, iv, data)?.decodeToString()
    }
}

internal class LockKeys(val encryption: ByteArray, private val signing: ByteArray) {

    /** Every field, each with its length in front, so no two files sign the same bytes. */
    fun sign(rounds: Int, salt: ByteArray, iv: ByteArray, data: ByteArray): ByteArray {
        val fields = listOf(SealedBackup.VERSION.toString().encodeToByteArray(), SealedBackup.KDF.encodeToByteArray(), rounds.toString().encodeToByteArray(), salt, iv, data)
        val signed = ByteArray(fields.sumOf { Int.SIZE_BYTES + it.size })
        var at = 0
        fields.forEach { field ->
            repeat(Int.SIZE_BYTES) { byte -> signed[at++] = (field.size shr (Byte.SIZE_BITS * (Int.SIZE_BYTES - 1 - byte))).toByte() }
            field.copyInto(signed, at)
            at += field.size
        }
        return hmacSha256(signing, signed)
    }

    companion object {
        fun of(password: String, salt: ByteArray, rounds: Int): LockKeys {
            val master = passwordKey(composed(password), salt, rounds)
            return LockKeys(
                encryption = hmacSha256(master, "paisen-backup-enc".encodeToByteArray()),
                signing = hmacSha256(master, "paisen-backup-mac".encodeToByteArray()),
            )
        }
    }
}

/** Looks at every byte whatever it finds, so the time taken says nothing about where two differ. */
private fun ByteArray.sameAs(other: ByteArray): Boolean {
    if (size != other.size) return false
    var difference = 0
    for (index in indices) difference = difference or (this[index].toInt() xor other[index].toInt())
    return difference == 0
}

/** The first three fields are what a build without locks needs to read [format] and refuse the file by version. */
@Serializable
private class SealedFile(val format: Int, val exportedAtEpochMillis: Long, val transactions: List<Int>, val sealed: Lock)

@Serializable
private class MaybeSealed(val sealed: JsonObject? = null)

@Serializable
private class Lock(val v: Int, val kdf: String, val rounds: Int, val salt: String, val iv: String, val data: String, val mac: String)
