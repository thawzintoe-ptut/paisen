package com.ptut.expense.review

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.importer.UnreadSlip
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.SlipPicture
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind

/**
 * A slip shared in by hand that did not read: what to do instead of an error. The slip already
 * waits in To check, so [onLater], a swipe or back loses nothing.
 */
@Composable
fun UnreadSlipSheet(slip: UnreadSlip, onTypeItIn: () -> Unit, onLater: () -> Unit) {
    val text = LocalCopy.current.slips
    SkyBottomSheet(onDismissRequest = onLater) { sheet ->
        SlipPicture(
            id = slip.slipId,
            shape = PtutRadii.r16,
            maxSide = Sizes.slipThumb,
            modifier = Modifier.padding(top = Spacing.sm).width(Sizes.slipThumbWidth).height(Sizes.slipThumb),
        )
        Text(
            if (slip.inThai) text.unreadThaiTitle else text.unreadTitle,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        Text(
            if (slip.inThai) text.unreadThaiBody else text.unreadBody,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        SkyButton(text.typeItIn, onClick = { sheet.close(onTypeItIn) }, modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg))
        SkyButton(text.typeItLater, onClick = { sheet.close(onLater) }, kind = SkyButtonKind.Second, modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12))
    }
}
