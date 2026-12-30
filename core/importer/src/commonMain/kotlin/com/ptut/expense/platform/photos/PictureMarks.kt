package com.ptut.expense.platform.photos

/** Single pictures a folder's floor cannot speak for, kept on this phone between runs. [ScanFloors] says what is in each list. */
internal interface PictureMarks {

    fun read(list: String): Set<String>

    /** Saved once this returns, since the floors move past these pictures next. */
    fun write(list: String, marks: Set<String>)
}
