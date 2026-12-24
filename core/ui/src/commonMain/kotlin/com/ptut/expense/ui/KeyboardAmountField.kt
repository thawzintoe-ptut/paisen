package com.ptut.expense.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.fitScale
import com.ptut.expense.design.ptutType
import com.ptut.expense.locale.inAppDigits
import com.ptut.expense.ui.sky.AmountSize
import com.ptut.expense.ui.sky.styles

/**
 * The amount, typed with the number keyboard (#204): Check slip opens it on an unread amount or a
 * tap, the add sheet as soon as it opens. A supplied amount opens selected, so the first digit
 * replaces it, the way [AmountEntry.pending] works on a pad.
 *
 * Drawn as every page's large amount is, [symbol] raised and the decimals small, and smaller when it
 * is too long for its room. [color] is its ink; the add sheet passes green for money in.
 */
@Composable
fun KeyboardAmountField(
    entry: AmountEntry,
    onType: (AmountEntry) -> Unit,
    label: String,
    openOnStart: Boolean,
    symbol: String,
    modifier: Modifier = Modifier,
    /** The add sheet's symbol opens the currency list. */
    symbolModifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    centred: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    var field by remember { mutableStateOf(TextFieldValue(entry.typed)) }
    var focused by remember { mutableStateOf(false) }
    val open = {
        field = TextFieldValue(entry.typed, entry.selection())
        focusRequester.requestFocus()
    }
    val openNow by rememberUpdatedState(open)
    LaunchedEffect(Unit) { if (openOnStart) openNow() }

    val type = AmountSize.Page.styles(MaterialTheme.ptutType)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(
        contentAlignment = if (centred) Alignment.Center else Alignment.CenterStart,
        // The figure is only as wide as its digits, so the rest of its line opens it too.
        modifier = modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { if (!focused) openNow() } },
    ) {
        val look = remember(type) { SmallDecimals(type.fraction) }
        val caret = with(density) { (Spacing.xxs + Spacing.s2).roundToPx() }
        val scale = remember(entry.display, symbol, type, constraints.maxWidth) {
            val natural = measurer.measure(symbol, type.symbol).size.width + measurer.measure(look.of(entry.display), type.whole).size.width
            fitScale(natural * 1f, (constraints.maxWidth - caret) * 1f)
        }
        val whole = type.whole.copy(fontSize = type.whole.fontSize * scale, color = color)
        val small = type.symbol.copy(fontSize = type.symbol.fontSize * scale)
        val scaled = remember(type, scale) { SmallDecimals(type.fraction.copy(fontSize = type.fraction.fontSize * scale)) }
        val width = with(density) { (measurer.measure(scaled.of(entry.display), whole).size.width + Spacing.s2.roundToPx()).toDp() }
        val raise = with(density) { (small.fontSize * type.raise).roundToPx() }
        val signWidth = measurer.measure(symbol, small).size.width
        // A Burmese ၀ has a taller line than the empty field, so the field starts lower and the cursor stands beside it.
        val drop = if (entry.typed.isEmpty()) {
            with(density) { (measurer.measure(entry.display.inAppDigits(), whole).firstBaseline - measurer.measure("", whole).firstBaseline).coerceAtLeast(0f).toDp() }
        } else {
            Spacing.none
        }
        Row {
            Text(
                text = symbol,
                style = small,
                color = color,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .alignBy { it[FirstBaseline] + raise }
                    .padding(end = Spacing.xxs)
                    .overhangStart(signWidth)
                    .then(symbolModifier),
            )
            Box(Modifier.alignByBaseline()) {
                if (entry.typed.isEmpty()) Text(entry.display.inAppDigits(), style = whole, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    // Follows the entry if it changed under the field, so the two never disagree. Unfocused,
                    // a figure filled in from elsewhere (a typed phrase) is not left showing a selection.
                    value = if (field.text == entry.typed) field else TextFieldValue(entry.typed, if (focused) entry.selection() else TextRange(entry.typed.length)),
                    onValueChange = { next ->
                        val typed = AmountEntry.ofText(next.text, entry.digits) ?: return@BasicTextField
                        field = next.copy(text = typed.typed)
                        if (typed.typed != entry.typed) onType(typed)
                    },
                    singleLine = true,
                    textStyle = whole,
                    visualTransformation = scaled,
                    // #42: kyat and the other no-decimal currencies get the keyboard with no point on it.
                    keyboardOptions = KeyboardOptions(keyboardType = if (entry.digits == 0) KeyboardType.Number else KeyboardType.Decimal),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .padding(top = drop)
                        .width(width)
                        .focusRequester(focusRequester)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = label },
                )
                // Until the field has focus, a tap selects the figure rather than dropping a cursor in it.
                if (!focused) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { openNow() } })
            }
        }
    }
}

/** Takes [width] in the row; a wider tap area hangs over the start, so it never pushes the digits away. */
private fun Modifier.overhangStart(width: Int) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val taken = minOf(width, placeable.width)
    layout(taken, placeable.height) { placeable.placeRelative(taken - placeable.width, 0) }
}

/** Draws the point and what follows it in [style], in the app's digits. One character for one, so the cursor needs no mapping. */
private data class SmallDecimals(val style: TextStyle) : VisualTransformation {
    fun of(amount: String): AnnotatedString = buildAnnotatedString {
        append(amount.inAppDigits())
        val point = amount.indexOf('.')
        if (point >= 0) addStyle(SpanStyle(fontSize = style.fontSize, letterSpacing = style.letterSpacing), point, amount.length)
    }

    override fun filter(text: AnnotatedString) = TransformedText(of(text.text), OffsetMapping.Identity)
}

/** A supplied figure is selected whole; one being typed keeps the cursor at its end. */
private fun AmountEntry.selection(): TextRange = if (pending) TextRange(0, typed.length) else TextRange(typed.length)
