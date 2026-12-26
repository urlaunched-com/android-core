package com.urlaunched.android.common.navigation

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.google.accompanist.navigation.material.ExperimentalMaterialNavigationApi
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.perf.FirebasePerformance
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import androidx.compose.material.navigation.ModalBottomSheetLayout as AndroidXLayout
import androidx.compose.material.navigation.rememberBottomSheetNavigator as rememberAndroidXNavigator
import com.google.accompanist.navigation.material.ModalBottomSheetLayout as AccompanistLayout
import com.google.accompanist.navigation.material.rememberBottomSheetNavigator as rememberAccompanistNavigator

@RunWith(RobolectricTestRunner::class)
class BottomSheetTest {
    // The screens still use Firebase while the compose rule closes them
    @get:Rule(order = 0)
    val firebaseRule = object : ExternalResource() {
        override fun before() {
            mockkStatic(FirebaseCrashlytics::class, FirebasePerformance::class)
            every { FirebaseCrashlytics.getInstance() } returns mockk(relaxed = true)
            every { FirebasePerformance.getInstance() } returns mockk(relaxed = true)
        }

        override fun after() = unmockkAll()
    }

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController

    @Test
    fun `sheet opens with the navigator of AndroidX`() {
        composeRule.setContent {
            val navigator = rememberAndroidXNavigator()
            navController = rememberNavController(navigator)

            AndroidXLayout(navigator) { Screens() }
        }

        assertSheetOpens()
    }

    @OptIn(ExperimentalMaterialNavigationApi::class)
    @Test
    fun `sheet opens with the navigator of Accompanist`() {
        composeRule.setContent {
            val navigator = rememberAccompanistNavigator()
            navController = rememberNavController(navigator)

            AccompanistLayout(navigator) { Screens() }
        }

        assertSheetOpens()
    }

    @Composable
    private fun Screens() {
        NavHost(navController = navController, startDestination = "start") {
            composable("start") { _: NavBackStackEntry -> BasicText("Start") }
            bottomSheet("sheet/{id}") { entry -> BasicText("Sheet ${entry.arguments?.getString("id")}") }
        }
    }

    private fun assertSheetOpens() {
        composeRule.runOnIdle { navController.navigate("sheet/5") }

        composeRule.onNodeWithText("Sheet 5").assertIsDisplayed()
    }
}