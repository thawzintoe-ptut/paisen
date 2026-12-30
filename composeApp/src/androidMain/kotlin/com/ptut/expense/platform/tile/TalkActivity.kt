package com.ptut.expense.platform.tile

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ptut.expense.MicrophoneDialog
import com.ptut.expense.agent.keepSheet
import com.ptut.expense.agent.openFilledSheetIntent
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.talk.TalkEnd
import com.ptut.expense.talk.TalkPanel
import com.ptut.expense.talk.TalkViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * The talking panel over the home screen. An activity, since Android gives the microphone only to what is on screen, and
 * not exported, so no other app can turn it on.
 */
class TalkActivity : ComponentActivity() {
    private val talk: TalkViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Light icons: the panel darkens the home screen behind it.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            val language by AppText.language.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalCopy provides language.copy) {
                MicrophoneDialog()
                PtutTheme { TalkPanel(talk, onEnd = ::end) }
            }
        }
    }

    /** Left for another app or a locked screen, it must not go on listening. An expense not saved yet opens with the app. */
    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        keepUnsaved()
        finish()
    }

    /** The place in the sentence too: "coffee 60 and coffee 60" is two. */
    private fun keepUnsaved() =
        talk.leave().forEachIndexed { at, row -> openFilledSheetIntent(row)?.let { keepSheet(row.hashCode() + at, it) } }

    private fun end(how: TalkEnd) {
        if (how == TalkEnd.OpenApp) {
            // Before the app comes to the front, which is when it looks for them.
            keepUnsaved()
            openApp()?.let(::startActivity)
        }
        finish()
    }
}
