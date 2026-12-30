package com.ptut.expense.platform.tile

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.di.AppBuild
import com.ptut.expense.di.featureFlags
import com.ptut.expense.di.ledgerOpened
import com.ptut.expense.onboarding.Onboarding
import com.ptut.expense.platform.lock.AppLock
import com.ptut.expense.sync.flags.Flag
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import kotlin.time.Clock

/** Where the home screen widget's tap goes. It draws nothing, and no other app can start it, so none can turn the mic on. */
class SayExpenseActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        askToListen()?.let(::startActivity)
        finish()
    }
}

/**
 * What a tap on the widget or the tile opens: the talking panel, or the app listening where the panel may not go.
 * The app is asked through [AgentInbox]. Null when it has no launcher.
 */
internal fun Context.askToListen(): Intent? =
    if (GlobalContext.get().allowsPanel()) {
        Intent(this, TalkActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        openApp()?.also { AgentInbox.offer(ProposedAction.SayExpense(Clock.System.now())) }
    }

internal fun Context.openApp(): Intent? =
    packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** The panel shows amounts, so App lock keeps it away; a refused ledger and first run have their own screens. */
private fun Koin.allowsPanel(): Boolean =
    ledgerOpened() && get<Onboarding>().isFinished.value && !get<AppLock>().isOn && featureFlags().isOn(Flag.V2, debug = get<AppBuild>().debug)
