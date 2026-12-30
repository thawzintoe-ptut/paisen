package com.ptut.expense.di

import com.ptut.expense.data.local.PtutDatabaseContext
import com.ptut.expense.settings.NoVoiceShortcuts
import com.ptut.expense.settings.VoiceShortcuts

actual fun voiceShortcuts(context: PtutDatabaseContext): VoiceShortcuts = NoVoiceShortcuts
