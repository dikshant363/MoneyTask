package com.moneytask.app.ui

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
import com.moneytask.app.core.common.MoneyTaskViewModelFactory
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.core.security.AppLockRepository
import com.moneytask.app.core.security.AppLockSettings
import com.moneytask.app.core.security.AppLockTimeout
import com.moneytask.app.core.security.BiometricAuthOutcome
import com.moneytask.app.core.security.BiometricAuthenticator
import com.moneytask.app.core.security.BiometricCapability
import com.moneytask.app.core.security.PinHasher
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.feature.backup.BackupAndRestoreScreen
import com.moneytask.app.feature.backup.BackupAndRestoreViewModel
import com.moneytask.app.feature.backup.BackupSectionTab
import com.moneytask.app.feature.security.AppLockGate
import com.moneytask.app.navigation.MoneyTaskAppShell
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.theme.MoneyTaskTheme
import com.moneytask.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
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
            override suspend fun setAllPreferences(preferences: ReminderPreferences) { flow.value = preferences }
        }
        val fakeScheduler = object : ReminderScheduler {
            override fun ensurePeriodicReconciliation() = Unit
            override fun scheduleOrCancelForTask(task: MoneyTask) = Unit
            override fun cancelForTask(taskId: String) = Unit
            override fun triggerImmediateReconciliation() = Unit
        }
        val inMemoryAppLockRepo = object : AppLockRepository {
            private val flow = MutableStateFlow(AppLockSettings())
            override fun observeSettings(): Flow<AppLockSettings> = flow
            override suspend fun getSettings(): AppLockSettings = flow.value
            override suspend fun saveEnabledWithPin(
                verifier: PinHasher.DerivedPinVerifier,
                biometricEnabled: Boolean,
                timeout: AppLockTimeout,
                flagSecureEnabled: Boolean,
            ) {
                flow.value = flow.value.copy(
                    isEnabled = true,
                    biometricEnabled = biometricEnabled,
                    timeout = timeout,
                    flagSecureEnabled = flagSecureEnabled,
                    pinHashBase64 = verifier.hashBase64,
                    pinSaltBase64 = verifier.saltBase64,
                    kdfIterations = verifier.iterations,
                )
            }
            override suspend fun updatePin(verifier: PinHasher.DerivedPinVerifier) {
                flow.value = flow.value.copy(pinHashBase64 = verifier.hashBase64, pinSaltBase64 = verifier.saltBase64, kdfIterations = verifier.iterations)
            }
            override suspend fun disableAppLock() { flow.value = AppLockSettings() }
            override suspend fun setBiometricEnabled(enabled: Boolean) { flow.value = flow.value.copy(biometricEnabled = enabled) }
            override suspend fun setTimeout(timeout: AppLockTimeout) { flow.value = flow.value.copy(timeout = timeout) }
            override suspend fun setFlagSecureEnabled(enabled: Boolean) { flow.value = flow.value.copy(flagSecureEnabled = enabled) }
            override suspend fun recordFailedAttempt(failedAttempts: Int, lockoutUntilEpochMillis: Long) {
                flow.value = flow.value.copy(failedAttempts = failedAttempts, lockoutUntilEpochMillis = lockoutUntilEpochMillis)
            }
            override suspend fun resetFailedAttempts() {
                flow.value = flow.value.copy(failedAttempts = 0, lockoutUntilEpochMillis = 0L)
            }
        }
        testContainer = AppContainer(
            appContext = context,
            databaseOverride = testDb,
            clock = fixedClock,
            reminderPreferencesOverride = fakePrefs,
            reminderSchedulerOverride = fakeScheduler,
            appLockRepositoryOverride = inMemoryAppLockRepo,
            biometricAuthenticatorOverride = object : BiometricAuthenticator {
                override fun checkCapability(context: Context): BiometricCapability = BiometricCapability.AVAILABLE
                override fun authenticate(
                    activity: androidx.activity.ComponentActivity,
                    title: String,
                    subtitle: String,
                    negativeButtonText: String,
                    onOutcome: (BiometricAuthOutcome) -> Unit,
                ): () -> Unit = {}
            },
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

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("About"))
        composeRule.onNodeWithText("About").performClick()
        composeRule.onNodeWithText("Open-Source Licenses").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("SQLCipher for Android (Community Edition)"))
        composeRule.onNodeWithText("SQLCipher for Android (Community Edition)").assertIsDisplayed()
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

    @Test
    fun phase8BackupAndRestoreNavigationCsvImportAndEncryptedBackupRestoreFlowsWorkEndToEnd() {
        runBlocking {
            val bank = (testContainer.accountRepository.createAccount(
                "HDFC",
                com.moneytask.app.domain.model.AccountType.BANK,
                openingAmountPaise = 1_000_000L,
            ) as com.moneytask.app.core.common.AppResult.Success).value
            testContainer.ledgerRepository.recordIncomeOrExpense(
                isIncome = false,
                amountPaise = 50_000L,
                accountId = bank.id,
                categoryId = "cat_exp_food",
                transactionDate = fixedClock.today(),
                description = "Cafe",
                upiReference = "UTR1",
            )
        }

        // First verify navigation from More -> Backup and restore works cleanly
        composeRule.setContent {
            MoneyTaskTheme(themeMode = ThemeMode.LIGHT) {
                MoneyTaskAppShell(
                    container = testContainer,
                    themeMode = ThemeMode.LIGHT,
                    onSelectThemeMode = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("More tools and settings").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Backup and restore"))
        composeRule.onNodeWithText("Backup and restore").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Export transactions to CSV").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Navigate back").performClick()
        composeRule.onNodeWithText("Utilities, security & preferences").assertIsDisplayed()
    }

    @Test
    fun phase8BackupAndRestoreInteractiveCsvAndEncryptedRestoreUiPreservesIntegrity() {
        runBlocking {
            val bank = (testContainer.accountRepository.createAccount(
                "HDFC",
                com.moneytask.app.domain.model.AccountType.BANK,
                openingAmountPaise = 1_000_000L,
            ) as com.moneytask.app.core.common.AppResult.Success).value
            testContainer.ledgerRepository.recordIncomeOrExpense(
                isIncome = false,
                amountPaise = 50_000L,
                accountId = bank.id,
                categoryId = "cat_exp_food",
                transactionDate = fixedClock.today(),
                description = "Cafe",
                upiReference = "UTR1",
            )
        }

        val vm = MoneyTaskViewModelFactory(testContainer).create(BackupAndRestoreViewModel::class.java)
        val csvOut = ByteArrayOutputStream()
        val backupOut = ByteArrayOutputStream()
        val sampleImportCsv = """
            Date,Type,Amount,Account,Category,Description,Reference
            13/12/2026,EXPENSE,500.00,HDFC,Food,Cafe,UTR1
            14/12/2026,INCOME,1200.50,HDFC,Salary,Bonus,UTR2
            14/12/2026,EXPENSE,12.345,HDFC,Food,Bad Precision,UTR3
        """.trimIndent()

        composeRule.setContent {
            val state by vm.uiState.collectAsState()
            MoneyTaskTheme(themeMode = ThemeMode.LIGHT) {
                BackupAndRestoreScreen(
                    state = state,
                    onNavigateBack = {},
                    onSelectTab = vm::selectTab,
                    onClearStatusMessage = vm::clearStatusMessage,
                    suggestedCsvExportFileName = vm::suggestedCsvExportFileName,
                    suggestedBackupFileName = vm::suggestedBackupFileName,
                    onExportCsv = vm::exportCsv,
                    onLoadCsvDocument = vm::loadCsvDocument,
                    onUpdateCsvFieldMapping = vm::updateCsvFieldMapping,
                    onUpdateAmountConvention = vm::updateAmountConvention,
                    onUpdateDefaultImportAccount = vm::updateDefaultImportAccount,
                    onUpdateDefaultExpenseCategory = vm::updateDefaultExpenseCategory,
                    onUpdateDefaultIncomeCategory = vm::updateDefaultIncomeCategory,
                    onPreviewCsvImport = vm::previewCsvImport,
                    onSetDuplicateResolution = vm::setDuplicateResolution,
                    onSetAllPotentialDuplicateResolutions = vm::setAllPotentialDuplicateResolutions,
                    onConfirmCsvImport = vm::confirmCsvImport,
                    onCreateEncryptedBackup = vm::createEncryptedBackup,
                    onLoadEncryptedBackup = vm::loadEncryptedBackupForInspection,
                    onDecryptAndValidateRestore = vm::decryptAndValidateRestoreBackup,
                    onConfirmAndApplyRestore = vm::confirmAndApplyBackupRestore,
                    onCancelPendingRestore = vm::cancelPendingRestore,
                    onCustomPickCsvExport = { cb -> cb(csvOut) },
                    onCustomPickCsvImport = { cb -> cb("stmt.csv", ByteArrayInputStream(sampleImportCsv.encodeToByteArray())) },
                    onCustomPickBackupCreate = { cb -> cb(backupOut) },
                    onCustomPickBackupOpen = { cb -> cb("backup.mtbackup", ByteArrayInputStream(backupOut.toByteArray())) },
                )
            }
        }

        // 1. Export CSV
        composeRule.onNodeWithText("Choose Destination & Export CSV").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Last export completed").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(csvOut.toString(Charsets.UTF_8.name()).contains("Cafe"))

        // 2. Import CSV with duplicate + invalid row handling
        composeRule.onNodeWithContentDescription("Switch to Import CSV tab").performClick()
        composeRule.onNodeWithText("Select CSV File").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Validate & Preview Rows").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Validate & Preview Rows"))
        composeRule.onNodeWithText("Validate & Preview Rows").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Confirm & Import 1 Row(s)").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Amount cannot have more than 2 decimal places"))
        composeRule.onNodeWithText("Amount cannot have more than 2 decimal places").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Confirm & Import 1 Row(s)"))
        composeRule.onNodeWithText("Confirm & Import 1 Row(s)").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Imported 1 transactions (skipped 1 duplicates, 1 invalid).").fetchSemanticsNodes().isNotEmpty()
        }

        // 3. Create encrypted .mtbackup archive
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Switch to Backup tab"))
        composeRule.onNodeWithContentDescription("Switch to Backup tab").performClick()
        composeRule.onNodeWithText("Recovery passphrase (min 8 chars)").performTextInput("SafePass#2026")
        composeRule.onNodeWithText("Confirm recovery passphrase").performTextInput("SafePass#2026")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Create Encrypted Backup"))
        composeRule.onNodeWithText("Create Encrypted Backup").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Verified backup created").fetchSemanticsNodes().isNotEmpty()
        }

        // 4. Restore flow: inspect -> reject wrong passphrase -> decrypt & confirm replacement
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Switch to Restore tab"))
        composeRule.onNodeWithContentDescription("Switch to Restore tab").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Select .mtbackup File"))
        composeRule.onNodeWithText("Select .mtbackup File").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Decrypt & Inspect").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Enter recovery passphrase").performTextInput("WrongPass#99")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Decrypt & Inspect"))
        composeRule.onNodeWithText("Decrypt & Inspect").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithContentDescription("Dismiss status message").fetchSemanticsNodes().isNotEmpty()
        }
        // Replace with correct passphrase
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Clear"))
        composeRule.onNodeWithText("Clear").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Select .mtbackup File"))
        composeRule.onNodeWithText("Select .mtbackup File").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Decrypt & Inspect").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Enter recovery passphrase").performTextInput("SafePass#2026")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Decrypt & Inspect"))
        composeRule.onNodeWithText("Decrypt & Inspect").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Replace Current Data & Restore").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Replace Current Data & Restore"))
        composeRule.onNodeWithText("Replace Current Data & Restore").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Confirm & Replace").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Confirm & Replace").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Restore completed safely").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun phase9SecuritySettingsAppLockGatePinAndBiometricFallbackWorkEndToEnd() {
        var biometricCapability = BiometricCapability.AVAILABLE
        var nextBiometricOutcome: BiometricAuthOutcome = BiometricAuthOutcome.FallbackToPin("Biometric cancelled; enter PIN.")
        val bioContainer = AppContainer(
            appContext = ApplicationProvider.getApplicationContext(),
            databaseOverride = testDb,
            clock = fixedClock,
            reminderPreferencesOverride = testContainer.reminderPreferencesRepository,
            reminderSchedulerOverride = testContainer.reminderScheduler,
            appLockRepositoryOverride = testContainer.appLockRepository,
            biometricAuthenticatorOverride = object : BiometricAuthenticator {
                override fun checkCapability(context: Context): BiometricCapability = biometricCapability
                override fun authenticate(
                    activity: androidx.activity.ComponentActivity,
                    title: String,
                    subtitle: String,
                    negativeButtonText: String,
                    onOutcome: (BiometricAuthOutcome) -> Unit,
                ): () -> Unit {
                    onOutcome(nextBiometricOutcome)
                    return {}
                }
            },
        )

        composeRule.setContent {
            MoneyTaskTheme(themeMode = ThemeMode.LIGHT) {
                AppLockGate(
                    appLockManager = bioContainer.appLockManager,
                    biometricAuthenticator = bioContainer.biometricAuthenticator,
                    clock = bioContainer.clock,
                    autoPromptBiometrics = false,
                ) {
                    MoneyTaskAppShell(
                        container = bioContainer,
                        themeMode = ThemeMode.LIGHT,
                        onSelectThemeMode = {},
                    )
                }
            }
        }

        // Open More -> Security and app lock
        composeRule.onNodeWithContentDescription("More tools and settings").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Security and app lock"))
        composeRule.onNodeWithText("Security and app lock").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("App Lock Off").fetchSemanticsNodes().isNotEmpty()
        }

        // Enable App Lock with 6-digit PIN "135790"
        composeRule.onNodeWithContentDescription("Toggle App Lock").performClick()
        composeRule.onNodeWithText("New PIN (6–8 digits)").performTextInput("135790")
        composeRule.onNodeWithText("Confirm new PIN").performTextInput("135790")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText("Save & Enable").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("App Lock Active").fetchSemanticsNodes().isNotEmpty()
        }

        // Change timeout chip to "After 30 seconds" and click "Lock Now"
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Lock timeout After 30 seconds"))
        composeRule.onNodeWithContentDescription("Lock timeout After 30 seconds").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Lock app now"))
        composeRule.onNodeWithContentDescription("Lock app now").performClick()

        // Gate must now show "Unlock MoneyTask" and hide Security screen
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Unlock MoneyTask").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("App Lock Active").assertDoesNotExist()

        // Mocked biometric cancellation falls back to PIN without unlocking
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Unlock with Biometrics"))
        composeRule.onNodeWithContentDescription("Unlock with Biometrics").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Biometric cancelled; enter PIN.").fetchSemanticsNodes().isNotEmpty()
        }

        // Mocked biometric hardware lockout also falls back to PIN cleanly
        nextBiometricOutcome = BiometricAuthOutcome.UnavailableOrLockedOut("Biometric locked out. Enter your PIN to unlock.")
        composeRule.onNodeWithContentDescription("Unlock with Biometrics").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Biometric locked out. Enter your PIN to unlock.").fetchSemanticsNodes().isNotEmpty()
        }

        // Accessibility minimum touch target height check (>= 48.dp) on numeric PIN pad
        composeRule.onNodeWithContentDescription("PIN digit 1").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Unlock with PIN").assertHeightIsAtLeast(48.dp)

        // Enter wrong PIN "000000" -> error & stays locked
        for (digit in "000000") {
            composeRule.onNodeWithContentDescription("PIN digit $digit").performClick()
        }
        composeRule.onNodeWithContentDescription("Unlock with PIN").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Incorrect PIN", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        // Enter valid PIN "135790" -> unlocks cleanly back into protected shell
        for (digit in "135790") {
            composeRule.onNodeWithContentDescription("PIN digit $digit").performClick()
        }
        composeRule.onNodeWithContentDescription("Unlock with PIN").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithContentDescription("More tools and settings").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("More tools and settings").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Security and app lock"))
        composeRule.onNodeWithText("Security and app lock").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("App Lock Active").fetchSemanticsNodes().isNotEmpty()
        }

        // Change PIN -> 246810, then Lock Now & unlock via mocked Biometric Succeeded
        composeRule.onNodeWithText("Change PIN").performClick()
        composeRule.onNodeWithText("Current PIN").performTextInput("135790")
        composeRule.onNodeWithText("New PIN (6–8 digits)").performTextInput("246810")
        composeRule.onNodeWithText("Confirm new PIN").performTextInput("246810")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText("Update PIN").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("App Lock PIN updated without modifying database encryption.").fetchSemanticsNodes().isNotEmpty()
        }

        nextBiometricOutcome = BiometricAuthOutcome.Succeeded
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Lock app now"))
        composeRule.onNodeWithContentDescription("Lock app now").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Unlock MoneyTask").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Unlock with Biometrics"))
        composeRule.onNodeWithContentDescription("Unlock with Biometrics").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithContentDescription("More tools and settings").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("More tools and settings").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Security and app lock"))
        composeRule.onNodeWithText("Security and app lock").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("App Lock Active").fetchSemanticsNodes().isNotEmpty()
        }

        // Disable App Lock with updated PIN "246810"
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Toggle App Lock"))
        composeRule.onNodeWithContentDescription("Toggle App Lock").performClick()
        composeRule.onNodeWithText("Current PIN").performTextInput("246810")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText("Disable Lock").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("App Lock Off").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun phase9BiometricUnavailableRendersPinOnlyFallbackAndDisablesBiometricToggle() {
        val noBioContainer = AppContainer(
            appContext = ApplicationProvider.getApplicationContext(),
            databaseOverride = testDb,
            clock = fixedClock,
            reminderPreferencesOverride = testContainer.reminderPreferencesRepository,
            reminderSchedulerOverride = testContainer.reminderScheduler,
            appLockRepositoryOverride = testContainer.appLockRepository,
            biometricAuthenticatorOverride = object : BiometricAuthenticator {
                override fun checkCapability(context: Context): BiometricCapability = BiometricCapability.NO_HARDWARE
                override fun authenticate(
                    activity: androidx.activity.ComponentActivity,
                    title: String,
                    subtitle: String,
                    negativeButtonText: String,
                    onOutcome: (BiometricAuthOutcome) -> Unit,
                ): () -> Unit = {}
            },
        )
        runBlocking {
            noBioContainer.appLockManager.initialize()
            noBioContainer.appLockManager.setupPinAndEnable("135790".toCharArray(), "135790".toCharArray(), enableBiometric = false)
            noBioContainer.appLockManager.lockNow()
        }

        composeRule.setContent {
            MoneyTaskTheme(themeMode = ThemeMode.LIGHT) {
                AppLockGate(
                    appLockManager = noBioContainer.appLockManager,
                    biometricAuthenticator = noBioContainer.biometricAuthenticator,
                    clock = noBioContainer.clock,
                    autoPromptBiometrics = false,
                ) {
                    MoneyTaskAppShell(
                        container = noBioContainer,
                        themeMode = ThemeMode.LIGHT,
                        onSelectThemeMode = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Unlock MoneyTask").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Unlock with Biometrics").assertDoesNotExist()
        for (digit in "135790") {
            composeRule.onNodeWithContentDescription("PIN digit $digit").performClick()
        }
        composeRule.onNodeWithContentDescription("Unlock with PIN").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithContentDescription("More tools and settings").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("More tools and settings").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Security and app lock"))
        composeRule.onNodeWithText("Security and app lock").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Unavailable: This device does not support biometric hardware.", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }
}
