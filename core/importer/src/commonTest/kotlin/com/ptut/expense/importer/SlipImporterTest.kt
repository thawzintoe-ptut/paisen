package com.ptut.expense.importer

import app.cash.turbine.test
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ImportFailureKind
import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.rules.MerchantRule
import com.ptut.expense.domain.slip.ConfirmedSlip
import com.ptut.expense.domain.slip.QueuedSlipEntry
import com.ptut.expense.domain.slip.SlipField
import com.ptut.expense.domain.slip.SlipOwner
import com.ptut.expense.domain.slip.SlipParser
import com.ptut.expense.domain.slip.SlipRead
import com.ptut.expense.domain.usage.UsageCount
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageReason
import com.ptut.expense.domain.usage.UsageValue
import com.ptut.expense.platform.ocr.SlipTextReader
import com.ptut.expense.platform.photos.SlipCandidate
import com.ptut.expense.platform.photos.SlipSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.datetime.LocalDate
import okio.ByteString.Companion.toByteString
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class SlipImporterTest {

    private companion object {
        /** Not on #146's list, so its first slip is still a question. */
        const val UNLISTED_SHOP = "KOPI BAR SUKHUMVIT 23"

        /** Split so no fixture line reads as an account number (NFR-5). */
        const val SAVINGS_LAST_FOUR = "48" + "21"
        const val OTHER_LAST_FOUR = "09" + "17"

        const val THAI_SHOP = "ร้านกาแฟ บ้านสวน"
        const val THAI_ID = "016230063832AQR20683"

        fun maskedAccount(lastFour: String) = "xxx-x-x" + lastFour + "-x"
    }

    private val lawson = MerchantRule("LAWSON108_P3793 THE LIVIN", "groceries")
    private val now = Instant.fromEpochMilliseconds(1_755_000_000_000)

    private fun slip(
        merchant: String = "LAWSON108_P3793 THE LIVIN",
        reference: String = "016200000007AQR00007",
        amount: String = "72.00",
        at: String = "15 Aug 26  9:25 AM",
    ) = """
        Payment Completed
        $at
        MR. SOMCHAI J
        KBank
        xxx-x-xxxxx-x
        $merchant
        Transaction ID:
        $reference
        Amount:
        $amount Baht
        Fee:
        0.00 Baht
    """.trimIndent()

    private fun importer(
        source: SlipSource,
        store: InMemoryImportStore,
        clock: Clock = FixedClock(now),
        owner: SlipOwnerBook = SlipOwnerBook.Unknown,
        askedShops: Set<String> = emptySet(),
        usage: UsageLog = UsageLog.None,
        readsThai: Boolean = false,
    ) = SlipImporter(
        source = source,
        reader = FakeSlipTextReader(),
        store = store,
        clock = clock,
        owner = owner,
        askedShops = { askedShops },
        usage = usage,
        readsThai = readsThai,
        // The test's own dispatcher, so the scanning flag and the journal are read in step.
        work = EmptyCoroutineContext,
        newId = { "id-${store.filed.size}-${store.runs.size}" },
    )

    private class FixedClock(private var at: Instant) : Clock {
        override fun now(): Instant = at

        fun advanceBy(millis: Long) {
            at = Instant.fromEpochMilliseconds(at.toEpochMilliseconds() + millis)
        }
    }

    // F3 tier one — file identity

    @Test
    fun `the same bytes seen twice give one row`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        source.add("a.jpg", slip(), capturedAt())

        importer(source, store).run()
        source.add("a.jpg", slip(), capturedAt())
        val second = importer(source, store).run()

        assertEquals(1, store.filed.size)
        assertEquals(1, second.alreadySeen)
        assertEquals(0, second.filed)
    }

    // F3 tier two — content identity

    @Test
    fun `a re-photograph gives one row and is never reported as imported`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        source.add("original.jpg", slip(), capturedAt())
        // New bytes, same payment: a trailing space is enough to change the hash.
        source.add("rephotographed.jpg", slip() + " ", capturedAt())

        val summary = importer(source, store).run()

        assertEquals(1, store.filed.size)
        assertEquals(1, summary.filed)
        assertEquals(1, summary.alreadySeen)
    }

    @Test
    fun `two payments sharing an amount and an hour still give two rows`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        source.add("one.jpg", slip(reference = "016200000007AQR00007"), capturedAt())
        source.add("two.jpg", slip(reference = "016200000011BQR00011"), capturedAt())

        val summary = importer(source, store).run()

        assertEquals(2, store.filed.size)
        assertEquals(2, summary.filed)
    }

    // Classification — FR-11, FR-12

    @Test
    fun `a common shop files its first slip into the list's category`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(), capturedAt())

        val summary = importer(source, store).run()

        assertEquals(1, summary.filed)
        assertEquals("groceries", store.filed.single().categoryId)
        assertEquals("builtin:lawson", store.filed.single().ruleId)
        assertEquals(store.filed.single().id, summary.filedSlips.single().transactionId)
        assertEquals(7_200L, summary.filedSlips.single().amount.raw)
    }

    @Test
    fun `the reader's own rule wins over the common shop list`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(MerchantRule("LAWSON108_P3793 THE LIVIN", "food", id = "mine")))
        source.add("a.jpg", slip(), capturedAt())

        importer(source, store).run()

        assertEquals("food", store.filed.single().categoryId)
    }

    @Test
    fun `a common shop whose category was deleted is asked about`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(categories = setOf("food"))
        source.add("a.jpg", slip(), capturedAt())

        val summary = importer(source, store).run()

        assertEquals(0, summary.filed)
        assertEquals(1, summary.queued)
    }

    @Test
    fun `a common shop the reader forgot is asked about again`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(), capturedAt())

        val summary = importer(source, store, askedShops = setOf("lawson")).run()

        assertEquals(0, summary.filed)
        assertEquals(ReviewReason.NewMerchant, store.queued.single().reason)
    }

    @Test
    fun `a run that meets slips is counted with each number as a range`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(), capturedAt())
        source.add("b.jpg", slip(merchant = UNLISTED_SHOP), capturedAt())
        val usage = CountedUsage()

        importer(source, store, usage = usage).run()

        val counts = mapOf<UsageKey, UsageValue>(
            UsageKey.Filed to UsageCount(1),
            UsageKey.Queued to UsageCount(1),
            UsageKey.Unreadable to UsageCount(0),
            UsageKey.Thai to UsageCount(0),
        )
        assertEquals(listOf(UsageEvent.ImportFound to counts), usage.sent.filter { it.first == UsageEvent.ImportFound })
    }

    @Test
    fun `a run that meets nothing new sends nothing`() = runTest {
        val usage = CountedUsage()

        importer(FakeSlipSource(), InMemoryImportStore(), usage = usage).run()

        assertEquals(emptyList(), usage.sent)
    }

    @Test
    fun `a run that cannot scan is counted with its reason`() = runTest {
        val usage = CountedUsage()

        importer(FakeSlipSource().apply { scanFails = true }, InMemoryImportStore(), usage = usage).run()

        assertEquals(listOf(UsageEvent.ImportFailed to mapOf<UsageKey, UsageValue>(UsageKey.Reason to UsageReason.Other)), usage.sent)
    }

    @Test
    fun `a merchant with no rule is asked about rather than filed`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(merchant = UNLISTED_SHOP), capturedAt())

        val summary = importer(source, store).run()

        assertEquals(0, store.filed.size)
        assertEquals(1, summary.queued)
        assertEquals(ReviewReason.NewMerchant, store.queued.single().reason)
    }

    /** Home's Saved today block reads this. The date printed on the slip says nothing about it. */
    @Test
    fun `a filed slip carries the time of the run that filed it`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        val clock = FixedClock(now).apply { advanceBy(1.minutes.inWholeMilliseconds) }
        source.add("a.jpg", slip(), capturedAt())

        importer(source, store, clock).run()

        assertEquals(
            now.toEpochMilliseconds() + 1.minutes.inWholeMilliseconds,
            store.filed.single().filedAtEpochMillis,
        )
    }

    @Test
    fun `a slip with no readable shop is queued as an unread slip at the photo time and keeps its picture`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        source.add("glare.jpg", SlipTranscripts.unreadable, capturedAt())

        val summary = importer(source, store).run()

        assertEquals(0, store.filed.size)
        val queued = store.queued.single()
        assertEquals(ReviewReason.Unreadable, queued.reason)
        assertEquals("", queued.counterparty)
        assertEquals(null, queued.amount)
        assertEquals(capturedAt(), queued.occurredAtEpochMillis)
        assertEquals(1, summary.queued)
        assertEquals(0, summary.unreadable)
        assertContentEquals(listOf("glare.jpg"), source.remaining.toList())
    }

    @Test
    fun `a K PLUS slip saved in Thai is dropped like a non-slip and counted on the run`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        // What the Latin reader keeps of a Thai slip: noise, the time, the id and the amount.
        source.add("thai.jpg", "uaoxlaiau\n14 a.A. 69 12:41 u.\n016231184545BPM04321\n50.00", capturedAt())
        source.add("chat.jpg", "see you at 6\nok", capturedAt())

        val summary = importer(source, store).run()

        assertEquals(2, summary.unreadable)
        assertEquals(1, summary.thaiSlips)
        assertEquals(1, store.runs.single().thaiSlips)
        assertTrue(store.queued.isEmpty())
    }

    // #144 — K PLUS slips saved in Thai

    /** What Vision returns on iOS for a made-up Thai slip. */
    private fun thaiSlip(shop: String = THAI_SHOP, reference: String = THAI_ID, amount: String = "45.00 บาท") = """
        โอนเงินสำเร็จ
        18 ส.ค. 69 06:38 น.
        MR. AUNG K
        ธ.กสิกรไทย
        xxx-x-xxxxx-x
        $shop
        ธ.กสิกรไทย
        xxx-x-xxxxx-x
        เลขที่รายการ:
        $reference
        จำนวน:
        $amount
        ค่าธรรมเนียม:
        0.00 บาท
    """.trimIndent()

    /** The slip of the same payment as [thaiSlip], saved in English. */
    private fun englishTwin() =
        slip(merchant = "BAAN SUAN COFFEE", reference = THAI_ID, amount = "45.00", at = "18 Aug 26  6:38 AM")

    @Test
    fun `a Thai slip from a known shop files itself`() = runTest {
        val source = FakeSlipSource().apply { add("thai.jpg", thaiSlip(), capturedAt()) }
        val store = InMemoryImportStore(listOf(MerchantRule(THAI_SHOP, "food")))

        val summary = importer(source, store, readsThai = true).run()

        assertEquals(1, summary.filed)
        val filed = store.filed.single()
        assertEquals("food", filed.categoryId)
        assertEquals(THAI_SHOP, filed.read.counterparty)
        assertEquals(Satang(4_500), filed.read.amount)
    }

    @Test
    fun `a Thai slip from a new shop asks once and then files`() = runTest {
        val source = FakeSlipSource().apply { add("first.jpg", thaiSlip(), capturedAt()) }
        val store = InMemoryImportStore()
        importer(source, store, readsThai = true).run()
        val asked = store.queued.single()
        assertEquals(ReviewReason.NewMerchant, asked.reason)

        store.confirm(confirmation(of = asked, amount = Satang(4_500)))
        source.add("second.jpg", thaiSlip(reference = "016230070000BQR00002"), capturedAt() + 1)
        val second = importer(source, store, readsThai = true).run()

        assertEquals(1, second.filed)
        assertEquals("food", store.filed.single().categoryId)
    }

    @Test
    fun `a Thai slip with no shop waits as a new shop with its amount`() = runTest {
        val source = FakeSlipSource().apply { add("thai.jpg", thaiSlip(shop = ""), capturedAt()) }
        // A rule with no name must never catch it.
        val store = InMemoryImportStore(listOf(MerchantRule("", "food")))

        importer(source, store, readsThai = true).run()

        val queued = store.queued.single()
        assertEquals(ReviewReason.NewMerchant, queued.reason)
        assertEquals("", queued.counterparty)
        assertEquals(Satang(4_500), queued.amount)
        assertTrue(store.filed.isEmpty())
    }

    @Test
    fun `a Thai slip with no amount waits with the amount empty`() = runTest {
        val source = FakeSlipSource().apply { add("thai.jpg", thaiSlip(amount = "บาท"), capturedAt()) }
        val store = InMemoryImportStore(listOf(MerchantRule(THAI_SHOP, "food")))

        importer(source, store, readsThai = true).run()

        val queued = store.queued.single()
        assertEquals(ReviewReason.AmountUnclear, queued.reason)
        assertNull(queued.amount)
    }

    @Test
    fun `a Thai slip with only its labels waits as unread`() = runTest {
        val source = FakeSlipSource().apply { add("thai.jpg", "เลขที่รายการ:\nจำนวน:", capturedAt()) }
        val store = InMemoryImportStore()

        val summary = importer(source, store, readsThai = true).run()

        assertEquals(ReviewReason.Unreadable, store.queued.single().reason)
        assertEquals(0, summary.unreadable)
        assertTrue("thai.jpg" in source.remaining, "the picture is all there is to check")
    }

    @Test
    fun `the English copy of a filed Thai slip is already seen`() = runTest {
        val source = FakeSlipSource().apply {
            add("thai.jpg", thaiSlip(), capturedAt())
            add("english.jpg", englishTwin(), capturedAt() + 1)
        }
        val store = InMemoryImportStore(listOf(MerchantRule(THAI_SHOP, "food")))
        val importer = importer(source, store, readsThai = true)

        importer.landings.test {
            val summary = importer.run()

            assertEquals(1, summary.filed)
            assertEquals(1, summary.alreadySeen)
            assertEquals(SlipPlace.Filed, awaitItem().place)
            assertEquals(SlipPlace.AlreadyRecorded, awaitItem().place)
        }
        assertTrue(store.queued.isEmpty())
        assertTrue(source.remaining.isEmpty(), "the copy has no job left")
    }

    @Test
    fun `the English copy of a queued Thai slip is already seen even from a known shop`() = runTest {
        val source = FakeSlipSource().apply {
            add("thai.jpg", thaiSlip(), capturedAt())
            add("english.jpg", englishTwin(), capturedAt() + 1)
        }
        val store = InMemoryImportStore(listOf(MerchantRule("BAAN SUAN COFFEE", "food")))
        val importer = importer(source, store, readsThai = true)

        importer.landings.test {
            val summary = importer.run()

            assertEquals(1, summary.alreadySeen)
            assertEquals(SlipPlace.ToCheck, awaitItem().place)
            assertEquals(SlipPlace.ToCheck, awaitItem().place)
        }
        assertTrue(store.filed.isEmpty(), "the payment would be in the ledger and in To check")
        assertEquals("thai.jpg", store.queued.single().id)
        assertEquals(setOf("thai.jpg"), source.remaining)
    }

    @Test
    fun `a second English copy of a queued slip is already seen`() = runTest {
        val source = FakeSlipSource().apply {
            add("one.jpg", slip(merchant = UNLISTED_SHOP), capturedAt())
            add("two.jpg", slip(merchant = UNLISTED_SHOP) + " ", capturedAt() + 1)
        }
        val store = InMemoryImportStore()

        val summary = importer(source, store, readsThai = true).run()

        assertEquals(1, summary.queued)
        assertEquals(1, summary.alreadySeen)
        assertEquals("one.jpg", store.queued.single().id)
    }

    @Test
    fun `a slip discarded from To check can be sent again`() = runTest {
        val source = FakeSlipSource().apply {
            add("thai.jpg", thaiSlip(), capturedAt())
            add("english.jpg", englishTwin(), capturedAt() + 1)
        }
        val store = InMemoryImportStore()
        val importer = importer(source, store, readsThai = true)
        importer.run()

        importer.discard("thai.jpg")
        source.add("again.jpg", englishTwin(), capturedAt() + 2)
        importer.run()

        assertEquals("again.jpg", store.queued.single().id)
    }

    @Test
    fun `a queued slip scanned again keeps its picture`() = runTest {
        val source = FakeSlipSource().apply { add("thai.jpg", thaiSlip(), capturedAt()) }
        val store = InMemoryImportStore()
        val importer = importer(source, store, readsThai = true)

        importer.run()
        val again = importer.run()

        assertEquals(1, again.alreadySeen)
        assertEquals(setOf("thai.jpg"), source.remaining)
        assertEquals(1, store.queued.size)
    }

    /** Both queued while Thai was off, when nothing compared their ids. */
    @Test
    fun `two queued copies of one payment both keep their pictures once Thai is on`() = runTest {
        val source = FakeSlipSource().apply {
            add("one.jpg", slip(merchant = UNLISTED_SHOP), capturedAt())
            add("two.jpg", slip(merchant = UNLISTED_SHOP) + " ", capturedAt() + 1)
        }
        val store = InMemoryImportStore()
        importer(source, store).run()

        importer(source, store, readsThai = true).run()

        assertEquals(2, store.queued.size)
        assertEquals(setOf("one.jpg", "two.jpg"), source.remaining)
    }

    @Test
    fun `a clearer copy takes the place of a queued slip that read no amount`() = runTest {
        val source = FakeSlipSource().apply { add("blurred.jpg", thaiSlip(amount = "บาท"), capturedAt()) }
        val store = InMemoryImportStore()
        val importer = importer(source, store, readsThai = true)
        importer.run()
        assertNull(store.queued.single().amount)

        source.add("clear.jpg", thaiSlip(), capturedAt() + 1)
        importer.run()

        val queued = store.queued.single()
        assertEquals("clear.jpg", queued.id)
        assertEquals(Satang(4_500), queued.amount)
        assertEquals(setOf("clear.jpg"), source.remaining)
    }

    @Test
    fun `a slip with its own row stays in To check when its shop becomes known`() = runTest {
        val source = FakeSlipSource().apply {
            add("blurred.jpg", thaiSlip(amount = "บาท"), capturedAt())
            add("clear.jpg", thaiSlip(), capturedAt() + 1)
        }
        val store = InMemoryImportStore(listOf(MerchantRule(THAI_SHOP, "food")))
        listOf("blurred.jpg" to null, "clear.jpg" to Satang(4_500)).forEach { (id, amount) ->
            store.queue(queuedCopy(id, source.bytesOf(id)!!.toByteString().sha256().hex(), amount))
        }

        importer(source, store, readsThai = true).run()

        assertTrue(store.filed.isEmpty(), "the payment would be in the ledger and in To check")
        assertEquals(setOf("blurred.jpg", "clear.jpg"), source.remaining)
    }

    private fun queuedCopy(id: String, hash: String, amount: Satang?) = QueuedSlipEntry(
        id = id,
        hash = hash,
        counterparty = THAI_SHOP,
        amount = amount,
        occurredAtEpochMillis = capturedAt(),
        reference = THAI_ID,
        capturedAtEpochMillis = capturedAt(),
        reason = ReviewReason.NewMerchant,
    )

    @Test
    fun `two slips that lost their ids are two payments`() = runTest {
        val source = FakeSlipSource().apply {
            add("one.jpg", slip(reference = "Fee:", amount = "72.00"), capturedAt())
            add("two.jpg", slip(reference = "Fee:", amount = "90.00"), capturedAt() + 1)
        }
        val store = InMemoryImportStore(listOf(lawson))

        val summary = importer(source, store, readsThai = true).run()

        assertEquals(2, store.filed.size + store.queued.size)
        assertEquals(0, summary.alreadySeen)
    }

    @Test
    fun `every Thai slip is counted when Thai is on`() = runTest {
        val source = FakeSlipSource().apply {
            add("known.jpg", thaiSlip(), capturedAt())
            add("new.jpg", thaiSlip(shop = "ข้าวมันไก่ ประตูน้ำ", reference = "016230070000BQR00002"), capturedAt() + 1)
        }
        val store = InMemoryImportStore(listOf(MerchantRule(THAI_SHOP, "food")))
        val usage = CountedUsage()

        val summary = importer(source, store, usage = usage, readsThai = true).run()

        assertEquals(2, summary.thaiSlips)
        assertEquals(0, summary.unreadable)
        assertEquals(2, store.runs.single().thaiSlips)
        assertEquals(UsageCount(2), usage.sent.single { it.first == UsageEvent.ImportFound }.second[UsageKey.Thai])
    }

    /** Today and the journal keep a run that met a Thai slip, so a slip still waiting must not count each time. */
    @Test
    fun `a Thai slip still waiting is not counted again by the next run`() = runTest {
        val source = FakeSlipSource().apply { add("thai.jpg", thaiSlip(), capturedAt()) }
        val store = InMemoryImportStore()
        val importer = importer(source, store, readsThai = true)

        importer.run()
        importer.run()

        assertEquals(listOf(1, 0), store.runs.map { it.thaiSlips })
    }

    @Test
    fun `with Thai off two copies of a queued slip are still two rows`() = runTest {
        val source = FakeSlipSource().apply {
            add("one.jpg", slip(merchant = UNLISTED_SHOP), capturedAt())
            add("two.jpg", slip(merchant = UNLISTED_SHOP) + " ", capturedAt() + 1)
        }
        val store = InMemoryImportStore()

        importer(source, store).run()

        assertEquals(2, store.queued.size)
    }

    // #26 — money in

    @Test
    fun `your name is learned only from slips in the bank app's own folder`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        val owner = OwnerInMemory()
        source.add("shot.jpg", slip(reference = "016200000001AQR00001"), capturedAt(), folderName = "Screenshots")
        source.add("a.jpg", slip(reference = "016200000002AQR00002"), capturedAt(), folderName = "K PLUS")
        importer(source, store, owner = owner).run()
        assertNull(owner.owner.name)

        source.add("b.jpg", slip(reference = "016200000003AQR00003"), capturedAt(), folderName = "K PLUS")
        importer(source, store, owner = owner).run()

        assertEquals("MR. SOMCHAI J", owner.owner.name)
    }

    @Test
    fun `a slip that names you as recipient waits in To check as money in and then files itself`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        val owner = OwnerInMemory(SlipOwner(name = "MR. SOMCHAI J"))
        source.add("in1.jpg", received("MS. ANONG W", "MR. SOMCHAI JAIDEE", "016200000010APP00010"), capturedAt())
        importer(source, store, owner = owner).run()

        val asked = store.queued.single()
        assertEquals(Direction.Income, asked.direction)
        assertEquals("MS. ANONG W", asked.counterparty)
        assertEquals(ReviewReason.NewMerchant, asked.reason)

        importer(source, store, owner = owner).confirm(
            confirmation(asked, Satang.ofMinorUnits(50_000)).copy(counterparty = "MS. ANONG W", categoryId = "income", direction = Direction.Income),
        )
        source.add("in2.jpg", received("MS. ANONG W", "MR. SOMCHAI JAIDEE", "016200000011APP00011"), capturedAt())
        importer(source, store, owner = owner).run()

        val filed = store.filed.single()
        assertEquals(Direction.Income, filed.direction)
        assertEquals("income", filed.categoryId)
    }

    @Test
    fun `paying a shop whose account ends in the same four digits stays spending`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson, MerchantRule("FOODLAND RAMA IV", "groceries")))
        val owner = OwnerInMemory(SlipOwner(name = "MR. SOMCHAI J"))
        source.add("shop.jpg", received("MR. SOMCHAI J", "FOODLAND RAMA IV", "016200000015TRF00015", toAccount = maskedAccount(SAVINGS_LAST_FOUR)), capturedAt())

        importer(source, store, owner = owner).run()

        val filed = store.filed.single()
        assertEquals("groceries", filed.categoryId)
        assertEquals(Direction.Expense, filed.direction)
    }

    @Test
    fun `a slip to a payee you filed under savings is filed as saving by itself`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(MerchantRule("LAWSON108_P3793 THE LIVIN", "savings", direction = Direction.Saving)))
        source.add("a.jpg", slip(), capturedAt())

        importer(source, store).run()

        val filed = store.filed.single()
        assertEquals("savings", filed.categoryId)
        assertEquals(Direction.Saving, filed.direction)
    }

    @Test
    fun `paying someone who has paid you still asks under money out`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson, MerchantRule("MS. ANONG W", "income", direction = Direction.Income)))
        val owner = OwnerInMemory(SlipOwner(name = "MR. SOMCHAI J"))
        source.add("out.jpg", slip(merchant = "MS. ANONG W", reference = "016200000012AQR00012"), capturedAt())

        importer(source, store, owner = owner).run()

        assertEquals(0, store.filed.size)
        assertEquals(Direction.Expense, store.queued.single().direction)
    }

    // NFR-4 — the picture

    @Test
    fun `a filed slip loses its picture`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        source.add("a.jpg", slip(), capturedAt())

        importer(source, store).run()

        assertTrue(source.remaining.isEmpty(), "the picture outlived the row it became")
    }

    @Test
    fun `a queued slip keeps its picture so the reader can still see it`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(merchant = UNLISTED_SHOP), capturedAt())

        importer(source, store).run()

        assertContentEquals(listOf("a.jpg"), source.remaining.toList())
    }

    @Test
    fun `evidence older than seven days is swept and the entry stays`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        val clock = FixedClock(now)
        source.add("old.jpg", slip(merchant = UNLISTED_SHOP), capturedAt())

        importer(source, store, clock).run()
        assertContentEquals(listOf("old.jpg"), source.remaining.toList())

        clock.advanceBy(8.days.inWholeMilliseconds)
        importer(source, store, clock).sweep()

        assertTrue(source.remaining.isEmpty(), "the picture outlived its seven days")
        assertEquals(1, store.queued.size, "the entry went with the picture")
    }

    // FR-4 — neither platform may delete a picture K PLUS wrote, so a cold start lists a
    // confirmed slip again, and only its hash says the reader already answered it.

    @Test
    fun `a confirmed slip is not queued again when its picture survives`() = runTest {
        val source = FakeSlipSource().apply { refusesDeletes = true }
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(amount = "1S5.00"), capturedAt())
        importer(source, store).run()

        importer(source, store).confirm(confirmation(of = store.queued.single(), amount = Satang(15_500)))
        val rescan = importer(source, store).run()

        assertTrue(store.queued.isEmpty(), "the slip the reader answered came back to the queue")
        assertEquals(1, rescan.alreadySeen)
    }

    @Test
    fun `a confirmed slip whose amount the reader corrected is not filed a second time`() = runTest {
        val source = FakeSlipSource().apply { refusesDeletes = true }
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(amount = "15.50"), capturedAt())
        importer(source, store).run()

        importer(source, store).confirm(confirmation(of = store.queued.single(), amount = Satang(15_500)))
        importer(source, store).run()

        assertTrue(store.filed.isEmpty(), "the rule the reader made filed the same slip a second time")
    }

    @Test
    fun `an undone confirm puts the slip and its picture and its old rule back`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        source.add("a.jpg", slip(amount = "1S5.00"), capturedAt())
        val importer = importer(source, store)
        importer.run()
        val asked = store.queued.single()

        importer.confirmUndoable(confirmation(of = asked, amount = Satang(15_500)).copy(categoryId = "food"))
        importer.undoConfirm(asked.id)
        importer.settleConfirm(asked.id)

        assertEquals(listOf(asked), store.queued)
        assertTrue(store.confirmed.isEmpty())
        assertEquals(listOf(lawson), store.rules())
        assertContentEquals(listOf("a.jpg"), source.remaining.toList())
    }

    @Test
    fun `a scan while Undo is offered leaves the confirmed slip's picture`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(amount = "1S5.00"), capturedAt())
        val importer = importer(source, store)
        importer.run()

        importer.confirmUndoable(confirmation(of = store.queued.single(), amount = Satang(15_500)))
        importer.run()

        assertContentEquals(listOf("a.jpg"), source.remaining.toList())
    }

    @Test
    fun `a confirmed slip loses its picture once its Undo has gone`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(amount = "1S5.00"), capturedAt())
        val importer = importer(source, store)
        importer.run()
        val asked = store.queued.single()

        importer.confirmUndoable(confirmation(of = asked, amount = Satang(15_500)))
        assertContentEquals(listOf("a.jpg"), source.remaining.toList())
        importer.settleConfirm(asked.id)

        assertTrue(source.remaining.isEmpty())
        assertEquals(1, store.confirmed.size)
    }

    @Test
    fun `a slip confirmed while a scan is reading it is not filed again`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("a.jpg", slip(merchant = UNLISTED_SHOP, amount = "15.50"), capturedAt())
        importer(source, store).run()
        lateinit var importer: SlipImporter
        importer = SlipImporter(
            source = source,
            reader = object : SlipTextReader {
                override suspend fun read(bytes: ByteArray): List<String> {
                    importer.confirmUndoable(confirmation(of = store.queued.single(), amount = Satang(15_500)))
                    return FakeSlipTextReader().read(bytes)
                }
            },
            store = store,
            clock = FixedClock(now),
            work = EmptyCoroutineContext,
        )

        val summary = importer.run()

        assertEquals(1, summary.alreadySeen)
        assertTrue(store.filed.isEmpty(), "the rule the confirm made filed the same slip again")
        assertEquals(setOf("a.jpg"), source.remaining, "Undo has no picture to bring back")
    }

    // F5 / US-8 — the journal

    @Test
    fun `a run that finds nothing is a success because the pipe still works`() = runTest {
        val store = InMemoryImportStore()

        val summary = importer(FakeSlipSource(), store).run()

        assertEquals(ImportOutcome.Success, summary.outcome)
        assertEquals(0, summary.found)
        assertEquals(ImportOutcome.Success, store.runs.single().outcome)
    }

    @Test
    fun `a run that cannot scan is a failure and says why`() = runTest {
        val source = FakeSlipSource().apply { scanFails = true }
        val store = InMemoryImportStore()

        val summary = importer(source, store).run()

        assertEquals(ImportOutcome.Failure, summary.outcome)
        val run = store.runs.single()
        assertEquals(ImportOutcome.Failure, run.outcome)
        assertEquals("the folder could not be read", run.failureReason)
        assertEquals(ImportFailureKind.Other, run.failureKind)
    }

    @Test
    fun `a scan the photo source refuses journals its kind beside the sentence`() = runTest {
        ImportFailureKind.entries.forEach { kind ->
            val store = InMemoryImportStore()
            val refusing = object : SlipSource by FakeSlipSource() {
                override suspend fun candidates(): List<SlipCandidate> = throw ScanStopped(kind, "stopped")
            }

            importer(refusing, store).run()

            val run = store.runs.single()
            assertEquals(kind, run.failureKind)
            assertEquals("stopped", run.failureReason)
        }
    }

    @Test
    fun `a finished run records when it ended and how much it saw`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore(listOf(lawson))
        source.add("a.jpg", slip(), capturedAt())

        importer(source, store).run()

        val run = store.runs.single()
        assertEquals(now.toEpochMilliseconds(), run.finishedAtEpochMillis)
        assertEquals(1, run.slipsFound)
    }

    /**
     * Found on a device: sharing a slip that the folder scan had already queued left the shared
     * copy sitting in the inbox, to be OCR'd and rejected again on every run from then on.
     */
    @Test
    fun `a second picture of a slip already queued is not kept`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("from-the-folder.png", slip(merchant = UNLISTED_SHOP), capturedAt())
        importer(source, store).run()

        source.add("shared-by-hand.png", slip(merchant = UNLISTED_SHOP), capturedAt())
        importer(source, store).run()

        assertEquals(1, store.queued.size)
        assertEquals(
            setOf("from-the-folder.png"),
            source.remaining,
            "the queue points at the first picture, so that one is evidence and the copy is not",
        )
    }

    /**
     * #17 gave Android a periodic job and a scan on open, and WorkManager runs them concurrently.
     * Two runs over one folder journal one piece of work twice and let the MediaStore scan marker
     * settle for a batch the other run has not finished — which loses the slips it never reached.
     */
    @Test
    fun `two runs cannot scan one folder at the same time`() = runTest {
        val source = ScanWatchingSource()
        val store = InMemoryImportStore()
        val importer = SlipImporter(source, FakeSlipTextReader(), store, FixedClock(now), work = EmptyCoroutineContext) { "one" }

        listOf(async { importer.run() }, async { importer.run() }).awaitAll()

        assertEquals(1, source.mostScansAtOnce)
        assertEquals(2, store.runs.size, "each caller still gets its own journal entry")
    }

    /** Check now starts a run from a screen, so hashing and parsing 200 slips must not hold the main thread. */
    @Test
    fun `a run does its work off the caller dispatcher`() = runTest {
        val source = FakeSlipSource().apply { add("a.jpg", slip(), capturedAt()) }
        val reader = DispatcherWatchingReader()

        SlipImporter(source, reader, InMemoryImportStore(listOf(lawson))).run()

        assertEquals(Dispatchers.Default, reader.readOn)
    }

    @Test
    fun `a slip the parser throws on is set aside and the run goes on`() = runTest {
        val source = FakeSlipSource().apply {
            add("bad.jpg", slip(reference = "BAD1"), capturedAt())
            add("good.jpg", slip(), capturedAt() + 1)
        }
        val store = InMemoryImportStore(listOf(lawson))
        val throwing = SlipImporter(
            source,
            FakeSlipTextReader(),
            store,
            FixedClock(now),
            work = EmptyCoroutineContext,
            parse = { lines, wallets, thai -> if ("BAD1" in lines) error("a parser bug") else SlipParser.parse(lines, wallets, thai) },
        ) { "one" }

        val summary = throwing.run()

        assertEquals(1, summary.filed)
        assertEquals(1, summary.unreadable)
        assertTrue("bad.jpg" in source.remaining, "the picture waits for the next run")
    }

    /** A stopped worker is not an unreadable slip: the picture must not be marked to wait for a retry. */
    @Test
    fun `a reader stopped mid slip stops the run instead of setting the slip aside`() = runTest {
        val source = WatchingSource(FakeSlipSource().apply { add("a.jpg", slip(), capturedAt()) })
        val store = InMemoryImportStore(listOf(lawson))
        val stopped = SlipImporter(source, StoppedReader(), store, FixedClock(now), work = EmptyCoroutineContext) { "one" }

        assertFailsWith<CancellationException> { stopped.run() }

        assertEquals(emptyList(), source.retried)
        assertEquals(0, source.settled, "a run that stopped part-way lists its batch again")
        assertFalse(stopped.isScanning.value)
    }

    @Test
    fun `a stopped scan is journaled as stopped rather than left running`() = runTest {
        val store = InMemoryImportStore()
        val stopped = SlipImporter(StoppedSource(), FakeSlipTextReader(), store, FixedClock(now), work = EmptyCoroutineContext) { "one" }

        assertFailsWith<CancellationException> { stopped.run() }

        val run = store.runs.single()
        assertEquals(ImportOutcome.Failure, run.outcome)
        assertEquals(now.toEpochMilliseconds(), run.finishedAtEpochMillis)
        assertNull(run.failureReason, "Today names a stop in its own words")
    }

    @Test
    fun `a run that crashes is journaled as failed and the crash still surfaces`() = runTest {
        val source = FakeSlipSource().apply { add("a.jpg", slip(), capturedAt()) }
        val store = InMemoryImportStore(listOf(lawson))
        val crashing = SlipImporter(source, FakeSlipTextReader(), store, FixedClock(now), work = EmptyCoroutineContext, parse = { _, _, _ -> TODO("a crash") }) { "one" }

        assertFailsWith<NotImplementedError> { crashing.run() }

        assertEquals(ImportOutcome.Failure, store.runs.single().outcome)
    }

    @Test
    fun `a slip that could not be read is listed again by the next scan`() = runTest {
        val source = WatchingSource(
            FakeSlipSource().apply {
                add("unread.jpg", slip(reference = "BAD1"), capturedAt())
                add("bad.jpg", slip(reference = "BAD2"), capturedAt() + 1)
            },
        )
        val failing = SlipImporter(
            source,
            reader = object : SlipTextReader {
                override suspend fun read(bytes: ByteArray): List<String> =
                    if ("BAD1" in bytes.decodeToString()) error("no text") else FakeSlipTextReader().read(bytes)
            },
            store = InMemoryImportStore(listOf(lawson)),
            clock = FixedClock(now),
            work = EmptyCoroutineContext,
            parse = { _, _, _ -> error("a parser bug") },
        ) { "one" }

        failing.run()

        // A reader that fails may read next time; a parser that throws on the same text never will.
        assertEquals(listOf("unread.jpg"), source.retried)
        assertEquals(1, source.settled, "the floors move once the run has been through its batch")
    }

    @Test
    fun `a picture that is not a slip is let go`() = runTest {
        val source = FakeSlipSource().apply { add("cat.jpg", "a cat on a sofa", capturedAt()) }

        val summary = importer(source, InMemoryImportStore()).run()

        assertEquals(1, summary.unreadable)
        assertTrue("cat.jpg" !in source.remaining, "a shared picture would be read again every run")
    }

    @Test
    fun `a slip whose amount the reader had to guess is asked about rather than filed`() = runTest {
        val source = FakeSlipSource().apply { add("a.jpg", slip(), capturedAt()) }
        val store = InMemoryImportStore(listOf(lawson))
        val guessed = SlipImporter(
            source,
            FakeSlipTextReader(),
            store,
            FixedClock(now),
            work = EmptyCoroutineContext,
            parse = { lines, wallets, thai ->
                (SlipParser.parse(lines, wallets, thai) as SlipRead.Complete).copy(lowConfidence = setOf(SlipField.Amount))
            },
        ) { "one" }

        guessed.run()

        assertEquals(emptyList(), store.filed)
        assertEquals(ReviewReason.AmountUnclear, store.queued.single().reason)
    }

    private class DispatcherWatchingReader : SlipTextReader {
        var readOn: ContinuationInterceptor? = null
            private set

        override suspend fun read(bytes: ByteArray): List<String> {
            readOn = currentCoroutineContext()[ContinuationInterceptor]
            return FakeSlipTextReader().read(bytes)
        }
    }

    private class StoppedReader : SlipTextReader {
        override suspend fun read(bytes: ByteArray): List<String> = throw CancellationException("worker stopped")
    }

    /** Records what the importer told the source about retries and settling. */
    private class WatchingSource(inner: FakeSlipSource) : SlipSource by inner {
        val retried = mutableListOf<String>()
        var settled = 0
            private set

        override suspend fun retryLater(id: String) {
            retried += id
        }

        override suspend fun settle() {
            settled++
        }
    }

    private class StoppedSource : SlipSource {
        override suspend fun candidates(): List<SlipCandidate> = throw CancellationException("worker stopped")

        override suspend fun bytesOf(id: String): ByteArray? = null

        override suspend fun delete(id: String) = Unit
    }

    /** #26: a slip someone else's K PLUS saved, sent to you as a picture. */
    private fun received(from: String, to: String, reference: String, amount: String = "500.00", toAccount: String = "xxx-x-xxxxx-x") = """
        Transfer Completed
        15 Aug 26  9:25 AM
        $from
        KBank
        xxx-x-xxxxx-x
        $to
        KBank
        $toAccount
        Transaction ID:
        $reference
        Amount:
        $amount Baht
        Fee:
        0.00 Baht
    """.trimIndent()

    /** #26: the learned name, held the way the app's settings hold it. */
    private class OwnerInMemory(var owner: SlipOwner = SlipOwner()) : SlipOwnerBook {
        override fun name(): String? = owner.name

        override fun learnFrom(sender: String) {
            owner = owner.learnFrom(sender)
        }
    }

    private fun capturedAt(): Long = now.toEpochMilliseconds()

    /** What the confirm screen hands over for a queued slip, with the amount the reader typed. */
    private fun confirmation(of: QueuedSlipEntry, amount: Satang) = ConfirmedSlip(
        transactionId = "confirmed",
        ruleId = "rule",
        queuedSlipId = of.id,
        counterparty = of.counterparty,
        categoryId = "food",
        amount = amount,
        occurredAtEpochMillis = of.occurredAtEpochMillis,
        reference = of.reference,
        confirmedAtEpochMillis = capturedAt(),
        readAmount = of.amount,
    )

    /** Counts how many scans were inside the folder together, which is the only way to see a missing lock. */
    private class ScanWatchingSource : SlipSource {

        var mostScansAtOnce = 0
            private set

        private var scanning = 0

        override suspend fun candidates(): List<SlipCandidate> {
            scanning++
            mostScansAtOnce = maxOf(mostScansAtOnce, scanning)
            // Hands the dispatcher to the other run, which is what a missing lock would let in.
            yield()
            scanning--
            return emptyList()
        }

        override suspend fun bytesOf(id: String): ByteArray? = null

        override suspend fun delete(id: String) = Unit
    }

    /**
     * Page 05: the pulse "sits in the freshness chip while a scan runs", and "a still dot and a
     * scanning dot must not look the same — that ambiguity is the whole failure the spec is
     * written against". The chip can only tell them apart if the importer says which it is, so
     * the running state is published rather than left inside the mutex that already knows it.
     */
    @Test
    fun `the importer says out loud while it is scanning`() = runTest {
        val source = FakeSlipSource().apply { add("a", slip(), now.toEpochMilliseconds()) }
        val importer = importer(source, InMemoryImportStore())

        importer.isScanning.test {
            assertEquals(false, awaitItem(), "the importer claims to be scanning at rest")

            val run = async { importer.run() }
            assertEquals(true, awaitItem(), "the importer went quiet while it was working")

            run.await()
            assertEquals(false, awaitItem(), "the importer never stopped scanning")
        }
    }

    private class CountedUsage : UsageLog {
        val sent = mutableListOf<Pair<UsageEvent, Map<UsageKey, UsageValue>>>()

        override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = Unit

        override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
            sent += event to values
        }
    }
}
