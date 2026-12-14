package com.moneytask.app.core.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.moneytask.app.feature.accounts.AccountDetailViewModel
import com.moneytask.app.feature.accounts.AccountsViewModel
import com.moneytask.app.feature.activity.ActivityViewModel
import com.moneytask.app.feature.categories.CategoriesViewModel
import com.moneytask.app.feature.home.HomeViewModel
import com.moneytask.app.feature.transactions.EditorTransactionMode
import com.moneytask.app.feature.transactions.TransactionEditorViewModel

class MoneyTaskViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
            accountRepository = container.accountRepository,
            categoryRepository = container.categoryRepository,
            ledgerRepository = container.ledgerRepository,
            clock = container.clock,
        ) as T

        modelClass.isAssignableFrom(ActivityViewModel::class.java) -> ActivityViewModel(
            ledgerRepository = container.ledgerRepository,
            accountRepository = container.accountRepository,
            categoryRepository = container.categoryRepository,
            clock = container.clock,
        ) as T

        modelClass.isAssignableFrom(AccountsViewModel::class.java) -> AccountsViewModel(
            accountRepository = container.accountRepository,
        ) as T

        modelClass.isAssignableFrom(CategoriesViewModel::class.java) -> CategoriesViewModel(
            categoryRepository = container.categoryRepository,
        ) as T

        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }

    fun accountDetailFactory(accountId: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(AccountDetailViewModel::class.java)) {
                    return AccountDetailViewModel(
                        accountId = accountId,
                        accountRepository = container.accountRepository,
                        ledgerRepository = container.ledgerRepository,
                    ) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }

    fun transactionEditorFactory(
        initialMode: EditorTransactionMode,
        editingTransactionId: String?,
    ): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(TransactionEditorViewModel::class.java)) {
                    return TransactionEditorViewModel(
                        accountRepository = container.accountRepository,
                        categoryRepository = container.categoryRepository,
                        ledgerRepository = container.ledgerRepository,
                        clock = container.clock,
                        initialMode = initialMode,
                        editingTransactionId = editingTransactionId,
                    ) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
}
