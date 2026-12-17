package com.moneytask.app.feature.security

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.moneytask.app.core.security.AppLockTimeout
import com.moneytask.app.core.security.PinHasher
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsScreen(
    state: SecuritySettingsUiState,
    onNavigateBack: () -> Unit,
    onEnableWithPin: (
        pin: String,
        confirmPin: String,
        enableBiometric: Boolean,
        enableFlagSecure: Boolean,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit,
    onChangePin: (
        currentPin: String,
        newPin: String,
        confirmPin: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit,
    onDisableWithPin: (
        currentPin: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSelectTimeout: (AppLockTimeout) -> Unit,
    onSetFlagSecureEnabled: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    onClearStatusMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    var showSetupPinDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showDisablePinDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Security & app lock",
            subtitle = "Local PIN, biometrics & privacy screen",
            navigationIcon = {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.semantics { contentDescription = "Navigate back" },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = null,
                    )
                }
            },
        )

        state.statusMessage?.let { message ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs),
                color = if (state.statusIsError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (state.statusIsError) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = if (state.statusIsError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.width(spacing.sm))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.statusIsError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onClearStatusMessage,
                        modifier = Modifier.semantics { contentDescription = "Dismiss status message" },
                    ) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = null)
                    }
                }
            }
        }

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusBadge(
                            label = if (state.appLockEnabled) "App Lock Active" else "App Lock Off",
                            containerColor = if (state.appLockEnabled) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (state.appLockEnabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        StatusBadge(
                            label = "SQLCipher Active",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Spacer(modifier = Modifier.height(spacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Require PIN to open MoneyTask", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(spacing.xs))
                            Text(
                                text = "Protects open access with a salted PBKDF2 ${PinHasher.MIN_PIN_LENGTH}–${PinHasher.MAX_PIN_LENGTH} digit PIN and cooldown throttling.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.appLockEnabled,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) showSetupPinDialog = true else showDisablePinDialog = true
                            },
                            modifier = Modifier.semantics { contentDescription = "Toggle App Lock" },
                        )
                    }

                    if (state.appLockEnabled) {
                        Spacer(modifier = Modifier.height(spacing.md))
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            OutlinedButton(
                                onClick = { showChangePinDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(imageVector = Icons.Outlined.Key, contentDescription = null)
                                Spacer(modifier = Modifier.width(spacing.xs))
                                Text("Change PIN")
                            }
                            Button(
                                onClick = onLockNow,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { contentDescription = "Lock app now" },
                            ) {
                                Icon(imageVector = Icons.Outlined.Lock, contentDescription = null)
                                Spacer(modifier = Modifier.width(spacing.xs))
                                Text("Lock Now")
                            }
                        }
                    }
                }
            }

            if (state.appLockEnabled) {
                item {
                    SectionHeader(title = "Unlock & relock behavior")
                    Spacer(modifier = Modifier.height(spacing.xs))
                    MoneyTaskCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Biometric unlock", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${state.biometricCapability.label}: ${state.biometricCapability.detail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.biometricEnabled,
                                enabled = state.biometricCapability.canPrompt || state.biometricEnabled,
                                onCheckedChange = onSetBiometricEnabled,
                                modifier = Modifier.semantics { contentDescription = "Toggle biometric unlock" },
                            )
                        }

                        Spacer(modifier = Modifier.height(spacing.md))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(spacing.md))

                        Text("Auto-lock timeout", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(spacing.xs))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            AppLockTimeout.entries.forEach { option ->
                                FilterChip(
                                    selected = option == state.timeout,
                                    onClick = { onSelectTimeout(option) },
                                    label = { Text(option.label) },
                                    modifier = Modifier.semantics {
                                        contentDescription = "Lock timeout ${option.label}"
                                    },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Text(
                            text = state.timeout.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "Screen & preview privacy")
                Spacer(modifier = Modifier.height(spacing.xs))
                MoneyTaskCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mask app switcher & block screenshots", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Applies Android FLAG_SECURE so balances do not appear in recent-apps thumbnails or screen recordings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.flagSecureEnabled,
                            onCheckedChange = onSetFlagSecureEnabled,
                            modifier = Modifier.semantics { contentDescription = "Toggle privacy screen protection" },
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "Security architecture & recovery")
                Spacer(modifier = Modifier.height(spacing.xs))
                MoneyTaskCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        Text("Independent encryption layers", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Text(
                        text = "• Database storage stays encrypted via SQLCipher + Android Keystore even when App Lock is off or your PIN changes.\n• App Lock verifies a salted PBKDF2-HMAC-SHA256 hash (210,000 iterations) — raw PINs are never stored.\n• Encrypted .mtbackup exports use their own recovery passphrase.\n• No recovery backdoor exists for forgotten PINs, and device PIN lock does not protect against rooted OS compromise.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showSetupPinDialog) {
        SetupPinDialog(
            canOfferBiometric = state.biometricCapability.canPrompt,
            onDismiss = { showSetupPinDialog = false },
            onConfirm = { pin, confirm, bio, flagSecure, onErr ->
                onEnableWithPin(pin, confirm, bio, flagSecure, onErr) {
                    showSetupPinDialog = false
                }
            },
        )
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            onDismiss = { showChangePinDialog = false },
            onConfirm = { current, newPin, confirm, onErr ->
                onChangePin(current, newPin, confirm, onErr) {
                    showChangePinDialog = false
                }
            },
        )
    }

    if (showDisablePinDialog) {
        VerifyDisablePinDialog(
            onDismiss = { showDisablePinDialog = false },
            onConfirm = { current, onErr ->
                onDisableWithPin(current, onErr) {
                    showDisablePinDialog = false
                }
            },
        )
    }
}

@Composable
private fun SetupPinDialog(
    canOfferBiometric: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        pin: String,
        confirmPin: String,
        enableBiometric: Boolean,
        enableFlagSecure: Boolean,
        onError: (String) -> Unit,
    ) -> Unit,
) {
    // Ephemeral state ONLY (never rememberSaveable).
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var enableBiometric by remember { mutableStateOf(canOfferBiometric) }
    var enableFlagSecure by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = {
            pin = ""
            confirmPin = ""
            onDismiss()
        },
        title = { Text("Enable App Lock") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MoneyTaskThemeTokens.spacing.sm)) {
                Text(
                    text = "Choose a ${PinHasher.MIN_PIN_LENGTH}–${PinHasher.MAX_PIN_LENGTH} digit PIN. MoneyTask cannot reset a forgotten PIN without erasing app data or restoring an .mtbackup.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= PinHasher.MAX_PIN_LENGTH && it.all(Char::isDigit)) pin = it },
                    label = { Text("New PIN (${PinHasher.MIN_PIN_LENGTH}–${PinHasher.MAX_PIN_LENGTH} digits)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= PinHasher.MAX_PIN_LENGTH && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text("Confirm new PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (canOfferBiometric) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = enableBiometric, onCheckedChange = { enableBiometric = it })
                        Text("Allow strong biometric unlock", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = enableFlagSecure, onCheckedChange = { enableFlagSecure = it })
                    Text("Hide previews in Recents (FLAG_SECURE)", style = MaterialTheme.typography.bodySmall)
                }
                errorText?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = pin
                    val c = confirmPin
                    onConfirm(p, c, enableBiometric, enableFlagSecure) { msg ->
                        errorText = msg
                    }
                },
            ) {
                Text("Save & Enable")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    pin = ""
                    confirmPin = ""
                    onDismiss()
                },
            ) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun ChangePinDialog(
    onDismiss: () -> Unit,
    onConfirm: (currentPin: String, newPin: String, confirmPin: String, onError: (String) -> Unit) -> Unit,
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = {
            currentPin = ""
            newPin = ""
            confirmPin = ""
            onDismiss()
        },
        title = { Text("Change App Lock PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MoneyTaskThemeTokens.spacing.sm)) {
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { if (it.length <= PinHasher.MAX_PIN_LENGTH && it.all(Char::isDigit)) currentPin = it },
                    label = { Text("Current PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= PinHasher.MAX_PIN_LENGTH && it.all(Char::isDigit)) newPin = it },
                    label = { Text("New PIN (${PinHasher.MIN_PIN_LENGTH}–${PinHasher.MAX_PIN_LENGTH} digits)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= PinHasher.MAX_PIN_LENGTH && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text("Confirm new PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                errorText?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(currentPin, newPin, confirmPin) { msg -> errorText = msg }
                },
            ) {
                Text("Update PIN")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    currentPin = ""
                    newPin = ""
                    confirmPin = ""
                    onDismiss()
                },
            ) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun VerifyDisablePinDialog(
    onDismiss: () -> Unit,
    onConfirm: (currentPin: String, onError: (String) -> Unit) -> Unit,
) {
    var currentPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = {
            currentPin = ""
            onDismiss()
        },
        title = { Text("Disable App Lock?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MoneyTaskThemeTokens.spacing.sm)) {
                Text(
                    text = "Enter your current App Lock PIN to disable the lock gate. Encrypted SQLCipher database protection remains active.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { if (it.length <= PinHasher.MAX_PIN_LENGTH && it.all(Char::isDigit)) currentPin = it },
                    label = { Text("Current PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                errorText?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(currentPin) { msg -> errorText = msg }
                },
            ) {
                Text("Disable Lock")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    currentPin = ""
                    onDismiss()
                },
            ) {
                Text("Cancel")
            }
        },
    )
}
