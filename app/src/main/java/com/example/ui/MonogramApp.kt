package com.example.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.R
import com.example.domain.BackdropConfig
import com.example.domain.CallScope
import com.example.domain.CallType
import com.example.domain.CreateContentMode
import com.example.domain.FounderPassState
import com.example.domain.HandshakeCodec
import com.example.domain.HandshakePayload
import com.example.domain.HandshakeType
import com.example.domain.NotificationDeepLink
import com.example.domain.PasskeyConfig
import com.example.domain.PasskeyType
import com.example.domain.RemixStyleRecipe
import com.example.domain.ThemeMode
import com.example.domain.UltrasonicBeamType
import com.example.domain.UserSession
import com.example.ui.components.ActiveCallOverlay
import com.example.ui.components.AlgorithmDeciderSheet
import com.example.ui.components.CinematicLiquidGlassNavBar
import com.example.ui.components.CinematicNavTab
import com.example.ui.components.CoWatchPiPOverlay
import com.example.ui.components.DeveloperFaceLockScreen
import com.example.ui.components.DeveloperVaultSheet
import com.example.ui.components.DigitalTwinLaunchContext
import com.example.ui.components.DigitalTwinLaunchTab
import com.example.ui.components.DigitalTwinSheet
import com.example.ui.components.FloatingGlassNavRail
import com.example.ui.components.FounderGenesisPassOverlay
import com.example.ui.components.GlassNavTabItem
import com.example.ui.components.HandshakeCardSheet
import com.example.ui.components.InAppNotificationBanner
import com.example.ui.components.IncomingCallOverlay
import com.example.ui.components.LiquidRibbonStudioBackdrop
import com.example.ui.components.LocalAmbientLightManager
import com.example.ui.components.LocalDepthEstimator
import com.example.ui.components.LocalFluidPhysicsManager
import com.example.ui.components.LocalGyroTiltManager
import com.example.ui.components.LocalHapticPulseManager
import com.example.ui.components.LocalShakeSerendipityManager
import com.example.ui.components.LocalSteganographyManager
import com.example.ui.components.LocalVoiceSpeechEngine
import com.example.ui.components.BinauralRadarDialog
import com.example.ui.components.DecoyVaultShell
import com.example.ui.components.HapticOrbLabDialog
import com.example.ui.components.LiFiOpticalDialog
import com.example.ui.components.LiveCanvasScratchpadDialog
import com.example.ui.components.LivePpgPulseDialog
import com.example.ui.components.OpticalRefractionLensDialog
import com.example.ui.components.PasskeyLockScreen
import com.example.ui.components.PasskeySetupSheet
import com.example.ui.components.RamPhantomDialog
import com.example.ui.components.SharePostBottomSheet
import com.example.ui.components.SwarmAudioLaunchContext
import com.example.ui.components.SwarmAudioSheet
import com.example.ui.components.UltrasonicBeamLaunchContext
import com.example.ui.components.UltrasonicBeamSheet
import com.example.ui.photoeditor.PhotoEditorOverlay
import com.example.ui.photoeditor.RemixStyleHelper
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CreatePostScreen
import com.example.ui.screens.DeveloperMonitorScreen
import com.example.ui.screens.DirectChatScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.GroupChatScreen
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.MessagesInboxScreen
import com.example.ui.screens.OfflineMeshScreen
import com.example.ui.screens.PostDetailScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReelsScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SetupRequiredScreen
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.CallViewModel
import com.example.ui.viewmodel.CreatePostViewModel
import com.example.ui.viewmodel.DeveloperMonitorViewModel
import com.example.ui.viewmodel.DiscoverViewModel
import com.example.ui.viewmodel.FeedViewModel
import com.example.ui.viewmodel.OfflineMeshViewModel
import com.example.ui.viewmodel.ProfileViewModel
import com.example.ui.viewmodel.SearchViewModel
import com.example.ui.viewmodel.SessionState
import com.example.ui.viewmodel.SessionViewModel
import com.example.ui.viewmodel.SocialHubViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object MonogramRoutes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val DISCOVER = "discover"
    const val CREATE = "create"
    const val REELS = "reels"
    const val MY_PROFILE = "my_profile"
    const val USER_PROFILE = "profile/{userId}"
    const val POST_DETAIL = "post/{postId}"
    const val MESSAGES_INBOX = "messages"
    const val DIRECT_CHAT = "chat/{partnerId}/{partnerUsername}?avatar={partnerAvatar}"
    const val GROUP_CHAT = "group_chat/{groupId}/{groupName}"
    const val ACTIVITY = "activity"
    const val OFFLINE_MESH = "offline_mesh"
    const val DEV_MONITOR = "dev_monitor"

    fun userProfile(userId: String) = "profile/$userId"
    fun postDetail(postId: String) = "post/$postId"
    fun directChat(partnerId: String, partnerUsername: String, partnerAvatarUrl: String?): String {
        val safeUsername = partnerUsername.trim().ifBlank { "user" }
        val encodedUsername = Uri.encode(safeUsername)
        val encodedAvatar = Uri.encode(partnerAvatarUrl.orEmpty())
        return "chat/$partnerId/$encodedUsername?avatar=$encodedAvatar"
    }
    fun groupChat(groupId: String, groupName: String): String {
        val encodedName = Uri.encode(groupName.trim().ifBlank { "Group" })
        return "group_chat/$groupId/$encodedName"
    }
}

private data class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val TopLevelTabs = listOf(
    TopLevelTab(
        route = MonogramRoutes.HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_tab_home",
    ),
    TopLevelTab(
        route = MonogramRoutes.DISCOVER,
        labelRes = R.string.nav_explore,
        selectedIcon = Icons.Filled.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_tab_explore",
    ),
    TopLevelTab(
        route = MonogramRoutes.CREATE,
        labelRes = R.string.nav_create,
        selectedIcon = Icons.Filled.AddBox,
        unselectedIcon = Icons.Outlined.AddBox,
        testTag = "nav_tab_create",
    ),
    TopLevelTab(
        route = MonogramRoutes.REELS,
        labelRes = R.string.nav_reels,
        selectedIcon = Icons.Filled.VideoLibrary,
        unselectedIcon = Icons.Outlined.VideoLibrary,
        testTag = "nav_tab_reels",
    ),
    TopLevelTab(
        route = MonogramRoutes.MESSAGES_INBOX,
        labelRes = R.string.nav_chat,
        selectedIcon = Icons.Filled.ChatBubble,
        unselectedIcon = Icons.Outlined.ChatBubbleOutline,
        testTag = "nav_tab_chat",
    ),
    TopLevelTab(
        route = MonogramRoutes.MY_PROFILE,
        labelRes = R.string.nav_profile,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person,
        testTag = "nav_tab_profile",
    ),
)

private val DeveloperMonitorTabItem = TopLevelTab(
    route = MonogramRoutes.DEV_MONITOR,
    labelRes = R.string.nav_monitor,
    selectedIcon = Icons.Filled.Shield,
    unselectedIcon = Icons.Outlined.Shield,
    testTag = "nav_tab_dev_monitor",
)

@Composable
fun MonogramRoot(
    container: AppContainer,
    widthSizeClass: WindowWidthSizeClass,
    sessionViewModel: SessionViewModel,
    pendingDeepLink: NotificationDeepLink? = null,
    onDeepLinkConsumed: () -> Unit = {},
    pendingHandshakeUri: String? = null,
    onHandshakeConsumed: () -> Unit = {},
) {
    val sessionState by sessionViewModel.sessionState.collectAsStateWithLifecycle()
    val savedAccounts by sessionViewModel.savedAccounts.collectAsStateWithLifecycle()
    val isAddingAccount by sessionViewModel.isAddingAccount.collectAsStateWithLifecycle()
    val authForm by sessionViewModel.authForm.collectAsStateWithLifecycle()
    val themeMode by sessionViewModel.themeMode.collectAsStateWithLifecycle()
    val backdropConfig by sessionViewModel.backdropConfig.collectAsStateWithLifecycle()
    val founderPassState by sessionViewModel.founderPassState.collectAsStateWithLifecycle()
    val passkeyConfig by sessionViewModel.passkeyConfig.collectAsStateWithLifecycle()
    val isAppLocked by sessionViewModel.isAppLocked.collectAsStateWithLifecycle()
    val isDecoySandboxActive by sessionViewModel.isDecoySandboxActive.collectAsStateWithLifecycle()
    val passkeyUnlockError by sessionViewModel.passkeyUnlockError.collectAsStateWithLifecycle()
    val developerVault by sessionViewModel.developerVault.collectAsStateWithLifecycle()
    val isDeveloperFaceLocked by sessionViewModel.isDeveloperFaceLocked.collectAsStateWithLifecycle()
    val developerFaceLockError by sessionViewModel.developerFaceLockError.collectAsStateWithLifecycle()
    val pendingFounderPassSession by sessionViewModel.pendingFounderPassSession.collectAsStateWithLifecycle()
    val tiltSample by container.gyroTiltManager.tilt.collectAsStateWithLifecycle()
    val fluidState by container.fluidPhysicsManager.state.collectAsStateWithLifecycle()
    val ambientLightState by container.ambientLightManager.state.collectAsStateWithLifecycle()
    val rootLifecycleOwner = LocalLifecycleOwner.current

    val rootFluidScrollConnection = remember(container.fluidPhysicsManager) {
        var lastScrollEventNs = 0L
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (kotlin.math.abs(consumed.y) > 0.5f) {
                    val nowNs = System.nanoTime()
                    val dtSec = if (lastScrollEventNs == 0L) {
                        0.016f
                    } else {
                        ((nowNs - lastScrollEventNs) * 1e-9f).coerceIn(0.004f, 0.06f)
                    }
                    lastScrollEventNs = nowNs
                    container.fluidPhysicsManager.onScrollDelta(consumed.y, dtSec)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }

    DisposableEffect(
        rootLifecycleOwner,
        container.gyroTiltManager,
        container.fluidPhysicsManager,
        container.ambientLightManager,
        container.shakeSerendipityManager,
    ) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    container.gyroTiltManager.startListening()
                    container.fluidPhysicsManager.startListening()
                    container.ambientLightManager.startListening()
                    container.shakeSerendipityManager.startListening()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    container.gyroTiltManager.stopListening()
                    container.fluidPhysicsManager.stopListening()
                    container.ambientLightManager.stopListening()
                    container.shakeSerendipityManager.stopListening()
                }
                else -> Unit
            }
        }
        rootLifecycleOwner.lifecycle.addObserver(observer)
        if (rootLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            container.gyroTiltManager.startListening()
            container.fluidPhysicsManager.startListening()
            container.ambientLightManager.startListening()
            container.shakeSerendipityManager.startListening()
        }
        onDispose {
            rootLifecycleOwner.lifecycle.removeObserver(observer)
            container.gyroTiltManager.stopListening()
            container.fluidPhysicsManager.stopListening()
            container.ambientLightManager.stopListening()
            container.shakeSerendipityManager.stopListening()
        }
    }

    CompositionLocalProvider(
        LocalGyroTiltManager provides container.gyroTiltManager,
        LocalDepthEstimator provides container.depthEstimator,
        LocalVoiceSpeechEngine provides container.voiceSpeechEngine,
        LocalHapticPulseManager provides container.hapticPulseManager,
        LocalFluidPhysicsManager provides container.fluidPhysicsManager,
        LocalAmbientLightManager provides container.ambientLightManager,
        LocalShakeSerendipityManager provides container.shakeSerendipityManager,
        LocalSteganographyManager provides container.steganographyManager,
    ) {
        LiquidRibbonStudioBackdrop(
            backdropConfig = backdropConfig,
            tiltX = tiltSample.tiltX,
            tiltY = tiltSample.tiltY,
            fluidState = fluidState,
            ambientLightState = ambientLightState,
            modifier = Modifier.nestedScroll(rootFluidScrollConnection),
        ) {
        when (val state = sessionState) {
            SessionState.Loading -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(30.dp))
                }
            }
            SessionState.NeedsSetup -> {
                SetupRequiredScreen(onRecheck = sessionViewModel::recheckConfiguration)
            }
            SessionState.Unauthenticated -> {
                AuthScreen(
                    formState = authForm,
                    onModeChange = sessionViewModel::setAuthMode,
                    onUsernameChange = sessionViewModel::onUsernameChanged,
                    onPinChange = sessionViewModel::onPinChanged,
                    onFounderCodeChange = sessionViewModel::onFounderCodeChanged,
                    onSubmit = sessionViewModel::submitAuth,
                    onOpenDeveloperVault = sessionViewModel::openDeveloperVault,
                    themeMode = themeMode,
                    onToggleTheme = sessionViewModel::toggleTheme,
                    savedAccounts = savedAccounts,
                    onQuickSwitchAccount = sessionViewModel::switchAccount,
                    onRemoveSavedAccount = sessionViewModel::removeSavedAccount,
                )
                DeveloperVaultSheet(
                    state = developerVault,
                    onPasswordChange = sessionViewModel::onDevPasswordChanged,
                    onConfirmPasswordChange = sessionViewModel::onDevConfirmPasswordChanged,
                    onDismiss = sessionViewModel::closeDeveloperVault,
                    onValidateBeforeFace = sessionViewModel::validateDeveloperVaultInput,
                    onFaceError = sessionViewModel::setDeveloperVaultError,
                    onFaceVerifiedSubmit = sessionViewModel::completeDeveloperAuthAfterFaceVerified,
                )
            }
            is SessionState.Authenticated -> {
                if (state.session.isDeveloper && isDeveloperFaceLocked) {
                    DeveloperFaceLockScreen(
                        errorMessage = developerFaceLockError,
                        onUnlocked = sessionViewModel::unlockDeveloperWithFace,
                        onError = sessionViewModel::setDeveloperFaceLockError,
                        onSignOut = sessionViewModel::logout,
                    )
                } else if (isAppLocked && passkeyConfig.isEnabled) {
                    PasskeyLockScreen(
                        username = state.session.username,
                        passkeyConfig = passkeyConfig,
                        errorMessage = passkeyUnlockError,
                        onVerifyLocalSecret = sessionViewModel::unlockWithLocalSecret,
                        onBiometricUnlocked = sessionViewModel::unlockWithBiometric,
                        onFallbackLogout = sessionViewModel::logout,
                    )
                } else if (isDecoySandboxActive) {
                    DecoyVaultShell(
                        themeMode = themeMode,
                        onToggleTheme = sessionViewModel::toggleTheme,
                        onLockAppNow = sessionViewModel::lockAppNow,
                    )
                } else if (isAddingAccount) {
                    AuthScreen(
                        formState = authForm,
                        onModeChange = sessionViewModel::setAuthMode,
                        onUsernameChange = sessionViewModel::onUsernameChanged,
                        onPinChange = sessionViewModel::onPinChanged,
                        onFounderCodeChange = sessionViewModel::onFounderCodeChanged,
                        onSubmit = sessionViewModel::submitAuth,
                        onOpenDeveloperVault = sessionViewModel::openDeveloperVault,
                        themeMode = themeMode,
                        onToggleTheme = sessionViewModel::toggleTheme,
                        isAddingAccount = true,
                        onCancelAddAccount = sessionViewModel::cancelAddAccount,
                    )
                    DeveloperVaultSheet(
                        state = developerVault,
                        onPasswordChange = sessionViewModel::onDevPasswordChanged,
                        onConfirmPasswordChange = sessionViewModel::onDevConfirmPasswordChanged,
                        onDismiss = sessionViewModel::closeDeveloperVault,
                        onValidateBeforeFace = sessionViewModel::validateDeveloperVaultInput,
                        onFaceError = sessionViewModel::setDeveloperVaultError,
                        onFaceVerifiedSubmit = sessionViewModel::completeDeveloperAuthAfterFaceVerified,
                    )
                } else {
                    key(state.session.userId) {
                        AuthenticatedMonogramShell(
                            session = state.session,
                            savedAccounts = savedAccounts,
                            themeMode = themeMode,
                            backdropConfig = backdropConfig,
                            founderPassState = founderPassState,
                            passkeyConfig = passkeyConfig,
                            container = container,
                            widthSizeClass = widthSizeClass,
                            pendingDeepLink = pendingDeepLink,
                            onDeepLinkConsumed = onDeepLinkConsumed,
                            pendingHandshakeUri = pendingHandshakeUri,
                            onHandshakeConsumed = onHandshakeConsumed,
                            onToggleTheme = sessionViewModel::toggleTheme,
                            onPickBackdropPhoto = sessionViewModel::setCustomBackdropPhoto,
                            onBackdropBlurChanged = sessionViewModel::setBackdropBlurDp,
                            onResetBackdrop = sessionViewModel::clearBackdropPhoto,
                            onMarkFounderCodeSent = sessionViewModel::markFounderCodeSent,
                            onRedeemFounderCode = sessionViewModel::redeemFounderCode,
                            onSavePasskey = { type, secret -> sessionViewModel.savePasskey(type, secret) },
                            onTogglePasskeyLockOnOpen = sessionViewModel::setPasskeyLockOnOpen,
                            onLockAppNow = sessionViewModel::lockAppNow,
                            onClearPasskey = { sessionViewModel.clearPasskey() },
                            onSaveDecoyPasskey = { type, secret, targetId ->
                                sessionViewModel.saveDecoyPasskey(type, secret, targetId)
                            },
                            onClearDecoyPasskey = { sessionViewModel.clearDecoyPasskey() },
                            onLogout = sessionViewModel::logout,
                            onAccountDeleted = sessionViewModel::onAccountDeleted,
                            onLockDeveloper = sessionViewModel::lockDeveloperNow,
                            onSwitchAccount = sessionViewModel::switchAccount,
                            onRemoveAccount = sessionViewModel::removeSavedAccount,
                            onAddAccount = sessionViewModel::beginAddAccount,
                        )
                    }
                    val arrivalPass = pendingFounderPassSession
                    if (arrivalPass != null && arrivalPass.userId == state.session.userId) {
                        FounderGenesisPassOverlay(
                            session = arrivalPass,
                            onContinue = sessionViewModel::dismissFounderPassArrival,
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun AuthenticatedMonogramShell(
    session: UserSession,
    savedAccounts: List<UserSession>,
    themeMode: ThemeMode,
    backdropConfig: BackdropConfig,
    founderPassState: FounderPassState,
    passkeyConfig: PasskeyConfig,
    container: AppContainer,
    widthSizeClass: WindowWidthSizeClass,
    pendingDeepLink: NotificationDeepLink?,
    onDeepLinkConsumed: () -> Unit,
    pendingHandshakeUri: String?,
    onHandshakeConsumed: () -> Unit,
    onToggleTheme: () -> Unit,
    onPickBackdropPhoto: (Uri) -> Unit,
    onBackdropBlurChanged: (Float) -> Unit,
    onResetBackdrop: () -> Unit,
    onMarkFounderCodeSent: (String) -> Unit,
    onRedeemFounderCode: (String, (Boolean) -> Unit) -> Unit,
    onSavePasskey: (PasskeyType, String) -> Unit,
    onTogglePasskeyLockOnOpen: (Boolean) -> Unit,
    onLockAppNow: () -> Unit,
    onClearPasskey: () -> Unit,
    onSaveDecoyPasskey: (PasskeyType, String, String) -> Unit,
    onClearDecoyPasskey: () -> Unit,
    onLogout: () -> Unit,
    onAccountDeleted: () -> Unit = {},
    onLockDeveloper: () -> Unit = {},
    onSwitchAccount: (String) -> Unit = {},
    onRemoveAccount: (String) -> Unit = {},
    onAddAccount: (AuthMode) -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val useNavRail = widthSizeClass == WindowWidthSizeClass.Expanded
    val extendedColors = LocalMonogramColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    val feedViewModel: FeedViewModel = viewModel(
        key = "feed_${session.userId}",
        factory = FeedViewModel.Factory(container.repository),
    )
    val createViewModel: CreatePostViewModel = viewModel(
        key = "create_${session.userId}",
        factory = CreatePostViewModel.Factory(
            repository = container.repository,
            mediaProcessor = container.mediaProcessor,
            aiStudioRepository = container.aiStudioRepository,
            aiDirectorEngine = container.aiDirectorEngine,
            steganographyManager = container.steganographyManager,
        ),
    )
    val searchViewModel: SearchViewModel = viewModel(
        key = "search_${session.userId}",
        factory = SearchViewModel.Factory(container.repository, container.aiStudioRepository),
    )
    val discoverViewModel: DiscoverViewModel = viewModel(
        key = "discover_${session.userId}",
        factory = DiscoverViewModel.Factory(container.repository, container.aiStudioRepository),
    )
    val profileViewModel: ProfileViewModel = viewModel(
        key = "profile_${session.userId}",
        factory = ProfileViewModel.Factory(container.repository),
    )
    val socialHubViewModel: SocialHubViewModel = viewModel(
        key = "social_${session.userId}",
        factory = SocialHubViewModel.Factory(
            repository = container.repository,
            realtimeClient = container.realtimeClient,
            voiceSpeechEngine = container.voiceSpeechEngine,
            groupCanvasSyncEngine = container.groupCanvasSyncEngine,
            ghostShieldManager = container.ghostModeShieldManager,
        ),
    )
    val callViewModel: CallViewModel = viewModel(
        key = "call_${session.userId}",
        factory = CallViewModel.Factory(container.repository, container.realtimeClient),
    )
    val offlineMeshViewModel: OfflineMeshViewModel = viewModel(
        key = "mesh_${session.userId}",
        factory = OfflineMeshViewModel.Factory(container.offlineMeshManager),
    )
    val developerMonitorViewModel: DeveloperMonitorViewModel? = if (session.isDeveloper) {
        viewModel(
            key = "dev_monitor_${session.userId}",
            factory = DeveloperMonitorViewModel.Factory(container.repository),
        )
    } else null

    val feedUiState by feedViewModel.uiState.collectAsStateWithLifecycle()
    val messagesState by socialHubViewModel.messagesState.collectAsStateWithLifecycle()
    val offlineMeshState by offlineMeshViewModel.uiState.collectAsStateWithLifecycle()
    val activityState by socialHubViewModel.activityState.collectAsStateWithLifecycle()
    val shareState by socialHubViewModel.shareState.collectAsStateWithLifecycle()
    val pushNotificationsEnabled by socialHubViewModel.pushNotificationsEnabled.collectAsStateWithLifecycle()
    val liveNotificationBanner by socialHubViewModel.liveNotificationBanner.collectAsStateWithLifecycle()
    val callState by callViewModel.uiState.collectAsStateWithLifecycle()
    val algorithmPrefs by profileViewModel.algorithmPreferences.collectAsStateWithLifecycle()
    val algorithmTelemetry by profileViewModel.algorithmTelemetry.collectAsStateWithLifecycle()

    // Global modal states for Viral/Native/Security features
    var showHandshakeSheet by remember { mutableStateOf(false) }
    var silentBeamContext by remember { mutableStateOf<UltrasonicBeamLaunchContext?>(null) }
    var digitalTwinContext by remember { mutableStateOf<DigitalTwinLaunchContext?>(null) }
    var swarmAudioContext by remember { mutableStateOf<SwarmAudioLaunchContext?>(null) }
    var showAlgorithmSheet by remember { mutableStateOf(false) }
    var showPasskeySetupSheet by remember { mutableStateOf(false) }
    var lastVerifiedBpm by remember(session.userId) { mutableIntStateOf(72) }
    var activeOpticalLensInfo by remember { mutableStateOf<Triple<String, String, Float>?>(null) }
    var showBinauralRadar by remember { mutableStateOf(false) }
    var showLiveCanvas by remember { mutableStateOf(false) }
    var showHapticOrbLab by remember { mutableStateOf(false) }
    var showLiFiDialog by remember { mutableStateOf(false) }
    var showRamPhantom by remember { mutableStateOf(false) }
    var showLivePpg by remember { mutableStateOf(false) }
    var triggerAiDirectorOnCreate by remember { mutableStateOf(false) }
    var ownPublicKeyB64 by remember(session.userId) { mutableStateOf<String?>(null) }
    var ownSafetyFingerprint by remember(session.userId) { mutableStateOf<String?>(null) }

    // One-Tap Remix Look state
    var pendingRemixRecipe by remember { mutableStateOf<RemixStyleRecipe?>(null) }
    var activeRemixPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var activeRemixRecipe by remember { mutableStateOf<RemixStyleRecipe?>(null) }

    val remixPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val recipe = pendingRemixRecipe
        pendingRemixRecipe = null
        if (uri != null && recipe != null) {
            activeRemixPhotoUri = uri
            activeRemixRecipe = recipe
        }
    }

    val appContext = LocalContext.current
    val fcmSyncScope = rememberCoroutineScope()

    LaunchedEffect(session.userId) {
        ownPublicKeyB64 = socialHubViewModel.getOwnPublicKeyB64()
        ownSafetyFingerprint = socialHubViewModel.getSafetyFingerprint(null)
        container.repository.refreshFcmTokenSafely(appContext, fcmSyncScope)
    }

    var hasSystemNotificationPermission by remember {
        mutableStateOf(container.repository.hasSystemNotificationPermission())
    }
    var requestedNotificationPermissionOnce by remember(session.userId) {
        mutableStateOf(false)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasSystemNotificationPermission = granted || container.repository.hasSystemNotificationPermission()
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasSystemNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(session.userId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasSystemNotificationPermission &&
            !requestedNotificationPermissionOnce
        ) {
            requestedNotificationPermissionOnce = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Live session-scoped notification polling: strictly alerts only the active local user
    LaunchedEffect(session.userId) {
        delay(1_200L)
        while (isActive) {
            socialHubViewModel.pollNotificationsForSession(session.userId)
            delay(10_000L)
        }
    }

    LaunchedEffect(feedViewModel) {
        feedViewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(discoverViewModel) {
        discoverViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(profileViewModel) {
        profileViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(socialHubViewModel) {
        socialHubViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    // Live session-scoped incoming/active call polling
    LaunchedEffect(session.userId, session.username) {
        callViewModel.setCurrentUser(session.userId, session.username)
        delay(400L)
        while (isActive) {
            callViewModel.pollIncomingCallsOnce(session.userId)
            delay(1_500L)
        }
    }

    DisposableEffect(lifecycleOwner, session.userId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                coroutineScope.launch {
                    callViewModel.pollIncomingCallsOnce(session.userId)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(callViewModel) {
        callViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(developerMonitorViewModel) {
        developerMonitorViewModel?.events?.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    fun navigateToTab(route: String) {
        if (currentRoute == route) return
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openProfile(userId: String) {
        if (userId == session.userId) {
            navigateToTab(MonogramRoutes.MY_PROFILE)
        } else {
            navController.navigate(MonogramRoutes.userProfile(userId))
        }
    }

    fun openCreateWithMode(mode: CreateContentMode) {
        createViewModel.setContentMode(mode)
        navigateToTab(MonogramRoutes.CREATE)
    }

    fun handleHandshakePayload(payload: HandshakePayload) {
        if (payload.isExpired) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("That 24-hour handshake drop has expired.")
            }
            return
        }
        val pubKey = payload.publicKeyB64
        if (!pubKey.isNullOrBlank() && payload.targetId.isNotBlank() && payload.targetId != session.userId) {
            socialHubViewModel.verifyPeerPublicKey(
                peerUserId = payload.targetId,
                publicKeyB64 = pubKey,
                peerUsername = payload.label,
            )
        }
        when (payload.type) {
            HandshakeType.PROFILE -> {
                if (payload.targetId.isNotBlank()) openProfile(payload.targetId)
            }
            HandshakeType.CHAT -> {
                if (payload.targetId.isNotBlank()) {
                    navController.navigate(
                        MonogramRoutes.directChat(
                            partnerId = payload.targetId,
                            partnerUsername = payload.label.ifBlank { "friend" },
                            partnerAvatarUrl = null,
                        ),
                    )
                }
            }
            HandshakeType.GROUP_DROP -> {
                if (payload.targetId.isNotBlank()) {
                    navController.navigate(
                        MonogramRoutes.groupChat(
                            groupId = payload.targetId,
                            groupName = payload.label.ifBlank { "Event Photo Drop" },
                        ),
                    )
                }
            }
        }
    }

    // Handle NFC tap or monogram://handshake deep link
    LaunchedEffect(pendingHandshakeUri, session.userId) {
        val rawUri = pendingHandshakeUri ?: return@LaunchedEffect
        val payload = HandshakeCodec.parseUri(rawUri)
        if (payload != null) {
            handleHandshakePayload(payload)
        }
        onHandshakeConsumed()
    }

    // Only honor notification taps targeted to the currently active local user session
    LaunchedEffect(pendingDeepLink, session.userId) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        if (link.targetUserId == session.userId) {
            if (!link.callId.isNullOrBlank()) {
                callViewModel.pollIncomingCallsOnce(session.userId)
            } else {
                when {
                    !link.dmPartnerId.isNullOrBlank() -> {
                        navController.navigate(
                            MonogramRoutes.directChat(
                                partnerId = link.dmPartnerId,
                                partnerUsername = link.dmPartnerUsername ?: "friend",
                                partnerAvatarUrl = null,
                            ),
                        )
                    }
                    link.openMessages -> navigateToTab(MonogramRoutes.MESSAGES_INBOX)
                    !link.postId.isNullOrBlank() -> navController.navigate(MonogramRoutes.postDetail(link.postId))
                    link.openActivity -> navController.navigate(MonogramRoutes.ACTIVITY)
                    !link.actorId.isNullOrBlank() -> openProfile(link.actorId)
                }
            }
        }
        onDeepLinkConsumed()
    }

    val activeTopLevelTabs = remember(session.isDeveloper) {
        if (session.isDeveloper) {
            listOf(
                TopLevelTabs[0], // Home
                TopLevelTabs[1], // Explore
                TopLevelTabs[3], // Reels
                TopLevelTabs[4], // Chat
                DeveloperMonitorTabItem, // Exclusive Monitor Console
                TopLevelTabs[5], // Profile
            )
        } else {
            TopLevelTabs
        }
    }
    val isTopLevelRoute = activeTopLevelTabs.any { it.route == currentRoute }

    val activeGlassTabs = activeTopLevelTabs.map { tab ->
        GlassNavTabItem(
            route = tab.route,
            label = stringResource(tab.labelRes),
            selectedIcon = tab.selectedIcon,
            unselectedIcon = tab.unselectedIcon,
            testTag = tab.testTag,
            badgeCount = if (tab.route == MonogramRoutes.MESSAGES_INBOX) {
                messagesState.totalUnreadCount
            } else {
                0
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(
                        bottom = if (!useNavRail && isTopLevelRoute) 86.dp else 0.dp,
                    ),
                )
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail && isTopLevelRoute) {
                    FloatingGlassNavRail(
                        tabs = activeGlassTabs,
                        currentRoute = currentRoute,
                        onSelectTab = ::navigateToTab,
                    )
                }

                NavHost(
                navController = navController,
                startDestination = MonogramRoutes.HOME,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                composable(MonogramRoutes.HOME) {
                    HomeFeedScreen(
                        currentUserId = session.userId,
                        currentUsername = session.username,
                        currentAvatarUrl = session.avatarUrl,
                        unreadActivityCount = activityState.unreadCount,
                        unreadMessagesCount = messagesState.totalUnreadCount,
                        viewModel = feedViewModel,
                        onAuthorClick = ::openProfile,
                        onCreateClick = { openCreateWithMode(CreateContentMode.POST) },
                        onAddStoryClick = { openCreateWithMode(CreateContentMode.STORY) },
                        onOpenExplore = { navController.navigate(MonogramRoutes.DISCOVER) },
                        onOpenSearch = { navController.navigate(MonogramRoutes.SEARCH) },
                        onOpenActivity = { navController.navigate(MonogramRoutes.ACTIVITY) },
                        onOpenMessages = { navigateToTab(MonogramRoutes.MESSAGES_INBOX) },
                        onSharePost = socialHubViewModel::openShareSheet,
                        onOpenVideoInReels = { postId ->
                            feedViewModel.focusReelPost(postId)
                            navigateToTab(MonogramRoutes.REELS)
                        },
                        onOpenAlgorithmSheet = { showAlgorithmSheet = true },
                        onRemixLook = { _, recipe ->
                            pendingRemixRecipe = recipe
                            remixPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        isDeveloper = session.isDeveloper,
                        onOpenAutoDmChat = { creatorId, creatorUsername ->
                            if (creatorId.isNotBlank()) {
                                navController.navigate(
                                    MonogramRoutes.directChat(creatorId, creatorUsername, null),
                                )
                            } else {
                                navController.navigate(MonogramRoutes.MESSAGES_INBOX)
                            }
                        },
                        onAutoDmDelivered = { socialHubViewModel.loadInbox(silent = true) },
                        onOpenOfflineMesh = { navController.navigate(MonogramRoutes.OFFLINE_MESH) },
                        onOpenDigitalTwin = {
                            digitalTwinContext = DigitalTwinLaunchContext(
                                initialTab = DigitalTwinLaunchTab.AVATAR_QA,
                                ownerUserId = session.userId,
                                ownerHandle = session.username,
                                ownerBio = "",
                                isOwnTwin = true,
                                targetHandle = session.username,
                                targetBio = "",
                                recentCaptions = feedViewModel.uiState.value.posts
                                    .filter { it.userId == session.userId && it.caption.isNotBlank() }
                                    .map { it.caption }
                                    .take(6),
                            )
                        },
                        onOpenSilentBeam = {
                            silentBeamContext = UltrasonicBeamLaunchContext(
                                targetId = session.userId,
                                displayLabel = session.username,
                                initialType = UltrasonicBeamType.PROFILE,
                                publicKeyB64 = ownPublicKeyB64,
                                safetyFingerprint = ownSafetyFingerprint,
                            )
                        },
                        onOpenHandshakeQr = { showHandshakeSheet = true },
                        onOpenSwarmAudio = {
                            swarmAudioContext = SwarmAudioLaunchContext(
                                groupId = "monogram_spatial_swarm",
                                groupName = "Monogram Spatial Swarm",
                                localHandle = session.username,
                            )
                        },
                        onOpenOpticalLens = {
                            val photoPost = feedUiState.posts.firstOrNull { post ->
                                post.effectiveMediaItems.any { it.mediaType == com.example.domain.MediaType.IMAGE }
                            }
                            val photoUrl = photoPost?.effectiveMediaItems
                                ?.firstOrNull { it.mediaType == com.example.domain.MediaType.IMAGE }
                                ?.mediaUrl
                                ?: session.avatarUrl
                                ?: ""
                            if (photoUrl.isNotBlank()) {
                                activeOpticalLensInfo = Triple(
                                    photoUrl,
                                    photoPost?.authorUsername ?: session.username,
                                    photoPost?.aspectRatio?.coerceIn(0.75f, 1.45f) ?: 1f,
                                )
                            } else {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Open any photo post to inspect with the Optical Refraction Lens.")
                                }
                            }
                        },
                        onOpenBinauralRadar = { showBinauralRadar = true },
                        onOpenLiveCanvas = { showLiveCanvas = true },
                        onOpenAiDirector = {
                            triggerAiDirectorOnCreate = true
                            openCreateWithMode(CreateContentMode.POST)
                        },
                        onOpenHapticOrb = { showHapticOrbLab = true },
                        onOpenLiFi = { showLiFiDialog = true },
                        onOpenRamPhantom = { showRamPhantom = true },
                        onOpenLivePpg = { showLivePpg = true },
                    )
                }

                composable(MonogramRoutes.SEARCH) {
                    SearchScreen(
                        currentUserId = session.userId,
                        viewModel = searchViewModel,
                        onUserClick = ::openProfile,
                        onPostClick = { postId -> navController.navigate(MonogramRoutes.postDetail(postId)) },
                        themeMode = themeMode,
                        onToggleTheme = onToggleTheme,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(MonogramRoutes.DISCOVER) {
                    DiscoverScreen(
                        viewModel = discoverViewModel,
                        currentUserId = session.userId,
                        onPostClick = { postId -> navController.navigate(MonogramRoutes.postDetail(postId)) },
                        onUserClick = ::openProfile,
                        onFollowChanged = {
                            feedViewModel.loadFeed(initial = false)
                        },
                        themeMode = themeMode,
                        onToggleTheme = onToggleTheme,
                        onBack = null,
                        onOpenSearch = { navController.navigate(MonogramRoutes.SEARCH) },
                    )
                }

                composable(MonogramRoutes.CREATE) {
                    CreatePostScreen(
                        viewModel = createViewModel,
                        onPostPublished = { createdPost ->
                            feedViewModel.prependPublishedPost(createdPost)
                            searchViewModel.refresh()
                            discoverViewModel.loadDiscover(silent = true)
                            navigateToTab(MonogramRoutes.HOME)
                        },
                        onStoryPublished = {
                            feedViewModel.refreshStories()
                            navigateToTab(MonogramRoutes.HOME)
                        },
                        themeMode = themeMode,
                        onToggleTheme = onToggleTheme,
                        onOpenOfflineMesh = { navController.navigate(MonogramRoutes.OFFLINE_MESH) },
                        autoOpenAiDirector = triggerAiDirectorOnCreate,
                        onConsumeAutoOpenAiDirector = { triggerAiDirectorOnCreate = false },
                    )
                }

                composable(MonogramRoutes.REELS) {
                    ReelsScreen(
                        currentUserId = session.userId,
                        viewModel = feedViewModel,
                        onAuthorClick = ::openProfile,
                        onCreateReelClick = { openCreateWithMode(CreateContentMode.REEL) },
                        onSharePost = socialHubViewModel::openShareSheet,
                        themeMode = themeMode,
                        onToggleTheme = onToggleTheme,
                        isDeveloper = session.isDeveloper,
                        isCoWatching = callState.isCoWatching,
                        coWatchReelPostId = callState.coWatchReelPostId,
                        coWatchSyncedBy = callState.coWatchSyncedBy,
                        onCoWatchReelChanged = callViewModel::broadcastCoWatchReel,
                        onOpenAutoDmChat = { creatorId, creatorUsername ->
                            if (creatorId.isNotBlank()) {
                                navController.navigate(
                                    MonogramRoutes.directChat(creatorId, creatorUsername, null),
                                )
                            } else {
                                navController.navigate(MonogramRoutes.MESSAGES_INBOX)
                            }
                        },
                        onAutoDmDelivered = { socialHubViewModel.loadInbox(silent = true) },
                    )
                }

                composable(MonogramRoutes.DEV_MONITOR) {
                    if (session.isDeveloper && developerMonitorViewModel != null) {
                        DeveloperMonitorScreen(
                            currentUserId = session.userId,
                            viewModel = developerMonitorViewModel,
                            onOpenPost = { postId -> navController.navigate(MonogramRoutes.postDetail(postId)) },
                            onOpenProfile = ::openProfile,
                            onLockNow = onLockDeveloper,
                            onGlobalMutated = {
                                feedViewModel.loadFeed(initial = false)
                                searchViewModel.refresh()
                                discoverViewModel.loadDiscover(silent = true)
                            },
                        )
                    }
                }

                composable(MonogramRoutes.MY_PROFILE) {
                    ProfileScreen(
                        targetUserId = session.userId,
                        currentUserId = session.userId,
                        themeMode = themeMode,
                        showBackButton = false,
                        viewModel = profileViewModel,
                        onBack = { navController.popBackStack() },
                        onPostClick = { postId -> navController.navigate(MonogramRoutes.postDetail(postId)) },
                        onUserClick = ::openProfile,
                        onMessageUser = { partnerId, partnerUsername, partnerAvatar ->
                            navController.navigate(
                                MonogramRoutes.directChat(partnerId, partnerUsername, partnerAvatar),
                            )
                        },
                        onToggleTheme = { requested ->
                            if (requested != themeMode) onToggleTheme()
                        },
                        onLogout = onLogout,
                        onUserBlockedOrUnblocked = {
                            feedViewModel.loadFeed(initial = false)
                            searchViewModel.refresh()
                            discoverViewModel.loadDiscover(silent = true)
                        },
                        onOpenActivity = { navController.navigate(MonogramRoutes.ACTIVITY) },
                        onAddStoryClick = { openCreateWithMode(CreateContentMode.STORY) },
                        pushNotificationsEnabled = pushNotificationsEnabled,
                        onTogglePushNotifications = { enabled ->
                            if (enabled) requestNotificationPermissionIfNeeded()
                            socialHubViewModel.setPushNotificationsEnabled(enabled)
                        },
                        backdropConfig = backdropConfig,
                        onPickBackdropPhoto = onPickBackdropPhoto,
                        onBackdropBlurChanged = onBackdropBlurChanged,
                        onResetBackdrop = onResetBackdrop,
                        isDeveloper = session.isDeveloper,
                        onAccountDeleted = onAccountDeleted,
                        savedAccounts = savedAccounts,
                        onSwitchAccount = onSwitchAccount,
                        onRemoveAccount = onRemoveAccount,
                        onAddAccount = onAddAccount,
                        founderPassState = founderPassState,
                        onMarkFounderCodeSent = onMarkFounderCodeSent,
                        onRedeemFounderCode = onRedeemFounderCode,
                        onOpenHandshakeCard = { showHandshakeSheet = true },
                        onOpenDigitalTwin = { handle, bio, captions ->
                            digitalTwinContext = DigitalTwinLaunchContext(
                                initialTab = DigitalTwinLaunchTab.AVATAR_QA,
                                ownerUserId = session.userId,
                                ownerHandle = session.username,
                                ownerBio = bio,
                                isOwnTwin = true,
                                targetHandle = handle.ifBlank { session.username },
                                targetBio = bio,
                                recentCaptions = captions,
                            )
                        },
                        passkeyStatusLabel = when {
                            passkeyConfig.isEnabled && passkeyConfig.hasDecoy -> "${passkeyConfig.type.label} + Decoy"
                            passkeyConfig.isEnabled -> passkeyConfig.type.label
                            else -> "Off"
                        },
                        onOpenPasskeySetup = { showPasskeySetupSheet = true },
                        verifiedBpm = lastVerifiedBpm,
                        onOpenLivePpg = { showLivePpg = true },
                    )
                }

                composable(
                    route = MonogramRoutes.USER_PROFILE,
                    arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                ) { entry ->
                    val targetUserId = entry.arguments?.getString("userId") ?: session.userId
                    ProfileScreen(
                        targetUserId = targetUserId,
                        currentUserId = session.userId,
                        themeMode = themeMode,
                        showBackButton = true,
                        viewModel = profileViewModel,
                        onBack = { navController.popBackStack() },
                        onPostClick = { postId -> navController.navigate(MonogramRoutes.postDetail(postId)) },
                        onUserClick = ::openProfile,
                        onMessageUser = { partnerId, partnerUsername, partnerAvatar ->
                            navController.navigate(
                                MonogramRoutes.directChat(partnerId, partnerUsername, partnerAvatar),
                            )
                        },
                        onToggleTheme = { requested ->
                            if (requested != themeMode) onToggleTheme()
                        },
                        onLogout = onLogout,
                        onUserBlockedOrUnblocked = {
                            feedViewModel.loadFeed(initial = false)
                            searchViewModel.refresh()
                            discoverViewModel.loadDiscover(silent = true)
                            developerMonitorViewModel?.refresh(initial = false)
                        },
                        onOpenActivity = { navController.navigate(MonogramRoutes.ACTIVITY) },
                        pushNotificationsEnabled = pushNotificationsEnabled,
                        onTogglePushNotifications = { enabled ->
                            if (enabled) requestNotificationPermissionIfNeeded()
                            socialHubViewModel.setPushNotificationsEnabled(enabled)
                        },
                        isDeveloper = session.isDeveloper,
                        onAccountDeleted = onAccountDeleted,
                        onOpenDigitalTwin = { handle, bio, captions ->
                            digitalTwinContext = DigitalTwinLaunchContext(
                                initialTab = DigitalTwinLaunchTab.AVATAR_QA,
                                ownerUserId = session.userId,
                                ownerHandle = session.username,
                                ownerBio = bio,
                                isOwnTwin = targetUserId == session.userId,
                                targetHandle = handle.ifBlank { "creator" },
                                targetBio = bio,
                                recentCaptions = captions,
                            )
                        },
                    )
                }

                composable(
                    route = MonogramRoutes.POST_DETAIL,
                    arguments = listOf(navArgument("postId") { type = NavType.StringType }),
                ) { entry ->
                    val postId = entry.arguments?.getString("postId").orEmpty()
                    PostDetailScreen(
                        postId = postId,
                        currentUserId = session.userId,
                        profileViewModel = profileViewModel,
                        feedViewModel = feedViewModel,
                        onBack = { navController.popBackStack() },
                        onAuthorClick = ::openProfile,
                        onSharePost = socialHubViewModel::openShareSheet,
                        onPostDeleted = {
                            feedViewModel.loadFeed(initial = false)
                            searchViewModel.refresh()
                            developerMonitorViewModel?.refresh(initial = false)
                        },
                        isDeveloper = session.isDeveloper,
                        onOpenAutoDmChat = { creatorId, creatorUsername ->
                            if (creatorId.isNotBlank()) {
                                navController.navigate(
                                    MonogramRoutes.directChat(creatorId, creatorUsername, null),
                                )
                            } else {
                                navController.navigate(MonogramRoutes.MESSAGES_INBOX)
                            }
                        },
                        onAutoDmDelivered = { socialHubViewModel.loadInbox(silent = true) },
                    )
                }

                composable(MonogramRoutes.MESSAGES_INBOX) {
                    MessagesInboxScreen(
                        currentUserId = session.userId,
                        currentUsername = session.username,
                        currentAvatarUrl = session.avatarUrl,
                        viewModel = socialHubViewModel,
                        onBack = { navigateToTab(MonogramRoutes.HOME) },
                        onOpenChat = { partnerId, partnerUsername, partnerAvatar ->
                            navController.navigate(
                                MonogramRoutes.directChat(partnerId, partnerUsername, partnerAvatar),
                            )
                        },
                        onOpenGroupChat = { groupId, groupName ->
                            navController.navigate(MonogramRoutes.groupChat(groupId, groupName))
                        },
                        activeGroupCallIds = callState.activeGroupCalls.keys,
                        incomingCallerId = callState.incomingCall
                            ?.takeIf { it.scope == CallScope.DIRECT }
                            ?.callerId,
                        themeMode = themeMode,
                        onToggleTheme = onToggleTheme,
                        isOfflineMeshActive = offlineMeshState.isInRoom || offlineMeshState.isDiscovering,
                        offlineMeshPeerCount = offlineMeshState.connectedPeers.size,
                        onOpenOfflineMesh = { navController.navigate(MonogramRoutes.OFFLINE_MESH) },
                        onOpenSilentBeam = {
                            silentBeamContext = UltrasonicBeamLaunchContext(
                                targetId = session.userId,
                                displayLabel = session.username,
                                initialType = UltrasonicBeamType.CHAT_KEY,
                                publicKeyB64 = ownPublicKeyB64,
                                safetyFingerprint = ownSafetyFingerprint,
                            )
                        },
                        showBackButton = false,
                    )
                }

                composable(MonogramRoutes.OFFLINE_MESH) {
                    OfflineMeshScreen(
                        currentUserId = session.userId,
                        currentUsername = session.username,
                        viewModel = offlineMeshViewModel,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(
                    route = MonogramRoutes.DIRECT_CHAT,
                    arguments = listOf(
                        navArgument("partnerId") { type = NavType.StringType },
                        navArgument("partnerUsername") { type = NavType.StringType },
                        navArgument("partnerAvatar") {
                            type = NavType.StringType
                            defaultValue = ""
                            nullable = true
                        },
                    ),
                ) { entry ->
                    val partnerId = entry.arguments?.getString("partnerId").orEmpty()
                    val partnerUsername = entry.arguments?.getString("partnerUsername").orEmpty()
                    val partnerAvatar = entry.arguments?.getString("partnerAvatar")?.takeIf { it.isNotBlank() }
                    DirectChatScreen(
                        currentUserId = session.userId,
                        partnerId = partnerId,
                        partnerUsername = partnerUsername,
                        partnerAvatarUrl = partnerAvatar,
                        viewModel = socialHubViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenPartnerProfile = ::openProfile,
                        onOpenSharedPost = { postId ->
                            navController.navigate(MonogramRoutes.postDetail(postId))
                        },
                        onStartVoiceCall = {
                            callViewModel.startDirectCall(
                                recipientId = partnerId,
                                recipientUsername = partnerUsername,
                                recipientAvatarUrl = partnerAvatar,
                                callType = CallType.AUDIO,
                            )
                        },
                        onStartVideoCall = {
                            callViewModel.startDirectCall(
                                recipientId = partnerId,
                                recipientUsername = partnerUsername,
                                recipientAvatarUrl = partnerAvatar,
                                callType = CallType.VIDEO,
                            )
                        },
                        incomingCallFromPartner = callState.incomingCall?.takeIf {
                            it.scope == CallScope.DIRECT && it.callerId == partnerId
                        },
                        onAcceptIncomingCall = callViewModel::acceptIncomingCall,
                        onDeclineIncomingCall = callViewModel::declineIncomingCall,
                        onOpenQrVerify = { showHandshakeSheet = true },
                        availablePostsToShare = feedUiState.posts,
                    )
                }

                composable(
                    route = MonogramRoutes.GROUP_CHAT,
                    arguments = listOf(
                        navArgument("groupId") { type = NavType.StringType },
                        navArgument("groupName") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val groupId = entry.arguments?.getString("groupId").orEmpty()
                    val groupName = entry.arguments?.getString("groupName").orEmpty()
                    GroupChatScreen(
                        currentUserId = session.userId,
                        groupId = groupId,
                        initialGroupName = groupName,
                        viewModel = socialHubViewModel,
                        activeGroupCall = callState.activeGroupCalls[groupId],
                        onBack = { navController.popBackStack() },
                        onOpenMemberProfile = ::openProfile,
                        onStartVoiceCall = { gId, gName ->
                            callViewModel.startOrJoinGroupCall(gId, gName, CallType.AUDIO)
                        },
                        onStartVideoCall = { gId, gName ->
                            callViewModel.startOrJoinGroupCall(gId, gName, CallType.VIDEO)
                        },
                        onJoinActiveCall = callViewModel::joinExistingGroupCall,
                        onHandshakeScanned = ::handleHandshakePayload,
                        onOpenSilentBeam = { gId, gName ->
                            silentBeamContext = UltrasonicBeamLaunchContext(
                                targetId = gId,
                                displayLabel = gName,
                                initialType = UltrasonicBeamType.ROOM_INVITE,
                            )
                        },
                        onOpenTwinBriefing = { gName, samples ->
                            digitalTwinContext = DigitalTwinLaunchContext(
                                initialTab = DigitalTwinLaunchTab.GROUP_BRIEFING,
                                ownerUserId = session.userId,
                                ownerHandle = session.username,
                                isOwnTwin = true,
                                targetHandle = session.username,
                                groupName = gName,
                                groupMessages = samples,
                            )
                        },
                        onOpenSwarmAudio = { gId, gName ->
                            swarmAudioContext = SwarmAudioLaunchContext(
                                groupId = gId,
                                groupName = gName,
                                localHandle = session.username,
                            )
                        },
                        currentUsername = session.username,
                    )
                }

                composable(MonogramRoutes.ACTIVITY) {
                    ActivityScreen(
                        viewModel = socialHubViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenProfile = ::openProfile,
                        onOpenPost = { postId ->
                            navController.navigate(MonogramRoutes.postDetail(postId))
                        },
                        showNotificationPermissionPrompt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !hasSystemNotificationPermission,
                        onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                        themeMode = themeMode,
                        onToggleTheme = onToggleTheme,
                    )
                }
            }
        }
        }

        if (!useNavRail && isTopLevelRoute) {
            val cinematicTabs = activeGlassTabs.map { tab ->
                CinematicNavTab(
                    label = tab.label,
                    selectedIcon = tab.selectedIcon,
                    unselectedIcon = tab.unselectedIcon,
                    badgeCount = tab.badgeCount,
                    testTag = tab.testTag,
                )
            }
            val selectedTabIndex = activeGlassTabs
                .indexOfFirst { it.route == currentRoute }
                .coerceAtLeast(0)
            CinematicLiquidGlassNavBar(
                tabs = cinematicTabs,
                selectedIndex = selectedTabIndex,
                onTabSelected = { idx ->
                    activeGlassTabs.getOrNull(idx)?.let { navigateToTab(it.route) }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Live In-App Heads-Up Notification Banner (for active target user only)
        InAppNotificationBanner(
            notification = liveNotificationBanner?.takeIf {
                it.recipientId.isBlank() || it.recipientId == session.userId
            },
            onOpen = { notif ->
                socialHubViewModel.dismissLiveBanner()
                if (!notif.postId.isNullOrBlank()) {
                    navController.navigate(MonogramRoutes.postDetail(notif.postId))
                } else {
                    openProfile(notif.actorId)
                }
            },
            onDismiss = socialHubViewModel::dismissLiveBanner,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Full-Screen Live Incoming Call Ringing Overlay in its own top-level Dialog window
        // so it always stays visible above settings, comments, story viewers, and sheets.
        callState.incomingCall?.let { incoming ->
            if (callState.activeCall == null) {
                Dialog(
                    onDismissRequest = {},
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        decorFitsSystemWindows = false,
                        dismissOnBackPress = false,
                        dismissOnClickOutside = false,
                    ),
                ) {
                    IncomingCallOverlay(
                        call = incoming,
                        onAccept = callViewModel::acceptIncomingCall,
                        onDecline = callViewModel::declineIncomingCall,
                    )
                }
            }
        }

        // Active WebRTC Voice / Video Call Overlay.
        // Kept mounted in-place (minimized to 1dp invisible during Co-Watch) so WebRTC audio/video
        // tracks NEVER drop when swiping Reels with CoWatchPiPOverlay!
        if (callState.activeCall != null) {
            Box(
                modifier = if (callState.isCoWatching) {
                    Modifier
                        .size(1.dp)
                        .alpha(0f)
                } else {
                    Modifier.fillMaxSize()
                },
            ) {
                ActiveCallOverlay(
                    state = callState,
                    currentUserId = session.userId,
                    incomingSignals = callViewModel.incomingSignals,
                    onSendSignal = callViewModel::sendSignalFromWebView,
                    onWebViewConnectionState = callViewModel::onWebViewConnectionState,
                    onRemoteVideoCountChanged = callViewModel::onRemoteVideoCountChanged,
                    onCallError = callViewModel::showCallError,
                    onToggleMute = callViewModel::toggleMute,
                    onToggleCamera = callViewModel::toggleCamera,
                    onToggleSpeaker = callViewModel::toggleSpeaker,
                    onEndCall = callViewModel::endCurrentCall,
                    onEnterCoWatch = {
                        val firstReelId = feedViewModel.uiState.value.posts.firstOrNull {
                            it.mediaType == com.example.domain.MediaType.VIDEO
                        }?.id
                        callViewModel.enterCoWatchMode(firstReelId)
                        navigateToTab(MonogramRoutes.REELS)
                    },
                    currentUsername = session.username,
                    remoteCaptions = callViewModel.callCaptions,
                    onSendRealtimeCaption = callViewModel::sendCallCaption,
                )
            }

            if (callState.isCoWatching) {
                CoWatchPiPOverlay(
                    callState = callState,
                    currentUsername = session.username,
                    currentAvatarUrl = session.avatarUrl,
                    onToggleMute = callViewModel::toggleMute,
                    onExpandCall = callViewModel::exitCoWatchMode,
                    onEndCall = callViewModel::endCurrentCall,
                    onSendReaction = callViewModel::sendCoWatchReaction,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    // Global Share Post to DM / External Apps Bottom Sheet
    SharePostBottomSheet(
        state = shareState,
        currentUserId = session.userId,
        onDismiss = socialHubViewModel::dismissShareSheet,
        onSearchChange = socialHubViewModel::onShareSearchChanged,
        onSendToUser = socialHubViewModel::sharePostToUser,
    )

    // Liquid Glass Offline QR / NFC Handshake + E2EE Key Exchange Sheet
    if (showHandshakeSheet) {
        HandshakeCardSheet(
            targetId = session.userId,
            displayLabel = session.username,
            initialType = HandshakeType.PROFILE,
            publicKeyB64 = ownPublicKeyB64,
            safetyFingerprint = ownSafetyFingerprint,
            onHandshakeScanned = { payload ->
                showHandshakeSheet = false
                handleHandshakePayload(payload)
            },
            onDismiss = { showHandshakeSheet = false },
            onOpenSilentBeam = {
                silentBeamContext = UltrasonicBeamLaunchContext(
                    targetId = session.userId,
                    displayLabel = session.username,
                    initialType = UltrasonicBeamType.PROFILE,
                    publicKeyB64 = ownPublicKeyB64,
                    safetyFingerprint = ownSafetyFingerprint,
                )
            },
        )
    }

    // Feature 7: Ultrasonic "Silent Beam" (Data Over Inaudible 18-20 kHz Sound)
    silentBeamContext?.let { launchCtx ->
        UltrasonicBeamSheet(
            launchContext = launchCtx,
            beamManager = container.ultrasonicBeamManager,
            onPayloadAccepted = { decodedPayload ->
                silentBeamContext = null
                val handshake = decodedPayload.toHandshakePayload()
                if (handshake != null) {
                    handleHandshakePayload(handshake)
                } else {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            "Silent Drop from @${decodedPayload.label.ifBlank { "nearby" }}: ${decodedPayload.keyHint}",
                        )
                    }
                }
            },
            onDismiss = { silentBeamContext = null },
        )
    }

    // Feature 8: On-Device Neural "Digital Twin" (Autonomous AI Proxy)
    digitalTwinContext?.let { twinCtx ->
        DigitalTwinSheet(
            launchContext = twinCtx,
            twinManager = container.digitalTwinManager,
            onDismiss = { digitalTwinContext = null },
        )
    }

    // Feature 9: Multi-Phone "Swarm Audio" & Synced Lightshows
    swarmAudioContext?.let { swarmCtx ->
        SwarmAudioSheet(
            launchContext = swarmCtx,
            swarmManager = container.swarmAudioManager,
            onDismiss = { swarmAudioContext = null },
        )
    }

    // Interactive Algorithm Decider Bottom Sheet (triggered from HomeFeed AlgorithmDialBar)
    if (showAlgorithmSheet) {
        AlgorithmDeciderSheet(
            preferences = algorithmPrefs,
            telemetry = algorithmTelemetry,
            onUpdatePreferences = profileViewModel::updateAlgorithmPreferences,
            onApplyPreset = profileViewModel::applyAlgorithmPreset,
            onResetData = profileViewModel::resetAlgorithmData,
            onDismiss = { showAlgorithmSheet = false },
        )
    }

    // Stealth Privacy Passkey & Decoy Lock Setup Sheet
    if (showPasskeySetupSheet) {
        PasskeySetupSheet(
            username = session.username,
            passkeyConfig = passkeyConfig,
            onSavePasskey = onSavePasskey,
            onToggleLockOnOpen = onTogglePasskeyLockOnOpen,
            onLockAppNow = onLockAppNow,
            onClearPasskey = onClearPasskey,
            onDismiss = { showPasskeySetupSheet = false },
            savedAccounts = savedAccounts,
            currentUserId = session.userId,
            onSaveDecoyPasskey = onSaveDecoyPasskey,
            onClearDecoyPasskey = onClearDecoyPasskey,
        )
    }

    // One-Tap Remix Look Photo Editor Overlay (pre-seeded with tapped post's look)
    val remixUri = activeRemixPhotoUri
    val remixRecipe = activeRemixRecipe
    if (remixUri != null && remixRecipe != null) {
        Dialog(
            onDismissRequest = {
                activeRemixPhotoUri = null
                activeRemixRecipe = null
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            PhotoEditorOverlay(
                sourceUri = remixUri,
                initialParams = RemixStyleHelper.toPhotoEditParams(remixRecipe),
                onDismiss = {
                    activeRemixPhotoUri = null
                    activeRemixRecipe = null
                },
                onApply = { baked, editParams ->
                    createViewModel.applyRemixedPhoto(
                        bakedUri = baked.uri,
                        originalUri = remixUri,
                        aspectRatio = baked.aspectRatio,
                        editParams = editParams,
                        sourceUsername = remixRecipe.authorUsername,
                    )
                    activeRemixPhotoUri = null
                    activeRemixRecipe = null
                    navigateToTab(MonogramRoutes.CREATE)
                },
                aiStudioRepository = container.aiStudioRepository,
                currentUsername = session.username,
                remixSourceUsername = remixRecipe.authorUsername,
            )
        }
    }

    activeOpticalLensInfo?.let { (imageUrl, authorHandle, ratio) ->
        OpticalRefractionLensDialog(
            imageUrl = imageUrl,
            authorUsername = authorHandle,
            aspectRatio = ratio,
            onDismiss = { activeOpticalLensInfo = null },
        )
    }

    if (showBinauralRadar) {
        val peerHandle = messagesState.conversations.firstOrNull()?.partnerUsername
            ?: feedUiState.posts.firstOrNull { it.userId != session.userId }?.authorUsername
            ?: "monogram"
        BinauralRadarDialog(
            peerHandle = peerHandle,
            onDismiss = { showBinauralRadar = false },
        )
    }

    if (showLiveCanvas) {
        LiveCanvasScratchpadDialog(
            onDismiss = { showLiveCanvas = false },
        )
    }

    if (showHapticOrbLab) {
        HapticOrbLabDialog(
            onDismiss = { showHapticOrbLab = false },
        )
    }

    if (showLiFiDialog) {
        LiFiOpticalDialog(
            username = session.username,
            onDismiss = { showLiFiDialog = false },
        )
    }

    if (showRamPhantom) {
        RamPhantomDialog(
            onDismiss = { showRamPhantom = false },
        )
    }

    if (showLivePpg) {
        LivePpgPulseDialog(
            initialBpm = lastVerifiedBpm,
            onBpmVerified = { bpm ->
                lastVerifiedBpm = bpm
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Live PPG verified: $bpm BPM")
                }
            },
            onDismiss = { showLivePpg = false },
        )
    }
}
