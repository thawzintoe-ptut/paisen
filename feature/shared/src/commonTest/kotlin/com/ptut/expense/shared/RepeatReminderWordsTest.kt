package com.ptut.expense.shared

import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.SharedGroup
import kotlin.test.Test
import kotlin.test.assertEquals

class RepeatReminderWordsTest {

    private var appLock = false
    private val words = RepeatReminderWords(hidesDetails = { appLock })

    private val flat = SharedGroup(
        id = "g1",
        name = "Flat 12",
        type = GroupType.Flat,
        icon = "home",
        simplifyDebts = true,
        createdAtEpochMillis = 0,
        meMemberId = "me",
        members = emptyList(),
    )

    @Test
    fun `a reminder names what repeats and how much`() {
        assertEquals("Rent repeats tomorrow", words.title("Rent"))
        assertEquals("฿5,000 goes into Flat 12 tomorrow.", words.body(Satang(500_000), flat))
    }

    @Test
    fun `under App lock a reminder names neither`() {
        appLock = true

        assertEquals("A repeat is due tomorrow", words.title("Rent"))
        assertEquals("", words.body(Satang(500_000), flat))
    }
}
