package com.ptut.expense.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.skyGround
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.appLockCopy
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyTextAction

/** App lock, offered once after first run, laid out as its steps are. System Back is left to the phone, as on step one. */
@Composable
fun LockOfferView(onTurnOn: () -> Unit, onNotNow: () -> Unit, modifier: Modifier = Modifier) {
    val text = appLockCopy()
    Column(
        modifier = modifier
            .fillMaxSize()
            .skyGround()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.md),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).stepArrive(wait = 0)) {
            IconCircle(PtutIcon.Lock, Modifier.padding(top = Spacing.xl))
            StepTitle(text.offerTitle)
            StepText(text.offerText, Modifier.padding(bottom = Spacing.md))
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.xs).stepArrive(wait = ACTIONS_WAIT),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SkyButton(label = text.offerTurnOn, onClick = onTurnOn, modifier = Modifier.fillMaxWidth())
            SkyTextAction(label = LocalCopy.current.onboarding.notNow, onClick = onNotNow, enabled = true, modifier = Modifier.padding(top = Spacing.xs))
        }
    }
}
