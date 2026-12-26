package com.ptut.expense.shared

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ptut.expense.design.AnimalAvatar
import com.ptut.expense.design.CategoryTint
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.categoryTint
import com.ptut.expense.design.playThenRest
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.design.ptutType
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.formatParts
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedSnapshot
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
import kotlin.math.cos
import kotlin.math.sin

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
    val member = member(memberId) ?: return AppText.copy.shared.someone
    // Two names alike ("Thaw pays Thaw") are told apart on screen only: "Thaw", "Thaw (2)". By id,
    // which every phone holds the same, so the group agrees on who is which.
    return member.name.numbered(memberId, alike = members.filter { it.name == member.name && !isMe(it.id) }.map { it.id })
}

/** This name on [id], with its place among the ids that share it: "Thaw", then "Thaw (2)". */
internal fun String.numbered(id: String, alike: List<String>): String {
    val place = alike.sorted().indexOf(id)
    return if (place <= 0) this else "$this (${place + 1})"
}

/** The name a member's picture comes from; blank for one who has gone. */
internal fun SharedGroup.avatarName(memberId: String): String = member(memberId)?.name.orEmpty()

/** A person's letter on the wheel: the first of their name, or "?" for a blank one. */
fun Member.initial(): String = name.trim().firstOrNull()?.uppercase() ?: "?"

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

/**
 * A member's picture, from the [name] their group stores, yours too: "You" would give everyone the same one.
 * [ringed] marks you where no name stands beside the picture.
 */
@Composable
fun MemberAvatar(name: String, modifier: Modifier = Modifier, size: Dp = SkySizes.rowCircle, ringed: Boolean = false) {
    val ring = if (ringed) Modifier.border(SkySizes.faceRing, MaterialTheme.colorScheme.primary, CircleShape) else Modifier
    AnimalAvatar(name, modifier.size(size).then(ring))
}

/**
 * A group's or an expense's icon, on the pale colour that icon wears. The icon syncs from every
 * member's phone, so a glyph this build does not know (an older build's "plane") draws as a group.
 */
@Composable
fun GroupTile(icon: String, modifier: Modifier = Modifier, size: Dp = SkySizes.rowCircle, name: String? = null) {
    // With a name, its words pick the icon and a small motion; with none, the icon the group was given, still.
    val picked = remember(name) { name?.let(::groupIconFor) }
    val glyph = picked?.icon ?: PtutIcon.find(icon) ?: PtutIcon.Group
    val tint = categoryTint(CategoryTint.Default, glyph)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tint.fill),
    ) {
        Icon(
            imageVector = glyph.image,
            contentDescription = null,
            tint = tint.on,
            modifier = Modifier.size(SkySizes.rowGlyph).then(if (name != null) Modifier.groupMotion(picked?.motion ?: GroupMotion.Bob) else Modifier),
        )
    }
}

/**
 * A slow loop on the icon alone as the row arrives, read in the draw phase so it never recomposes
 * the row. Reduce motion, or Play's Lively switch off, keeps it still.
 */
@Composable
private fun Modifier.groupMotion(motion: GroupMotion): Modifier {
    if (ptutReduceMotion) return this
    val period = MaterialTheme.ptutMotion.groupIcon
    val round = remember { Animatable(0f) }
    LaunchedEffect(Unit) { round.playThenRest(period) }
    return graphicsLayer {
        val t = round.value
        val wave = sin(t * TWO_PI)
        when (motion) {
            GroupMotion.Bob -> translationY = -wave * GROUP_BOB_DP.dp.toPx()

            GroupMotion.Sway -> rotationZ = wave * GROUP_SWAY_DEG

            GroupMotion.Pulse -> groupPulseAt(t).let {
                scaleX = it
                scaleY = it
            }

            GroupMotion.Spin -> rotationZ = t * FULL_TURN
        }
    }
}

/** Grows from the icon's own size and back to it, so the icon rests at its size. */
internal fun groupPulseAt(t: Float): Float = 1f + (1f - cos(t * TWO_PI)) / 2f * GROUP_PULSE

private const val GROUP_BOB_DP = 2
private const val GROUP_SWAY_DEG = 8f
private const val GROUP_PULSE = 0.1f
private const val FULL_TURN = 360f
private const val TWO_PI = 6.2831855f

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
