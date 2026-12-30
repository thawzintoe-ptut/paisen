package com.ptut.expense.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import kotlin.time.Duration

/**
 * Plays an idle loop from 0 to 1 twice, then rests at 0: an endless one redraws the screen, and the
 * glass nav over it, every frame. Called mid-loop, it finishes that round first, so nothing jumps.
 */
suspend fun Animatable<Float, AnimationVector1D>.playThenRest(period: Duration) {
    repeat(IDLE_LOOPS) {
        animateTo(1f, tween((period * (1.0 - value)).inMillis, easing = LinearEasing))
        snapTo(0f)
    }
}

private const val IDLE_LOOPS = 2
