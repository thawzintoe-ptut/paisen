package com.ptut.expense.platform.share

/** The phone's own picture picker, for one slip. It needs no photo access: the picture tapped is the grant. */
fun interface SlipPicturePicker {
    fun open()
}

/** One picker at a time, whose picture goes to [receive] as a shared slip does. Closing it hands on nothing. */
class SlipPicturePicks<P : Any>(private val show: () -> Unit, private val receive: (P) -> Unit) : SlipPicturePicker {

    private var showing = false

    override fun open() {
        if (showing) return
        showing = true
        show()
    }

    /** Null when it was closed. Taken without an [open] too: Android can restart the app behind its picker. */
    fun picked(picture: P?) {
        showing = false
        picture?.let(receive)
    }
}
