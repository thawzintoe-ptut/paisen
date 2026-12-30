package com.ptut.expense.platform.share

import com.ptut.expense.platform.photos.copyOfPicked
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import platform.Foundation.NSItemProvider
import platform.Foundation.NSURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerConfigurationAssetRepresentationModeCurrent
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIPresentationController
import platform.UIKit.UIViewController
import platform.UIKit.presentationController
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.darwin.NSObject

/** `PHPickerViewController`, images only and one at a time. [onUnread] is told when Photos hands over no file. */
class PhotosSlipPicturePicker(
    private val scope: CoroutineScope,
    private val onUnread: () -> Unit,
    receive: (NSURL) -> Unit,
) : SlipPicturePicker {

    private val picks = SlipPicturePicks(show = ::present, receive = receive)

    /** UIKit holds a delegate only weakly, so without this the picker on screen could answer nobody. */
    private var answering: PickerDelegate? = null

    override fun open() = picks.open()

    private fun present() {
        val top = UIApplication.sharedApplication.keyWindow?.rootViewController?.topMost() ?: return picks.picked(null)
        val delegate = PickerDelegate(::take)
        answering = delegate
        top.presentViewController(slipPicker(delegate), animated = true, completion = null)
    }

    private fun take(picture: NSItemProvider?) {
        answering = null
        if (picture == null) return picks.picked(null)
        picture.loadFileRepresentationForTypeIdentifier(UTTypeImage.identifier) { file, _ ->
            // The file goes as this callback ends, and the callback is not on the main thread.
            val copy = file?.let(::copyOfPicked)
            scope.launch(Dispatchers.Main) {
                picks.picked(copy)
                if (copy == null) onUnread()
            }
        }
    }

    private fun UIViewController.topMost(): UIViewController = presentedViewController?.topMost() ?: this
}

internal fun slipPicker(delegate: PickerDelegate): PHPickerViewController {
    val configuration = PHPickerConfiguration().apply {
        filter = PHPickerFilter.imagesFilter
        // The file as Photos holds it, so a folder scan that meets it later knows it by its bytes.
        preferredAssetRepresentationMode = PHPickerConfigurationAssetRepresentationModeCurrent
    }
    return PHPickerViewController(configuration).also {
        it.delegate = delegate
        it.presentationController?.delegate = delegate
    }
}

/** Null for a picker that was closed: by Cancel, which iOS tells the picker's delegate, or by a swipe, which it does not. */
internal class PickerDelegate(private val answer: (NSItemProvider?) -> Unit) :
    NSObject(),
    PHPickerViewControllerDelegateProtocol,
    UIAdaptivePresentationControllerDelegateProtocol {

    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        answer((didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider)
    }

    override fun presentationControllerDidDismiss(presentationController: UIPresentationController) = answer(null)
}
