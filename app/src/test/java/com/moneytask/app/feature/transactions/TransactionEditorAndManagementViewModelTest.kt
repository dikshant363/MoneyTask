package com.moneytask.app.feature.transactions

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.data.repository.RoomAccountRepository
import com.moneytask.app.data.repository.RoomCategoryRepository
import com.moneytask.app.data.repository.RoomLedgerRepository
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.feature.accounts.AccountFormDraft
import com.moneytask.app.feature.accounts.AccountsViewModel
import com.moneytask.app.feature.categories.CategoriesViewModel
import com.moneytask.app.feature.categories.CategoryFormDraft
import com.moneytask.app.ui.components.AmountKeypadInput
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransactionEditorAndManagementViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: MoneyTaskDatabase
    private lateinit var accountRepo: RoomAccountRepository
    private lateinit var categoryRepo: RoomCategoryRepository
    private lateinit var ledgerRepo: RoomLedgerRepository

    private val fixedClock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_797_150_000_000L)
        override fun today(): LocalDate = LocalDate.of(2026, 12, 13)
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
    }
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directExecutor = Executor { it.run() }
        db = Room.inMemoryDatabaseBuilder(context, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()
        accountRepo = RoomAccountRepository(db, fixedClock, dispatchers)
        categoryRepo = RoomCategoryRepository(db, fixedClock, dispatchers)
        ledgerRepo = RoomLedgerRepository(db, fixedClock, dispatchers)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `keypad input enforces decimal scale max digits and leading zeroes`() {
        var input = ""
        input = AmountKeypadInput.appendDigit(input, '0')
        assertEquals("0", input)
        input = AmountKeypadInput.appendDigit(input, '5')
        assertEquals("5", input)
        input = AmountKeypadInput.appendDecimalPoint(input)
        assertEquals("5.", input)
        input = AmountKeypadInput.appendDigit(input, '2')
        input = AmountKeypadInput.appendDigit(input, '5')
        input = AmountKeypadInput.appendDigit(input, '9') // ignored beyond 2 decimals
        assertEquals("5.25", input)
        assertEquals("5.2", AmountKeypadInput.backspace(input))
    }

    @Test
    fun `transaction editor records expense validates same-account transfer and performs auditable edit`() = runTest {
        categoryRepo.seedDefaultCategories()
        val hdfc = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 500_000L) as AppResult.Success).value
        val cash = (accountRepo.createAccount("Cash", AccountType.CASH) as AppResult.Success).value

        val vm = TransactionEditorViewModel(
            accountRepository = accountRepo,
            categoryRepository = categoryRepo,
            ledgerRepository = ledgerRepo,
            clock = fixedClock,
            initialMode = EditorTransactionMode.EXPENSE,
        )

        // Attempt save with empty amount -> validation error
        vm.save()
        assertNotNull(vm.uiState.value.amountError)

        // Enter 125.50 via keypad and save expense
        "125.50".forEach { ch -> if (ch == '.') vm.onDecimal() else vm.onDigit(ch) }
        vm.selectAccount(hdfc.id)
        vm.selectCategory("cat_exp_food")
        vm.selectPaymentMethod(PaymentMethod.UPI)
        vm.updateUpiReference("UPI-123")
        vm.updateDescription("Breakfast")
        vm.save()
        assertTrue(vm.uiState.value.savedSuccessfully)

        val savedTx = ledgerRepo.observeTransactions().first().first { it.description == "Breakfast" }
        assertEquals(12_550L, savedTx.amountPaise)

        // Edit existing transaction in edit mode
        val editVm = TransactionEditorViewModel(
            accountRepository = accountRepo,
            categoryRepository = categoryRepo,
            ledgerRepository = ledgerRepo,
            clock = fixedClock,
            initialMode = EditorTransactionMode.EXPENSE,
            editingTransactionId = savedTx.id,
        )
        assertTrue(editVm.uiState.value.isEditMode)
        editVm.onClearAmount()
        "250".forEach { editVm.onDigit(it) }
        editVm.updateDescription("Brunch")
        editVm.save()
        assertTrue(editVm.uiState.value.savedSuccessfully)

        // HDFC should be 5000 - 250 = 4750 (475_000 paise)
        assertEquals(475_000L, accountRepo.observeNetWorthPaise().first())

        // Same-account transfer validation check
        val transferVm = TransactionEditorViewModel(
            accountRepository = accountRepo,
            categoryRepository = categoryRepo,
            ledgerRepository = ledgerRepo,
            clock = fixedClock,
            initialMode = EditorTransactionMode.TRANSFER,
        )
        "100".forEach { transferVm.onDigit(it) }
        transferVm.selectFromAccount(hdfc.id)
        transferVm.selectToAccount(hdfc.id)
        transferVm.save()
        assertNotNull(transferVm.uiState.value.formError)

        transferVm.selectToAccount(cash.id)
        transferVm.save()
        assertTrue(transferVm.uiState.value.savedSuccessfully)
        assertEquals(475_000L, accountRepo.observeNetWorthPaise().first())
    }

    @Test
    fun `accounts and categories view models enforce validation and safe delete rules`() = runTest {
        categoryRepo.seedDefaultCategories()
        val accountsVm = AccountsViewModel(accountRepo)
        var callbackMessage = ""
        accountsVm.saveAccount(
            draft = AccountFormDraft(name = "", openingAmountText = "100"),
            onSuccess = { callbackMessage = "ok" },
            onError = { callbackMessage = it },
        )
        assertEquals("Account name is required", callbackMessage)

        accountsVm.saveAccount(
            draft = AccountFormDraft(name = "SBI", accountType = AccountType.BANK, openingAmountText = "1500.25"),
            onSuccess = { callbackMessage = "created" },
            onError = { callbackMessage = it },
        )
        assertEquals("created", callbackMessage)
        assertEquals(150_025L, accountsVm.uiState.value.netWorthPaise)

        val catsVm = CategoriesViewModel(categoryRepo)
        catsVm.selectType(CategoryType.INCOME)
        var catSuccess = false
        catsVm.saveCategory(
            draft = CategoryFormDraft(name = "Dividends", categoryType = CategoryType.INCOME),
            onSuccess = { catSuccess = true },
            onError = {},
        )
        assertTrue(catSuccess)
        val createdCat = catsVm.uiState.value.items.first { it.category.name == "Dividends" }
        catsVm.deleteIfUnused(createdCat.category.id)
        assertTrue(catsVm.uiState.value.items.none { it.category.id == createdCat.category.id })
    }
}
