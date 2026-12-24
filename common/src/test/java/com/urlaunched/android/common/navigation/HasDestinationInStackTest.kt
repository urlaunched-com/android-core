package com.urlaunched.android.common.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HasDestinationInStackTest {
    @Test
    fun `route with and without arguments is found`() {
        assertTrue(navController(route = "home").hasDestinationInStack("home"))
        assertTrue(navController(route = "home/{id}").hasDestinationInStack("home"))
        assertTrue(navController(route = "home?tab={tab}").hasDestinationInStack("home"))
        assertTrue(navController(route = "home/{id}").hasDestinationInStack("home/"))
    }

    @Test
    fun `route of a parent graph is found`() {
        assertTrue(navController(route = "details", parentRoute = "home").hasDestinationInStack("home"))
    }

    @Test
    fun `route that only starts with the same letters is not found`() {
        assertFalse(navController(route = "homepage").hasDestinationInStack("home"))
        assertFalse(navController(route = "home_settings/{id}").hasDestinationInStack("home"))
    }

    @Test
    fun `destination without a route is skipped`() {
        assertFalse(navController(route = null).hasDestinationInStack("home"))
    }

    private fun navController(route: String?, parentRoute: String? = null): NavHostController {
        val graph = mockk<NavGraph> {
            every { this@mockk.route } returns parentRoute
            every { parent } returns null
        }
        val destination = mockk<NavDestination> {
            every { this@mockk.route } returns route
            every { parent } returns graph
        }

        return mockk { every { currentDestination } returns destination }
    }
}