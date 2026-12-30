package com.ptut.expense.di

import com.ptut.expense.sync.flags.FeatureFlags
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A graph that reads another flag for [ReleaseSwitches.payMe] still compiles. */
class ReleaseSwitchesTest {

    @Test
    fun `a release build offers the Pay me card until Remote Config turns it off`() {
        assertTrue(payMe(AppBuild(debug = false), FeatureFlags.Defaults))
        assertFalse(payMe(AppBuild(debug = false), FeatureFlags(mapOf("pay_me_on" to "false"))))
    }

    @Test
    fun `a debug build offers the Pay me card`() {
        assertTrue(payMe(AppBuild(debug = true), FeatureFlags.Defaults))
    }

    private fun payMe(build: AppBuild, flags: FeatureFlags): Boolean {
        val application = koinApplication { modules(module { single { flags } }, slipSeamModule(build)) }
        return try {
            application.koin.get<ReleaseSwitches>().payMe
        } finally {
            application.close()
        }
    }
}
