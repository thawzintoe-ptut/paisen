package com.ptut.expense.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.Spacing
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyIntro
import com.ptut.expense.ui.sky.SkyListScreen
import com.ptut.expense.ui.sky.SkyNoticeCard

/**
 * #207: what the model does, how big it is, and where it comes from, said before a download and
 * not after. Without it the app works as before: Quick add stays hidden and Siri still fills forms.
 */
@Composable
fun AssistantModelView(
    uiState: AssistantModelUiState,
    onAct: (AssistantAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = LocalCopy.current.settings
    SkyListScreen(title = text.assistant, onBack = onBack, modifier = modifier) {
        item { SkyIntro(text.assistantIntro) }
        item {
            SkyNoticeCard(
                title = uiState.status,
                text = text.assistantPrivacy,
                icon = PtutIcon.AutoAwesome.image,
                modifier = Modifier.padding(horizontal = Spacing.sm),
            )
        }
        uiState.action?.let { action ->
            item {
                val uri = LocalUriHandler.current
                SkyButton(
                    label = when (action) {
                        AssistantAction.Download -> text.downloadOnWifi
                        AssistantAction.Remove -> text.removeFromPhone
                        AssistantAction.GetFromStore -> text.getFromPlay
                    },
                    onClick = { if (action == AssistantAction.GetFromStore) uri.openUri(PLAY_LISTING) else onAct(action) },
                    kind = if (action == AssistantAction.Remove) SkyButtonKind.DangerOutline else SkyButtonKind.Ink,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.sm),
                )
            }
        }
        item {
            Text(
                text = text.shortCommands,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )
        }
    }
}

/** The store page; Play then installs the copy its AI packs reach. */
private const val PLAY_LISTING = "https://play.google.com/store/apps/details?id=com.ptut.expense"
