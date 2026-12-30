package com.ptut.expense.ui.play

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import com.ptut.expense.design.PlaySizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.meterShare
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.ui.sky.drawStripes

/** A share of a row of stripes, filled from the left (#84). The fill moves to a new share; it never fades. */
@Composable
fun PlayMeter(
    fraction: Float,
    label: String,
    modifier: Modifier = Modifier,
    track: Color = MaterialTheme.ptut.meterRest,
    fill: Color = MaterialTheme.colorScheme.onSurface,
) {
    val motion = MaterialTheme.ptutMotion
    val share by animateFloatAsState(
        targetValue = meterShare(fraction),
        animationSpec = tween(durationMillis = motion.meterFill.orStill(), easing = motion.standard),
        label = "play meter",
    )
    Spacer(
        modifier
            .fillMaxWidth()
            .height(PlaySizes.meter)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(meterShare(fraction), 0f..1f)
            }
            .drawBehind { drawStripes(SkySizes.stripeSmall, SkySizes.stripeSmallGap, color = fill, rest = track, share = share) },
    )
}
