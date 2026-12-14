package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.domain.ActivityNotification
import com.example.domain.AlgorithmPreferences
import com.example.domain.AlgorithmPreset
import com.example.domain.AlgorithmTelemetry
import com.example.domain.AppResult
import com.example.domain.AuthCrypto
import com.example.domain.AutoDmMatcher
import com.example.domain.AutoDmMessageCodec
import com.example.domain.AutoDmMessagePayload
import com.example.domain.AutoDmRule
import com.example.domain.AutoDmTriggerOutcome
import com.example.domain.CallParticipantInfo
import com.example.domain.CallScope
import com.example.domain.CallSessionInfo
import com.example.domain.CallSignalEvent
import com.example.domain.CallType
import com.example.domain.CommentItem
import com.example.domain.CommentSubmissionResult
import com.example.domain.ConnectedDevice
import com.example.domain.DeveloperCommentItem
import com.example.domain.DeveloperReportItem
import com.example.domain.DeveloperUserAccount
import com.example.domain.DeviceInfoProvider
import com.example.domain.DmConversation
import com.example.domain.DmMessage
import com.example.domain.DmMessageType
import com.example.domain.E2eeCryptoEngine
import com.example.domain.E2eeKeyPair
import com.example.domain.FollowToggleResult
import com.example.domain.GroupConversation
import com.example.domain.GroupMember
import com.example.domain.GroupMessage
import com.example.domain.GroupMessageType
import com.example.domain.MediaType
import com.example.domain.NotificationType
import com.example.domain.PasskeyConfig
import com.example.domain.PasskeyType
import com.example.domain.PostItem
import com.example.domain.PostMediaItem
import com.example.domain.ProfileDetails
import com.example.domain.PublicProfile
import com.example.domain.StorageProfile
import com.example.domain.StoryGroup
import com.example.domain.StoryItem
import com.example.domain.ThemeMode
import com.example.domain.TimeCapsuleClock
import com.example.domain.TimeCapsuleConfig
import com.example.domain.UploadProgress
import com.example.domain.UploadProvider
import com.example.domain.UploadStage
import com.example.domain.UserNote
import com.example.domain.UserSession
import com.example.ui.components.MonogramVideoCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class MonogramRepository(
    private val api: SupabaseApi,
    private val sessionStore: SessionStore,
    private val mediaProcessor: MediaProcessor,
    private val mediaUploader: DirectMediaUploader,
    private val notificationManager: MonogramNotificationManager? = null,
    private val e2eeMediaResolver: E2eeMediaResolver? = null,
) {
    val sessionFlow = sessionStore.sessionFlow
    val savedAccountsFlow = sessionStore.savedAccountsFlow
    val themeModeFlow = sessionStore.themeModeFlow
    val backdropConfigFlow = sessionStore.backdropConfigFlow
    val pushNotificationsEnabledFlow = sessionStore.pushNotificationsEnabledFlow
    val passkeyConfigFlow = sessionStore.passkeyConfigFlow
    val algorithmPreferencesFlow = sessionStore.algorithmPreferencesFlow
    val algorithmTelemetryFlow = sessionStore.algorithmTelemetryFlow
    val remixRecipesFlow = sessionStore.remixRecipesFlow
    val autoDmRulesFlow = sessionStore.autoDmRulesFlow
    val timeCapsulesFlow = sessionStore.timeCapsulesFlow
    val verifiedPeerPublicKeysFlow = sessionStore.verifiedPeerPublicKeysFlow
    val incomingPushEvents = MonogramNotificationManager.incomingPushEvents

    suspend fun getOrCreateOwnE2eeIdentity(): E2eeKeyPair? {
        val session = sessionStore.currentSession() ?: return null
        return sessionStore.getOrCreateE2eeIdentity(session.userId)
    }

    suspend fun saveVerifiedPeerPublicKey(peerUserId: String, publicKeyB64: String): Boolean =
        sessionStore.savePeerPublicKey(peerUserId, publicKeyB64)

    suspend fun isPeerE2eeVerified(partnerId: String): Boolean =
        !sessionStore.getPeerPublicKey(partnerId).isNullOrBlank()

    suspend fun getSafetyFingerprint(partnerId: String? = null): String {
        val own = getOrCreateOwnE2eeIdentity() ?: return "0000 0000 0000 0000"
        val peerPub = partnerId?.takeIf { it.isNotBlank() }?.let { sessionStore.getPeerPublicKey(it) }
        return E2eeCryptoEngine.computeSafetyFingerprint(own.publicKeyB64, peerPub)
    }

    fun founderPassStateFlow(userId: String) = sessionStore.founderPassStateFlow(userId)

    suspend fun ensureFounderPassesInitialized(
        userId: String,
        unlockRing: Boolean = false,
        redeemedCode: String? = null,
        queuedHandle: String? = null,
        queuePosition: Int = 0,
    ) = sessionStore.ensureFounderPassesInitialized(
        userId = userId,
        unlockRing = unlockRing,
        redeemedCode = redeemedCode,
        queuedHandle = queuedHandle,
        queuePosition = queuePosition,
    )

    suspend fun markFounderCodeStatus(
        userId: String,
        code: String,
        status: com.example.domain.FounderInviteStatus,
    ) = sessionStore.markFounderCodeStatus(userId, code, status)

    suspend fun redeemFounderCodeForUser(userId: String, rawCode: String): Boolean =
        sessionStore.redeemFounderCodeForUser(userId, rawCode)

    suspend fun saveRemixRecipe(recipe: com.example.domain.RemixStyleRecipe) {
        sessionStore.saveRemixRecipe(recipe)
    }

    suspend fun savePostAutoDmRule(postId: String, rule: AutoDmRule): AppResult<AutoDmRule> = safeCall {
        requireSession()
        val existing = sessionStore.getAutoDmRule(postId)
        val normalized = rule.copy(
            postId = postId,
            sentCount = existing?.sentCount ?: rule.sentCount,
            updatedAtMs = System.currentTimeMillis(),
        )
        sessionStore.saveAutoDmRule(normalized)
        normalized
    }

    suspend fun togglePostAutoDmRuleEnabled(postId: String, enabled: Boolean): AppResult<AutoDmRule?> = safeCall {
        requireSession()
        val existing = sessionStore.getAutoDmRule(postId) ?: return@safeCall null
        val updated = existing.copy(
            enabled = enabled,
            updatedAtMs = System.currentTimeMillis(),
        )
        sessionStore.saveAutoDmRule(updated)
        updated
    }

    suspend fun unlockTimeCapsuleEarly(postId: String): AppResult<TimeCapsuleConfig?> = safeCall {
        requireSession()
        sessionStore.unlockTimeCapsuleEarly(postId)
    }

    fun lockedDmPartnerIdsFlow(userId: String) = sessionStore.lockedDmPartnerIdsFlow(userId)

    suspend fun toggleLockedDmPartner(userId: String, partnerId: String): Boolean =
        sessionStore.toggleLockedDmPartner(userId, partnerId)

    fun ghostChatKeysFlow(userId: String) = sessionStore.ghostChatKeysFlow(userId)

    suspend fun toggleGhostChat(userId: String, chatKey: String): Boolean =
        sessionStore.toggleGhostChat(userId, chatKey)

    suspend fun setThemeMode(mode: ThemeMode) {
        sessionStore.setThemeMode(mode)
    }

    suspend fun setCustomBackdropPhoto(sourceUri: android.net.Uri): Boolean =
        sessionStore.importBackdropPhoto(sourceUri)

    suspend fun setBackdropBlurDp(blurDp: Float) {
        sessionStore.setBackdropBlurDp(blurDp)
    }

    suspend fun clearBackdropPhoto() {
        sessionStore.clearBackdropPhoto()
    }

    suspend fun setPushNotificationsEnabled(enabled: Boolean) {
        sessionStore.setPushNotificationsEnabled(enabled)
        if (!enabled) {
            notificationManager?.cancelAllNotifications()
        }
    }

    fun hasSystemNotificationPermission(): Boolean =
        notificationManager?.hasSystemNotificationPermission() ?: false

    suspend fun dispatchPushNotificationsIfTargeted(
        expectedUserId: String,
        notifications: List<ActivityNotification>,
    ): List<ActivityNotification> {
        return notificationManager?.processIncomingNotifications(expectedUserId, notifications)
            ?: emptyList()
    }

    fun cancelLocalNotifications() {
        notificationManager?.cancelAllNotifications()
    }

    suspend fun saveAlgorithmPreferences(preferences: AlgorithmPreferences) {
        sessionStore.saveAlgorithmPreferences(preferences)
    }

    suspend fun applyAlgorithmPreset(preset: AlgorithmPreset) {
        sessionStore.applyAlgorithmPreset(preset)
    }

    suspend fun resetAlgorithmData() {
        sessionStore.resetAlgorithmData()
    }

    suspend fun recordPostInteraction(
        authorUsername: String,
        isVideo: Boolean,
        dwellSeconds: Long,
        wasLiked: Boolean,
        wasSkipped: Boolean,
    ) {
        sessionStore.recordPostInteraction(
            authorUsername = authorUsername,
            isVideo = isVideo,
            dwellSeconds = dwellSeconds,
            wasLiked = wasLiked,
            wasSkipped = wasSkipped,
        )
    }

    suspend fun claimUsername(rawUsername: String, pin: String): AppResult<UserSession> = safeCall {
        val normalized = AuthCrypto.normalizeUsername(rawUsername)
        val digest = withContext(Dispatchers.Default) {
            AuthCrypto.derivePinDigest(normalized, pin)
        }
        val device = DeviceInfoProvider.current()
        val primaryRes = api.claimUsername(
            AuthRpcRequest(
                username = normalized,
                pinDigest = digest,
                deviceName = device.deviceName,
                deviceOs = device.deviceOs,
                locationLabel = device.locationLabel,
            ),
        )
        val response = if (!primaryRes.isSuccessful && primaryRes.code() == 404) {
            api.claimUsernameLegacy(LegacyAuthRpcRequest(normalized, digest))
        } else {
            primaryRes
        }
        val dto = unwrapSingleRow(response, defaultError = "Unable to claim username.")
        val session = UserSession(
            userId = dto.id,
            username = dto.username,
            bio = dto.bio.orEmpty(),
            avatarUrl = dto.avatarUrl,
            sessionToken = dto.sessionToken,
        )
        notificationManager?.cancelAllNotifications()
        sessionStore.saveSession(session)
        session
    }

    suspend fun loginUsername(rawUsername: String, pin: String): AppResult<UserSession> = safeCall {
        val normalized = AuthCrypto.normalizeUsername(rawUsername)
        val digest = withContext(Dispatchers.Default) {
            AuthCrypto.derivePinDigest(normalized, pin)
        }
        val device = DeviceInfoProvider.current()
        val primaryRes = api.loginUsername(
            AuthRpcRequest(
                username = normalized,
                pinDigest = digest,
                deviceName = device.deviceName,
                deviceOs = device.deviceOs,
                locationLabel = device.locationLabel,
            ),
        )
        val response = if (!primaryRes.isSuccessful && primaryRes.code() == 404) {
            api.loginUsernameLegacy(LegacyAuthRpcRequest(normalized, digest))
        } else {
            primaryRes
        }
        val dto = unwrapSingleRow(response, defaultError = "Incorrect username or Secret PIN.")
        val session = UserSession(
            userId = dto.id,
            username = dto.username,
            bio = dto.bio.orEmpty(),
            avatarUrl = dto.avatarUrl,
            sessionToken = dto.sessionToken,
        )
        notificationManager?.cancelAllNotifications()
        sessionStore.saveSession(session)
        session
    }

    suspend fun getDeveloperClaimStatus(): AppResult<Boolean> = safeCall {
        unwrapBody(api.getDeveloperClaimStatus(), "Could not check developer status.")
    }

    suspend fun claimDeveloperAccount(password: String): AppResult<UserSession> = safeCall {
        val normalized = "thecreator"
        val digest = withContext(Dispatchers.Default) {
            AuthCrypto.derivePinDigest(normalized, password)
        }
        val deviceId = sessionStore.getOrCreateDevDeviceId()
        val device = DeviceInfoProvider.current()
        val dto = unwrapSingleRow(
            api.claimDeveloperAccount(
                ClaimDeveloperRequest(
                    pinDigest = digest,
                    deviceId = deviceId,
                    deviceName = device.deviceName,
                    deviceOs = device.deviceOs,
                    locationLabel = device.locationLabel,
                ),
            ),
            defaultError = "Could not activate developer account.",
        )
        val session = UserSession(
            userId = dto.id,
            username = dto.username,
            bio = dto.bio.orEmpty(),
            avatarUrl = dto.avatarUrl,
            sessionToken = dto.sessionToken,
            isPrivate = true,
            isDeveloper = true,
        )
        notificationManager?.cancelAllNotifications()
        sessionStore.saveSession(session)
        session
    }

    suspend fun loginDeveloperAccount(rawUsername: String, password: String): AppResult<UserSession> = safeCall {
        val normalized = AuthCrypto.normalizeUsername(rawUsername)
        val digest = withContext(Dispatchers.Default) {
            AuthCrypto.derivePinDigest(normalized, password)
        }
        val deviceId = sessionStore.getOrCreateDevDeviceId()
        val device = DeviceInfoProvider.current()
        val dto = unwrapSingleRow(
            api.loginDeveloperAccount(
                LoginDeveloperRequest(
                    username = normalized,
                    pinDigest = digest,
                    deviceId = deviceId,
                    deviceName = device.deviceName,
                    deviceOs = device.deviceOs,
                    locationLabel = device.locationLabel,
                ),
            ),
            defaultError = "Incorrect developer credentials.",
        )
        val session = UserSession(
            userId = dto.id,
            username = dto.username,
            bio = dto.bio.orEmpty(),
            avatarUrl = dto.avatarUrl,
            sessionToken = dto.sessionToken,
            isPrivate = true,
            isDeveloper = dto.isDeveloper ?: true,
        )
        notificationManager?.cancelAllNotifications()
        sessionStore.saveSession(session)
        session
    }

    suspend fun loadDeveloperAllUsers(): AppResult<List<DeveloperUserAccount>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(
            api.devGetAllUsers(SessionOnlyRequest(session.sessionToken)),
            "Could not load accounts.",
        )
        rows.map { dto ->
            DeveloperUserAccount(
                id = dto.id,
                username = dto.username,
                bio = dto.bio.orEmpty(),
                avatarUrl = dto.avatarUrl,
                isPrivate = dto.isPrivate ?: false,
                isSuspended = dto.isSuspended ?: false,
                postCount = (dto.postCount ?: 0L).toInt(),
                followerCount = (dto.followerCount ?: 0L).toInt(),
                createdAt = dto.createdAt.orEmpty(),
            )
        }
    }

    suspend fun loadDeveloperRecentComments(limit: Int = 100): AppResult<List<DeveloperCommentItem>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(
            api.devGetRecentComments(VisibleFeedRequest(session.sessionToken, limit)),
            "Could not load comments.",
        )
        rows.map { dto ->
            DeveloperCommentItem(
                id = dto.id,
                postId = dto.postId,
                userId = dto.userId,
                username = dto.username,
                body = dto.body,
                postCaption = dto.postCaption.orEmpty(),
                postAuthorUsername = dto.postAuthorUsername.orEmpty(),
                createdAt = dto.createdAt.orEmpty(),
            )
        }
    }

    suspend fun loadDeveloperReports(): AppResult<List<DeveloperReportItem>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(
            api.devGetReports(SessionOnlyRequest(session.sessionToken)),
            "Could not load reports.",
        )
        rows.map { dto ->
            DeveloperReportItem(
                id = dto.id,
                reporterId = dto.reporterId,
                reporterUsername = dto.reporterUsername.orEmpty().ifBlank { "user" },
                targetPostId = dto.targetPostId,
                targetUserId = dto.targetUserId,
                targetUsername = dto.targetUsername.orEmpty(),
                reason = dto.reason.orEmpty(),
                createdAt = dto.createdAt.orEmpty(),
            )
        }
    }

    suspend fun setUserSuspended(targetUserId: String, suspended: Boolean): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.devSetUserSuspended(DevSuspendUserRequest(session.sessionToken, targetUserId, suspended)),
            "Could not update account status.",
        )
    }

    suspend fun deleteUserAccount(targetUserId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.devDeleteUserAccount(DevDeleteUserRequest(session.sessionToken, targetUserId)),
            "Could not delete account.",
        )
    }

    suspend fun switchAccount(userId: String): AppResult<UserSession> = safeCall {
        val currentId = sessionStore.currentSession()?.userId
        if (currentId == userId) {
            return@safeCall sessionStore.currentSession()!!
        }
        val switched = sessionStore.switchActiveAccount(userId)
            ?: throw ApiError("Saved account not found on this device.")
        notificationManager?.cancelAllNotifications()
        registerCurrentDevice()
        switched
    }

    suspend fun removeSavedAccount(
        userId: String,
        switchToNextIfActive: Boolean = true,
    ): AppResult<UserSession?> = safeCall {
        val res = sessionStore.removeSavedAccount(userId, switchToNextIfActive)
        if (res.wasActive) {
            notificationManager?.cancelAllNotifications()
        }
        if (!res.removedToken.isNullOrBlank()) {
            runCatching { api.logoutSession(SessionOnlyRequest(res.removedToken)) }
        }
        if (res.switchedTo != null) {
            registerCurrentDevice()
        }
        res.switchedTo
    }

    suspend fun logout() {
        val activeId = sessionStore.currentSession()?.userId
        notificationManager?.cancelAllNotifications()
        val token = if (!activeId.isNullOrBlank()) {
            sessionStore.removeSavedAccount(activeId, switchToNextIfActive = true).removedToken
        } else {
            val currentToken = sessionStore.currentSession()?.sessionToken
            sessionStore.clearSession()
            currentToken
        }
        if (!token.isNullOrBlank()) {
            runCatching { api.logoutSession(SessionOnlyRequest(token)) }
        }
    }

    suspend fun deleteOwnAccount(): AppResult<Boolean> = safeCall {
        val session = requireSession()
        val deleted = unwrapBody(
            api.deleteOwnAccount(SessionOnlyRequest(session.sessionToken)),
            "Could not permanently delete account.",
        )
        if (deleted) {
            notificationManager?.cancelAllNotifications()
            val removeRes = sessionStore.removeSavedAccount(session.userId, switchToNextIfActive = true)
            if (removeRes.switchedTo == null) {
                sessionStore.clearPasskeyConfig()
                sessionStore.clearBackdropPhoto()
            }
        }
        deleted
    }

    suspend fun registerCurrentDevice() {
        val session = sessionStore.currentSession() ?: return
        val device = DeviceInfoProvider.current()
        runCatching {
            api.registerSessionDevice(
                RegisterSessionDeviceRequest(
                    sessionToken = session.sessionToken,
                    deviceName = device.deviceName,
                    deviceOs = device.deviceOs,
                    locationLabel = device.locationLabel,
                ),
            )
        }
        syncFcmToken()
    }

    suspend fun syncFcmToken(explicitToken: String? = null) {
        val cleaned = explicitToken?.trim()?.takeIf { it.isNotBlank() }
        if (cleaned != null) {
            sessionStore.saveFcmToken(cleaned)
        }
        val session = sessionStore.currentSession() ?: return
        val token = cleaned ?: sessionStore.getFcmToken()
        if (token.isBlank() || !SupabaseConfig.isConfigured) return
        val deviceId = sessionStore.getOrCreateDevDeviceId()
        runCatching {
            api.registerFcmToken(
                RegisterFcmTokenRequest(
                    sessionToken = session.sessionToken,
                    fcmToken = token,
                    deviceId = deviceId,
                    platform = "android",
                ),
            )
        }
    }

    fun refreshFcmTokenSafely(context: Context, scope: CoroutineScope) {
        MonogramNotificationManager.fetchAndSyncTokenSafely(context) { token ->
            scope.launch(Dispatchers.IO) {
                syncFcmToken(token)
            }
        }
    }

    suspend fun loadConnectedDevices(): AppResult<List<ConnectedDevice>> = safeCall {
        val session = requireSession()
        val device = DeviceInfoProvider.current()
        runCatching {
            api.registerSessionDevice(
                RegisterSessionDeviceRequest(
                    sessionToken = session.sessionToken,
                    deviceName = device.deviceName,
                    deviceOs = device.deviceOs,
                    locationLabel = device.locationLabel,
                ),
            )
        }
        val rows = unwrapBody(
            api.getConnectedDevices(SessionOnlyRequest(session.sessionToken)),
            "Could not load connected devices.",
        )
        rows.map { dto ->
            ConnectedDevice(
                sessionId = dto.sessionId,
                deviceName = dto.deviceName.orEmpty().ifBlank { "Android Device" },
                deviceOs = dto.deviceOs.orEmpty().ifBlank { "Android" },
                locationLabel = dto.locationLabel.orEmpty().ifBlank { "Unknown location" },
                createdAt = dto.createdAt.orEmpty(),
                lastActiveAt = dto.lastActiveAt.orEmpty().ifBlank { dto.createdAt.orEmpty() },
                isCurrent = dto.isCurrent == true,
            )
        }
    }

    suspend fun revokeConnectedDevice(sessionId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.revokeUserSession(RevokeSessionRequest(session.sessionToken, sessionId)),
            "Could not remove device.",
        )
    }

    suspend fun revokeAllOtherDevices(): AppResult<Int> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.revokeOtherSessions(SessionOnlyRequest(session.sessionToken)),
            "Could not log out other devices.",
        )
    }

    suspend fun changeOwnPassword(newPassword: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        val validationError = AuthCrypto.validateNewPassword(newPassword, session.username)
        if (validationError != null) {
            throw IllegalArgumentException(validationError)
        }
        val digest = withContext(Dispatchers.Default) {
            AuthCrypto.derivePinDigest(AuthCrypto.normalizeUsername(session.username), newPassword)
        }
        unwrapBody(
            api.changeOwnPin(ChangePinRequest(session.sessionToken, digest)),
            "Could not update password.",
        )
    }

    suspend fun savePasskey(
        type: PasskeyType,
        rawSecret: String = "",
        lockOnOpen: Boolean = true,
    ): AppResult<PasskeyConfig> = safeCall {
        val session = requireSession()
        val digest = when (type) {
            PasskeyType.NONE -> ""
            PasskeyType.BIOMETRIC_DEVICE -> ""
            PasskeyType.PIN -> {
                if (!AuthCrypto.validatePasskeyPin(rawSecret)) {
                    throw IllegalArgumentException("Enter a 4 to 6 digit passkey PIN.")
                }
                withContext(Dispatchers.Default) {
                    AuthCrypto.derivePasskeyDigest(session.userId, type, rawSecret)
                }
            }
            PasskeyType.PATTERN -> {
                val nodes = rawSecret.split("-").mapNotNull { it.toIntOrNull() }
                if (!AuthCrypto.validatePattern(nodes)) {
                    throw IllegalArgumentException("Connect at least 4 dots for your pattern.")
                }
                withContext(Dispatchers.Default) {
                    AuthCrypto.derivePasskeyDigest(session.userId, type, AuthCrypto.encodePattern(nodes))
                }
            }
            PasskeyType.PASSWORD -> {
                val err = AuthCrypto.validateNewPassword(rawSecret, session.username)
                if (err != null) throw IllegalArgumentException(err)
                withContext(Dispatchers.Default) {
                    AuthCrypto.derivePasskeyDigest(session.userId, type, rawSecret)
                }
            }
        }
        val config = PasskeyConfig(
            type = type,
            digestHash = digest,
            lockOnOpen = lockOnOpen,
            boundUserId = session.userId,
        )
        sessionStore.savePasskeyConfig(config)
        config
    }

    suspend fun setPasskeyLockOnOpen(enabled: Boolean) {
        val current = sessionStore.currentPasskeyConfig()
        if (current.isEnabled) {
            sessionStore.savePasskeyConfig(current.copy(lockOnOpen = enabled))
        }
    }

    suspend fun clearPasskey() {
        sessionStore.clearPasskeyConfig()
    }

    sealed interface PasskeyVerifyOutcome {
        data object PrimaryMatch : PasskeyVerifyOutcome
        data class DecoyMatch(val targetUserId: String) : PasskeyVerifyOutcome
        data object NoMatch : PasskeyVerifyOutcome
    }

    suspend fun saveDecoyPasskey(
        type: PasskeyType,
        rawSecret: String,
        targetUserId: String,
    ): AppResult<Unit> = safeCall {
        val session = requireSession()
        val current = sessionStore.currentPasskeyConfig()
        val normalizedSecret = when (type) {
            PasskeyType.PIN -> {
                if (!AuthCrypto.validatePasskeyPin(rawSecret)) {
                    throw IllegalArgumentException("Enter a 4 to 6 digit decoy PIN.")
                }
                rawSecret
            }
            PasskeyType.PATTERN -> {
                val nodes = rawSecret.split("-").mapNotNull { it.toIntOrNull() }
                if (!AuthCrypto.validatePattern(nodes)) {
                    throw IllegalArgumentException("Connect at least 4 dots for your decoy pattern.")
                }
                AuthCrypto.encodePattern(nodes)
            }
            else -> throw IllegalArgumentException("Decoy lock supports Pattern or PIN.")
        }
        val boundId = current.boundUserId.ifBlank { session.userId }
        val sameAsPrimary = current.type == type && current.digestHash.isNotBlank() && withContext(Dispatchers.Default) {
            AuthCrypto.verifyPasskeyDigest(boundId, type, normalizedSecret, current.digestHash)
        }
        if (sameAsPrimary) {
            throw IllegalArgumentException("Decoy must be different from your primary passkey.")
        }
        val decoyDigest = withContext(Dispatchers.Default) {
            AuthCrypto.derivePasskeyDigest(boundId, type, normalizedSecret)
        }
        sessionStore.saveDecoyPasskey(
            decoyType = type,
            decoyDigestHash = decoyDigest,
            decoyTargetUserId = targetUserId,
        )
    }

    suspend fun clearDecoyPasskey() {
        sessionStore.clearDecoyPasskey()
    }

    suspend fun verifyLocalPasskey(candidateSecret: String): Boolean =
        verifyLocalPasskeyWithDecoy(candidateSecret) !is PasskeyVerifyOutcome.NoMatch

    suspend fun verifyLocalPasskeyWithDecoy(candidateSecret: String): PasskeyVerifyOutcome {
        val session = sessionStore.currentSession() ?: return PasskeyVerifyOutcome.NoMatch
        val config = sessionStore.currentPasskeyConfig()
        if (!config.isEnabled) return PasskeyVerifyOutcome.NoMatch
        val targetUserId = config.boundUserId.ifBlank { session.userId }

        if (config.type != PasskeyType.BIOMETRIC_DEVICE && config.digestHash.isNotBlank()) {
            val matchesPrimary = withContext(Dispatchers.Default) {
                AuthCrypto.verifyPasskeyDigest(
                    userId = targetUserId,
                    type = config.type,
                    candidateSecret = candidateSecret,
                    storedDigestHex = config.digestHash,
                )
            }
            if (matchesPrimary) return PasskeyVerifyOutcome.PrimaryMatch
        }

        // Decoy Vault PIN or Pattern is verified even if the primary passkey is Biometric or a different type
        if (config.hasDecoy) {
            val matchesDecoy = withContext(Dispatchers.Default) {
                AuthCrypto.verifyPasskeyDigest(
                    userId = targetUserId,
                    type = config.decoyType,
                    candidateSecret = candidateSecret,
                    storedDigestHex = config.decoyDigestHash,
                )
            }
            if (matchesDecoy) {
                return PasskeyVerifyOutcome.DecoyMatch(config.decoyTargetUserId)
            }
        }
        return PasskeyVerifyOutcome.NoMatch
    }

    suspend fun loadHomeFeed(onlyFollowing: Boolean = false): AppResult<List<PostItem>> = safeCall {
        val session = requireSession()
        coroutineScope {
            val postsDeferred = async {
                val rpcRes = runCatching {
                    api.getVisibleFeedPosts(VisibleFeedRequest(session.sessionToken, 80))
                }.getOrNull()
                if (rpcRes != null && rpcRes.isSuccessful && rpcRes.body() != null) {
                    rpcRes.body().orEmpty()
                } else {
                    unwrapBody(api.getPosts(), "Failed to load feed.")
                        .filterNot { it.isArchived == true }
                }
            }
            val blockedDeferred = async {
                runCatching { unwrapBody(api.getMyBlockedUsers(SessionOnlyRequest(session.sessionToken)), "") }
                    .getOrDefault(emptyList())
                    .map { it.id }
                    .toSet()
            }
            val followingDeferred = async {
                if (onlyFollowing) {
                    runCatching { unwrapBody(api.getFollowing("eq.${session.userId}"), "") }
                        .getOrDefault(emptyList())
                        .map { it.followingId }
                        .toSet()
                } else {
                    emptySet()
                }
            }

            val rawPosts = postsDeferred.await()
            val blockedIds = blockedDeferred.await()
            val followingIds = followingDeferred.await()

            val visiblePosts = rawPosts.filter { post ->
                post.userId !in blockedIds &&
                    post.isArchived != true &&
                    (!onlyFollowing || post.userId in followingIds || post.userId == session.userId)
            }
            hydratePosts(visiblePosts, session)
        }
    }

    suspend fun loadDiscoverPosts(limit: Int = 60): AppResult<List<PostItem>> = safeCall {
        val session = requireSession()
        val safeLimit = limit.coerceIn(1, 120)
        val rpcRes = runCatching {
            api.getDiscoverPosts(VisibleFeedRequest(session.sessionToken, safeLimit))
        }.getOrNull()

        if (rpcRes != null && rpcRes.isSuccessful && rpcRes.body() != null) {
            val rawPosts = rpcRes.body().orEmpty().filter { post ->
                post.userId != session.userId && post.isArchived != true
            }
            return@safeCall hydratePosts(rawPosts, session)
        }

        // Fallback if get_discover_posts RPC is not yet deployed in Supabase
        coroutineScope {
            val postsDeferred = async {
                val visibleRes = runCatching {
                    api.getVisibleFeedPosts(VisibleFeedRequest(session.sessionToken, 120))
                }.getOrNull()
                if (visibleRes != null && visibleRes.isSuccessful && visibleRes.body() != null) {
                    visibleRes.body().orEmpty()
                } else {
                    unwrapBody(api.getPosts(limit = 120), "Failed to load discover feed.")
                }
            }
            val followingDeferred = async {
                runCatching { unwrapBody(api.getFollowing("eq.${session.userId}"), "") }
                    .getOrDefault(emptyList())
                    .map { it.followingId }
                    .toSet()
            }
            val blockedDeferred = async {
                runCatching { unwrapBody(api.getMyBlockedUsers(SessionOnlyRequest(session.sessionToken)), "") }
                    .getOrDefault(emptyList())
                    .map { it.id }
                    .toSet()
            }

            val rawPosts = postsDeferred.await()
            val followingIds = followingDeferred.await()
            val blockedIds = blockedDeferred.await()

            val nonFollowedPosts = rawPosts.filter { post ->
                post.userId != session.userId &&
                    post.userId !in followingIds &&
                    post.userId !in blockedIds &&
                    post.isArchived != true
            }
            val hydrated = hydratePosts(nonFollowedPosts, session)
            hydrated
                .sortedWith(
                    compareByDescending<PostItem> { it.likeCount * 2 + it.commentCount * 3 }
                        .thenByDescending { it.likeCount + it.commentCount }
                        .thenByDescending { it.createdAt },
                )
                .take(safeLimit)
        }
    }

    /**
     * Personalized Explore feed: merges top public trending posts with recent posts from followed
     * creators so the discovery algorithm can surface both engagement trends and followed-user updates.
     * Also returns current follow/request state so creators show accurate Follow/Following pills.
     */
    suspend fun loadExploreTrendingPosts(
        limit: Int = 60,
    ): AppResult<Triple<List<PostItem>, Set<String>, Set<String>>> = safeCall {
        val session = requireSession()
        val safeLimit = limit.coerceIn(1, 120)

        coroutineScope {
            val followingDeferred = async {
                runCatching { unwrapBody(api.getFollowing("eq.${session.userId}"), "") }
                    .getOrDefault(emptyList())
                    .map { it.followingId }
                    .toSet()
            }
            val sentRequestsDeferred = async {
                runCatching {
                    unwrapBody(api.getMySentFollowRequestIds(SessionOnlyRequest(session.sessionToken)), "")
                }.getOrDefault(emptyList())
                    .map { it.targetId }
                    .toSet()
            }
            val visibleFeedDeferred = async {
                runCatching {
                    api.getVisibleFeedPosts(VisibleFeedRequest(session.sessionToken, 100))
                }.getOrNull()
            }

            val rpcRes = runCatching {
                api.getExploreTrendingPosts(VisibleFeedRequest(session.sessionToken, safeLimit))
            }.getOrNull()

            val followedIds = followingDeferred.await()
            val sentIds = sentRequestsDeferred.await()
            val visibleFeedRes = visibleFeedDeferred.await()

            val hydrated = if (rpcRes != null && rpcRes.isSuccessful && rpcRes.body() != null) {
                val trendingRaw = rpcRes.body().orEmpty().filter { it.isArchived != true }
                val followedRecentRaw = if (visibleFeedRes != null && visibleFeedRes.isSuccessful) {
                    visibleFeedRes.body().orEmpty()
                        .filter { it.isArchived != true && it.userId in followedIds }
                        .take(30)
                } else {
                    emptyList()
                }
                val mergedRaw = (trendingRaw + followedRecentRaw).distinctBy { it.id }
                hydratePosts(mergedRaw, session)
            } else {
                // Graceful fallback if get_explore_trending_posts RPC is not yet applied in Supabase
                val blockedDeferred = async {
                    runCatching { unwrapBody(api.getMyBlockedUsers(SessionOnlyRequest(session.sessionToken)), "") }
                        .getOrDefault(emptyList())
                        .map { it.id }
                        .toSet()
                }
                val rawPosts = if (visibleFeedRes != null && visibleFeedRes.isSuccessful && visibleFeedRes.body() != null) {
                    visibleFeedRes.body().orEmpty()
                } else {
                    unwrapBody(api.getPosts(limit = 140), "Failed to load Explore feed.")
                }
                val blockedIds = blockedDeferred.await()
                val visiblePosts = rawPosts.filter { post ->
                    post.userId !in blockedIds &&
                        post.isArchived != true &&
                        (session.isDeveloper || post.isPrivate != true || post.userId in followedIds)
                }
                hydratePosts(visiblePosts, session)
            }

            val ranked = com.example.domain.TrendingPopularityScorer
                .rankPersonalizedDiscovery(
                    posts = hydrated,
                    followedUserIds = followedIds,
                )
                .map { it.post }
                .take(safeLimit)

            Triple(ranked, followedIds, sentIds)
        }
    }

    suspend fun loadPostDetail(postId: String): AppResult<PostItem> = safeCall {
        val session = requireSession()
        val rpcRes = api.getVisiblePostById(DeletePostRequest(session.sessionToken, postId))
        val rows = if (rpcRes.isSuccessful) {
            rpcRes.body().orEmpty()
        } else if (rpcRes.code() == 404) {
            unwrapBody(api.getPostById("eq.$postId"), "Post not found.")
        } else {
            unwrapBody(rpcRes, "Post not found.")
        }
        val post = rows.firstOrNull { session.isDeveloper || it.userId == session.userId || it.isPrivate != true }
            ?: throw ApiError("This post is no longer available.")
        hydratePosts(listOf(post), session).first()
    }

    suspend fun toggleLike(postId: String): AppResult<Pair<Boolean, Int>> = safeCall {
        val session = requireSession()
        val dto = unwrapSingleRow(
            api.togglePostLike(ToggleLikeRequest(session.sessionToken, postId)),
            defaultError = "Could not update like.",
        )
        dto.isLiked to dto.likeCount.toInt()
    }

    suspend fun toggleSavePost(postId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.toggleSavePost(ToggleSavePostRequest(session.sessionToken, postId)),
            defaultError = "Could not update saved post.",
        )
    }

    suspend fun loadComments(postId: String): AppResult<List<CommentItem>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(api.getCommentsForPost("eq.$postId"), "Could not load comments.")
        val authorIds = rows.map { it.userId }.distinct()
        val authorsById = if (authorIds.isNotEmpty()) {
            val filter = "in.(${authorIds.joinToString(",")})"
            runCatching { unwrapBody(api.getPublicProfilesByIds(filter), "") }
                .getOrDefault(emptyList())
                .associateBy { it.id }
        } else {
            emptyMap()
        }
        val remoteComments = rows.map { dto ->
            val liveUsername = authorsById[dto.userId]?.username?.ifBlank { null }
                ?: if (dto.userId == session.userId) session.username else dto.username
            CommentItem(
                id = dto.id,
                postId = dto.postId,
                userId = dto.userId,
                authorUsername = liveUsername,
                body = dto.body,
                createdAt = dto.createdAt.orEmpty(),
            )
        }
        val localReplies = sessionStore.getLocalAutoDmRepliesForPost(postId)
        val existingIds = remoteComments.map { it.id }.toSet()
        (remoteComments + localReplies.filterNot { it.id in existingIds })
            .sortedBy { it.createdAt }
    }

    suspend fun addComment(postId: String, body: String): AppResult<CommentItem> =
        when (val res = addCommentWithAutoDm(postId, body)) {
            is AppResult.Success -> AppResult.Success(res.data.comment)
            is AppResult.Error -> res
        }

    suspend fun addCommentWithAutoDm(postId: String, body: String): AppResult<CommentSubmissionResult> = safeCall {
        val session = requireSession()
        val cleanBody = body.trim()
        val dto = unwrapBody(
            api.addPostComment(AddCommentRequest(session.sessionToken, postId, cleanBody)),
            "Could not post comment.",
        )
        val comment = CommentItem(
            id = dto.id,
            postId = dto.postId,
            userId = dto.userId,
            authorUsername = dto.username.ifBlank { session.username },
            body = dto.body,
            createdAt = dto.createdAt.orEmpty(),
        )
        val autoDmOutcome = runCatching {
            evaluateAndDeliverAutoDm(
                postId = postId,
                commentBody = cleanBody,
                session = session,
                forceFollowVerified = false,
            )
        }.getOrDefault(AutoDmTriggerOutcome.None)

        CommentSubmissionResult(
            comment = comment,
            autoDmOutcome = autoDmOutcome,
        )
    }

    suspend fun completeAutoDmAfterFollow(
        postId: String,
        creatorId: String,
        commentBody: String,
    ): AppResult<AutoDmTriggerOutcome> = safeCall {
        val session = requireSession()
        if (session.userId == creatorId) {
            return@safeCall AutoDmTriggerOutcome.None
        }
        val currentFollowers = runCatching {
            unwrapBody(api.getFollowers("eq.$creatorId"), "")
        }.getOrDefault(emptyList())
        var isFollowingNow = currentFollowers.any { it.followerId == session.userId }
        if (!isFollowingNow) {
            val toggleDto = unwrapSingleRow(
                api.toggleFollowUser(ToggleFollowRequest(session.sessionToken, creatorId)),
                "Could not follow creator.",
            )
            isFollowingNow = toggleDto.isFollowing
            if (!isFollowingNow && toggleDto.isRequested == true) {
                throw ApiError("Follow request sent. Auto DM will unlock once accepted.")
            }
        }
        if (!isFollowingNow) {
            throw ApiError("Follow @creator first to unlock this Auto DM.")
        }
        evaluateAndDeliverAutoDm(
            postId = postId,
            commentBody = commentBody,
            session = session,
            forceFollowVerified = true,
        )
    }

    private suspend fun evaluateAndDeliverAutoDm(
        postId: String,
        commentBody: String,
        session: UserSession,
        forceFollowVerified: Boolean,
    ): AutoDmTriggerOutcome {
        val postDto = runCatching {
            val rpcRes = api.getVisiblePostById(DeletePostRequest(session.sessionToken, postId))
            if (rpcRes.isSuccessful && !rpcRes.body().isNullOrEmpty()) {
                rpcRes.body()!!.first()
            } else {
                api.getPostById("eq.$postId").body()?.firstOrNull()
            }
        }.getOrNull() ?: return AutoDmTriggerOutcome.None

        val creatorId = postDto.userId
        val creatorProfile = runCatching {
            api.getPublicProfileById("eq.$creatorId").body()?.firstOrNull()
        }.getOrNull()
        val creatorUsername = creatorProfile?.username?.takeIf { it.isNotBlank() }
            ?: postDto.username.ifBlank { "creator" }

        val rule = sessionStore.getAutoDmRule(postId)
            ?: sessionStore.parseSingleAutoDmRule(postDto.autoDmRuleJson, postId)
            ?: return AutoDmTriggerOutcome.None

        val alreadyDelivered = sessionStore.hasAutoDmDelivered(postId, session.userId)
        if (!AutoDmMatcher.matchesComment(rule, commentBody)) {
            return AutoDmTriggerOutcome.None
        }
        if (!AutoDmMatcher.canTriggerForUser(rule, creatorId, session.userId, alreadyDelivered)) {
            return if (rule.enabled && creatorId != session.userId && alreadyDelivered) {
                AutoDmTriggerOutcome.AlreadySent(postId = postId, creatorUsername = creatorUsername)
            } else {
                AutoDmTriggerOutcome.None
            }
        }

        if (rule.requireFollower && !forceFollowVerified) {
            val followers = runCatching {
                unwrapBody(api.getFollowers("eq.$creatorId"), "")
            }.getOrDefault(emptyList())
            val isFollower = followers.any { it.followerId == session.userId }
            if (!isFollower) {
                return AutoDmTriggerOutcome.FollowRequired(
                    postId = postId,
                    creatorId = creatorId,
                    creatorUsername = creatorUsername,
                    commentBody = commentBody,
                )
            }
        }

        val payload = AutoDmMessagePayload(
            postId = postId,
            creatorUsername = creatorUsername,
            message = rule.dmMessage.trim(),
            ctaLabel = if (rule.normalizedCtaUrl.isNotBlank()) rule.effectiveCtaLabel else "",
            ctaUrl = rule.normalizedCtaUrl,
            isFollowPrompt = false,
        )
        val encodedBody = AutoDmMessageCodec.encode(payload)
        val creatorSession = sessionStore.getSavedSessionForUser(creatorId)
        val nowIso = currentUtcIsoTimestamp()

        val deliveredMessageId: String = if (creatorSession != null) {
            val creatorIdentity = sessionStore.getOrCreateE2eeIdentity(creatorSession.userId)
            val peerPub = sessionStore.getPeerPublicKey(session.userId)
            val encrypted = E2eeCryptoEngine.encryptDirectText(
                plaintext = encodedBody,
                myUserId = creatorSession.userId,
                partnerId = session.userId,
                ownPrivateKeyB64 = creatorIdentity.privateKeyB64,
                peerPublicKeyB64 = peerPub,
            )
            val sentDto = runCatching {
                unwrapSingleRow(
                    api.sendDirectMessage(
                        SendDmRequest(
                            sessionToken = creatorSession.sessionToken,
                            recipientId = session.userId,
                            body = encrypted,
                            sharedPostId = postId,
                            messageType = "post",
                        ),
                    ),
                    "",
                )
            }.getOrNull()
            if (sentDto != null && sentDto.id.isNotBlank()) {
                sentDto.id
            } else {
                val localId = "autodm_${UUID.randomUUID()}"
                sessionStore.saveLocalAutoDmMessage(
                    DmMessage(
                        id = localId,
                        senderId = creatorId,
                        senderUsername = creatorUsername,
                        recipientId = session.userId,
                        body = encodedBody,
                        sharedPostId = postId,
                        messageType = DmMessageType.POST,
                        isRead = false,
                        createdAt = nowIso,
                    ),
                )
                localId
            }
        } else {
            val localId = "autodm_${UUID.randomUUID()}"
            sessionStore.saveLocalAutoDmMessage(
                DmMessage(
                    id = localId,
                    senderId = creatorId,
                    senderUsername = creatorUsername,
                    recipientId = session.userId,
                    body = encodedBody,
                    sharedPostId = postId,
                    messageType = DmMessageType.POST,
                    isRead = false,
                    createdAt = nowIso,
                ),
            )
            localId
        }

        sessionStore.markAutoDmDelivered(postId, session.userId)
        sessionStore.incrementAutoDmSentCount(postId)

        var publicReplyComment: CommentItem? = null
        val cleanReply = rule.publicReplyText.trim()
        if (rule.publicReplyEnabled && cleanReply.isNotEmpty()) {
            publicReplyComment = if (creatorSession != null) {
                val replyDto = runCatching {
                    unwrapBody(
                        api.addPostComment(
                            AddCommentRequest(creatorSession.sessionToken, postId, cleanReply),
                        ),
                        "",
                    )
                }.getOrNull()
                if (replyDto != null) {
                    CommentItem(
                        id = replyDto.id,
                        postId = replyDto.postId,
                        userId = replyDto.userId,
                        authorUsername = replyDto.username.ifBlank { creatorUsername },
                        body = replyDto.body,
                        createdAt = replyDto.createdAt.orEmpty(),
                    )
                } else {
                    val localReply = CommentItem(
                        id = "autoreply_${UUID.randomUUID()}",
                        postId = postId,
                        userId = creatorId,
                        authorUsername = creatorUsername,
                        body = cleanReply,
                        createdAt = currentUtcIsoTimestamp(),
                    )
                    sessionStore.saveLocalAutoDmPublicReply(localReply)
                    localReply
                }
            } else {
                val localReply = CommentItem(
                    id = "autoreply_${UUID.randomUUID()}",
                    postId = postId,
                    userId = creatorId,
                    authorUsername = creatorUsername,
                    body = cleanReply,
                    createdAt = currentUtcIsoTimestamp(),
                )
                sessionStore.saveLocalAutoDmPublicReply(localReply)
                localReply
            }
        }

        return AutoDmTriggerOutcome.Delivered(
            postId = postId,
            creatorId = creatorId,
            creatorUsername = creatorUsername,
            dmMessageId = deliveredMessageId,
            dmBody = encodedBody,
            publicReplyComment = publicReplyComment,
        )
    }

    private fun currentUtcIsoTimestamp(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    suspend fun deleteOwnComment(commentId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.deleteOwnComment(DeleteCommentRequest(session.sessionToken, commentId)),
            "Could not delete comment.",
        )
    }

    suspend fun publishPost(
        uri: Uri,
        mediaType: MediaType,
        caption: String,
        location: String = "",
        isPrivate: Boolean = false,
        onProgress: (UploadProgress) -> Unit,
    ): AppResult<PostItem> = publishCarouselPost(
        items = listOf(uri to mediaType),
        caption = caption,
        location = location,
        isPrivate = isPrivate,
        onProgress = onProgress,
    )

    suspend fun publishCarouselPost(
        items: List<Pair<Uri, MediaType>>,
        caption: String,
        location: String = "",
        isPrivate: Boolean = false,
        videoProfile: VideoExportProfile = VideoExportProfile.STANDARD_720P,
        thumbnailTimestampsByIndex: Map<Int, Long> = emptyMap(),
        stegoLayersByIndex: Map<Int, com.example.domain.StegoLayerInput> = emptyMap(),
        autoDmRule: AutoDmRule? = null,
        timeCapsule: TimeCapsuleConfig? = null,
        onProgress: (UploadProgress) -> Unit,
    ): AppResult<PostItem> = safeCall {
        val session = requireSession()
        if (items.isEmpty()) throw IllegalArgumentException("Select at least one photo or video.")

        val total = items.size
        val uploadedSlides = mutableListOf<Pair<MediaType, UploadedMediaPayload>>()
        items.forEachIndexed { index, (uri, mediaType) ->
            val prefix = if (total > 1) "Item ${index + 1} of $total: " else ""
            val uploaded = compressAndUploadMedia(
                uri = uri,
                mediaType = mediaType,
                videoProfile = videoProfile,
                thumbnailTimestampMs = thumbnailTimestampsByIndex[index],
                stegoLayer = stegoLayersByIndex[index],
                onProgress = { itemProgress ->
                    val overallPct = (((index * 100) + itemProgress.percent) / total).coerceIn(0, 99)
                    onProgress(
                        itemProgress.copy(
                            percent = overallPct,
                            statusMessage = "$prefix${itemProgress.statusMessage}",
                        ),
                    )
                },
            )
            uploadedSlides += mediaType to uploaded
        }

        val firstType = uploadedSlides.first().first
        val firstPayload = uploadedSlides.first().second
        val mediaItemDtos = if (uploadedSlides.size > 1) {
            uploadedSlides.map { (type, payload) ->
                PostMediaItemDto(
                    mediaType = type.wireValue,
                    mediaUrl = payload.mediaUrl,
                    thumbnailUrl = payload.thumbnailUrl,
                    durationMs = payload.durationMs,
                    aspectRatio = payload.aspectRatio,
                )
            }
        } else {
            emptyList()
        }

        onProgress(
            UploadProgress(
                stage = UploadStage.PUBLISHING,
                percent = 100,
                statusMessage = if (isPrivate) "Saving privately…" else "Publishing…",
            ),
        )

        val primaryRes = api.createPost(
            CreatePostRequest(
                sessionToken = session.sessionToken,
                mediaType = firstType.wireValue,
                mediaUrl = firstPayload.mediaUrl,
                thumbnailUrl = firstPayload.thumbnailUrl,
                durationMs = firstPayload.durationMs,
                aspectRatio = firstPayload.aspectRatio,
                caption = caption.trim(),
                location = location.trim(),
                isPrivate = isPrivate,
                mediaItems = mediaItemDtos,
            ),
        )
        val response = if (!primaryRes.isSuccessful && primaryRes.code() == 404) {
            if (mediaItemDtos.isNotEmpty()) {
                throw ApiError("Multi-media carousel posts require running the latest supabase_schema.sql in Supabase SQL Editor.")
            }
            val privateRes = api.createPostLegacyWithPrivate(
                LegacyCreatePostWithPrivateRequest(
                    sessionToken = session.sessionToken,
                    mediaType = firstType.wireValue,
                    mediaUrl = firstPayload.mediaUrl,
                    thumbnailUrl = firstPayload.thumbnailUrl,
                    durationMs = firstPayload.durationMs,
                    aspectRatio = firstPayload.aspectRatio,
                    caption = caption.trim(),
                    location = location.trim(),
                    isPrivate = isPrivate,
                ),
            )
            if (!privateRes.isSuccessful && privateRes.code() == 404) {
                if (isPrivate) {
                    throw ApiError("Private posts require running the latest supabase_schema.sql in Supabase SQL Editor.")
                }
                api.createPostLegacy(
                    LegacyCreatePostRequest(
                        sessionToken = session.sessionToken,
                        mediaType = firstType.wireValue,
                        mediaUrl = firstPayload.mediaUrl,
                        thumbnailUrl = firstPayload.thumbnailUrl,
                        durationMs = firstPayload.durationMs,
                        aspectRatio = firstPayload.aspectRatio,
                        caption = caption.trim(),
                        location = location.trim(),
                    ),
                )
            } else {
                privateRes
            }
        } else {
            primaryRes
        }
        val created = unwrapBody(response, defaultError = "Could not publish post.")
        onProgress(UploadProgress(stage = UploadStage.DONE, percent = 100, statusMessage = "Published"))

        val mappedItems = created.mediaItems.orEmpty()
            .filter { it.mediaUrl.isNotBlank() }
            .map { dto ->
                PostMediaItem(
                    mediaType = MediaType.fromWire(dto.mediaType),
                    mediaUrl = dto.mediaUrl,
                    thumbnailUrl = dto.thumbnailUrl,
                    durationMs = dto.durationMs ?: 0L,
                    aspectRatio = (dto.aspectRatio ?: 1f).coerceIn(0.4f, 2.5f),
                )
            }

        val persistedAutoDmRule = if (autoDmRule != null && autoDmRule.enabled) {
            autoDmRule.copy(
                postId = created.id,
                updatedAtMs = System.currentTimeMillis(),
            ).also { sessionStore.saveAutoDmRule(it) }
        } else {
            null
        }

        val persistedTimeCapsule = if (timeCapsule != null && timeCapsule.enabled) {
            val nowMs = System.currentTimeMillis()
            val unlockMs = TimeCapsuleClock.computeUnlockTimestampMs(
                sealedAtMs = nowMs,
                preset = timeCapsule.preset,
                customHours = timeCapsule.customHours,
            )
            timeCapsule.copy(
                postId = created.id,
                teaserNote = timeCapsule.teaserNote.trim(),
                sealedAtMs = nowMs,
                unlockAtMs = unlockMs,
                unlockedEarly = false,
                updatedAtMs = nowMs,
            ).also { sessionStore.saveTimeCapsule(it) }
        } else {
            null
        }

        PostItem(
            id = created.id,
            userId = created.userId,
            authorUsername = created.username,
            authorAvatarUrl = session.avatarUrl,
            mediaType = MediaType.fromWire(created.mediaType),
            mediaUrl = created.mediaUrl,
            thumbnailUrl = created.thumbnailUrl,
            durationMs = created.durationMs ?: 0L,
            aspectRatio = created.aspectRatio ?: 1f,
            caption = created.caption.orEmpty(),
            location = created.location.orEmpty(),
            createdAt = created.createdAt.orEmpty(),
            likeCount = 0,
            commentCount = 0,
            isLikedByMe = false,
            isSavedByMe = false,
            isPrivate = created.isPrivate ?: isPrivate,
            mediaItems = mappedItems,
            autoDmRule = persistedAutoDmRule,
            timeCapsule = persistedTimeCapsule,
        )
    }

    suspend fun updateOwnPost(postId: String, caption: String, location: String): AppResult<PostItem> = safeCall {
        val session = requireSession()
        val updated = unwrapBody(
            api.updateOwnPost(UpdatePostRequest(session.sessionToken, postId, caption.trim(), location.trim())),
            "Could not update post.",
        )
        hydratePosts(listOf(updated), session).first()
    }

    suspend fun deleteOwnPost(postId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        val existing = runCatching {
            api.getPostById(idFilter = "eq.$postId").body()?.firstOrNull()
        }.getOrNull()
        val deleted = unwrapBody(
            api.deleteOwnPost(DeletePostRequest(session.sessionToken, postId)),
            "Could not delete post.",
        )
        if (deleted && existing != null) {
            mediaUploader.deleteFromSupabaseStorageIfOwned(existing.mediaUrl)
            mediaUploader.deleteFromSupabaseStorageIfOwned(existing.thumbnailUrl)
        }
        deleted
    }

    // --- 24-Hour Stories ---

    suspend fun loadActiveStories(): AppResult<List<StoryGroup>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(api.getActiveStories(SessionOnlyRequest(session.sessionToken)), "Could not load stories.")
        val authorIds = rows.map { it.userId }.distinct()
        val authorsById = if (authorIds.isNotEmpty()) {
            val filter = "in.(${authorIds.joinToString(",")})"
            runCatching { unwrapBody(api.getPublicProfilesByIds(filter), "") }
                .getOrDefault(emptyList())
                .associateBy { it.id }
        } else {
            emptyMap()
        }
        val items = rows
            .filter { dto -> session.isDeveloper || dto.userId == session.userId || dto.isPrivate != true }
            .map { dto ->
                val liveProfile = authorsById[dto.userId]
                val liveUsername = liveProfile?.username?.ifBlank { null }
                    ?: if (dto.userId == session.userId) session.username else dto.username
                val liveAvatar = liveProfile?.avatarUrl ?: dto.avatarUrl
                StoryItem(
                    id = dto.id,
                    userId = dto.userId,
                    username = liveUsername,
                    avatarUrl = liveAvatar,
                    mediaType = MediaType.fromWire(dto.mediaType),
                    mediaUrl = dto.mediaUrl,
                    thumbnailUrl = dto.thumbnailUrl,
                    durationMs = dto.durationMs ?: 5000L,
                    caption = dto.caption.orEmpty(),
                    createdAt = dto.createdAt.orEmpty(),
                    expiresAt = dto.expiresAt.orEmpty(),
                    isViewed = dto.isViewed ?: false,
                    viewCount = (dto.viewCount ?: 0L).toInt(),
                    isCloseFriends = dto.isCloseFriends ?: false,
                    isPrivate = dto.isPrivate ?: false,
                )
            }
        items.groupBy { it.userId }.map { (uid, list) ->
            val first = list.first()
            StoryGroup(
                userId = uid,
                username = first.username,
                avatarUrl = first.avatarUrl,
                stories = list,
            )
        }.sortedWith(
            compareByDescending<StoryGroup> { it.userId == session.userId }
                .thenByDescending { it.hasUnviewed },
        )
    }

    suspend fun publishStory(
        uri: Uri,
        mediaType: MediaType,
        caption: String,
        isCloseFriends: Boolean = false,
        isPrivate: Boolean = false,
        videoProfile: VideoExportProfile = VideoExportProfile.STANDARD_720P,
        thumbnailTimestampMs: Long? = null,
        stegoLayer: com.example.domain.StegoLayerInput? = null,
        onProgress: (UploadProgress) -> Unit,
    ): AppResult<StoryItem> = safeCall {
        val session = requireSession()
        val uploaded = compressAndUploadMedia(
            uri = uri,
            mediaType = mediaType,
            videoProfile = videoProfile,
            thumbnailTimestampMs = thumbnailTimestampMs,
            stegoLayer = stegoLayer,
            onProgress = onProgress,
            isTemporaryStory = true,
        )
        onProgress(
            UploadProgress(
                stage = UploadStage.PUBLISHING,
                percent = 100,
                statusMessage = when {
                    isPrivate -> "Saving private story…"
                    isCloseFriends -> "Sharing Close Friends story…"
                    else -> "Sharing story…"
                },
            ),
        )
        val duration = if (mediaType == MediaType.VIDEO) {
            uploaded.durationMs.coerceIn(2_000L, 60_000L)
        } else {
            5_000L
        }
        val effectiveCloseFriends = if (isPrivate) false else isCloseFriends
        val primaryRes = api.createStory(
            CreateStoryRequest(
                sessionToken = session.sessionToken,
                mediaType = mediaType.wireValue,
                mediaUrl = uploaded.mediaUrl,
                thumbnailUrl = uploaded.thumbnailUrl,
                durationMs = duration,
                caption = caption.trim(),
                isCloseFriends = effectiveCloseFriends,
                isPrivate = isPrivate,
            ),
        )
        val response = if (!primaryRes.isSuccessful && primaryRes.code() == 404) {
            if (isPrivate) {
                throw ApiError("Private stories require running the latest supabase_schema.sql in Supabase SQL Editor.")
            }
            api.createStoryLegacy(
                LegacyCreateStoryRequest(
                    sessionToken = session.sessionToken,
                    mediaType = mediaType.wireValue,
                    mediaUrl = uploaded.mediaUrl,
                    thumbnailUrl = uploaded.thumbnailUrl,
                    durationMs = duration,
                    caption = caption.trim(),
                    isCloseFriends = effectiveCloseFriends,
                ),
            )
        } else {
            primaryRes
        }
        val dto = unwrapBody(response, "Could not share story.")
        onProgress(UploadProgress(stage = UploadStage.DONE, percent = 100, statusMessage = "Story live"))
        StoryItem(
            id = dto.id,
            userId = dto.userId,
            username = dto.username,
            avatarUrl = session.avatarUrl,
            mediaType = MediaType.fromWire(dto.mediaType),
            mediaUrl = dto.mediaUrl,
            thumbnailUrl = dto.thumbnailUrl,
            durationMs = dto.durationMs ?: duration,
            caption = dto.caption.orEmpty(),
            createdAt = dto.createdAt.orEmpty(),
            expiresAt = dto.expiresAt.orEmpty(),
            isViewed = true,
            viewCount = 0,
            isCloseFriends = dto.isCloseFriends ?: effectiveCloseFriends,
            isPrivate = dto.isPrivate ?: isPrivate,
        )
    }

    suspend fun markStoryViewed(storyId: String) {
        val session = sessionStore.currentSession() ?: return
        runCatching { api.markStoryViewed(StoryIdRequest(session.sessionToken, storyId)) }
    }

    suspend fun deleteOwnStory(storyId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(api.deleteOwnStory(StoryIdRequest(session.sessionToken, storyId)), "Could not delete story.")
    }

    // --- Direct Messages (End-to-End Encrypted) ---

    private suspend fun decryptDmMessage(
        raw: DmMessage,
        myUserId: String,
        partnerId: String,
        ownPrivateKeyB64: String?,
        peerPublicKeyB64: String?,
    ): DmMessage {
        val decryptedBody = E2eeCryptoEngine.decryptDirectText(
            payload = raw.body,
            myUserId = myUserId,
            partnerId = partnerId,
            ownPrivateKeyB64 = ownPrivateKeyB64,
            peerPublicKeyB64 = peerPublicKeyB64,
        )
        val decryptedReply = raw.replyPreview?.let { preview ->
            E2eeCryptoEngine.decryptDirectText(
                payload = preview,
                myUserId = myUserId,
                partnerId = partnerId,
                ownPrivateKeyB64 = ownPrivateKeyB64,
                peerPublicKeyB64 = peerPublicKeyB64,
            )
        }
        val resolvedMediaUrl = if (E2eeCryptoEngine.isEncryptedMediaUrl(raw.mediaUrl)) {
            e2eeMediaResolver?.resolveDirectMediaUrl(
                rawUrl = raw.mediaUrl,
                myUserId = myUserId,
                partnerId = partnerId,
                ownPrivateKeyB64 = ownPrivateKeyB64,
                peerPublicKeyB64 = peerPublicKeyB64,
            ) ?: raw.mediaUrl
        } else {
            raw.mediaUrl
        }
        return raw.copy(
            body = decryptedBody,
            replyPreview = decryptedReply,
            mediaUrl = resolvedMediaUrl,
        )
    }

    suspend fun loadDmConversations(): AppResult<List<DmConversation>> = safeCall {
        val session = requireSession()
        val ownIdentity = sessionStore.getOrCreateE2eeIdentity(session.userId)
        val rows = unwrapBody(
            api.getDmConversations(SessionOnlyRequest(session.sessionToken)),
            "Could not load inbox.",
        )
        val remoteConvs = rows.map { dto ->
            val peerPub = sessionStore.getPeerPublicKey(dto.partnerId)
            val decryptedLast = AutoDmMessageCodec.formatInboxPreview(
                E2eeCryptoEngine.decryptDirectText(
                    payload = dto.lastMessage.orEmpty(),
                    myUserId = session.userId,
                    partnerId = dto.partnerId,
                    ownPrivateKeyB64 = ownIdentity.privateKeyB64,
                    peerPublicKeyB64 = peerPub,
                ),
            )
            DmConversation(
                partnerId = dto.partnerId,
                partnerUsername = dto.effectivePartnerUsername,
                partnerAvatarUrl = dto.effectivePartnerAvatarUrl,
                lastMessage = decryptedLast,
                lastMessageAt = dto.lastMessageAt.orEmpty(),
                unreadCount = (dto.unreadCount ?: 0L).toInt(),
            )
        }
        val localOverlay = sessionStore.getLocalAutoDmMessagesForUser(session.userId)
        if (localOverlay.isEmpty()) {
            return@safeCall remoteConvs
        }
        val byPartner = remoteConvs.associateBy { it.partnerId }.toMutableMap()
        val groupedLocal = localOverlay.groupBy { msg ->
            if (msg.senderId == session.userId) msg.recipientId else msg.senderId
        }
        val missingPartnerIds = groupedLocal.keys.filter { it !in byPartner && it.isNotBlank() }
        val fetchedProfiles = if (missingPartnerIds.isNotEmpty()) {
            val filter = "in.(${missingPartnerIds.joinToString(",")})"
            runCatching { unwrapBody(api.getPublicProfilesByIds(filter), "") }
                .getOrDefault(emptyList())
                .associateBy { it.id }
        } else {
            emptyMap()
        }
        groupedLocal.forEach { (partnerId, msgs) ->
            val latest = msgs.maxByOrNull { it.createdAt } ?: return@forEach
            val preview = AutoDmMessageCodec.formatInboxPreview(latest.body)
            val existing = byPartner[partnerId]
            if (existing == null) {
                val profile = fetchedProfiles[partnerId]
                byPartner[partnerId] = DmConversation(
                    partnerId = partnerId,
                    partnerUsername = profile?.username?.ifBlank { null } ?: latest.senderUsername,
                    partnerAvatarUrl = profile?.avatarUrl,
                    lastMessage = preview,
                    lastMessageAt = latest.createdAt,
                    unreadCount = 1,
                )
            } else if (latest.createdAt > existing.lastMessageAt) {
                byPartner[partnerId] = existing.copy(
                    lastMessage = preview,
                    lastMessageAt = latest.createdAt,
                    unreadCount = existing.unreadCount + 1,
                )
            }
        }
        byPartner.values.sortedByDescending { it.lastMessageAt }
    }

    suspend fun loadDmMessages(partnerId: String): AppResult<List<DmMessage>> = safeCall {
        val session = requireSession()
        val ownIdentity = sessionStore.getOrCreateE2eeIdentity(session.userId)
        val peerPub = sessionStore.getPeerPublicKey(partnerId)
        val rows = unwrapBody(
            api.getDmMessages(GetDmMessagesRequest(session.sessionToken, partnerId)),
            "Could not load chat.",
        )
        val remoteMessages = coroutineScope {
            rows.map { dto ->
                async {
                    decryptDmMessage(
                        raw = dto.toDomain(),
                        myUserId = session.userId,
                        partnerId = partnerId,
                        ownPrivateKeyB64 = ownIdentity.privateKeyB64,
                        peerPublicKeyB64 = peerPub,
                    )
                }
            }.map { it.await() }
        }
        val localOverlay = sessionStore.getLocalAutoDmMessagesForUser(session.userId, partnerId)
        val existingIds = remoteMessages.map { it.id }.toSet()
        (remoteMessages + localOverlay.filterNot { it.id in existingIds })
            .sortedBy { it.createdAt }
    }

    suspend fun sendDirectMessage(
        recipientId: String,
        body: String,
        sharedPostId: String? = null,
        replyToId: String? = null,
    ): AppResult<DmMessage> = safeCall {
        val session = requireSession()
        val ownIdentity = sessionStore.getOrCreateE2eeIdentity(session.userId)
        val peerPub = sessionStore.getPeerPublicKey(recipientId)
        val plainBody = body.trim()
        val encryptedBody = if (plainBody.isNotEmpty()) {
            E2eeCryptoEngine.encryptDirectText(
                plaintext = plainBody,
                myUserId = session.userId,
                partnerId = recipientId,
                ownPrivateKeyB64 = ownIdentity.privateKeyB64,
                peerPublicKeyB64 = peerPub,
            )
        } else {
            ""
        }
        val msgType = if (sharedPostId != null) "post" else "text"
        val dto = unwrapSingleRow(
            api.sendDirectMessage(
                SendDmRequest(
                    sessionToken = session.sessionToken,
                    recipientId = recipientId,
                    body = encryptedBody,
                    sharedPostId = sharedPostId,
                    messageType = msgType,
                    replyToId = replyToId,
                ),
            ),
            "Could not send message.",
        )
        decryptDmMessage(
            raw = dto.toDomain(),
            myUserId = session.userId,
            partnerId = recipientId,
            ownPrivateKeyB64 = ownIdentity.privateKeyB64,
            peerPublicKeyB64 = peerPub,
        )
    }

    suspend fun sendDmPhoto(
        recipientId: String,
        imageUri: Uri,
        caption: String = "",
        replyToId: String? = null,
    ): AppResult<DmMessage> = safeCall {
        val session = requireSession()
        val ownIdentity = sessionStore.getOrCreateE2eeIdentity(session.userId)
        val peerPub = sessionStore.getPeerPublicKey(recipientId)
        val processed = mediaProcessor.compressImage(imageUri)
        var encryptedTempFile: File? = null
        try {
            val resolver = e2eeMediaResolver
            val finalMediaUrl: String
            if (resolver != null) {
                val plainBytes = withContext(Dispatchers.IO) { processed.mediaFile.readBytes() }
                val (encFile, blob) = resolver.encryptFileForDirectUpload(
                    plainFile = processed.mediaFile,
                    myUserId = session.userId,
                    partnerId = recipientId,
                    ownPrivateKeyB64 = ownIdentity.privateKeyB64,
                    peerPublicKeyB64 = peerPub,
                )
                encryptedTempFile = encFile
                val profiles = fetchActiveStorageProfiles("all")
                val upload = mediaUploader.uploadMedia(
                    file = encFile,
                    mimeType = "application/octet-stream",
                    storageProfiles = profiles,
                    onProfileQuotaReached = { profileId, reason ->
                        reportStorageProfileFull(session.sessionToken, profileId, reason)
                    },
                )
                upload.storageProfileId?.let { profileId ->
                    reportStorageProfileUsage(session.sessionToken, profileId, upload.uploadedBytes)
                }
                finalMediaUrl = E2eeCryptoEngine.attachE2eeMediaFragment(
                    baseUrl = upload.url,
                    tier = blob.tier,
                    ivB64 = blob.ivB64,
                    kind = "img",
                )
                resolver.cacheDecryptedMedia(finalMediaUrl, plainBytes)
            } else {
                val profiles = fetchActiveStorageProfiles("image")
                val upload = mediaUploader.uploadMedia(
                    file = processed.mediaFile,
                    mimeType = processed.mimeType,
                    storageProfiles = profiles,
                    onProfileQuotaReached = { profileId, reason ->
                        reportStorageProfileFull(session.sessionToken, profileId, reason)
                    },
                )
                upload.storageProfileId?.let { profileId ->
                    reportStorageProfileUsage(session.sessionToken, profileId, upload.uploadedBytes)
                }
                finalMediaUrl = upload.url
            }
            val cleanCaption = caption.trim()
            val encryptedCaption = if (cleanCaption.isNotEmpty()) {
                E2eeCryptoEngine.encryptDirectText(
                    plaintext = cleanCaption,
                    myUserId = session.userId,
                    partnerId = recipientId,
                    ownPrivateKeyB64 = ownIdentity.privateKeyB64,
                    peerPublicKeyB64 = peerPub,
                )
            } else {
                ""
            }
            val dto = unwrapSingleRow(
                api.sendDirectMessage(
                    SendDmRequest(
                        sessionToken = session.sessionToken,
                        recipientId = recipientId,
                        body = encryptedCaption,
                        messageType = "image",
                        mediaUrl = finalMediaUrl,
                        replyToId = replyToId,
                    ),
                ),
                "Could not send photo.",
            )
            decryptDmMessage(
                raw = dto.toDomain(),
                myUserId = session.userId,
                partnerId = recipientId,
                ownPrivateKeyB64 = ownIdentity.privateKeyB64,
                peerPublicKeyB64 = peerPub,
            )
        } finally {
            runCatching { encryptedTempFile?.delete() }
            processed.cleanup()
        }
    }

    suspend fun sendDmVoiceNote(
        recipientId: String,
        audioFile: File,
        durationMs: Long,
        replyToId: String? = null,
        transcriptBody: String = "",
    ): AppResult<DmMessage> = safeCall {
        val session = requireSession()
        val ownIdentity = sessionStore.getOrCreateE2eeIdentity(session.userId)
        val peerPub = sessionStore.getPeerPublicKey(recipientId)
        val encryptedTranscriptBody = transcriptBody.trim().takeIf { it.isNotEmpty() }?.let { plain ->
            E2eeCryptoEngine.encryptDirectText(
                plaintext = plain,
                myUserId = session.userId,
                partnerId = recipientId,
                ownPrivateKeyB64 = ownIdentity.privateKeyB64,
                peerPublicKeyB64 = peerPub,
            )
        }.orEmpty()
        var encryptedTempFile: File? = null
        try {
            val resolver = e2eeMediaResolver
            val finalMediaUrl: String
            val profiles = fetchActiveStorageProfiles("all")
            if (resolver != null) {
                val plainBytes = withContext(Dispatchers.IO) { audioFile.readBytes() }
                val (encFile, blob) = resolver.encryptFileForDirectUpload(
                    plainFile = audioFile,
                    myUserId = session.userId,
                    partnerId = recipientId,
                    ownPrivateKeyB64 = ownIdentity.privateKeyB64,
                    peerPublicKeyB64 = peerPub,
                )
                encryptedTempFile = encFile
                val upload = mediaUploader.uploadMedia(
                    file = encFile,
                    mimeType = "application/octet-stream",
                    storageProfiles = profiles,
                    onProfileQuotaReached = { profileId, reason ->
                        reportStorageProfileFull(session.sessionToken, profileId, reason)
                    },
                )
                upload.storageProfileId?.let { profileId ->
                    reportStorageProfileUsage(session.sessionToken, profileId, upload.uploadedBytes)
                }
                finalMediaUrl = E2eeCryptoEngine.attachE2eeMediaFragment(
                    baseUrl = upload.url,
                    tier = blob.tier,
                    ivB64 = blob.ivB64,
                    kind = "audio",
                )
                resolver.cacheDecryptedMedia(finalMediaUrl, plainBytes)
            } else {
                val upload = mediaUploader.uploadMedia(
                    file = audioFile,
                    mimeType = "audio/mp4",
                    storageProfiles = profiles,
                    onProfileQuotaReached = { profileId, reason ->
                        reportStorageProfileFull(session.sessionToken, profileId, reason)
                    },
                )
                upload.storageProfileId?.let { profileId ->
                    reportStorageProfileUsage(session.sessionToken, profileId, upload.uploadedBytes)
                }
                finalMediaUrl = upload.url
            }
            val dto = unwrapSingleRow(
                api.sendDirectMessage(
                    SendDmRequest(
                        sessionToken = session.sessionToken,
                        recipientId = recipientId,
                        body = encryptedTranscriptBody,
                        messageType = "audio",
                        mediaUrl = finalMediaUrl,
                        audioDurationMs = durationMs.coerceAtLeast(400L),
                        replyToId = replyToId,
                    ),
                ),
                "Could not send voice note.",
            )
            decryptDmMessage(
                raw = dto.toDomain(),
                myUserId = session.userId,
                partnerId = recipientId,
                ownPrivateKeyB64 = ownIdentity.privateKeyB64,
                peerPublicKeyB64 = peerPub,
            )
        } finally {
            runCatching { encryptedTempFile?.delete() }
            runCatching { audioFile.delete() }
        }
    }

    suspend fun reactToDm(messageId: String, reaction: String?): AppResult<String?> = safeCall {
        val session = requireSession()
        val result = unwrapBody(
            api.reactToDm(ReactToDmRequest(session.sessionToken, messageId, reaction)),
            "Could not update reaction.",
        )
        result.takeIf { it.isNotBlank() }
    }

    suspend fun unsendDm(messageId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.unsendDm(UnsendDmRequest(session.sessionToken, messageId)),
            "Could not unsend message.",
        )
    }

    suspend fun loadActiveNotes(): AppResult<List<UserNote>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(
            api.getActiveNotes(SessionOnlyRequest(session.sessionToken)),
            "Could not load notes.",
        )
        rows.map { dto ->
            UserNote(
                userId = dto.userId,
                username = dto.username,
                avatarUrl = dto.avatarUrl,
                body = dto.body.orEmpty(),
                createdAt = dto.createdAt.orEmpty(),
                expiresAt = dto.expiresAt.orEmpty(),
            )
        }
    }

    suspend fun saveUserNote(body: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.upsertUserNote(UpsertNoteRequest(session.sessionToken, body.trim().take(60))),
            "Could not save note.",
        )
    }

    // --- Group Chats ---

    suspend fun createGroupChat(name: String, memberIds: List<String>): AppResult<GroupConversation> = safeCall {
        val session = requireSession()
        val dto = unwrapSingleRow(
            api.createGroupChat(
                CreateGroupChatRequest(
                    sessionToken = session.sessionToken,
                    name = name.trim().take(60),
                    memberIds = memberIds.distinct(),
                ),
            ),
            "Could not create group chat.",
        )
        dto.toDomain()
    }

    private suspend fun decryptGroupMessage(raw: GroupMessage, groupId: String): GroupMessage {
        if (raw.messageType == GroupMessageType.SYSTEM) return raw
        val decryptedBody = E2eeCryptoEngine.decryptGroupText(raw.body, groupId)
        val decryptedReply = raw.replyPreview?.let { E2eeCryptoEngine.decryptGroupText(it, groupId) }
        val resolvedMediaUrl = if (E2eeCryptoEngine.isEncryptedMediaUrl(raw.mediaUrl)) {
            e2eeMediaResolver?.resolveGroupMediaUrl(raw.mediaUrl, groupId) ?: raw.mediaUrl
        } else {
            raw.mediaUrl
        }
        return raw.copy(
            body = decryptedBody,
            replyPreview = decryptedReply,
            mediaUrl = resolvedMediaUrl,
        )
    }

    suspend fun loadGroupConversations(): AppResult<List<GroupConversation>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(
            api.getGroupConversations(SessionOnlyRequest(session.sessionToken)),
            "Could not load groups.",
        )
        rows.map { dto ->
            val domain = dto.toDomain()
            domain.copy(
                lastMessage = E2eeCryptoEngine.decryptGroupText(domain.lastMessage, domain.groupId),
            )
        }
    }

    suspend fun loadGroupMessages(groupId: String): AppResult<List<GroupMessage>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(
            api.getGroupMessages(GroupIdRequest(session.sessionToken, groupId)),
            "Could not load group messages.",
        )
        coroutineScope {
            rows.map { dto ->
                async { decryptGroupMessage(dto.toDomain(), groupId) }
            }.map { it.await() }
        }
    }

    suspend fun sendGroupTextMessage(
        groupId: String,
        body: String,
        replyToId: String? = null,
    ): AppResult<GroupMessage> = safeCall {
        val session = requireSession()
        val plainBody = body.trim()
        val encryptedBody = if (plainBody.isNotEmpty()) {
            E2eeCryptoEngine.encryptGroupText(plainBody, groupId)
        } else {
            ""
        }
        val dto = unwrapSingleRow(
            api.sendGroupMessage(
                SendGroupMessageRequest(
                    sessionToken = session.sessionToken,
                    groupId = groupId,
                    body = encryptedBody,
                    messageType = "text",
                    replyToId = replyToId,
                ),
            ),
            "Could not send group message.",
        )
        decryptGroupMessage(dto.toDomain(), groupId)
    }

    suspend fun sendGroupPhotoMessage(
        groupId: String,
        imageUri: Uri,
        caption: String = "",
        replyToId: String? = null,
    ): AppResult<GroupMessage> = safeCall {
        val session = requireSession()
        val processed = mediaProcessor.compressImage(imageUri)
        var encryptedTempFile: File? = null
        try {
            val resolver = e2eeMediaResolver
            val finalMediaUrl: String
            if (resolver != null) {
                val plainBytes = withContext(Dispatchers.IO) { processed.mediaFile.readBytes() }
                val (encFile, blob) = resolver.encryptFileForGroupUpload(processed.mediaFile, groupId)
                encryptedTempFile = encFile
                val profiles = fetchActiveStorageProfiles("all")
                val upload = mediaUploader.uploadMedia(
                    file = encFile,
                    mimeType = "application/octet-stream",
                    storageProfiles = profiles,
                    onProfileQuotaReached = { profileId, reason ->
                        reportStorageProfileFull(session.sessionToken, profileId, reason)
                    },
                )
                upload.storageProfileId?.let { profileId ->
                    reportStorageProfileUsage(session.sessionToken, profileId, upload.uploadedBytes)
                }
                finalMediaUrl = E2eeCryptoEngine.attachE2eeMediaFragment(
                    baseUrl = upload.url,
                    tier = blob.tier,
                    ivB64 = blob.ivB64,
                    kind = "img",
                )
                resolver.cacheDecryptedMedia(finalMediaUrl, plainBytes)
            } else {
                val profiles = fetchActiveStorageProfiles("image")
                val upload = mediaUploader.uploadMedia(
                    file = processed.mediaFile,
                    mimeType = processed.mimeType,
                    storageProfiles = profiles,
                    onProfileQuotaReached = { profileId, reason ->
                        reportStorageProfileFull(session.sessionToken, profileId, reason)
                    },
                )
                upload.storageProfileId?.let { profileId ->
                    reportStorageProfileUsage(session.sessionToken, profileId, upload.uploadedBytes)
                }
                finalMediaUrl = upload.url
            }
            val cleanCaption = caption.trim()
            val encryptedCaption = if (cleanCaption.isNotEmpty()) {
                E2eeCryptoEngine.encryptGroupText(cleanCaption, groupId)
            } else {
                ""
            }
            val dto = unwrapSingleRow(
                api.sendGroupMessage(
                    SendGroupMessageRequest(
                        sessionToken = session.sessionToken,
                        groupId = groupId,
                        body = encryptedCaption,
                        messageType = "image",
                        mediaUrl = finalMediaUrl,
                        replyToId = replyToId,
                    ),
                ),
                "Could not send photo.",
            )
            decryptGroupMessage(dto.toDomain(), groupId)
        } finally {
            runCatching { encryptedTempFile?.delete() }
            processed.cleanup()
        }
    }

    suspend fun sendGroupVoiceNote(
        groupId: String,
        audioFile: File,
        durationMs: Long,
        replyToId: String? = null,
        transcriptBody: String = "",
    ): AppResult<GroupMessage> = safeCall {
        val session = requireSession()
        val encryptedTranscriptBody = transcriptBody.trim().takeIf { it.isNotEmpty() }?.let { plain ->
            E2eeCryptoEngine.encryptGroupText(plain, groupId)
        }.orEmpty()
        var encryptedTempFile: File? = null
        try {
            val resolver = e2eeMediaResolver
            val finalMediaUrl: String
            val profiles = fetchActiveStorageProfiles("all")
            if (resolver != null) {
                val plainBytes = withContext(Dispatchers.IO) { audioFile.readBytes() }
                val (encFile, blob) = resolver.encryptFileForGroupUpload(audioFile, groupId)
                encryptedTempFile = encFile
                val upload = mediaUploader.uploadMedia(
                    file = encFile,
                    mimeType = "application/octet-stream",
                    storageProfiles = profiles,
                    onProfileQuotaReached = { profileId, reason ->
                        reportStorageProfileFull(session.sessionToken, profileId, reason)
                    },
                )
                upload.storageProfileId?.let { profileId ->
                    reportStorageProfileUsage(session.sessionToken, profileId, upload.uploadedBytes)
                }
                finalMediaUrl = E2eeCryptoEngine.attachE2eeMediaFragment(
                    baseUrl = upload.url,
                    tier = blob.tier,
                    ivB64 = blob.ivB64,
                    kind = "audio",
                )
                resolver.cacheDecryptedMedia(finalMediaUrl, plainBytes)
            } else {
                val upload = mediaUploader.uploadMedia(
                    file = audioFile,
                    mimeType = "audio/mp4",
                    storageProfiles = profiles,
                    onProfileQuotaReached = { profileId, reason ->
                        reportStorageProfileFull(session.sessionToken, profileId, reason)
                    },
                )
                upload.storageProfileId?.let { profileId ->
                    reportStorageProfileUsage(session.sessionToken, profileId, upload.uploadedBytes)
                }
                finalMediaUrl = upload.url
            }
            val dto = unwrapSingleRow(
                api.sendGroupMessage(
                    SendGroupMessageRequest(
                        sessionToken = session.sessionToken,
                        groupId = groupId,
                        body = encryptedTranscriptBody,
                        messageType = "audio",
                        mediaUrl = finalMediaUrl,
                        audioDurationMs = durationMs.coerceAtLeast(400L),
                        replyToId = replyToId,
                    ),
                ),
                "Could not send voice note.",
            )
            decryptGroupMessage(dto.toDomain(), groupId)
        } finally {
            runCatching { encryptedTempFile?.delete() }
            runCatching { audioFile.delete() }
        }
    }

    suspend fun unsendGroupMessage(messageId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.unsendGroupMessage(UnsendDmRequest(session.sessionToken, messageId)),
            "Could not unsend message.",
        )
    }

    suspend fun loadGroupMembers(groupId: String): AppResult<List<GroupMember>> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.getGroupMembers(GroupIdRequest(session.sessionToken, groupId)),
            "Could not load members.",
        ).map { dto ->
            GroupMember(
                userId = dto.userId,
                username = dto.username,
                avatarUrl = dto.avatarUrl,
                role = dto.role.orEmpty().ifBlank { "member" },
                joinedAt = dto.joinedAt.orEmpty(),
            )
        }
    }

    suspend fun renameGroupChat(groupId: String, newName: String): AppResult<String> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.renameGroupChat(RenameGroupRequest(session.sessionToken, groupId, newName.trim().take(60))),
            "Could not rename group.",
        )
    }

    suspend fun addGroupMembers(groupId: String, memberIds: List<String>): AppResult<Int> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.addGroupMembers(AddGroupMembersRequest(session.sessionToken, groupId, memberIds.distinct())),
            "Could not add members.",
        )
    }

    suspend fun removeGroupMember(groupId: String, targetUserId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.removeGroupMember(RemoveGroupMemberRequest(session.sessionToken, groupId, targetUserId)),
            "Could not remove member.",
        )
    }

    suspend fun leaveGroupChat(groupId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.leaveGroupChat(GroupIdRequest(session.sessionToken, groupId)),
            "Could not leave group.",
        )
    }

    // --- Voice & Video Calls (WebRTC Signaling) ---

    suspend fun startCallSession(
        scope: CallScope,
        callType: CallType,
        recipientId: String? = null,
        groupId: String? = null,
    ): AppResult<CallSessionInfo> = safeCall {
        val session = requireSession()
        val dto = unwrapSingleRow(
            api.startCallSession(
                StartCallSessionRequest(
                    sessionToken = session.sessionToken,
                    scope = scope.wireValue,
                    callType = callType.wireValue,
                    recipientId = recipientId,
                    groupId = groupId,
                ),
            ),
            "Could not start call.",
        )
        dto.toDomain()
    }

    suspend fun pollIncomingAndActiveCalls(): AppResult<List<CallSessionInfo>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(
            api.getIncomingAndActiveCalls(SessionOnlyRequest(session.sessionToken)),
            "Could not check calls.",
        )
        rows.map { it.toDomain() }
    }

    suspend fun respondToCall(callId: String, accept: Boolean): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.respondToCall(RespondToCallRequest(session.sessionToken, callId, accept)),
            "Could not respond to call.",
        )
    }

    suspend fun endOrLeaveCall(callId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.endOrLeaveCall(CallIdRequest(session.sessionToken, callId)),
            "Could not end call.",
        )
    }

    suspend fun sendCallSignal(
        callId: String,
        targetId: String?,
        signalType: String,
        payload: String,
    ): AppResult<Long> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.sendCallSignal(
                SendCallSignalRequest(
                    sessionToken = session.sessionToken,
                    callId = callId,
                    targetId = targetId,
                    signalType = signalType,
                    payload = payload,
                ),
            ),
            "Could not send call signal.",
        )
    }

    suspend fun pollCallSignals(callId: String, afterId: Long): AppResult<List<CallSignalEvent>> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.pollCallSignals(PollCallSignalsRequest(session.sessionToken, callId, afterId)),
            "Could not poll call signals.",
        ).map { dto ->
            CallSignalEvent(
                id = dto.id,
                senderId = dto.senderId,
                senderUsername = dto.senderUsername.orEmpty().ifBlank { "user" },
                targetId = dto.targetId,
                signalType = dto.signalType,
                payload = dto.payload.orEmpty().ifBlank { "{}" },
                createdAt = dto.createdAt.orEmpty(),
            )
        }
    }

    suspend fun getCallState(callId: String): AppResult<List<CallParticipantInfo>> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.getCallState(CallIdRequest(session.sessionToken, callId)),
            "Could not load call state.",
        ).map { dto ->
            CallParticipantInfo(
                callStatus = dto.callStatus.orEmpty().ifBlank { "active" },
                userId = dto.userId,
                username = dto.username.orEmpty().ifBlank { "user" },
                avatarUrl = dto.avatarUrl,
                state = dto.state.orEmpty().ifBlank { "ringing" },
            )
        }
    }

    suspend fun notifyIncomingCall(targetUserId: String, call: CallSessionInfo) {
        notificationManager?.postIncomingCallNotification(targetUserId, call)
    }

    fun clearIncomingCallNotification(callId: String) {
        notificationManager?.cancelIncomingCallNotification(callId)
    }

    // --- Activity / Notifications ---

    suspend fun loadNotifications(): AppResult<List<ActivityNotification>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(
            api.getMyNotifications(SessionOnlyRequest(session.sessionToken)),
            "Could not load notifications.",
        )
        val actorIds = rows.map { it.actorId }.distinct()
        val actorsById = if (actorIds.isNotEmpty()) {
            val filter = "in.(${actorIds.joinToString(",")})"
            runCatching { unwrapBody(api.getPublicProfilesByIds(filter), "") }
                .getOrDefault(emptyList())
                .associateBy { it.id }
        } else {
            emptyMap()
        }
        rows.filter { dto ->
            val recipientMatches = dto.recipientId.isNullOrBlank() || dto.recipientId == session.userId
            recipientMatches && dto.actorId != session.userId
        }.map { dto ->
            val liveProfile = actorsById[dto.actorId]
            val liveUsername = liveProfile?.username?.ifBlank { null }
                ?: if (dto.actorId == session.userId) session.username else dto.actorUsername
            ActivityNotification(
                id = dto.id,
                recipientId = dto.recipientId ?: session.userId,
                actorId = dto.actorId,
                actorUsername = liveUsername,
                actorAvatarUrl = liveProfile?.avatarUrl ?: dto.actorAvatarUrl,
                type = NotificationType.fromWire(dto.type),
                postId = dto.postId,
                postPreviewUrl = dto.postPreviewUrl,
                message = dto.message.orEmpty(),
                isRead = dto.isRead ?: false,
                createdAt = dto.createdAt.orEmpty(),
            )
        }
    }

    suspend fun markNotificationsRead() {
        val session = sessionStore.currentSession() ?: return
        runCatching { api.markNotificationsRead(SessionOnlyRequest(session.sessionToken)) }
    }

    // --- Search, Profiles, Avatars, Follows, Blocks, Reports ---

    suspend fun searchUsers(query: String): AppResult<List<PublicProfile>> = safeCall {
        val session = requireSession()
        val rows = unwrapBody(
            api.searchProfiles(SearchProfilesRequest(query.trim(), session.sessionToken)),
            "Search failed.",
        )
        rows.map { it.toDomain() }
    }

    suspend fun loadProfile(targetUserId: String): AppResult<ProfileDetails> = safeCall {
        val session = requireSession()
        val isOwn = targetUserId == session.userId
        coroutineScope {
            val profileDeferred = async {
                if (isOwn && session.isDeveloper) {
                    PublicProfileDto(
                        id = session.userId,
                        username = session.username,
                        bio = session.bio,
                        avatarUrl = session.avatarUrl,
                        createdAt = "",
                        isPrivate = true,
                        isSuspended = false,
                    )
                } else {
                    unwrapBody(api.getPublicProfileById("eq.$targetUserId"), "User not found.")
                        .firstOrNull()
                        ?: throw ApiError("User profile not found.")
                }
            }
            val postsDeferred = async {
                val rpcRes = runCatching {
                    api.getVisibleUserPosts(VisibleUserPostsRequest(session.sessionToken, targetUserId))
                }.getOrNull()
                if (rpcRes != null && rpcRes.isSuccessful && rpcRes.body() != null) {
                    rpcRes.body().orEmpty()
                } else {
                    unwrapBody(api.getPostsByUser("eq.$targetUserId"), "Could not load posts.")
                        .filterNot { it.isArchived == true }
                }
            }
            val followersDeferred = async {
                unwrapBody(api.getFollowers("eq.$targetUserId"), "Could not load followers.")
            }
            val followingDeferred = async {
                unwrapBody(api.getFollowing("eq.$targetUserId"), "Could not load following.")
            }
            val blockedDeferred = async {
                runCatching { unwrapBody(api.getMyBlockedUsers(SessionOnlyRequest(session.sessionToken)), "") }
                    .getOrDefault(emptyList())
                    .map { it.id }
                    .toSet()
            }
            val sentRequestIdsDeferred = async {
                if (!isOwn) {
                    runCatching {
                        unwrapBody(api.getMySentFollowRequestIds(SessionOnlyRequest(session.sessionToken)), "")
                    }.getOrDefault(emptyList())
                        .map { it.targetId }
                        .toSet()
                } else {
                    emptySet()
                }
            }
            val savedIdsDeferred = async {
                if (isOwn) {
                    runCatching { unwrapBody(api.getMySavedPostIds(SessionOnlyRequest(session.sessionToken)), "") }
                        .getOrDefault(emptyList())
                        .map { it.postId }
                } else {
                    emptyList()
                }
            }
            val archivedDtosDeferred = async {
                if (isOwn) {
                    runCatching { unwrapBody(api.getMyArchivedPosts(SessionOnlyRequest(session.sessionToken)), "") }
                        .getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }

            val profileDto = profileDeferred.await()
            if (isOwn) {
                sessionStore.updateIsPrivate(profileDto.isPrivate == true)
                if (profileDto.username.isNotBlank() && profileDto.username != session.username) {
                    sessionStore.updateUsername(profileDto.username)
                }
                val fetchedBio = profileDto.bio.orEmpty()
                if (fetchedBio != session.bio) {
                    sessionStore.updateBio(fetchedBio)
                }
                val fetchedAvatar = profileDto.avatarUrl?.takeIf { it.isNotBlank() }
                if (fetchedAvatar != session.avatarUrl) {
                    sessionStore.updateAvatarUrl(fetchedAvatar)
                }
            }
            val hydratedPosts = hydratePosts(postsDeferred.await(), session)
            val hydratedArchived = hydratePosts(archivedDtosDeferred.await(), session)
            val followers = followersDeferred.await()
            val following = followingDeferred.await()
            val blockedSet = blockedDeferred.await()
            val sentRequestIds = sentRequestIdsDeferred.await()
            val savedIds = savedIdsDeferred.await()

            val savedPostsDeferred = async {
                if (savedIds.isEmpty()) {
                    emptyList()
                } else {
                    val filter = "in.(${savedIds.joinToString(",")})"
                    val dtos = runCatching { unwrapBody(api.getPostsByIds(filter), "") }.getOrDefault(emptyList())
                    val hydrated = hydratePosts(dtos, session).associateBy { it.id }
                    savedIds.mapNotNull { hydrated[it] }
                }
            }

            val relationUserIds = (followers.map { it.followerId } + following.map { it.followingId }).distinct()
            val relationProfilesMap = if (relationUserIds.isEmpty()) {
                emptyMap()
            } else {
                val filter = "in.(${relationUserIds.joinToString(",")})"
                runCatching { unwrapBody(api.getPublicProfilesByIds(filter), "") }
                    .getOrDefault(emptyList())
                    .associate { it.id to it.toDomain() }
            }

            ProfileDetails(
                profile = profileDto.toDomain(),
                posts = hydratedPosts,
                savedPosts = savedPostsDeferred.await(),
                archivedPosts = hydratedArchived,
                followerProfiles = followers.mapNotNull { relationProfilesMap[it.followerId] },
                followingProfiles = following.mapNotNull { relationProfilesMap[it.followingId] },
                followerCount = followers.size,
                followingCount = following.size,
                isFollowedByMe = followers.any { it.followerId == session.userId },
                isRequestedByMe = targetUserId in sentRequestIds,
                isBlockedByMe = targetUserId in blockedSet,
            )
        }
    }

    suspend fun updateOwnBio(newBio: String): AppResult<String> = safeCall {
        val session = requireSession()
        val saved = unwrapBody(
            api.updateOwnBio(UpdateBioRequest(session.sessionToken, newBio.trim())),
            "Could not update bio.",
        )
        sessionStore.updateBio(saved)
        saved
    }

    suspend fun updateOwnUsername(newUsername: String): AppResult<String> = safeCall {
        val session = requireSession()
        val saved = unwrapBody(
            api.updateOwnUsername(UpdateUsernameRequest(session.sessionToken, newUsername.trim())),
            "Could not update username.",
        )
        sessionStore.updateUsername(saved)
        saved
    }

    suspend fun updateOwnAvatar(uri: Uri): AppResult<String> = safeCall {
        val session = requireSession()
        val processed = mediaProcessor.compressImage(uri)
        try {
            val profiles = fetchActiveStorageProfiles("image")
            val upload = mediaUploader.uploadMedia(
                file = processed.mediaFile,
                mimeType = processed.mimeType,
                storageProfiles = profiles,
                onProfileQuotaReached = { profileId, reason ->
                    reportStorageProfileFull(session.sessionToken, profileId, reason)
                },
            )
            upload.storageProfileId?.let { profileId ->
                reportStorageProfileUsage(session.sessionToken, profileId, upload.uploadedBytes)
            }
            val savedUrl = unwrapBody(
                api.updateOwnAvatar(UpdateAvatarRequest(session.sessionToken, upload.url)),
                "Could not update profile photo.",
            )
            sessionStore.updateAvatarUrl(savedUrl)
            savedUrl
        } finally {
            processed.cleanup()
        }
    }

    suspend fun toggleFollow(targetUserId: String): AppResult<FollowToggleResult> = safeCall {
        val session = requireSession()
        val dto = unwrapSingleRow(
            api.toggleFollowUser(ToggleFollowRequest(session.sessionToken, targetUserId)),
            "Could not update follow status.",
        )
        FollowToggleResult(
            isFollowing = dto.isFollowing,
            isRequested = dto.isRequested ?: false,
            followerCount = dto.followerCount.toInt(),
        )
    }

    suspend fun setAccountPrivacy(isPrivate: Boolean): AppResult<Boolean> = safeCall {
        val session = requireSession()
        val next = unwrapBody(
            api.setAccountPrivacy(SetPrivacyRequest(session.sessionToken, isPrivate)),
            "Could not update account privacy.",
        )
        sessionStore.updateIsPrivate(next)
        next
    }

    suspend fun loadPendingFollowRequests(): AppResult<List<PublicProfile>> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.getPendingFollowRequests(SessionOnlyRequest(session.sessionToken)),
            "Could not load follow requests.",
        ).map { it.toDomain() }
    }

    suspend fun respondToFollowRequest(requesterId: String, approve: Boolean): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.respondFollowRequest(RespondFollowRequestBody(session.sessionToken, requesterId, approve)),
            "Could not respond to follow request.",
        )
    }

    suspend fun loadCloseFriends(): AppResult<List<PublicProfile>> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.getMyCloseFriends(SessionOnlyRequest(session.sessionToken)),
            "Could not load Close Friends.",
        ).map { it.toDomain() }
    }

    suspend fun toggleCloseFriend(friendId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.toggleCloseFriend(ToggleCloseFriendRequest(session.sessionToken, friendId)),
            "Could not update Close Friends.",
        )
    }

    suspend fun setPostArchived(postId: String, archived: Boolean): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.setPostArchived(SetPostArchivedRequest(session.sessionToken, postId, archived)),
            if (archived) "Could not archive post." else "Could not restore post.",
        )
    }

    suspend fun loadArchivedPosts(): AppResult<List<PostItem>> = safeCall {
        val session = requireSession()
        val dtos = unwrapBody(
            api.getMyArchivedPosts(SessionOnlyRequest(session.sessionToken)),
            "Could not load archived posts.",
        )
        hydratePosts(dtos, session)
    }

    suspend fun blockUser(targetUserId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(api.blockUser(BlockUserRequest(session.sessionToken, targetUserId)), "Could not block user.")
    }

    suspend fun unblockUser(targetUserId: String): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(api.unblockUser(BlockUserRequest(session.sessionToken, targetUserId)), "Could not unblock user.")
    }

    suspend fun loadBlockedUsers(): AppResult<List<PublicProfile>> = safeCall {
        val session = requireSession()
        unwrapBody(api.getMyBlockedUsers(SessionOnlyRequest(session.sessionToken)), "Could not load blocked users.")
            .map { it.toDomain() }
    }

    suspend fun reportContent(
        targetPostId: String?,
        targetUserId: String?,
        reason: String,
    ): AppResult<Boolean> = safeCall {
        val session = requireSession()
        unwrapBody(
            api.reportContent(ReportContentRequest(session.sessionToken, targetPostId, targetUserId, reason)),
            "Could not submit report.",
        )
    }

    // --- Shared Media Compression & Catbox -> GoFile Upload Pipeline ---

    private data class UploadedMediaPayload(
        val mediaUrl: String,
        val thumbnailUrl: String?,
        val durationMs: Long,
        val aspectRatio: Float,
    )

    private suspend fun compressAndUploadMedia(
        uri: Uri,
        mediaType: MediaType,
        videoProfile: VideoExportProfile = VideoExportProfile.STANDARD_720P,
        thumbnailTimestampMs: Long? = null,
        stegoLayer: com.example.domain.StegoLayerInput? = null,
        onProgress: (UploadProgress) -> Unit,
        isTemporaryStory: Boolean = false,
    ): UploadedMediaPayload {
        val session = requireSession()
        var processed: ProcessedMedia? = null
        return try {
            onProgress(
                UploadProgress(
                    stage = if (mediaType == MediaType.VIDEO) {
                        UploadStage.EXTRACTING_THUMBNAIL
                    } else {
                        UploadStage.COMPRESSING
                    },
                    percent = 3,
                    statusMessage = if (mediaType == MediaType.VIDEO) {
                        "Analyzing video & extracting thumbnail…"
                    } else if (stegoLayer?.isReady == true) {
                        "Encrypting hidden pixel layer…"
                    } else {
                        "Preparing photo…"
                    },
                ),
            )
            processed = if (mediaType == MediaType.VIDEO) {
                mediaProcessor.processVideo(
                    uri = uri,
                    profile = videoProfile,
                    thumbnailTimestampMs = thumbnailTimestampMs,
                ) { vp ->
                    val mappedStage = when (vp.stage) {
                        VideoProcessingStage.ANALYZING,
                        VideoProcessingStage.EXTRACTING_THUMBNAIL -> UploadStage.EXTRACTING_THUMBNAIL
                        VideoProcessingStage.COMPRESSING_VIDEO -> UploadStage.COMPRESSING
                        VideoProcessingStage.OPTIMIZING_WEB_MP4,
                        VideoProcessingStage.COMPLETED -> UploadStage.OPTIMIZING_WEB_FORMAT
                    }
                    onProgress(
                        UploadProgress(
                            stage = mappedStage,
                            percent = vp.percent,
                            statusMessage = vp.detail,
                            detailSubtitle = "${videoProfile.label} • H.264/AAC Web MP4",
                        ),
                    )
                }
            } else {
                mediaProcessor.compressImage(uri, stegoLayer = stegoLayer).also { res ->
                    onProgress(
                        UploadProgress(
                            stage = UploadStage.COMPRESSING,
                            percent = 100,
                            statusMessage = if (res.preserveLosslessBytes) {
                                "Lossless LSB pixel layer ready"
                            } else {
                                "Photo ready"
                            },
                        ),
                    )
                }
            }

            val videoSummary = processed.videoReport?.formatCompactSummary()
            val mediaScope = when {
                isTemporaryStory -> "story"
                mediaType == MediaType.VIDEO -> "video"
                else -> "image"
            }
            val storageProfiles = fetchActiveStorageProfiles(mediaScope)

            var uploadedThumbUrl: String? = null
            processed.thumbnailFile?.let { thumbFile ->
                onProgress(
                    UploadProgress(
                        stage = UploadStage.UPLOADING_PRIMARY,
                        percent = 4,
                        statusMessage = "Uploading cover thumbnail…",
                        detailSubtitle = videoSummary,
                    ),
                )
                runCatching {
                    val thumbUpload = mediaUploader.uploadMedia(
                        file = thumbFile,
                        mimeType = "image/jpeg",
                        storageProfiles = storageProfiles,
                        isTemporaryStory = isTemporaryStory,
                        onProfileQuotaReached = { profileId, reason ->
                            reportStorageProfileFull(session.sessionToken, profileId, reason)
                        },
                    )
                    thumbUpload.storageProfileId?.let { profileId ->
                        reportStorageProfileUsage(session.sessionToken, profileId, thumbUpload.uploadedBytes)
                    }
                    thumbUpload.url
                }.onSuccess { uploadedThumbUrl = it }
            }

            val uploadBaseLabel = when {
                isTemporaryStory && mediaType == MediaType.VIDEO -> "Uploading optimized video story"
                isTemporaryStory -> "Uploading story"
                mediaType == MediaType.VIDEO -> "Uploading optimized video"
                else -> "Uploading media"
            }
            var firstAttempt = true
            val mediaUpload = mediaUploader.uploadMedia(
                file = processed.mediaFile,
                mimeType = processed.mimeType,
                storageProfiles = storageProfiles,
                isTemporaryStory = isTemporaryStory,
                preserveLosslessBytes = processed.preserveLosslessBytes,
                onProviderSwitch = {
                    val stage = if (firstAttempt) {
                        firstAttempt = false
                        UploadStage.UPLOADING_PRIMARY
                    } else {
                        UploadStage.UPLOADING_FALLBACK
                    }
                    onProgress(
                        UploadProgress(
                            stage = stage,
                            percent = 0,
                            statusMessage = "$uploadBaseLabel…",
                            detailSubtitle = videoSummary,
                        ),
                    )
                },
                onProgress = { pct ->
                    onProgress(
                        UploadProgress(
                            stage = UploadStage.UPLOADING_PRIMARY,
                            percent = pct,
                            statusMessage = "$uploadBaseLabel ($pct%)…",
                            detailSubtitle = videoSummary,
                        ),
                    )
                },
                onProfileQuotaReached = { profileId, reason ->
                    reportStorageProfileFull(session.sessionToken, profileId, reason)
                },
            )

            mediaUpload.storageProfileId?.let { profileId ->
                reportStorageProfileUsage(session.sessionToken, profileId, mediaUpload.uploadedBytes)
            }

            if (mediaType == MediaType.VIDEO) {
                MonogramVideoCache.seedLocalVideo(
                    context = mediaProcessor.appContext,
                    rawUrl = mediaUpload.url,
                    sourceFile = processed.mediaFile,
                )
            }

            UploadedMediaPayload(
                mediaUrl = mediaUpload.url,
                thumbnailUrl = uploadedThumbUrl,
                durationMs = processed.durationMs,
                aspectRatio = processed.aspectRatio,
            )
        } finally {
            processed?.cleanup()
        }
    }

    private suspend fun fetchActiveStorageProfiles(mediaScope: String): List<StorageProfile> {
        return runCatching {
            val res = api.getActiveStorageProfiles(GetStorageProfilesRequest(mediaScope))
            if (!res.isSuccessful) return emptyList()
            res.body().orEmpty().map { dto ->
                StorageProfile(
                    id = dto.id,
                    label = dto.label,
                    provider = dto.provider,
                    endpointUrl = dto.endpointUrl.orEmpty(),
                    uploadPreset = dto.uploadPreset.orEmpty(),
                    publicKey = dto.publicKey.orEmpty(),
                    mediaScope = dto.mediaScope.orEmpty().ifBlank { "all" },
                    priority = dto.priority ?: 100,
                )
            }
        }.getOrElse { emptyList() }
    }

    private suspend fun reportStorageProfileUsage(sessionToken: String, profileId: String, bytes: Long) {
        runCatching {
            api.reportStorageProfileUsage(ReportStorageUsageRequest(sessionToken, profileId, bytes))
        }
    }

    private suspend fun reportStorageProfileFull(sessionToken: String, profileId: String, reason: String) {
        runCatching {
            api.markStorageProfileFull(MarkStorageFullRequest(sessionToken, profileId, reason))
        }
    }

    private suspend fun hydratePosts(rawPosts: List<PostDto>, session: UserSession): List<PostItem> {
        if (rawPosts.isEmpty()) return emptyList()
        val idsFilter = "in.(${rawPosts.joinToString(",") { it.id }})"
        val authorIds = rawPosts.map { it.userId }.distinct()
        val authorsFilter = "in.(${authorIds.joinToString(",")})"

        return coroutineScope {
            val likesDeferred = async {
                runCatching { unwrapBody(api.getLikesForPosts(idsFilter), "") }.getOrDefault(emptyList())
            }
            val commentsDeferred = async {
                runCatching { unwrapBody(api.getCommentCountsForPosts(idsFilter), "") }.getOrDefault(emptyList())
            }
            val savedDeferred = async {
                runCatching { unwrapBody(api.getMySavedPostIds(SessionOnlyRequest(session.sessionToken)), "") }
                    .getOrDefault(emptyList())
                    .map { it.postId }
                    .toSet()
            }
            val authorsDeferred = async {
                runCatching { unwrapBody(api.getPublicProfilesByIds(authorsFilter), "") }
                    .getOrDefault(emptyList())
                    .associateBy { it.id }
            }

            val localAutoDmRules = sessionStore.getAutoDmRulesMap()
            val localTimeCapsules = sessionStore.getTimeCapsulesMap()
            val likesByPost = likesDeferred.await().groupBy { it.postId }
            val commentsByPost = commentsDeferred.await().groupBy { it.postId }
            val savedIds = savedDeferred.await()
            val authorsById = authorsDeferred.await()

            rawPosts
                .filter { dto -> session.isDeveloper || dto.userId == session.userId || dto.isPrivate != true }
                .map { dto ->
                    val postLikes = likesByPost[dto.id].orEmpty()
                    val liveAuthor = authorsById[dto.userId]
                    val liveUsername = liveAuthor?.username?.ifBlank { null }
                        ?: if (dto.userId == session.userId) session.username else dto.username
                    val mappedItems = dto.mediaItems.orEmpty()
                        .filter { it.mediaUrl.isNotBlank() }
                        .map { slide ->
                            PostMediaItem(
                                mediaType = MediaType.fromWire(slide.mediaType),
                                mediaUrl = slide.mediaUrl,
                                thumbnailUrl = slide.thumbnailUrl,
                                durationMs = slide.durationMs ?: 0L,
                                aspectRatio = (slide.aspectRatio ?: 1f).coerceIn(0.4f, 2.5f),
                            )
                        }
                    val resolvedAutoDmRule = localAutoDmRules[dto.id]
                        ?: sessionStore.parseSingleAutoDmRule(dto.autoDmRuleJson, dto.id)
                    val resolvedTimeCapsule = localTimeCapsules[dto.id]
                        ?: sessionStore.parseSingleTimeCapsule(dto.timeCapsuleJson, dto.id)
                    PostItem(
                        id = dto.id,
                        userId = dto.userId,
                        authorUsername = liveUsername,
                        authorAvatarUrl = liveAuthor?.avatarUrl,
                        mediaType = MediaType.fromWire(dto.mediaType),
                        mediaUrl = dto.mediaUrl,
                        thumbnailUrl = dto.thumbnailUrl,
                        durationMs = dto.durationMs ?: 0L,
                        aspectRatio = (dto.aspectRatio ?: 1f).coerceIn(0.6f, 1.9f),
                        caption = dto.caption.orEmpty(),
                        location = dto.location.orEmpty(),
                        createdAt = dto.createdAt.orEmpty(),
                        likeCount = postLikes.size,
                        commentCount = commentsByPost[dto.id]?.size ?: 0,
                        isLikedByMe = postLikes.any { it.userId == session.userId },
                        isSavedByMe = dto.id in savedIds,
                        isArchived = dto.isArchived ?: false,
                        isPrivate = dto.isPrivate ?: false,
                        authorIsPrivateAccount = liveAuthor?.isPrivate == true,
                        mediaItems = mappedItems,
                        autoDmRule = resolvedAutoDmRule,
                        timeCapsule = resolvedTimeCapsule,
                    )
                }
        }
    }

    private suspend fun requireSession(): UserSession {
        return sessionStore.currentSession()
            ?: throw SessionExpiredError("Your session has ended. Please log in again.")
    }

    private fun PublicProfileDto.toDomain() = PublicProfile(
        id = id,
        username = username,
        bio = bio.orEmpty(),
        avatarUrl = avatarUrl,
        createdAt = createdAt.orEmpty(),
        isPrivate = isPrivate ?: false,
        isSuspended = isSuspended ?: false,
    )

    private fun DmMessageDto.toDomain() = DmMessage(
        id = id,
        senderId = senderId,
        senderUsername = effectiveSenderUsername,
        recipientId = recipientId,
        body = body.orEmpty(),
        sharedPostId = sharedPostId,
        messageType = DmMessageType.fromWire(messageType, hasSharedPost = sharedPostId != null),
        mediaUrl = mediaUrl?.takeIf { it.isNotBlank() },
        audioDurationMs = audioDurationMs ?: 0L,
        replyToId = replyToId?.takeIf { it.isNotBlank() },
        replyPreview = replyPreview?.takeIf { it.isNotBlank() },
        replySenderUsername = replySenderUsername?.takeIf { it.isNotBlank() },
        reaction = reaction?.takeIf { it.isNotBlank() },
        isRead = isRead ?: false,
        createdAt = createdAt.orEmpty(),
    )

    private fun GroupConversationDto.toDomain() = GroupConversation(
        groupId = groupId,
        name = name.ifBlank { "Group" },
        avatarUrl = avatarUrl,
        memberCount = (memberCount ?: 1L).toInt(),
        lastMessage = lastMessage.orEmpty(),
        lastMessageAt = lastMessageAt.orEmpty(),
        unreadCount = (unreadCount ?: 0L).toInt(),
        isAdmin = isAdmin == true,
    )

    private fun GroupMessageDto.toDomain() = GroupMessage(
        id = id,
        groupId = groupId,
        senderId = senderId,
        senderUsername = senderUsername.orEmpty().ifBlank { "user" },
        senderAvatarUrl = senderAvatarUrl,
        body = body.orEmpty(),
        messageType = GroupMessageType.fromWire(messageType),
        mediaUrl = mediaUrl?.takeIf { it.isNotBlank() },
        audioDurationMs = audioDurationMs ?: 0L,
        replyToId = replyToId?.takeIf { it.isNotBlank() },
        replyPreview = replyPreview?.takeIf { it.isNotBlank() },
        replySenderUsername = replySenderUsername?.takeIf { it.isNotBlank() },
        createdAt = createdAt.orEmpty(),
    )

    private fun CallSessionDto.toDomain() = CallSessionInfo(
        callId = callId,
        scope = CallScope.fromWire(scope),
        callType = CallType.fromWire(callType),
        callerId = callerId,
        callerUsername = callerUsername.orEmpty().ifBlank { "user" },
        callerAvatarUrl = callerAvatarUrl,
        groupId = groupId,
        groupName = groupName,
        status = status.orEmpty().ifBlank { "ringing" },
        myState = myState.orEmpty().ifBlank { "ringing" },
        participantCount = (participantCount ?: 1L).toInt(),
        createdAt = createdAt.orEmpty(),
    )

    private fun <T> unwrapSingleRow(response: Response<List<T>>, defaultError: String): T {
        val list = unwrapBody(response, defaultError)
        return list.firstOrNull() ?: throw ApiError(defaultError)
    }

    private fun <T> unwrapBody(response: Response<T>, defaultError: String): T {
        if (response.isSuccessful) {
            return response.body() ?: throw ApiError(defaultError)
        }
        val rawError = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
        val parsed = parseSupabaseError(rawError, defaultError)
        if (parsed.contains("UNAUTHORIZED", ignoreCase = true) ||
            parsed.contains("Session expired", ignoreCase = true)
        ) {
            throw SessionExpiredError("Session expired. Please log in again.")
        }
        throw ApiError(parsed)
    }

    private fun parseSupabaseError(rawError: String, fallback: String): String {
        val message = runCatching {
            val obj = JSONObject(rawError)
            obj.optString("message").ifBlank { obj.optString("hint") }
        }.getOrNull().orEmpty().ifBlank { rawError }

        return when {
            message.contains("ACCOUNT_SUSPENDED", ignoreCase = true) ->
                "This account has been suspended."
            message.contains("DEVICE_NOT_AUTHORIZED", ignoreCase = true) ->
                "Developer access is locked to the enrolled biometric device."
            message.contains("DEV_ALREADY_CLAIMED", ignoreCase = true) ->
                "Developer account is already activated. Switch to Sign In."
            message.contains("FORBIDDEN", ignoreCase = true) ->
                "Access denied."
            message.contains("USERNAME_TAKEN", ignoreCase = true) ||
                message.contains("duplicate key", ignoreCase = true) ->
                "This username is permanently taken."
            message.contains("INVALID_CREDENTIALS", ignoreCase = true) ->
                "Incorrect username or password."
            message.contains("INVALID_USERNAME", ignoreCase = true) ->
                "Use 3–24 letters, numbers, underscores, or periods only."
            message.contains("INVALID_PIN", ignoreCase = true) ->
                "Enter a valid password or PIN."
            message.contains("Could not find the function", ignoreCase = true) ||
                message.contains("is ambiguous", ignoreCase = true) ||
                (message.contains("relation", ignoreCase = true) && message.contains("does not exist", ignoreCase = true)) ->
                "Re-run the updated supabase_schema.sql in your Supabase SQL Editor to enable this feature."
            message.isNotBlank() -> message.substringAfter(": ").ifBlank { message }.take(180)
            else -> fallback
        }
    }

    private suspend fun <T> safeCall(block: suspend () -> T): AppResult<T> {
        if (!SupabaseConfig.isConfigured) {
            return AppResult.Error(
                "Supabase credentials are not configured yet. Add SUPABASE_URL and SUPABASE_ANON_KEY in Secrets.",
            )
        }
        return try {
            AppResult.Success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: SessionExpiredError) {
            val activeId = sessionStore.currentSession()?.userId
            if (!activeId.isNullOrBlank()) {
                sessionStore.removeSavedAccount(activeId, switchToNextIfActive = true)
            } else {
                sessionStore.clearSession()
            }
            AppResult.Error(se.message ?: "Session expired.")
        } catch (ae: ApiError) {
            AppResult.Error(ae.message ?: "Something went wrong.")
        } catch (e: UnknownHostException) {
            AppResult.Error("No internet connection. Check your network and try again.", isOffline = true)
        } catch (e: SocketTimeoutException) {
            AppResult.Error("Request timed out. Check your connection and retry.", isOffline = true)
        } catch (e: IOException) {
            AppResult.Error(e.message ?: "Network error. Please retry.", isOffline = true)
        } catch (e: IllegalArgumentException) {
            AppResult.Error(e.message ?: "Invalid input.")
        } catch (e: Exception) {
            Log.e(TAG, "Repository error", e)
            AppResult.Error(e.message ?: "Unexpected error occurred.")
        }
    }

    private class ApiError(message: String) : Exception(message)
    private class SessionExpiredError(message: String) : Exception(message)

    private companion object {
        const val TAG = "MonogramRepository"
    }
}
