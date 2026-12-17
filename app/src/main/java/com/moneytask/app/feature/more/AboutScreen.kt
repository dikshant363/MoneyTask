package com.moneytask.app.feature.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.moneytask.app.BuildConfig
import com.moneytask.app.R
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens

private data class OpenSourceLicenseNotice(
    val name: String,
    val artifact: String,
    val licenseName: String,
    val noticeText: String,
)

private val THIRD_PARTY_NOTICES = listOf(
    OpenSourceLicenseNotice(
        name = "SQLCipher for Android (Community Edition)",
        artifact = "net.zetetic:sqlcipher-android:4.21.0",
        licenseName = "Zetetic BSD-style License",
        noticeText = "Copyright (c) 2008-2025, Zetetic LLC. All rights reserved. Redistribution and use in source and binary forms, with or without modification, are permitted provided that the copyright notice, list of conditions, and disclaimer are retained.",
    ),
    OpenSourceLicenseNotice(
        name = "kCSV",
        artifact = "net.codinux.csv:kcsv:2.2.0",
        licenseName = "MIT License",
        noticeText = "MIT License — streaming RFC 4180 CSV parser and writer used for offline CSV export and bank statement import.",
    ),
    OpenSourceLicenseNotice(
        name = "Android Jetpack, Compose, Material 3, Room, WorkManager & Kotlin",
        artifact = "androidx.* / org.jetbrains.kotlin*",
        licenseName = "Apache License, Version 2.0",
        noticeText = "Licensed under the Apache License, Version 2.0. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0 (static license notice; MoneyTask does not connect to the internet).",
    ),
    OpenSourceLicenseNotice(
        name = "Core Library Desugaring",
        artifact = "com.android.tools:desugar_jdk_libs:2.1.5",
        licenseName = "GNU GPL v2.0 with Classpath Exception",
        noticeText = "Provides java.time calendar/date support on Android API 23–25 under the standard Classpath Exception.",
    ),
)

@Composable
fun AboutScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "About",
            subtitle = "Version, privacy guarantees & open-source notices",
            navigationIcon = {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.semantics {
                        contentDescription = "Navigate back to More"
                    },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                    )
                }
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
                MoneyTaskCard {
                    StatusBadge(
                        label = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Text(
                        text = stringResource(R.string.app_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(spacing.sm))
                    Text(
                        text = "• 100% Local-Only: Zero INTERNET permission, zero cloud servers, zero analytics, and zero ads.\n" +
                            "• Encrypted Storage: SQLCipher AES-256 database key protected by Android Keystore.\n" +
                            "• Exact Financial Math: Integer paise (₹1 = 100 paise) ledger accounting with zero floating-point money.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SectionHeader(title = "Open-Source Licenses")
            }

            items(THIRD_PARTY_NOTICES, key = { it.name }) { notice ->
                MoneyTaskCard {
                    Text(
                        text = notice.name,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(spacing.xxs))
                    Text(
                        text = "${notice.artifact} · ${notice.licenseName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Text(
                        text = notice.noticeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
