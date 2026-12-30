package com.ptut.expense.shared

import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.TransactionEdit
import com.ptut.expense.domain.shared.ExpenseDraft
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.PaymentDraft
import com.ptut.expense.domain.shared.PersonMatch
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.shared.RepeatRule
import com.ptut.expense.domain.shared.Share
import com.ptut.expense.domain.shared.SharedExpense
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.domain.shared.TitleChange
import com.ptut.expense.domain.shared.TransactionSeed
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

/** The fixtures' own day: their rows are stamped 0, so nobody in them has gone quiet. */
internal val fixtureToday = GetHomeTodayUseCase(
    object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(0)
    },
)

/** "Flat 12": this phone's member and Aye, nothing spent yet. */
internal val flat12 = SharedGroup(
    id = "g1",
    name = "Flat 12",
    type = GroupType.Flat,
    icon = "home",
    simplifyDebts = true,
    createdAtEpochMillis = 0,
    meMemberId = "me",
    members = listOf(
        Member(id = "me", groupId = "g1", name = "Ko Ko", personId = null),
        Member(id = "aye", groupId = "g1", name = "Aye", personId = null),
    ),
)

/** [flat12] with these people beside this phone's member, each under their name in small letters. */
internal fun flatWith(vararg names: String) =
    flat12.copy(members = flat12.members.take(1) + names.map { Member(id = it.lowercase(), groupId = "g1", name = it, personId = null) })

/** Two different people called Thaw, beside this phone's member. The app tells them apart as "Thaw" and "Thaw (2)", by id. */
internal val twoThaws = flat12.copy(
    members = listOf(
        flat12.members.first(),
        Member(id = "thaw1", groupId = "g1", name = "Thaw", personId = "p1"),
        Member(id = "thaw2", groupId = "g1", name = "Thaw", personId = "p2"),
    ),
)

/** "Yangon trip": the same two people counting in kyat (#48). */
internal val yangonTrip = flat12.copy(
    id = "g2",
    name = "Yangon trip",
    type = GroupType.Trip,
    icon = "work",
    meMemberId = "me2",
    members = listOf(
        Member(id = "me2", groupId = "g2", name = "Ko Ko", personId = null),
        Member(id = "aye2", groupId = "g2", name = "Aye", personId = null),
    ),
    currency = "MMK",
)

/** A dinner in the group's own money, split equally between its two members, so the other owes half. */
internal fun SharedGroup.dinner(paidBy: String, wholeMinor: Long): SharedExpense {
    val whole = Satang.ofMinorUnits(wholeMinor)
    val half = Satang.ofMinorUnits(wholeMinor / 2)
    return SharedExpense(
        id = "$id-dinner",
        versionId = "$id-dinner-v1",
        version = 1,
        groupId = id,
        description = "Dinner",
        occurredAtEpochMillis = 0,
        categoryId = null,
        subCategoryId = null,
        note = null,
        currency = currency,
        amountMinor = wholeMinor,
        rate = null,
        satang = whole,
        payerMemberId = paidBy,
        splitMode = SplitMode.Equally,
        shares = members.map { Share(it.id, 1, half.toMinorUnits(), half) },
        authorMemberId = paidBy,
        createdAtEpochMillis = 0,
        removed = false,
    )
}

/**
 * One group and the saves the screens make. Each save is counted when it starts, then waits on
 * [gate] as a slow write would, so a second tap lands while the first is still writing.
 */
internal class FakeSharedRepository(group: SharedGroup = flat12) : SharedRepository {

    override val snapshot = MutableStateFlow(
        SharedSnapshot(groups = listOf(group), people = emptyList(), expenseVersions = emptyList(), payments = emptyList(), links = emptyMap()),
    )

    /** As on a cold start: Room has not answered yet. */
    fun notReadYet() = apply { snapshot.value = SharedSnapshot.Empty }

    /** Read, and the group has left this phone. */
    fun withoutGroups() = apply { snapshot.value = SharedSnapshot.Empty.copy(read = true) }

    val gate = CompletableDeferred<Unit>()
    val expenses = mutableListOf<ExpenseDraft>()
    val payments = mutableListOf<PaymentDraft>()
    val repeats = mutableListOf<RepeatRule>()

    /** The next saveExpense throws this, as a failed write or another phone's change would. */
    var failNextExpenseWith: Throwable? = null

    override suspend fun saveExpense(draft: ExpenseDraft): String {
        failNextExpenseWith?.let { failure ->
            failNextExpenseWith = null
            throw failure
        }
        expenses += draft
        gate.await()
        return "expense-${expenses.size}"
    }

    /** #76: the next recordPayment throws, as a failed write would. */
    var failNextPayment = false

    override suspend fun recordPayment(draft: PaymentDraft): String {
        if (failNextPayment) {
            failNextPayment = false
            error("write failed")
        }
        payments += draft
        gate.await()
        return "payment-${payments.size}"
    }

    /** The next saveRepeat throws, as a failed write would. */
    var failNextRepeat = false

    override suspend fun saveRepeat(rule: RepeatRule): String {
        if (failNextRepeat) {
            failNextRepeat = false
            error("write failed")
        }
        repeats += rule
        gate.await()
        return "repeat-${repeats.size}"
    }

    override suspend fun transactionSeed(transactionId: String): TransactionSeed? = null

    override suspend fun lastRate(currency: String, into: String): Rate? = null

    override suspend fun markSeen(groupId: String, atEpochMillis: Long) = Unit

    /** The id a new group is saved under; [readBack] is when the snapshot has it. */
    var newGroupId: String? = null

    fun readBack(groupId: String) {
        snapshot.value = snapshot.value.copy(groups = snapshot.value.groups + flat12.copy(id = groupId))
    }

    override suspend fun createGroup(name: String, type: GroupType, icon: String, members: List<NewMember>, currency: String): String = newGroupId ?: notThisTest()

    override suspend fun addMembers(groupId: String, members: List<NewMember>) = notThisTest<Unit>()

    override suspend fun setSimplifyDebts(groupId: String, on: Boolean) = notThisTest<Unit>()

    /** What saving a PromptPay ID does; a test that saves one says so. */
    var onPromptPay: () -> Unit = { notThisTest() }

    override suspend fun setPromptPay(groupId: String, promptPayId: String?) = onPromptPay()

    val editedGroups = mutableListOf<String>()

    /** The next editGroup throws, as a failed write would. */
    var failNextEdit = false

    override suspend fun editGroup(groupId: String, name: String, type: GroupType, icon: String) {
        if (failNextEdit) {
            failNextEdit = false
            error("write failed")
        }
        editedGroups += name
    }

    val deletedGroups = mutableListOf<String>()

    override suspend fun deleteGroup(groupId: String) {
        deletedGroups += groupId
    }

    /** The next setPersonArchived throws, as a failed write would. */
    var failNextArchive = false

    override suspend fun setPersonArchived(personId: String, archived: Boolean) {
        if (!failNextArchive) notThisTest<Unit>()
        failNextArchive = false
        error("write failed")
    }

    /** As Room does: a pair answered again takes the new answer. */
    override suspend fun savePersonMatches(matches: List<PersonMatch>) {
        val answered = matches.map { setOf(it.one, it.other) }
        snapshot.value = snapshot.value.let { it.copy(personMatches = it.personMatches.filterNot { old -> setOf(old.one, old.other) in answered } + matches) }
    }

    override suspend fun hidePerson(id: String) {
        snapshot.value = snapshot.value.let { it.copy(hiddenPeople = it.hiddenPeople + (id to 0L)) }
    }

    override suspend fun showPeople(ids: List<String>) {
        snapshot.value = snapshot.value.let { it.copy(hiddenPeople = it.hiddenPeople - ids.toSet()) }
    }

    val removedMembers = mutableListOf<String>()

    /** The next removeMember throws, as a failed write would. */
    var failNextRemoveMember = false

    override suspend fun removeMember(groupId: String, memberId: String) {
        if (failNextRemoveMember) {
            failNextRemoveMember = false
            error("write failed")
        }
        removedMembers += memberId
    }

    val removedExpenses = mutableListOf<String>()

    /** The next removeExpense throws, as a failed write would. */
    var failNextRemove = false

    /** Holds removeExpense open, as a slow write would, so a second tap lands while it runs. */
    var removeGate: CompletableDeferred<Unit>? = null

    override suspend fun removeExpense(expenseId: String) {
        if (failNextRemove) {
            failNextRemove = false
            error("write failed")
        }
        removedExpenses += expenseId
        removeGate?.await()
    }

    override suspend fun followTransaction(transactionId: String, before: TransactionEdit, titleChange: TitleChange?) = notThisTest<Unit>()

    val removedPayments = mutableListOf<String>()

    /** The next removePayment throws, as a failed write would. */
    var failNextRemovePayment = false

    override suspend fun removePayment(paymentId: String) {
        if (failNextRemovePayment) {
            failNextRemovePayment = false
            error("write failed")
        }
        removedPayments += paymentId
    }

    override suspend fun putBackPayment(paymentId: String) = notThisTest<Unit>()

    override suspend fun restoreExpense(expenseId: String) = notThisTest<Unit>()

    override suspend fun relink(expenseId: String, transactionId: String) = notThisTest<Unit>()

    val stoppedRepeats = mutableListOf<String>()

    /** The next stopRepeat throws, as a failed write would. */
    var failNextStop = false

    override suspend fun stopRepeat(ruleId: String) {
        if (failNextStop) {
            failNextStop = false
            error("write failed")
        }
        stoppedRepeats += ruleId
    }

    override suspend fun setRepeatReminder(ruleId: String, on: Boolean) = notThisTest<Unit>()

    override suspend fun addDueRepeats(today: LocalDate): Int = notThisTest()

    private fun <T> notThisTest(): T = throw AssertionError("The save screens never call this.")
}
