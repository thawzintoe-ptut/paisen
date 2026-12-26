package com.ptut.expense.notify

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.Satang
import com.ptut.expense.importer.FiledNotice
import com.ptut.expense.importer.ImportSummary
import kotlin.test.Test
import kotlin.test.assertEquals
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
}
