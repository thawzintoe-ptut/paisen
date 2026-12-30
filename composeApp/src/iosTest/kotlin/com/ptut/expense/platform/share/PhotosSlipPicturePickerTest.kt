package com.ptut.expense.platform.share

import platform.Foundation.NSItemProvider
import platform.UIKit.UIPresentationController
import platform.UIKit.UIViewController
import platform.UIKit.presentationController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class PhotosSlipPicturePickerTest {

    private val answers = mutableListOf<NSItemProvider?>()
    private val delegate = PickerDelegate { answers += it }

    /** iOS tells the picker's own delegate about Cancel only, so a swipe would leave the button dead. */
    @Test
    fun `swiping the picker away counts as closing it`() {
        delegate.presentationControllerDidDismiss(UIPresentationController(presentedViewController = UIViewController(), presentingViewController = null))

        assertEquals(listOf<NSItemProvider?>(null), answers)
    }

    @Test
    fun `the picker reports a pick and a swipe to the same place`() {
        val picker = slipPicker(delegate)

        assertSame<Any?>(delegate, picker.delegate)
        assertSame<Any?>(delegate, picker.presentationController?.delegate)
    }
}
