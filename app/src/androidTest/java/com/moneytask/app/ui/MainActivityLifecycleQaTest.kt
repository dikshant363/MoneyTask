package com.moneytask.app.ui

import android.view.WindowManager
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.moneytask.app.MainActivity
import com.moneytask.app.MoneyTaskApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityLifecycleQaTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun mainActivityEnforcesFlagSecureUnlockTouchTargetsAndSurvivesRotationWithoutRelocking() {
        val app = ApplicationProvider.getApplicationContext<MoneyTaskApplication>()
        val container = app.appContainer
        runBlocking {
            container.appLockManager.initialize()
            container.appLockManager.setupPinAndEnable(
                pin = "135790".toCharArray(),
                confirmPin = "135790".toCharArray(),
                enableBiometric = false,
                enableFlagSecure = true,
            )
            container.appLockManager.lockNow()
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodesWithText("Unlock MoneyTask").fetchSemanticsNodes().isNotEmpty()
                }
                var hasFlagSecure = false
                scenario.onActivity { activity ->
                    hasFlagSecure = (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
                }
                assertTrue("MainActivity must enforce FLAG_SECURE when enabled", hasFlagSecure)

                composeRule.onNodeWithContentDescription("PIN digit 1").assertHeightIsAtLeast(48.dp)
                for (digit in "135790") {
                    composeRule.onNodeWithContentDescription("PIN digit $digit").performClick()
                }
                composeRule.onNodeWithContentDescription("Unlock with PIN").performClick()
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodesWithContentDescription("Home dashboard").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onNodeWithContentDescription("Home dashboard").assertHeightIsAtLeast(48.dp)

                // Configuration change recreation must keep the unlocked session open cleanly
                scenario.recreate()
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodesWithContentDescription("Home dashboard").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onNodeWithText("Unlock MoneyTask").assertDoesNotExist()
            } finally {
                runBlocking {
                    container.appLockManager.disableAppLock("135790".toCharArray())
                }
            }
        }
    }
}
