package com.ptut.expense.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsSearchTest {

    @Test
    fun `a word finds the rows it names under the topic they live in`() {
        assertEquals(listOf("Notifications" to listOf("Evening summary", "Summary time")), found("sum"))
    }

    @Test
    fun `capitals and spaces around the words do not matter`() {
        assertEquals(listOf("Safety and privacy" to listOf("App lock")), found("  APP   lock "))
    }

    @Test
    fun `a row must hold every word`() {
        assertEquals(listOf("Notifications" to listOf("Summary time")), found("summary time"))
    }

    /** People search for what a setting does as often as for its name. */
    @Test
    fun `a word from the row's own line finds it`() {
        assertEquals(listOf("Safety and privacy" to listOf("App lock")), found("fingerprint"))
    }

    @Test
    fun `a topic's name finds every row in it`() {
        assertEquals(listOf("Notifications" to listOf("Slip notifications", "Evening summary", "Summary time")), found("notifications"))
    }

    @Test
    fun `a row on settings itself is found under settings`() {
        assertEquals(listOf("Settings" to listOf("Language")), found("english"))
    }

    @Test
    fun `the rows behind help are found too`() {
        assertEquals(listOf("Help and feedback" to listOf("Licences")), found("licences"))
    }

    @Test
    fun `Burmese words are found the same way`() {
        assertEquals(listOf("Safety and privacy" to listOf("အက်ပ် သော့ခတ်မယ်")), found("သော့", lock = row(SettingsAction.AppLock, "အက်ပ် သော့ခတ်မယ်", "လက်ဗွေ")))
    }

    @Test
    fun `words that match nothing find nothing`() {
        assertEquals(emptyList(), found("dark mode"))
    }

    @Test
    fun `an empty field finds nothing`() {
        assertEquals(emptyList(), found("   "))
    }

    private fun found(query: String, lock: SettingsRowUiModel = row(SettingsAction.AppLock, "App lock", "Fingerprint, face or phone PIN")) =
        state(lock).found(query).map { group -> group.title to group.rows.map { it.name } }

    private fun state(lock: SettingsRowUiModel) = SettingsUiState(
        groups = listOf(
            SettingsGroupUiModel(
                listOf(
                    row(SettingsAction.Notifications, "Notifications", "Slips, evening summary at 20:00"),
                    row(SettingsAction.Safety, "Safety and privacy", "Never backed up · app lock is off"),
                ),
            ),
            SettingsGroupUiModel(listOf(row(SettingsAction.Language, "Language", "English"))),
            SettingsGroupUiModel(listOf(row(SettingsAction.Help, "Help and feedback", "Send feedback, licences"))),
        ),
        pages = mapOf(
            SettingsAction.Notifications to listOf(
                SettingsGroupUiModel(
                    listOf(
                        row(SettingsAction.SlipNotices, "Slip notifications", "When a slip is filed or needs a check"),
                        row(SettingsAction.EveningSummary, "Evening summary", "Your day each evening, your week on Sundays"),
                        row(SettingsAction.EveningTime, "Summary time", "20:00"),
                    ),
                ),
            ),
            SettingsAction.Safety to listOf(SettingsGroupUiModel(listOf(row(SettingsAction.ExportLedger, "Backup", "Backup file"))), SettingsGroupUiModel(listOf(lock))),
        ),
        help = listOf(row(SettingsAction.Feedback, "Send feedback", FEEDBACK_ADDRESS), row(SettingsAction.Licences, "Licences", "Fonts and Burmese text")),
    )

    private fun row(id: SettingsAction, name: String, value: String) = SettingsRowUiModel(id = id, name = name, value = value, icon = "help")
}
