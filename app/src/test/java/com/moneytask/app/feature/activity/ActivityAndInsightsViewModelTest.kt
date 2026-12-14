package com.moneytask.app.feature.activity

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
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.feature.insights.InsightsPeriodPreview
import com.moneytask.app.feature.insights.InsightsViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class ActivityAndInsightsViewModelTest {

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
    fun `activity view model groups searches filters and voids with audit trail`() = runTest {
        categoryRepo.seedDefaultCategories()
        val vm = ActivityViewModel(ledgerRepo, accountRepo, categoryRepo, fixedClock)
        assertTrue(vm.uiState.value.groups.isEmpty())

        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK) as AppResult.Success).value
        val wallet = (accountRepo.createAccount("UPI Lite", AccountType.WALLET) as AppResult.Success).value

        val txCoffee = (ledgerRepo.recordIncomeOrExpense(
            isIncome = false,
            amountPaise = 22_000L,
            accountId = bank.id,
            categoryId = "cat_exp_food",
            transactionDate = LocalDate.of(2026, 12, 13),
            description = "Third Wave Coffee",
            paymentMethod = PaymentMethod.UPI,
            upiReference = "UTR998811",
        ) as AppResult.Success).value

        ledgerRepo.recordIncomeOrExpense(
            isIncome = true,
            amountPaise = 300_000L,
            accountId = bank.id,
            categoryId = "cat_inc_freelance",
            transactionDate = LocalDate.of(2026, 12, 12),
            description = "Design sprint",
        )

        ledgerRepo.transferBetweenAccounts(bank.id, wallet.id, 50_000L, LocalDate.of(2026, 12, 10), "Top up")

        assertEquals(3, vm.uiState.value.totalVisibleCount)
        assertEquals(3, vm.uiState.value.groups.size)
        assertTrue(vm.uiState.value.groups.first().dateLabel.startsWith("Today"))

        vm.updateSearchQuery("UTR998811")
        assertEquals(1, vm.uiState.value.totalVisibleCount)

        vm.clearFilters()
        vm.selectType(ActivityFilterType.TRANSFER)
        assertEquals(1, vm.uiState.value.totalVisibleCount)

        vm.clearFilters()
        vm.openTransactionDetail(txCoffee.id)
        vm.voidSelectedTransaction("Cancelled order")
        assertNull(vm.uiState.value.selectedTransaction)
        assertEquals(2, vm.uiState.value.totalVisibleCount)

        vm.setIncludeVoided(true)
        assertEquals(3, vm.uiState.value.totalVisibleCount)
    }

    @Test
    fun `insights view model preserves zero figures in empty mode and switches period`() {
        val vm = InsightsViewModel()
        assertEquals(0L, vm.uiState.value.incomePaise)
        assertEquals(0L, vm.uiState.value.expensePaise)

        vm.selectPeriod(InsightsPeriodPreview.THREE_MONTHS)
        assertEquals(InsightsPeriodPreview.THREE_MONTHS, vm.uiState.value.selectedPeriod)
    }
}
