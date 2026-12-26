package com.urlaunched.android.common.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController

/** Tells whether [destination], the route of a screen or of a graph without its arguments, is in the back stack. */
fun NavHostController.hasDestinationInStack(destination: String): Boolean {
    if (currentBackStackEntry == null) return false

    return graph.withDescendants()
        .mapNotNull { it.route }
        .filter { it.isRouteOf(destination.trimEnd('/', '?')) }
        .any(::isInBackStack)
}

private fun NavDestination.withDescendants(): Sequence<NavDestination> = sequence {
    yield(this@withDescendants)
    if (this@withDescendants is NavGraph) forEach { yieldAll(it.withDescendants()) }
}

private fun NavHostController.isInBackStack(route: String): Boolean = try {
    getBackStackEntry(route)
    true
} catch (_: IllegalArgumentException) {
    false
}

private fun String.isRouteOf(destination: String) =
    this == destination || startsWith("$destination/") || startsWith("$destination?")