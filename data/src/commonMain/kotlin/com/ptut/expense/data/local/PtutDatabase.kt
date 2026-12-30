package com.ptut.expense.data.local

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import com.ptut.expense.data.local.dao.CatalogBackupDao
import com.ptut.expense.data.local.dao.CategoryDao
import com.ptut.expense.data.local.dao.ImportRunDao
import com.ptut.expense.data.local.dao.ImportedSlipDao
import com.ptut.expense.data.local.dao.LedgerMergeDao
import com.ptut.expense.data.local.dao.LedgerMetaDao
import com.ptut.expense.data.local.dao.PlayDao
import com.ptut.expense.data.local.dao.QueuedSlipDao
import com.ptut.expense.data.local.dao.RuleDao
import com.ptut.expense.data.local.dao.SharedDao
import com.ptut.expense.data.local.dao.SlipConfirmationDao
import com.ptut.expense.data.local.dao.SlipPaymentDao
import com.ptut.expense.data.local.dao.SubCategoryDao
import com.ptut.expense.data.local.dao.TransactionDao
import com.ptut.expense.data.local.dao.WatchedFolderDao
import com.ptut.expense.data.local.entity.CategoryEntity
import com.ptut.expense.data.local.entity.CurrencyRateEntity
import com.ptut.expense.data.local.entity.DeletedBuiltInEntity
import com.ptut.expense.data.local.entity.ExpenseLinkEntity
import com.ptut.expense.data.local.entity.ExpenseShareEntity
import com.ptut.expense.data.local.entity.ExpenseVersionEntity
import com.ptut.expense.data.local.entity.GroupMemberEntity
import com.ptut.expense.data.local.entity.HiddenPersonEntity
import com.ptut.expense.data.local.entity.ImportRunEntity
import com.ptut.expense.data.local.entity.ImportedSlipEntity
import com.ptut.expense.data.local.entity.LedgerMetaEntity
import com.ptut.expense.data.local.entity.PaymentReactionEntity
import com.ptut.expense.data.local.entity.PaymentRemovalEntity
import com.ptut.expense.data.local.entity.PersonEntity
import com.ptut.expense.data.local.entity.PersonMatchEntity
import com.ptut.expense.data.local.entity.PlayDayEntity
import com.ptut.expense.data.local.entity.PlayGoalDayEntity
import com.ptut.expense.data.local.entity.PlayGoalDepositEntity
import com.ptut.expense.data.local.entity.PlayGoalEntity
import com.ptut.expense.data.local.entity.PlayMonthEntity
import com.ptut.expense.data.local.entity.PlayStampEntity
import com.ptut.expense.data.local.entity.PlayWeekEntity
import com.ptut.expense.data.local.entity.QueuedSlipEntity
import com.ptut.expense.data.local.entity.RefusedChangeEntity
import com.ptut.expense.data.local.entity.RepeatRuleEntity
import com.ptut.expense.data.local.entity.RuleEntity
import com.ptut.expense.data.local.entity.SeenAccountEntity
import com.ptut.expense.data.local.entity.SharedGroupEntity
import com.ptut.expense.data.local.entity.SharedPaymentEntity
import com.ptut.expense.data.local.entity.SlipPaymentEntity
import com.ptut.expense.data.local.entity.SubCategoryEntity
import com.ptut.expense.data.local.entity.SyncOutboxEntity
import com.ptut.expense.data.local.entity.TransactionEntity
import com.ptut.expense.data.local.entity.WatchedFolderEntity

/**
 * SQLite is the single source of truth and the UI observes it. The importer is the only writer;
 * screens are readers, which is why no DAO exposes a refresh.
 *
 * `exportSchema` stays on: the committed JSON under `composeApp/schemas/` is the artefact that
 * proves no money column is REAL.
 */
@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        RuleEntity::class,
        QueuedSlipEntity::class,
        ImportedSlipEntity::class,
        ImportRunEntity::class,
        WatchedFolderEntity::class,
        SubCategoryEntity::class,
        SharedGroupEntity::class,
        GroupMemberEntity::class,
        PersonEntity::class,
        ExpenseVersionEntity::class,
        ExpenseShareEntity::class,
        SharedPaymentEntity::class,
        ExpenseLinkEntity::class,
        CurrencyRateEntity::class,
        SyncOutboxEntity::class,
        RepeatRuleEntity::class,
        DeletedBuiltInEntity::class,
        PaymentRemovalEntity::class,
        LedgerMetaEntity::class,
        PlayDayEntity::class,
        PlayWeekEntity::class,
        PlayMonthEntity::class,
        PlayStampEntity::class,
        PlayGoalEntity::class,
        PlayGoalDayEntity::class,
        PaymentReactionEntity::class,
        PlayGoalDepositEntity::class,
        SeenAccountEntity::class,
        RefusedChangeEntity::class,
        PersonMatchEntity::class,
        HiddenPersonEntity::class,
        SlipPaymentEntity::class,
    ],
    version = PTUT_SCHEMA_VERSION,
    // Schema 2 adds the nullable transactions.editedAt, and schema 4 the nullable memo and
    // slipAmountMinor beside it. Schema 5 adds the watched_folder table whole. A nullable column
    // with no default, and a new table, are the shapes Room migrates on its own. Schema 6 is
    // both at once: the sub_category table, and the nullable transactions.subCategoryId.
    // Schema 7 adds category.direction, which carries a default and so migrates the same way —
    // with one row the default gets wrong, which the spec repairs. Schema 8 adds category.color
    // and category.sortOrder, both with defaults that are right for every row already there: the
    // theme primary is what they all wore, and 0 leaves them sorting by name as before. Schema 9
    // adds the nullable transactions.filedAt, the editedAt shape again. Schema 12 adds v2's shared
    // cost tables whole (#133), the watched_folder shape eight times over. Schema 13 adds sync
    // state to groups and members, all nullable or defaulted, and the sync_outbox table (#189).
    // Schema 16 adds the deleted_built_in table whole (#219), and schema 17 the payment_removal table (#218).
    // Schema 25 adds the nullable play_day.pickedFirst, and renames a first-build reaction column (see the spec).
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7, spec = IncomeKeepsItsDirection::class),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 13, to = 14),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16),
        AutoMigration(from = 16, to = 17),
        AutoMigration(from = 17, to = 18),
        AutoMigration(from = 18, to = 19),
        AutoMigration(from = 19, to = 20),
        AutoMigration(from = 20, to = 21),
        // #41 adds ledger_meta whole; #44 keys currency_rate by (currency, home), and every rate
        // already saved was baht per unit, which the column's default says.
        AutoMigration(from = 21, to = 22),
        // import_run.failureKind is nullable, so rows journalled before it keep their text alone.
        AutoMigration(from = 22, to = 23),
        // #82 adds the five play tables and payment_reaction whole, the nullable shared_group.endedOn,
        // and group_member.playOff with a default that is right for every member already there.
        AutoMigration(from = 23, to = 24),
        AutoMigration(from = 24, to = 25, spec = ReactionKeepsItsTime::class),
        // #104 adds play_goal_day whole.
        AutoMigration(from = 25, to = 26),
        // J02 and J04 add play_goal_deposit and seen_account whole, and the nullable play_goal.savingsAccount.
        AutoMigration(from = 26, to = 27),
        // #194 adds refused_change whole.
        AutoMigration(from = 27, to = 28),
        // The nullable shared_group.reactionsSyncedAtEpochMillis, so a cold start no longer lists every reaction again.
        AutoMigration(from = 28, to = 29),
        // The nullable refused_change.groupName, so a refusal still names its group once the group is gone.
        AutoMigration(from = 29, to = 30),
        // The nullable refused_change.accountUid, so one account's lost changes never show to another.
        AutoMigration(from = 30, to = 31),
        // The nullable play_goal.categoryId: the saving category that fills a jar.
        AutoMigration(from = 31, to = 32),
        // import_run.thaiSlips, default 0: K PLUS slips saved in Thai (#143).
        AutoMigration(from = 32, to = 33),
        // person_match and hidden_person whole: two names joined, or a person hidden, on this phone.
        AutoMigration(from = 33, to = 34),
        // slip_payment whole: which slip on this phone made which group payment.
        AutoMigration(from = 34, to = 35),
    ],
    exportSchema = true,
)
@ConstructedBy(PtutDatabaseConstructor::class)
abstract class PtutDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao

    abstract fun watchedFolderDao(): WatchedFolderDao

    abstract fun categoryDao(): CategoryDao

    abstract fun subCategoryDao(): SubCategoryDao

    abstract fun ruleDao(): RuleDao

    abstract fun queuedSlipDao(): QueuedSlipDao

    abstract fun importedSlipDao(): ImportedSlipDao

    abstract fun importRunDao(): ImportRunDao

    abstract fun slipConfirmationDao(): SlipConfirmationDao

    abstract fun ledgerMergeDao(): LedgerMergeDao

    abstract fun sharedDao(): SharedDao

    abstract fun slipPaymentDao(): SlipPaymentDao

    abstract fun catalogBackupDao(): CatalogBackupDao

    abstract fun ledgerMetaDao(): LedgerMetaDao

    abstract fun playDao(): PlayDao
}

/** KSP writes the actual for each target; there is nothing to implement by hand. */
@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object PtutDatabaseConstructor : RoomDatabaseConstructor<PtutDatabase> {
    override fun initialize(): PtutDatabase
}

/** Read by `verifySchemaFrozen` and written into each crash report. Bump it with a new N.json, never edit an old one. */
const val PTUT_SCHEMA_VERSION = 35
