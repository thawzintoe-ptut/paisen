package com.ptut.expense.talk

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ptut.expense.agent.SpeechLanguage
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.Language
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.SkyAmount
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyButtonPair
import com.ptut.expense.ui.sky.SkyName
import com.ptut.expense.ui.sky.SkySheetSurface

/** The talking panel, low on the screen with the home screen still behind it. A tap outside closes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TalkPanel(viewModel: TalkViewModel, onEnd: (TalkEnd) -> Unit) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    LaunchedEffect(viewModel) { viewModel.start() }
    LaunchedEffect(ui.end) { ui.end?.let(onEnd) }
    // The newest words are the last ones.
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(BottomSheetDefaults.ScrimColor)
            .pointerInput(viewModel) { detectTapGestures { viewModel.close() } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(Spacing.xs),
    ) {
        // Takes its own taps, so one beside a button does not close it.
        SkySheetSurface(Modifier.pointerInput(Unit) { detectTapGestures { } }) {
            TalkHeader(ui, onLanguage = viewModel::speak, onClose = viewModel::close)
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(vertical = Spacing.sm),
            ) {
                if (ui.lines.isEmpty() && ui.hearing.isEmpty()) TalkExamples(ui)
                ui.lines.takeLast(DRAWN_LINES).forEach { TalkLineView(it, onUndo = viewModel::undo) }
                ui.question?.let { TalkQuestionView(it, viewModel) }
                if (ui.hearing.isNotEmpty()) Text(ui.hearing, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            }
            TalkMic(ui, viewModel)
        }
    }
}

@Composable
private fun TalkHeader(ui: TalkUiState, onLanguage: (SpeechLanguage?) -> Unit, onClose: () -> Unit) {
    val copy = LocalCopy.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.weight(1f)) {
            if (ui.offersAll) LanguageChoice(copy.talk.allLanguages, copy.talk.allLanguages, isChosen = ui.language == null) { onLanguage(null) }
            ui.languages.forEach { LanguageChoice(it.label, it.fullName, isChosen = it == ui.language) { onLanguage(it) } }
        }
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.size(Sizes.minTouchTarget).tappable(CircleShape, Role.Button, onClick = onClose),
        ) {
            Icon(PtutIcon.Close.image, copy.common.close, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(SkySizes.buttonGlyph))
        }
    }
}

@Composable
private fun LanguageChoice(label: String, fullName: String, isChosen: Boolean, onClick: () -> Unit) {
    val description = LocalCopy.current.add.voiceLanguageLabel(fullName)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = Sizes.minTouchTarget)
            .tappable(CircleShape, Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = description
                selected = isChosen
            },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (isChosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
    }
}

/** In the language being listened for, or one in each: an English sentence is no help to someone about to speak Burmese. */
@Composable
private fun TalkExamples(ui: TalkUiState) {
    val examples = ui.language?.examples() ?: ui.languages.map { it.examples().first() }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        examples.forEach { Text("“$it”", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private fun SpeechLanguage.examples(): List<String> = (Language.of(tag) ?: Language.English).copy.talk.examples

@Composable
private fun TalkLineView(line: TalkLine, onUndo: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        line.said?.let {
            Text(
                text = "“$it”",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.xs),
            )
        }
        line.answer?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (line.canUndo) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.heightIn(min = Sizes.minTouchTarget).tappable(CircleShape, Role.Button, onClick = onUndo),
            ) {
                Text(LocalCopy.current.common.undo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun TalkQuestionView(question: TalkQuestion, viewModel: TalkViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        question.rows.forEach { row ->
            TalkRow(row, onClick = if (question.answers == TalkAnswers.Pick) ({ viewModel.pick(row.id) }) else null)
        }
        when (question.answers) {
            TalkAnswers.YesNo -> SkyButtonPair(
                second = { SkyButton(question.no, onClick = viewModel::decline, kind = SkyButtonKind.Second) },
                main = { SkyButton(question.yes, onClick = viewModel::agree, kind = if (question.deletes) SkyButtonKind.Danger else SkyButtonKind.Ink) },
                modifier = Modifier.padding(top = Spacing.xs),
            )

            TalkAnswers.YesOrChange -> SkyButtonPair(
                second = { SkyButton(question.no, onClick = viewModel::correct, kind = SkyButtonKind.Second) },
                main = { SkyButton(question.yes, onClick = viewModel::agree) },
                modifier = Modifier.padding(top = Spacing.xs),
            )

            TalkAnswers.Say -> SkyButton(LocalCopy.current.talk.openApp, onClick = viewModel::openApp, kind = SkyButtonKind.Second, small = true)

            TalkAnswers.Pick -> Unit
        }
    }
}

@Composable
private fun TalkRow(row: TalkRowUiModel, onClick: (() -> Unit)?) {
    val shape = RoundedCornerShape(Spacing.sm)
    val fill = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.minTouchTarget)
            .then(if (onClick != null) Modifier.tappable(shape, Role.Button, ground = fill, onClick = onClick) else fill)
            .padding(horizontal = Spacing.s14, vertical = Spacing.s10),
    ) {
        Column(Modifier.weight(1f)) {
            SkyName(row.name)
            Text(row.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SkyAmount(row.amount)
    }
}

/** The mic, what it is doing, and Cancel beside it while a finger holds it: under it, the mic would move from under the finger. */
@Composable
private fun TalkMic(ui: TalkUiState, viewModel: TalkViewModel) {
    val copy = LocalCopy.current
    var isOff by remember { mutableStateOf(false) }
    val state = when {
        ui.isHeld -> if (isOff) copy.talk.letGoToCancel else copy.talk.letGoToFinish
        ui.phase == TalkPhase.Listening -> ui.question?.hint?.ifEmpty { null } ?: copy.add.listening
        ui.phase == TalkPhase.Reading -> copy.talk.oneMoment
        else -> if (ui.offersHold) copy.talk.tapOrHold else copy.talk.tapToTalk
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
            MicButton(ui, viewModel, onOff = { isOff = it })
            if (ui.isHeld) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .heightIn(min = Sizes.minTouchTarget)
                        .tappable(CircleShape, Role.Button, onClick = viewModel::cancelHold)
                        .padding(horizontal = Spacing.sm),
                ) {
                    Text(copy.common.cancel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Text(state, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** Its ring shows that the mic is open, and grows with the voice. */
@Composable
private fun MicButton(ui: TalkUiState, viewModel: TalkViewModel, onOff: (Boolean) -> Unit) {
    val copy = LocalCopy.current
    val scheme = MaterialTheme.colorScheme
    val listening = ui.phase == TalkPhase.Listening
    val reading = ui.phase == TalkPhase.Reading
    val still = ptutReduceMotion
    val loudness by viewModel.loudness.collectAsStateWithLifecycle()
    val reach = animateFloatAsState(if (still) 0f else loudness, tween(MaterialTheme.ptutMotion.keyDown.inMillis))
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(SkySizes.talkMic + (SkySizes.talkRingGap + SkySizes.talkRingReach + SkySizes.talkRing) * 2).drawBehind {
            if (!listening) return@drawBehind
            val radius = SkySizes.talkMic / 2 + SkySizes.talkRingGap + SkySizes.talkRingReach * reach.value
            drawCircle(scheme.primary.copy(alpha = RING_ALPHA), radius.toPx(), style = Stroke(SkySizes.talkRing.toPx()))
        },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(SkySizes.talkMic)
                .tappable(
                    CircleShape,
                    Role.Button,
                    ground = Modifier.background(if (reading) scheme.surfaceContainerHigh else scheme.primary, CircleShape),
                    onClick = viewModel::talk,
                )
                .semantics { contentDescription = if (listening) copy.add.stopListening else copy.talk.tapToTalk }
                .then(if (ui.offersHold) Modifier.holdToTalk(viewModel, onOff) else Modifier),
        ) {
            Icon(
                PtutIcon.Mic.image,
                contentDescription = null,
                tint = if (reading) scheme.onSurfaceVariant else scheme.onPrimary,
                modifier = Modifier.size(SkySizes.talkMicGlyph),
            )
        }
    }
}

/** Takes the finger before the button's own click, which stays for a screen reader and a keyboard. */
private fun Modifier.holdToTalk(viewModel: TalkViewModel, onOff: (Boolean) -> Unit) = pointerInput(viewModel) {
    awaitEachGesture {
        val finger = awaitFirstDown().also { it.consume() }.id
        onOff(false)
        viewModel.press()
        var isOnMic = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { lifted(finger, onOff) }
        if (isOnMic == null) {
            viewModel.hold()
            isOnMic = lifted(finger, onOff)
        }
        if (isOnMic) viewModel.letGo() else viewModel.cancelHold()
    }
}

/** Follows [finger] until it lifts, and says whether it was still on the mic. False too where Android took it away. */
private suspend fun AwaitPointerEventScope.lifted(finger: PointerId, onOff: (Boolean) -> Unit): Boolean {
    val slack = Size(Spacing.md.toPx(), Spacing.md.toPx())
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == finger } ?: return false
        val isOff = change.isOutOfBounds(size, slack)
        if (change.changedToUpIgnoreConsumed()) return !isOff && !change.isConsumed
        onOff(isOff)
        change.consume()
    }
}

private const val RING_ALPHA = 0.4f

/** The last answer and the one before it: more would hide the home screen. */
private const val DRAWN_LINES = 2
