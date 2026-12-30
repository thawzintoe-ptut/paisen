package com.ptut.expense.platform.tile

import android.content.Context
import android.content.res.Configuration
import com.ptut.expense.locale.AppText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

/** Reads `strings.xml` in the language chosen in PaiSeN. Android itself goes by the phone's. */
fun Context.inAppLanguage(): Context =
    createConfigurationContext(Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(AppText.language.value.tag)) })

/** [draw] now and after each change in Settings, for what is drawn outside the app. */
fun inEachAppLanguage(draw: () -> Unit) {
    CoroutineScope(SupervisorJob() + Dispatchers.Main).launch { AppText.language.collect { draw() } }
}
