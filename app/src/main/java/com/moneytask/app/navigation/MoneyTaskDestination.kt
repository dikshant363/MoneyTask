package com.moneytask.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.ui.graphics.vector.ImageVector

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val contentDescription: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(
        route = "home",
        label = "Home",
        contentDescription = "Home dashboard",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
    ),
    TASKS(
        route = "tasks",
        label = "Tasks",
        contentDescription = "Money tasks and obligations",
        selectedIcon = Icons.Filled.TaskAlt,
        unselectedIcon = Icons.Outlined.TaskAlt,
    ),
    ACTIVITY(
        route = "activity",
        label = "Activity",
        contentDescription = "Transaction activity",
        selectedIcon = Icons.AutoMirrored.Filled.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
    ),
    INSIGHTS(
        route = "insights",
        label = "Insights",
        contentDescription = "Financial insights",
        selectedIcon = Icons.Filled.Assessment,
        unselectedIcon = Icons.Outlined.Assessment,
    ),
    MORE(
        route = "more",
        label = "More",
        contentDescription = "More tools and settings",
        selectedIcon = Icons.Filled.Menu,
        unselectedIcon = Icons.Outlined.Menu,
    ),
}

object MoneyTaskRoutes {
    const val MORE_DETAIL_PATTERN = "more/detail/{sectionId}"
    const val ACCOUNTS = "accounts"
    const val ACCOUNT_DETAIL_PATTERN = "accounts/detail/{accountId}"
    const val CATEGORIES = "categories"
    const val BUDGETS = "budgets"
    const val SAVINGS_GOALS = "goals"
    const val CALENDAR = "calendar"
    const val BACKUP_AND_RESTORE = "backup"
    const val SECURITY = "security"
    const val TRANSACTION_EDITOR_PATTERN = "transaction/editor?mode={mode}&txId={txId}"
    const val TASK_EDITOR_PATTERN = "tasks/editor?taskId={taskId}"

    fun moreDetail(sectionId: String): String = "more/detail/$sectionId"
    fun accountDetail(accountId: String): String = "accounts/detail/$accountId"
    fun transactionEditor(mode: String = "EXPENSE", transactionId: String? = null): String {
        val txQuery = transactionId ?: ""
        return "transaction/editor?mode=$mode&txId=$txQuery"
    }
    fun taskEditor(taskId: String? = null): String = "tasks/editor?taskId=${taskId.orEmpty()}"
}
