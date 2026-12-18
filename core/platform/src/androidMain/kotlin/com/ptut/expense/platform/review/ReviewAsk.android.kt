package com.ptut.expense.platform.review

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.google.android.play.core.review.ReviewManagerFactory

/** #149 on Android: Play's in-app review flow, over the activity the app is drawn in. */
@Composable
actual fun rememberReviewAsk(): () -> Unit {
    val context = LocalContext.current
    return remember(context) {
        {
            val activity = context.findActivity()
            if (activity != null) {
                val manager = ReviewManagerFactory.create(activity)
                // A failed request is the store saying no; there is nothing to tell the reader.
                manager.requestReviewFlow().addOnCompleteListener { request ->
                    if (request.isSuccessful) manager.launchReviewFlow(activity, request.result)
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
