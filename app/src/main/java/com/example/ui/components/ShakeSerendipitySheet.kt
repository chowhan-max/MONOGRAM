package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.PostItem
import com.example.domain.SerendipityShuffleEngine
import com.example.domain.SerendipityVibeFilter
import com.example.domain.ShakeSensitivity
import com.example.domain.ShakeSerendipityState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShakeSerendipitySheet(
    posts: List<PostItem>,
    onDismiss: () -> Unit,
    onJumpToPost: ((PostItem) -> Unit)? = null,
    onShuffleFeed: ((spotlightPostId: String?) -> Unit)? = null,
) {
    val manager = LocalShakeSerendipityManager.current ?: return
    val state by manager.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedVibe by remember { mutableStateOf(SerendipityVibeFilter.ALL_VIBES) }
    var shownPostIds by remember { mutableStateOf(emptySet<String>()) }
    var spotlightPost by remember(posts) {
        mutableStateOf(
            SerendipityShuffleEngine.pickSpotlightPost(
                posts = posts,
                vibe = SerendipityVibeFilter.ALL_VIBES,
            ),
        )
    }

    fun rollNewSpotlight(vibe: SerendipityVibeFilter = selectedVibe, triggerPulse: Boolean = false) {
        if (triggerPulse) {
            manager.triggerManualShake()
        }
        val next = SerendipityShuffleEngine.pickSpotlightPost(
            posts = posts,
            vibe = vibe,
            recentlyShownIds = shownPostIds,
        )
        if (next != null) {
            val updatedSeen = shownPostIds + next.id
            shownPostIds = if (updatedSeen.size >= posts.size) setOf(next.id) else updatedSeen
            spotlightPost = next
        }
    }

    // Re-roll automatically when a physical shake arrives while the sheet is open
    LaunchedEffect(manager, posts, selectedVibe) {
        manager.shakeEvents.collect { event ->
            if (!event.isManualTrigger && posts.isNotEmpty()) {
                rollNewSpotlight(vibe = selectedVibe, triggerPulse = false)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianCanvas,
        contentColor = MaterialTheme.colorScheme.onBackground,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LiquidGlassIconBadge(
                    icon = Icons.Filled.Shuffle,
                    contentDescription = null,
                    size = 42.dp,
                    iconSize = 20.dp,
                    selected = state.isEnabled,
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.shake_serendipity_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.shake_serendipity_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MonogramGlassIconPill(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("shake_serendipity_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.shake_serendipity_close_cd),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Live kinetic telemetry card
            KineticMotionTelemetryCard(state = state)

            // Feed Discovery section (when invoked from Home Feed with posts)
            if (posts.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.shake_serendipity_vibe_header),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SerendipityVibeFilter.entries.forEach { vibe ->
                        val selected = selectedVibe == vibe
                        val icon = when (vibe) {
                            SerendipityVibeFilter.ALL_VIBES -> Icons.Filled.AutoAwesome
                            SerendipityVibeFilter.VISUAL_REELS -> Icons.Filled.Videocam
                            SerendipityVibeFilter.PHOTO_GEMS -> Icons.Filled.PhotoCamera
                            SerendipityVibeFilter.FRESH_VOICES -> Icons.Filled.Casino
                        }
                        MonogramGlassPill(
                            activeBright = selected,
                            onClick = {
                                selectedVibe = vibe
                                rollNewSpotlight(vibe = vibe, triggerPulse = false)
                            },
                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("serendipity_vibe_${vibe.name.lowercase()}"),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = vibe.label,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.shake_serendipity_spotlight_header),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                AnimatedContent(
                    targetState = spotlightPost,
                    transitionSpec = {
                        (fadeIn() + scaleIn(
                            initialScale = 0.94f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )).togetherWith(fadeOut())
                    },
                    label = "serendipity_spotlight_card",
                ) { currentSpotlight ->
                    if (currentSpotlight != null) {
                        SerendipitySpotlightCard(
                            post = currentSpotlight,
                            onJumpToPost = {
                                onJumpToPost?.invoke(currentSpotlight)
                                onDismiss()
                            },
                            onRollAgain = {
                                rollNewSpotlight(vibe = selectedVibe, triggerPulse = true)
                            },
                        )
                    } else {
                        MonogramGlassCard(
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.shake_serendipity_empty_feed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                if (onShuffleFeed != null) {
                    MonogramGlassPill(
                        activeBright = true,
                        onClick = {
                            manager.triggerManualShake()
                            onShuffleFeed(spotlightPost?.id)
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("shake_shuffle_entire_feed_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.shake_serendipity_shuffle_feed_cta),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Hardware shake settings & calibration
            MonogramGlassCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Vibration,
                            contentDescription = null,
                            tint = PureWhite.copy(alpha = 0.9f),
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.shake_serendipity_enable_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.shake_serendipity_enable_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.isEnabled,
                            onCheckedChange = manager::setEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianCanvas,
                                checkedTrackColor = PureWhite,
                                uncheckedThumbColor = PureWhite.copy(alpha = 0.7f),
                                uncheckedTrackColor = PureWhite.copy(alpha = 0.16f),
                            ),
                            modifier = Modifier.testTag("shake_serendipity_enabled_switch"),
                        )
                    }

                    Text(
                        text = stringResource(R.string.shake_serendipity_sensitivity_header),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ShakeSensitivity.entries.forEach { sensitivity ->
                            val selected = state.sensitivity == sensitivity
                            MonogramGlassPill(
                                activeBright = selected,
                                onClick = { manager.setSensitivity(sensitivity) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("shake_sensitivity_${sensitivity.wireValue}"),
                            ) {
                                Text(
                                    text = sensitivity.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (posts.isEmpty()) {
                        MonogramGlassPill(
                            activeBright = true,
                            onClick = { manager.triggerManualShake() },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("shake_test_kinetic_pulse_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ScreenRotation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.shake_serendipity_test_shake_cta),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KineticMotionTelemetryCard(
    state: ShakeSerendipityState,
) {
    val animatedCharge by animateFloatAsState(
        targetValue = state.chargeProgress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shake_charge_bar",
    )

    MonogramGlassCard(
        shape = RoundedCornerShape(22.dp),
        elevated = true,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = PureWhite.copy(alpha = 0.08f),
                    border = BorderStroke(0.75.dp, PureWhite.copy(alpha = 0.18f)),
                ) {
                    Text(
                        text = stringResource(
                            if (state.hasAccelerometer) {
                                R.string.shake_serendipity_sensor_live
                            } else {
                                R.string.shake_serendipity_sensor_ready
                            },
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PureWhite.copy(alpha = 0.9f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "%.2fg / %.2fg",
                        state.currentGForce,
                        state.sensitivity.triggerGThreshold,
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PureWhite,
                )
            }

            // Kinetic charge meter bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PureWhite.copy(alpha = 0.10f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedCharge.coerceAtLeast(0.04f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFF38BDF8),
                                    Color(0xFFE0E7FF),
                                    Color(0xFFC084FC),
                                ),
                            ),
                        ),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                KineticMetricPill(
                    label = "MODE",
                    value = state.sensitivity.label.uppercase(Locale.US),
                    modifier = Modifier.weight(1f),
                )
                KineticMetricPill(
                    label = "SHAKES",
                    value = state.shakeCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                KineticMetricPill(
                    label = "STATUS",
                    value = if (state.isEnabled) "ARMED" else "PAUSED",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun KineticMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = PureWhite.copy(alpha = 0.05f),
        border = BorderStroke(0.75.dp, PureWhite.copy(alpha = 0.12f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                color = PureWhite.copy(alpha = 0.58f),
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SerendipitySpotlightCard(
    post: PostItem,
    onJumpToPost: () -> Unit,
    onRollAgain: () -> Unit,
) {
    val previewUrl = remember(post.id) {
        val firstSlide = post.effectiveMediaItems.firstOrNull()
        if (firstSlide != null) {
            firstSlide.thumbnailUrl?.takeIf { it.isNotBlank() } ?: firstSlide.mediaUrl
        } else {
            post.thumbnailUrl?.takeIf { it.isNotBlank() } ?: post.mediaUrl
        }
    }

    MonogramGlassCard(
        shape = RoundedCornerShape(22.dp),
        elevated = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("serendipity_spotlight_card_${post.id}"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(Color(0xFF0A0A0D)),
            ) {
                if (previewUrl.isNotBlank()) {
                    MonogramMediaImage(
                        url = previewUrl,
                        contentDescription = post.caption.ifBlank { "Spotlight post by @${post.authorUsername}" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.12f),
                                    Color.Black.copy(alpha = 0.68f),
                                ),
                            ),
                        ),
                )

                // Top-right media badge
                Surface(
                    shape = CircleShape,
                    color = Color(0xA6000000),
                    border = BorderStroke(0.75.dp, PureWhite.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            imageVector = if (post.hasVideo) Icons.Filled.Videocam else Icons.Filled.PhotoCamera,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (post.hasVideo) "VIDEO" else "PHOTO",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite,
                        )
                    }
                }

                // Bottom-left author & caption overlay
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MonogramAvatar(
                            username = post.authorUsername,
                            avatarUrl = post.authorAvatarUrl,
                            size = 28.dp,
                        )
                        Text(
                            text = "@${post.authorUsername}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FavoriteBorder,
                                    contentDescription = null,
                                    tint = PureWhite.copy(alpha = 0.85f),
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = post.likeCount.toString(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = PureWhite.copy(alpha = 0.9f),
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = PureWhite.copy(alpha = 0.85f),
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = post.commentCount.toString(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = PureWhite.copy(alpha = 0.9f),
                                )
                            }
                        }
                    }

                    if (post.caption.isNotBlank()) {
                        Text(
                            text = post.caption,
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.88f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                MonogramGlassPill(
                    activeBright = true,
                    onClick = onJumpToPost,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("serendipity_jump_post_button"),
                ) {
                    Text(
                        text = stringResource(R.string.shake_serendipity_jump_cta),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }

                MonogramGlassPill(
                    onClick = onRollAgain,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("serendipity_roll_again_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Casino,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.shake_serendipity_roll_cta),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
