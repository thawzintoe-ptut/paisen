package com.ptut.expense.importer

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.EvidenceRetention
import com.ptut.expense.domain.ForeignAmount
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.ImportFailureKind
import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.folders.FolderReadTally
import com.ptut.expense.domain.rules.BuiltInShops
import com.ptut.expense.domain.rules.MerchantRule
import com.ptut.expense.domain.rules.RuleEngine
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.slip.ConfirmUndo
import com.ptut.expense.domain.slip.ConfirmedSlip
import com.ptut.expense.domain.slip.FiledSlip
import com.ptut.expense.domain.slip.ImportStore
import com.ptut.expense.domain.slip.KPlusThaiSlip
import com.ptut.expense.domain.slip.QueuedSlipEntry
import com.ptut.expense.domain.slip.SlipField
import com.ptut.expense.domain.slip.SlipParser
import com.ptut.expense.domain.slip.SlipRead
import com.ptut.expense.domain.slip.ThaiReading
import com.ptut.expense.domain.slip.direction
import com.ptut.expense.domain.slip.isPaymentId
import com.ptut.expense.domain.usage.UsageCount
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageReason
import com.ptut.expense.platform.ocr.SlipTextReader
import com.ptut.expense.platform.photos.SlipCandidate
import com.ptut.expense.platform.photos.SlipSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import okio.ByteString.Companion.toByteString
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Enough for one run's pictures to wait for a slow listener. */
private const val LANDINGS_BUFFER = 64

/** #143: how long a run that met no slip stays in the journal. */
private val EMPTY_RUN_KEEP = 30.days

/** How far back a folder's slips are asked about, when no rule can file them. */
private val ASKED_FOR = 30.days

/** What one run did. Every count is a different story the banner and Activity can tell. */
data class ImportSummary(
    val outcome: ImportOutcome,
    val found: Int,
    val filed: Int,
    val queued: Int,
    val alreadySeen: Int,
    /**
     * Folder images that read as no slip at all, and were skipped. An unread slip is in [queued] (#113),
     * and so is any picture shared by hand. With Thai off it includes the folders' [thaiSlips].
     */
    val unreadable: Int,
    /** K PLUS slips saved in Thai: from a folder with Thai off in [unreadable] (#143), else new in [filed] or [queued] (#144). */
    val thaiSlips: Int = 0,
    /** #141: what this run filed, oldest first, for the slip notification. */
    val filedSlips: List<FiledNotice> = emptyList(),
    /** How many of [queued] are another bank's, which never file themselves. */
    val newKinds: Int = 0,
)

/** #141: one slip this run filed, enough to name it in a notification and open it for a fix. */
data class FiledNotice(val transactionId: String, val amount: Satang, val counterparty: String, val categoryId: String)

/**
 * Where one picture went on a run (#219), so a slip shared in by hand can say so. [NotReadYet]: the
 * reader failed and the picture waits for the next run. [Gone]: the picture went before it was read.
 * [Unread] and [ThaiSlip] (#143) wait in To check too, with nothing read. Only a shared picture lands there.
 */
enum class SlipPlace { Filed, ToCheck, AlreadyRecorded, NotReadYet, Gone, Unread, ThaiSlip }

data class SlipLanding(
    val candidateId: String,
    val place: SlipPlace,
    /** The slip's own time, for [SlipPlace.Filed] only. */
    val occurredAtEpochMillis: Long? = null,
)

/**
 * The whole slip pipeline: enumerate, hash, dedupe, read, parse, classify, commit or queue,
 * journal, sweep. No screen touches it, and both platform seams are interfaces, so every rule
 * below runs in the host suite.
 *
 * Dedupe is two tiers, and they answer different questions. The hash asks "have I seen this
 * file?" and catches a rescan of the same folder. The content key — reference, amount, instant —
 * asks "have I seen this payment?" and catches a re-photograph, where the bytes are new but the
 * slip is not. Neither alone is enough: two slips can share a merchant, an amount and an hour and
 * still be two payments, which is why the reference is in the key and the merchant is not.
 */
@OptIn(ExperimentalUuidApi::class)
class SlipImporter(
    private val source: SlipSource,
    private val reader: SlipTextReader,
    private val store: ImportStore,
    private val clock: Clock = Clock.System,
    /**
     * FR-5's counter. Defaulted away because most of this class has nothing to do with folders,
     * and a run over the share inbox alone has nothing to report to one.
     */
    private val folders: FolderReadTally = FolderReadTally { _, _ -> },
    /**
     * NFR-4's window, asked for rather than held. The reader can change it, this class is a
     * `single`, and a value read once at construction would keep sweeping on the old schedule
     * until the process restarted. Defaulted so a test that is not about retention says nothing.
     */
    private val retention: () -> Duration = { EvidenceRetention },
    /** #26: whose phone this is, so a slip that names them as recipient reads as money in. */
    private val owner: SlipOwnerBook = SlipOwnerBook.Unknown,
    /** #115: a count per slip filed by itself; never what the slip said. */
    private val usage: UsageLog = UsageLog.None,
    /** #33: Myanmar wallet receipts, debug builds only until one real receipt per wallet has read. */
    private val readsWallets: Boolean = true,
    /** #144: K PLUS slips in Thai, other banks' slips, and one payment known by its bank id. Off reads every slip as before. */
    private val readsThai: ThaiReading = ThaiReading.Off,
    /** #146: keys of listed shops the reader forgot; their slips ask again instead of filing. */
    private val askedShops: () -> Set<String> = { emptySet() },
    /** What the groups on this phone know about a slip, asked before a rule may file it. */
    private val groupSlips: GroupSlips = GroupSlips.None,
    /** Where a run hashes and parses: off the main thread, since Check now starts one from a screen. */
    private val work: CoroutineContext = Dispatchers.Default,
    /** [SlipParser.parse], named so a test can stand a parser that fails in its place. */
    private val parse: (lines: List<String>, readsWallets: Boolean, readsThai: ThaiReading) -> SlipRead = SlipParser::parse,
    /**
     * Injected so a test can name the row it wrote. Random everywhere else, and last so the tests
     * that name one keep reading it as a trailing lambda.
     */
    private val newId: () -> String = { Uuid.random().toString() },
) {

    /**
     * #17 gave Android two triggers — a periodic job, and a scan when the app opens or a slip is
     * shared — and WorkManager will run them at the same time. Two runs over one folder journal
     * two runs for one piece of work, and the folder scan's own marker would settle for a batch
     * the other run had not finished, which loses whatever it had not reached. The second caller
     * waits instead, and then finds a folder the first one has already emptied.
     */
    private val scanning = Mutex()

    private val running = MutableStateFlow(false)

    /** #141: this run's filed slips. Only touched under [scanning]'s lock, one run at a time. */
    private val filedNow = mutableListOf<FiledNotice>()

    /** #144: the Thai slips this run filed or queued. One already waiting was counted by the run that queued it. */
    private var thaiNow = 0

    /** #146: the categories the reader holds, read once a run rather than once a slip; null until asked. */
    private var categoriesThisRun: Result<Set<String>?>? = null

    /**
     * Whether a scan is happening right now, so the freshness chip can say so.
     *
     * Page 05 makes this a correctness problem rather than a flourish: "A still dot and a scanning
     * dot must not look the same — that ambiguity is the whole failure the spec is written
     * against." The mutex above already knows, and knowing it privately is what left the chip
     * unable to tell a working importer from a stopped one.
     *
     * It stays true across a queued second caller, because from the reader's side one scan waiting
     * on another is still a scan running.
     */
    val isScanning: StateFlow<Boolean> = running.asStateFlow()

    /** Confirmed slips whose Undo is still offered, by picture id. */
    private val undoable = MutableStateFlow<Map<String, ConfirmUndo>>(emptyMap())

    private val left = MutableStateFlow(0)

    /** 03b: slips this run still has to read, for "Reading 3 new slips…". Zero between runs. */
    val slipsLeft: StateFlow<Int> = left.asStateFlow()

    // Dropped when nobody listens: only a share that is waiting for its own slip reads this.
    private val landed = MutableSharedFlow<SlipLanding>(
        extraBufferCapacity = LANDINGS_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Each picture's result as the run reaches it. A folder picture that is no slip has none. */
    val landings: SharedFlow<SlipLanding> = landed.asSharedFlow()

    suspend fun run(): ImportSummary = withContext(work) {
        scanning.withLock {
            running.value = true
            try {
                scanAndImport()
            } finally {
                running.value = false
                left.value = 0
            }
        }
    }

    private suspend fun scanAndImport(): ImportSummary {
        val run = ImportRun(
            id = newId(),
            startedAtEpochMillis = now(),
            finishedAtEpochMillis = null,
            outcome = ImportOutcome.Running,
            slipsFound = 0,
            failureReason = null,
        )
        store.startRun(run)
        val summary = try {
            importAll(run)
        } catch (stopped: Throwable) {
            // A row left Running reads as a scan still going for ever. A stop has no reason of its own, so Today says it stopped.
            val cancelled = stopped is CancellationException
            val reason = if (cancelled) null else stopped.reason()
            withContext(NonCancellable) { runSuspendCatching { run.failed(reason, ImportFailureKind.Other, counted = !cancelled) } }
            throw stopped
        }
        // Outside the catch: the run is journalled by now, and a sweep that fails must not rewrite it.
        if (summary.outcome == ImportOutcome.Success) sweep()
        // Only runs that met a slip: the 15-minute runs that find nothing are most runs, and say nothing.
        if (summary.found - summary.alreadySeen > 0) {
            usage.log(
                UsageEvent.ImportFound,
                mapOf(
                    UsageKey.Filed to UsageCount(summary.filed),
                    UsageKey.Queued to UsageCount(summary.queued),
                    UsageKey.Unreadable to UsageCount(summary.unreadable),
                    UsageKey.Thai to UsageCount(summary.thaiSlips),
                ),
            )
        }
        return summary
    }

    private suspend fun importAll(run: ImportRun): ImportSummary {
        val scan = runSuspendCatching { source.candidates() }
        val stopped = scan.exceptionOrNull()
        // A slip shared by hand does not need the folders, so it is read even when they cannot be.
        val candidates = scan.getOrElse { (it as? PartlyScanned)?.found.orEmpty() }

        val rules = store.rules()
        filedNow.clear()
        thaiNow = 0
        categoriesThisRun = null
        var tally = Tally()
        val readPerFolder = mutableMapOf<String, Int>()
        // The folders this run's rows came from, for Activity's line (#170).
        val folderNames = LinkedHashSet<String>()
        var found = candidates.size
        left.value = candidates.count { !it.again }
        for (candidate in candidates) {
            val outcome = importOne(candidate, rules)
            if (!candidate.again) left.value = (left.value - 1).coerceAtLeast(0)
            // A damaged picture fails on every scan. It is nothing new, and nothing the reader waits for.
            if (candidate.again && outcome.hasNoSlip) found-- else tally = tally.plus(outcome)
            if (outcome.isAReading && candidate.folderId != null) {
                readPerFolder[candidate.folderId] = (readPerFolder[candidate.folderId] ?: 0) + 1
            }
            if (outcome.wroteARow) candidate.folderName?.let(folderNames::add)
        }
        tally = tally.copy(thai = tally.thai + thaiNow)
        // Once per folder rather than once per slip: a run over a folder of three hundred is one
        // write, and the counter the badge reads never sees a half-finished run.
        readPerFolder.forEach { (id, read) -> folders.addSlipsRead(id, read) }
        // Only now, with every picture reached: a run that dies first lists the batch again. A floor not written does the same.
        // Folders that were not listed keep their marks.
        if (stopped == null) runSuspendCatching { source.settle() }

        val read = run.copy(
            slipsFound = found,
            filed = tally.filed,
            queued = tally.queued,
            folders = folderNames.toList(),
            thaiSlips = tally.thai,
        )
        // US-8: a run that could not scan is a failure. A run that scanned and found nothing
        // is not — collapsing the two is how an import breaks while the banner stays green.
        if (stopped != null) {
            read.failed(reason = stopped.reason(), kind = (stopped as? ScanStopped)?.kind ?: ImportFailureKind.Other)
            return tally.summarise(ImportOutcome.Failure, found, filedNow.toList())
        }
        store.finishRun(read.copy(finishedAtEpochMillis = now(), outcome = ImportOutcome.Success))
        return tally.summarise(ImportOutcome.Success, found, filedNow.toList())
    }

    /**
     * FR-11: the reader answered the question, so the slip is filed and the merchant remembered.
     * The picture goes with it — a confirmed slip is evidence for a row that now exists.
     *
     * The writes commit before the delete, for the same reason they do when the importer files a
     * slip on its own: a delete that succeeds ahead of a commit that fails loses the evidence.
     */
    suspend fun confirm(slip: ConfirmedSlip) {
        store.confirm(slip)
        // The row is filed and its hash kept, so a picture that would not delete is not a failed save.
        runSuspendCatching { source.delete(slip.queuedSlipId) }
    }

    /** [confirm] with its picture kept until [settleConfirm], so [undoConfirm] can put the slip back whole. */
    suspend fun confirmUndoable(slip: ConfirmedSlip) = leaveUndoable(slip.queuedSlipId) { store.confirm(slip) }

    /** [write] takes a slip out of To check some other way, as a group payment does, and the same Undo puts it back. */
    suspend fun leaveUndoable(queuedSlipId: String, write: suspend () -> ConfirmUndo) {
        // Held before the write: a scan that meets the new hash in between would delete the picture.
        undoable.update { it + (queuedSlipId to ConfirmUndo {}) }
        try {
            val undo = write()
            undoable.update { it + (queuedSlipId to undo) }
        } catch (failed: Throwable) {
            undoable.update { it - queuedSlipId }
            throw failed
        }
    }

    suspend fun undoConfirm(queuedSlipId: String) {
        val undo = undoable.value[queuedSlipId] ?: return
        try {
            undo()
        } finally {
            undoable.update { it - queuedSlipId }
        }
    }

    /** The Undo has gone, so the picture can go too. If the app dies first, the next scan deletes it by its hash. */
    suspend fun settleConfirm(queuedSlipId: String) {
        if (queuedSlipId !in undoable.value) return
        undoable.update { it - queuedSlipId }
        runSuspendCatching { source.delete(queuedSlipId) }
    }

    /**
     * FR-8: the reader looked at a queued slip and said no. The row goes and so does the picture.
     *
     * It lives here rather than on the ledger because this class owns a slip picture's whole life:
     * it is the only thing that deletes one, whether the slip was filed, swept or refused. Two
     * owners of one delete is how an orphaned image outlives the row that explained it.
     */
    suspend fun discard(id: String) {
        store.discard(id)
        source.delete(id)
    }

    /**
     * NFR-4: a failed slip keeps its picture for as long as the reader chose, and loses it after.
     * Runs on its own as well as after a run, because an app that has not imported for a month
     * must still let go of the evidence.
     *
     * A shortened window takes effect here and nowhere else. This is the only thing in the app
     * that deletes a slip picture, so a screen that shortened the window by deleting as well is
     * how an orphaned image outlives the row that explained it.
     */
    suspend fun sweep() {
        val cutoff = now() - retention().inWholeMilliseconds
        store.expireEvidenceOlderThan(cutoff).forEach { source.delete(it) }
        // The journal is a log: a month of empty runs is enough to read back, and a failed prune costs nothing.
        runSuspendCatching { store.pruneEmptyRuns(now() - EMPTY_RUN_KEEP.inWholeMilliseconds) }
    }

    private suspend fun importOne(candidate: SlipCandidate, rules: List<MerchantRule>): Outcome {
        val bytes = source.bytesOf(candidate.id) ?: return Outcome.Gone.also { land(candidate, SlipPlace.Gone) }
        val hash = bytes.toByteString().sha256().hex()

        if (store.isImported(hash)) return alreadyFiled(candidate)
        if (groupSlips.isPaid(hash, reference = null)) return alreadyPaid(candidate, hash)

        val lines = runSuspendCatching { reader.read(bytes) }.getOrElse {
            // One unreadable slip does not fail the run. The picture stays, and the scan lists it again.
            return notReadYet(candidate)
        }

        // The text is the reader's guess at a picture anyone can share in, so a parser that throws on it stops this slip only.
        // A parser that throws on this text throws every time, so it is not tried again.
        val read = runSuspendCatching { parse(lines, readsWallets, readsThai) }.getOrElse { return notReadYet(candidate, retry = false) }
            .withoutAMisreadDate(candidate)
        // Asked again: the reader can confirm this slip from To check while its text is being read.
        if (store.isImported(hash)) return alreadyFiled(candidate)
        val newKind = read is SlipRead.Partial && read.newKind
        // Another bank's number can be a biller's own, printed every month: Check slip says it is saved, and asks.
        val ownId = !newKind || KPlusThaiSlip.recognises(lines)
        val paymentId = (read as? SlipRead.Readable)?.reference?.takeIf { ownId && it.isPaymentId() }
        if (groupSlips.isPaid(hash, paymentId)) return alreadyPaid(candidate, hash)
        // #26: the bank app's own folder holds only your payments, so its sender is you.
        if (read is SlipRead.Readable && !newKind && candidate.isBankFolder()) read.sender?.let(owner::learnFrom)
        // #33: a wallet receipt that shows its own direction (a minus sign, a "To") is believed first.
        val direction = (read as? SlipRead.Readable)?.let { it.knownDirection ?: it.direction(owner.name()) } ?: Direction.Expense
        val unreadCopy = unreadCopyOf(hash, read)
        if (unreadCopy == null && ownId) knownPayment(candidate, hash, read)?.let { return it }

        val isASlip = SlipParser.hasSlipLabels(lines, readsWallets, readsThai)
        val readsAsThai = if (read is SlipRead.Unreadable) {
            // With Thai read, one that is still no slip is a failed transfer, not a slip in the wrong language.
            SlipParser.readsAsThaiSlip(lines) && (readsThai == ThaiReading.Off || isASlip)
        } else {
            readsThai != ThaiReading.Off && KPlusThaiSlip.recognises(lines)
        }
        val outcome = when (read) {
            // FR-7: an amount the reader had to guess at is checked against the picture before it is filed.
            is SlipRead.Complete if SlipField.Amount in read.lowConfidence ->
                queue(candidate, hash, read.seenFrom(direction), ReviewReason.AmountUnclear, direction)

            is SlipRead.Complete -> file(candidate, hash, read.seenFrom(direction), rules, direction)

            is SlipRead.Partial if newKind ->
                if (candidate.isTooOldToAsk(read.occurredAtEpochMillis)) leaveOut(candidate, hash) else queue(candidate, hash, read.seenFrom(direction), ReviewReason.NewKind, direction)

            // The amount read and the shop did not, as a Thai name on Android.
            is SlipRead.Partial if read.counterparty.isBlank() && read.amount != null && SlipField.Amount !in read.lowConfidence ->
                queue(candidate, hash, read.seenFrom(direction), ReviewReason.NewMerchant, direction)

            // FR-7: the amount did not read. It is queued with that field still empty.
            is SlipRead.Partial -> queue(candidate, hash, read.seenFrom(direction), ReviewReason.AmountUnclear, direction)

            SlipRead.Unreadable -> when {
                // Someone chose this picture, so it is meant as a slip: they type in what did not read.
                candidate.isSharedByHand() -> queueUnread(candidate, hash, if (readsAsThai) SlipPlace.ThaiSlip else SlipPlace.Unread)

                isASlip && candidate.isTooOldToAsk() && !SlipParser.hasSlipLabels(lines, readsWallets) -> leaveOut(candidate, hash)

                // An unread slip is only its picture, so the sweep that ends this run would take it off To check again.
                isASlip && candidate.capturedAtEpochMillis < now() - retention().inWholeMilliseconds -> leaveOut(candidate, hash)

                // #113: a slip that read no shop becomes a hand entry. An image with no slip labels is not a slip.
                isASlip -> queueUnread(candidate, hash)

                else -> {
                    // Not a slip, so the picture has no job left.
                    source.delete(candidate.id)
                    // #143: still dropped, but counted, so Today can say why nothing was filed.
                    if (readsAsThai) Outcome.ThaiSlip else Outcome.Unreadable
                }
            }
        }
        // After the write, as with a picture: this copy says all the other did, and the amount.
        if (unreadCopy != null && outcome.wroteARow) discard(unreadCopy)
        if (readsAsThai && outcome.wroteARow) thaiNow++
        return outcome
    }

    /**
     * A folder switched on today can hold a year of slips to ask about. By hand, any of them still comes in.
     * [printedAt] and the file's own date count too: a new phone dates every old picture to the day it was moved.
     */
    private fun SlipCandidate.isTooOldToAsk(printedAt: Long? = null): Boolean =
        !isSharedByHand() && listOfNotNull(capturedAtEpochMillis, fileSavedAtEpochMillis, printedAt).min() < now() - ASKED_FOR.inWholeMilliseconds

    /**
     * A new kind of slip dated after its own picture, or on that very day of another year, had its year misread: 2596
     * or 2568 for 2569. Believed, it would leave this month, or be left out as too old, without a word.
     */
    private fun SlipRead.withoutAMisreadDate(candidate: SlipCandidate): SlipRead {
        val printedAt = (this as? SlipRead.Partial)?.takeIf { it.newKind }?.occurredAtEpochMillis ?: return this
        val printedOn = printedAt.dateIn(HomeTime)
        val takenOn = candidate.capturedAtEpochMillis.dateIn(HomeTime)
        val anotherYear = listOf(takenOn, takenOn.minus(1, DateTimeUnit.DAY)).any {
            it.year != printedOn.year && it.month == printedOn.month && it.day == printedOn.day
        }
        if (!anotherYear && printedAt <= candidate.capturedAtEpochMillis + 1.days.inWholeMilliseconds) return this
        return copy(occurredAtEpochMillis = null, lowConfidence = lowConfidence + SlipField.Date)
    }

    /** Dropped as a picture with no slip on it is, unless it already waits in To check. */
    private suspend fun leaveOut(candidate: SlipCandidate, hash: String): Outcome =
        stillWaiting(candidate, hash) ?: Outcome.Unreadable.also { source.delete(candidate.id) }

    private suspend fun alreadyFiled(candidate: SlipCandidate): Outcome {
        // Seen before, so the picture has no job left. Deleting one already gone is not an error.
        if (candidate.id !in undoable.value) source.delete(candidate.id)
        land(candidate, SlipPlace.AlreadyRecorded)
        return Outcome.AlreadySeen
    }

    /** The slip paid a friend back. Kept for spending too, it still waits in To check, which shows this picture. */
    private suspend fun alreadyPaid(candidate: SlipCandidate, hash: String): Outcome =
        stillWaiting(candidate, hash) ?: alreadyFiled(candidate)

    /** Null unless To check holds this slip. Its own picture stays there as the evidence; another copy has no job left. */
    private suspend fun stillWaiting(candidate: SlipCandidate, hash: String): Outcome? {
        val picture = store.queuedPictureFor(hash) ?: return null
        if (picture != candidate.id) source.delete(candidate.id)
        land(candidate, SlipPlace.ToCheck)
        return Outcome.AlreadySeen
    }

    /** #144: a copy of this payment waiting in To check with no amount, which [read] has. */
    private suspend fun unreadCopyOf(hash: String, read: SlipRead): String? {
        val reference = (read as? SlipRead.Complete)?.reference?.takeIf { readsThai != ThaiReading.Off && it.isPaymentId() } ?: return null
        // A picture with a row of its own is not a new copy.
        if (store.isReferenceFiled(reference) || store.queuedPictureFor(hash) != null) return null
        return store.queuedWithoutAmount(reference, hash)
    }

    /**
     * #144: the same payment from another picture, or in the other language, or null when it is new.
     * Only the bank's id says so: two copies can differ in shop, and in the minute their date reads as.
     */
    private suspend fun knownPayment(candidate: SlipCandidate, hash: String, read: SlipRead): Outcome? {
        val slip = read as? SlipRead.Readable ?: return null
        val reference = slip.reference?.takeIf { readsThai != ThaiReading.Off && it.isPaymentId() } ?: return null
        val filed = store.isReferenceFiled(reference)
        if (!filed && !store.isReferenceQueued(reference, hash)) return null
        // Its own row in To check still shows this picture, so it stays until the reader answers.
        if (store.queuedPictureFor(hash) == candidate.id) {
            land(candidate, SlipPlace.ToCheck)
            return Outcome.AlreadySeen
        }
        // A queued copy's hash is not kept: a slip discarded from To check can be sent again (FR-8).
        if (filed) store.recordImported(hash, slip.occurredAtEpochMillis ?: candidate.capturedAtEpochMillis)
        source.delete(candidate.id)
        land(candidate, if (filed) SlipPlace.AlreadyRecorded else SlipPlace.ToCheck)
        return Outcome.AlreadySeen
    }

    private suspend fun notReadYet(candidate: SlipCandidate, retry: Boolean = true): Outcome {
        if (retry) source.retryLater(candidate.id)
        land(candidate, SlipPlace.NotReadYet)
        return Outcome.Unreadable
    }

    private fun land(candidate: SlipCandidate, place: SlipPlace, occurredAtEpochMillis: Long? = null) {
        landed.tryEmit(SlipLanding(candidate.id, place, occurredAtEpochMillis))
    }

    private suspend fun heldCategories(): Set<String>? =
        (categoriesThisRun ?: Result.success(store.categoryIds()).also { categoriesThisRun = it }).getOrNull()

    private suspend fun file(
        candidate: SlipCandidate,
        hash: String,
        read: SlipRead.Complete,
        rules: List<MerchantRule>,
        direction: Direction,
    ): Outcome {
        // Only an answer takes a slip out of To check. A rule learned or a debt closed since would file it a second time.
        stillWaiting(candidate, hash)?.let { return it }

        // #144: no name to look a rule up by. NewMerchant and not Unreadable, whose rows go after seven days.
        if (read.counterparty.isBlank()) return queue(candidate, hash, read, ReviewReason.NewMerchant, direction)

        if (read.currency == Home.money.code && groupSlips.asksAbout(read, direction)) {
            return queue(candidate, hash, read, ReviewReason.GroupPayment, direction)
        }

        val rule = RuleEngine.ruleFor(read.counterparty, rules, direction)
            // #146: a shop everyone knows needs no question; the reader's own rule above still wins.
            ?: BuiltInShops.ruleFor(read.counterparty, direction)?.takeIf { builtIn ->
                builtIn.id.removePrefix(BuiltInShops.ID_PREFIX) !in askedShops() && heldCategories()?.contains(builtIn.categoryId) != false
            }
            // FR-11: the first slip from a merchant is a question, not a guess. Every one after
            // it is filed without asking, because by then the reader has answered.
            ?: return queue(candidate, hash, read, ReviewReason.NewMerchant, direction)

        // #33, #44: a slip in another currency needs a rate before it becomes home money. The first
        // asks; later ones use the last. A K PLUS slip in a kyat ledger is such a slip.
        val foreign = if (read.currency == Home.money.code) {
            null
        } else {
            val rate = store.rateFor(read.currency) ?: return queue(candidate, hash, read, ReviewReason.RateNeeded, direction)
            ForeignAmount(read.currency, read.amount.toMinorUnits(), rate)
        }

        val transactionId = newId()
        val written = store.file(
            FiledSlip(
                transactionId,
                hash,
                read,
                rule.categoryId,
                filedAtEpochMillis = now(),
                folder = candidate.folderName,
                ruleId = rule.id.ifEmpty { null },
                direction = if (rule.direction == Direction.Saving) Direction.Saving else direction,
                foreign = foreign,
            ),
        )

        // After the write, never before: if this delete fails the picture lingers and the next
        // run recognises it by hash. Deleting first and then failing to commit would lose it.
        source.delete(candidate.id)

        land(candidate, if (written) SlipPlace.Filed else SlipPlace.AlreadyRecorded, read.occurredAtEpochMillis)
        if (written) {
            usage.log(UsageEvent.SlipFiled, mapOf(UsageFlag.Checked to false))
            filedNow += FiledNotice(transactionId, read.amount, read.counterparty, rule.categoryId)
        }
        return if (written) Outcome.Filed else Outcome.AlreadySeen
    }

    /** #33: the last rate saved for [currency], so Check slip opens on it. */
    suspend fun rateFor(currency: String): Rate? = store.rateFor(currency)

    /** Whether the ledger holds a row under this bank reference. */
    suspend fun isReferenceSaved(reference: String): Boolean = store.isReferenceFiled(reference)

    /** Whether the ledger holds this very payment, so it would refuse a second row like it. */
    suspend fun isPaymentSaved(reference: String, amount: Satang, occurredAtEpochMillis: Long): Boolean =
        store.isPaymentFiled(reference, amount, occurredAtEpochMillis)

    private suspend fun queue(
        candidate: SlipCandidate,
        hash: String,
        read: SlipRead.Readable,
        reason: ReviewReason,
        direction: Direction = Direction.Expense,
    ): Outcome = enqueue(
        candidate,
        QueuedSlipEntry(
            id = candidate.id,
            hash = hash,
            counterparty = read.counterparty,
            amount = read.amount,
            // A slip whose date did not read still happened. The photo's own timestamp is
            // the closest honest stand-in, and it keeps the row in the right day bucket.
            occurredAtEpochMillis = read.occurredAtEpochMillis ?: candidate.capturedAtEpochMillis,
            reference = read.reference,
            capturedAtEpochMillis = candidate.capturedAtEpochMillis,
            reason = reason,
            lowConfidence = read.lowConfidence,
            folder = candidate.folderName,
            direction = direction,
            currency = read.currency,
        ),
    )

    /** No shop, no amount, no reference, and the photo's own time: Check slip fills in the rest. */
    private suspend fun queueUnread(candidate: SlipCandidate, hash: String, place: SlipPlace = SlipPlace.ToCheck): Outcome = enqueue(
        candidate,
        QueuedSlipEntry(
            id = candidate.id,
            hash = hash,
            counterparty = "",
            amount = null,
            occurredAtEpochMillis = candidate.capturedAtEpochMillis,
            reference = null,
            capturedAtEpochMillis = candidate.capturedAtEpochMillis,
            reason = ReviewReason.Unreadable,
            folder = candidate.folderName,
        ),
        place,
    )

    private suspend fun enqueue(candidate: SlipCandidate, entry: QueuedSlipEntry, place: SlipPlace = SlipPlace.ToCheck): Outcome {
        val added = store.queue(entry)
        val isTheRowsPicture = added || store.queuedPictureFor(entry.hash) == candidate.id
        // New to the queue or already in it, the slip is waiting in To check either way.
        land(candidate, if (isTheRowsPicture) place else SlipPlace.ToCheck)
        if (added) {
            return when (entry.reason) {
                ReviewReason.Unreadable -> Outcome.QueuedUnread
                ReviewReason.NewKind -> Outcome.QueuedNewKind
                else -> Outcome.Queued
            }
        }

        // The queue already holds this slip. Under this same picture, it is the evidence the
        // review screen shows and it stays until the reader answers or the seven days run out.
        // Under a different one — shared by hand after the scan had found it — this copy has no
        // job left, and the share inbox has no marker to step over it, so leaving it would cost
        // an OCR pass every run for as long as the app is installed.
        if (!isTheRowsPicture) source.delete(candidate.id)

        // Either way it is not work this run did, and counting it would say otherwise.
        return Outcome.AlreadySeen
    }

    private suspend fun ImportRun.failed(reason: String?, kind: ImportFailureKind, counted: Boolean = true) {
        if (counted) usage.log(UsageEvent.ImportFailed, mapOf(UsageKey.Reason to kind.toUsage()))
        store.finishRun(
            copy(
                finishedAtEpochMillis = now(),
                outcome = ImportOutcome.Failure,
                failureReason = reason,
                failureKind = kind,
            ),
        )
    }

    private fun now(): Long = clock.now().toEpochMilliseconds()

    private fun Throwable.reason(): String = message ?: this::class.simpleName.orEmpty()

    private enum class Outcome {
        Filed,
        Queued,
        QueuedNewKind,
        QueuedUnread,
        AlreadySeen,
        Unreadable,

        /** #143: a K PLUS slip saved in Thai. Unreadable too, and counted on its own. */
        ThaiSlip,
        Gone,
        ;

        /**
         * What the "Slips found" badge promises: the reader got a reading out of this picture, on
         * this run. [AlreadySeen] was read on an earlier one and is already in the count, so
         * counting it again would inflate every folder on every rescan.
         */
        val isAReading: Boolean get() = this == Filed || this == Queued || this == QueuedNewKind

        /** Activity names the folder of every row the run wrote, read or not (#170, #113). */
        val wroteARow: Boolean get() = isAReading || this == QueuedUnread

        val hasNoSlip: Boolean get() = this == Unreadable || this == Gone
    }

    private data class Tally(
        val filed: Int = 0,
        val queued: Int = 0,
        val alreadySeen: Int = 0,
        val unreadable: Int = 0,
        val thai: Int = 0,
        val newKinds: Int = 0,
    ) {
        fun plus(outcome: Outcome): Tally = when (outcome) {
            Outcome.Filed -> copy(filed = filed + 1)
            Outcome.Queued, Outcome.QueuedUnread -> copy(queued = queued + 1)
            Outcome.QueuedNewKind -> copy(queued = queued + 1, newKinds = newKinds + 1)
            Outcome.AlreadySeen -> copy(alreadySeen = alreadySeen + 1)
            Outcome.Unreadable -> copy(unreadable = unreadable + 1)
            Outcome.ThaiSlip -> copy(unreadable = unreadable + 1, thai = thai + 1)
            Outcome.Gone -> this
        }

        fun summarise(outcome: ImportOutcome, found: Int, filedSlips: List<FiledNotice> = emptyList()) =
            ImportSummary(outcome, found, filed, queued, alreadySeen, unreadable, thai, filedSlips, newKinds)
    }
}

/**
 * #26: your name as the slips print it. Learned from the bank app's own folder, which only holds
 * your payments, and asked for each slip so a name corrected in Settings counts at once.
 */
interface SlipOwnerBook {
    fun name(): String?

    fun learnFrom(sender: String)

    /** Nothing learned and nothing kept: every slip stays money out, as before #26. */
    object Unknown : SlipOwnerBook {
        override fun name(): String? = null

        override fun learnFrom(sender: String) = Unit
    }
}

/** The share sheet's inbox is the one place a picture comes from with no folder. */
private fun SlipCandidate.isSharedByHand(): Boolean = folderId == null

/** The K PLUS app saves its slips in a folder or album of its own name. */

private fun SlipCandidate.isBankFolder(): Boolean = folderName?.contains(BANK_FOLDER, ignoreCase = true) == true

private const val BANK_FOLDER = "K PLUS"

/**
 * #26: money in is filed under who sent it. The parser's counterparty is the recipient, which on a
 * slip someone sent you is you, so the sender takes its place.
 */
private fun SlipRead.Readable.seenFrom(direction: Direction): SlipRead.Readable {
    val from = sender?.takeIf { direction == Direction.Income } ?: return this
    return when (this) {
        is SlipRead.Complete -> copy(counterparty = from)
        is SlipRead.Partial -> copy(counterparty = from)
    }
}

private fun SlipRead.Complete.seenFrom(direction: Direction): SlipRead.Complete =
    (this as SlipRead.Readable).seenFrom(direction) as SlipRead.Complete

private fun ImportFailureKind.toUsage() = when (this) {
    ImportFailureKind.PhotoAccessDenied -> UsageReason.PhotoDenied
    ImportFailureKind.LibraryNoAnswer -> UsageReason.NoAnswer
    ImportFailureKind.Other -> UsageReason.Other
}

/**
 * What the shared groups on this phone know about a slip. Both answers wait until the groups are read, since a
 * background import can start first and file a friend's money as spending.
 */
interface GroupSlips {
    /** The slip made, or was matched to, a group payment that still stands. */
    suspend fun isPaid(hash: String, reference: String?): Boolean

    /**
     * It names someone I owe this much or more, or who owes me that when [direction] is money in, or someone this
     * payment is already recorded with.
     */
    suspend fun asksAbout(read: SlipRead.Complete, direction: Direction): Boolean

    /** No groups, or the switch is off: every slip is handled as before. */
    object None : GroupSlips {
        override suspend fun isPaid(hash: String, reference: String?): Boolean = false

        override suspend fun asksAbout(read: SlipRead.Complete, direction: Direction): Boolean = false
    }
}
