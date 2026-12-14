package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.AutoDmRule
import com.example.domain.AutoDmTriggerOutcome
import com.example.domain.FeedFilter
import com.example.domain.FeedVideoCandidate
import com.example.domain.FeedVideoVisibilitySelector
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.RemixStyleRecipe
import com.example.ui.components.AlgorithmDialBar
import com.example.ui.components.AmbientLightSheet
import com.example.ui.components.AutoDmRuleEditorSheet
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.DestructiveConfirmDialog
import com.example.ui.components.EditPostDialog
import com.example.ui.components.FeedPostCard
import com.example.ui.components.FeedSkeletonCard
import com.example.ui.components.FullScreenPhotoViewerDialog
import com.example.ui.components.LocalShakeSerendipityManager
import com.example.ui.components.OfflineErrorBanner
import com.example.ui.components.ProfileGlassCard
import com.example.ui.components.ProfileGlassIconPill
import com.example.ui.components.ProfileGlassPill
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.ShakeSerendipitySheet
import com.example.ui.components.SpatialLabsHubSheet
import com.example.ui.components.StoriesTray
import com.example.ui.components.StoryViewerDialog
import com.example.ui.components.rememberFeedVideoPlayerController
import com.example.ui.photoeditor.RemixStyleHelper
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.FeedViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeFeedScreen(
    currentUserId: String,
    currentUsername: String,
    currentAvatarUrl: String?,
    unreadActivityCount: Int,
    unreadMessagesCount: Int,
    viewModel: FeedViewModel,
    onAuthorClick: (String) -> Unit,
    onCreateClick: () -> Unit,
    onAddStoryClick: () -> Unit,
    onOpenExplore: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenMessages: () -> Unit,
    onSharePost: (PostItem) -> Unit,
    modifier: Modifier = Modifier,
    isDeveloper: Boolean = false,
    onOpenVideoInReels: (String) -> Unit = {},
    onOpenAlgorithmSheet: () -> Unit = {},
    onRemixLook: ((PostItem, RemixStyleRecipe) -> Unit)? = null,
    onOpenAutoDmChat: (creatorId: String, creatorUsername: String) -> Unit = { _, _ -> },
    onAutoDmDelivered: () -> Unit = {},
    onOpenOfflineMesh: () -> Unit = {},
    onOpenDigitalTwin: () -> Unit = {},
    onOpenSilentBeam: () -> Unit = {},
    onOpenHandshakeQr: () -> Unit = {},
    onOpenSwarmAudio: () -> Unit = {},
    onOpenOpticalLens: () -> Unit = {},
    onOpenBinauralRadar: () -> Unit = {},
    onOpenLiveCanvas: () -> Unit = {},
    onOpenAiDirector: () -> Unit = {},
    onOpenHapticOrb: () -> Unit = {},
    onOpenLiFi: () -> Unit = {},
    onOpenRamPhantom: () -> Unit = {},
    onOpenLivePpg: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val commentsState by viewModel.commentsState.collectAsStateWithLifecycle()
    val algorithmPrefs by viewModel.algorithmPreferences.collectAsStateWithLifecycle()
    val savedRemixRecipes by viewModel.remixRecipes.collectAsStateWithLifecycle()
    val extendedColors = LocalMonogramColors.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val videoController = rememberFeedVideoPlayerController(
        isMuted = state.isMuted,
        defaultLooping = true,
    )

    var filterMenuExpanded by remember { mutableStateOf(false) }
    var editingPost by remember { mutableStateOf<PostItem?>(null) }
    var deletingPost by remember { mutableStateOf<PostItem?>(null) }
    var reportingPost by remember { mutableStateOf<PostItem?>(null) }
    var blockingPost by remember { mutableStateOf<PostItem?>(null) }
    var editingAutoDmPost by remember { mutableStateOf<PostItem?>(null) }
    var fullScreenPhotoTarget by remember { mutableStateOf<Pair<PostItem, Int>?>(null) }
    var global3DDepthEnabled by remember { mutableStateOf(true) }
    var showAmbientLightSheet by remember { mutableStateOf(false) }
    var showShakeSerendipitySheet by remember { mutableStateOf(false) }
    var showSpatialLabsSheet by remember { mutableStateOf(false) }
    val activeCarouselSlides = remember { mutableStateMapOf<String, Int>() }

    LaunchedEffect(commentsState.autoDmOutcome) {
        if (commentsState.autoDmOutcome is AutoDmTriggerOutcome.Delivered) {
            onAutoDmDelivered()
        }
    }

    val isOverlayBlockingVideo = state.activeStoryGroupIndex != null ||
        fullScreenPhotoTarget != null ||
        commentsState.postId != null ||
        showAmbientLightSheet ||
        showShakeSerendipitySheet ||
        showSpatialLabsSheet ||
        editingPost != null ||
        editingAutoDmPost != null

    // Identify the single sufficiently visible (>= 50%) video post or carousel video slide for seamless autoplay
    val activeVideoTarget by remember(state.posts, isOverlayBlockingVideo) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val postsById = state.posts.associateBy { it.id }
            val nowMs = System.currentTimeMillis()
            val candidates = layoutInfo.visibleItemsInfo.mapNotNull { itemInfo ->
                val key = itemInfo.key as? String ?: return@mapNotNull null
                val post = postsById[key] ?: return@mapNotNull null
                val slides = post.effectiveMediaItems
                val slideIdx = (activeCarouselSlides[post.id] ?: 0).coerceIn(0, (slides.size - 1).coerceAtLeast(0))
                val activeSlide = slides.getOrNull(slideIdx) ?: return@mapNotNull null
                FeedVideoCandidate(
                    postId = post.id,
                    slideIndex = if (slides.size > 1) slideIdx else 0,
                    mediaUrl = activeSlide.mediaUrl,
                    offsetPx = itemInfo.offset,
                    sizePx = itemInfo.size,
                    isVideo = activeSlide.mediaType == MediaType.VIDEO,
                    isDirectStreamable = activeSlide.isDirectStreamable,
                    isSealedCapsule = post.timeCapsule?.isCurrentlySealed(nowMs) == true,
                )
            }
            FeedVideoVisibilitySelector.selectActiveVideo(
                candidates = candidates,
                viewportStartPx = layoutInfo.viewportStartOffset,
                viewportEndPx = layoutInfo.viewportEndOffset,
                minVisibleFraction = FeedVideoVisibilitySelector.DEFAULT_MIN_VISIBLE_FRACTION,
                isOverlayBlockingPlayback = isOverlayBlockingVideo,
            )
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val fluidPhysicsManager = com.example.ui.components.LocalFluidPhysicsManager.current
    val fluidPhysicsState = fluidPhysicsManager?.state?.collectAsStateWithLifecycle()?.value
    val ambientLightManager = com.example.ui.components.LocalAmbientLightManager.current
    val ambientLightState = ambientLightManager?.state?.collectAsStateWithLifecycle()?.value
    val shakeSerendipityManager = LocalShakeSerendipityManager.current
    val shakeSerendipityState = shakeSerendipityManager?.state?.collectAsStateWithLifecycle()?.value
    val isFluidSoundOn = fluidPhysicsState?.isAmbientSoundEnabled == true
    val fluidMicPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            fluidPhysicsManager?.setAmbientSoundEnabled(true)
        }
    }

    // Launch Motion Serendipity automatically when the user shakes their phone on the feed
    LaunchedEffect(shakeSerendipityManager, state.posts.isNotEmpty()) {
        val manager = shakeSerendipityManager ?: return@LaunchedEffect
        manager.shakeEvents.collect { event ->
            if (!event.isManualTrigger && state.posts.isNotEmpty() && !showShakeSerendipitySheet) {
                showShakeSerendipitySheet = true
            }
        }
    }

    LaunchedEffect(
        activeVideoTarget?.playbackKey,
        activeVideoTarget?.mediaUrl,
        state.posts,
        state.isMuted,
        isOverlayBlockingVideo,
    ) {
        val active = activeVideoTarget
        val videoUrls = state.posts
            .asSequence()
            .flatMap { it.effectiveMediaItems.asSequence() }
            .filter { it.mediaType == MediaType.VIDEO && it.isDirectStreamable }
            .map { it.mediaUrl }
            .distinct()
            .toList()
        if (videoUrls.isNotEmpty()) {
            val startIdx = if (active != null) videoUrls.indexOf(active.mediaUrl).coerceAtLeast(0) else 0
            val upcoming = videoUrls.drop(startIdx + 1).take(2)
            if (upcoming.isNotEmpty()) {
                com.example.ui.components.MonogramVideoCache.prefetch(context, upcoming)
            } else if (active == null) {
                com.example.ui.components.MonogramVideoCache.prefetch(context, videoUrls.take(2))
            }
        }
        if (active != null && !isOverlayBlockingVideo) {
            videoController.playItem(active.playbackKey, active.mediaUrl, state.isMuted)
        } else {
            videoController.pause()
        }
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.loadFeed(initial = false) },
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 0.dp, bottom = 104.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .testTag("home_feed_list"),
                ) {
                    // Scrollable Top Header: stays at the top of the feed and scrolls away like Instagram
                    item(key = "home_top_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { filterMenuExpanded = true }
                                            .padding(horizontal = 4.dp, vertical = 6.dp)
                                            .testTag("feed_filter_selector"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.app_name),
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = (-0.4).sp,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = stringResource(R.string.feed_switch_feed_cd),
                                            tint = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = filterMenuExpanded,
                                        onDismissRequest = { filterMenuExpanded = false },
                                    ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.feed_filter_for_you)) },
                                        trailingIcon = if (state.feedFilter == FeedFilter.FOR_YOU) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            filterMenuExpanded = false
                                            viewModel.setFeedFilter(FeedFilter.FOR_YOU)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.feed_filter_following)) },
                                        trailingIcon = if (state.feedFilter == FeedFilter.FOLLOWING) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            filterMenuExpanded = false
                                            viewModel.setFeedFilter(FeedFilter.FOLLOWING)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (global3DDepthEnabled) R.string.depth_3d_feed_pill_on
                                                    else R.string.depth_3d_feed_pill_off,
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.ViewInAr,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        trailingIcon = if (global3DDepthEnabled) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            global3DDepthEnabled = !global3DDepthEnabled
                                            filterMenuExpanded = false
                                        },
                                        modifier = Modifier.testTag("home_toggle_3d_depth_menu"),
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (isFluidSoundOn) R.string.fluid_physics_sound_on
                                                    else R.string.fluid_physics_sound_off,
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.GraphicEq,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        trailingIcon = if (isFluidSoundOn) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            filterMenuExpanded = false
                                            if (isFluidSoundOn) {
                                                fluidPhysicsManager?.setAmbientSoundEnabled(false)
                                            } else if (fluidPhysicsManager?.hasRecordAudioPermission() == true) {
                                                fluidPhysicsManager.setAmbientSoundEnabled(true)
                                            } else {
                                                fluidMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        modifier = Modifier.testTag("home_toggle_fluid_sound_menu"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.fluid_physics_slosh_pulse_cta)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Waves,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        onClick = {
                                            filterMenuExpanded = false
                                            fluidPhysicsManager?.triggerShakeTestImpulse()
                                        },
                                        modifier = Modifier.testTag("home_test_fluid_slosh_menu"),
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    R.string.ambient_light_menu_label,
                                                    ambientLightState?.mode?.label ?: "Sensor Auto",
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.WbTwilight,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        onClick = {
                                            filterMenuExpanded = false
                                            showAmbientLightSheet = true
                                        },
                                        modifier = Modifier.testTag("home_ambient_light_menu"),
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    R.string.shake_serendipity_menu_label,
                                                    if (shakeSerendipityState?.isEnabled == false) {
                                                        "Off"
                                                    } else {
                                                        shakeSerendipityState?.sensitivity?.label ?: "Balanced"
                                                    },
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Shuffle,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        onClick = {
                                            filterMenuExpanded = false
                                            showShakeSerendipitySheet = true
                                        },
                                        modifier = Modifier.testTag("home_shake_serendipity_menu"),
                                    )
                                }
                                }

                                ProfileGlassPill(
                                    onClick = { showSpatialLabsSheet = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_labs_hub_pill"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = stringResource(R.string.home_labs_pill_cd),
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.home_labs_pill),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(0.dp),
                            ) {
                                ProfileGlassIconPill(
                                    onClick = onOpenOfflineMesh,
                                    size = 34.dp,
                                    modifier = Modifier.testTag("home_offline_mesh_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Sensors,
                                        contentDescription = stringResource(R.string.home_offline_mesh_cd),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                ProfileGlassIconPill(
                                    onClick = onOpenSearch,
                                    size = 34.dp,
                                    modifier = Modifier.testTag("home_search_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = stringResource(R.string.feed_search_cd),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                ProfileGlassIconPill(
                                    onClick = onOpenActivity,
                                    size = 34.dp,
                                    showDotBadge = unreadActivityCount > 0,
                                    modifier = Modifier.testTag("home_activity_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FavoriteBorder,
                                        contentDescription = stringResource(R.string.feed_activity_cd),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                ProfileGlassIconPill(
                                    onClick = onOpenMessages,
                                    size = 34.dp,
                                    badgeCount = unreadMessagesCount,
                                    modifier = Modifier.testTag("home_messages_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = stringResource(R.string.feed_messages_cd),
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Borderless 24-Hour Stories Tray over AMOLED Black
                    item(key = "stories_tray_item") {
                        StoriesTray(
                            currentUserId = currentUserId,
                            currentUsername = currentUsername,
                            currentAvatarUrl = currentAvatarUrl,
                            storyGroups = state.stories,
                            onAddStoryClick = onAddStoryClick,
                            onOpenStoryGroup = viewModel::openStoryGroup,
                        )
                    }

                    // Quick Filter & Spatial Controls Pill Strip (For You / Following / 3D Depth / Shake)
                    item(key = "home_quick_filter_strip") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .testTag("home_quick_filter_strip"),
                        ) {
                            ProfileGlassPill(
                                activeBright = state.feedFilter == FeedFilter.FOR_YOU,
                                onClick = { viewModel.setFeedFilter(FeedFilter.FOR_YOU) },
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_filter_for_you_pill"),
                            ) {
                                Text(
                                    text = stringResource(R.string.feed_filter_for_you),
                                    fontSize = 11.5.sp,
                                    fontWeight = if (state.feedFilter == FeedFilter.FOR_YOU) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                            ProfileGlassPill(
                                activeBright = state.feedFilter == FeedFilter.FOLLOWING,
                                onClick = { viewModel.setFeedFilter(FeedFilter.FOLLOWING) },
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_filter_following_pill"),
                            ) {
                                Text(
                                    text = stringResource(R.string.feed_filter_following),
                                    fontSize = 11.5.sp,
                                    fontWeight = if (state.feedFilter == FeedFilter.FOLLOWING) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                            ProfileGlassPill(
                                activeBright = global3DDepthEnabled,
                                onClick = { global3DDepthEnabled = !global3DDepthEnabled },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_filter_3d_depth_pill"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ViewInAr,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.home_quick_filter_3d),
                                    fontSize = 11.5.sp,
                                    fontWeight = if (global3DDepthEnabled) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                            ProfileGlassPill(
                                activeBright = state.isKineticallyShuffled,
                                onClick = { showShakeSerendipitySheet = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_filter_shake_pill"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shuffle,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.home_quick_filter_shake),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                            ProfileGlassPill(
                                onClick = onOpenLiFi,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_filter_lifi_pill"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.home_quick_filter_lifi),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Live Interactive "Algorithm Dial" slider
                    if (state.feedFilter == FeedFilter.FOR_YOU) {
                        item(key = "algorithm_dial_item") {
                            AlgorithmDialBar(
                                dialPosition = algorithmPrefs.dialPosition,
                                onDialChanged = viewModel::updateAlgorithmDial,
                                onOpenFullTuning = onOpenAlgorithmSheet,
                            )
                        }
                    }

                    // Kinetic Shake-to-Shuffle active pill with one-tap Restore
                    if (state.isKineticallyShuffled) {
                        item(key = "kinetic_shuffle_banner") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                            ) {
                                ProfileGlassPill(
                                    onClick = { showShakeSerendipitySheet = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("feed_kinetic_shuffle_pill"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shuffle,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.shake_serendipity_banner_active),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                                ProfileGlassPill(
                                    activeBright = true,
                                    onClick = { viewModel.restoreRankedFeedOrder() },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("feed_restore_shuffle_pill"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Restore,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.shake_serendipity_banner_restore),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        item(key = "offline_banner") {
                            OfflineErrorBanner(
                                message = if (state.isOffline) {
                                    stringResource(R.string.feed_offline_banner)
                                } else {
                                    state.errorMessage.orEmpty()
                                },
                                onRetry = { viewModel.loadFeed(initial = false) },
                            )
                        }
                    }

                    when {
                        state.isInitialLoading -> {
                            items(3, key = { "skeleton_$it" }) {
                                FeedSkeletonCard()
                            }
                        }

                        state.posts.isEmpty() -> {
                            item(key = "empty_feed") {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 32.dp, vertical = 64.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoLibrary,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(48.dp),
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    Text(
                                        text = stringResource(R.string.feed_empty_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(
                                            if (state.feedFilter == FeedFilter.FOLLOWING) {
                                                R.string.feed_empty_following
                                            } else {
                                                R.string.feed_empty_subtitle
                                            },
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(Modifier.height(20.dp))
                                    if (state.feedFilter == FeedFilter.FOLLOWING) {
                                        ProfileGlassPill(
                                            activeBright = true,
                                            onClick = { viewModel.setFeedFilter(FeedFilter.FOR_YOU) },
                                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                        ) {
                                            Text(
                                                text = "Browse For You",
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                        }
                                    } else {
                                        ProfileGlassPill(
                                            activeBright = true,
                                            onClick = onCreateClick,
                                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                            modifier = Modifier.testTag("empty_feed_create_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.feed_empty_action),
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            items(state.posts, key = { it.id }) { post ->
                                DisposableEffect(post.id) {
                                    val entryTime = System.currentTimeMillis()
                                    onDispose {
                                        val elapsedMs = System.currentTimeMillis() - entryTime
                                        val dwellSec = (elapsedMs / 1000L).coerceAtLeast(1L)
                                        val wasSkipped = elapsedMs < 800L
                                        viewModel.recordPostDwell(
                                            authorUsername = post.authorUsername,
                                            isVideo = post.mediaType == MediaType.VIDEO,
                                            dwellSeconds = dwellSec,
                                            wasLiked = false,
                                            wasSkipped = wasSkipped,
                                        )
                                    }
                                }

                                val resolvedRecipe = remember(post.id, savedRemixRecipes) {
                                    RemixStyleHelper.resolveRecipeForPost(post, savedRemixRecipes)
                                }

                                FeedPostCard(
                                    post = post,
                                    isOwnPost = post.userId == currentUserId,
                                    isActiveVideo = activeVideoTarget?.postId == post.id && !isOverlayBlockingVideo,
                                    isMuted = state.isMuted,
                                    videoController = videoController,
                                    onAuthorClick = onAuthorClick,
                                    onLikeToggle = { viewModel.onLikeToggle(post.id) },
                                    onDoubleTapLike = { viewModel.onLikeToggle(post.id, onlyLikeIfUnliked = true) },
                                    onCommentClick = { viewModel.openComments(post.id) },
                                    onShareClick = { onSharePost(post) },
                                    onSaveToggle = { viewModel.onSaveToggle(post.id) },
                                    onToggleMute = viewModel::toggleMute,
                                    onEditRequest = { editingPost = post },
                                    onDeleteRequest = { deletingPost = post },
                                    onReportRequest = { reportingPost = post },
                                    onBlockRequest = { blockingPost = post },
                                    onArchiveRequest = { viewModel.archivePost(post.id) },
                                    isDeveloper = isDeveloper,
                                    remixRecipe = resolvedRecipe,
                                    onRemixLook = onRemixLook,
                                    enable3DDepth = global3DDepthEnabled,
                                    onManageAutoDmRequest = { editingAutoDmPost = post },
                                    onUnlockTimeCapsuleEarly = { viewModel.unlockTimeCapsuleEarly(post.id) },
                                    onActiveSlideChanged = { slideIdx ->
                                        activeCarouselSlides[post.id] = slideIdx
                                    },
                                    onMediaTap = { slideIndex ->
                                        val tappedSlide = post.effectiveMediaItems.getOrNull(slideIndex)
                                        if (tappedSlide?.mediaType == MediaType.VIDEO) {
                                            onOpenVideoInReels(post.id)
                                        } else {
                                            fullScreenPhotoTarget = post to slideIndex
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Subtle status bar scrim only (header scrolls away cleanly with feed)
        val statusBarScrim = remember(isLight) {
            if (isLight) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF).copy(alpha = 0.85f),
                        Color.Transparent,
                    ),
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF000000).copy(alpha = 0.82f),
                        Color.Transparent,
                    ),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(statusBarTopPadding + 8.dp)
                .background(statusBarScrim)
                .align(Alignment.TopCenter),
        )
    }

    // Full-Screen 24-Hour Story Viewer
    state.activeStoryGroupIndex?.let { startIndex ->
        StoryViewerDialog(
            storyGroups = state.stories,
            initialGroupIndex = startIndex,
            currentUserId = currentUserId,
            onDismiss = viewModel::dismissStoryViewer,
            onMarkViewed = viewModel::markStoryViewed,
            onDeleteStory = viewModel::deleteStory,
            onReplyStory = viewModel::replyToStory,
            onOpenAuthor = onAuthorClick,
            isDeveloper = isDeveloper,
        )
    }

    fullScreenPhotoTarget?.let { (photoPost, slideIdx) ->
        FullScreenPhotoViewerDialog(
            post = photoPost,
            initialPage = slideIdx,
            onDismiss = { fullScreenPhotoTarget = null },
            onOpenVideoInReels = { target -> onOpenVideoInReels(target.id) },
        )
    }

    CommentsBottomSheet(
        state = commentsState,
        currentUserId = currentUserId,
        onDismiss = viewModel::dismissComments,
        onDraftChange = viewModel::onCommentDraftChanged,
        onSubmit = { viewModel.submitComment() },
        onDeleteComment = viewModel::deleteComment,
        onAuthorClick = { authorId ->
            viewModel.dismissComments()
            onAuthorClick(authorId)
        },
        isDeveloper = isDeveloper,
        onFollowAndUnlockAutoDm = { viewModel.completeAutoDmFollowAndUnlock() },
        onOpenAutoDmChat = { creatorId, creatorUsername ->
            viewModel.dismissComments()
            onAutoDmDelivered()
            onOpenAutoDmChat(creatorId, creatorUsername)
        },
        onDismissAutoDmBanner = viewModel::dismissAutoDmCommentBanner,
    )

    editingAutoDmPost?.let { targetPost ->
        AutoDmRuleEditorSheet(
            initialRule = targetPost.autoDmRule ?: AutoDmRule(postId = targetPost.id, enabled = true),
            postId = targetPost.id,
            creatorHandle = targetPost.authorUsername,
            onDismiss = { editingAutoDmPost = null },
            onSave = { updatedRule ->
                viewModel.savePostAutoDmRule(targetPost.id, updatedRule)
                editingAutoDmPost = null
            },
        )
    }

    editingPost?.let { post ->
        EditPostDialog(
            initialCaption = post.caption,
            initialLocation = post.location,
            onDismiss = { editingPost = null },
            onSave = { caption, location ->
                viewModel.editPost(post.id, caption, location)
                editingPost = null
            },
        )
    }

    deletingPost?.let { post ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.dialog_delete_title),
            body = stringResource(R.string.dialog_delete_body),
            confirmLabel = stringResource(R.string.action_delete_post),
            onDismiss = { deletingPost = null },
            onConfirm = {
                viewModel.deletePost(post.id)
                deletingPost = null
            },
        )
    }

    reportingPost?.let { post ->
        ReportContentDialog(
            onDismiss = { reportingPost = null },
            onSubmit = { reason ->
                viewModel.reportPost(post.id, post.userId, reason)
                reportingPost = null
            },
        )
    }

    blockingPost?.let { post ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.dialog_block_title, post.authorUsername),
            body = stringResource(R.string.dialog_block_body),
            confirmLabel = stringResource(R.string.action_block_user),
            onDismiss = { blockingPost = null },
            onConfirm = {
                viewModel.blockUser(post.userId, post.authorUsername)
                blockingPost = null
            },
        )
    }

    if (showAmbientLightSheet) {
        AmbientLightSheet(
            onDismiss = { showAmbientLightSheet = false },
        )
    }

    if (showShakeSerendipitySheet) {
        ShakeSerendipitySheet(
            posts = state.posts,
            onDismiss = { showShakeSerendipitySheet = false },
            onJumpToPost = { targetPost ->
                val postIndex = state.posts.indexOfFirst { it.id == targetPost.id }
                if (postIndex >= 0) {
                    val headerOffset = 3 +
                        (if (state.feedFilter == FeedFilter.FOR_YOU) 1 else 0) +
                        (if (state.isKineticallyShuffled) 1 else 0) +
                        (if (!state.errorMessage.isNullOrBlank()) 1 else 0)
                    coroutineScope.launch {
                        listState.animateScrollToItem(index = postIndex + headerOffset)
                    }
                }
            },
            onShuffleFeed = { spotlightId ->
                viewModel.applyKineticShuffle(spotlightPostId = spotlightId)
                coroutineScope.launch {
                    val topPostIndex = 3 +
                        (if (state.feedFilter == FeedFilter.FOR_YOU) 1 else 0) +
                        1 + // kinetic shuffle banner
                        (if (!state.errorMessage.isNullOrBlank()) 1 else 0)
                    listState.animateScrollToItem(index = topPostIndex)
                }
            },
        )
    }

    if (showSpatialLabsSheet) {
        SpatialLabsHubSheet(
            onDismiss = { showSpatialLabsSheet = false },
            onOpenAmbientLight = { showAmbientLightSheet = true },
            onOpenShakeSerendipity = { showShakeSerendipitySheet = true },
            onOpenOfflineMesh = onOpenOfflineMesh,
            onOpenDigitalTwin = onOpenDigitalTwin,
            onOpenSilentBeam = onOpenSilentBeam,
            onOpenHandshakeQr = onOpenHandshakeQr,
            onOpenSwarmAudio = onOpenSwarmAudio,
            onOpenAlgorithmTuning = onOpenAlgorithmSheet,
            onTriggerFluidPulse = { fluidPhysicsManager?.triggerShakeTestImpulse() },
            onOpenOpticalLens = onOpenOpticalLens,
            onOpenBinauralRadar = onOpenBinauralRadar,
            onOpenLiveCanvas = onOpenLiveCanvas,
            onOpenAiDirector = onOpenAiDirector,
            onOpenHapticOrb = onOpenHapticOrb,
            onOpenLiFi = onOpenLiFi,
            onOpenRamPhantom = onOpenRamPhantom,
            onOpenLivePpg = onOpenLivePpg,
        )
    }
}
