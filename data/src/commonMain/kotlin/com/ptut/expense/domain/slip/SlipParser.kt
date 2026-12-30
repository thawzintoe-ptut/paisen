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
     */
    fun parse(lines: List<String>, withWallets: Boolean = true, thai: ThaiReading = ThaiReading.Off): SlipRead {
        val format = formatOf(lines, withWallets, thai)
        val read = format.parse(lines)
        return when {
            thai != ThaiReading.Off && format.refuses(read, lines) -> SlipRead.Unreadable
            format === OtherBankSlip || (format === KPlusThaiSlip && thai == ThaiReading.Ask) -> read.asNewKind()
            else -> read
        }
    }

    fun hasSlipLabels(lines: List<String>, withWallets: Boolean = true, thai: ThaiReading = ThaiReading.Off): Boolean {
        val format = formatOf(lines, withWallets, thai)
        if (thai != ThaiReading.Off && format.refuses(format.parse(lines), lines)) return false
        return formats(withWallets, thai).any { it.hasSlipLabels(lines) }
    }

    /** An English K PLUS slip that read in full is a payment, whatever its shop is called. Nor do wallets change. */
    private fun SlipFormat.refuses(read: SlipRead, lines: List<String>): Boolean = when {
        this === OtherBankSlip -> !OtherBankSlip.showsAPayment(lines) || OtherBankSlip.isNoPayment(lines)
        this === KPlusThaiSlip || (this === KPlusSlip && read !is SlipRead.Complete) -> OtherBankSlip.isNoPayment(lines)
        else -> false
    }

    /** #143: no slip labels, yet a K PLUS slip, saved in Thai. */
    fun readsAsThaiSlip(lines: List<String>): Boolean = KPlusSlip.readsAsThaiSlip(lines)

    private fun formats(withWallets: Boolean, thai: ThaiReading): List<SlipFormat> = buildList {
        addAll(baht)
        if (thai != ThaiReading.Off) add(KPlusThaiSlip)
        if (withWallets) addAll(wallets)
        if (thai.otherBanks) add(OtherBankSlip)
    }

    private fun formatOf(lines: List<String>, withWallets: Boolean, thai: ThaiReading): SlipFormat {
        if (thai.otherBanks && OtherBankSlip.isSisterApp(lines)) return OtherBankSlip
        val format = formats(withWallets, thai).firstOrNull { it.recognises(lines) } ?: fallback
        return if (thai.otherBanks && format === KPlusSlip && isHeadedLikeKPlus(lines)) OtherBankSlip else format
    }

    /** Other banks head a slip "Completed" too. With no K PLUS id on it, and no amount where K PLUS prints one, it is theirs. */
    private fun isHeadedLikeKPlus(lines: List<String>): Boolean =
        (KPlusSlip.parse(lines) as? SlipRead.Readable)?.amount == null && OtherBankSlip.recognises(lines)
}
