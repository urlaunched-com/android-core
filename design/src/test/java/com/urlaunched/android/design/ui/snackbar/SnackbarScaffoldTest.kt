package com.urlaunched.android.design.ui.snackbar

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SnackbarScaffoldTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var snackbarHostState: SnackbarHostState
    private lateinit var scope: CoroutineScope

    @Test
    fun `message is shown in the default snackbar`() {
        composeRule.setContent {
            scope = rememberCoroutineScope()
            SnackbarScaffold { _, hostState -> snackbarHostState = hostState }
        }

        showSnackbar("Saved")

        composeRule.onNodeWithText("Saved").assertIsDisplayed()
    }

    @Test
    fun `snackbar of the app replaces the default one`() {
        setScaffoldWithOwnSnackbar()

        showSnackbar("Saved")

        composeRule.onNodeWithText("App: Saved").assertIsDisplayed()
        composeRule.onNodeWithText("Saved").assertDoesNotExist()
    }

    @Test
    fun `swipe down dismisses the snackbar and the next one starts in its place`() {
        setScaffoldWithOwnSnackbar(dismissOnSwipeDown = true)
        showSnackbar("First")
        val top = snackbarTop("First")

        swipeDown("First", distance = 40f)

        assertNull(snackbarHostState.currentSnackbarData)
        showSnackbar("Second")
        assertEquals(top, snackbarTop("Second"))
    }

    @Test
    fun `short swipe leaves the snackbar in its place`() {
        setScaffoldWithOwnSnackbar(dismissOnSwipeDown = true)
        showSnackbar("First")
        val top = snackbarTop("First")

        swipeDown("First", distance = 10f)

        assertNotNull(snackbarHostState.currentSnackbarData)
        assertEquals(top, snackbarTop("First"))
    }

    @Test
    fun `swipe does nothing unless it is switched on`() {
        setScaffoldWithOwnSnackbar()
        showSnackbar("First")

        swipeDown("First", distance = 40f)

        assertNotNull(snackbarHostState.currentSnackbarData)
    }

    @Test
    fun `content gets the insets as its padding`() {
        var padding = PaddingValues()
        composeRule.setContent {
            SnackbarScaffold(contentWindowInsets = WindowInsets(top = 20.dp, bottom = 10.dp)) { paddingValues, _ ->
                padding = paddingValues
            }
        }

        composeRule.waitForIdle()

        assertEquals(20.dp, padding.calculateTopPadding())
        assertEquals(10.dp, padding.calculateBottomPadding())
    }

    private fun setScaffoldWithOwnSnackbar(dismissOnSwipeDown: Boolean = false) {
        composeRule.setContent {
            scope = rememberCoroutineScope()
            SnackbarScaffold(
                dismissOnSwipeDown = dismissOnSwipeDown,
                snackbar = { data ->
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp),
                        text = "App: ${data.visuals.message}"
                    )
                }
            ) { _, hostState ->
                snackbarHostState = hostState
            }
        }
    }

    private fun showSnackbar(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Indefinite) }
        composeRule.waitForIdle()
    }

    private fun snackbarTop(message: String) =
        composeRule.onNodeWithText("App: $message").fetchSemanticsNode().positionInRoot.y

    // The touch slop, which the drag does not count, is added to the distance
    private fun swipeDown(message: String, distance: Float) {
        composeRule.onNodeWithText("App: $message").performTouchInput {
            swipeDown(startY = 0f, endY = distance + viewConfiguration.touchSlop)
        }
        composeRule.waitForIdle()
    }
}