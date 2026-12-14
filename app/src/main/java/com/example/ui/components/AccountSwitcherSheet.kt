package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.UserSession
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.AuthMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSwitcherSheet(
    savedAccounts: List<UserSession>,
    activeUserId: String,
    onDismiss: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onAddAccount: (AuthMode) -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val extendedColors = LocalMonogramColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var accountPendingRemoval by remember { mutableStateOf<UserSession?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (isLight) Color(0xFFF6F8FC) else Color(0xFF0C0C12),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
        ) {
            Text(
                text = stringResource(R.string.accounts_switcher_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.accounts_switcher_subtitle),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
            ) {
                items(savedAccounts, key = { it.userId }) { account ->
                    val isActive = account.userId == activeUserId
                    AccountSwitcherRow(
                        account = account,
                        isActive = isActive,
                        isLight = isLight,
                        onSelect = {
                            if (!isActive) {
                                onSwitchAccount(account.userId)
                            }
                            onDismiss()
                        },
                        onRemoveClick = {
                            accountPendingRemoval = account
                        },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            ProfileGlassPill(
                activeBright = true,
                onClick = {
                    onDismiss()
                    onAddAccount(AuthMode.LOGIN)
                },
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("accounts_add_login_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.accounts_add_login_cta),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(Modifier.height(10.dp))

            ProfileGlassPill(
                activeBright = false,
                onClick = {
                    onDismiss()
                    onAddAccount(AuthMode.CLAIM)
                },
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("accounts_add_create_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.accounts_add_create_cta),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    val pending = accountPendingRemoval
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { accountPendingRemoval = null },
            title = {
                Text(
                    text = stringResource(R.string.accounts_remove_confirm_title, pending.username),
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.accounts_remove_confirm_body, pending.username),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        accountPendingRemoval = null
                        onRemoveAccount(pending.userId)
                        if (savedAccounts.size <= 1) {
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extendedColors.likeCrimson,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.testTag("confirm_remove_account_button"),
                ) {
                    Text(stringResource(R.string.accounts_remove_confirm_cta))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { accountPendingRemoval = null },
                    modifier = Modifier.testTag("cancel_remove_account_button"),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun AccountSwitcherRow(
    account: UserSession,
    isActive: Boolean,
    isLight: Boolean,
    onSelect: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    val activeAccent = if (isLight) Color(0xFF059669) else Color(0xFF34D399)
    val rowBg = when {
        isActive && isLight -> Color(0xFF0E1015).copy(alpha = 0.06f)
        isActive -> Color.White.copy(alpha = 0.08f)
        isLight -> Color(0xFF0E1015).copy(alpha = 0.025f)
        else -> Color.White.copy(alpha = 0.03f)
    }
    val borderColor = when {
        isActive -> activeAccent.copy(alpha = 0.45f)
        isLight -> Color(0xFF0E1015).copy(alpha = 0.08f)
        else -> Color.White.copy(alpha = 0.09f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(rowBg)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("account_switcher_row_${account.username}"),
    ) {
        MonogramAvatar(
            username = account.username,
            avatarUrl = account.avatarUrl,
            size = 44.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "@${account.username}",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (account.isPrivate) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = stringResource(R.string.privacy_account_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Text(
                text = when {
                    isActive -> stringResource(R.string.accounts_active_badge)
                    account.bio.isNotBlank() -> account.bio
                    else -> stringResource(R.string.accounts_tap_to_switch)
                },
                fontFamily = if (isActive) JetBrainsMonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
                fontSize = 11.5.sp,
                color = if (isActive) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (isActive) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(activeAccent.copy(alpha = 0.14f)),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = stringResource(R.string.accounts_active_badge),
                    tint = activeAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        IconButton(
            onClick = onRemoveClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("account_remove_${account.username}"),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.accounts_remove_cd, account.username),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}
