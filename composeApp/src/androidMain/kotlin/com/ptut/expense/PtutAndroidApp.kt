package com.ptut.expense

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ptut.expense.agent.AndroidSpeechInput
import com.ptut.expense.agent.SpeechInput
import com.ptut.expense.agent.offerKeptSheets
import com.ptut.expense.data.local.LedgerGate
import com.ptut.expense.data.local.LedgerOpen
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.di.ledgerOpened
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.onboarding.Onboarding
import com.ptut.expense.platform.files.LedgerFileStore
import com.ptut.expense.platform.files.SafLedgerFileStore
import com.ptut.expense.platform.photos.LauncherPhotoAccessRequest
import com.ptut.expense.platform.photos.PhotoAccessLevel
import com.ptut.expense.platform.photos.PhotoAccessRequest
import com.ptut.expense.platform.photos.photoAccessLevel
import com.ptut.expense.platform.photos.photoPermissions
import com.ptut.expense.platform.share.LauncherSlipPicturePicker
import com.ptut.expense.platform.share.SharedSlipReceiver
import com.ptut.expense.platform.share.SlipPicturePicker
import com.ptut.expense.platform.work.scanForSlipsNow
import com.ptut.expense.platform.work.stopSlipImport
import com.ptut.expense.platform.work.watchForSlips
import org.koin.compose.koinInject
import org.koin.core.context.GlobalContext

/**
 * [App] with the pieces that only exist inside an Activity: the two system file pickers, and the
 * photo permission dialog. FR-22 and FR-2.
 *
 * All of them have to be registered from a composable inside the Activity and all of them need
 * something out of the graph, so this is where they meet. The Activity calls this rather than
 * [App] directly.
 */
@Composable
fun PtutAndroidApp() {
    LedgerFilePickers()
    PhotoAccessDialog()
    MicrophoneDialog()
    val ledger by koinInject<LedgerGate<PtutDatabase>>().state.collectAsStateWithLifecycle()
    // A refused ledger: the slip worker would only fail against it, and making the slip picker opens it.
    if (ledger is LedgerOpen.Ready) {
        SlipPicturePickerOnAsk()
        SlipImportOnOpen()
        KeptSheetsOnOpen()
    }
    App()
}

/**
 * FR-2: the dialog first run's "Allow photo access" button raises.
 *
 * The launcher can only be registered here, and the button that wants it is in common code, so the
 * two meet over the same channel-and-answer handshake the file pickers use. Nothing is launched on
 * open any more: #19 gives the permission a screen that explains it first, and a dialog raised
 * behind that screen would ask the question before the screen got to.
 */
@Composable
private fun PhotoAccessDialog() {
    val request = koinInject<PhotoAccessRequest>() as? LauncherPhotoAccessRequest ?: return

    val ask = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { request.settle() }

    LaunchedEffect(request) {
        request.asks.collect { ask.launch(photoPermissions) }
    }
}

/** #212: the microphone dialog a first tap on the mic raises, over the photo dialog's handshake. */
@Composable
internal fun MicrophoneDialog() {
    val speech = koinInject<SpeechInput>() as? AndroidSpeechInput ?: return

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        speech.settle(granted)
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(speech, lifecycle) {
        // Each ask is taken once, so the app behind the talking panel must leave the panel's alone.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            speech.asks.collect { ask.launch(Manifest.permission.RECORD_AUDIO) }
        }
    }
}

/**
 * FR-2: scan each time the app comes back, as iOS does, so a slip K PLUS saved meanwhile shows at
 * once rather than at the next fifteen-minute job. The job itself starts once, at launch.
 *
 * It waits for first run, because first run is what asks. Before that there is nothing to grant and
 * a scan would only journal a refusal the reader was never offered the chance to avoid. Keying the
 * effect on the answer rather than reading it once is what starts the import the moment the reader
 * allows, instead of on the launch after.
 *
 * A refusal still runs one scan. It fails, and that failure is the honest thing: the journal
 * records why in words that name the fix, and Settings and the Today banner both read from it.
 * What it does not do is schedule the fifteen-minute job, which would only fail every fifteen
 * minutes for as long as the app is installed.
 *
 * "Select photos" cancels the job: nothing new appears while the app is closed, so each run would
 * only read the same picks again. A pick happens in the app, and coming back scans it.
 *
 * FR-3's switch is read here rather than only where it is thrown. An opened app always scans —
 * that is not background work and turning the schedule off never meant turning importing off — but
 * a schedule the reader cancelled must not come back on the next launch.
 */
@Composable
private fun SlipImportOnOpen() {
    val context = LocalContext.current
    val firstRunAnswered by koinInject<Onboarding>().isFinished.collectAsStateWithLifecycle()
    val settings = koinInject<AppSettings>()

    LaunchedEffect(firstRunAnswered) {
        if (!firstRunAnswered) return@LaunchedEffect
        when (context.photoAccessLevel()) {
            PhotoAccessLevel.All -> if (settings.choices.value.backgroundImport) context.watchForSlips()
            PhotoAccessLevel.Picked -> context.stopSlipImport()
            PhotoAccessLevel.None -> Unit
        }
    }
    LifecycleResumeEffect(firstRunAnswered) {
        if (firstRunAnswered) context.scanForSlipsNow()
        onPauseOrDispose { }
    }
}

/** What Gemini was asked to add and nobody opened yet, each time the app comes back. */
@Composable
private fun KeptSheetsOnOpen() {
    val context = LocalContext.current
    LifecycleResumeEffect(context) {
        context.offerKeptSheets()
        onPauseOrDispose { }
    }
}

/**
 * FR-1: the Activity's one way into the graph.
 *
 * `androidApp` carries no Koin on its own classpath — it names an Activity, an Application and
 * nothing else — so the intent is handed over here, where the graph the Application started is
 * already reachable. It is the same seam `initKoin` is, one level up.
 */
fun receiveSharedSlip(intent: Intent) {
    val koin = GlobalContext.get()
    // Every launch comes through here, and making the receiver opens the ledger. One that Room
    // refused would throw before the recovery screen could show.
    if (koin.ledgerOpened()) koin.get<SharedSlipReceiver>().accept(intent)
}

/** Outside [App], so the app lock covering Today cannot drop the picture. */
@Composable
private fun SlipPicturePickerOnAsk() {
    val picker = koinInject<SlipPicturePicker>() as? LauncherSlipPicturePicker ?: return

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picker.picked(it) }

    // Back on screen with no answer: a notification opened the app over the picker, and it must not block the next one.
    LifecycleResumeEffect(picker) {
        picker.picked(null)
        onPauseOrDispose { }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(picker, lifecycle) {
        // Each ask is taken once, so the app under the picker must leave this one's alone.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            picker.asks.collect { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        }
    }
}

@Composable
private fun LedgerFilePickers() {
    val store = koinInject<LedgerFileStore>() as? SafLedgerFileStore ?: return

    val save = rememberLauncherForActivityResult(
        // The MIME type decides what the picker offers to create; the name comes with the launch.
        ActivityResultContracts.CreateDocument(JSON),
    ) { store.deliver(it) }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        store.deliver(it)
    }

    LaunchedEffect(store) {
        store.picks.collect { pick ->
            when (pick) {
                is SafLedgerFileStore.Pick.Save -> save.launch(pick.suggestedName)
                SafLedgerFileStore.Pick.Open -> open.launch(BACKUP_TYPES)
            }
        }
    }
}

private const val JSON = "application/json"

/** A backup sent through a chat app or a cloud drive often loses its JSON type; a wrong file is refused on reading. */
private val BACKUP_TYPES = arrayOf(JSON, "application/octet-stream", "text/plain")
