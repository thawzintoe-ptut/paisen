package com.ptut.expense.domain.rules

import com.ptut.expense.domain.Direction

/**
 * #146: common Thai shops and the category each one gets, so their first slip files without a
 * question. A reader's own rule always wins; this list is only asked when none matches.
 *
 * K PLUS prints names as the shop registered them, often cut short (`LAWSON108_P3793 THE LIVIN`),
 * so a name matches on how it starts, not on the whole of it. To add a shop, add a line below.
 */
object BuiltInShops {

    /** The id stamped on what a built-in shop files, so a row can still say a rule filed it. */
    const val ID_PREFIX: String = "builtin:"

    private class Shop(val key: String, val categoryId: String, vararg val names: String)

    private val shops = listOf(
        Shop("7-eleven", "groceries", "7ELEVEN", "711", "CPALL"),
        Shop("lawson", "groceries", "LAWSON"),
        Shop("familymart", "groceries", "FAMILYMART"),
        Shop("tops", "groceries", "TOPS", "CENTRALFOODRETAIL"),
        Shop("big-c", "groceries", "BIGC", "BIGCSUPERCENTER"),
        Shop("lotuss", "groceries", "LOTUS"),
        Shop("makro", "groceries", "MAKRO", "CPAXTRA"),
        Shop("foodland", "groceries", "FOODLAND"),
        Shop("villa-market", "groceries", "VILLAMARKET"),
        Shop("gourmet-market", "groceries", "GOURMETMARKET"),
        Shop("maxvalu", "groceries", "MAXVALU"),
        Shop("starbucks", "food", "STARBUCKS"),
        Shop("cafe-amazon", "food", "CAFEAMAZON"),
        Shop("true-coffee", "food", "TRUECOFFEE"),
        Shop("mcdonalds", "food", "MCDONALD", "MCTHAI"),
        Shop("kfc", "food", "KFC"),
        Shop("burger-king", "food", "BURGERKING"),
        Shop("mk", "food", "MKRESTAURANT"),
        Shop("swensens", "food", "SWENSEN"),
        Shop("dunkin", "food", "DUNKIN"),
        Shop("after-you", "food", "AFTERYOU"),
        Shop("line-man", "food", "LINEMAN"),
        Shop("grab", "transport", "GRAB"),
        Shop("bolt", "transport", "BOLT"),
        Shop("bts", "transport", "BTS", "BANGKOKMASSTRANSIT"),
        Shop("mrt", "transport", "MRT", "BANGKOKEXPRESSWAY"),
        Shop("airport-rail-link", "transport", "AIRPORTRAILLINK"),
        Shop("ptt", "transport", "PTT"),
        Shop("bangchak", "transport", "BANGCHAK"),
        Shop("shell", "transport", "SHELL"),
        Shop("shopee", "shopping", "SHOPEE"),
        Shop("lazada", "shopping", "LAZADA"),
        Shop("uniqlo", "shopping", "UNIQLO"),
        Shop("watsons", "shopping", "WATSON"),
        Shop("boots", "shopping", "BOOTS"),
        Shop("homepro", "shopping", "HOMEPRO"),
        Shop("ais", "bills", "AIS", "ADVANCEDINFO"),
        Shop("true", "bills", "TRUEMOVE", "TRUEONLINE"),
        Shop("dtac", "bills", "DTAC"),
        Shop("3bb", "bills", "3BB"),
        Shop("mea", "bills", "MEA", "METROPOLITANELECTRICITY"),
        Shop("pea", "bills", "PEA", "PROVINCIALELECTRICITY"),
        Shop("mwa", "bills", "MWA", "METROPOLITANWATERWORKS"),
    )

    /** The built-in rule for money out to [counterparty], or null when the shop is not on the list. */
    fun ruleFor(counterparty: String, direction: Direction = Direction.Expense): MerchantRule? {
        if (direction != Direction.Expense) return null
        val upper = counterparty.trim().uppercase()
        val compact = upper.filter { it.isLetterOrDigit() }
        val firstWord = upper.split(NOT_WORD).firstOrNull { it.isNotEmpty() }.orEmpty()
        val shop = shops.firstOrNull { shop -> shop.names.any { compact.startsWith(it) && it.fits(firstWord) } } ?: return null
        return MerchantRule(counterparty = counterparty, categoryId = shop.categoryId, id = ID_PREFIX + shop.key)
    }

    /** The list's key for [counterparty] ("lawson"), whatever the branch, or null when it is not on the list. */
    fun keyFor(counterparty: String): String? = ruleFor(counterparty)?.id?.removePrefix(ID_PREFIX)

    /** A short name only counts as the whole first word, with a branch number at most: BTS, not BTSGROUP. */
    private fun String.fits(firstWord: String): Boolean =
        length >= LONG_NAME || firstWord == this || (firstWord.startsWith(this) && firstWord.drop(length).all { it.isDigit() })

    private val NOT_WORD = Regex("[^A-Z0-9]+")
    private const val LONG_NAME = 6
}
