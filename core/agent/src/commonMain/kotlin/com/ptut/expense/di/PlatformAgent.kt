package com.ptut.expense.di

import com.ptut.expense.agent.LanguageModelPort
import com.ptut.expense.agent.SpeechInput
import com.ptut.expense.agent.SpeechOutput
import com.ptut.expense.data.local.PtutDatabaseContext

/**
 * #207 and #208: LiteRT-LM on Android, the same model through a Swift bridge on iOS. Android finds
 * the model in Play's AI pack and needs a `Context` for it; iOS reaches its side through a bridge.
 */
expect fun languageModel(context: PtutDatabaseContext): LanguageModelPort

/**
 * #212: on-device speech for Quick add. Android needs a `Context`; iOS reaches it through a Swift bridge. [ownWords],
 * the person's category names, help Android hear them; a language heard online never gets them.
 */
expect fun speechInput(context: PtutDatabaseContext, ownWords: suspend () -> List<String>): SpeechInput

/** Reads the talking panel's answers aloud. An iPhone has no such panel, so it has no voice for one. */
expect fun speechOutput(context: PtutDatabaseContext): SpeechOutput
