package com.moneytask.app.feature.more

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.EnhancedEncryption
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class MoreSection(
    val id: String,
    val title: String,
    val subtitle: String,
    val targetPhase: String,
    val icon: ImageVector,
) {
    ACCOUNTS(
        id = "accounts",
        title = "Accounts",
        subtitle = "Cash, bank, savings, wallets & cards",
        targetPhase = "Phase 5",
        icon = Icons.Outlined.AccountBalanceWallet,
    ),
    CATEGORIES(
        id = "categories",
        title = "Categories",
        subtitle = "India-ready income & expense categories",
        targetPhase = "Phase 4 / Phase 5",
        icon = Icons.Outlined.Category,
    ),
    BUDGETS(
        id = "budgets",
        title = "Budgets",
        subtitle = "Monthly & weekly spending limits with rollover",
        targetPhase = "Phase 7",
        icon = Icons.Outlined.PieChart,
    ),
    SAVINGS_GOALS(
        id = "goals",
        title = "Savings goals",
        subtitle = "Earmark savings without double-counting",
        targetPhase = "Phase 7",
        icon = Icons.Outlined.Savings,
    ),
    FINANCIAL_CALENDAR(
        id = "calendar",
        title = "Financial calendar",
        subtitle = "Upcoming bills, obligations & daily cashflow",
        targetPhase = "Phase 7",
        icon = Icons.Outlined.CalendarMonth,
    ),
    BACKUP_AND_RESTORE(
        id = "backup",
        title = "Backup and restore",
        subtitle = "CSV import/export & encrypted .mtbackup archives",
        targetPhase = "Phase 8",
        icon = Icons.Outlined.EnhancedEncryption,
    ),
    SECURITY_AND_APP_LOCK(
        id = "security",
        title = "Security and app lock",
        subtitle = "PIN, BiometricPrompt & database protection info",
        targetPhase = "Phase 9",
        icon = Icons.Outlined.Lock,
    ),
    SETTINGS(
        id = "settings",
        title = "Settings",
        subtitle = "Theme, reminder defaults & INR formatting",
        targetPhase = "Phase 3 (theme preview) / Phase 9",
        icon = Icons.Outlined.Settings,
    ),
    ABOUT(
        id = "about",
        title = "About",
        subtitle = "Local-only guarantee & open-source notices",
        targetPhase = "Phase 11 (full license viewer)",
        icon = Icons.Outlined.Info,
    ),
    ;

    companion object {
        fun fromId(id: String): MoreSection? = entries.firstOrNull { it.id == id }
    }
}
