package com.moneytask.app.feature.more

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.moneytask.app.R
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.TaskNotificationDisplayer
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.PrimaryTopBarAddButton
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import com.moneytask.app.ui.theme.ThemeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoreScreen(
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onOpenSection: (MoreSection) -> Unit,
    modifier: Modifier = Modifier,
    reminderPreferences: ReminderPreferences = ReminderPreferences(),
    onSetRemindersEnabled: (Boolean) -> Unit = {},
    onSetOverdueRemindersEnabled: (Boolean) -> Unit = {},
    onSetHideAmountsInNotifications: (Boolean) -> Unit = {},
    onOpenQuickAdd: () -> Unit = {},
) {
    val context = LocalContext.current
    val spacing = MoneyTaskThemeTokens.spacing
    var hasNotifPermission by remember {
        mutableStateOf(TaskNotificationDisplayer.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPermission = granted || TaskNotificationDisplayer.hasNotificationPermission(context)
    }

    val moneyStructure = listOf(
        MoreSection.ACCOUNTS,
        MoreSection.CATEGORIES,
        MoreSection.BUDGETS,
        MoreSection.SAVINGS_GOALS,
        MoreSection.FINANCIAL_CALENDAR,
    )
    val dataAndSecurity = listOf(
        MoreSection.BACKUP_AND_RESTORE,
        MoreSection.SECURITY_AND_APP_LOCK,
    )
    val preferencesAndInfo = listOf(
        MoreSection.SETTINGS,
        MoreSection.ABOUT,
    )

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "More",
            subtitle = "Utilities, security & preferences",
            actions = {
                PrimaryTopBarAddButton(
                    contentDescription = "Add transaction or money task",
                    onClick = onOpenQuickAdd,
                )
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = spacing.sm,
                bottom = spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.sectionGap),
        ) {
            item {
                SectionHeader(title = "Appearance preview")
                Spacer(modifier = Modifier.height(spacing.xs))
                MoneyTaskCard {
                    Text(
                        text = "Theme mode",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(spacing.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = mode == themeMode,
                                onClick = { onSelectThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.semantics {
                                    contentDescription = "Select ${mode.label} theme"
                                },
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "Task Reminders & Privacy")
                Spacer(modifier = Modifier.height(spacing.xs))
                MoneyTaskCard {
                    PreferenceSwitchRow(
                        title = "Bill & obligation reminders",
                        subtitle = "Schedule local notifications via WorkManager",
                        checked = reminderPreferences.remindersEnabled,
                        onCheckedChange = onSetRemindersEnabled,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PreferenceSwitchRow(
                        title = "Overdue alerts",
                        subtitle = "Notify when unpaid tasks pass their due date",
                        checked = reminderPreferences.overdueRemindersEnabled,
                        enabled = reminderPreferences.remindersEnabled,
                        onCheckedChange = onSetOverdueRemindersEnabled,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PreferenceSwitchRow(
                        title = "Hide amounts in notifications",
                        subtitle = "Mask task titles & ₹ amounts on lock screen & banners",
                        checked = reminderPreferences.hideAmountsInNotifications,
                        enabled = reminderPreferences.remindersEnabled,
                        onCheckedChange = onSetHideAmountsInNotifications,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(spacing.sm))
                        OutlinedButton(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        ) {
                            Text("Grant notification permission")
                        }
                    }
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Text(
                        text = "Local-only scheduling uses WorkManager; exact wall-clock timing may defer under Android Doze or battery optimization.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SectionGroup(
                    title = "Money structure",
                    sections = moneyStructure,
                    onOpenSection = onOpenSection,
                )
            }

            item {
                SectionGroup(
                    title = "Data & protection",
                    sections = dataAndSecurity,
                    onOpenSection = onOpenSection,
                )
            }

            item {
                SectionGroup(
                    title = "Preferences & info",
                    sections = preferencesAndInfo,
                    onOpenSection = onOpenSection,
                )
            }

            item {
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun SectionGroup(
    title: String,
    sections: List<MoreSection>,
    onOpenSection: (MoreSection) -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Column {
        SectionHeader(title = title)
        Spacer(modifier = Modifier.height(spacing.xs))
        MoneyTaskCard {
            sections.forEachIndexed { index, section ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.minTouchTarget)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Open ${section.title}",
                        ) { onOpenSection(section) }
                        .padding(vertical = spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = section.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (index < sections.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
