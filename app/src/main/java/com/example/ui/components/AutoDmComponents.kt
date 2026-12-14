package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.AutoDmMatcher
import com.example.domain.AutoDmMessageCodec
import com.example.domain.AutoDmRule
import com.example.domain.AutoDmTriggerMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors

@Composable
fun AutoDmConfigCard(
    rule: AutoDmRule,
    creatorHandle: String,
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onTriggerModeChange: (AutoDmTriggerMode) -> Unit,
    onKeywordsChange: (String) -> Unit,
    onDmMessageChange: (String) -> Unit,
    onCtaLabelChange: (String) -> Unit,
    onCtaUrlChange: (String) -> Unit,
    onRequireFollowerChange: (Boolean) -> Unit,
    onPublicReplyEnabledChange: (Boolean) -> Unit,
    onPublicReplyTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current

    MonogramGlassCard(
        elevated = rule.enabled,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("create_auto_dm_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onToggleEnabled(!rule.enabled) },
            ) {
                LiquidGlassIconBadge(
                    icon = Icons.Filled.Bolt,
                    contentDescription = null,
                    size = 42.dp,
                    iconSize = 20.dp,
                    selected = rule.enabled,
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.auto_dm_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.auto_dm_card_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onToggleEnabled,
                    enabled = enabled,
                    modifier = Modifier.testTag("create_auto_dm_toggle"),
                )
            }

            AnimatedVisibility(
                visible = rule.enabled,
                enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(160)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(thickness = 1.dp, color = extendedColors.hairline)
                    Spacer(Modifier.height(14.dp))

                    AutoDmConfiguratorFields(
                        rule = rule,
                        creatorHandle = creatorHandle,
                        enabled = enabled,
                        onTriggerModeChange = onTriggerModeChange,
                        onKeywordsChange = onKeywordsChange,
                        onDmMessageChange = onDmMessageChange,
                        onCtaLabelChange = onCtaLabelChange,
                        onCtaUrlChange = onCtaUrlChange,
                        onRequireFollowerChange = onRequireFollowerChange,
                        onPublicReplyEnabledChange = onPublicReplyEnabledChange,
                        onPublicReplyTextChange = onPublicReplyTextChange,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoDmConfiguratorFields(
    rule: AutoDmRule,
    creatorHandle: String,
    enabled: Boolean,
    onTriggerModeChange: (AutoDmTriggerMode) -> Unit,
    onKeywordsChange: (String) -> Unit,
    onDmMessageChange: (String) -> Unit,
    onCtaLabelChange: (String) -> Unit,
    onCtaUrlChange: (String) -> Unit,
    onRequireFollowerChange: (Boolean) -> Unit,
    onPublicReplyEnabledChange: (Boolean) -> Unit,
    onPublicReplyTextChange: (String) -> Unit,
) {
    val extendedColors = LocalMonogramColors.current

    Text(
        text = stringResource(R.string.auto_dm_trigger_mode_label),
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val modes = listOf(
            Triple(
                AutoDmTriggerMode.SPECIFIC_KEYWORD,
                Icons.Filled.Tag,
                stringResource(R.string.auto_dm_trigger_keyword),
            ),
            Triple(
                AutoDmTriggerMode.ANY_COMMENT,
                Icons.Filled.ChatBubbleOutline,
                stringResource(R.string.auto_dm_trigger_any),
            ),
        )
        modes.forEach { (mode, icon, label) ->
            val selected = rule.triggerMode == mode
            MonogramGlassPill(
                activeBright = selected,
                enabled = enabled,
                onClick = { onTriggerModeChange(mode) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("auto_dm_mode_${mode.wireValue}"),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    AnimatedVisibility(
        visible = rule.triggerMode == AutoDmTriggerMode.SPECIFIC_KEYWORD,
        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(150)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = rule.keywords,
                onValueChange = onKeywordsChange,
                label = { Text(stringResource(R.string.auto_dm_keywords_label)) },
                placeholder = { Text(stringResource(R.string.auto_dm_keywords_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Tag,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                singleLine = true,
                enabled = enabled,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_dm_keywords_input"),
            )

            val parsedKeywords = remember(rule.keywords) {
                AutoDmMatcher.parseKeywords(rule.keywords)
            }
            if (parsedKeywords.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    parsedKeywords.forEach { kw ->
                        Surface(
                            color = extendedColors.glassSurfaceElevated,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, extendedColors.hairline),
                        ) {
                            Text(
                                text = kw.uppercase(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = rule.dmMessage,
        onValueChange = onDmMessageChange,
        label = { Text(stringResource(R.string.auto_dm_message_label)) },
        placeholder = { Text(stringResource(R.string.auto_dm_message_hint)) },
        minLines = 3,
        maxLines = 5,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auto_dm_message_input"),
    )

    Spacer(Modifier.height(12.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = rule.ctaLabel,
            onValueChange = onCtaLabelChange,
            label = { Text(stringResource(R.string.auto_dm_cta_label_field)) },
            placeholder = { Text(stringResource(R.string.auto_dm_cta_label_hint)) },
            singleLine = true,
            enabled = enabled,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .weight(0.9f)
                .testTag("auto_dm_cta_label_input"),
        )
        OutlinedTextField(
            value = rule.ctaUrl,
            onValueChange = onCtaUrlChange,
            label = { Text(stringResource(R.string.auto_dm_cta_url_field)) },
            placeholder = { Text(stringResource(R.string.auto_dm_cta_url_hint)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Link,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            },
            singleLine = true,
            enabled = enabled,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .weight(1.3f)
                .testTag("auto_dm_cta_url_input"),
        )
    }

    Spacer(Modifier.height(14.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onRequireFollowerChange(!rule.requireFollower) }
            .padding(vertical = 4.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.PersonAdd,
            contentDescription = null,
            tint = if (rule.requireFollower) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.auto_dm_require_follower_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.auto_dm_require_follower_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = rule.requireFollower,
            onCheckedChange = onRequireFollowerChange,
            enabled = enabled,
            modifier = Modifier.testTag("auto_dm_require_follower_toggle"),
        )
    }

    Spacer(Modifier.height(10.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onPublicReplyEnabledChange(!rule.publicReplyEnabled) }
            .padding(vertical = 4.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Reply,
            contentDescription = null,
            tint = if (rule.publicReplyEnabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.auto_dm_public_reply_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.auto_dm_public_reply_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = rule.publicReplyEnabled,
            onCheckedChange = onPublicReplyEnabledChange,
            enabled = enabled,
            modifier = Modifier.testTag("auto_dm_public_reply_toggle"),
        )
    }

    AnimatedVisibility(
        visible = rule.publicReplyEnabled,
        enter = expandVertically(tween(180)) + fadeIn(tween(160)),
        exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = rule.publicReplyText,
                onValueChange = onPublicReplyTextChange,
                placeholder = { Text(stringResource(R.string.auto_dm_public_reply_hint)) },
                singleLine = true,
                enabled = enabled,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_dm_public_reply_input"),
            )
        }
    }

    Spacer(Modifier.height(14.dp))
    AutoDmLivePreviewBubble(
        rule = rule,
        creatorHandle = creatorHandle,
    )
}

@Composable
fun AutoDmLivePreviewBubble(
    rule: AutoDmRule,
    creatorHandle: String,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    val previewMessage = rule.dmMessage.trim().ifBlank {
        "Thanks for commenting! Here is the link you requested."
    }
    val hasAction = AutoDmMessageCodec.normalizeActionUrl(rule.ctaUrl).isNotBlank() || rule.ctaLabel.isNotBlank()
    val buttonLabel = rule.effectiveCtaLabel

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("auto_dm_live_preview"),
    ) {
        Text(
            text = stringResource(R.string.auto_dm_preview_header),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Surface(
            color = extendedColors.glassSurfaceLow,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = 6.dp,
                bottomEnd = 18.dp,
            ),
            border = BorderStroke(1.dp, extendedColors.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "@${creatorHandle.ifBlank { "creator" }} • Auto DM",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = previewMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 18.sp,
                )
                if (hasAction) {
                    Spacer(Modifier.height(10.dp))
                    MonogramGlassPill(
                        activeBright = true,
                        onClick = {},
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = buttonLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AutoDmBadgePill(
    rule: AutoDmRule,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    val isActive = rule.enabled
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = RoundedCornerShape(8.dp),
        color = if (isActive) extendedColors.glassSurfaceElevated else extendedColors.glassSurfaceLow,
        contentColor = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f) else extendedColors.hairline,
        ),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Icon(
                imageVector = if (isActive) Icons.Filled.Bolt else Icons.Filled.PauseCircleOutline,
                contentDescription = null,
                modifier = Modifier.size(11.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = if (isActive) {
                    stringResource(R.string.auto_dm_badge_active)
                } else {
                    stringResource(R.string.auto_dm_badge_paused)
                },
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun AutoDmCommentBanner(
    creatorUsername: String,
    isFollowGate: Boolean,
    isAlreadySent: Boolean,
    isProcessingFollow: Boolean,
    onFollowAndUnlock: () -> Unit,
    onOpenDm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    MonogramGlassCard(
        elevated = true,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag(if (isFollowGate) "auto_dm_follow_gate_banner" else "auto_dm_status_banner"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LiquidGlassIconBadge(
                    icon = if (isFollowGate) Icons.Filled.PersonAdd else Icons.Filled.Done,
                    contentDescription = null,
                    size = 34.dp,
                    iconSize = 17.dp,
                    selected = true,
                    shape = RoundedCornerShape(11.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isFollowGate -> stringResource(R.string.auto_dm_follow_gate_title, creatorUsername)
                            isAlreadySent -> stringResource(R.string.auto_dm_already_sent_banner)
                            else -> stringResource(R.string.auto_dm_sent_banner, creatorUsername)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (isFollowGate) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.auto_dm_follow_gate_body, creatorUsername),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isFollowGate) {
                    MonogramGlassButton(
                        onClick = onFollowAndUnlock,
                        enabled = !isProcessingFollow,
                        activeBright = true,
                        cornerRadius = 14.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("auto_dm_follow_unlock_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isProcessingFollow) "Following…" else stringResource(R.string.auto_dm_follow_unlock_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    MonogramGlassPill(
                        activeBright = true,
                        onClick = onOpenDm,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("auto_dm_open_inbox_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.auto_dm_open_inbox_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoDmRuleEditorSheet(
    initialRule: AutoDmRule,
    postId: String,
    creatorHandle: String,
    onDismiss: () -> Unit,
    onSave: (AutoDmRule) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extendedColors = LocalMonogramColors.current
    var draftRule by remember(postId, initialRule) {
        mutableStateOf(initialRule.copy(postId = postId))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("auto_dm_editor_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .navigationBarsPadding(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LiquidGlassIconBadge(
                        icon = Icons.Filled.Bolt,
                        contentDescription = null,
                        size = 38.dp,
                        iconSize = 19.dp,
                        selected = draftRule.enabled,
                        shape = RoundedCornerShape(12.dp),
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.auto_dm_manage_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${draftRule.sentCount} Auto DMs delivered",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            MonogramGlassCard(
                elevated = draftRule.enabled,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = if (draftRule.enabled) {
                            Icons.Filled.PlayCircleOutline
                        } else {
                            Icons.Filled.PauseCircleOutline
                        },
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (draftRule.enabled) "Rule Active" else "Rule Paused",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = draftRule.enabled,
                        onCheckedChange = { draftRule = draftRule.copy(enabled = it) },
                        modifier = Modifier.testTag("auto_dm_editor_active_toggle"),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 1.dp, color = extendedColors.hairline)
            Spacer(Modifier.height(14.dp))

            AutoDmConfiguratorFields(
                rule = draftRule,
                creatorHandle = creatorHandle,
                enabled = true,
                onTriggerModeChange = { draftRule = draftRule.copy(triggerMode = it) },
                onKeywordsChange = { draftRule = draftRule.copy(keywords = it.take(140)) },
                onDmMessageChange = { draftRule = draftRule.copy(dmMessage = it.take(500)) },
                onCtaLabelChange = { draftRule = draftRule.copy(ctaLabel = it.take(40)) },
                onCtaUrlChange = { draftRule = draftRule.copy(ctaUrl = it.take(280)) },
                onRequireFollowerChange = { draftRule = draftRule.copy(requireFollower = it) },
                onPublicReplyEnabledChange = { draftRule = draftRule.copy(publicReplyEnabled = it) },
                onPublicReplyTextChange = { draftRule = draftRule.copy(publicReplyText = it.take(140)) },
            )

            Spacer(Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                MonogramGlassButton(
                    onClick = {
                        onSave(draftRule.copy(enabled = !draftRule.enabled))
                        onDismiss()
                    },
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("auto_dm_editor_pause_button"),
                ) {
                    Text(
                        text = if (draftRule.enabled) {
                            stringResource(R.string.auto_dm_pause_cta)
                        } else {
                            stringResource(R.string.auto_dm_resume_cta)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                MonogramGlassButton(
                    onClick = {
                        onSave(draftRule)
                        onDismiss()
                    },
                    activeBright = true,
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("auto_dm_editor_save_button"),
                ) {
                    Text(
                        text = stringResource(R.string.auto_dm_save_rule_cta),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
