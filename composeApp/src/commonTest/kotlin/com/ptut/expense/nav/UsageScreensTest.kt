package com.ptut.expense.nav

import com.ptut.expense.domain.usage.UsageScreen
import kotlin.test.Test
import kotlin.test.assertEquals

class UsageScreensTest {

    @Test
    fun `each route type is listed once`() {
        val routes = usageScreens.map { it.first }

        assertEquals(routes.distinct(), routes)
    }

    @Test
    fun `the tabs and the slip screens count under their own names`() {
        val named = usageScreens.toMap()

        assertEquals(UsageScreen.Today, named[PtutRoute.Today::class])
        assertEquals(UsageScreen.ToCheck, named[PtutRoute.Review::class])
        assertEquals(UsageScreen.CheckSlip, named[PtutRoute.ConfirmSlip::class])
        assertEquals(UsageScreen.Edit, named[PtutRoute.EditTransaction::class])
    }

    @Test
    fun `a settings topic counts as settings and advanced keeps its own count`() {
        val named = usageScreens.toMap()

        assertEquals(UsageScreen.Settings, named[PtutRoute.SettingsTopic::class])
        assertEquals(UsageScreen.Advanced, named[PtutRoute.SettingsAdvanced::class])
    }
}
