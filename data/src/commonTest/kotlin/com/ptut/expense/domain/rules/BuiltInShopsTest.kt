package com.ptut.expense.domain.rules

import com.ptut.expense.domain.Direction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BuiltInShopsTest {

    @Test
    fun aShopNameCutShortBySlipStillMatches() {
        assertEquals("groceries", BuiltInShops.ruleFor("LAWSON108_P3793 THE LIVIN")?.categoryId)
        assertEquals("groceries", BuiltInShops.ruleFor("7-Eleven")?.categoryId)
        assertEquals("food", BuiltInShops.ruleFor("Cafe Amazon PTT Bangna")?.categoryId)
        assertEquals("transport", BuiltInShops.ruleFor("GRAB (THAILAND)")?.categoryId)
    }

    @Test
    fun aShortNameMustBeTheWholeFirstWord() {
        assertEquals("transport", BuiltInShops.ruleFor("BTS RAPID TRANSIT")?.categoryId)
        assertEquals("transport", BuiltInShops.ruleFor("SHELL 042")?.categoryId)
        assertNull(BuiltInShops.ruleFor("SHELLY NAILS"))
        assertNull(BuiltInShops.ruleFor("TOPSPOT CAFE"))
    }

    @Test
    fun aRuleIdSaysTheListFiledIt() {
        assertEquals("builtin:starbucks", BuiltInShops.ruleFor("STARBUCKS CENTRAL WORLD")?.id)
    }

    @Test
    fun moneyInAndUnknownShopsAreNotOnTheList() {
        assertNull(BuiltInShops.ruleFor("LAWSON108", Direction.Income))
        assertNull(BuiltInShops.ruleFor("MR. SOMCHAI J"))
    }
}
