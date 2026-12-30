package com.ptut.expense.platform.photos

import com.ptut.expense.domain.PICTURES_PER_RUN
import com.ptut.expense.domain.folders.WatchedFolderRepository
import com.ptut.expense.domain.folders.watched
import com.ptut.expense.domain.picturesPerFolder
import kotlin.time.Clock

internal const val MILLIS_PER_SECOND = 1_000L

/**
 * How many pictures one run may read, across every folder together.
 *
 * A folder added later is read from its own beginning, and Screenshots can hold thousands. Without
 * a ceiling that first run does not finish inside the fifteen minutes WorkManager allows it, the
 * floor never advances, and the next run starts the same work again — a scan that burns the battery
 * every quarter of an hour and never gets anywhere. With one, every run finishes and every run
 * leaves the floor higher than it found it. Up to [MOST_RETRIED] failed pictures come on top.
 */
internal const val BATCH_CAP = PICTURES_PER_RUN

/** How many failed pictures one run tries again. An album kept in iCloud fails by the hundred, so they take turns. */
private const val MOST_RETRIED = 100

/** How many pictures each list keeps for one folder, the newest first. */
private const val MOST_KEPT = 2_000

/** 1 December 2026, before this version came out: an earlier clock was reset, as by a flat battery. */
private const val CLOCK_WAS_RESET = 1_796_083_200L

/** Did not read, so each scan tries them again. */
private const val AGAIN = "again"

/** Dated in the future by a wrong clock, and read already. */
private const val AHEAD = "ahead"

/**
 * The per-folder floors a photo scan hands out, shared by the Android and iOS sources.
 *
 * A run lists each folder through its newest picture and writes nothing until the importer has
 * gone through the whole batch. A read that fails goes on a list of its own and is tried again on
 * later scans, so its folder moves on and the newer slips behind it still come in.
 */
internal class ScanFloors(
    private val folders: WatchedFolderRepository,
    private val marks: PictureMarks,
    private val clock: Clock,
) {

    /** Added-at second per candidate of this run. */
    private var batch = emptyMap<String, Long>()

    /** Which folder listed a candidate. */
    private var folderOf = emptyMap<String, String>()

    /** Listed-through per folder, held until the run that listed it finishes its batch. */
    private var pending = mutableMapOf<String, Long>()

    /** What this run could not read. */
    private var failed = mutableSetOf<String>()

    /** The failed pictures whose turn this run is. */
    private var retrying: List<Mark>? = null

    /**
     * How far [folderId] has been read. Never in the future: a picture dated ahead once moved a floor there, which
     * hides every slip until that day. A clock that was reset says nothing about that.
     */
    suspend fun floorOf(folderId: String): Long {
        val floor = folders.scannedThroughSeconds(folderId)
        return if (nowSeconds() < CLOCK_WAS_RESET) floor else minOf(floor, lastWholeSecond())
    }

    /**
     * Pictures a folder's own list leaves out: [toRetry] hands them out, or their day has not come and they are read
     * already. One that failed in a folder no longer watched stays in, since another folder can hold it too.
     */
    fun apart(): Set<String> = (ofWatchedFolders(held(AGAIN)) + held(AHEAD).stillAhead()).ids()

    /** Pictures of [folderId] that did not read before and are next in line. */
    fun toRetry(folderId: String): Set<String> {
        val next = retrying ?: ofWatchedFolders(held(AGAIN))
            .sortedWith(compareBy<Mark> { it.triedSeconds }.thenByDescending { it.seconds })
            .take(MOST_RETRIED)
            .also { retrying = it }
        return next.filter { it.folderId == folderId }.ids()
    }

    /**
     * An even share rather than first-come: one folder mid-backfill would otherwise take every
     * run's budget, and the folders behind it would read "Not checked" for as long as it took.
     */
    fun shareFor(folderCount: Int): Int = picturesPerFolder(folderCount)

    /**
     * The next pictures of every watched folder: [fresh] ones from its floor on, and [again] the ones that did not read.
     * [skip] is what the library itself knows to leave out. With [settles] off no floor moves, whatever the run reads.
     */
    suspend fun list(
        settles: Boolean = true,
        skip: Set<String> = emptySet(),
        fresh: (folderId: String, after: Long, limit: Int, skip: Set<String>) -> List<ListedPicture>,
        again: (ids: Set<String>) -> List<ListedPicture>,
    ): List<SlipCandidate> {
        startListing()
        val watched = folders.folders.value.watched()
        val share = shareFor(watched.size)
        val listedAt = clock.now().toEpochMilliseconds()
        val leftOut = skip + apart()

        val found = mutableListOf<SlipCandidate>()
        val secondsOf = mutableMapOf<String, Long>()
        val owner = mutableMapOf<String, String>()
        for (folder in watched) {
            val floor = floorOf(folder.id)
            val next = fresh(folder.id, floor, share, leftOut)
            val retries = again(toRetry(folder.id))

            (next.map { it to false } + retries.map { it to true }).forEach { (picture, isRetry) ->
                secondsOf[picture.id] = picture.seconds
                owner[picture.id] = folder.id
                found += SlipCandidate(picture.id, picture.capturedAtEpochMillis, folder.id, folder.name, picture.fileSavedAtEpochMillis, again = isRetry)
            }
            if (settles) next.maxOfOrNull { it.seconds }?.let { listedThrough(folder.id, newest = it) }

            // Stamped as looked-at now, at the floor it already had: that is what tells a folder
            // holding nothing apart from one nothing has ever looked in.
            folders.recordScan(folder.id, floor, listedAt)
        }

        handOut(secondsOf, owner)
        // Oldest first across the whole run, so a run that stops early has still made progress
        // in order rather than part-way through each folder at once.
        return found.sortedBy { it.capturedAtEpochMillis }
    }

    /** Drops floors a stopped run never settled, so its batch lists again and the hash journal skips what landed. */
    fun startListing() {
        batch = emptyMap()
        folderOf = emptyMap()
        pending = mutableMapOf()
        failed = mutableSetOf()
        retrying = null
    }

    /** Commits the floors of a run that went through its whole batch. A process that died mid-run never gets here. */
    suspend fun settle() {
        // Before the floors: one that passed a picture nobody wrote down would lose it.
        keepMarks()
        val settling = pending
        startListing()
        val at = clock.now().toEpochMilliseconds()
        settling.forEach { (folderId, through) -> folders.recordScan(folderId, maxOf(through, floorOf(folderId)), at) }
    }

    /** A floor is a whole second, so [newest]'s own must be over before the floor passes it: more pictures may still land in it. */
    fun listedThrough(folderId: String, newest: Long) {
        pending[folderId] = minOf(newest, lastWholeSecond())
    }

    /** The candidates this run handed out: their second and the folder that listed each. */
    fun handOut(secondsOf: Map<String, Long>, folderOf: Map<String, String>) {
        batch = secondsOf
        this.folderOf = folderOf
    }

    /** The read of [id] failed. */
    fun tryAgain(id: String) {
        if (id in batch) failed += id
    }

    private fun keepMarks() {
        val before = held(AGAIN)
        val known = before.ids()
        val asked = retrying.orEmpty().ids()
        // Asked for and not listed: deleted, or hidden by "Select photos". It goes to the back of the line.
        val waiting = before.filter { it.id !in batch }.map { if (it.id in asked) it.copy(triedSeconds = nowSeconds()) else it }
        // A folder whose floor stays, as under "Select photos", lists its new failures again by itself.
        val unread = failed.filter { it in known || folderOf[it] in pending }.mapNotNull(::markOf)
        hold(AGAIN, waiting + unread)
        hold(AHEAD, (held(AHEAD) + (batch.keys - failed).mapNotNull(::markOf)).stillAhead())
    }

    private fun held(list: String): List<Mark> = marks.read(list).mapNotNull(Mark::of)

    private fun hold(list: String, held: List<Mark>) {
        val next = held.groupBy { it.folderId }.values
            .flatMap { ofOne -> ofOne.sortedByDescending { it.seconds }.take(MOST_KEPT) }
            .mapTo(mutableSetOf()) { it.toString() }
        if (next != marks.read(list)) marks.write(list, next)
    }

    private fun markOf(id: String): Mark? = Mark(batch[id] ?: return null, nowSeconds(), folderOf[id] ?: return null, id)

    private fun ofWatchedFolders(held: List<Mark>): List<Mark> {
        val watched = folders.folders.value.watched().mapTo(mutableSetOf()) { it.id }
        return held.filter { it.folderId in watched }
    }

    private fun List<Mark>.stillAhead(): List<Mark> = nowSeconds().let { now -> filter { it.seconds > now } }

    private fun List<Mark>.ids(): Set<String> = mapTo(mutableSetOf()) { it.id }

    private fun nowSeconds(): Long = clock.now().epochSeconds

    private fun lastWholeSecond(): Long = nowSeconds() - 2
}

/** One picture as a photo library lists it. [seconds] is what a folder's floor counts in. */
internal data class ListedPicture(
    val id: String,
    val seconds: Long,
    val capturedAtEpochMillis: Long = seconds * MILLIS_PER_SECOND,
    val fileSavedAtEpochMillis: Long? = null,
)

/** One picture as [PictureMarks] keeps it. A folder can be a path, so it stands between the parts that hold no `|`. */
private data class Mark(val seconds: Long, val triedSeconds: Long, val folderId: String, val id: String) {
    override fun toString() = "$seconds|$triedSeconds|$folderId|$id"

    companion object {
        fun of(text: String): Mark? {
            val (seconds, tried, picture) = text.split('|', limit = 3).takeIf { it.size == 3 } ?: return null
            return Mark(seconds.toLongOrNull() ?: return null, tried.toLongOrNull() ?: return null, picture.substringBeforeLast('|'), picture.substringAfterLast('|'))
        }
    }
}

/**
 * The first [share] pictures, oldest first, and the rest of the second that cut falls in. A floor cannot point inside a
 * second, and a phone filled from an old one dates hundreds of pictures to the same one.
 */
internal fun <T> Sequence<T>.takeWholeSeconds(share: Int, secondOf: (T) -> Long): List<T> {
    val taken = mutableListOf<T>()
    for (picture in this) {
        if (taken.size >= share && secondOf(picture) != secondOf(taken.last())) break
        taken += picture
    }
    return taken
}
