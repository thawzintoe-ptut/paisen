package com.ptut.expense.platform.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import com.ptut.expense.platform.toNSData
import kotlinx.cinterop.ExperimentalForeignApi
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIImage

/** The share sheet over whatever is on screen, so it shows above a bottom sheet as well. */
private class IosShareSheet : ShareSheet {
    override fun sharePng(png: ByteArray, text: String?) = present(listOfNotNull(UIImage(data = png.toNSData()), text))

    @OptIn(ExperimentalForeignApi::class)
    override fun shareFile(bytes: ByteArray, fileName: String, mimeType: String) {
        val path = NSTemporaryDirectory() + fileName
        bytes.toNSData().writeToFile(path, atomically = true)
        present(listOf(NSURL.fileURLWithPath(path))) { NSFileManager.defaultManager.removeItemAtPath(path, null) }
    }

    override fun shareText(text: String) = present(listOf(text))

    private fun present(items: List<Any>, onClosed: () -> Unit = {}) {
        val sheet = UIActivityViewController(activityItems = items, applicationActivities = null)
        // Backing out of one app leaves the sheet up for another, which still needs the file.
        sheet.completionWithItemsHandler = { app, completed, _, _ -> if (completed || app == null) onClosed() }
        var top = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (top?.presentedViewController != null) top = top.presentedViewController
        top?.presentViewController(sheet, animated = true, completion = null)
    }
}

@Composable
actual fun rememberShareSheet(): ShareSheet = remember { IosShareSheet() }

actual fun ImageBitmap.encodePng(): ByteArray =
    Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes ?: ByteArray(0)
