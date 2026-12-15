package hr.kotwave.windowchrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TitleBarInteractiveTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun titleBarInteractiveRegistersOnMountAndRemovesRectOnDetach() {
        val hitTestState = TitleBarHitTestState()
        var showControl by mutableStateOf(true)

        composeRule.setContent {
            CompositionLocalProvider(LocalTitleBarHitTest provides hitTestState) {
                // Reusing the same Modifier instance verifies Modifier.Node detaches cleanly without ghost rects.
                val interactiveModifier = Modifier.titleBarInteractive()
                if (showControl) {
                    Box(interactiveModifier.size(46.dp, 36.dp))
                }
            }
        }
        composeRule.waitForIdle()

        val rects = hitTestState.interactiveRectsSnapshot()
        assertEquals(1, rects.size)
        val rect = rects.single()
        assertTrue(rect.right > rect.left && rect.bottom > rect.top)

        showControl = false
        composeRule.waitForIdle()

        assertTrue(
            hitTestState.interactiveRectsSnapshot().isEmpty(),
            "Expected detached titleBarInteractive control to remove its hit-test rect",
        )
    }
}
