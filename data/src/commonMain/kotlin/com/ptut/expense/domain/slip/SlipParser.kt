package com.ptut.expense.domain.slip

/**
 * Raw slip text to a [SlipRead]. Pure: no clock, no storage, no platform.
 *
 * Hands the text to the first [SlipFormat] that knows its labels. Text no format claims still goes
 * to K PLUS, the one app read before #34, so a slip whose labels the reader garbled is read as it
 * always was.
 */
object SlipParser {

    private val baht: List<SlipFormat> = listOf(KPlusSlip, WaveSlip)
    private val wallets: List<SlipFormat> = listOf(KbzPaySlip, WavePaySlip, AyaPaySlip)
    private val fallback: SlipFormat = KPlusSlip

    /**
     * [withWallets] off reads as before #33: a Myanmar wallet receipt is no slip at all.
     * [withThai] off reads as before #144: a K PLUS slip saved in Thai is no slip either.
     */
    fun parse(lines: List<String>, withWallets: Boolean = true, withThai: Boolean = false): SlipRead =
        formatOf(lines, withWallets, withThai).parse(lines)

    fun hasSlipLabels(lines: List<String>, withWallets: Boolean = true, withThai: Boolean = false): Boolean =
        formats(withWallets, withThai).any { it.hasSlipLabels(lines) }

    /** #143: no slip labels, yet a K PLUS slip, saved in Thai. */
    fun readsAsThaiSlip(lines: List<String>): Boolean = KPlusSlip.readsAsThaiSlip(lines)

    private fun formats(withWallets: Boolean, withThai: Boolean): List<SlipFormat> = buildList {
        addAll(baht)
        if (withThai) add(KPlusThaiSlip)
        if (withWallets) addAll(wallets)
    }

    private fun formatOf(lines: List<String>, withWallets: Boolean, withThai: Boolean): SlipFormat =
        formats(withWallets, withThai).firstOrNull { it.recognises(lines) } ?: fallback
}
