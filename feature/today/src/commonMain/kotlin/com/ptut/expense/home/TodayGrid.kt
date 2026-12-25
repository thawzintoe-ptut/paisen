package com.ptut.expense.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.ptut.expense.design.CardFill
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ink
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.play.PlayMeter
import com.ptut.expense.ui.sky.SkyMiniBars
import com.ptut.expense.ui.sky.SkyTile
import com.ptut.expense.ui.sky.SkyTileGrid

/** The one navy card on Today, whichever it is. */
internal const val WAITING_CARD = "waiting"

/** The small cards under the purchases, two across. A last one left alone fills its row. */
@Composable
internal fun TodayGrid(
    state: HomeUiState.Success,
    onOpenReports: () -> Unit,
    onOpenShelf: (ShelfItemUiModel) -> Unit,
    modifier: Modifier = Modifier,
) = SkyTileGrid(
    figures = listOfNotNull(state.week, state.month).map { it.total },
    tiles = state.tiles.map { tile -> { place -> Tile(tile, state, onOpenReports, onOpenShelf, place) } },
    modifier = modifier,
)

@Composable
private fun Tile(
    tile: HomeTile,
    state: HomeUiState.Success,
    onOpenReports: () -> Unit,
    onOpenShelf: (ShelfItemUiModel) -> Unit,
    modifier: Modifier,
) {
    val common = LocalCopy.current.common
    when (tile) {
        HomeTile.Week -> state.week?.let { MoneyTile(common.thisWeek, it, onOpenReports, modifier) }

        HomeTile.Month -> state.month?.let { MoneyTile(common.thisMonth, it, onOpenReports, modifier) }

        HomeTile.Goal -> state.jar?.let { jar ->
            SkyTile(
                title = jar.goal,
                figure = jar.percent,
                unit = "%",
                note = jar.ofTarget,
                spoken = "${jar.goal}, ${jar.label}",
                extra = { PlayMeter(fraction = jar.fraction, label = jar.label, modifier = Modifier.width(SkySizes.miniMeter)) },
                onClick = { onOpenShelf(jar.open) },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun MoneyTile(name: String, money: MoneyTileUiModel, onOpen: () -> Unit, modifier: Modifier) = SkyTile(
    title = name,
    figure = money.total,
    note = money.note,
    spoken = money.spoken,
    extra = money.bars?.let { bars -> { SkyMiniBars(bars) } },
    onClick = onOpen,
    modifier = modifier,
)

/** Slips waiting, one slim line right under the amount. The whole row is the door (03). */
@Composable
internal fun SlipsRow(review: ReviewCardUiModel, onOpenReview: (slipId: String?) -> Unit, modifier: Modifier = Modifier) {
    val on = CardFill.Waiting.ink(MaterialTheme.ptut, MaterialTheme.colorScheme)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag(WAITING_CARD)
            .glassCard(fill = CardFill.Waiting)
            .tappable(PtutRadii.card, Role.Button) { onOpenReview(review.slipId) }
            .clearAndSetSemantics { contentDescription = listOf(review.title, review.detail).filter(String::isNotEmpty).joinToString(". ") }
            .padding(horizontal = Spacing.sm, vertical = Spacing.s10),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(SkySizes.rowCircle).background(MaterialTheme.ptut.attention, CircleShape)) {
            Icon(PtutIcon.Inbox.image, contentDescription = null, tint = MaterialTheme.ptut.onAttention, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Text(review.title, style = MaterialTheme.ptutType.sectionTitle, color = on.ink, modifier = Modifier.weight(1f))
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = on.ink, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}
