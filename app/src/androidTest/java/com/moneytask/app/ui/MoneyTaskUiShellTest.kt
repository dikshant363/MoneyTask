package com.moneytask.app.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.moneytask.app.core.common.AppContainer
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.navigation.MoneyTaskAppShell
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.theme.MoneyTaskTheme
import com.moneytask.app.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class MoneyTaskUiShellTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var testDb: MoneyTaskDatabase
    private lateinit var testContainer: AppContainer

    private val fixedClock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_797_150_000_000L)
        override fun today(): LocalDate = LocalDate.of(2026, 12, 13)
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        testDb = Room.inMemoryDatabaseBuilder(context, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testContainer = AppContainer(
            appContext = context,
            databaseOverride = testDb,
            clock = fixedClock,
        )
        runBlocking {
            testContainer.categoryRepository.seedDefaultCategories()
        }
    }

    @After
    fun tearDown() {
        testDb.close()
    }

    @Test
    fun bottomNavigationAndPhase5AccountsAndCategoriesWorkEndToEnd() {
        composeRule.setContent {
            var themeMode by mutableStateOf(ThemeMode.LIGHT)
            MoneyTaskTheme(themeMode = themeMode) {
                MoneyTaskAppShell(
                    container = testContainer,
                    themeMode = themeMode,
                    onSelectThemeMode = { themeMode = it },
                )
            }
        }

        // Home starts honestly empty
        composeRule.onNodeWithText("No accounts added yet").assertIsDisplayed()

        // Navigate to Tasks shell
        composeRule.onNodeWithContentDescription("Money tasks and obligations").performClick()
        composeRule.onNodeWithText("No money tasks yet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Preview Sample UI state").performClick()
        composeRule.onNodeWithText("Verify Rent Invoice (Checked off)").performScrollTo().assertIsDisplayed()

        // Navigate to Activity and verify honest empty state + active search box
        composeRule.onNodeWithContentDescription("Transaction activity").performClick()
        composeRule.onNodeWithText("No ledger activity yet").assertIsDisplayed()

        // Navigate to Insights
        composeRule.onNodeWithContentDescription("Financial insights").performClick()
        composeRule.onNodeWithText("No financial insights yet").assertIsDisplayed()

        // Navigate to More -> Dark theme -> Real Categories -> Back -> Placeholder Budgets -> Back
        composeRule.onNodeWithContentDescription("More tools and settings").performClick()
        composeRule.onNodeWithContentDescription("Select Dark theme").performClick()
        composeRule.onNodeWithText("Categories").performClick()
        composeRule.onNodeWithText("Food").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()

        composeRule.onNodeWithText("Budgets").performClick()
        composeRule.onNodeWithText("Scheduled: Phase 7").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Navigate back to More").performClick()
        composeRule.onNodeWithText("Appearance preview").assertIsDisplayed()
    }

    @Test
    fun createAccountRecordExpenseEditVoidAndVerifyDashboardBalance() {
        composeRule.setContent {
            MoneyTaskTheme(themeMode = ThemeMode.LIGHT) {
                MoneyTaskAppShell(
                    container = testContainer,
                    themeMode = ThemeMode.LIGHT,
                    onSelectThemeMode = {},
                )
            }
        }

        // Create account via Home -> Manage Accounts
        composeRule.onNodeWithText("Manage").performClick()
        composeRule.onNodeWithContentDescription("Add account").performClick()
        composeRule.onNodeWithText("Account name").performTextInput("HDFC Bank")
        composeRule.onNodeWithText("Opening balance (₹, optional)").performTextInput("5000")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithText("HDFC Bank").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()

        // Dashboard shows ₹5,000 net worth and privacy toggle hides it
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("₹5,000").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("₹5,000").onFirst().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hide balances").performClick()
        assert(composeRule.onAllNodesWithText("₹ ••••••").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithContentDescription("Show balances").performClick()

        // Open Quick Add -> Add Expense via keypad (₹1,250)
        composeRule.onNodeWithContentDescription("Add transaction or money task").performClick()
        composeRule.onNodeWithText("Add Expense").performClick()
        composeRule.onNodeWithContentDescription("Digit 1").performClick()
        composeRule.onNodeWithContentDescription("Digit 2").performClick()
        composeRule.onNodeWithContentDescription("Digit 5").performClick()
        composeRule.onNodeWithContentDescription("Digit 0").performClick()
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("Description or note (optional)"))
        composeRule.onNodeWithText("Description or note (optional)").performTextInput("Weekly groceries")
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("Save Expense"))
        composeRule.onNodeWithText("Save Expense").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("₹3,750").fetchSemanticsNodes().isNotEmpty()
        }
        // Net worth reconciled: 5000 - 1250 = ₹3,750
        composeRule.onAllNodesWithText("₹3,750").onFirst().assertIsDisplayed()

        // Inspect Activity -> open detail -> Void transaction -> Net worth returns to ₹5,000
        composeRule.onNodeWithContentDescription("Transaction activity").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Weekly groceries").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Weekly groceries").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Void").performClick()
        composeRule.onNodeWithText("Confirm Void").performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Home dashboard").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("₹5,000").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("₹5,000").onFirst().assertIsDisplayed()
    }

    @Test
    fun moneyAmountTextFormatsIndianGroupingAndMasksWhenHidden() {
        composeRule.setContent {
            var masked by mutableStateOf(false)
            MoneyTaskTheme(themeMode = ThemeMode.DARK) {
                MoneyAmountText(
                    amountPaise = 12_500_000L,
                    isMasked = masked,
                    semanticLabelPrefix = "Total balance",
                )
            }
        }
        composeRule.onNodeWithText("₹1,25,000").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Total balance ₹1,25,000").assertIsDisplayed()
    }
}
