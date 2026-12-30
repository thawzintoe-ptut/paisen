package com.ptut.expense.platform.review

import androidx.compose.runtime.Composable

/** #149: asks the store for its review dialog. The store decides whether it shows; nothing comes back. */
@Composable
expect fun rememberReviewAsk(): () -> Unit
