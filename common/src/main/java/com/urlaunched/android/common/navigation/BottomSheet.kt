package com.urlaunched.android.common.navigation

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.Navigator
import com.google.accompanist.navigation.material.ExperimentalMaterialNavigationApi
import androidx.compose.material.navigation.bottomSheet as androidXBottomSheet
import com.google.accompanist.navigation.material.bottomSheet as accompanistBottomSheet

/**
 * The `NavController` needs the navigator of `androidx.compose.material.navigation.rememberBottomSheetNavigator` or the
 * one of Accompanist.
 */
@OptIn(ExperimentalMaterialNavigationApi::class)
fun NavGraphBuilder.bottomSheet(
    route: String,
    arguments: List<NamedNavArgument>? = null,
    content: @Composable (backStackEntry: NavBackStackEntry) -> Unit
) {
    val sheet: @Composable ColumnScope.(NavBackStackEntry) -> Unit = { backStackEntry ->
        LogScreenEvents(route = route)

        content(
            backStackEntry
        )
    }

    if (hasAccompanistNavigator()) {
        accompanistBottomSheet(route = route, arguments = arguments.orEmpty(), content = sheet)
    } else {
        androidXBottomSheet(route = route, arguments = arguments.orEmpty(), content = sheet)
    }
}

// The provider has no other way to ask, it throws for an unknown name
private fun NavGraphBuilder.hasAccompanistNavigator(): Boolean =
    runCatching { provider.getNavigator<Navigator<*>>(ACCOMPANIST_NAVIGATOR) }.isSuccess

private const val ACCOMPANIST_NAVIGATOR = "BottomSheetNavigator"