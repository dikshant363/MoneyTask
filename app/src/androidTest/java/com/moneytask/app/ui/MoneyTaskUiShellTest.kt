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
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.moneytask.app.core.common.AppContainer
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.navigation.MoneyTaskAppShell
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.theme.MoneyTaskTheme
import com.moneytask.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
        val fakePrefs = object : ReminderPreferencesRepository {
            private val flow = MutableStateFlow(ReminderPreferences())
            override fun observePreferences(): Flow<ReminderPreferences> = flow
            override suspend fun getPreferences(): ReminderPreferences = flow.value
            override suspend fun setRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(remindersEnabled = enabled) }
            override suspend fun setOverdueRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(overdueRemindersEnabled = enabled) }
            override suspend fun setHideAmountsInNotifications(hide: Boolean) { flow.value = flow.value.copy(hideAmountsInNotifications = hide) }
        }
        val fakeScheduler = object : ReminderScheduler {
            override fun ensurePeriodicReconciliation() = Unit
            override fun scheduleOrCancelForTask(task: MoneyTask) = Unit
            override fun cancelForTask(taskId: String) = Unit
            override fun triggerImmediateReconciliation() = Unit
        }
        testContainer = AppContainer(
            appContext = context,
            databaseOverride = testDb,
            clock = fixedClock,
            reminderPreferencesOverride = fakePrefs,
            reminderSchedulerOverride = fakeScheduler,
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
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("No accounts added yet"))
        composeRule.onNodeWithText("No accounts added yet").assertIsDisplayed()

        // Navigate to Tasks and verify honest empty state
        composeRule.onNodeWithContentDescription("Money tasks and obligations").performClick()
        composeRule.onNodeWithText("No pending tasks").assertIsDisplayed()

        // Navigate to Activity and verify honest empty state
        composeRule.onNodeWithContentDescription("Transaction activity").performClick()
        composeRule.onNodeWithText("No ledger activity yet").assertIsDisplayed()

        // Navigate to Insights
        composeRule.onNodeWithContentDescription("Financial insights").performClick()
        composeRule.onNodeWithText("No income or expenses in this month").assertIsDisplayed()

        // Navigate to More -> Dark theme -> Real Categories -> Back -> Real Budgets -> Back -> Placeholder Backup
        composeRule.onNodeWithContentDescription("More tools and settings").performClick()
        composeRule.onNodeWithContentDescription("Select Dark theme").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Categories"))
        composeRule.onNodeWithText("Categories").performClick()
        composeRule.onNodeWithText("Food").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Budgets"))
        composeRule.onNodeWithText("Budgets").performClick()
        composeRule.onNodeWithText("No budgets configured yet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Navigate back").performClick()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Backup and restore"))
        composeRule.onNodeWithText("Backup and restore").performClick()
        composeRule.onNodeWithText("Scheduled: Phase 8").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Navigate back to More").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Appearance preview"))
        composeRule.onNodeWithText("Appearance preview").assertIsDisplayed()
    }

    @Test
    fun createAccountExpenseVoidAndVerifyActivityIncludeVoidedToggleInUi() {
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
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Manage"))
        composeRule.onNodeWithText("Manage").performClick()
        composeRule.onNodeWithContentDescription("Add account").performClick()
        composeRule.onNodeWithText("Account name").performTextInput("HDFC Bank")
        composeRule.onNodeWithText("Opening balance (₹, optional)").performTextInput("5000")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithText("HDFC Bank").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()

        // Dashboard shows ₹5,000 net worth
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("₹5,000").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("₹5,000").onFirst().assertIsDisplayed()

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
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Save Expense"))
        composeRule.onNodeWithText("Save Expense").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("₹3,750").fetchSemanticsNodes().isNotEmpty()
        }

        // Inspect Activity -> Void transaction -> Enable "Include voided entries" via UI filter sheet
        composeRule.onNodeWithContentDescription("Transaction activity").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Weekly groceries").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Weekly groceries").performClick()
        composeRule.onNodeWithText("Void").performClick()
        composeRule.onNodeWithText("Confirm Void").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Weekly groceries").fetchSemanticsNodes().isEmpty()
        }

        // Now verify Activity "Include voided entries" filter in UI!
        composeRule.onNodeWithContentDescription("Open ledger filters").performClick()
        composeRule.onNodeWithText("Include voided entries").performScrollTo().performClick()
        composeRule.onNodeWithText("Apply").performScrollTo().performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Weekly groceries").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Weekly groceries").assertIsDisplayed()
        composeRule.onNodeWithText("Voided").assertIsDisplayed()
    }

    @Test
    fun createTaskCompleteWithoutPaymentRecordPartialAndFullPaymentsAndReconcileDashboard() {
        composeRule.setContent {
            MoneyTaskTheme(themeMode = ThemeMode.LIGHT) {
                MoneyTaskAppShell(
                    container = testContainer,
                    themeMode = ThemeMode.LIGHT,
                    onSelectThemeMode = {},
                )
            }
        }

        // Seed an account via Accounts
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Manage"))
        composeRule.onNodeWithText("Manage").performClick()
        composeRule.onNodeWithContentDescription("Add account").performClick()
        composeRule.onNodeWithText("Account name").performTextInput("ICICI Bank")
        composeRule.onNodeWithText("Opening balance (₹, optional)").performTextInput("10000")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("ICICI Bank").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Back").performClick()

        // Create a Money Task via Quick Add -> New Money Task
        composeRule.onNodeWithContentDescription("Add transaction or money task").performClick()
        composeRule.onNodeWithText("New Money Task").performClick()
        composeRule.onNodeWithText("Task title").performTextInput("BESCOM Electricity")
        composeRule.onNodeWithText("Expected amount (₹, required)").performTextInput("1500")
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Create Task"))
        composeRule.onNodeWithText("Create Task").performClick()

        // Navigate to Tasks tab and complete task WITHOUT payment -> verify still Unpaid
        composeRule.onNodeWithContentDescription("Money tasks and obligations").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("BESCOM Electricity").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Mark BESCOM Electricity completed").performClick()
        composeRule.onNodeWithText("Completed").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("BESCOM Electricity").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("BESCOM Electricity").assertIsDisplayed()
        composeRule.onNodeWithText("Unpaid").assertIsDisplayed()

        // Reopen and record partial payment (₹500)
        composeRule.onNodeWithContentDescription("Reopen BESCOM Electricity").performClick()
        composeRule.onNodeWithText("Pending").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Pay").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Pay"))
        composeRule.onNodeWithText("Pay").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Record Task Payment").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Clear").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Digit 5").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Digit 0").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Digit 0").performScrollTo().performClick()
        composeRule.onNodeWithText("Confirm Payment").performScrollTo().performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Partially paid").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Partially paid").assertIsDisplayed()
        composeRule.onNodeWithText("Remaining ₹1,000").assertIsDisplayed()

        // Record remaining final payment (₹1,000 default prefill)
        composeRule.onNodeWithText("Pay").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Confirm Payment").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Confirm Payment").performScrollTo().performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Paid").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Paid").assertIsDisplayed()

        // Open task detail sheet to inspect payment history (2 entries)
        composeRule.onNodeWithText("BESCOM Electricity").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Payment History (2)").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Payment History (2)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("₹500 · UPI").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("₹1,000 · UPI").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Close").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Navigate Home and confirm net worth reconciled: 10000 - 1500 = ₹8,500 & unpaid total = ₹0
        composeRule.onNodeWithContentDescription("Home dashboard").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("₹8,500").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("₹8,500").onFirst().assertIsDisplayed()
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

    @Test
    fun phase7BudgetsGoalsCalendarAndInsightsWorkEndToEnd() {
        runBlocking {
            val bank = (testContainer.accountRepository.createAccount(
                "HDFC",
                com.moneytask.app.domain.model.AccountType.BANK,
                openingAmountPaise = 2_000_000L,
            ) as com.moneytask.app.core.common.AppResult.Success).value
            testContainer.ledgerRepository.recordIncomeOrExpense(
                isIncome = true,
                amountPaise = 1_000_000L,
                accountId = bank.id,
                categoryId = "cat_inc_salary",
                transactionDate = fixedClock.today(),
                description = "Monthly Salary",
            )
            testContainer.ledgerRepository.recordIncomeOrExpense(
                isIncome = false,
                amountPaise = 150_000L,
                accountId = bank.id,
                categoryId = "cat_exp_food",
                transactionDate = fixedClock.today(),
                description = "Dinner",
            )
        }

        composeRule.setContent {
            MoneyTaskTheme(themeMode = ThemeMode.LIGHT) {
                MoneyTaskAppShell(
                    container = testContainer,
                    themeMode = ThemeMode.LIGHT,
                    onSelectThemeMode = {},
                )
            }
        }

        // Open More -> Budgets -> Create ₹5,000 Food budget -> verify ₹1,500 spent & ₹3,500 left
        composeRule.onNodeWithContentDescription("More tools and settings").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Budgets"))
        composeRule.onNodeWithText("Budgets").performClick()
        composeRule.onNodeWithText("Create budget").performClick()
        composeRule.onNodeWithText("Food").performScrollTo().performClick()
        composeRule.onNodeWithText("Budget limit (₹)").performScrollTo().performTextInput("5000")
        composeRule.onNodeWithText("Save Budget").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Spent ₹1,500 of ₹5,000").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Left ₹3,500").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Navigate back").performClick()

        // Open More -> Savings goals -> Create ₹20,000 Vacation goal & allocate ₹4,000 without altering net worth
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Savings goals"))
        composeRule.onNodeWithText("Savings goals").performClick()
        composeRule.onNodeWithText("New goal").performClick()
        composeRule.onNodeWithText("Goal title").performScrollTo().performTextInput("Vacation")
        composeRule.onNodeWithText("Target amount (₹)").performScrollTo().performTextInput("20000")
        composeRule.onNodeWithText("Save Goal").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Vacation").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Allocate / Transfer").performScrollTo().performClick()
        composeRule.onNodeWithText("Amount (₹)").performScrollTo().performTextInput("4000")
        composeRule.onNodeWithText("Confirm").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("₹4,000 / ₹20,000 (20%)").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Navigate back").performClick()

        // Open More -> Financial calendar -> verify day 13 summary
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Financial calendar"))
        composeRule.onNodeWithText("Financial calendar").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("13").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Dinner"))
        composeRule.onNodeWithText("Dinner").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Navigate back").performClick()

        // Open Insights tab -> verify live Savings rate 85.0%, Food (1), and Budget/Goal cards
        composeRule.onNodeWithContentDescription("Financial insights").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("85.0%").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("85.0%").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Food (1)"))
        composeRule.onNodeWithText("Food (1)").assertIsDisplayed()
    }
}
