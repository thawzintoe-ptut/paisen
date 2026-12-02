package com.ptut.expense.sync

/** The HTTP statuses sync reads, and which of them a later try can pass. */
internal object FirestoreStatus {
    /** [FirestoreException.status] for a call that got no answer, or one that was not Firestore's. */
    const val NO_ANSWER = 0
    const val BAD_REQUEST = 400
    const val UNAUTHORIZED = 401
    const val FORBIDDEN = 403
    const val NOT_FOUND = 404
    const val TIMEOUT = 408
    const val CONFLICT = 409
    const val TOO_MANY_REQUESTS = 429

    /** CANCELLED: the call was dropped on the way, so the same write can pass on the next try. */
    const val CANCELLED = 499

    /**
     * An expired session, a timeout, a rate limit, an aborted or a cancelled call can pass later; no other 4xx will.
     * A create answers 409 for a document already there before it throws, so a 409 seen here is ABORTED.
     */
    private val RETRYABLE = setOf(UNAUTHORIZED, TIMEOUT, CONFLICT, TOO_MANY_REQUESTS, CANCELLED)

    fun isPermanent(status: Int): Boolean = status in CLIENT_ERRORS && status !in RETRYABLE

    private val CLIENT_ERRORS = 400..499
}
