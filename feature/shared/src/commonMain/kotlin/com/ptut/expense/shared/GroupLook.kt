package com.ptut.expense.shared

import com.ptut.expense.design.GroupPicture
import com.ptut.expense.domain.shared.GroupType

/**
 * Picks a picture from the words in a group's name, in English, Burmese or Thai: "Bangkok trip" gets
 * the hills, "Flat 12" a tower, "ချစ်သူ" two joined rounds. The first rule that matches wins, so the
 * more particular words come first. When no word matches, the group's [type] picks.
 */
fun groupPictureFor(name: String, type: GroupType): GroupPicture {
    val text = name.lowercase()
    return RULES.firstOrNull { rule -> rule.words.any { text.hasWord(it) } }?.picture ?: type.picture()
}

private fun GroupType.picture(): GroupPicture = when (this) {
    GroupType.Trip -> GroupPicture.Trip
    GroupType.Flat -> GroupPicture.Flat
    GroupType.Couple -> GroupPicture.Love
    GroupType.Other -> GroupPicture.Other
}

/**
 * A Latin word counts only whole (a plural "s" allowed), so "business" is no bus and "great" no meal.
 * Burmese and Thai write words without spaces, so there any place in the name counts,
 * as it does for a heart.
 */
private fun String.hasWord(word: String): Boolean =
    if (word.all { it.code < LATIN_END }) Regex("(^|[^a-z])" + Regex.escape(word) + "s?([^a-z]|$)").containsMatchIn(this) else word in this

private const val LATIN_END = 0x80

private class Rule(val picture: GroupPicture, vararg val words: String)

private val RULES = listOf(
    Rule(GroupPicture.Ride, "bus", "train", "taxi", "grab", "ကား", "รถ"),
    Rule(GroupPicture.Trip, "trip", "travel", "tour", "holiday", "vacation", "beach", "ခရီး", "เที่ยว", "ทริป", "ทะเล"),
    Rule(GroupPicture.Food, "food", "dinner", "lunch", "breakfast", "eat", "restaurant", "bbq", "စား", "กิน", "ข้าว", "อาหาร"),
    Rule(GroupPicture.Market, "grocery", "groceries", "market", "mart", "ဈေး", "ตลาด"),
    Rule(GroupPicture.Shopping, "shop", "shopping", "mall", "ဈေးဝယ်", "ช้อป"),
    Rule(GroupPicture.Party, "party", "birthday", "gift", "wedding", "ပွဲ", "မွေးနေ့", "ปาร์ตี้", "วันเกิด", "งานแต่ง"),
    Rule(GroupPicture.Love, "couple", "love", "date", "honey", "ချစ်", "แฟน", "ที่รัก", "❤", "💕", "💖", "💍"),
    Rule(GroupPicture.Flat, "flat", "apartment", "condo", "dorm", "room", "တိုက်ခန်း", "คอนโด", "ห้อง"),
    Rule(GroupPicture.Home, "home", "house", "family", "rent", "အိမ်", "မိသားစု", "บ้าน", "ครอบครัว"),
    Rule(GroupPicture.Bills, "bill", "electric", "utility", "water", "မီး", "ค่าไฟ", "ค่าน้ำ"),
    Rule(GroupPicture.Internet, "wifi", "internet", "netflix", "spotify", "อินเทอร์เน็ต"),
    Rule(GroupPicture.Work, "work", "office", "team", "project", "ရုံး", "งาน", "ออฟฟิศ"),
    Rule(GroupPicture.School, "school", "class", "study", "university", "ကျောင်း", "เรียน"),
    Rule(GroupPicture.Movie, "movie", "cinema", "film", "ရုပ်ရှင်", "หนัง"),
    Rule(GroupPicture.Music, "music", "concert", "karaoke", "ဂီတ", "คอนเสิร์ต"),
)
