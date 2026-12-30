package com.ptut.expense.di

import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageLog
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals

/** The launch numbers hold only what people did, so our own test runs must not reach them. */
class UsageModuleTest {

    @Test
    fun `a debug build sends no usage count`() {
        assertEquals(emptyList(), sentBy(AppBuild(debug = true)))
    }

    @Test
    fun `a release build still sends its usage counts`() {
        assertEquals(listOf(UsageEvent.AppStarted), sentBy(AppBuild(debug = false)))
    }

    /** What reaches a log that is set up to send, in the order the app loads its modules. */
    private fun sentBy(build: AppBuild): List<UsageEvent> {
        val sent = mutableListOf<UsageEvent>()
        val sending = object : UsageLog {
            override val sends = true
            override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) {
                sent += event
            }
        }
        val application = koinApplication {
            modules(module { single<UsageLog> { sending } }, usageModule(build))
        }
        try {
            application.koin.get<UsageLog>().log(UsageEvent.AppStarted)
        } finally {
            application.close()
        }
        return sent
    }
}
