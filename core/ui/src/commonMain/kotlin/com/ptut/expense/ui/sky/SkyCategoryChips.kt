package com.ptut.expense.ui.sky

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.categories.CategoryChips
import com.ptut.expense.domain.categories.keepingOrder
import com.ptut.expense.domain.categories.sheetPickChanges
import com.ptut.expense.locale.LocalCopy

/**
 * Hick's law: [chips] shows four categories, then a More chip that opens every one of [all] in a
 * sheet. A tap keeps the chips where they are; a sheet pick not shown takes the last place.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryChipRow(
    chips: CategoryChips,
    all: List<Category>,
    selectedId: String?,
    onPick: (Category) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = SkySizes.chip,
    icons: Boolean = false,
    /** Where More's sheet sends "New category" and Edit. Null keeps the sheet a plain picker. */
    manage: CategoryManage? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    // Frozen on the first tap, so usage arriving after open can still order the row.
    var order by rememberSaveable(all.map { it.id }) { mutableStateOf<List<String>?>(null) }
    val steady = chips.keepingOrder(order, all, selectedId)
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        steady.shown.forEach { category ->
            SkyChip(
                label = category.name,
                selected = category.id == selectedId,
                onClick = {
                    order = steady.shown.map { it.id }
                    onPick(category)
                },
                height = height,
                icon = if (icons) PtutIcon.forCategory(category.icon).image else null,
            )
        }
        // With a way to manage, More always shows, so a short list still reaches New category.
        if (steady.hasMore || manage != null) MoreChip(count = steady.moreCount, height = height, onClick = { open = true })
    }
    if (open) {
        AllCategoriesSheet(
            all = all,
            selectedId = selectedId,
            icons = icons,
            // The screen can wait underneath, so the sheet is shut before Categories opens over it.
            manage = manage?.let { ways ->
                CategoryManage(
                    onNew = {
                        open = false
                        ways.onNew()
                    },
                    onEdit = {
                        open = false
                        ways.onEdit()
                    },
                )
            },
            onPick = {
                order = steady.shown.map { shown -> shown.id }
                if (sheetPickChanges(it, selectedId)) onPick(it)
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

/** "More" in the row's own chip shape; a screen reader hears how many wait behind it. */
@Composable
private fun MoreChip(count: Int, height: Dp, onClick: () -> Unit) {
    val common = LocalCopy.current.common
    SkyChip(
        label = common.more,
        selected = false,
        onClick = onClick,
        height = height,
        icon = PtutIcon.MoreHoriz.image,
        modifier = Modifier.semantics { contentDescription = if (count > 0) common.moreCategories(count) else common.more },
    )
}

@Composable
private fun AllCategoriesSheet(
    all: List<Category>,
    selectedId: String?,
    icons: Boolean,
    manage: CategoryManage?,
    onPick: (Category) -> Unit,
    onDismiss: () -> Unit,
) {
    val copy = LocalCopy.current
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Row(modifier = Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(
                copy.common.category,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (manage != null) SkyTextAction(label = copy.common.edit, onClick = { sheet.close(manage.onEdit) }, enabled = true)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(top = Spacing.sm)) {
            all.forEach { category ->
                SkyChoiceRow(
                    label = category.name,
                    selected = category.id == selectedId,
                    onClick = { sheet.close { onPick(category) } },
                    icon = if (icons) PtutIcon.forCategory(category.icon) else null,
                )
            }
            if (manage != null) {
                SkyDashedAddRow(
                    label = copy.categories.newCategory,
                    onClick = { sheet.close(manage.onNew) },
                    modifier = Modifier.padding(vertical = Spacing.sm),
                )
            }
        }
    }
}

/** A picker's ways out to the Categories screens: Edit opens the list, New opens a blank category. */
data class CategoryManage(val onNew: () -> Unit, val onEdit: () -> Unit)
