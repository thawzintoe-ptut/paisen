package com.ptut.expense.domain.backup

/**
 * A ledger PaiSeN could not open, locked for the person who helps with it. Import cannot read a raw ledger, so this
 * is OpenSSL's own file shape and not [SealedBackup]'s: a computer opens it without PaiSeN. docs/recovery-file.md has
 * the command. The shape has no check for a changed file.
 */
object RescueFile {

    /** @param password one [SealedBackup.accepts]. */
    fun lock(ledger: ByteArray, password: String): ByteArray = lock(ledger, password, secureRandom(SALT), ROUNDS)

    internal fun lock(ledger: ByteArray, password: String, salt: ByteArray, rounds: Int): ByteArray {
        require(SealedBackup.accepts(password, password)) { "The password is too short or cannot be typed on every phone" }
        val secret = passwordKey(password, salt, rounds, size = KEY + IV)
        val key = secret.copyOf(KEY)
        val iv = secret.copyOfRange(KEY, KEY + IV)
        val locked = aesCbcEncrypt(key, iv, ledger)
        check(aesCbcDecrypt(key, iv, locked).contentEquals(ledger)) { "The locked file does not open" }
        return "Salted__".encodeToByteArray() + salt + locked
    }

    /** In the command in docs/recovery-file.md too: the file does not say it, so both change together. */
    private const val ROUNDS = 600_000
    private const val SALT = 8
    private const val KEY = 32
    private const val IV = 16
}
