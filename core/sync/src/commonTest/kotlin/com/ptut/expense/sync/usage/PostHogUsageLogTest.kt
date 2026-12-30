package com.ptut.expense.sync.usage

import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.appSettings
import com.ptut.expense.domain.usage.UsageCount
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageReason
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class PostHogUsageLogTest {

    // A cancelled scope: the send is never started, so no test reaches the network.
    private val quiet = CoroutineScope(Job().apply { cancel() })

    private val noon = object : Clock {
        override fun now(): Instant = Instant.parse("2026-11-24T05:00:00Z")
    }

    @Test
    fun `the body holds the event name the install id and 0 or 1 flags and nothing else`() {
        val body = PostHogUsageLog.body("phc_test", "install-1", UsageEvent.SlipChecked, mapOf(UsageFlag.Edited to true))

        assertEquals(setOf("api_key", "event", "distinct_id", "properties"), Json.parseToJsonElement(body).jsonObject.keys)
        assertEquals(
            """{"api_key":"phc_test","event":"slip_checked","distinct_id":"install-1",""" +
                """"properties":{"edited":1,"${'$'}process_person_profile":false,"${'$'}geoip_disable":true}}""",
            body,
        )
    }

    @Test
    fun `a checked slip says whether it was a new kind and never which bank`() {
        val body = PostHogUsageLog.body("phc_test", "install-1", UsageEvent.SlipChecked, mapOf(UsageFlag.Edited to false, UsageFlag.NewKind to true))

        assertEquals(setOf("edited", "new_kind", "\$process_person_profile", "\$geoip_disable"), Json.parseToJsonElement(body).jsonObject.getValue("properties").jsonObject.keys)
    }

    @Test
    fun `with the switch off nothing is counted and no id is made`() {
        val settings = appSettings(AppChoices(shareUsage = false))
        val log = PostHogUsageLog(HttpClient(), "https://eu.i.posthog.com", "phc_test", settings, quiet, noon) { "new-id" }

        log.log(UsageEvent.ExpenseAdded)

        assertNull(settings.choices.value.usageId)
    }

    @Test
    fun `the first count makes the install id and keeps it`() {
        val settings = appSettings()
        var made = 0
        val log = PostHogUsageLog(HttpClient(), "https://eu.i.posthog.com", "phc_test", settings, quiet, noon) { "id-${++made}" }

        log.log(UsageEvent.ExpenseAdded)
        log.log(UsageEvent.PaymentRecorded)

        assertEquals("id-1", settings.choices.value.usageId)
        assertEquals(1, made)
    }

    @Test
    fun `today_opened is counted once a day`() {
        val settings = appSettings(AppChoices(usageId = "install-1"))
        val log = PostHogUsageLog(HttpClient(), "https://eu.i.posthog.com", "phc_test", settings, quiet, noon) { "unused" }

        log.log(UsageEvent.TodayOpened)
        val first = settings.choices.value.usageDay
        settings.setUsageDay("2026-11-23")
        log.log(UsageEvent.TodayOpened)

        assertEquals("2026-11-24", first)
        assertEquals("2026-11-24", settings.choices.value.usageDay)
    }

    @Test
    fun `values go out as fixed words and ranges with the build and language`() {
        val body = PostHogUsageLog.body(
            "phc_test",
            "install-1",
            UsageEvent.ImportFound,
            emptyMap(),
            mapOf(UsageKey.Filed to UsageCount(3), UsageKey.Queued to UsageCount(0)),
            PostHogUsageLog.About(appVersion = "1.1.0 (11)", platform = "android", language = "my", installAge = "days_2_7"),
        )

        assertEquals(
            """{"api_key":"phc_test","event":"import_found","distinct_id":"install-1",""" +
                """"properties":{"filed":"2-5","queued":"0","app_version":"1.1.0 (11)","platform":"android","language":"my",""" +
                """"install_age":"days_2_7","${'$'}process_person_profile":false,"${'$'}geoip_disable":true}}""",
            body,
        )
    }

    @Test
    fun `a count is sent as its range only`() {
        assertEquals(listOf("0", "1", "2-5", "2-5", "6-20", "21+"), listOf(0, 1, 2, 5, 20, 300).map { UsageCount(it).wire })
    }

    @Test
    fun `install age is day 0 before first run ends and a range after`() {
        val today = LocalDate(2026, 11, 24)

        assertEquals("day_0", PostHogUsageLog.installAge(null, today))
        assertEquals("day_1", PostHogUsageLog.installAge("2026-11-23", today))
        assertEquals("days_8_30", PostHogUsageLog.installAge("2026-11-01", today))
        assertEquals("days_31_plus", PostHogUsageLog.installAge("2026-01-01", today))
    }

    @Test
    fun `an import failure is marked sent once a day for each reason and old days are dropped`() {
        val settings = appSettings(AppChoices(usageId = "install-1"))
        val log = PostHogUsageLog(HttpClient(), "https://eu.i.posthog.com", "phc_test", settings, quiet, noon) { "unused" }
        val denied = mapOf(UsageKey.Reason to UsageReason.PhotoDenied)

        log.log(UsageEvent.ImportFailed, denied)
        log.log(UsageEvent.ImportFailed, denied)
        log.log(UsageEvent.ImportFailed, mapOf(UsageKey.Reason to UsageReason.Other))
        val sentToday = settings.choices.value.usageSentToday
        settings.markUsageSent("2026-11-25", "import_failed:other")

        assertEquals(setOf("2026-11-24|import_failed:photo_denied", "2026-11-24|import_failed:other"), sentToday)
        assertEquals(setOf("2026-11-25|import_failed:other"), settings.choices.value.usageSentToday)
    }
}
