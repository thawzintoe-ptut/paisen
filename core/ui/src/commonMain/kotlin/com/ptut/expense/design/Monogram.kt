package com.ptut.expense.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/**
 * A person as their [letters] on a quiet circle, its tone picked from their [name] by [monogramToneFor],
 * or navy when it [isMe]. Silent to a screen reader: the name stands beside it, or the caller says it.
 */
@Composable
fun MonogramAvatar(name: String, letters: String, size: Dp, modifier: Modifier = Modifier, isMe: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val tone = remember(name) { monogramTones[monogramToneFor(name)] }
    // Part of the picture, so it scales with the circle and not with the phone's text size.
    val letterSize = with(LocalDensity.current) { (size * LETTER_SHARE).toSp() }
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(size).clip(CircleShape).background(if (isMe) scheme.primary else tone.ground)) {
        Text(
            text = letters,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = letterSize, lineHeight = letterSize * LETTER_LINE, letterSpacing = 0.sp),
            color = if (isMe) scheme.onPrimary else tone.ink,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

private const val LETTER_SHARE = 0.4f
private const val LETTER_LINE = 1.5f

/** Behind a letter, and the letter. */
internal data class MonogramTone(val ground: Color, val ink: Color)

internal val monogramTones = listOf(
    MonogramTone(ground = Color(0xFFDDE1E8), ink = Color(0xFF3B4660)),
    MonogramTone(ground = Color(0xFFE9E1D4), ink = Color(0xFF6A5230)),
    MonogramTone(ground = Color(0xFFDCE5DD), ink = Color(0xFF35543F)),
    MonogramTone(ground = Color(0xFFEADCD6), ink = Color(0xFF7A4433)),
    MonogramTone(ground = Color(0xFFE3DCE6), ink = Color(0xFF5A4166)),
    MonogramTone(ground = Color(0xFFD7E3E6), ink = Color(0xFF2F5560)),
)

/** A place in [monogramTones]. The name syncs and the tone does not, so every phone has to reach the same one. */
internal fun monogramToneFor(name: String): Int = (nameSpread(name) % monogramTones.size.toUInt()).toInt()

/** The first letter of [name], and a second when another name in [others] starts with the same one. */
fun monogramLetters(name: String, others: List<String> = emptyList()): String {
    val words = name.letterWords()
    val first = words.firstOrNull()?.first() ?: return NO_LETTER
    val startsAlike = others.any { !it.trim().equals(name.trim(), ignoreCase = true) && it.letterWords().firstOrNull()?.first() == first }
    if (!startsAlike) return first
    val second = words.getOrNull(1)?.first() ?: words.first().getOrNull(1)?.lowercase()
    return first + second.orEmpty()
}

/** Every word's letters in capitals, without the words that have none. */
private fun String.letterWords(): List<List<String>> = split(' ').map { it.letters() }.filter { it.isNotEmpty() }

/** The letters that can stand for a name, each Burmese one with the signs that sit on it. */
private fun String.letters(): List<String> = indices.mapNotNull { at ->
    if (!this[at].startsASound()) return@mapNotNull null
    val signs = drop(at + 1).takeWhile { it.sitsOnALetter() }
    // Silenced, a Burmese letter closes the syllable before it.
    if (signs.any { it in BURMESE_SILENCERS }) return@mapNotNull null
    this[at].uppercase() + if (this[at] in THAI) "" else signs
}

/** Thai writes some vowels before the consonant they follow, so only its consonants count. */
private fun Char.startsASound(): Boolean = if (this in THAI) this in THAI_CONSONANTS else isLetterOrDigit()

private fun Char.sitsOnALetter(): Boolean = category == CharCategory.NON_SPACING_MARK || this in BURMESE_MEDIALS

private const val NO_LETTER = "?"
private val THAI = '\u0E00'..'\u0E7F'
private val THAI_CONSONANTS = '\u0E01'..'\u0E2E'
private val BURMESE_MEDIALS = '\u103B'..'\u103E'
private val BURMESE_SILENCERS = '\u1039'..'\u103A'
