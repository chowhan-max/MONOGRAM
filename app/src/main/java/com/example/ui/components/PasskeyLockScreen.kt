package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AuthCrypto
import com.example.domain.BiometricAuthHelper
import com.example.domain.PasskeyConfig
import com.example.domain.PasskeyType
import com.example.ui.theme.LocalMonogramColors

@Composable
fun PasskeyLockScreen(
    username: String,
    passkeyConfig: PasskeyConfig,
    errorMessage: String?,
    onVerifyLocalSecret: (String) -> Unit,
    onBiometricUnlocked: () -> Unit,
    onFallbackLogout: () -> Unit,
) {
    val context = LocalContext.current
    val extendedColors = LocalMonogramColors.current
    var biometricError by remember { mutableStateOf<String?>(null) }
    var pinDraft by remember { mutableStateOf("") }
    var passwordDraft by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var useAltInputMode by remember(passkeyConfig.type, passkeyConfig.decoyType) { mutableStateOf(false) }

    // Hardware Anti-Leak Shield: always enforce FLAG_SECURE while app lock screen is displayed
    GhostModeWindowEffect(
        enabled = true,
        token = "passkey_lock_screen",
    )

    val canSwitchToDecoyMode = passkeyConfig.hasDecoy &&
        passkeyConfig.decoyType != PasskeyType.NONE &&
        passkeyConfig.decoyType != passkeyConfig.type
    val displayedInputType = if (useAltInputMode && canSwitchToDecoyMode) {
        passkeyConfig.decoyType
    } else {
        passkeyConfig.type
    }

    fun triggerBiometric() {
        val activity = BiometricAuthHelper.findFragmentActivity(context)
        if (activity == null) {
            biometricError = "Unable to access biometric prompt on this screen."
            return
        }
        biometricError = null
        BiometricAuthHelper.authenticate(
            activity = activity,
            title = "Unlock Monogram",
            subtitle = "Verify with Face ID, fingerprint, or your phone lock for @$username",
            onSuccess = { onBiometricUnlocked() },
            onError = { msg -> biometricError = msg },
        )
    }

    LaunchedEffect(displayedInputType) {
        if (displayedInputType == PasskeyType.BIOMETRIC_DEVICE) {
            triggerBiometric()
        }
    }

    // Clear PIN draft when an error arrives so user can immediately retry
    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            pinDraft = ""
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.monogram_app_icon_1795875654436),
                contentDescription = stringResource(R.string.app_name),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, extendedColors.hairline, RoundedCornerShape(16.dp)),
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.passkey_locked_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = "@$username • ${displayedInputType.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(26.dp))

            when (displayedInputType) {
                PasskeyType.BIOMETRIC_DEVICE -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, extendedColors.hairline),
                        modifier = Modifier.size(84.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Face,
                                contentDescription = stringResource(R.string.passkey_type_biometric),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.passkey_biometric_prompt_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(20.dp))

                    Button(
                        onClick = { triggerBiometric() },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("passkey_biometric_unlock_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Face,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.passkey_unlock_biometric_cta))
                    }
                }

                PasskeyType.PATTERN -> {
                    Text(
                        text = stringResource(R.string.passkey_draw_pattern_unlock),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(18.dp))
                    PatternLockCanvas(
                        isError = !errorMessage.isNullOrBlank(),
                        onPatternCompleted = { nodes ->
                            if (AuthCrypto.validatePattern(nodes)) {
                                onVerifyLocalSecret(AuthCrypto.encodePattern(nodes))
                            } else {
                                onVerifyLocalSecret("")
                            }
                        },
                    )
                }

                PasskeyType.PIN -> {
                    Text(
                        text = stringResource(R.string.passkey_enter_pin_unlock),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))

                    // 6-slot tactile PIN indicator
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(6) { idx ->
                            val filled = idx < pinDraft.length
                            Box(
                                modifier = Modifier
                                    .size(if (filled) 13.dp else 10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(
                                                alpha = if (idx >= 4) 0.4f else 0.9f,
                                            )
                                        },
                                    ),
                            )
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    PasskeyNumericKeypad(
                        onDigit = { digit ->
                            if (pinDraft.length < 6) {
                                pinDraft += digit
                            }
                        },
                        onBackspace = {
                            if (pinDraft.isNotEmpty()) {
                                pinDraft = pinDraft.dropLast(1)
                            }
                        },
                    )

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = { onVerifyLocalSecret(pinDraft) },
                        enabled = pinDraft.length in 4..6,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("passkey_pin_unlock_button"),
                    ) {
                        Text(stringResource(R.string.passkey_unlock_cta))
                    }
                }

                PasskeyType.PASSWORD -> {
                    OutlinedTextField(
                        value = passwordDraft,
                        onValueChange = { passwordDraft = it.replace("\n", "").take(64) },
                        label = { Text(stringResource(R.string.passkey_password_label)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                modifier = Modifier.testTag("passkey_password_toggle_visibility"),
                            ) {
                                Icon(
                                    imageVector = if (passwordVisible) {
                                        Icons.Filled.VisibilityOff
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { onVerifyLocalSecret(passwordDraft) },
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("passkey_password_unlock_input"),
                    )

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = { onVerifyLocalSecret(passwordDraft) },
                        enabled = passwordDraft.length >= 4,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("passkey_password_unlock_button"),
                    ) {
                        Text(stringResource(R.string.passkey_unlock_cta))
                    }
                }

                PasskeyType.NONE -> Unit
            }

            val shownError = biometricError ?: errorMessage
            if (!shownError.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("passkey_lock_error"),
                ) {
                    Text(
                        text = shownError,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            if (canSwitchToDecoyMode) {
                TextButton(
                    onClick = {
                        pinDraft = ""
                        biometricError = null
                        useAltInputMode = !useAltInputMode
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("passkey_switch_input_mode_button"),
                ) {
                    val switchLabel = if (useAltInputMode) {
                        stringResource(R.string.passkey_switch_to_primary, passkeyConfig.type.label)
                    } else if (passkeyConfig.decoyType == PasskeyType.PIN) {
                        stringResource(R.string.passkey_switch_to_pin)
                    } else {
                        stringResource(R.string.passkey_switch_to_pattern)
                    }
                    Text(
                        text = switchLabel,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            TextButton(
                onClick = onFallbackLogout,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("passkey_fallback_logout_button"),
            ) {
                Text(
                    text = stringResource(R.string.passkey_use_account_password),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PasskeyNumericKeypad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("", "0", "DEL"),
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                row.forEach { key ->
                    when (key) {
                        "" -> Spacer(Modifier.size(64.dp))
                        "DEL" -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, extendedColors.hairline),
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onBackspace)
                                    .testTag("passkey_keypad_del"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = "Delete digit",
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                        else -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, extendedColors.hairline),
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .clickable { onDigit(key) }
                                    .testTag("passkey_keypad_$key"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
