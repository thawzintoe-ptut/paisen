package com.ptut.expense.ui.sky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.categoryTint
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.DEFAULT_COLOR
import com.ptut.expense.domain.Direction
import com.ptut.expense.locale.LocalCopy

/**
 * One transaction on Home and in History (p05, p15): a category circle, the shop over its meta, the
 * amount over its time. Takes strings, so both lists reuse it.
 */
@Composable
fun SkyTransactionRow(
    merchant: String,
    meta: String,
    amount: String,
    icon: String,
    direction: Direction,
    modifier: Modifier = Modifier,
    time: String? = null,
    /** Why this row needs a look, on a yellow pill under [meta]. */
    note: String? = null,
    categoryColor: String = DEFAULT_COLOR,
    /** FR-21: null where no record stands behind the row, so it neither looks nor acts tappable. */
    onClick: (() -> Unit)? = null,
    /** The record's id, so its circle and amount grow into the record when the row is opened. */
    sharedId: String? = null,
) {
    val tint = categoryTint(categoryColor, icon)
    val type = MaterialTheme.ptutType
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick == null) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    Modifier.tappable(RectangleShape, Role.Button, onClick = onClick)
                },
            )
            .heightIn(min = SkySizes.transactionRow)
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .skyShared(sharedId?.let { SkySharedKey(it, SkySharedKey.Part.Circle) })
                .size(SkySizes.rowCircle)
                .clip(CircleShape)
                .background(tint.fill),
        ) {
            Icon(
                imageVector = PtutIcon.forCategory(icon).image,
                contentDescription = null,
                tint = tint.on,
                modifier = Modifier.size(SkySizes.rowGlyph),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            SkyName(merchant)
            Text(meta, style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) SkyStatusPill(note, modifier = Modifier.padding(top = Spacing.xxs), tone = SkyStatusPillTone.Check, icon = PtutIcon.Error.image)
        }
        Column(horizontalAlignment = Alignment.End) {
            val income = direction == Direction.Income
            val ink = if (income) MaterialTheme.ptut.ok else MaterialTheme.ptut.signatureInk
            val record = LocalCopy.current.record
            // Colour alone would leave red-green colour blindness and screen readers guessing: income
            // also carries an arrow, and every amount is spoken with its direction.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = "$amount, ${when (direction) {
                        Direction.Income -> record.received
                        Direction.Expense -> record.spent
                        Direction.Saving -> record.putAside
                    }}"
                },
            ) {
                if (income) {
                    Icon(
                        imageVector = PtutIcon.CallReceived.image,
                        contentDescription = null,
                        tint = ink,
                        modifier = Modifier.padding(end = Spacing.xxs).size(SkySizes.moneyInArrow),
                    )
                }
                SkyAmount(amount, color = ink)
            }
            if (time != null) {
                Text(time, style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A label and its value on confirm and detail (p13, p16), with the hairline under it unless it is a card's [last]. A tap on an [editable] one changes it. */
@Composable
fun SkyKeyValueRow(label: String, value: String, modifier: Modifier = Modifier, last: Boolean = false, editable: Boolean = false) {
    val rule = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .heightIn(min = SkySizes.keyValueRow)
            .then(if (last) Modifier else Modifier.bottomHairline(rule))
            .padding(vertical = Spacing.s12),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.ptutType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        if (editable) EditGlyph()
    }
}

/**
 * [SkyKeyValueRow] with its value typed in place: a slip's shop on confirm (p13). The pencil says it
 * can change, and the field is named by [label] once [placeholder] is drawn over it. A tap anywhere
 * on the row, pencil and label included, puts the cursor in the field: a pencil-sized button would
 * fall under the 48 floor, and a 48 one would make this row taller than the rows beside it.
 */
@Composable
fun SkyEditableKeyValueRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    last: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val rule = MaterialTheme.colorScheme.outlineVariant
    val hint = MaterialTheme.colorScheme.onSurfaceVariant
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.keyValueRow)
            .then(if (last) Modifier else Modifier.bottomHairline(rule))
            .tappable(RectangleShape, Role.Button) {
                field.requestFocus()
                keyboard?.show()
            }
            .padding(vertical = Spacing.s12),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.ptutType.meta, color = hint, modifier = Modifier.padding(end = Spacing.s6))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.titleSmall,
                    color = hint,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleSmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                ),
                visualTransformation = visualTransformation,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(field)
                    .semantics { contentDescription = label },
            )
        }
        EditGlyph()
    }
}

/** Says the row can change. The whole row takes the tap. */
@Composable
private fun EditGlyph() = Icon(
    imageVector = PtutIcon.Edit.image,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurface,
    modifier = Modifier.size(SkySizes.chipGlyph),
)

private fun Modifier.bottomHairline(color: Color) = drawBehind {
    val weight = SkySizes.hairline.toPx()
    drawRect(color, topLeft = Offset(0f, size.height - weight), size = Size(size.width, weight))
}

/** The rule above the first key-value row, so a group of them is closed at both ends (p13, p16). */
@Composable
fun SkyHairline(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(SkySizes.hairline)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}
