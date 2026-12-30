package com.ptut.expense.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.ptut.expense.design.CategoryTint
import com.ptut.expense.design.GroupPictureAvatar
import com.ptut.expense.design.MonogramAvatar
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.categoryTint
import com.ptut.expense.design.monogramLetters
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.formatParts
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.nameToldApart
import com.ptut.expense.domain.spoken
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.sync.SyncHealth
import com.ptut.expense.ui.sky.AmountSize
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyRollingAmount
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate

/**
 * The parts every v2 screen shares (#136–#141). Direction is always in words as well as colour
 * (p26): owed is green, owe is ink (decided 13 Oct, red stays for delete and stale data), settled
 * is grey.
 */
enum class BalanceTone { Owed, Owe, Settled }

fun Satang.tone(): BalanceTone = when {
    this > Satang.Zero -> BalanceTone.Owed
    this < Satang.Zero -> BalanceTone.Owe
    else -> BalanceTone.Settled
}

fun Satang.magnitude(): Satang = if (this < Satang.Zero) -this else this

@Composable
fun BalanceTone.ink(): Color = when (this) {
    BalanceTone.Owed -> MaterialTheme.ptut.ok
    BalanceTone.Owe -> MaterialTheme.ptut.signatureInk
    BalanceTone.Settled -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** p34's chips fill in a name and an icon (#141). */
fun GroupType.defaultIcon(): String = when (this) {
    GroupType.Trip -> PtutIcon.Work.designName
    GroupType.Flat -> PtutIcon.Home.designName
    GroupType.Couple, GroupType.Other -> PtutIcon.Group.designName
}

fun GroupType.label(): String {
    val text = AppText.copy.shared
    return when (this) {
        GroupType.Trip -> text.typeTrip
        GroupType.Flat -> text.typeFlat
        GroupType.Couple -> text.typeCouple
        GroupType.Other -> text.group
    }
}

/** This phone's member is "You" everywhere, whatever name it is stored under (#187 gives it one). */
fun SharedGroup.displayName(memberId: String): String {
    if (isMe(memberId)) return AppText.copy.common.you
    return nameToldApart(memberId) ?: AppText.copy.shared.someone
}

/** What a person's picture is drawn from: the [name] their group stores, which gives the tone, and the [letters] that tell them from the others. */
data class MemberFace(val name: String, val letters: String = monogramLetters(name), val isMe: Boolean = false)

/** The picture of [memberId] in this group; a question mark for one who has gone. */
internal fun SharedGroup.face(memberId: String): MemberFace {
    val name = member(memberId)?.name.orEmpty()
    if (isMe(memberId)) return MemberFace(name, letters = monogramLetters(AppText.copy.common.you), isMe = true)
    return MemberFace(name, letters = monogramLetters(name, others = activeMembers.filterNot { isMe(it.id) }.map { it.name }))
}

/** Pictures for people outside any group, told apart from everyone you split with, so a search changes nobody's letters. */
internal fun SharedSnapshot.faces(): (name: String) -> MemberFace {
    val everyone = groups.flatMap { group -> group.activeMembers.filterNot { group.isMe(it.id) }.map { it.name } } + people.filterNot { it.archived }.map { it.name }
    val names = everyone.distinct()
    return { name -> MemberFace(name, letters = monogramLetters(name, others = names)) }
}

/** A day's heading in a feed: TODAY, or "MON 12 NOV". */
internal fun dayHeading(date: LocalDate, today: LocalDate): String =
    if (date == today) AppText.copy.common.today else date.dayLabel()

/** A person's balance in words: they owe you, you owe them, or settled. */
internal fun BalanceTone.personWord(): String {
    val text = AppText.copy.shared
    return when (this) {
        BalanceTone.Owed -> text.owesYou
        BalanceTone.Owe -> text.youOwe
        BalanceTone.Settled -> text.settledUp
    }
}

/** A member's picture: their letters on a quiet circle, and navy for you. */
@Composable
fun MemberAvatar(face: MemberFace, modifier: Modifier = Modifier, size: Dp = SkySizes.rowCircle) =
    MonogramAvatar(face.name, face.letters, size, modifier, isMe = face.isMe)

/**
 * An expense's icon, on the pale colour that icon wears. The icon syncs from every member's phone,
 * so a glyph this build does not know (an older build's "plane") draws as a group.
 */
@Composable
fun ExpenseTile(icon: String, modifier: Modifier = Modifier) {
    val glyph = PtutIcon.find(icon) ?: PtutIcon.Group
    val tint = categoryTint(CategoryTint.Default, glyph)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(SkySizes.rowCircle)
            .clip(CircleShape)
            .background(tint.fill),
    ) {
        Icon(glyph.image, contentDescription = null, tint = tint.on, modifier = Modifier.size(SkySizes.rowGlyph))
    }
}

/** A group's picture, from its [name] and [type], which every phone holds the same. */
@Composable
fun GroupAvatar(name: String, type: GroupType, modifier: Modifier = Modifier) {
    val picture = remember(name, type) { groupPictureFor(name, type) }
    GroupPictureAvatar(picture, name, modifier.size(SkySizes.rowCircle))
}

/**
 * A balance standing on the sky: what it is in words, then the figure in the balance's colour.
 * [money] is what the groups count in, not the home's (#48).
 */
@Composable
fun SharedHero(
    label: String,
    amount: Satang,
    tint: Color,
    modifier: Modifier = Modifier,
    money: HomeMoney = Home.money,
    size: AmountSize = AmountSize.Page,
) {
    val parts = amount.formatParts(money)
    Column(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$label, ${amount.spoken(money)}" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = MaterialTheme.ptutType.sectionTitle, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        // #200: a new balance rolls to its figure, so the change is seen as well as read.
        SkyRollingAmount(
            symbol = if (size == AmountSize.Card) "${parts.symbol} " else parts.symbol,
            whole = parts.whole,
            fraction = parts.fraction,
            color = tint,
            size = size,
        )
    }
}

/** Waits until [groupId] can be read: a screen opened before that says the group is gone. */
internal suspend fun StateFlow<SharedSnapshot>.awaitGroup(groupId: String) {
    first { it.group(groupId) != null }
}

/** A screen whose group left this phone while it was open (deleted for everyone, or you were taken out). */
@Composable
internal fun GroupGone(status: String, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.shared
    SkyEmptyState(
        headline = text.thisGroupIsGone,
        body = text.detail.goneBody,
        status = status,
        statusIcon = PtutIcon.Check.image,
        modifier = modifier.padding(horizontal = Spacing.md).padding(top = Spacing.md),
    )
}

/** The phone holds every change the group has: a plan or an award drawn from it names the same thing on every phone. */
internal val UP_TO_DATE = setOf(SyncHealth.UpToDate, SyncHealth.Local)
