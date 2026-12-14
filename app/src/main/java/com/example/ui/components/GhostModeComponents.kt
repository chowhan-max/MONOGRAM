package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import com.example.R
import com.example.data.GhostWindowSecureGuard
import com.example.domain.DecoyStarterCard
import com.example.domain.DecoyVaultDefaults
import com.example.domain.GhostShieldStats
import com.example.domain.ThemeMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Enforces hardware-level Android Window FLAG_SECURE (blocking screenshots, screen recording,
 * and Recents preview) plus Android 14+ OS screen-capture detection while [enabled] is true.
 */
@Composable
fun GhostModeWindowEffect(
    enabled: Boolean,
    token: String,
    onCaptureAttemptDetected: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window

    DisposableEffect(enabled, token, activity, dialogWindow) {
        if (!enabled) {
            onDispose {}
        } else {
            val activityWindow = activity?.window
            GhostWindowSecureGuard.acquire(activityWindow, token)
            if (dialogWindow != null && dialogWindow !== activityWindow) {
                GhostWindowSecureGuard.acquire(dialogWindow, token)
            }
            val unregisterDetector = GhostWindowSecureGuard.registerScreenCaptureDetector(
                activity = activity,
                onCaptureAttempt = onCaptureAttemptDetected,
            )
            onDispose {
                unregisterDetector()
                GhostWindowSecureGuard.release(activityWindow, token)
                if (dialogWindow != null && dialogWindow !== activityWindow) {
                    GhostWindowSecureGuard.release(dialogWindow, token)
                }
            }
        }
    }
}

@Composable
fun GhostShieldBanner(
    visible: Boolean,
    captureAlertCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier.fillMaxWidth(),
    ) {
        val alertActive = captureAlertCount > 0
        val accent = if (alertActive) Color(0xFFF59E0B) else Color(0xFF38BDF8)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clickable(onClick = onClick)
                    .testTag("ghost_shield_active_banner"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (alertActive) {
                            "${stringResource(R.string.ghost_mode_capture_detected)} ($captureAlertCount)"
                        } else {
                            stringResource(R.string.ghost_mode_active_banner)
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun GhostShieldInfoDialog(
    chatLabel: String,
    isGhostEnabled: Boolean,
    isVaultEnforced: Boolean,
    shieldStats: GhostShieldStats,
    onToggleGhost: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    val effectiveSecured = isGhostEnabled || isVaultEnforced
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = if (effectiveSecured) Color(0xFF38BDF8) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.ghost_mode_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = chatLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Hardware FLAG_SECURE toggle row
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (effectiveSecured) Color(0xFF38BDF8).copy(alpha = 0.45f) else extendedColors.hairline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ghost_mode_toggle_label),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (isVaultEnforced) {
                                    "Automatically enforced because this chat is inside Stealth Vault."
                                } else {
                                    stringResource(R.string.ghost_mode_toggle_sub)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = effectiveSecured,
                            enabled = !isVaultEnforced,
                            onCheckedChange = { onToggleGhost() },
                            modifier = Modifier.testTag("ghost_shield_dialog_switch"),
                        )
                    }
                }

                // Automatic EXIF & GPS Stripper status card
                Surface(
                    color = Color(0xFF10B981).copy(alpha = 0.10f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp),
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
                                    imageVector = Icons.Filled.PhotoCamera,
                                    contentDescription = null,
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.ghost_mode_exif_title),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            Surface(
                                color = Color(0xFF10B981).copy(alpha = 0.2f),
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.ghost_mode_exif_always_on),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF10B981),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.ghost_mode_exif_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(
                                R.string.ghost_mode_exif_stats,
                                shieldStats.totalUploadsProtected,
                                shieldStats.totalTagsStripped,
                                shieldStats.gpsLeaksBlocked,
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = Color(0xFF10B981),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("ghost_shield_dialog_close"),
            ) {
                Text("Done")
            }
        },
    )
}

/**
 * Clean, completely isolated Dummy Account Sandbox opened silently when unlocking with a
 * secondary Decoy PIN/Pattern (with no separate second account linked).
 * Contains zero access to real user sessions, real DMs, real vault chats, or real posts.
 */
@Composable
fun DecoyVaultShell(
    themeMode: ThemeMode,
    onToggleTheme: () -> Unit,
    onLockAppNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val likedIds = remember { mutableStateMapOf<String, Boolean>() }
    val isLight = themeMode == ThemeMode.LIGHT
    val extendedColors = LocalMonogramColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .testTag("decoy_vault_shell"),
    ) {
        MonogramGlassTopBar(
            title = {
                Text(
                    text = when (selectedTab) {
                        0 -> stringResource(R.string.app_name)
                        1 -> stringResource(R.string.messages_title)
                        else -> "@${DecoyVaultDefaults.DUMMY_HANDLE}"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                )
            },
            actions = {
                LiquidThemeModePill(
                    isLight = isLight,
                    onClick = onToggleTheme,
                    showIcon = false,
                )
                IconButton(
                    onClick = onLockAppNow,
                    modifier = Modifier.testTag("decoy_vault_lock_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = stringResource(R.string.decoy_sandbox_lock_cta),
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
        )

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 580.dp),
                    ) {
                        items(DecoyVaultDefaults.starterFeed, key = { it.id }) { card ->
                            val isLiked = likedIds[card.id] == true
                            DecoyStarterFeedCard(
                                card = card,
                                isLiked = isLiked,
                                onToggleLike = { likedIds[card.id] = !isLiked },
                            )
                        }
                    }
                }
                1 -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                    ) {
                        MonogramGlassCard(
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 460.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MailOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.decoy_sandbox_empty_inbox),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                    ) {
                        MonogramAvatar(
                            username = DecoyVaultDefaults.DUMMY_HANDLE,
                            avatarUrl = null,
                            size = 82.dp,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "@${DecoyVaultDefaults.DUMMY_HANDLE}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = DecoyVaultDefaults.DUMMY_BIO,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(18.dp))
                        MonogramGlassCard(
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                            ) {
                                DecoyStatColumn("0", "Posts")
                                DecoyStatColumn("12", "Followers")
                                DecoyStatColumn("18", "Following")
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        MonogramGlassButton(
                            onClick = onLockAppNow,
                            cornerRadius = 16.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.decoy_sandbox_lock_cta))
                        }
                    }
                }
            }
        }

        // Minimal Liquid Glass bottom navigation bar matching Monogram aesthetic
        HorizontalDivider(thickness = 0.5.dp, color = extendedColors.hairline)
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
        ) {
            MonogramGlassPill(
                activeBright = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier
                    .height(44.dp)
                    .testTag("decoy_tab_home"),
            ) {
                Icon(
                    imageVector = if (selectedTab == 0) Icons.Filled.Home else Icons.Outlined.Home,
                    contentDescription = "Home",
                    modifier = Modifier.size(20.dp),
                )
            }
            MonogramGlassPill(
                activeBright = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier
                    .height(44.dp)
                    .testTag("decoy_tab_messages"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MailOutline,
                    contentDescription = "Messages",
                    modifier = Modifier.size(20.dp),
                )
            }
            MonogramGlassPill(
                activeBright = selectedTab == 2,
                onClick = { selectedTab = 2 },
                modifier = Modifier
                    .height(44.dp)
                    .testTag("decoy_tab_profile"),
            ) {
                Icon(
                    imageVector = if (selectedTab == 2) Icons.Filled.Person else Icons.Outlined.Person,
                    contentDescription = "Profile",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun DecoyStarterFeedCard(
    card: DecoyStarterCard,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
) {
    val accent = Color(card.accentHex)
    MonogramGlassCard(
        elevated = true,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MonogramAvatar(username = card.authorHandle, avatarUrl = null, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${card.authorHandle}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = card.location,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = card.timeLabel,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(
                contentAlignment = Alignment.BottomStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.25f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.28f),
                                Color(0xFF0F172A),
                                accent.copy(alpha = 0.14f),
                            ),
                        ),
                    ),
            ) {
                Text(
                    text = card.location.uppercase(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(14.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onToggleLike),
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (isLiked) Color(0xFFFB7185) else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "${card.likeCount + if (isLiked) 1 else 0}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ChatBubbleOutline,
                    contentDescription = "Comments",
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Filled.BookmarkBorder,
                    contentDescription = "Save",
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = card.caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun DecoyStatColumn(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
