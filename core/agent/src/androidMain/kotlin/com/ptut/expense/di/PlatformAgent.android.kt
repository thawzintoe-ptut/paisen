package com.ptut.expense.di

import com.ptut.expense.agent.AndroidLanguageModel
import com.ptut.expense.agent.AndroidSpeechInput
import com.ptut.expense.agent.AndroidSpeechOutput
import com.ptut.expense.agent.LanguageModelPort
import com.ptut.expense.agent.SpeechInput
import com.ptut.expense.agent.SpeechOutput
import com.ptut.expense.data.local.PtutDatabaseContext

/** #207: FunctionGemma through LiteRT-LM, delivered by Play's AI pack. */
actual fun languageModel(context: PtutDatabaseContext): LanguageModelPort = AndroidLanguageModel(context)

/** #212: the Activity registers the microphone dialog against this, as it does the photo one. */
actual fun speechInput(context: PtutDatabaseContext, ownWords: suspend () -> List<String>): SpeechInput = AndroidSpeechInput(context, ownWords)

actual fun speechOutput(context: PtutDatabaseContext): SpeechOutput = AndroidSpeechOutput(context)
