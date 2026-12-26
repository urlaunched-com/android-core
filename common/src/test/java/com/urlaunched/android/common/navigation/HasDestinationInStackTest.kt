package com.urlaunched.android.common.navigation

import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.navigation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class HasDestinationInStackTest {
    private val navController = NavHostController(RuntimeEnvironment.getApplication()).apply {
        navigatorProvider.addNavigator(ComposeNavigator())
        graph = createGraph(startDestination = "home") {
            composable("home") {}
            composable("homepage") {}
            composable("item/{id}") {}
            composable("search?query={query}") {}
            navigation(startDestination = "account", route = "profile") {
                composable("account") {}
                composable("settings") {}
            }
        }
    }

    @Test
    fun `destination below the current one is found until it leaves the stack`() {
        navController.navigate("item/1")
        navController.navigate("search?query=a")

        assertTrue(navController.hasDestinationInStack("home"))
        assertTrue(navController.hasDestinationInStack("item"))
        assertTrue(navController.hasDestinationInStack("item/"))
        assertTrue(navController.hasDestinationInStack("search"))

        navController.popBackStack("home", inclusive = false)
        assertTrue(navController.hasDestinationInStack("home"))
        assertFalse(navController.hasDestinationInStack("item"))
        assertFalse(navController.hasDestinationInStack("search"))
    }

    @Test
    fun `nested graph is in the stack with its destinations`() {
        assertFalse(navController.hasDestinationInStack("profile"))

        navController.navigate("profile")

        assertTrue(navController.hasDestinationInStack("profile"))
        assertTrue(navController.hasDestinationInStack("account"))
        assertFalse(navController.hasDestinationInStack("settings"))
    }

    @Test
    fun `route that only starts with the same letters is not found`() {
        navController.navigate("homepage") { popUpTo("home") { inclusive = true } }

        assertFalse(navController.hasDestinationInStack("home"))
        assertFalse(navController.hasDestinationInStack("unknown"))
    }

    @Test
    fun `controller without a graph has no destinations`() {
        assertFalse(NavHostController(RuntimeEnvironment.getApplication()).hasDestinationInStack("home"))
    }
}