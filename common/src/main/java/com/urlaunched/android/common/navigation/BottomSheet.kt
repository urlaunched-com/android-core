package com.urlaunched.android.common.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.compose.material.navigation.bottomSheet as defaultBottomSheet

/**
 * The `NavController` needs the navigator of `androidx.compose.material.navigation.rememberBottomSheetNavigator`, the one
 * of Accompanist does not fit.
 */
fun NavGraphBuilder.bottomSheet(
    route: String,
    arguments: List<NamedNavArgument>? = null,
    content: @Composable (backStackEntry: NavBackStackEntry) -> Unit
) {
    defaultBottomSheet(
        route = route,
        arguments = arguments.orEmpty()
    ) { backStackEntry ->
        LogScreenEvents(route = route)

        content(
            backStackEntry
        )
    }
}