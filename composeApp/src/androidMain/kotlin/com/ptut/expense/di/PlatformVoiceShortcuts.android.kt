package com.ptut.expense.di

import com.ptut.expense.data.local.PtutDatabaseContext
import com.ptut.expense.platform.tile.AndroidVoiceShortcuts
import com.ptut.expense.settings.VoiceShortcuts

actual fun voiceShortcuts(context: PtutDatabaseContext): VoiceShortcuts = AndroidVoiceShortcuts(context.applicationContext)
