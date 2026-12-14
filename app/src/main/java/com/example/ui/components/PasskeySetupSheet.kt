package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Pattern
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AuthCrypto
import com.example.domain.BiometricAuthHelper
import com.example.domain.BiometricCapability
import com.example.domain.PasskeyConfig
import com.example.domain.PasskeyType
import com.example.domain.UserSession
import com.example.ui.theme.LocalMonogramColors

private enum class PasskeySetupStep {
    OVERVIEW,
    ENROLL_PATTERN,
    ENROLL_PIN,
    ENROLL_PASSWORD,
    ENROLL_DECOY_PATTERN,
    ENROLL_DECOY_PIN,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasskeySetupSheet(
    username: String,
    passkeyConfig: PasskeyConfig,
    onSavePasskey: (PasskeyType, String) -> Unit,
    onToggleLockOnOpen: (Boolean) -> Unit,
    onLockAppNow: () -> Unit,
    onClearPasskey: () -> Unit,
    onDismiss: () -> Unit,
    savedAccounts: List<UserSession> = emptyList(),
    currentUserId: String = "",
    onSaveDecoyPasskey: (PasskeyType, String, String) -> Unit = { _, _, _ -> },
    onClearDecoyPasskey: () -> Unit = {},
) {
    val context = LocalContext.current
    val extendedColors = LocalMonogramColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val biometricCapability = remember(context) { BiometricAuthHelper.checkCapability(context) }

    var step by remember { mutableStateOf(PasskeySetupStep.OVERVIEW) }
    var statusError by remember { mutableStateOf<String?>(null) }

    // Pattern enrollment state
    var firstPattern by remember { mutableStateOf<List<Int>?>(null) }

    // PIN enrollment state
    var pinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }

    // Password enrollment state
    var passwordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    // Stealth Decoy state
    val alternateAccounts = remember(savedAccounts, currentUserId) {
        savedAccounts.filter { it.userId != currentUserId }
    }
    var selectedDecoyTargetId by remember(passkeyConfig.decoyTargetUserId, alternateAccounts) {
        mutableStateOf(
            passkeyConfig.decoyTargetUserId.takeIf { id ->
                id.isBlank() || alternateAccounts.any { it.userId == id }
            } ?: alternateAccounts.firstOrNull()?.userId.orEmpty(),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (step != PasskeySetupStep.OVERVIEW) {
                    IconButton(
                        onClick = {
                            step = PasskeySetupStep.OVERVIEW
                            firstPattern = null
                            statusError = null
                        },
                        modifier = Modifier.testTag("passkey_setup_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back_cd),
                        )
                    }
                }
                Text(
                    text = when (step) {
                        PasskeySetupStep.OVERVIEW -> stringResource(R.string.passkey_title)
                        PasskeySetupStep.ENROLL_PATTERN -> stringResource(R.string.passkey_setup_pattern_title)
                        PasskeySetupStep.ENROLL_PIN -> stringResource(R.string.passkey_setup_pin_title)
                        PasskeySetupStep.ENROLL_PASSWORD -> stringResource(R.string.passkey_setup_password_title)
                        PasskeySetupStep.ENROLL_DECOY_PATTERN -> stringResource(R.string.stealth_decoy_pattern_title)
                        PasskeySetupStep.ENROLL_DECOY_PIN -> stringResource(R.string.stealth_decoy_pin_title)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("passkey_setup_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            when (step) {
                PasskeySetupStep.OVERVIEW -> {
                    // Current Passkey Status Card
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (passkeyConfig.isEnabled) {
                                extendedColors.closeFriendsGreen.copy(alpha = 0.55f)
                            } else {
                                extendedColors.hairline
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = if (passkeyConfig.isEnabled) {
                                        extendedColors.closeFriendsGreen
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (passkeyConfig.isEnabled) {
                                            "Active: ${passkeyConfig.type.label}"
                                        } else {
                                            stringResource(R.string.passkey_status_off)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = stringResource(R.string.passkey_overview_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (passkeyConfig.isEnabled) {
                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider(color = extendedColors.hairline)
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stringResource(R.string.passkey_lock_on_open),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = passkeyConfig.lockOnOpen,
                                        onCheckedChange = onToggleLockOnOpen,
                                        modifier = Modifier.testTag("passkey_lock_on_open_switch"),
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onDismiss()
                                            onLockAppNow()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("passkey_lock_now_button"),
                                    ) {
                                        Text(stringResource(R.string.passkey_lock_now_cta))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            statusError = null
                                            onClearPasskey()
                                        },
                                        border = BorderStroke(1.dp, extendedColors.likeCrimson.copy(alpha = 0.7f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = extendedColors.likeCrimson,
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("passkey_remove_button"),
                                    ) {
                                        Text(stringResource(R.string.passkey_remove_cta))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.passkey_choose_method),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )

                    // 1. Mobile Face ID / Fingerprint / Phone Lock
                    PasskeyMethodCard(
                        icon = Icons.Filled.Face,
                        title = stringResource(R.string.passkey_type_biometric),
                        subtitle = when (biometricCapability) {
                            BiometricCapability.AVAILABLE ->
                                stringResource(R.string.passkey_type_biometric_sub)
                            BiometricCapability.NOT_ENROLLED ->
                                "Set up Face ID, fingerprint, or screen lock in phone Settings first"
                            BiometricCapability.UNAVAILABLE ->
                                "Unavailable on this device — use Pattern, PIN, or Password below"
                        },
                        selected = passkeyConfig.type == PasskeyType.BIOMETRIC_DEVICE,
                        testTag = "passkey_option_biometric",
                        onClick = {
                            val activity = BiometricAuthHelper.findFragmentActivity(context)
                            if (activity == null) {
                                statusError = "Cannot start biometric prompt right now."
                                return@PasskeyMethodCard
                            }
                            statusError = null
                            BiometricAuthHelper.authenticate(
                                activity = activity,
                                title = "Enable Face ID / Device Lock",
                                subtitle = "Confirm your phone's Face ID, fingerprint, or screen lock to protect @$username",
                                onSuccess = {
                                    onSavePasskey(PasskeyType.BIOMETRIC_DEVICE, "")
                                },
                                onError = { msg -> statusError = msg },
                            )
                        },
                    )

                    Spacer(Modifier.height(10.dp))

                    // 2. Pattern Lock
                    PasskeyMethodCard(
                        icon = Icons.Filled.Pattern,
                        title = stringResource(R.string.passkey_type_pattern),
                        subtitle = stringResource(R.string.passkey_type_pattern_sub),
                        selected = passkeyConfig.type == PasskeyType.PATTERN,
                        testTag = "passkey_option_pattern",
                        onClick = {
                            firstPattern = null
                            statusError = null
                            step = PasskeySetupStep.ENROLL_PATTERN
                        },
                    )

                    Spacer(Modifier.height(10.dp))

                    // 3. Passkey PIN
                    PasskeyMethodCard(
                        icon = Icons.Filled.Pin,
                        title = stringResource(R.string.passkey_type_pin),
                        subtitle = stringResource(R.string.passkey_type_pin_sub),
                        selected = passkeyConfig.type == PasskeyType.PIN,
                        testTag = "passkey_option_pin",
                        onClick = {
                            pinInput = ""
                            confirmPinInput = ""
                            statusError = null
                            step = PasskeySetupStep.ENROLL_PIN
                        },
                    )

                    Spacer(Modifier.height(10.dp))

                    // 4. Passkey Password
                    PasskeyMethodCard(
                        icon = Icons.Filled.Password,
                        title = stringResource(R.string.passkey_type_password),
                        subtitle = stringResource(R.string.passkey_type_password_sub),
                        selected = passkeyConfig.type == PasskeyType.PASSWORD,
                        testTag = "passkey_option_password",
                        onClick = {
                            passwordInput = ""
                            confirmPasswordInput = ""
                            passwordVisible = false
                            statusError = null
                            step = PasskeySetupStep.ENROLL_PASSWORD
                        },
                    )

                    if (passkeyConfig.type == PasskeyType.PATTERN || passkeyConfig.type == PasskeyType.PIN) {
                        Spacer(Modifier.height(18.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (passkeyConfig.hasDecoy) {
                                    Color(0xFF38BDF8).copy(alpha = 0.65f)
                                } else {
                                    extendedColors.hairline
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("passkey_decoy_card"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = if (passkeyConfig.hasDecoy) {
                                            Color(0xFF38BDF8)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.stealth_decoy_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        val decoyTargetLabel = alternateAccounts
                                            .firstOrNull { it.userId == passkeyConfig.decoyTargetUserId }
                                            ?.let { "@${it.username}" }
                                            ?: stringResource(R.string.stealth_decoy_clean_mode)
                                        Text(
                                            text = if (passkeyConfig.hasDecoy) {
                                                stringResource(
                                                    R.string.stealth_decoy_active_sub,
                                                    passkeyConfig.decoyType.label,
                                                    decoyTargetLabel,
                                                )
                                            } else {
                                                stringResource(R.string.stealth_decoy_subtitle)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.stealth_decoy_target_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    FilterChip(
                                        selected = selectedDecoyTargetId.isBlank(),
                                        onClick = { selectedDecoyTargetId = "" },
                                        label = { Text(stringResource(R.string.stealth_decoy_clean_mode)) },
                                        modifier = Modifier.testTag("decoy_target_clean"),
                                    )
                                    alternateAccounts.take(2).forEach { acct ->
                                        FilterChip(
                                            selected = selectedDecoyTargetId == acct.userId,
                                            onClick = { selectedDecoyTargetId = acct.userId },
                                            label = { Text("@${acct.username}") },
                                            modifier = Modifier.testTag("decoy_target_${acct.username}"),
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Button(
                                        onClick = {
                                            statusError = null
                                            firstPattern = null
                                            pinInput = ""
                                            confirmPinInput = ""
                                            step = if (passkeyConfig.type == PasskeyType.PATTERN) {
                                                PasskeySetupStep.ENROLL_DECOY_PATTERN
                                            } else {
                                                PasskeySetupStep.ENROLL_DECOY_PIN
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("passkey_set_decoy_button"),
                                    ) {
                                        Text(
                                            text = if (passkeyConfig.type == PasskeyType.PATTERN) {
                                                stringResource(R.string.stealth_decoy_set_pattern)
                                            } else {
                                                stringResource(R.string.stealth_decoy_set_pin)
                                            },
                                        )
                                    }
                                    if (passkeyConfig.hasDecoy) {
                                        OutlinedButton(
                                            onClick = {
                                                statusError = null
                                                onClearDecoyPasskey()
                                            },
                                            border = BorderStroke(1.dp, extendedColors.likeCrimson.copy(alpha = 0.7f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = extendedColors.likeCrimson,
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("passkey_clear_decoy_button"),
                                        ) {
                                            Text(stringResource(R.string.stealth_decoy_clear))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PasskeySetupStep.ENROLL_PATTERN -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (firstPattern == null) {
                                stringResource(R.string.passkey_pattern_step1)
                            } else {
                                stringResource(R.string.passkey_pattern_step2)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        PatternLockCanvas(
                            isError = !statusError.isNullOrBlank(),
                            onPatternCompleted = { nodes ->
                                if (!AuthCrypto.validatePattern(nodes)) {
                                    statusError = "Connect at least 4 dots to create a secure pattern."
                                    return@PatternLockCanvas
                                }
                                val initial = firstPattern
                                if (initial == null) {
                                    firstPattern = nodes
                                    statusError = null
                                } else if (initial == nodes) {
                                    statusError = null
                                    onSavePasskey(PasskeyType.PATTERN, AuthCrypto.encodePattern(nodes))
                                    step = PasskeySetupStep.OVERVIEW
                                } else {
                                    statusError = "Patterns didn't match. Draw your new pattern again."
                                    firstPattern = null
                                }
                            },
                        )
                    }
                }

                PasskeySetupStep.ENROLL_PIN -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.passkey_pin_helper),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                pinInput = it.filter { ch -> ch.isDigit() }.take(6)
                                statusError = null
                            },
                            label = { Text(stringResource(R.string.passkey_pin_new_label)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("passkey_enroll_pin_input"),
                        )
                        OutlinedTextField(
                            value = confirmPinInput,
                            onValueChange = {
                                confirmPinInput = it.filter { ch -> ch.isDigit() }.take(6)
                                statusError = null
                            },
                            label = { Text(stringResource(R.string.passkey_pin_confirm_label)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("passkey_enroll_pin_confirm"),
                        )
                        Button(
                            onClick = {
                                when {
                                    !AuthCrypto.validatePasskeyPin(pinInput) ->
                                        statusError = "Enter a 4 to 6 digit numeric PIN."
                                    pinInput != confirmPinInput ->
                                        statusError = "PINs do not match."
                                    else -> {
                                        statusError = null
                                        onSavePasskey(PasskeyType.PIN, pinInput)
                                        step = PasskeySetupStep.OVERVIEW
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("passkey_enroll_pin_save"),
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }
                }

                PasskeySetupStep.ENROLL_PASSWORD -> {
                    val report = remember(passwordInput, username) {
                        AuthCrypto.evaluatePasswordStrength(passwordInput, username)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = {
                                passwordInput = it.replace("\n", "").take(64)
                                statusError = null
                            },
                            label = { Text(stringResource(R.string.passkey_password_new_label)) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier.testTag("passkey_enroll_password_visibility"),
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
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("passkey_enroll_password_input"),
                        )

                        PasswordStrengthMeter(report = report)

                        OutlinedTextField(
                            value = confirmPasswordInput,
                            onValueChange = {
                                confirmPasswordInput = it.replace("\n", "").take(64)
                                statusError = null
                            },
                            label = { Text(stringResource(R.string.change_password_confirm_label)) },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("passkey_enroll_password_confirm"),
                        )

                        Button(
                            onClick = {
                                val err = AuthCrypto.validateNewPassword(passwordInput, username)
                                when {
                                    err != null -> statusError = err
                                    passwordInput != confirmPasswordInput -> statusError = "Passwords do not match."
                                    else -> {
                                        statusError = null
                                        onSavePasskey(PasskeyType.PASSWORD, passwordInput)
                                        step = PasskeySetupStep.OVERVIEW
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("passkey_enroll_password_save"),
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }
                }

                PasskeySetupStep.ENROLL_DECOY_PATTERN -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (firstPattern == null) {
                                stringResource(R.string.stealth_decoy_pattern_step1)
                            } else {
                                stringResource(R.string.stealth_decoy_pattern_step2)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        PatternLockCanvas(
                            isError = !statusError.isNullOrBlank(),
                            onPatternCompleted = { nodes ->
                                if (!AuthCrypto.validatePattern(nodes)) {
                                    statusError = "Connect at least 4 dots for your decoy pattern."
                                    return@PatternLockCanvas
                                }
                                val encoded = AuthCrypto.encodePattern(nodes)
                                if (passkeyConfig.type == PasskeyType.PATTERN &&
                                    AuthCrypto.verifyPasskeyDigest(
                                        userId = passkeyConfig.boundUserId,
                                        type = PasskeyType.PATTERN,
                                        candidateSecret = encoded,
                                        storedDigestHex = passkeyConfig.digestHash,
                                    )
                                ) {
                                    statusError = "Decoy pattern must be different from your main pattern."
                                    firstPattern = null
                                    return@PatternLockCanvas
                                }
                                val initial = firstPattern
                                if (initial == null) {
                                    firstPattern = nodes
                                    statusError = null
                                } else if (initial == nodes) {
                                    statusError = null
                                    onSaveDecoyPasskey(PasskeyType.PATTERN, encoded, selectedDecoyTargetId)
                                    step = PasskeySetupStep.OVERVIEW
                                } else {
                                    statusError = "Decoy patterns didn't match. Draw it again."
                                    firstPattern = null
                                }
                            },
                        )
                    }
                }

                PasskeySetupStep.ENROLL_DECOY_PIN -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.stealth_decoy_pin_helper),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                pinInput = it.filter { ch -> ch.isDigit() }.take(6)
                                statusError = null
                            },
                            label = { Text(stringResource(R.string.stealth_decoy_pin_new_label)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("decoy_enroll_pin_input"),
                        )
                        OutlinedTextField(
                            value = confirmPinInput,
                            onValueChange = {
                                confirmPinInput = it.filter { ch -> ch.isDigit() }.take(6)
                                statusError = null
                            },
                            label = { Text(stringResource(R.string.passkey_pin_confirm_label)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("decoy_enroll_pin_confirm"),
                        )
                        Button(
                            onClick = {
                                when {
                                    !AuthCrypto.validatePasskeyPin(pinInput) ->
                                        statusError = "Enter a 4 to 6 digit decoy PIN."
                                    passkeyConfig.type == PasskeyType.PIN &&
                                        AuthCrypto.verifyPasskeyDigest(
                                            userId = passkeyConfig.boundUserId,
                                            type = PasskeyType.PIN,
                                            candidateSecret = pinInput,
                                            storedDigestHex = passkeyConfig.digestHash,
                                        ) ->
                                        statusError = "Decoy PIN must be different from your main PIN."
                                    pinInput != confirmPinInput ->
                                        statusError = "Decoy PINs do not match."
                                    else -> {
                                        statusError = null
                                        onSaveDecoyPasskey(PasskeyType.PIN, pinInput, selectedDecoyTargetId)
                                        step = PasskeySetupStep.OVERVIEW
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("decoy_enroll_pin_save"),
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }
                }
            }

            if (!statusError.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = statusError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PasskeyMethodCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) extendedColors.closeFriendsGreen.copy(alpha = 0.7f) else extendedColors.hairline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CircleShape,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Active passkey",
                    tint = extendedColors.closeFriendsGreen,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
