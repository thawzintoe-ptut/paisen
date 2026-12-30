package com.ptut.expense.domain.folders

/**
 * One row of Photo folders. [known] is what the importer holds for it, or null for a folder never
 * watched; [imageCount] is null for a folder the platform no longer offers.
 */
data class ListedFolder(
    val id: String,
    val name: String,
    val path: String,
    val imageCount: Int?,
    val known: WatchedFolder?,
)

/**
 * FR-5: the catalogue merged with what is known. A folder the platform stopped offering keeps its row and count, since
 * a card pulled out still explains a total. Watched folders first, then a bank app's with [banksFirst], then by name.
 */
fun mergeFolderList(offered: List<DeviceFolder>?, known: List<WatchedFolder>, banksFirst: Boolean): List<ListedFolder> {
    val byId = known.associateBy { it.id }
    val listed = offered.orEmpty().map { device ->
        val held = byId[device.id]
        ListedFolder(device.id, held?.name ?: device.name, held?.path ?: device.path, device.imageCount, held)
    }
    val gone = known.filter { held -> offered.orEmpty().none { it.id == held.id } }
        .map { ListedFolder(it.id, it.name, it.path, imageCount = null, known = it) }
    return (listed + gone).sortedWith(compareByDescending<ListedFolder> { it.known?.watched == true }.thenByDescending { banksFirst && it.name.looksLikeABankFolder() }.thenBy { it.name })
}

/** The folders a reader is most likely to want, at the top. The order the platform gave is kept inside each part. */
fun List<DeviceFolder>.bankFoldersFirst(): List<DeviceFolder> = sortedByDescending { it.name.looksLikeABankFolder() }

/** Guesses, never seen on a phone, so they only order a list: no folder is watched because of its name here. */
private val BANK_FOLDER = Regex(
    """\b(k ?plus|kbank|make by kbank|scb|krungthai|ktb|paotang|bualuang|bbl|krungsri|kma|ttb|mymo|gsb|uob|cimb|baac|line bk|true ?money|slips?)\b""",
    RegexOption.IGNORE_CASE,
)

private fun String.looksLikeABankFolder(): Boolean = BANK_FOLDER.containsMatchIn(this)
