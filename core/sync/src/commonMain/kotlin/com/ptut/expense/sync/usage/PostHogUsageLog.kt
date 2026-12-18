package com.ptut.expense.sync.usage

import com.ptut.expense.domain.Home
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.usage.UsageContext
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageValue
import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * #115: launch counts to PostHog over its capture call, with no SDK, so nothing is autocaptured or
 * recorded. A count carries an event name, the install's random id and 0/1 flags; a failed send is
 * dropped rather than kept, since the numbers only need to be close.
 */
@OptIn(ExperimentalUuidApi::class)
internal class PostHogUsageLog(
    private val http: HttpClient,
    private val host: String,
    private val projectKey: String,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val context: UsageContext = UsageContext(),
    private val newId: () -> String = { Uuid.random().toString() },
) : UsageLog {

    override val sends: Boolean get() = true

    override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = log(event, emptyMap(), flags)

    override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
        val choices = settings.choices.value
        if (!choices.shareUsage) return
        val today = clock.now().toLocalDateTime(Home.zone).date
        if (event == UsageEvent.TodayOpened) {
            if (choices.usageDay == today.toString()) return
            settings.setUsageDay(today.toString())
        }
        // A failure the background import meets every 15 minutes is one fact a day, not 96.
        if (event == UsageEvent.ImportFailed) {
            val key = "${event.wire}:${values[UsageKey.Reason]?.wire}"
            if ("$today|$key" in choices.usageSentToday) return
            settings.markUsageSent(today.toString(), key)
        }
        val id = choices.usageId ?: newId().also(settings::setUsageId)
        val about = About(context.appVersion, context.platform, context.language(), installAge(choices.play.welcomedOn, today))
        scope.launch { runSuspendCatching { send(id, event, values, flags, about) } }
    }

    private suspend fun send(installId: String, event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>, about: About) {
        http.post("${host.trimEnd('/')}/i/v0/e/") {
            contentType(ContentType.Application.Json)
            setBody(body(projectKey, installId, event, flags, values, about))
        }
    }

    /** The build, platform, language and how long ago first run ended, as a range. */
    internal data class About(val appVersion: String = "", val platform: String = "", val language: String = "", val installAge: String = "")

    companion object {
        /** Day 0 until first run ends, then a range, so no install can be told apart by its start date. */
        internal fun installAge(welcomedOn: String?, today: LocalDate): String {
            val days = welcomedOn?.let { runCatching { LocalDate.parse(it).daysUntil(today) }.getOrNull() } ?: 0
            return when {
                days <= 0 -> "day_0"
                days == 1 -> "day_1"
                days <= 7 -> "days_2_7"
                days <= 30 -> "days_8_30"
                else -> "days_31_plus"
            }
        }

        /** The request body, alone so a test can read exactly what would leave the phone. */
        internal fun body(
            projectKey: String,
            installId: String,
            event: UsageEvent,
            flags: Map<UsageFlag, Boolean>,
            values: Map<UsageKey, UsageValue> = emptyMap(),
            about: About = About(),
        ): String = buildJsonObject {
            put("api_key", projectKey)
            put("event", event.wire)
            put("distinct_id", installId)
            putJsonObject("properties") {
                flags.forEach { (flag, on) -> put(flag.wire, if (on) 1 else 0) }
                values.forEach { (key, value) -> put(key.wire, value.wire) }
                if (about.appVersion.isNotEmpty()) put("app_version", about.appVersion)
                if (about.platform.isNotEmpty()) put("platform", about.platform)
                if (about.language.isNotEmpty()) put("language", about.language)
                if (about.installAge.isNotEmpty()) put("install_age", about.installAge)
                // No person profile is kept for the install, and no place is worked out from the request.
                put("\$process_person_profile", false)
                put("\$geoip_disable", true)
            }
        }.toString()
    }
}
