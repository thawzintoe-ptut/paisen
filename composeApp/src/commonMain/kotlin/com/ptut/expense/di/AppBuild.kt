package com.ptut.expense.di

/**
 * Whether this is a debug build, passed in by the platform entry point.
 *
 * Common code cannot see `BuildConfig` and Kotlin/Native answers a different way, so the fact
 * crosses the seam the same way the database directory does — the entry point knows it, and
 * nothing in `commonMain` has to reach for an API it cannot see.
 *
 * [debug] binds the injectable slip source behind the debug menu. A release build never binds it, so
 * there is no path to a fake slip in a shipped app. It also turns
 * usage counts off ([usageModule]). [version] and [device] go into the
 * Send feedback email; [version] and [platform] also go with each usage count, [device] never does. [storeId] is the app's id in the store it ships from; null
 * where it has no store page yet, so the Rate and Share rows stay hidden.
 */
data class AppBuild(
    val debug: Boolean,
    val version: String = "",
    val device: String = "",
    val storeId: String? = null,
    val platform: String = "",
)

/**
 * #116: the release switches as this launch read them, for a graph that has to hide a way in.
 * [v2] is the Should column, [later] the Nice one and [payMe] the Pay me card; all are on in a debug build.
 */
data class ReleaseSwitches(val v2: Boolean, val later: Boolean, val payMe: Boolean)
