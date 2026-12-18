package com.ptut.expense.platform.review

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.StoreKit.SKStoreReviewController
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindowScene

/** #149 on iOS: StoreKit's review request, in the scene on screen. iOS shows it at most three times a year. */
@Composable
actual fun rememberReviewAsk(): () -> Unit = remember {
    {
        val scene = UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
        if (scene != null) SKStoreReviewController.requestReviewInScene(scene)
    }
}
