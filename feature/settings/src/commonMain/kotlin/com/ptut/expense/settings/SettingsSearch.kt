package com.ptut.expense.settings

import com.ptut.expense.locale.AppText

/**
 * The rows that hold every word of [query] in their name, their line or their topic's name, each
 * under the topic it lives in, so the reader learns where it is. A topic is a place, not a result.
 */
fun SettingsUiState.found(query: String): List<SettingsGroupUiModel> {
    val words = query.split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    fun List<SettingsRowUiModel>.under(place: String) =
        SettingsGroupUiModel(rows = filter { row -> words.all { word -> "$place ${row.name} ${row.value}".contains(word, ignoreCase = true) } }, title = place)
    return groups.flatMap { group ->
        val (places, own) = group.rows.partition { behind(it) != null }
        places.map { place -> behind(place).orEmpty().under(place.name) } + own.under(AppText.copy.settings.title)
    }.filter { it.rows.isNotEmpty() }
}

private fun SettingsUiState.behind(row: SettingsRowUiModel): List<SettingsRowUiModel>? =
    if (row.id == SettingsAction.Help) help else pages[row.id]?.flatMap { it.rows }
