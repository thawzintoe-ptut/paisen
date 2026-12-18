package com.ptut.expense.domain.slip

import com.ptut.expense.domain.rules.RememberedMerchant
import com.ptut.expense.domain.rules.RuleRepository
import com.ptut.expense.domain.settings.appSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ForgetShopUseCaseTest {

    private class OneRule(shop: String) : RuleRepository {
        val forgotten = mutableListOf<String>()
        override val rules: StateFlow<List<RememberedMerchant>> =
            MutableStateFlow(listOf(RememberedMerchant(id = "r1", counterparty = shop, categoryId = "food", slipCount = 1)))

        override suspend fun recategorise(id: String, categoryId: String) = Unit

        override suspend fun forget(id: String) {
            forgotten += id
        }

        override suspend fun rename(id: String, displayName: String?) = Unit
    }

    @Test
    fun forgettingAListedShopMeansItsNextSlipAsksAgain() = runTest {
        val settings = appSettings()
        val rules = OneRule("LAWSON108_P3793 THE LIVIN")

        ForgetShopUseCase(rules, settings)("LAWSON108_P3793 THE LIVIN")

        assertEquals(listOf("r1"), rules.forgotten)
        assertEquals(setOf("lawson"), settings.choices.value.askedShops)
    }

    @Test
    fun forgettingAShopOffTheListMarksNothing() = runTest {
        val settings = appSettings()

        ForgetShopUseCase(OneRule("KOPI BAR SUKHUMVIT 23"), settings)("KOPI BAR SUKHUMVIT 23")

        assertEquals(emptySet(), settings.choices.value.askedShops)
    }
}
