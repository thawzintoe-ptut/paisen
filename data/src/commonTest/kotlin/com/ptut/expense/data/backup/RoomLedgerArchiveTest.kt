package com.ptut.expense.data.backup

import com.ptut.expense.data.local.dao.CatalogBackupDao
import com.ptut.expense.data.local.dao.CategoryDao
import com.ptut.expense.data.local.dao.LedgerMergeDao
import com.ptut.expense.data.local.dao.TransactionDao
import com.ptut.expense.data.local.entity.CategoryEntity
import com.ptut.expense.data.local.entity.RuleEntity
import com.ptut.expense.data.local.entity.SeenAccountEntity
import com.ptut.expense.data.local.entity.SubCategoryEntity
import com.ptut.expense.data.local.entity.TransactionEntity
import com.ptut.expense.data.repository.PlayTables
import com.ptut.expense.data.repository.RoomLedgerArchive
import com.ptut.expense.data.repository.RoomPlayBook
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.WeeklyTarget
import com.ptut.expense.domain.backup.BackupProblem
import com.ptut.expense.domain.backup.BackupUnreadable
import com.ptut.expense.domain.backup.LedgerBackup
import com.ptut.expense.domain.home.FakeHomeBook
import com.ptut.expense.domain.play.Goal
import com.ptut.expense.domain.play.GoalDay
import com.ptut.expense.domain.play.StampKind
import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.FIRST_FIND_SEEN
import com.ptut.expense.domain.settings.FakeAppSettingsStore
import com.ptut.expense.domain.settings.PlayChoices
import com.ptut.expense.domain.slip.SlipOwner
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.Language
import com.ptut.expense.locale.LanguageStore
import com.ptut.expense.locale.NoteTone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class RoomLedgerArchiveTest {

    @AfterTest
    fun backToEnglish() = AppText.use(Language.English)

    private val satangExact = row(id = "t1", amountMinor = 2_825, reference = "0142K9")
    private val byHand = row(id = "t2", amountMinor = 7_000, reference = null, source = "Manual")

    @Test
    fun `export then import into an empty ledger returns the same rows satang for satang`() = runTest {
        val file = archive(holding = listOf(satangExact, byHand)).export()

        val empty = FakeLedgerTable()
        val report = archive(table = empty).restore(file)

        assertEquals(2, report.added)
        assertEquals(listOf(satangExact, byHand), empty.rows.sortedBy { it.id })
        // FR-9: 28.25 baht is 2825 satang on both sides. A Double here would land 2824 or 2826.
        assertEquals(2_825L, empty.rows.single { it.id == "t1" }.amountMinor)
    }

    @Test
    fun `a planned mark survives export and import`() = runTest {
        val planned = byHand.copy(planned = true)
        val file = archive(holding = listOf(satangExact, planned)).export()

        val empty = FakeLedgerTable()
        archive(table = empty).restore(file)

        assertEquals(true, empty.rows.single { it.id == planned.id }.planned)
        assertEquals(false, empty.rows.single { it.id == satangExact.id }.planned)
    }

    @Test
    fun `a kyat row keeps its kyat and its rate through export and import`() = runTest {
        val kyat = satangExact.copy(currency = "MMK", originalMinor = 29_500, rateUnscaled = 82, rateScale = 4, amountMinor = 24_190)
        val file = archive(holding = listOf(kyat, byHand)).export()

        val empty = FakeLedgerTable()
        archive(table = empty).restore(file)

        assertEquals(kyat, empty.rows.single { it.id == kyat.id })
        assertEquals("THB", empty.rows.single { it.id == byHand.id }.currency)
    }

    @Test
    fun `a file from a kyat phone is refused by a baht ledger that has rows`() = runTest {
        val kyatFile = archive(holding = listOf(satangExact)).export().replace("\"homeCurrency\": \"THB\"", "\"homeCurrency\": \"MMK\"")

        val failure = assertFailsWith<BackupUnreadable> { archive(table = FakeLedgerTable(byHand), homeBook = FakeHomeBook(rows = 1)).restore(kyatFile) }

        assertEquals(BackupProblem.OtherHome(file = "MMK", here = "THB"), failure.problem)
    }

    @Test
    fun `the preview of a kyat file is refused by a baht ledger that has rows and names the home to an empty one`() = runTest {
        val kyatFile = archive(holding = listOf(satangExact)).export()
            .replace("\"homeCurrency\": \"THB\"", "\"homeCurrency\": \"MMK\"")
            .replace("\"homeZone\": \"Asia/Bangkok\"", "\"homeZone\": \"Asia/Yangon\"")

        assertFailsWith<BackupUnreadable> { archive(homeBook = FakeHomeBook(rows = 1)).preview(kyatFile) }

        val preview = archive(homeBook = FakeHomeBook()).preview(kyatFile)
        assertEquals("MMK" to "Asia/Yangon", preview.homeCurrency to preview.homeZone)
    }

    @Test
    fun `a baht file from another zone gives an empty ledger its days and leaves a ledger with rows alone`() = runTest {
        val yangonFile = archive(holding = listOf(satangExact)).export().replace("\"homeZone\": \"Asia/Bangkok\"", "\"homeZone\": \"Asia/Yangon\"")
        val empty = FakeHomeBook()
        val full = FakeHomeBook(rows = 1)

        try {
            archive(table = FakeLedgerTable(), homeBook = empty).restore(yangonFile)
            archive(table = FakeLedgerTable(byHand), homeBook = full).restore(yangonFile)

            assertEquals("Asia/Yangon", empty.chosen.single().zoneId)
            assertEquals(emptyList(), full.chosen)
        } finally {
            Home.use(HomeChoice.Default)
        }
    }

    @Test
    fun `an empty ledger takes a kyat file's home and its rows come back in kyat`() = runTest {
        val kyatFile = archive(holding = listOf(satangExact)).export()
            .replace("\"homeCurrency\": \"THB\"", "\"homeCurrency\": \"MMK\"")
            .replace("\"homeZone\": \"Asia/Bangkok\"", "\"homeZone\": \"Asia/Yangon\"")
        val book = FakeHomeBook()
        val empty = FakeLedgerTable()

        try {
            archive(table = empty, homeBook = book).restore(kyatFile)

            assertEquals("MMK", book.chosen.single().money.code)
            assertEquals("Asia/Yangon", book.chosen.single().zoneId)
            assertEquals("MMK", empty.rows.single().currency)
        } finally {
            Home.use(HomeChoice.Default)
        }
    }

    @Test
    fun `a file from before home is read as baht`() = runTest {
        val old = archive(holding = listOf(satangExact)).export().replace(Regex(""",\s*"homeCurrency": "THB",\s*"homeZone": "Asia/Bangkok""""), "")
        val empty = FakeLedgerTable()

        archive(table = empty).restore(old)

        assertEquals("THB", empty.rows.single().currency)
    }

    @Test
    fun `importing the same file twice adds no rows`() = runTest {
        val file = archive(holding = listOf(satangExact, byHand)).export()

        val table = FakeLedgerTable()
        archive(table = table).restore(file)
        val second = archive(table = table).restore(file)

        assertEquals(0, second.added)
        assertEquals(2, second.alreadyHeld)
        assertEquals(2, table.rows.size)
    }

    @Test
    fun `importing into a ledger that already holds rows keeps them`() = runTest {
        val existing = row(id = "kept", amountMinor = 50_000, reference = "999")
        val table = FakeLedgerTable(existing)
        val file = archive(holding = listOf(satangExact)).export()

        archive(table = table).restore(file)

        assertTrue(existing in table.rows)
        assertEquals(2, table.rows.size)
    }

    @Test
    fun `a row that reached the ledger by scan is not added again by file`() = runTest {
        // Same reference, amount and instant under a different id: one slip, photographed and
        // also exported. The F3 content key is what catches it, not the primary key.
        val rephotographed = satangExact.copy(id = "different-id")
        val file = archive(holding = listOf(rephotographed)).export()

        val table = FakeLedgerTable(satangExact)
        val report = archive(table = table).restore(file)

        assertEquals(0, report.added)
        assertEquals(1, table.rows.size)
    }

    @Test
    fun `a file written by a newer format is refused by version rather than read as far as it goes`() = runTest {
        val later = LedgerBackup.FORMAT + 1
        val newer = archive(holding = listOf(satangExact)).export().replace("\"format\": ${LedgerBackup.FORMAT}", "\"format\": $later")

        val failure = assertFailsWith<BackupUnreadable> { archive().restore(newer) }

        assertEquals(BackupProblem.OtherVersion(later), failure.problem)
    }

    @Test
    fun `a file with a row Gemini added asks an older build to update`() = runTest {
        val fromGemini = byHand.copy(source = "Gemini")
        val file = archive(holding = listOf(satangExact, fromGemini)).export()

        val empty = FakeLedgerTable()
        archive(table = empty).restore(file)

        // 1.5.0-rc.2 and older read up to 9, and say "update the app" to anything above it.
        assertEquals(11, formatIn(file))
        assertEquals(listOf(satangExact, fromGemini), empty.rows.sortedBy { it.id })
    }

    @Test
    fun `a file with no such row still opens in an older build`() = runTest {
        assertEquals(9, formatIn(archive(holding = listOf(satangExact, byHand)).export()))
    }

    private fun formatIn(file: String): Int = Regex("\"format\": (\\d+)").find(file)!!.groupValues[1].toInt()

    @Test
    fun `play's facts survive export and import`() = runTest {
        val held = PlayTables()
        val book = RoomPlayBook(held)
        val monday = LocalDate(2026, 11, 23)
        book.markCleared(monday, atEpochMillis = 10, stamp = StampKind.NightOwl)
        book.answer(monday, "cat:food|cat:transport", right = true, pickedFirst = true, atEpochMillis = 11)
        book.fixPaisenGuess(monday, Satang(120_000))
        book.seal("2026-10", atEpochMillis = 12, on = monday)
        book.saveGoal(Goal("g1", "Trip", Satang(500_000), "THB", monday, createdAtEpochMillis = 13))
        book.answerDay(GoalDay("g1", monday, Satang(30_000), atEpochMillis = 14))
        book.answerDay(GoalDay("g1", monday.plus(1, DateTimeUnit.DAY), usual = null, atEpochMillis = 15))
        val file = archive(holding = listOf(satangExact), play = held).export()

        val empty = PlayTables()
        archive(play = empty).restore(file)

        assertEquals(held.dayRows.value, empty.dayRows.value)
        assertEquals(held.weekRows.value, empty.weekRows.value)
        assertEquals(held.monthRows.value, empty.monthRows.value)
        assertEquals(held.stampRows.value, empty.stampRows.value)
        assertEquals(held.goalRows.value, empty.goalRows.value)
        assertEquals(2, empty.goalDayRows.value.size)
        assertEquals(held.goalDayRows.value, empty.goalDayRows.value)
    }

    @Test
    fun `a jar's accounts survive export and import and the phone's own count stays`() = runTest {
        val held = PlayTables()
        held.seenRows.value = mapOf(
            "x1234" to SeenAccountEntity("x1234", "THAW Z", seenCount = 3, lastSeenEpochMillis = 10),
            "x9876" to SeenAccountEntity("x9876", "THAW Z", seenCount = 1, lastSeenEpochMillis = 11),
        )
        val file = archive(play = held).export()
        val phone = PlayTables()
        phone.seenRows.value = mapOf("x1234" to SeenAccountEntity("x1234", "THAW Z", seenCount = 5, lastSeenEpochMillis = 20))

        archive(play = phone).restore(file)

        assertEquals(5, phone.seenRows.value.getValue("x1234").seenCount)
        assertEquals(held.seenRows.value["x9876"], phone.seenRows.value["x9876"])
    }

    @Test
    fun `a restore replaces this phone's settings with the file's and keeps the lock and usage id`() = runTest {
        val written = AppChoices(
            moodByTimeOfDay = false,
            weeklyCheckIn = false,
            weeklyTarget = WeeklyTarget("food", Satang(150_000)),
            slipOwner = SlipOwner(name = "MR. THAW Z"),
            noteTone = NoteTone.Playful,
            play = PlayChoices(on = true, guess = false, seenTips = setOf("jar", "stamps"), welcomedOn = "2026-11-01"),
        )
        val file = archive(settings = AppSettings(FakeAppSettingsStore(written)), language = HeldLanguage(Language.Burmese)).export()
        val phone = AppSettings(FakeAppSettingsStore(AppChoices(appLock = true, usageId = "phone-id")))
        val language = HeldLanguage(null)

        val report = archive(settings = phone, language = language).restore(file)

        // #145: restored rows were not found by this phone, so the first find's card is put away.
        val restoredPlay = written.play.copy(seenTips = written.play.seenTips + FIRST_FIND_SEEN)
        assertEquals(written.copy(appLock = true, usageId = "phone-id", play = restoredPlay), phone.choices.value)
        assertEquals(Language.Burmese, language.held)
        // Saved, and handed back for the screen to put on: the archive never switches the app itself.
        assertEquals(Language.Burmese, report.language)
        assertEquals(Language.English, AppText.language.value)
    }

    @Test
    fun `a restore keeps this phone's usage opt-out and the slip name it learned`() = runTest {
        val file = archive(settings = AppSettings(FakeAppSettingsStore(AppChoices(shareUsage = true)))).export()
        val phone = AppSettings(FakeAppSettingsStore(AppChoices(shareUsage = false, slipOwner = SlipOwner(name = "MR. THAW Z"))))

        archive(settings = phone).restore(file)

        assertEquals(false, phone.choices.value.shareUsage)
        assertEquals("MR. THAW Z", phone.choices.value.slipOwner.name)
    }

    @Test
    fun `the preview says when a file carries settings`() = runTest {
        val withSettings = archive(settings = AppSettings(FakeAppSettingsStore())).export()
        val without = archive(holding = listOf(satangExact)).export()

        assertTrue(archive().preview(withSettings).hasSettings)
        assertEquals(false, archive().preview(without).hasSettings)
    }

    @Test
    fun `a weekly target on a category this phone does not hold is dropped`() = runTest {
        val file = archive(settings = AppSettings(FakeAppSettingsStore(AppChoices(weeklyTarget = WeeklyTarget("pets", Satang(90_000)))))).export()
        val phone = AppSettings(FakeAppSettingsStore(AppChoices(weeklyTarget = WeeklyTarget("food", Satang(50_000)))))

        archive(settings = phone).restore(file)

        assertEquals(null, phone.choices.value.weeklyTarget)
    }

    @Test
    fun `a file from before settings leaves this phone's settings alone`() = runTest {
        val file = archive(holding = listOf(satangExact)).export()
        val choices = AppChoices(moodByTimeOfDay = false, noteTone = NoteTone.Playful)
        val phone = AppSettings(FakeAppSettingsStore(choices))

        archive(settings = phone).restore(file)

        assertEquals(choices, phone.choices.value.copy(lastExportOn = null))
    }

    @Test
    fun `a restored file is the last copy of a phone that held nothing else`() = runTest {
        val file = archive(holding = listOf(satangExact), clock = At("2026-11-01T05:00:00Z")).export()
        val empty = AppSettings(FakeAppSettingsStore())
        val same = AppSettings(FakeAppSettingsStore())

        archive(settings = empty).restore(file)
        archive(holding = listOf(satangExact), table = FakeLedgerTable(satangExact), settings = same).restore(file)

        assertEquals("2026-11-01", empty.choices.value.lastExportOn)
        assertEquals("2026-11-01", same.choices.value.lastExportOn)
    }

    @Test
    fun `a restored file is no copy of the entries it does not hold`() = runTest {
        val file = archive(holding = listOf(satangExact), clock = At("2026-11-01T05:00:00Z")).export()
        val phone = AppSettings(FakeAppSettingsStore())

        archive(holding = listOf(byHand), table = FakeLedgerTable(byHand), settings = phone).restore(file)

        assertEquals(null, phone.choices.value.lastExportOn)
    }

    @Test
    fun `restoring an old file keeps the day of a later copy`() = runTest {
        val file = archive(holding = listOf(satangExact), clock = At("2026-11-01T05:00:00Z")).export()
        val phone = AppSettings(FakeAppSettingsStore(AppChoices(lastExportOn = "2026-12-01")))

        archive(holding = listOf(satangExact), table = FakeLedgerTable(satangExact), settings = phone).restore(file)

        assertEquals("2026-12-01", phone.choices.value.lastExportOn)
    }

    @Test
    fun `a file with no entries is no copy`() = runTest {
        val file = archive(settings = AppSettings(FakeAppSettingsStore())).export()
        val phone = AppSettings(FakeAppSettingsStore())

        archive(settings = phone).restore(file)

        assertEquals(null, phone.choices.value.lastExportOn)
    }

    @Test
    fun `a day the phone marked before the import keeps its mark and takes the file's answer`() = runTest {
        val monday = LocalDate(2026, 11, 23)
        val held = PlayTables()
        RoomPlayBook(held).answer(monday, "cat:food|cat:transport", right = false, pickedFirst = true, atEpochMillis = 11)
        val file = archive(holding = listOf(satangExact), play = held).export()
        // A fresh install clears its empty tray today before the reader reaches Import.
        val fresh = PlayTables()
        RoomPlayBook(fresh).markCleared(monday, atEpochMillis = 50, stamp = StampKind.Monday)

        archive(play = fresh).restore(file)

        val day = fresh.dayRows.value.getValue(monday.toString())
        assertEquals(50L, day.clearedAtEpochMillis)
        assertEquals("cat:food|cat:transport", day.questionKey)
        assertEquals(true, day.pickedFirst)
    }

    @Test
    fun `a restore keeps the phone's own turned card over the file's face-down one`() = runTest {
        val monday = LocalDate(2026, 11, 23)
        val older = PlayTables()
        RoomPlayBook(older).markCleared(monday, atEpochMillis = 10, stamp = StampKind.Monday)
        val file = archive(play = older).export()
        val phone = PlayTables()
        RoomPlayBook(phone).markCleared(monday, atEpochMillis = 10, stamp = StampKind.Monday)
        RoomPlayBook(phone).reveal("Monday:2026-11-23", atEpochMillis = 20)

        archive(play = phone).restore(file)

        assertEquals(20L, phone.stampRows.value.getValue("Monday:2026-11-23").revealedAtEpochMillis)
    }

    @Test
    fun `a format 4 file imports with no play`() = runTest {
        val format4 = archive(holding = listOf(satangExact)).export().replace("\"format\": ${LedgerBackup.FORMAT}", "\"format\": 4")
        val empty = PlayTables()

        val report = archive(play = empty).restore(format4)

        assertEquals(1, report.added)
        assertTrue(empty.stampRows.value.isEmpty())
    }

    @Test
    fun `text that is not a ledger file is refused`() = runTest {
        assertFailsWith<BackupUnreadable> { archive().restore("""{"hello":"world"}""") }
    }

    @Test
    fun `an unknown direction refuses the whole file rather than guessing`() = runTest {
        val tampered = archive(holding = listOf(satangExact)).export()
            .replace("\"Expense\"", "\"Outgoing\"")
        val table = FakeLedgerTable()

        assertFailsWith<BackupUnreadable> { archive(table = table).restore(tampered) }

        // Nothing lands, so a refused file leaves the ledger exactly as it was.
        assertEquals(0, table.rows.size)
    }

    @Test
    fun `a category this install does not hold becomes no category and the row still lands`() = runTest {
        val foreign = row(id = "t9", amountMinor = 1_000, reference = "r9").copy(categoryId = "hobbies")
        val file = archive(holding = listOf(foreign)).export()

        val table = FakeLedgerTable()
        archive(table = table).restore(file)

        assertEquals(1, table.rows.size)
        assertEquals(null, table.rows.single().categoryId)
        assertEquals(1_000L, table.rows.single().amountMinor)
    }

    @Test
    fun `export then import keeps the sub-category`() = runTest {
        val filed = satangExact.copy(subCategoryId = "coffee")
        val file = archive(holding = listOf(filed)).export()

        val table = FakeLedgerTable()
        archive(table = table).restore(file)

        assertEquals("coffee", table.rows.single().subCategoryId)
    }

    /** The file is a contract: one written before #110 has no sub-category field at all. */
    @Test
    fun `a backup written before sub-categories still imports`() = runTest {
        val before = """
            {"format": 1, "exportedAtEpochMillis": ${satangExact.occurredAtEpochMillis}, "transactions": [
              {"id": "t1", "occurredAtEpochMillis": ${satangExact.occurredAtEpochMillis}, "amountMinor": 2825,
               "direction": "Expense", "categoryId": "food", "source": "Scan", "reference": "0142K9"}
            ]}
        """.trimIndent()

        val table = FakeLedgerTable()
        archive(table = table).restore(before)

        assertEquals(1, table.rows.size)
        assertEquals(null, table.rows.single().subCategoryId)
    }

    /** A sub-category id this install does not hold would fail the column's foreign key. */
    @Test
    fun `a sub-category this install does not hold is dropped and the row still lands`() = runTest {
        val foreign = satangExact.copy(subCategoryId = "matcha")
        val file = archive(holding = listOf(foreign)).export()

        val table = FakeLedgerTable()
        archive(table = table).restore(file)

        assertEquals(1, table.rows.size)
        assertEquals("food", table.rows.single().categoryId)
        assertEquals(null, table.rows.single().subCategoryId)
    }

    /** #7: format 3 brings back what the reader made, not only the rows filed under it. */
    @Test
    fun `export then import keeps the note and a custom category with its sub-category and shop rule`() = runTest {
        val hobbies = CategoryEntity(id = "hobbies", name = "Hobbies", icon = "toys", sortOrder = 9)
        val boardGames = SubCategoryEntity(id = "board-games", categoryId = "hobbies", name = "Board games")
        // A name the reader typed for a shop the slip printed as noise.
        val rule = RuleEntity(id = "rule-1", counterparty = "msus quus", categoryId = "hobbies", createdAtEpochMillis = 1_754_000_000_000, displayName = "Board game cafe")
        val filed = satangExact.copy(categoryId = "hobbies", subCategoryId = "board-games", memo = "Catan with Aye", ruleId = "rule-1")
        val file = archive(holding = listOf(filed), catalog = FakeCatalog(listOf(hobbies), listOf(boardGames), listOf(rule))).export()

        val fresh = FakeCatalog()
        val table = FakeLedgerTable()
        val report = archive(table = table, catalog = fresh).restore(file)

        assertEquals(listOf(filed), table.rows)
        assertEquals(0, report.lostCategory)
        assertEquals(hobbies, fresh.categories().single { it.id == "hobbies" })
        assertEquals(listOf(boardGames), fresh.subCategories())
        assertEquals(listOf(rule), fresh.rules())
    }

    /** The file is a contract: one written before #215 holds no categories or shop rules. */
    @Test
    fun `a format 2 backup still imports with its category and sub-category`() = runTest {
        val format2 = """
            {"format": 2, "exportedAtEpochMillis": ${satangExact.occurredAtEpochMillis}, "transactions": [
              {"id": "t1", "occurredAtEpochMillis": ${satangExact.occurredAtEpochMillis}, "amountMinor": 2825,
               "direction": "Expense", "categoryId": "food", "subCategoryId": "coffee", "source": "Scan", "reference": "0142K9"}
            ], "shared": {"people": [], "groups": []}}
        """.trimIndent()

        val table = FakeLedgerTable()
        val report = archive(table = table, catalog = FakeCatalog()).restore(format2)

        assertEquals(1, report.added)
        assertEquals("food", table.rows.single().categoryId)
        assertEquals("coffee", table.rows.single().subCategoryId)
    }

    private fun archive(
        holding: List<TransactionEntity> = emptyList(),
        table: FakeLedgerTable = FakeLedgerTable(),
        catalog: FakeCatalog? = null,
        homeBook: FakeHomeBook? = null,
        play: PlayTables? = null,
        settings: AppSettings? = null,
        language: LanguageStore? = null,
        clock: Clock = Clock.System,
    ) = RoomLedgerArchive(
        transactionDao = TransactionsOnDisk(holding) { mapOf("coffee" to "food") + catalog?.parents().orEmpty() },
        categoryDao = SeededCategories(setOf("food", "transport")),
        mergeDao = table,
        catalogDao = catalog,
        homeBook = homeBook,
        playDao = play,
        settings = settings,
        languages = language,
        clock = clock,
    )

    private class At(private val instant: String) : Clock {
        override fun now(): Instant = Instant.parse(instant)
    }

    private class HeldLanguage(var held: Language?) : LanguageStore {
        override fun read(): Language? = held

        override fun write(language: Language) {
            held = language
        }
    }

    private fun row(
        id: String,
        amountMinor: Long,
        reference: String?,
        source: String = "Scan",
    ) = TransactionEntity(
        id = id,
        occurredAtEpochMillis = 1_755_000_000_000,
        amountMinor = amountMinor,
        direction = "Expense",
        categoryId = "food",
        counterparty = "Lawson 108",
        source = source,
        reference = reference,
        editedAt = null,
    )
}

/**
 * The two keys the real table declares: the primary id, and the F3 content index over reference,
 * amount and instant. SQLite counts NULLs as distinct, so a row with no reference collides on its
 * id alone — which is what makes re-importing a hand-typed row idempotent.
 *
 * The real enforcement is the entity's own `@Index(unique = true)`; this models it so the merge's
 * counting can be driven without a database.
 */
private class FakeLedgerTable(vararg initial: TransactionEntity) : LedgerMergeDao() {

    val rows: List<TransactionEntity> get() = stored.toList()

    private val stored = initial.toMutableList()

    override suspend fun insertIfNew(row: TransactionEntity): Long {
        val clashes = stored.any { held ->
            held.id == row.id || (
                row.reference != null &&
                    held.reference == row.reference &&
                    held.amountMinor == row.amountMinor &&
                    held.occurredAtEpochMillis == row.occurredAtEpochMillis
                )
        }
        if (clashes) return -1L
        stored += row
        return stored.size.toLong()
    }
}

/**
 * What the export reads, and the sub-category lookup the import checks against. Nothing else is
 * reached; the archive never observes and never writes through this.
 */
private class TransactionsOnDisk(
    private val rows: List<TransactionEntity>,
    /** Sub-category to its parent, as this install's `sub_category` table holds them right now. */
    private val subCategories: () -> Map<String, String>,
) : TransactionDao {

    override suspend fun all(): List<TransactionEntity> = rows

    override suspend fun count(): Int = rows.size

    override suspend fun setPlanned(id: String, planned: Boolean) = error("an archive never marks a row")

    override suspend fun setDirection(id: String, direction: String) = error("an archive never refiles a row")

    override fun observeBetween(
        fromEpochMillis: Long,
        untilEpochMillis: Long,
    ): Flow<List<TransactionEntity>> = never()

    override fun observeSince(fromEpochMillis: Long): Flow<List<TransactionEntity>> = never()

    override fun observeAll(): Flow<List<TransactionEntity>> = never()

    override fun observeById(id: String): Flow<TransactionEntity?> = never()

    override suspend fun insert(row: TransactionEntity) = never<Unit>()

    override suspend fun insertIfNew(row: TransactionEntity): Long = never()

    override suspend fun hasReference(reference: String): Boolean = never()

    override suspend fun hasPayment(reference: String, amountMinor: Long, occurredAt: Long): Boolean = never()

    override suspend fun deleteById(id: String) = never<Unit>()

    override suspend fun applyEdit(
        id: String,
        amountMinor: Long,
        categoryId: String?,
        subCategoryId: String?,
        memo: String?,
        occurredAtEpochMillis: Long?,
        editedAtEpochMillis: Long,
        home: String,
    ) = never<Unit>()

    override suspend fun subCategoryUnder(subCategoryId: String, categoryId: String): String? =
        subCategoryId.takeIf { subCategories()[it] == categoryId }

    private fun <T> never(): T = throw AssertionError("The archive does not read the ledger this way.")
}

/**
 * The catalog tables with IGNORE on conflict, as the real DAO declares them. A new install already
 * holds the built-in categories, so a restore never meets an empty `category` table.
 */
private class FakeCatalog(
    categories: List<CategoryEntity> = emptyList(),
    subCategories: List<SubCategoryEntity> = emptyList(),
    rules: List<RuleEntity> = emptyList(),
) : CatalogBackupDao() {

    private val categoryRows = (BUILT_IN + categories).toMutableList()
    private val subCategoryRows = subCategories.toMutableList()
    private val ruleRows = rules.toMutableList()

    fun parents(): Map<String, String> = subCategoryRows.associate { it.id to it.categoryId }

    override suspend fun categories() = categoryRows.toList()

    override suspend fun subCategories() = subCategoryRows.toList()

    override suspend fun rules() = ruleRows.toList()

    override suspend fun categoryIds() = categoryRows.map { it.id }

    override suspend fun insertCategories(rows: List<CategoryEntity>) {
        categoryRows += rows.filter { row -> categoryRows.none { it.id == row.id } }
    }

    override suspend fun insertSubCategories(rows: List<SubCategoryEntity>) {
        subCategoryRows += rows.filter { row -> subCategoryRows.none { it.id == row.id } }
    }

    override suspend fun insertRules(rows: List<RuleEntity>) {
        ruleRows += rows.filter { row -> ruleRows.none { it.id == row.id } }
    }

    private companion object {
        val BUILT_IN = listOf(CategoryEntity("food", "Food", "restaurant"), CategoryEntity("transport", "Transport", "commute"))
    }
}

private class SeededCategories(private val known: Set<String>) : CategoryDao {

    override suspend fun ids(): List<String> = known.toList()

    override fun observeAll(): Flow<List<CategoryEntity>> = MutableStateFlow(emptyList())

    override suspend fun upsert(category: CategoryEntity) = editsAreNotThisTest<Unit>()

    override suspend fun delete(id: String) = editsAreNotThisTest<Unit>()

    override suspend fun reassign(from: String, to: String) = editsAreNotThisTest<Unit>()

    override suspend fun setSortOrder(id: String, place: Int) = editsAreNotThisTest<Unit>()

    override suspend fun transactionCount(id: String): Int = editsAreNotThisTest()

    override suspend fun reassignRules(from: String, to: String) = editsAreNotThisTest<Unit>()

    override suspend fun ruleCount(id: String): Int = editsAreNotThisTest()

    override suspend fun reassignJars(from: String, to: String) = editsAreNotThisTest<Unit>()

    override suspend fun reassignChallenges(from: String, to: String) = editsAreNotThisTest<Unit>()

    override suspend fun rememberDeletedBuiltIn(id: String) = editsAreNotThisTest<Unit>()

    override suspend fun upsertSubCategories(rows: List<SubCategoryEntity>) = editsAreNotThisTest<Unit>()

    override suspend fun deleteSubCategories(ids: List<String>) = editsAreNotThisTest<Unit>()

    private fun <T> editsAreNotThisTest(): T =
        throw AssertionError("The archive never edits a category; it only checks the ids exist.")
}
