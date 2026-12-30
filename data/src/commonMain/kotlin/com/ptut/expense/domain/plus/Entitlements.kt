package com.ptut.expense.domain.plus

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** #5: how a store answered a buy or a restore. */
enum class PurchaseResult { Bought, Cancelled, Pending, Failed, NotAvailable }

/**
 * #5 (ADR 0001): what this install has bought. The one seam between the screens and a store library,
 * so kmp-iap or RevenueCat can sit behind it and a swap touches one module.
 */
interface Entitlements {
    /** Plus is on. Read from the store's receipt on the phone, so it holds with no network. */
    val plus: StateFlow<Boolean>

    suspend fun buyPlus(): PurchaseResult

    suspend fun restore(): PurchaseResult

    /** Until a store library ships: nothing is bought and nothing can be. */
    object None : Entitlements {
        override val plus: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

        override suspend fun buyPlus(): PurchaseResult = PurchaseResult.NotAvailable

        override suspend fun restore(): PurchaseResult = PurchaseResult.NotAvailable
    }
}
