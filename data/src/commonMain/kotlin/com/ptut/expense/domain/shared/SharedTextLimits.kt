package com.ptut.expense.domain.shared

/** The longest texts the Firestore rules take; a longer one would be refused for good and taken back. */
object SharedTextLimits {
    const val GROUP_NAME = 100
    const val MEMBER_NAME = 60
    const val DESCRIPTION = 500
    const val NOTE = 2000

    /** The most people one expense is split between; firestore.rules holds the same number. */
    const val SHARES = 50
}
