package com.ptut.expense.platform.share

import android.net.Uri
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Only the Activity can raise the picker, so it is asked for over [asks] and its answer comes back
 * through [picked], as the backup file pickers do.
 */
class LauncherSlipPicturePicker private constructor(private val requests: Channel<Unit>, private val picks: SlipPicturePicks<Uri>) : SlipPicturePicker by picks {

    constructor(requests: Channel<Unit> = Channel(Channel.BUFFERED), receive: (Uri) -> Unit) :
        this(requests, SlipPicturePicks(show = { requests.trySend(Unit) }, receive = receive))

    val asks: Flow<Unit> = requests.receiveAsFlow()

    fun picked(picture: Uri?) = picks.picked(picture)
}
