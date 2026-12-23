package com.ptut.expense.data.repository

import com.ptut.expense.data.local.dao.RuleDao
import com.ptut.expense.data.local.entity.RuleEntity
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.rules.RememberedMerchant
import com.ptut.expense.domain.rules.RuleRepository
import com.ptut.expense.domain.rules.ShopNames
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlin.uuid.Uuid

/**
 * [RuleRepository] over Room. Mapping only — the rules about what an edit may touch live in the
 * SQL, which updates one column of one rule row and never reaches a transaction.
 */
class RoomRuleRepository(
    private val ruleDao: RuleDao,
    scope: CoroutineScope,
    private val newId: () -> String = { Uuid.random().toString() },
) : RuleRepository {

    override val rules: StateFlow<List<RememberedMerchant>> = ruleDao.observeRemembered()
        .map { rows ->
            rows.map {
                RememberedMerchant(
                    id = it.id,
                    counterparty = it.counterparty,
                    categoryId = it.categoryId,
                    slipCount = it.slipCount,
                    createdAtEpochMillis = it.createdAtEpochMillis,
                    filedByRule = it.filedByRule,
                    displayName = it.displayName,
                    direction = Direction.valueOf(it.direction),
                )
            }
        }
        // Every screen that titles a row reads the names from here, so they follow each rename.
        .onEach(ShopNames::use)
        // Eagerly, like the ledger's flows: this is a single, so it outlives every screen reading it.
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override suspend fun recategorise(id: String, categoryId: String) =
        ruleDao.recategorise(id, categoryId)

    override suspend fun forget(id: String) = ruleDao.forget(id)

    override suspend fun restore(rule: RememberedMerchant) = ruleDao.insert(
        RuleEntity(
            id = rule.id,
            counterparty = rule.counterparty,
            categoryId = rule.categoryId,
            createdAtEpochMillis = rule.createdAtEpochMillis,
            displayName = rule.displayName,
            direction = rule.direction.name,
        ),
    )

    override suspend fun remember(counterparty: String, categoryId: String, atEpochMillis: Long) =
        ruleDao.insert(RuleEntity(id = newId(), counterparty = counterparty, categoryId = categoryId, createdAtEpochMillis = atEpochMillis))

    override suspend fun rename(id: String, displayName: String?) =
        ruleDao.rename(id, displayName?.trim()?.takeIf { it.isNotEmpty() })
}
