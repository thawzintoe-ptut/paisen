package com.ptut.expense.sync.push

import com.ptut.expense.di.ledgerOpened
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.moneyFormat
import com.ptut.expense.graphStarted
import com.ptut.expense.locale.AppText
import com.ptut.expense.platform.lock.AppLock
import com.ptut.expense.shared.displayName
import com.ptut.expense.sync.SharedSync
import com.ptut.expense.sync.SyncHealth
import com.ptut.expense.sync.auth.Account
import com.ptut.expense.sync.auth.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter

/*
 * The free stand-in for push on iOS, until the owner has an APNs key: iOS wakes the app now and
 * then (BGAppRefreshTask, Swift's PushDelegate), the app pulls its shared groups, and what other
 * members added since says so as a local notification. iOS decides when; it can be hours.
 */

private var running: Job? = null

/**
 * One background refresh. [done] is called once, whatever happens, so Swift can tell iOS the task
 * finished. Nothing runs once `iosPushReady` is set: real pushes then say the same thing at once.
 */
fun runSharedRefresh(done: () -> Unit) {
    graphStarted
    val koin = KoinPlatform.getKoin()
    // Room refused the file, so making the repository would throw.
    if (!koin.ledgerOpened()) {
        done()
        return
    }
    val sync = koin.getOrNull<SharedSync>()
    val repository = koin.getOrNull<SharedRepository>()
    val account = koin.getOrNull<AuthRepository>()?.account?.value as? Account.SignedIn
    if (iosPushReady || sync == null || repository == null || account == null || !sync.available) {
        done()
        return
    }
    running = CoroutineScope(Dispatchers.Default).launch {
        try {
            // A cold start in the background has not read Room yet; Empty is the value before it has.
            val before = repository.snapshot.first { it !== SharedSnapshot.Empty }
            runSuspendCatching { sync.syncAll() }
            val after = repository.snapshot.value
            notifyNew(before, after, account.uid, hideDetails = koin.get<AppLock>().isOn)
        } finally {
            done()
        }
    }
}

/** What a background push's sync tells iOS: `.newData`, `.noData` or `.failed`. */
enum class PushSyncResult { NewData, NoData, Failed }

/**
 * A data push woke the app in the background (M6: every push is data only): the shared groups
 * sync now, since no screen is open to do it, and the app posts the notice, worded from its own
 * copy of the group, or an old build's sentence as the Worker cleaned it. [done] is called once.
 */
fun runPushSync(userInfo: Map<Any?, *>, done: (PushSyncResult) -> Unit) {
    graphStarted
    val koin = KoinPlatform.getKoin()
    if (!koin.ledgerOpened()) {
        done(PushSyncResult.NoData)
        return
    }
    val sync = koin.getOrNull<SharedSync>()
    val repository = koin.getOrNull<SharedRepository>()
    val account = koin.getOrNull<AuthRepository>()?.account?.value as? Account.SignedIn
    val push = ReceivedPush.from(userInfo.strings())
    // A sign-out made offline leaves the device document behind; only the account the push names syncs.
    if (push == null || sync == null || repository == null || account == null || account.uid != push.uid || !sync.available) {
        done(PushSyncResult.NoData)
        return
    }
    CoroutineScope(Dispatchers.Default).launch {
        var result = PushSyncResult.Failed
        try {
            val before = repository.snapshot.first { it !== SharedSnapshot.Empty }.entryIds()
            val words = PushReader(repository.snapshot, sync = { sync.syncAll() }, hidesDetails = { koin.get<AppLock>().isOn }).words(push, AppText.copy.shared)
            val pulled = runSuspendCatching { sync.syncAll() }
            val offline = sync.overallStatus().first().health == SyncHealth.Offline
            val fresh = repository.snapshot.value.entryIds() != before || pulled.getOrDefault(false)
            result = when {
                pulled.isFailure || offline -> PushSyncResult.Failed
                fresh -> PushSyncResult.NewData
                else -> PushSyncResult.NoData
            }
            val subject = push.notice?.let { "${it.kind.wire}-${it.about}" } ?: push.body
            post(words.title, push.groupId, account.uid, "push-${push.groupId}-${subject.hashCode()}", words.body)
        } finally {
            done(result)
        }
    }
}

/** userInfo's string values by their string keys; `aps` and anything else not a string drops out. */
private fun Map<Any?, *>.strings(): Map<String, String?> =
    entries.mapNotNull { (key, value) -> (key as? String)?.let { it to (value as? String) } }.toMap()

/** iOS is taking the time back; what has been posted stays posted. */
fun cancelSharedRefresh() {
    running?.cancel()
    running = null
}

/** Rows the pull brought in, written by someone else, in groups this phone already held. [hideDetails] says only how many. */
private fun notifyNew(before: SharedSnapshot, after: SharedSnapshot, uid: String, hideDetails: Boolean) {
    val known = before.entryIds()
    after.groups.filter { group -> before.group(group.id) != null }.forEach { group ->
        val fresh = after.newIn(group, known)
        when {
            fresh.isEmpty() -> Unit
            hideDetails -> post(group.name, group.id, uid, "summary-${group.id}", AppText.copy.shared.home.newSince(fresh.size))
            fresh.size > SINGLE_NOTICES -> post(group.name, group.id, uid, "summary-${group.id}", summary(group, fresh.map { it.author }))
            else -> fresh.forEach { post(group.name, group.id, uid, "shared-${it.id}", it.sentence) }
        }
    }
}

private class Fresh(val id: String, val author: String, val sentence: String)

private fun SharedSnapshot.entryIds(): Set<String> =
    expenseVersions.map { it.versionId }.toSet() + payments.map { it.id } + paymentRemovals.map { it.id }

private fun SharedSnapshot.newIn(group: SharedGroup, known: Set<String>): List<Fresh> {
    val copy = AppText.copy.shared
    fun words(author: String, notice: (PushNotices) -> PushNotice): String {
        val notices = PushNotices(group.name, group.displayName(author), group.members, money = group.moneyFormat())
        return notices.sentence(notice(notices), this, copy)
    }
    fun String?.other(): String? = this?.takeIf { !group.isMe(it) }
    val versions = expenseVersions.filter { it.groupId == group.id && it.versionId !in known }.mapNotNull { version ->
        version.authorMemberId.other()?.let { Fresh(version.versionId, it, words(it) { notices -> notices.expense(version, expenseVersions) }) }
    }
    val paid = payments.filter { it.groupId == group.id && it.id !in known }.mapNotNull { payment ->
        payment.authorMemberId.other()?.let { Fresh(payment.id, it, words(it) { notices -> notices.payment(payment) }) }
    }
    val removals = paymentRemovals.filter { it.groupId == group.id && it.id !in known }.mapNotNull { removal ->
        removal.authorMemberId.other()?.let { Fresh(removal.id, it, words(it) { notices -> notices.paymentRemoval(removal) }) }
    }
    return versions + paid + removals
}

/** "Mali added 5", or "5 new" when several members did. */
private fun summary(group: SharedGroup, authors: List<String>): String {
    val text = AppText.copy.shared.home
    return authors.distinct().singleOrNull()?.let { text.addedSince(group.displayName(it), authors.size) } ?: text.newSince(authors.size)
}

/** Delivered at once. The tap opens the group through the same path a push takes ([receivePushTap]). */
private fun post(title: String, groupId: String, uid: String, id: String, body: String) {
    val content = UNMutableNotificationContent().apply {
        setTitle(title)
        setBody(body)
        setSound(UNNotificationSound.defaultSound())
        setUserInfo(mapOf<Any?, Any?>("groupId" to groupId, "uid" to uid))
    }
    UNUserNotificationCenter.currentNotificationCenter()
        .addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, trigger = null), withCompletionHandler = null)
}

/** Above this many new rows in one group, one line says how many instead of one notice each. */
private const val SINGLE_NOTICES = 3
