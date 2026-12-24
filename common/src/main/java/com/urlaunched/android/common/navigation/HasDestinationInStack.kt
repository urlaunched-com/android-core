package com.urlaunched.android.common.navigation

import androidx.navigation.NavHostController

/** Tells whether [destination], a route without its arguments, is the current destination or a graph that contains it. */
fun NavHostController.hasDestinationInStack(destination: String): Boolean {
    var current = currentDestination
    while (current != null) {
        if (current.route?.isRouteOf(destination.trimEnd('/', '?')) == true) return true
        current = current.parent
    }
    return false
}

private fun String.isRouteOf(destination: String) =
    this == destination || startsWith("$destination/") || startsWith("$destination?")