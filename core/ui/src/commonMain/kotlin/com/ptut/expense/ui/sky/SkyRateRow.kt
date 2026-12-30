package com.ptut.expense.ui.sky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.domain.Home
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.locale.inWesternDigits
import com.ptut.expense.ui.AppDigits

/**
 * Home money for one [unit] of another currency, typed: "Rate [8.2] ฿ per 1,000 K", then what the
 * entry saves as. [onTodaysRate] draws a link to a page that shows the day's rate, where one is known.
 */
@Composable
fun SkyRateRow(
    rateText: String,
    unit: String,
    homeLine: String?,
    onRate: (String) -> Unit,
    modifier: Modifier = Modifier,
    onTodaysRate: (() -> Unit)? = null,
    /** Off inside a sheet whose title already names the rate. */
    showLabel: Boolean = true,
    /** On in a sheet opened to type the rate, so the keyboard comes up with it. */
    focusOnStart: Boolean = false,
    /** The money the rate turns into: the home's, or the new home's while #47 converts. */
    homeSymbol: String = Home.money.symbol,
    note: String? = currencyCopy().rateNote,
) {
    val words = currencyCopy()
    val perUnit = words.perUnit(homeSymbol, unit)
    val focus = remember { FocusRequester() }
    if (focusOnStart) LaunchedEffect(Unit) { focus.requestFocus() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (showLabel) Text(words.rateLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            BasicTextField(
                value = rateText,
                // Some decimal keyboards print a comma; the row owns the filter, so no caller repeats it.
                onValueChange = { typed -> onRate(typed.replace(',', '.').inWesternDigits().filter { it.isDigit() || it == '.' }) },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = AppDigits,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .focusRequester(focus)
                    .width(SkySizes.rateField)
                    .heightIn(min = SkySizes.search)
                    .clip(PtutRadii.r12)
                    .background(MaterialTheme.ptut.raised)
                    .padding(horizontal = Spacing.s12, vertical = Spacing.s10)
                    .semantics { contentDescription = "${words.rateLabel}, $perUnit" },
            )
            Text(perUnit, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        homeLine?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        onTodaysRate?.let { SkyTextAction(label = words.todaysRate, onClick = it, enabled = true) }
    }
}
