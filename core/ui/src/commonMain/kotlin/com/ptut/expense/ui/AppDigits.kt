package com.ptut.expense.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.ptut.expense.locale.inAppDigits

/** Draws a typed figure in the app's digits. The text stays 0–9, one character for one, so the cursor needs no mapping. */
object AppDigits : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(AnnotatedString(text.text.inAppDigits()), OffsetMapping.Identity)
}
