package com.ptut.expense.platform.photos

import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.ptut.expense.domain.ImportFailureKind
import com.ptut.expense.domain.folders.WatchedFolderRepository
import com.ptut.expense.importer.ScanStopped
import com.ptut.expense.locale.AppText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.time.Clock

/** DATE_ADDED is seconds, DATE_TAKEN is milliseconds, and only one of them is ever set. */
private val PROJECTION = arrayOf(
    MediaStore.Images.Media._ID,
    MediaStore.Images.Media.DATE_ADDED,
    MediaStore.Images.Media.DATE_TAKEN,
    MediaStore.Images.Media.DATE_MODIFIED,
)

private const val OLDEST_FIRST = "${MediaStore.Images.Media.DATE_ADDED} ASC"

/** Under SQLite's oldest limit of 999 bound values per query. */
private const val IDS_PER_QUERY = 500

private const val PICKS_FILE = "picked_photos"
private const val FINISHED = "finished"

/**
 * Thrown rather than answered with an empty list. US-8 counts a scan that found no slips as a
 * success, so a silent empty answer would leave the banner green while nothing was being watched.
 * The importer journals this message, so it is written for the person reading it.
 */
class PhotoAccessDenied : ScanStopped(ImportFailureKind.PhotoAccessDenied, AppText.copy.folders.androidAccessDenied)

/**
 * FR-2 and FR-5: every folder the reader watches, read through MediaStore.
 *
 * Each folder carries its own floor. One floor for the whole scan was right while there was one
 * folder — a folder added afterwards has every picture already in it sitting below a shared floor,
 * so it would be watched and never read, and nothing on screen would say why.
 *
 * [delete] removes nothing. Scoped storage will not let this app remove a picture a banking app
 * wrote, and below Android 10 it holds no write permission either, so the gallery photo always
 * stays and the app says so (#219). NFR-4's promise holds for the copies this app makes and for
 * anything it owns. A slip that survives is recognised by its hash on the next scan and never
 * read twice.
 *
 * Under Android 14's "Select photos" the floors stay put. A photo picked later can be older than
 * one already read, and a floor raised over the picks would hide every unpicked slip below it once
 * the reader allows all photos. So each pick carries its own floor instead: once a run has gone
 * through it, [settle] marks it finished with the floors, and a read that failed holds it back.
 * [delete] marks one at once, so a discard holds even when the process dies before the next scan.
 */
class MediaStoreSlipSource(
    context: Context,
    private val folders: WatchedFolderRepository,
    private val clock: Clock = Clock.System,
) : SlipSource {

    private val context = context.applicationContext

    /** Picks no scan reads again. Android only, so it lives here and not in the ledger. */
    private val finishedPicks by lazy { this.context.getSharedPreferences(PICKS_FILE, Context.MODE_PRIVATE) }

    /** Floors in `DATE_ADDED` seconds. */
    private val floors = ScanFloors(folders, PreferencesPictureMarks { finishedPicks }, clock)

    /** Picks listed by this run, finished when the run settles them. */
    private var pendingPicks = mutableSetOf<String>()

    override suspend fun candidates(): List<SlipCandidate> = withContext(Dispatchers.IO) {
        val level = context.photoAccessLevel()
        if (level == PhotoAccessLevel.None) throw PhotoAccessDenied()

        val all = level == PhotoAccessLevel.All
        val found = floors.list(
            settles = all,
            // Skipped at every level: floors left low by "Select photos" would list these again after "Allow all".
            skip = if (all) forgetDeletedPicks() else finishedPicks(),
            fresh = ::queryFolder,
            again = ::queryPictures,
        )
        pendingPicks = if (all) mutableSetOf() else found.mapTo(mutableSetOf()) { it.id }
        found
    }

    override suspend fun bytesOf(id: String): ByteArray? = withContext(Dispatchers.IO) {
        val picture = pictureAt(id) ?: return@withContext null
        try {
            context.contentResolver.openInputStream(picture)?.use { stream ->
                val whole = ByteArrayOutputStream()
                // Too large to be a slip, and a retry will not shrink it.
                if (stream.copyUpTo(MAX_PICTURE_BYTES, whole)) whole.toByteArray() else null
            }
        } catch (gone: FileNotFoundException) {
            // The reader deleted it between the scan and now. The row goes with it, so there is
            // nothing to come back for.
            null
        } catch (unpicked: SecurityException) {
            // Under "Select photos" the reader can untick a picture after it was read. For this app
            // it is as gone as a deleted one, and To check shows the slip without it.
            null
        } catch (unreadable: IOException) {
            // Still there, just not readable this minute, so the next scan tries it again.
            tryAgain(id)
            null
        }
    }

    /** See the class note: the gallery photo is the reader's, and it stays. */
    override suspend fun delete(id: String) {
        if (context.photoAccessLevel() == PhotoAccessLevel.Picked) finish(setOf(id))
    }

    private fun finish(ids: Set<String>) = synchronized(this) {
        finishedPicks.edit().putStringSet(FINISHED, finishedPicks() + ids).apply()
    }

    /**
     * Under "Allow all" every row is visible, so a finished pick MediaStore no longer lists was
     * deleted and has nothing left to skip. Under "Select photos" an unticked pick also vanishes, so the set stays.
     */
    private fun forgetDeletedPicks(): Set<String> {
        val finished = finishedPicks()
        if (finished.isEmpty()) return finished
        val gone = finished - finished.chunked(IDS_PER_QUERY).flatMapTo(mutableSetOf(), ::stillListed)
        if (gone.isEmpty()) return finished
        synchronized(this) {
            finishedPicks.edit().putStringSet(FINISHED, finishedPicks() - gone).apply()
        }
        return finished - gone
    }

    /** The [ids] MediaStore still lists. No answer keeps them all, since a wrong prune lists a slip twice. */
    private fun stillListed(ids: List<String>): Set<String> {
        val cursor = context.contentResolver.query(
            imageCollection,
            arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.Images.Media._ID} IN (${ids.joinToString(",") { "?" }})",
            ids.toTypedArray(),
            null,
        ) ?: return ids.toSet()
        return cursor.use { rows ->
            val id = rows.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            buildSet { while (rows.moveToNext()) add(rows.getLong(id).toString()) }
        }
    }

    /** A copy: the set SharedPreferences hands out must not be changed in place. */
    private fun finishedPicks(): Set<String> = finishedPicks.getStringSet(FINISHED, null)?.toSet().orEmpty()

    /** Picks settle with the floors, once the run has gone through every one it listed. */
    override suspend fun settle() {
        if (pendingPicks.isNotEmpty()) {
            finish(pendingPicks)
            pendingPicks = mutableSetOf()
        }
        floors.settle()
    }

    override suspend fun retryLater(id: String) = tryAgain(id)

    private fun tryAgain(id: String) {
        pendingPicks.remove(id)
        floors.tryAgain(id)
    }

    /**
     * Below Android 10 a folder is a directory and the column holds a whole file path, so the
     * match is a prefix and not an equality. Above it the bucket is a value in its own right.
     */
    private fun queryFolder(folderId: String, after: Long, cap: Int, skip: Set<String>): List<ListedPicture> {
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val match = if (modern) "$folderColumn = ?" else "$folderColumn LIKE ?"
        val wanted = if (modern) folderId else "$folderId/%"

        val cursor = context.contentResolver.query(
            imageCollection,
            PROJECTION,
            "$match AND ${MediaStore.Images.Media.DATE_ADDED} > ?",
            arrayOf(wanted, after.toString()),
            OLDEST_FIRST,
        ) ?: throw ScanStopped(ImportFailureKind.LibraryNoAnswer, AppText.copy.folders.libraryNoAnswer)

        return cursor.use { it.readRows(cap, skip) }
    }

    /** The rows still there among [ids]. No answer is none of them: they stay on their list for the next scan. */
    private fun queryPictures(ids: Set<String>): List<ListedPicture> {
        if (ids.isEmpty()) return emptyList()
        val cursor = context.contentResolver.query(
            imageCollection,
            PROJECTION,
            "${MediaStore.Images.Media._ID} IN (${ids.joinToString(",") { "?" }})",
            ids.toTypedArray(),
            OLDEST_FIRST,
        )
        return cursor?.use { it.readRows(cap = ids.size, skip = emptySet()) }.orEmpty()
    }

    /** Stops once [cap] is met rather than reading the whole folder and dropping the tail; [skip] does not count. */
    private fun Cursor.readRows(cap: Int, skip: Set<String>): List<ListedPicture> {
        val id = getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        val addedAt = getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
        val takenAt = getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
        val savedAt = getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)

        return generateSequence { if (moveToNext()) Row(getLong(id), getLong(addedAt), getLong(takenAt), getLong(savedAt)) else null }
            .filter { it.id.toString() !in skip }
            .takeWholeSeconds(cap) { it.addedAtSeconds }
            .map { ListedPicture(it.id.toString(), it.addedAtSeconds, it.capturedAtEpochMillis, it.fileSavedAtEpochMillis) }
    }

    /** Null for an id that is not a MediaStore row — one left over from a build wired differently. */
    private fun pictureAt(id: String): Uri? =
        id.toLongOrNull()?.let { ContentUris.withAppendedId(imageCollection, it) }

    private data class Row(val id: Long, val addedAtSeconds: Long, val takenAtMillis: Long, val savedAtSeconds: Long) {

        /**
         * NFR-4 sweeps a failed slip seven days after the picture was taken, so the age has to be
         * the picture's. A slip is a screenshot and screenshots carry no EXIF date, which leaves
         * the moment MediaStore first saw the file as the closest honest stand-in.
         */
        val capturedAtEpochMillis: Long
            get() = if (takenAtMillis > 0) takenAtMillis else addedAtSeconds * MILLIS_PER_SECOND

        /** Kept by some phones in a move, where [addedAtSeconds] is the day of the move. */
        val fileSavedAtEpochMillis: Long?
            get() = savedAtSeconds.takeIf { it > 0 }?.times(MILLIS_PER_SECOND)
    }
}

/** [PictureMarks] on Android. */
private class PreferencesPictureMarks(private val preferences: () -> SharedPreferences) : PictureMarks {

    /** A copy: the set SharedPreferences hands out must not be changed in place. */
    override fun read(list: String): Set<String> = preferences().getStringSet(list, null)?.toSet().orEmpty()

    /** `commit` and not `apply`, for the promise in [PictureMarks.write]. No scan runs on the main thread. */
    @SuppressLint("ApplySharedPref")
    override fun write(list: String, marks: Set<String>) {
        preferences().edit().putStringSet(list, marks).commit()
    }
}

/**
 * A watched folder is identified by its bucket, so the scan asks for that and not for a name.
 * `BUCKET_ID` only exists from Android 10; below it the folder is the parent directory of the
 * absolute path, deprecated since — but this app still runs on Android 8 (NFR-10), and
 * [MediaStoreFolderCatalog] hands out the same two identities.
 */
@Suppress("DEPRECATION")
private val folderColumn: String
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.BUCKET_ID
    } else {
        MediaStore.Images.Media.DATA
    }

internal val imageCollection: Uri
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
