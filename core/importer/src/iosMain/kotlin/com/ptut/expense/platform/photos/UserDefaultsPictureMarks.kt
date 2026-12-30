package com.ptut.expense.platform.photos

import platform.Foundation.NSUserDefaults

private const val PREFIX = "slip-pictures-"

/** [PictureMarks] on iOS. */
internal class UserDefaultsPictureMarks(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
) : PictureMarks {

    override fun read(list: String): Set<String> =
        defaults.stringArrayForKey(PREFIX + list)?.filterIsInstance<String>()?.toSet().orEmpty()

    override fun write(list: String, marks: Set<String>) = defaults.setObject(marks.toList(), forKey = PREFIX + list)
}
