package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.AuthCrypto
import com.example.domain.PasswordStrengthLevel
import com.example.domain.PasswordStrengthReport
import com.example.domain.ThemeMode
import com.example.domain.UserSession
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.MonogramGlassButton
import com.example.ui.components.MonogramGlassCard
import com.example.ui.components.ProfileGlassCard
import com.example.ui.components.ProfileGlassPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.AuthFormState
import com.example.ui.viewmodel.AuthMode

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    formState: AuthFormState,
    onModeChange: (AuthMode) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPinChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onOpenDeveloperVault: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: (() -> Unit)? = null,
    isAddingAccount: Boolean = false,
    onCancelAddAccount: (() -> Unit)? = null,
    savedAccounts: List<UserSession> = emptyList(),
    onQuickSwitchAccount: ((String) -> Unit)? = null,
    onRemoveSavedAccount: ((String) -> Unit)? = null,
    onFounderCodeChange: (String) -> Unit = {},
) {
    if (isAddingAccount && onCancelAddAccount != null) {
        BackHandler(onBack = onCancelAddAccount)
    }

    val isLight = themeMode == ThemeMode.LIGHT
    var passwordVisible by remember { mutableStateOf(false) }
    var usernameFocused by remember { mutableStateOf(false) }
    var passwordFocused by remember { mutableStateOf(false) }

    val strengthReport = remember(formState.pinInput, formState.usernameInput) {
        AuthCrypto.evaluatePasswordStrength(formState.pinInput, formState.usernameInput)
    }

    val usernameStatus = remember(formState.usernameInput) {
        AuthCrypto.validateUsername(formState.usernameInput)
    }

    val mainInk = if (isLight) Color(0xFF0E1015) else PureWhite
    val subInk = if (isLight) Color(0xFF0E1015).copy(alpha = 0.58f) else PureWhite.copy(alpha = 0.55f)
    val mutedInk = if (isLight) Color(0xFF0E1015).copy(alpha = 0.48f) else PureWhite.copy(alpha = 0.45f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding(),
    ) {
        // Centered Mobile Auth Stage
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 432.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 56.dp),
            ) {
                // Monogram Genesis Live Status Badge
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isLight) Color(0xFF0E1015).copy(alpha = 0.05f) else PureWhite.copy(alpha = 0.07f),
                    border = BorderStroke(
                        1.dp,
                        if (isLight) Color(0xFF0E1015).copy(alpha = 0.12f) else PureWhite.copy(alpha = 0.16f),
                    ),
                    modifier = Modifier.testTag("auth_genesis_badge"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF34D399)),
                        )
                        Text(
                            text = stringResource(R.string.genesis_badge),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = mainInk.copy(alpha = 0.85f),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Glowing Floating Liquid-Glass Orb Emblem (long-press opens Developer Vault)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(
                            androidx.compose.ui.graphics.Brush.radialGradient(
                                colors = listOf(
                                    PureWhite.copy(alpha = if (isLight) 0.35f else 0.16f),
                                    Color(0xFF38BDF8).copy(alpha = if (isLight) 0.14f else 0.10f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .border(
                            width = 1.dp,
                            brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                colors = listOf(
                                    PureWhite.copy(alpha = if (isLight) 0.85f else 0.42f),
                                    Color(0xFF38BDF8).copy(alpha = 0.25f),
                                    PureWhite.copy(alpha = 0.12f),
                                ),
                            ),
                            shape = CircleShape,
                        )
                        .combinedClickable(
                            onClick = {},
                            onLongClick = onOpenDeveloperVault,
                        )
                        .testTag("auth_brand_emblem"),
                ) {
                    ApertureMonogramLogo(
                        color = mainInk,
                        modifier = Modifier.size(34.dp),
                    )
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = if (formState.mode == AuthMode.CLAIM && !isAddingAccount) {
                        stringResource(R.string.genesis_headline)
                    } else {
                        stringResource(R.string.app_name)
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp,
                    color = mainInk,
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = stringResource(
                        if (isAddingAccount) R.string.accounts_add_screen_tagline else R.string.app_tagline,
                    ),
                    fontSize = 12.5.sp,
                    color = subInk,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(22.dp))

                // Main 3D Clear Liquid Glass Auth Card
                ProfileGlassCard(
                    cornerRadius = 30.dp,
                    thickMul = 1.18f,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                    ) {
                        // Segmented Pill Switcher: Claim Username | Log In
                        ProfileGlassCard(
                            cornerRadius = 999.dp,
                            thickMul = 0.85f,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(6.dp),
                            ) {
                                ProfileGlassPill(
                                    activeBright = formState.mode == AuthMode.CLAIM,
                                    onClick = { onModeChange(AuthMode.CLAIM) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .testTag("auth_tab_claim"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.auth_tab_claim),
                                        fontSize = 13.sp,
                                        fontWeight = if (formState.mode == AuthMode.CLAIM) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Medium
                                        },
                                        maxLines = 1,
                                    )
                                }

                                ProfileGlassPill(
                                    activeBright = formState.mode == AuthMode.LOGIN,
                                    onClick = { onModeChange(AuthMode.LOGIN) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .testTag("auth_tab_login"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.auth_tab_login),
                                        fontSize = 13.sp,
                                        fontWeight = if (formState.mode == AuthMode.LOGIN) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Medium
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        // Username Input Group
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                        ) {
                            AuthGlassFieldContainer(
                                isLight = isLight,
                                focused = usernameFocused,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AlternateEmail,
                                    contentDescription = null,
                                    tint = mutedInk,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (formState.usernameInput.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.auth_username_label),
                                            fontSize = 14.sp,
                                            color = mutedInk,
                                        )
                                    }
                                    BasicTextField(
                                        value = formState.usernameInput,
                                        onValueChange = onUsernameChange,
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 14.sp,
                                            color = mainInk,
                                        ),
                                        cursorBrush = SolidColor(mainInk),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Ascii,
                                            imeAction = ImeAction.Next,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { usernameFocused = it.isFocused }
                                            .testTag("auth_username_input"),
                                    )
                                }
                                if (formState.usernameInput.isNotBlank()) {
                                    Spacer(Modifier.width(8.dp))
                                    val valid = usernameStatus == AuthCrypto.UsernameStatus.VALID
                                    Text(
                                        text = when {
                                            valid && formState.mode == AuthMode.CLAIM -> "Available"
                                            valid -> "Valid"
                                            else -> "Invalid"
                                        },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        color = if (valid) Color(0xFF10B981) else Color(0xFFF43F5E),
                                    )
                                }
                            }

                            val preview = formState.normalizedPreview
                            Text(
                                text = if (preview.isNotEmpty()) {
                                    "Normalized handle: @$preview"
                                } else {
                                    stringResource(R.string.auth_username_helper)
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                color = mutedInk,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )

                            if (formState.mode == AuthMode.CLAIM && formState.usernameInput.isEmpty()) {
                                FlowRow(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.genesis_suggestions_label),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = mutedInk,
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                    )
                                    listOf("alex_studio", "monogram_3d", "pixel_glass").forEach { suggestion ->
                                        ProfileGlassPill(
                                            onClick = { onUsernameChange(suggestion) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("auth_handle_suggestion_$suggestion"),
                                        ) {
                                            Text(
                                                text = "@$suggestion",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }

                            if (formState.isRareShortHandle) {
                                val rareShape = RoundedCornerShape(14.dp)
                                val rareAccent = Color(0xFF38BDF8)
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                        .clip(rareShape)
                                        .background(
                                            if (isLight) rareAccent.copy(alpha = 0.08f) else rareAccent.copy(alpha = 0.12f),
                                        )
                                        .border(1.dp, rareAccent.copy(alpha = 0.35f), rareShape)
                                        .padding(12.dp)
                                        .testTag("auth_rare_handle_card"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = null,
                                                tint = rareAccent,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.founder_rare_handle_title),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = mainInk,
                                            )
                                        }
                                        Text(
                                            text = if (formState.hasValidFounderCode) {
                                                "FAST-TRACK"
                                            } else {
                                                "QUEUE #${formState.liveQueuePosition}"
                                            },
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (formState.hasValidFounderCode) Color(0xFF10B981) else rareAccent,
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.founder_rare_handle_body),
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        color = subInk,
                                    )
                                    AuthGlassFieldContainer(
                                        isLight = isLight,
                                        focused = formState.hasValidFounderCode,
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.CenterStart,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            if (formState.founderCodeInput.isEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.founder_code_hint),
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 12.5.sp,
                                                    color = mutedInk,
                                                )
                                            }
                                            BasicTextField(
                                                value = formState.founderCodeInput,
                                                onValueChange = onFounderCodeChange,
                                                singleLine = true,
                                                textStyle = TextStyle(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = mainInk,
                                                ),
                                                cursorBrush = SolidColor(mainInk),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("auth_founder_code_input"),
                                            )
                                        }
                                        if (formState.hasValidFounderCode) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = Color(0xFF10B981),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Password Input Group
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            AuthGlassFieldContainer(
                                isLight = isLight,
                                focused = passwordFocused,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = mutedInk,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (formState.pinInput.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.auth_pin_label),
                                            fontSize = 14.sp,
                                            color = mutedInk,
                                        )
                                    }
                                    BasicTextField(
                                        value = formState.pinInput,
                                        onValueChange = onPinChange,
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 14.sp,
                                            color = mainInk,
                                        ),
                                        cursorBrush = SolidColor(mainInk),
                                        visualTransformation = if (passwordVisible) {
                                            VisualTransformation.None
                                        } else {
                                            PasswordVisualTransformation()
                                        },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = ImeAction.Done,
                                        ),
                                        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { passwordFocused = it.isFocused }
                                            .testTag("auth_pin_input"),
                                    )
                                }
                                IconButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("auth_password_visibility_button"),
                                ) {
                                    Icon(
                                        imageVector = if (passwordVisible) {
                                            Icons.Filled.VisibilityOff
                                        } else {
                                            Icons.Filled.Visibility
                                        },
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                        tint = subInk,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            Text(
                                text = stringResource(
                                    if (formState.mode == AuthMode.CLAIM) {
                                        R.string.auth_pin_helper
                                    } else {
                                        R.string.auth_login_password_helper
                                    },
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                lineHeight = 14.5.sp,
                                color = mutedInk,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }

                        // Live Password Strength Box (Claim Username Mode)
                        if (formState.mode == AuthMode.CLAIM) {
                            AuthStrengthRecessedBox(
                                report = strengthReport,
                                isLight = isLight,
                            )
                        }

                        if (!formState.errorMessage.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_error_banner"),
                            ) {
                                Text(
                                    text = formState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }

                        // Primary Rounded-Full Submit CTA
                        ProfileGlassPill(
                            activeBright = true,
                            enabled = !formState.isSubmitting,
                            onClick = onSubmit,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                                .height(50.dp)
                                .testTag("auth_submit_button"),
                        ) {
                            if (formState.isSubmitting) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = if (isLight) PureWhite else Color(0xFF090A0F),
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Text(
                                    text = when {
                                        formState.mode == AuthMode.CLAIM && formState.isRareShortHandle && formState.hasValidFounderCode ->
                                            "Claim Rare Handle + Founder Ring"
                                        formState.mode == AuthMode.CLAIM && formState.isRareShortHandle ->
                                            "Join Queue (#${formState.liveQueuePosition}) & Claim"
                                        formState.mode == AuthMode.CLAIM ->
                                            stringResource(R.string.auth_claim_cta)
                                        else ->
                                            stringResource(R.string.auth_login_cta)
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                if (!isAddingAccount && savedAccounts.isNotEmpty() && onQuickSwitchAccount != null) {
                    Spacer(Modifier.height(18.dp))
                    ProfileGlassCard(
                        cornerRadius = 24.dp,
                        thickMul = 0.95f,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.accounts_saved_section_label),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = mutedInk,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            savedAccounts.forEach { saved ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onQuickSwitchAccount(saved.userId) }
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .testTag("auth_saved_account_${saved.username}"),
                                ) {
                                    MonogramAvatar(
                                        username = saved.username,
                                        avatarUrl = saved.avatarUrl,
                                        size = 36.dp,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "@${saved.username}",
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = mainInk,
                                        )
                                        Text(
                                            text = stringResource(R.string.accounts_tap_to_switch),
                                            fontSize = 11.sp,
                                            color = subInk,
                                        )
                                    }
                                    if (onRemoveSavedAccount != null) {
                                        IconButton(
                                            onClick = { onRemoveSavedAccount(saved.userId) },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("auth_remove_saved_${saved.username}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = stringResource(R.string.accounts_remove_cd, saved.username),
                                                tint = mutedInk,
                                                modifier = Modifier.size(16.dp),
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

        // Top-Left Back / Cancel Pill when adding another account from an active session
        if (isAddingAccount && onCancelAddAccount != null) {
            ProfileGlassPill(
                onClick = onCancelAddAccount,
                contentPadding = PaddingValues(horizontal = 13.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 14.dp, start = 16.dp)
                    .height(36.dp)
                    .testTag("auth_cancel_add_account_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back_cd),
                    tint = mainInk,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.accounts_cancel_add),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = mainInk,
                )
            }
        }

        // Top-Right White / AMOLED Theme Toggle Pill
        if (onToggleTheme != null) {
            ProfileGlassPill(
                onClick = onToggleTheme,
                contentPadding = PaddingValues(horizontal = 13.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 16.dp)
                    .height(36.dp)
                    .testTag("auth_theme_toggle_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isLight) Color(0xFF0E1015) else PureWhite)
                        .border(
                            width = 0.75.dp,
                            color = if (isLight) PureWhite.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.25f),
                            shape = CircleShape,
                        ),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = if (isLight) {
                        stringResource(R.string.theme_pill_amoled)
                    } else {
                        stringResource(R.string.theme_pill_white)
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = mainInk,
                )
            }
        }
    }
}

@Composable
private fun AuthGlassFieldContainer(
    isLight: Boolean,
    focused: Boolean,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val bgColor = when {
        isLight && focused -> Color(0xFF0E1015).copy(alpha = 0.055f)
        isLight -> Color(0xFF0E1015).copy(alpha = 0.035f)
        focused -> PureWhite.copy(alpha = 0.06f)
        else -> PureWhite.copy(alpha = 0.032f)
    }
    val borderColor = when {
        isLight && focused -> Color(0xFF0E1015).copy(alpha = 0.36f)
        isLight -> Color(0xFF0E1015).copy(alpha = 0.12f)
        focused -> PureWhite.copy(alpha = 0.38f)
        else -> PureWhite.copy(alpha = 0.11f)
    }
    val shape = RoundedCornerShape(14.dp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 14.dp),
        content = content,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuthStrengthRecessedBox(
    report: PasswordStrengthReport,
    isLight: Boolean,
) {
    val boxBg = if (isLight) Color(0xFF0E1015).copy(alpha = 0.04f) else Color(0x9E05050C)
    val boxBorder = if (isLight) Color(0xFF0E1015).copy(alpha = 0.10f) else PureWhite.copy(alpha = 0.08f)
    val subInk = if (isLight) Color(0xFF0E1015).copy(alpha = 0.70f) else PureWhite.copy(alpha = 0.70f)
    val mutedInk = if (isLight) Color(0xFF0E1015).copy(alpha = 0.50f) else PureWhite.copy(alpha = 0.50f)
    val inactiveSegColor = if (isLight) Color(0xFF0E1015).copy(alpha = 0.12f) else PureWhite.copy(alpha = 0.12f)

    val activeSegments = when (report.level) {
        PasswordStrengthLevel.EMPTY -> 0
        PasswordStrengthLevel.WEAK -> 1
        PasswordStrengthLevel.FAIR -> 2
        PasswordStrengthLevel.STRONG -> 3
        PasswordStrengthLevel.VERY_STRONG -> 4
    }

    val activeColor by animateColorAsState(
        targetValue = when (report.level) {
            PasswordStrengthLevel.EMPTY -> inactiveSegColor
            PasswordStrengthLevel.WEAK -> Color(0xFFEF4444)
            PasswordStrengthLevel.FAIR -> Color(0xFFF59E0B)
            PasswordStrengthLevel.STRONG -> Color(0xFFEAB308)
            PasswordStrengthLevel.VERY_STRONG -> Color(0xFF10B981)
        },
        label = "authStrengthAccent",
    )

    val statusText = when (report.level) {
        PasswordStrengthLevel.EMPTY -> ""
        PasswordStrengthLevel.WEAK -> "Weak"
        PasswordStrengthLevel.FAIR -> "Fair"
        PasswordStrengthLevel.STRONG -> "Strong"
        PasswordStrengthLevel.VERY_STRONG -> "Vault"
    }

    val shape = RoundedCornerShape(16.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(boxBg)
            .border(1.dp, boxBorder, shape)
            .padding(14.dp)
            .testTag("password_strength_meter"),
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Password strength",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = subInk,
            )
            if (statusText.isNotEmpty()) {
                Text(
                    text = statusText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    color = activeColor,
                    modifier = Modifier.testTag("password_strength_score"),
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            repeat(4) { idx ->
                val filled = idx < activeSegments
                val barColor by animateColorAsState(
                    targetValue = if (filled) activeColor else inactiveSegColor,
                    label = "authSeg_$idx",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(barColor),
                )
            }
        }

        Text(
            text = "Use 8+ characters mixing letters, numbers, and symbols.",
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = mutedInk,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            AuthStrengthChip(label = "8+ chars", met = report.hasMinLength, isLight = isLight)
            AuthStrengthChip(label = "a-z", met = report.hasLowercase, isLight = isLight)
            AuthStrengthChip(label = "A-Z", met = report.hasUppercase, isLight = isLight)
            AuthStrengthChip(label = "0-9", met = report.hasDigit, isLight = isLight)
            AuthStrengthChip(label = "!@#", met = report.hasSymbol, isLight = isLight)
        }
    }
}

@Composable
private fun AuthStrengthChip(
    label: String,
    met: Boolean,
    isLight: Boolean,
) {
    val bgColor = when {
        met && isLight -> Color(0xFF10B981).copy(alpha = 0.14f)
        met -> Color(0xFF34D399).copy(alpha = 0.14f)
        isLight -> Color(0xFF0E1015).copy(alpha = 0.045f)
        else -> PureWhite.copy(alpha = 0.045f)
    }
    val borderColor = when {
        met && isLight -> Color(0xFF10B981).copy(alpha = 0.42f)
        met -> Color(0xFF34D399).copy(alpha = 0.45f)
        isLight -> Color(0xFF0E1015).copy(alpha = 0.10f)
        else -> PureWhite.copy(alpha = 0.10f)
    }
    val fgColor = when {
        met && isLight -> Color(0xFF059669)
        met -> Color(0xFF6EE7B7)
        isLight -> Color(0xFF0E1015).copy(alpha = 0.62f)
        else -> PureWhite.copy(alpha = 0.58f)
    }
    val shape = RoundedCornerShape(9.dp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Icon(
            imageVector = if (met) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            color = fgColor,
        )
    }
}

/**
 * Geometric Aperture Monogram Logo matching the vector emblem in `Paste_December_07__2026_-_6_48PM`.
 */
@Composable
private fun ApertureMonogramLogo(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 40f
        val sy = size.height / 40f

        drawRoundRect(
            color = color.copy(alpha = 0.72f),
            topLeft = Offset(4f * sx, 4f * sy),
            size = Size(32f * sx, 32f * sy),
            cornerRadius = CornerRadius(3f * sx, 3f * sy),
            style = Stroke(width = 1.2f * sx),
        )

        val pentagon1 = Path().apply {
            moveTo(20f * sx, 4f * sy)
            lineTo(36f * sx, 15f * sy)
            lineTo(28f * sx, 36f * sy)
            lineTo(12f * sx, 36f * sy)
            lineTo(4f * sx, 15f * sy)
            close()
        }
        drawPath(
            path = pentagon1,
            color = color.copy(alpha = 0.42f),
            style = Stroke(width = 0.85f * sx),
        )

        val pentagon2 = Path().apply {
            moveTo(20f * sx, 36f * sy)
            lineTo(4f * sx, 25f * sy)
            lineTo(12f * sx, 4f * sy)
            lineTo(28f * sx, 4f * sy)
            lineTo(36f * sx, 25f * sy)
            close()
        }
        drawPath(
            path = pentagon2,
            color = color.copy(alpha = 0.28f),
            style = Stroke(width = 0.85f * sx),
        )

        val monogramM = Path().apply {
            moveTo(10.5f * sx, 29f * sy)
            lineTo(10.5f * sx, 11f * sy)
            lineTo(14.4f * sx, 11f * sy)
            lineTo(20f * sx, 19.4f * sy)
            lineTo(25.6f * sx, 11f * sy)
            lineTo(29.5f * sx, 11f * sy)
            lineTo(29.5f * sx, 29f * sy)
            lineTo(26.2f * sx, 29f * sy)
            lineTo(26.2f * sx, 16.6f * sy)
            lineTo(20f * sx, 25.2f * sy)
            lineTo(13.8f * sx, 16.6f * sy)
            lineTo(13.8f * sx, 29f * sy)
            close()
        }
        drawPath(
            path = monogramM,
            color = color,
            style = Stroke(
                width = 1.5f * sx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun SetupRequiredScreen(
    onRecheck: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
    ) {
        MonogramGlassCard(
            elevated = true,
            shape = RoundedCornerShape(34.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.setup_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.setup_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Text(
                            text = "1. Open AI Studio Secrets panel",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = "2. Set SUPABASE_URL & SUPABASE_ANON_KEY",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = "3. Run supabase_schema.sql in Supabase SQL Editor",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                MonogramGlassButton(
                    onClick = onRecheck,
                    activeBright = true,
                    cornerRadius = 999.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("setup_recheck_button"),
                ) {
                    Text(
                        text = stringResource(R.string.setup_retry),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
