package com.moneytask.app.feature.security

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.security.AppLockManager
import com.moneytask.app.core.security.AppLockState
import com.moneytask.app.core.security.BiometricAuthenticator
import com.moneytask.app.core.security.BiometricCapability
import com.moneytask.app.core.security.PinHasher
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AppLockGate(
    appLockManager: AppLockManager,
    biometricAuthenticator: BiometricAuthenticator,
    clock: ClockProvider,
    modifier: Modifier = Modifier,
    autoPromptBiometrics: Boolean = true,
    content: @Composable () -> Unit,
) {
    val state by appLockManager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LaunchedEffect(appLockManager) {
        appLockManager.initialize()
    }

    when {
        !state.isInitialized -> {
            androidx.compose.runtime.key("applock_init") {
                Surface(
                    modifier = modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "Initializing security gate",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
            }
        }

        state.isEnabled && state.isLocked -> {
            androidx.compose.runtime.key("applock_locked") {
                AppLockScreen(
                    state = state,
                    biometricAuthenticator = biometricAuthenticator,
                    clock = clock,
                    autoPromptBiometrics = autoPromptBiometrics,
                    onSubmitPin = { pin ->
                        scope.launch {
                            appLockManager.verifyPin(pin)
                        }
                    },
                    onBeginBiometric = { appLockManager.beginBiometricChallenge() },
                    onBiometricOutcome = { challengeId, outcome ->
                        scope.launch {
                            appLockManager.onBiometricOutcome(challengeId, outcome)
                        }
                    },
                    onClearError = appLockManager::clearLockError,
                    modifier = modifier,
                )
            }
        }

        else -> {
            androidx.compose.runtime.key("applock_unlocked") {
                content()
            }
        }
    }
}

@Composable
fun AppLockScreen(
    state: AppLockState,
    biometricAuthenticator: BiometricAuthenticator,
    clock: ClockProvider,
    onSubmitPin: (CharArray) -> Unit,
    onBeginBiometric: () -> Long?,
    onBiometricOutcome: (Long, com.moneytask.app.core.security.BiometricAuthOutcome) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
    autoPromptBiometrics: Boolean = true,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() }
    val capability = remember(context, biometricAuthenticator) {
        biometricAuthenticator.checkCapability(context)
    }
    val spacing = MoneyTaskThemeTokens.spacing

    // Ephemeral non-saveable PIN state — cleared immediately after submission and never serialized.
    var pinInput by remember(state.activeChallengeId) { mutableStateOf("") }
    var nowEpochMillis by remember { mutableLongStateOf(clock.nowEpochMillis()) }
    var cancelBiometric by remember { mutableStateOf<(() -> Unit)?>(null) }

    val lockoutSeconds = state.lockoutRemainingSeconds(nowEpochMillis)

    LaunchedEffect(state.lockoutUntilEpochMillis) {
        if (state.lockoutUntilEpochMillis > 0L) {
            while (true) {
                val now = clock.nowEpochMillis()
                nowEpochMillis = now
                if (now >= state.lockoutUntilEpochMillis) break
                delay(500L)
            }
        }
    }

    val launchBiometricPrompt: () -> Unit = {
        if (activity != null && state.biometricEnabled && capability.canPrompt) {
            val challengeId = onBeginBiometric()
            if (challengeId != null) {
                cancelBiometric?.invoke()
                cancelBiometric = biometricAuthenticator.authenticate(
                    activity = activity,
                    onOutcome = { outcome ->
                        cancelBiometric = null
                        onBiometricOutcome(challengeId, outcome)
                    },
                )
            }
        }
    }

    LaunchedEffect(autoPromptBiometrics, state.activeChallengeId, state.biometricEnabled) {
        if (autoPromptBiometrics && state.isLocked && state.biometricEnabled && capability.canPrompt && activity != null) {
            launchBiometricPrompt()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cancelBiometric?.invoke()
            cancelBiometric = null
            pinInput = ""
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(32.dp),
                )
            }

            Spacer(modifier = Modifier.height(spacing.md))
            Text(
                text = "Unlock MoneyTask",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = "Enter your ${PinHasher.MIN_PIN_LENGTH}–${PinHasher.MAX_PIN_LENGTH} digit PIN to access local records",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(spacing.lg))

            // Masked PIN dot indicators (display up to MAX_PIN_LENGTH slots cleanly)
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics {
                    contentDescription = "${pinInput.length} PIN digits entered"
                },
            ) {
                repeat(PinHasher.MAX_PIN_LENGTH) { index ->
                    val filled = index < pinInput.length
                    val borderColor = if (filled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                    val fillColor = if (filled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(fillColor)
                            .border(1.dp, borderColor, CircleShape),
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.md))

            val messageText = when {
                lockoutSeconds > 0L -> "Too many failed attempts. Wait ${lockoutSeconds}s before trying again."
                state.errorMessage != null -> state.errorMessage
                state.biometricMessage != null -> state.biometricMessage
                else -> null
            }
            if (messageText != null) {
                Text(
                    text = messageText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lockoutSeconds > 0L || state.errorMessage != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(spacing.md))
            } else {
                Spacer(modifier = Modifier.height(spacing.md))
            }

            // Custom numeric PIN pad (never triggers IME prediction or clipboard cache)
            val keypadRows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier.fillMaxWidth(0.86f),
            ) {
                keypadRows.forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        rowDigits.forEach { digit ->
                            OutlinedButton(
                                onClick = {
                                    if (lockoutSeconds == 0L && pinInput.length < PinHasher.MAX_PIN_LENGTH) {
                                        onClearError()
                                        pinInput += digit
                                    }
                                },
                                enabled = lockoutSeconds == 0L,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .semantics { contentDescription = "PIN digit $digit" },
                            ) {
                                Text(digit, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    TextButton(
                        onClick = {
                            onClearError()
                            pinInput = ""
                        },
                        enabled = pinInput.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .semantics { contentDescription = "Clear PIN" },
                    ) {
                        Text("Clear")
                    }
                    OutlinedButton(
                        onClick = {
                            if (lockoutSeconds == 0L && pinInput.length < PinHasher.MAX_PIN_LENGTH) {
                                onClearError()
                                pinInput += "0"
                            }
                        },
                        enabled = lockoutSeconds == 0L,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .semantics { contentDescription = "PIN digit 0" },
                    ) {
                        Text("0", style = MaterialTheme.typography.titleLarge)
                    }
                    TextButton(
                        onClick = {
                            if (pinInput.isNotEmpty()) {
                                pinInput = pinInput.dropLast(1)
                            }
                        },
                        enabled = pinInput.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .semantics { contentDescription = "Backspace PIN" },
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Outlined.Backspace, contentDescription = null)
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.md))

            Button(
                onClick = {
                    val chars = pinInput.toCharArray()
                    pinInput = ""
                    onSubmitPin(chars)
                },
                enabled = lockoutSeconds == 0L && pinInput.length in PinHasher.MIN_PIN_LENGTH..PinHasher.MAX_PIN_LENGTH,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .heightIn(min = spacing.minTouchTarget)
                    .semantics { contentDescription = "Unlock with PIN" },
            ) {
                Text("Unlock")
            }

            if (state.biometricEnabled) {
                Spacer(modifier = Modifier.height(spacing.sm))
                if (capability == BiometricCapability.AVAILABLE) {
                    FilledTonalButton(
                        onClick = launchBiometricPrompt,
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .heightIn(min = spacing.minTouchTarget)
                            .semantics { contentDescription = "Unlock with Biometrics" },
                    ) {
                        Icon(imageVector = Icons.Outlined.Fingerprint, contentDescription = null)
                        Spacer(modifier = Modifier.width(spacing.xs))
                        Text("Use Biometrics")
                    }
                } else {
                    Text(
                        text = capability.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
