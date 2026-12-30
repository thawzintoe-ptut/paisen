package com.ptut.expense.platform.photos

import com.ptut.expense.domain.folders.WatchedFolderRepository
import com.ptut.expense.platform.toByteArray
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSDate
import platform.Foundation.NSPredicate
import platform.Foundation.NSSortDescriptor
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.Photos.PHAsset
import platform.Photos.PHAssetCollection
import platform.Photos.PHAssetMediaTypeImage
import platform.Photos.PHFetchOptions
import platform.Photos.PHFetchResult
import platform.Photos.PHImageManager
import platform.Photos.PHImageRequestOptions
import platform.Photos.PHImageRequestOptionsDeliveryModeHighQualityFormat
import platform.Photos.PHImageRequestOptionsVersionCurrent
import kotlin.coroutines.resume
import kotlin.time.Clock

private const val OLDEST_FIRST = "creationDate"

/**
 * FR-2 and FR-5 on iOS, read through `PHPhotoLibrary`.
 *
 * It holds no state of its own beyond the floors it reports, and every decision it could make —
 * dedupe, parsing, what to do with an unreadable slip — belongs to
 * [com.ptut.expense.importer.SlipImporter] and runs
 * in the host suite. What is left here is the translation, which is the part a JVM test could not
 * have run anyway.
 *
 * [delete] does nothing, and that is the platform, not an oversight. Removing an asset this app did
 * not create raises a system confirmation the reader has to answer, and a scan on foreground return
 * has nobody to ask. Android lands in the same place through scoped storage, so the gallery photo
 * stays on both and the app says so (#219). NFR-4's promise holds where it can be kept: on the
 * copies this app makes and on anything it owns. A slip that survives is recognised by its hash on
 * the next scan and never read twice.
 *
 * [isAllowed] and not the whole of [PhotoLibraryAccess], because a scan only ever needs the answer.
 * Asking is the schedule's job — it is the one thing here with a moment to ask in.
 */
class PhotoLibrarySlipSource(
    private val isAllowed: () -> Boolean,
    private val folders: WatchedFolderRepository,
    private val clock: Clock = Clock.System,
) : SlipSource {

    /** Floors in creation seconds. */
    private val floors = ScanFloors(folders, UserDefaultsPictureMarks(), clock)

    override suspend fun candidates(): List<SlipCandidate> = withContext(Dispatchers.Default) {
        if (!isAllowed()) throw PhotoAccessDenied()

        floors.list(fresh = ::assetsIn, again = ::assetsWith)
    }

    override suspend fun bytesOf(id: String): ByteArray? {
        val asset = assetAt(id) ?: return null
        val data = requestImageData(asset)

        if (data == null) {
            // Still in the album, just not readable this minute — an asset offloaded to iCloud is
            // the usual reason, so the next scan tries it again.
            floors.tryAgain(id)
        }
        return data
    }

    /** See the class note: iOS will not let this app remove a picture it did not write, unasked. */
    override suspend fun delete(id: String) = Unit

    override suspend fun retryLater(id: String) = floors.tryAgain(id)

    override suspend fun settle() = floors.settle()

    /**
     * The images created after [after], oldest first, up to [limit] and the end of its second. Photos filters
     * and sorts, and hands assets over one by one, so an album of thousands is never walked to keep two hundred.
     */
    private fun assetsIn(albumId: String, after: Long, limit: Int, skip: Set<String>): List<ListedPicture> {
        val album = PHAssetCollection
            .fetchAssetCollectionsWithLocalIdentifiers(listOf(albumId), null)
            .collections()
            .firstOrNull()
            // An album deleted in Photos, or one outside a limited grant. The row keeps its count
            // and simply reads nothing new, which is the truth about it.
            ?: return emptyList()

        val options = PHFetchOptions().apply {
            // From the start of the second after the floor.
            predicate = NSPredicate.predicateWithFormat(
                "mediaType == $PHAssetMediaTypeImage AND creationDate >= %@",
                argumentArray = listOf(NSDate.dateWithTimeIntervalSince1970(after + 1.0)),
            )
            sortDescriptors = listOf(NSSortDescriptor.sortDescriptorWithKey(OLDEST_FIRST, ascending = true))
        }

        return PHAsset.fetchAssetsInAssetCollection(album, options).assets()
            .map { it.toListed() }
            .filter { it.id !in skip }
            .takeWholeSeconds(limit) { it.seconds }
            // Two albums can hold the same asset, and a run over both must not read it twice.
            .distinctBy { it.id }
            .sortedBy { it.seconds }
    }

    /** The assets still there among [ids]. */
    private fun assetsWith(ids: Set<String>): List<ListedPicture> =
        if (ids.isEmpty()) emptyList() else PHAsset.fetchAssetsWithLocalIdentifiers(ids.toList(), null).assets().map { it.toListed() }.toList()

    private fun PHAsset.toListed() = ListedPicture(id = localIdentifier, seconds = createdAtSeconds())

    private fun assetAt(id: String): PHAsset? =
        PHAsset.fetchAssetsWithLocalIdentifiers(listOf(id), null).assets().firstOrNull()

    /**
     * Suspends until Photos hands the bytes over, and cancels the request if the caller goes away.
     *
     * `networkAccessAllowed` stays false: the slip pipeline makes no outbound request, and an
     * offloaded asset would be one iCloud download. Such an asset is tried again until it is local.
     */
    private suspend fun requestImageData(asset: PHAsset): ByteArray? =
        suspendCancellableCoroutine { waiting ->
            val options = PHImageRequestOptions().apply {
                networkAccessAllowed = false
                deliveryMode = PHImageRequestOptionsDeliveryModeHighQualityFormat
                version = PHImageRequestOptionsVersionCurrent
            }

            val request = PHImageManager.defaultManager()
                .requestImageDataAndOrientationForAsset(asset, options) { data, _, _, _ ->
                    waiting.resumeOnce(data?.toByteArray())
                }

            waiting.invokeOnCancellation { PHImageManager.defaultManager().cancelImageRequest(request) }
        }
}

/**
 * Photos may call a handler more than once — a degraded image first, then the full one — and
 * resuming a continuation twice is a crash rather than a wasted call.
 */
private fun CancellableContinuation<ByteArray?>.resumeOnce(bytes: ByteArray?) {
    if (isActive) resume(bytes)
}

/**
 * A slip is a screenshot and a screenshot carries no EXIF date, which leaves the moment Photos
 * first saw the asset as the closest honest stand-in — the same call the Android scan makes.
 */
private fun PHAsset.createdAtSeconds(): Long =
    creationDate?.timeIntervalSince1970?.toLong() ?: 0L

private fun PHFetchResult.assets(): Sequence<PHAsset> = itemsOfType()

private fun PHFetchResult.collections(): Sequence<PHAssetCollection> = itemsOfType()

/**
 * `PHFetchResult` is lazy on purpose: an album of a thousand slips loads one asset at a time as
 * this walks it, which is why nothing here reads image data.
 */
private inline fun <reified T : Any> PHFetchResult.itemsOfType(): Sequence<T> =
    (0uL until count()).asSequence().mapNotNull { objectAtIndex(it) as? T }
