package com.ptut.expense.review

import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.ui.DisplayAmount
import com.ptut.expense.ui.play.PlayStripUiModel

/**
 * One queue card, ready to draw. It carries no [com.ptut.expense.domain.QueuedSlip]: the screen's
 * job is to render, and a domain object passed straight through means the next change to the
 * ledger's shape reaches into a composable.
 */
data class QueuedSlipUi(
    val id: String,
    val merchant: String,
    val meta: String,
    val amount: DisplayAmount,
    val reason: ReviewReason,
    /** #33: a kyat slip's own figure, "K29,500", drawn in place of baht it does not have yet. */
    val foreignAmount: String? = null,
    /** Money a friend may have paid me, so its reason line asks the other way round. */
    val moneyIn: Boolean = false,
)

/**
 * [retentionNote] is a whole sentence rather than a day count, so the promise the screen makes
 * about someone's evidence is written where a test can read it.
 */
data class ReviewUiState(
    val slips: List<QueuedSlipUi>,
    val retentionNote: String,
    /**
     * FR-20: an empty queue must prove the importer is alive rather than just look bare, so the
     * empty state names how many slips it filed without asking.
     */
    val filedAutomatically: Int,
    /** V2 C05: the run card under an empty tray, or null with the run switched off. */
    val run: PlayStripUiModel? = null,
    /** Slips whose shop already has a category, filed together by one button. */
    val knownCount: Int = 0,
)
