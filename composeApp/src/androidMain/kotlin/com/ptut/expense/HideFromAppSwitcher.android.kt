package com.ptut.expense

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/** Android 12 and earlier have only FLAG_SECURE, which blocks screenshots too: the price of App lock there. */
@Composable
internal actual fun HideFromAppSwitcher(hidden: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(activity, hidden) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> activity.setRecentsScreenshotEnabled(!hidden)
            hidden -> activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else -> activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { }
    }
}
