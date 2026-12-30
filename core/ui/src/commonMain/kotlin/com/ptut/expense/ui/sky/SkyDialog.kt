package com.ptut.expense.ui.sky

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import kotlinx.coroutines.launch

/**
 * The dialog's arrival (p02): it fades in and springs from .86 past 1.03 back to 1, the one
 * interruption in the app. Put it on the dialog's card. A full-screen viewer passes a [from] near 1,
 * since a whole screen growing from .86 would read as a zoom. Closing stays the platform's own.
 */
@Composable
fun Modifier.skyDialogArrive(from: Float = MaterialTheme.ptutMotion.dialogFrom): Modifier {
    val motion = MaterialTheme.ptutMotion
    val still = ptutReduceMotion
    val scale = remember { Animatable(if (still) 1f else from) }
    val alpha = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, spring(dampingRatio = motion.dialogBounce, stiffness = motion.dialogStiffness)) }
        launch { alpha.animateTo(1f, tween(motion.chip.inMillis, easing = motion.standard)) }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        this.alpha = alpha.value
    }
}
