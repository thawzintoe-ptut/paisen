package com.ptut.expense.agent

import com.ptut.expense.domain.Home

/**
 * Words the phone's speech service should expect in [language]: the money, and what expenses are called. [own], the
 * names a person gave their categories, only where the sound [staysOnPhone]: they are nobody else's to read.
 */
internal fun hintWords(language: SpeechLanguage, staysOnPhone: Boolean, own: List<String>): List<String> {
    val ours = MONEY_NAMES[Home.money.code].orEmpty() + GrammarWords.categories.values.flatten() + GrammarWords.change + GrammarWords.delete
    val known = ours.filter(language::writes).distinct()
    val theirs = if (staysOnPhone) own.map(String::trim).filter { it.isNotEmpty() && language.writes(it) } else emptyList()
    return (theirs.distinct().take(MOST_HINTS - known.size) + known).distinct()
}

private fun SpeechLanguage.writes(word: String): Boolean = letters?.let { own -> word.any { it in own } } ?: word.all { it.code < ASCII_END }

private val MONEY_NAMES = mapOf("THB" to listOf("baht", "บาท", "ဘတ်"), "MMK" to listOf("kyat", "จ๊าด", "ကျပ်"))

/** Android names no limit. A long list pulls every word towards it. */
private const val MOST_HINTS = 100
private const val ASCII_END = 128
