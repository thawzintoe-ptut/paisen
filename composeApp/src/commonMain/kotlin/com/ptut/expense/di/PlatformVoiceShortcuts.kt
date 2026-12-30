package com.ptut.expense.di

import com.ptut.expense.data.local.PtutDatabaseContext
import com.ptut.expense.settings.VoiceShortcuts

/** The Say expense widget and tile, which only Android can place from inside the app. */
expect fun voiceShortcuts(context: PtutDatabaseContext): VoiceShortcuts
