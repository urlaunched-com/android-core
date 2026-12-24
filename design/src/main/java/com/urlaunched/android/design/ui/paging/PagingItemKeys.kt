package com.urlaunched.android.design.ui.paging

/**
 * Keys of the items that the paging containers add themselves. The prefix keeps them apart from the keys of an app:
 * two equal keys in one list crash it.
 */
internal object PagingItemKeys {
    private const val PREFIX = "com.urlaunched.android.design.paging"

    const val NO_ITEMS = "$PREFIX.noItems"
    const val ERROR = "$PREFIX.error"
    const val PREPEND = "$PREFIX.prepend"
    const val APPEND = "$PREFIX.append"

    fun placeholder(index: Int) = "$PREFIX.placeholder.$index"
}