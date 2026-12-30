package com.ptut.expense.platform.work

/** Reads the watched folders now, for a reader waiting to see what is in them. */
fun interface ScanNow {
    operator fun invoke()
}
