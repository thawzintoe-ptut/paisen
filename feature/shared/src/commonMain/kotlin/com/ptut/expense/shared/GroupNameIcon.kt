package com.ptut.expense.shared

import com.ptut.expense.design.PtutIcon

/** How a group's icon moves, so it hints at what the group is for. */
enum class GroupMotion { Bob, Sway, Pulse, Spin }

/** The icon a group's name points at, and its motion. */
data class GroupNameIcon(val icon: PtutIcon, val motion: GroupMotion)

/**
 * Picks an icon from the words in a group's name, in English, Burmese or Thai: "Bangkok trip" gets
 * a pin, "Flat 12" a building, "ချစ်သူ" a heart. The first rule that matches wins, so the more
 * particular words come first. Null when no word matches: the group keeps the icon it was given.
 */
fun groupIconFor(name: String): GroupNameIcon? {
    val text = name.lowercase()
    return RULES.firstOrNull { rule -> rule.words.any { text.hasWord(it) } }?.let { GroupNameIcon(it.icon, it.motion) }
}

/**
 * A Latin word counts only whole (a plural "s" allowed), so "business" is no bus and "great" no meal.
 * Burmese and Thai write words without spaces, so there any place in the name counts.
 */
private fun String.hasWord(word: String): Boolean =
    if (word.all { it.code < LATIN_END }) Regex("(^|[^a-z])" + Regex.escape(word) + "s?([^a-z]|$)").containsMatchIn(this) else word in this

private const val LATIN_END = 0x80

private class Rule(val icon: PtutIcon, val motion: GroupMotion, vararg val words: String)

private val RULES = listOf(
    Rule(PtutIcon.DirectionsBus, GroupMotion.Sway, "bus", "train", "taxi", "grab", "ကား", "รถ"),
    Rule(PtutIcon.Place, GroupMotion.Bob, "trip", "travel", "tour", "holiday", "vacation", "beach", "ခရီး", "เที่ยว", "ทริป", "ทะเล"),
    Rule(PtutIcon.Restaurant, GroupMotion.Sway, "food", "dinner", "lunch", "breakfast", "eat", "restaurant", "bbq", "စား", "กิน", "ข้าว", "อาหาร"),
    Rule(PtutIcon.LocalGroceryStore, GroupMotion.Sway, "grocery", "groceries", "market", "mart", "ဈေး", "ตลาด"),
    Rule(PtutIcon.ShoppingBag, GroupMotion.Sway, "shop", "shopping", "mall", "ဈေးဝယ်", "ช้อป"),
    Rule(PtutIcon.CardGiftcard, GroupMotion.Pulse, "party", "birthday", "gift", "wedding", "ပွဲ", "မွေးနေ့", "ปาร์ตี้", "วันเกิด", "งานแต่ง"),
    Rule(PtutIcon.MonitorHeart, GroupMotion.Pulse, "couple", "love", "date", "honey", "ချစ်", "แฟน", "ที่รัก"),
    Rule(PtutIcon.Apartment, GroupMotion.Bob, "flat", "apartment", "condo", "dorm", "room", "တိုက်ခန်း", "คอนโด", "ห้อง"),
    Rule(PtutIcon.Home, GroupMotion.Bob, "home", "house", "family", "rent", "အိမ်", "မိသားစု", "บ้าน", "ครอบครัว"),
    Rule(PtutIcon.Bolt, GroupMotion.Pulse, "bill", "electric", "utility", "water", "မီး", "ค่าไฟ", "ค่าน้ำ"),
    Rule(PtutIcon.Wifi, GroupMotion.Pulse, "wifi", "internet", "netflix", "spotify", "อินเทอร์เน็ต"),
    Rule(PtutIcon.Work, GroupMotion.Bob, "work", "office", "team", "project", "ရုံး", "งาน", "ออฟฟิศ"),
    Rule(PtutIcon.School, GroupMotion.Bob, "school", "class", "study", "university", "ကျောင်း", "เรียน"),
    Rule(PtutIcon.Movie, GroupMotion.Spin, "movie", "cinema", "film", "ရုပ်ရှင်", "หนัง"),
    Rule(PtutIcon.MusicNote, GroupMotion.Sway, "music", "concert", "karaoke", "ဂီတ", "คอนเสิร์ต"),
)
