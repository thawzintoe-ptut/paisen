package com.ptut.expense.notify

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.importer.FiledNotice
import com.ptut.expense.importer.ImportSummary
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SlipNoticeTest {

    private val food = Category("food", "Food & drink", "restaurant")

    private fun summary(filed: List<FiledNotice> = emptyList(), queued: Int = 0) =
        ImportSummary(ImportOutcome.Success, found = filed.size + queued, filed = filed.size, queued = queued, alreadySeen = 0, unreadable = 0, filedSlips = filed)

    private fun slip(id: String, baht: Long) = FiledNotice(id, Satang(baht * 100), "KOPI BAR", "food")

    @Test
    fun oneFiledSlipIsNamedAndCanBeFixed() {
        val notice = summary(listOf(slip("t1", 60))).filedNotice(listOf(food), hideDetails = false)

        assertEquals("฿60 · KOPI BAR · Food & drink", notice?.body)
        assertEquals("t1", notice?.fixId)
    }

    @Test
    fun severalFiledSlipsAreACountAndATotal() {
        val notice = summary(listOf(slip("t1", 60), slip("t2", 352))).filedNotice(listOf(food), hideDetails = false)

        assertEquals("2 slips filed", notice?.title)
        assertEquals("฿412 in all", notice?.body)
        assertNull(notice?.fixId)
    }

    @Test
    fun underAppLockAFiledSlipKeepsItsFixAndNamesNoMoneyOrShop() {
        val one = summary(listOf(slip("t1", 60))).filedNotice(listOf(food), hideDetails = true)
        val several = summary(listOf(slip("t1", 60), slip("t2", 352))).filedNotice(listOf(food), hideDetails = true)

        assertEquals(SlipNotice("Slip filed", body = null, fixId = "t1"), one)
        assertEquals(SlipNotice("2 slips filed", body = null), several)
    }

    @Test
    fun aRunThatOnlyQueuedSaysHowManyWait() {
        assertNull(summary(queued = 1).filedNotice(listOf(food), hideDetails = false))
        assertEquals("1 slip to check", summary(queued = 1).toCheckNotice()?.title)
        assertNull(summary().toCheckNotice())
    }

    @Test
    fun theToCheckNoticeCountsEverySlipWaitingNotOnlyThisRunsOnes() {
        assertEquals("6 slips to check", summary(queued = 1).toCheckNotice(waiting = 6)?.title)
        assertNull(summary().toCheckNotice(waiting = 6))
    }

    @Test
    fun aNewKindOfSlipWaitingIsNotPromisedToFileItselfLater() {
        assertEquals("Pick a category once, and that shop files itself after.", summary(queued = 1).toCheckNotice()?.body)
        assertEquals(SlipNotice("2 slips to check", body = null), summary(queued = 1).toCheckNotice(waiting = 2, newKinds = true))
    }

    private fun waiting(id: String, reason: ReviewReason) =
        QueuedSlip(id = id, merchant = "KOPI BAR", occurredAtEpochMillis = 0, note = "", amount = null, reason = reason, capturedAtEpochMillis = 0)

    /** In a process WorkManager just started, the list of waiting slips is empty until the database answers. */
    @Test
    fun theToCheckNoticeWaitsUntilTheListHoldsThisRunsSlips() = runTest {
        val queue = MutableStateFlow(emptyList<QueuedSlip>())
        val notice = async { summary(queued = 1).toCheckNotice(queue) }
        runCurrent()
        assertFalse(notice.isCompleted)

        queue.value = listOf(waiting("a", ReviewReason.NewKind), waiting("b", ReviewReason.NewMerchant))

        assertEquals(SlipNotice("2 slips to check", body = null), notice.await())
    }

    /** Five were waiting already, so the list looks full before this run's slip is in it. */
    @Test
    fun anotherBanksSlipInThisRunIsPromisedNothingWhateverTheListSays() = runTest {
        val before = MutableStateFlow(List(5) { waiting("w$it", ReviewReason.NewMerchant) })

        assertNull(summary(queued = 1).copy(newKinds = 1).toCheckNotice(before)?.body)
    }

    @Test
    fun aListThatNeverFillsStillGivesACountAndPromisesNothing() = runTest {
        assertEquals(SlipNotice("3 slips to check", body = null), summary(queued = 3).toCheckNotice(MutableStateFlow(emptyList())))
    }

    @Test
    fun aRunThatQueuedNothingDoesNotWaitForTheList() = runTest {
        assertNull(summary().toCheckNotice(MutableStateFlow(emptyList())))
        assertEquals(0L, currentTime)
    }
}
