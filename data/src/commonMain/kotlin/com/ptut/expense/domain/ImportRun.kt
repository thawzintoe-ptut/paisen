package com.ptut.expense.domain

/**
 * US-8's central distinction. A run that scanned and found nothing is a **success** — it proves
 * the pipe still works. A run that could not scan at all is a failure. Collapsing the two is how
 * an import breaks silently while the UI stays green.
 */
enum class ImportOutcome { Running, Success, Failure }

/** #69: why a scan could not run, kept beside the sentence so Today needs no text match to pick the fix. */
enum class ImportFailureKind { PhotoAccessDenied, LibraryNoAnswer, Other }

/**
 * One pass of the importer: what the journal records, and what the Activity screen reads. FR-5.
 *
 * [slipsFound] counts candidates seen, not rows written — "found nothing" and "found ten
 * duplicates" are different stories and the screen tells them apart.
 *
 * [finishedAtEpochMillis] is null while a run is still going — or if it died before it could
 * finish, which is itself evidence and why the row is written when the run starts.
 */
data class ImportRun(
    val id: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long?,
    val outcome: ImportOutcome,
    val slipsFound: Int,
    val failureReason: String?,
    /** Null on a failure journalled before schema 23, which only kept [failureReason]. */
    val failureKind: ImportFailureKind? = null,
    /** What the run wrote: rows filed without asking, and slips it queued for the reader (#170). */
    val filed: Int = 0,
    val queued: Int = 0,
    /** The folders those came from, in the order first met, for Activity's line (#170). */
    val folders: List<String> = emptyList(),
    /** #143: K PLUS slips saved in Thai, which the reader cannot read; dropped like any other non-slip. */
    val thaiSlips: Int = 0,
)

/** How many new pictures one run may read, across every folder together. It goes past this only to finish a second it started. */
const val PICTURES_PER_RUN: Int = 200

/** Each watched folder's even share of a run. */
fun picturesPerFolder(watchedFolders: Int): Int = maxOf(1, PICTURES_PER_RUN / maxOf(1, watchedFolders))

/** A folder that filled its share may hold more pictures than this run could read. */
fun ImportRun.readEverything(watchedFolders: Int): Boolean = slipsFound < picturesPerFolder(watchedFolders)
