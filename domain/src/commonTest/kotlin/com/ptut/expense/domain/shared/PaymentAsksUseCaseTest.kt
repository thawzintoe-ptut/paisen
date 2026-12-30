package com.ptut.expense.domain.shared

import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.PAYMENT_ASKED
import com.ptut.expense.domain.settings.appSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

class PaymentAsksUseCaseTest {
    private var now = Instant.fromEpochMilliseconds(1_000)
    private val settings = appSettings()
    private val asks = PaymentAsksUseCase(
        ObserveAppChoicesUseCase(settings),
        settings,
        object : Clock {
            override fun now() = this@PaymentAsksUseCaseTest.now
        },
    )

    @Test
    fun `an ask is kept for one person in one group`() = runTest {
        asks.asked("flat", "aye")
        asks.asked("trip", "aye")

        assertEquals(mapOf(("flat" to "aye") to PaymentAsk(1_000, 0), ("trip" to "aye") to PaymentAsk(1_000, 0)), asks().first())
    }

    @Test
    fun `asking again keeps only the later time and leaves the tips alone`() = runTest {
        settings.setPlay(settings.choices.value.play.copy(seenTips = setOf("Run")))
        asks.asked("flat", "aye")
        now = Instant.fromEpochMilliseconds(2_000)
        asks.asked("flat", "aye")

        assertEquals(setOf("Run", "${PAYMENT_ASKED}flat|aye|2000"), settings.choices.value.play.seenTips)
    }

    /** A backup file can be edited by hand, and a line that makes no sense must not stop Today. */
    @Test
    fun `a line that does not read as an ask is passed over`() = runTest {
        settings.setPlay(settings.choices.value.play.copy(seenTips = setOf("${PAYMENT_ASKED}flat|aye", "${PAYMENT_ASKED}flat|aye|soon", "${PAYMENT_ASKED}flat|ko|5")))

        assertEquals(mapOf(("flat" to "ko") to PaymentAsk(5, 0)), asks().first())
    }

    @Test
    fun `an ask just before midnight was yesterday just after it`() = runTest {
        now = Instant.parse("2026-12-28T23:50:00+07:00")
        asks.asked("flat", "aye")
        assertEquals(0, asks().first().values.single().daysAgo)

        now = Instant.parse("2026-12-29T00:10:00+07:00")
        assertEquals(1, asks().first().values.single().daysAgo)
        now = Instant.parse("2026-12-30T00:10:00+07:00")
        assertEquals(2, asks().first().values.single().daysAgo)
    }

    /** The phone's date was a year ahead when I asked, and was put right since. */
    @Test
    fun `an ask from a day that has not come does not count`() = runTest {
        now = Instant.parse("2027-12-28T12:00:00+07:00")
        asks.asked("flat", "aye")
        now = Instant.parse("2026-12-28T12:00:00+07:00")

        assertEquals(emptyMap(), asks().first())
    }
}
