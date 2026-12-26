package com.ptut.expense.agent

import com.ptut.expense.agent.resources.Res
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.categories.CategoryRepository
import com.ptut.expense.domain.inAppLanguage
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.locale.AppText
import com.ptut.expense.platform.lock.AppLock
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.module.Module
import org.koin.core.scope.Scope
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * #205–#208. Every piece is a `single`: the normaliser reads its model once, and Siri, the icon and
 * the Add sheet share one loop. The model itself needs the platform context, so `dataModule` binds it. The groups are read through `getOrNull` because the iOS UI tests
 * build the app without the shared-costs graph.
 */
val agentModule: Module = module {
    single { NormaliserSource { Res.readBytes(ZAWGYI_MODEL_FILE) } }
    single { AgentReader(ledger = get()) }
    single {
        val scope = this
        AgentEntry(
            normaliser = get(),
            reader = get(),
            categories = { scope.agentCategories() },
            subCategories = { scope.agentSubCategories() },
            groups = { scope.getOrNull<SharedRepository>()?.snapshot?.loadedGroups().orEmpty() },
            hidesTotals = { scope.get<AppLock>().isOn },
        )
    }
    single {
        val scope = this
        AgentLoop(
            normaliser = get(),
            model = get(),
            context = {
                AgentContext(
                    categories = scope.agentCategories(),
                    subCategories = scope.agentSubCategories(),
                    groups = scope.agentGroups(),
                    rowIds = (scope.get<LedgerRepository>().allTransactions.value as? LedgerSnapshot.Rows)
                        ?.transactions?.mapTo(mutableSetOf()) { it.id }.orEmpty(),
                    now = Clock.System.now(),
                )
            },
        )
    }
}

/** The categories as stored, or the seed while the table has not answered, as the screens read them. */
private fun Scope.agentCategories(): List<Category> =
    getOrNull<CategoryRepository>()?.categories?.value.orEmpty().ifEmpty { Category.seed().map { it.inAppLanguage(AppText.copy.categories.seedNames) } }

/** The sub-categories as stored. None while the table has not answered: the seed has none. */
private fun Scope.agentSubCategories(): List<SubCategory> = getOrNull<CategoryRepository>()?.subCategories?.value.orEmpty()

private fun Scope.agentGroups(): List<SharedGroup> = getOrNull<SharedRepository>()?.snapshot?.value?.groups.orEmpty()

/** Siri and Gemini can start the app and ask before the tables have answered. Someone with no groups looks the same, so the wait ends. */
internal suspend fun StateFlow<SharedSnapshot>.loadedGroups(): List<SharedGroup> =
    withTimeoutOrNull(GROUPS_WAIT) { first { it.groups.isNotEmpty() }.groups }.orEmpty()

private val GROUPS_WAIT = 3.seconds
