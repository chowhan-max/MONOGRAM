package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import android.net.Uri
import com.example.domain.AlgorithmPreferences
import com.example.domain.AlgorithmPreset
import com.example.domain.AlgorithmTelemetry
import com.example.domain.AmbientAtmosphereMode
import com.example.domain.AutoDmRule
import com.example.domain.AutoDmTriggerMode
import com.example.domain.BackdropConfig
import com.example.domain.CommentItem
import com.example.domain.DmMessage
import com.example.domain.DmMessageType
import com.example.domain.E2eeCryptoEngine
import com.example.domain.E2eeKeyPair
import com.example.domain.FounderInviteCode
import com.example.domain.FounderInviteStatus
import com.example.domain.FounderPassState
import com.example.domain.MediaTypePreference
import com.example.domain.PasskeyConfig
import com.example.domain.PasskeyType
import com.example.domain.RemixStyleRecipe
import com.example.domain.ShakeSensitivity
import com.example.domain.ThemeMode
import com.example.domain.TimeCapsuleConfig
import com.example.domain.TimeCapsulePreset
import com.example.domain.UserSession
import androidx.datastore.preferences.core.MutablePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.monogramDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "monogram_session_store",
)

class SessionStore(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore = appContext.monogramDataStore

    private object Keys {
        val USER_ID = stringPreferencesKey("user_id")
        val USERNAME = stringPreferencesKey("username")
        val BIO = stringPreferencesKey("bio")
        val AVATAR_URL = stringPreferencesKey("avatar_url")
        val SESSION_TOKEN = stringPreferencesKey("session_token")
        val IS_PRIVATE = booleanPreferencesKey("is_private")
        val IS_DEVELOPER = booleanPreferencesKey("is_developer")
        val SAVED_ACCOUNTS_JSON = stringPreferencesKey("saved_accounts_json")
        val DEV_DEVICE_ID = stringPreferencesKey("dev_device_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AMBIENT_LIGHT_MODE = stringPreferencesKey("ambient_light_mode")
        val SHAKE_SERENDIPITY_ENABLED = booleanPreferencesKey("shake_serendipity_enabled")
        val SHAKE_SENSITIVITY = stringPreferencesKey("shake_sensitivity")
        val BACKDROP_PHOTO_URI = stringPreferencesKey("backdrop_photo_uri")
        val BACKDROP_BLUR_DP = floatPreferencesKey("backdrop_blur_dp")
        val PUSH_NOTIFICATIONS_ENABLED = booleanPreferencesKey("push_notifications_enabled")
        val FCM_TOKEN = stringPreferencesKey("fcm_token")

        fun seenNotificationsKey(userId: String) = stringPreferencesKey("seen_notif_ids_$userId")

        // Local Passkey & App Lock (PBKDF2 hashed, never plaintext)
        val PASSKEY_TYPE = stringPreferencesKey("passkey_type")
        val PASSKEY_DIGEST = stringPreferencesKey("passkey_digest")
        val PASSKEY_LOCK_ON_OPEN = booleanPreferencesKey("passkey_lock_on_open")
        val PASSKEY_BOUND_USER_ID = stringPreferencesKey("passkey_bound_user_id")
        val DECOY_PASSKEY_TYPE = stringPreferencesKey("decoy_passkey_type")
        val DECOY_PASSKEY_DIGEST = stringPreferencesKey("decoy_passkey_digest")
        val DECOY_TARGET_USER_ID = stringPreferencesKey("decoy_target_user_id")

        // Founder Invite Passes & Scarcity (per-user)
        fun founderStateKey(userId: String) = stringPreferencesKey("founder_state_$userId")

        // Remix Style Recipes (JSON map of postId -> recipe)
        val REMIX_RECIPES_JSON = stringPreferencesKey("remix_recipes_json")

        // Auto DM on Comment rules, duplicate guards & local-synced overlays
        val AUTO_DM_RULES_JSON = stringPreferencesKey("auto_dm_rules_json")
        val AUTO_DM_DELIVERED_JSON = stringPreferencesKey("auto_dm_delivered_json")
        val AUTO_DM_OVERLAY_DMS_JSON = stringPreferencesKey("auto_dm_overlay_dms_json")
        val AUTO_DM_OVERLAY_REPLIES_JSON = stringPreferencesKey("auto_dm_overlay_replies_json")

        // Chrono-Vault Time Capsules (JSON list of postId -> TimeCapsuleConfig)
        val TIME_CAPSULES_JSON = stringPreferencesKey("time_capsules_json")

        // Locked DM Vault Partner IDs (per-user)
        fun lockedDmPartnersKey(userId: String) = stringPreferencesKey("locked_dm_partners_$userId")

        // Hardware Ghost Mode (per-chat FLAG_SECURE keys: dm:<id> / group:<id>)
        fun ghostChatsKey(userId: String) = stringPreferencesKey("ghost_mode_chats_$userId")

        // E2EE ECDH P-256 Identity Key Pair (per-user) & Verified Peer Public Keys
        fun e2eeIdentityKey(userId: String) = stringPreferencesKey("e2ee_identity_$userId")
        val E2EE_PEER_PUBKEYS_JSON = stringPreferencesKey("e2ee_peer_pubkeys_json")

        // Algorithm Decider & Content Preferences
        val ALGO_RECENCY_WEIGHT = floatPreferencesKey("algo_recency_weight")
        val ALGO_CLOSE_FRIENDS_WEIGHT = floatPreferencesKey("algo_close_friends_weight")
        val ALGO_POPULARITY_WEIGHT = floatPreferencesKey("algo_popularity_weight")
        val ALGO_LOCAL_BUZZ_WEIGHT = floatPreferencesKey("algo_local_buzz_weight")
        val ALGO_FRESH_CREATORS_WEIGHT = floatPreferencesKey("algo_fresh_creators_weight")
        val ALGO_DIAL_POSITION = floatPreferencesKey("algo_dial_position")
        val ALGO_MEDIA_PREF = stringPreferencesKey("algo_media_pref")
        val ALGO_MEDIA_RATIO = floatPreferencesKey("algo_media_ratio")
        val ALGO_ADAPTIVE_ENABLED = booleanPreferencesKey("algo_adaptive_enabled")
        val ALGO_PRESET = stringPreferencesKey("algo_preset")

        // Algorithm Learned Telemetry
        val ALGO_PHOTO_DWELL_SEC = longPreferencesKey("algo_photo_dwell_sec")
        val ALGO_VIDEO_DWELL_SEC = longPreferencesKey("algo_video_dwell_sec")
        val ALGO_PHOTO_VIEWS = intPreferencesKey("algo_photo_views")
        val ALGO_VIDEO_VIEWS = intPreferencesKey("algo_video_views")
        val ALGO_LIKES = intPreferencesKey("algo_likes")
        val ALGO_SKIPS = intPreferencesKey("algo_skips")
        val ALGO_ENGAGED_AUTHORS = stringPreferencesKey("algo_engaged_authors")
    }

    data class RemoveAccountResult(
        val removedToken: String?,
        val wasActive: Boolean,
        val switchedTo: UserSession?,
    )

    val sessionFlow: Flow<UserSession?> = dataStore.data.map { prefs ->
        readActiveSession(prefs)
    }

    val savedAccountsFlow: Flow<List<UserSession>> = dataStore.data.map { prefs ->
        readSavedAccounts(prefs)
    }

    private fun readActiveSession(prefs: Preferences): UserSession? {
        val userId = prefs[Keys.USER_ID]
        val username = prefs[Keys.USERNAME]
        val token = prefs[Keys.SESSION_TOKEN]
        return if (!userId.isNullOrBlank() && !username.isNullOrBlank() && !token.isNullOrBlank()) {
            UserSession(
                userId = userId,
                username = username,
                bio = prefs[Keys.BIO].orEmpty(),
                avatarUrl = prefs[Keys.AVATAR_URL]?.takeIf { it.isNotBlank() },
                sessionToken = token,
                isPrivate = prefs[Keys.IS_PRIVATE] ?: false,
                isDeveloper = prefs[Keys.IS_DEVELOPER] ?: false,
            )
        } else {
            null
        }
    }

    private fun readSavedAccounts(prefs: Preferences): List<UserSession> {
        val raw = prefs[Keys.SAVED_ACCOUNTS_JSON].orEmpty()
        val parsed = if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val uid = obj.optString("userId")
                        val uname = obj.optString("username")
                        val token = obj.optString("sessionToken")
                        if (uid.isNotBlank() && uname.isNotBlank() && token.isNotBlank()) {
                            add(
                                UserSession(
                                    userId = uid,
                                    username = uname,
                                    bio = obj.optString("bio"),
                                    avatarUrl = obj.optString("avatarUrl").takeIf { it.isNotBlank() },
                                    sessionToken = token,
                                    isPrivate = obj.optBoolean("isPrivate", false),
                                    isDeveloper = obj.optBoolean("isDeveloper", false),
                                ),
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
        val active = readActiveSession(prefs)
        return when {
            parsed.isEmpty() && active != null -> listOf(active)
            active != null && parsed.none { it.userId == active.userId } -> listOf(active) + parsed
            else -> parsed
        }
    }

    private fun writeSavedAccounts(prefs: MutablePreferences, accounts: List<UserSession>) {
        if (accounts.isEmpty()) {
            prefs.remove(Keys.SAVED_ACCOUNTS_JSON)
            return
        }
        val arr = JSONArray()
        accounts.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("userId", acc.userId)
                    put("username", acc.username)
                    put("bio", acc.bio)
                    put("avatarUrl", acc.avatarUrl.orEmpty())
                    put("sessionToken", acc.sessionToken)
                    put("isPrivate", acc.isPrivate)
                    put("isDeveloper", acc.isDeveloper)
                },
            )
        }
        prefs[Keys.SAVED_ACCOUNTS_JSON] = arr.toString()
    }

    private fun writeActiveSession(prefs: MutablePreferences, session: UserSession?) {
        if (session == null) {
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.BIO)
            prefs.remove(Keys.AVATAR_URL)
            prefs.remove(Keys.SESSION_TOKEN)
            prefs.remove(Keys.IS_PRIVATE)
            prefs.remove(Keys.IS_DEVELOPER)
        } else {
            prefs[Keys.USER_ID] = session.userId
            prefs[Keys.USERNAME] = session.username
            prefs[Keys.BIO] = session.bio
            if (!session.avatarUrl.isNullOrBlank()) {
                prefs[Keys.AVATAR_URL] = session.avatarUrl
            } else {
                prefs.remove(Keys.AVATAR_URL)
            }
            prefs[Keys.SESSION_TOKEN] = session.sessionToken
            prefs[Keys.IS_PRIVATE] = session.isPrivate
            prefs[Keys.IS_DEVELOPER] = session.isDeveloper
        }
    }

    private fun updateActiveAccountInSavedList(
        prefs: MutablePreferences,
        transform: (UserSession) -> UserSession,
    ) {
        val activeId = prefs[Keys.USER_ID] ?: return
        val existing = readSavedAccounts(prefs)
        if (existing.isEmpty()) return
        val updated = existing.map { acc ->
            if (acc.userId == activeId) transform(acc) else acc
        }
        writeSavedAccounts(prefs, updated)
    }

    val themeModeFlow: Flow<ThemeMode> = dataStore.data.map { prefs ->
        when (prefs[Keys.THEME_MODE]) {
            ThemeMode.LIGHT.name -> ThemeMode.LIGHT
            else -> ThemeMode.DARK
        }
    }

    val ambientLightModeFlow: Flow<AmbientAtmosphereMode> = dataStore.data.map { prefs ->
        AmbientAtmosphereMode.fromWire(prefs[Keys.AMBIENT_LIGHT_MODE])
    }

    val shakeSerendipityEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.SHAKE_SERENDIPITY_ENABLED] ?: true
    }

    val shakeSensitivityFlow: Flow<ShakeSensitivity> = dataStore.data.map { prefs ->
        ShakeSensitivity.fromWire(prefs[Keys.SHAKE_SENSITIVITY])
    }

    val backdropConfigFlow: Flow<BackdropConfig> = dataStore.data.map { prefs ->
        val rawUri = prefs[Keys.BACKDROP_PHOTO_URI]?.takeIf { it.isNotBlank() }
        val blur = (prefs[Keys.BACKDROP_BLUR_DP] ?: 14f).coerceIn(0f, 32f)
        BackdropConfig(
            customPhotoUri = rawUri,
            blurRadiusDp = blur,
        )
    }

    val passkeyConfigFlow: Flow<PasskeyConfig> = dataStore.data.map { prefs ->
        PasskeyConfig(
            type = PasskeyType.fromWire(prefs[Keys.PASSKEY_TYPE]),
            digestHash = prefs[Keys.PASSKEY_DIGEST].orEmpty(),
            lockOnOpen = prefs[Keys.PASSKEY_LOCK_ON_OPEN] ?: true,
            boundUserId = prefs[Keys.PASSKEY_BOUND_USER_ID].orEmpty(),
            decoyType = PasskeyType.fromWire(prefs[Keys.DECOY_PASSKEY_TYPE]),
            decoyDigestHash = prefs[Keys.DECOY_PASSKEY_DIGEST].orEmpty(),
            decoyTargetUserId = prefs[Keys.DECOY_TARGET_USER_ID].orEmpty(),
        )
    }

    suspend fun currentPasskeyConfig(): PasskeyConfig = passkeyConfigFlow.first()

    suspend fun savePasskeyConfig(config: PasskeyConfig) {
        dataStore.edit { prefs ->
            prefs[Keys.PASSKEY_TYPE] = config.type.name
            prefs[Keys.PASSKEY_DIGEST] = config.digestHash
            prefs[Keys.PASSKEY_LOCK_ON_OPEN] = config.lockOnOpen
            prefs[Keys.PASSKEY_BOUND_USER_ID] = config.boundUserId
            if (config.hasDecoy) {
                prefs[Keys.DECOY_PASSKEY_TYPE] = config.decoyType.name
                prefs[Keys.DECOY_PASSKEY_DIGEST] = config.decoyDigestHash
                prefs[Keys.DECOY_TARGET_USER_ID] = config.decoyTargetUserId
            }
        }
    }

    suspend fun saveDecoyPasskey(
        decoyType: PasskeyType,
        decoyDigestHash: String,
        decoyTargetUserId: String,
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.DECOY_PASSKEY_TYPE] = decoyType.name
            prefs[Keys.DECOY_PASSKEY_DIGEST] = decoyDigestHash
            prefs[Keys.DECOY_TARGET_USER_ID] = decoyTargetUserId
        }
    }

    suspend fun clearDecoyPasskey() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.DECOY_PASSKEY_TYPE)
            prefs.remove(Keys.DECOY_PASSKEY_DIGEST)
            prefs.remove(Keys.DECOY_TARGET_USER_ID)
        }
    }

    suspend fun clearPasskeyConfig() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.PASSKEY_TYPE)
            prefs.remove(Keys.PASSKEY_DIGEST)
            prefs.remove(Keys.PASSKEY_LOCK_ON_OPEN)
            prefs.remove(Keys.PASSKEY_BOUND_USER_ID)
            prefs.remove(Keys.DECOY_PASSKEY_TYPE)
            prefs.remove(Keys.DECOY_PASSKEY_DIGEST)
            prefs.remove(Keys.DECOY_TARGET_USER_ID)
        }
    }

    suspend fun currentSession(): UserSession? = sessionFlow.first()

    suspend fun saveSession(session: UserSession) {
        dataStore.edit { prefs ->
            val existing = readSavedAccounts(prefs).toMutableList()
            val index = existing.indexOfFirst { it.userId == session.userId }
            if (index >= 0) {
                existing[index] = session
            } else {
                existing.add(session)
            }
            writeSavedAccounts(prefs, existing)
            writeActiveSession(prefs, session)
        }
    }

    suspend fun switchActiveAccount(userId: String): UserSession? {
        var target: UserSession? = null
        dataStore.edit { prefs ->
            val accounts = readSavedAccounts(prefs)
            val match = accounts.firstOrNull { it.userId == userId }
            if (match != null) {
                writeSavedAccounts(prefs, accounts)
                writeActiveSession(prefs, match)
                target = match
            }
        }
        return target
    }

    suspend fun removeSavedAccount(
        userId: String,
        switchToNextIfActive: Boolean = true,
    ): RemoveAccountResult {
        var result = RemoveAccountResult(removedToken = null, wasActive = false, switchedTo = null)
        dataStore.edit { prefs ->
            val accounts = readSavedAccounts(prefs)
            val removed = accounts.firstOrNull { it.userId == userId }
            val remaining = accounts.filterNot { it.userId == userId }
            writeSavedAccounts(prefs, remaining)
            val activeId = prefs[Keys.USER_ID]
            val wasActive = activeId == userId
            val removedToken = removed?.sessionToken ?: if (wasActive) prefs[Keys.SESSION_TOKEN] else null
            val switchedTo = if (wasActive) {
                val next = if (switchToNextIfActive) remaining.firstOrNull() else null
                writeActiveSession(prefs, next)
                next
            } else {
                null
            }
            result = RemoveAccountResult(
                removedToken = removedToken,
                wasActive = wasActive,
                switchedTo = switchedTo,
            )
        }
        return result
    }

    suspend fun getOrCreateDevDeviceId(): String {
        val existing = dataStore.data.first()[Keys.DEV_DEVICE_ID]
        if (!existing.isNullOrBlank() && existing.length >= 16) return existing
        val generated = java.util.UUID.randomUUID().toString() + "-" + java.util.UUID.randomUUID().toString().take(8)
        dataStore.edit { prefs ->
            prefs[Keys.DEV_DEVICE_ID] = generated
        }
        return generated
    }

    suspend fun saveFcmToken(token: String) {
        val clean = token.trim()
        if (clean.isBlank()) return
        dataStore.edit { prefs ->
            prefs[Keys.FCM_TOKEN] = clean
        }
    }

    suspend fun getFcmToken(): String =
        dataStore.data.first()[Keys.FCM_TOKEN].orEmpty()

    suspend fun updateBio(bio: String) {
        dataStore.edit { prefs ->
            prefs[Keys.BIO] = bio
            updateActiveAccountInSavedList(prefs) { it.copy(bio = bio) }
        }
    }

    suspend fun updateUsername(username: String) {
        dataStore.edit { prefs ->
            prefs[Keys.USERNAME] = username
            updateActiveAccountInSavedList(prefs) { it.copy(username = username) }
        }
    }

    suspend fun updateIsPrivate(isPrivate: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.IS_PRIVATE] = isPrivate
            updateActiveAccountInSavedList(prefs) { it.copy(isPrivate = isPrivate) }
        }
    }

    suspend fun updateAvatarUrl(avatarUrl: String?) {
        dataStore.edit { prefs ->
            val clean = avatarUrl?.takeIf { it.isNotBlank() }
            if (clean != null) {
                prefs[Keys.AVATAR_URL] = clean
            } else {
                prefs.remove(Keys.AVATAR_URL)
            }
            updateActiveAccountInSavedList(prefs) { it.copy(avatarUrl = clean) }
        }
    }

    suspend fun clearSession() {
        dataStore.edit { prefs ->
            val activeId = prefs[Keys.USER_ID]
            if (!activeId.isNullOrBlank()) {
                val remaining = readSavedAccounts(prefs).filterNot { it.userId == activeId }
                writeSavedAccounts(prefs, remaining)
            }
            writeActiveSession(prefs, null)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAmbientLightMode(mode: AmbientAtmosphereMode) {
        dataStore.edit { prefs ->
            prefs[Keys.AMBIENT_LIGHT_MODE] = mode.wireValue
        }
    }

    suspend fun setShakeSerendipityEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.SHAKE_SERENDIPITY_ENABLED] = enabled
        }
    }

    suspend fun setShakeSensitivity(sensitivity: ShakeSensitivity) {
        dataStore.edit { prefs ->
            prefs[Keys.SHAKE_SENSITIVITY] = sensitivity.wireValue
        }
    }

    suspend fun importBackdropPhoto(sourceUri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(appContext.filesDir, "backdrop").apply { mkdirs() }
            // Delete any older backdrop files so only the latest image stays cached
            dir.listFiles()?.forEach { it.delete() }
            val destFile = File(dir, "custom_backdrop_${System.currentTimeMillis()}.jpg")
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext false
            val savedUri = Uri.fromFile(destFile).toString()
            dataStore.edit { prefs ->
                prefs[Keys.BACKDROP_PHOTO_URI] = savedUri
            }
            true
        }.getOrDefault(false)
    }

    suspend fun setBackdropBlurDp(blurDp: Float) {
        dataStore.edit { prefs ->
            prefs[Keys.BACKDROP_BLUR_DP] = blurDp.coerceIn(0f, 32f)
        }
    }

    suspend fun clearBackdropPhoto() = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(appContext.filesDir, "backdrop")
            dir.listFiles()?.forEach { it.delete() }
        }
        dataStore.edit { prefs ->
            prefs.remove(Keys.BACKDROP_PHOTO_URI)
        }
    }

    val pushNotificationsEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.PUSH_NOTIFICATIONS_ENABLED] ?: true
    }

    suspend fun isPushNotificationsEnabled(): Boolean = pushNotificationsEnabledFlow.first()

    suspend fun setPushNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.PUSH_NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun getSeenNotificationIds(userId: String): Set<String> {
        if (userId.isBlank()) return emptySet()
        val raw = dataStore.data.first()[Keys.seenNotificationsKey(userId)].orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    suspend fun addSeenNotificationIds(userId: String, ids: Collection<String>) {
        if (userId.isBlank() || ids.isEmpty()) return
        val key = Keys.seenNotificationsKey(userId)
        dataStore.edit { prefs ->
            val existing = prefs[key].orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableList()
            val existingSet = existing.toHashSet()
            ids.forEach { id ->
                val clean = id.trim()
                if (clean.isNotBlank() && existingSet.add(clean)) {
                    existing.add(0, clean)
                }
            }
            prefs[key] = existing.take(200).joinToString(",")
        }
    }

    // ==========================================
    // Algorithm Decider & Content Preferences
    // ==========================================

    val algorithmPreferencesFlow: Flow<AlgorithmPreferences> = dataStore.data.map { prefs ->
        AlgorithmPreferences(
            recencyWeight = prefs[Keys.ALGO_RECENCY_WEIGHT] ?: 0.5f,
            closeFriendsWeight = prefs[Keys.ALGO_CLOSE_FRIENDS_WEIGHT] ?: 1.0f,
            popularityWeight = prefs[Keys.ALGO_POPULARITY_WEIGHT] ?: 0.4f,
            localBuzzWeight = prefs[Keys.ALGO_LOCAL_BUZZ_WEIGHT] ?: 0.25f,
            freshCreatorsWeight = prefs[Keys.ALGO_FRESH_CREATORS_WEIGHT] ?: 0.25f,
            dialPosition = prefs[Keys.ALGO_DIAL_POSITION] ?: 0.0f,
            mediaTypePreference = MediaTypePreference.fromWire(prefs[Keys.ALGO_MEDIA_PREF]),
            mediaTypeRatio = prefs[Keys.ALGO_MEDIA_RATIO] ?: 0.5f,
            adaptiveLearningEnabled = prefs[Keys.ALGO_ADAPTIVE_ENABLED] ?: true,
            preset = AlgorithmPreset.fromWire(prefs[Keys.ALGO_PRESET]),
        )
    }

    val algorithmTelemetryFlow: Flow<AlgorithmTelemetry> = dataStore.data.map { prefs ->
        val rawAuthors = prefs[Keys.ALGO_ENGAGED_AUTHORS].orEmpty()
        val authorsList = if (rawAuthors.isBlank()) emptyList() else rawAuthors.split(",").map { it.trim() }.filter { it.isNotBlank() }
        AlgorithmTelemetry(
            photoDwellSeconds = prefs[Keys.ALGO_PHOTO_DWELL_SEC] ?: 0L,
            videoDwellSeconds = prefs[Keys.ALGO_VIDEO_DWELL_SEC] ?: 0L,
            photoViewsCount = prefs[Keys.ALGO_PHOTO_VIEWS] ?: 0,
            videoViewsCount = prefs[Keys.ALGO_VIDEO_VIEWS] ?: 0,
            likesCount = prefs[Keys.ALGO_LIKES] ?: 0,
            skipsCount = prefs[Keys.ALGO_SKIPS] ?: 0,
            topEngagedAuthors = authorsList,
        )
    }

    suspend fun currentAlgorithmPreferences(): AlgorithmPreferences = algorithmPreferencesFlow.first()

    suspend fun saveAlgorithmPreferences(preferences: AlgorithmPreferences) {
        dataStore.edit { prefs ->
            prefs[Keys.ALGO_RECENCY_WEIGHT] = preferences.recencyWeight.coerceIn(0.0f, 1.0f)
            prefs[Keys.ALGO_CLOSE_FRIENDS_WEIGHT] = preferences.closeFriendsWeight.coerceIn(0.0f, 2.0f)
            prefs[Keys.ALGO_POPULARITY_WEIGHT] = preferences.popularityWeight.coerceIn(0.0f, 1.0f)
            prefs[Keys.ALGO_LOCAL_BUZZ_WEIGHT] = preferences.localBuzzWeight.coerceIn(0.0f, 1.0f)
            prefs[Keys.ALGO_FRESH_CREATORS_WEIGHT] = preferences.freshCreatorsWeight.coerceIn(0.0f, 1.0f)
            prefs[Keys.ALGO_DIAL_POSITION] = preferences.dialPosition.coerceIn(0.0f, 3.0f)
            prefs[Keys.ALGO_MEDIA_PREF] = preferences.mediaTypePreference.name
            prefs[Keys.ALGO_MEDIA_RATIO] = preferences.mediaTypeRatio.coerceIn(0.0f, 1.0f)
            prefs[Keys.ALGO_ADAPTIVE_ENABLED] = preferences.adaptiveLearningEnabled
            prefs[Keys.ALGO_PRESET] = preferences.preset.name
        }
    }

    suspend fun applyAlgorithmPreset(preset: AlgorithmPreset) {
        val target = when (preset) {
            AlgorithmPreset.BALANCED -> AlgorithmPreferences(
                recencyWeight = 0.5f,
                closeFriendsWeight = 1.0f,
                popularityWeight = 0.4f,
                mediaTypePreference = MediaTypePreference.AUTO,
                mediaTypeRatio = 0.5f,
                adaptiveLearningEnabled = true,
                preset = AlgorithmPreset.BALANCED,
            )
            AlgorithmPreset.CHRONOLOGICAL -> AlgorithmPreferences(
                recencyWeight = 1.0f,
                closeFriendsWeight = 0.0f,
                popularityWeight = 0.0f,
                mediaTypePreference = MediaTypePreference.AUTO,
                mediaTypeRatio = 0.5f,
                adaptiveLearningEnabled = false,
                preset = AlgorithmPreset.CHRONOLOGICAL,
            )
            AlgorithmPreset.CLOSE_FRIENDS_FIRST -> AlgorithmPreferences(
                recencyWeight = 0.4f,
                closeFriendsWeight = 2.0f,
                popularityWeight = 0.2f,
                mediaTypePreference = MediaTypePreference.AUTO,
                mediaTypeRatio = 0.5f,
                adaptiveLearningEnabled = true,
                preset = AlgorithmPreset.CLOSE_FRIENDS_FIRST,
            )
            AlgorithmPreset.VIRAL_TRENDING -> AlgorithmPreferences(
                recencyWeight = 0.3f,
                closeFriendsWeight = 0.4f,
                popularityWeight = 1.0f,
                mediaTypePreference = MediaTypePreference.AUTO,
                mediaTypeRatio = 0.5f,
                adaptiveLearningEnabled = true,
                preset = AlgorithmPreset.VIRAL_TRENDING,
            )
            AlgorithmPreset.PHOTO_JOURNAL -> AlgorithmPreferences(
                recencyWeight = 0.6f,
                closeFriendsWeight = 1.0f,
                popularityWeight = 0.3f,
                mediaTypePreference = MediaTypePreference.PHOTOS_ONLY,
                mediaTypeRatio = 0.0f,
                adaptiveLearningEnabled = true,
                preset = AlgorithmPreset.PHOTO_JOURNAL,
            )
        }
        saveAlgorithmPreferences(target)
    }

    suspend fun recordPostInteraction(
        authorUsername: String,
        isVideo: Boolean,
        dwellSeconds: Long,
        wasLiked: Boolean,
        wasSkipped: Boolean,
    ) {
        val currentPrefs = currentAlgorithmPreferences()
        if (!currentPrefs.adaptiveLearningEnabled) return

        dataStore.edit { prefs ->
            val curPhotoDwell = prefs[Keys.ALGO_PHOTO_DWELL_SEC] ?: 0L
            val curVideoDwell = prefs[Keys.ALGO_VIDEO_DWELL_SEC] ?: 0L
            val safeDwell = dwellSeconds.coerceIn(0L, 60L)

            val newPhotoDwell = if (!isVideo) curPhotoDwell + safeDwell else curPhotoDwell
            val newVideoDwell = if (isVideo) curVideoDwell + safeDwell else curVideoDwell

            prefs[Keys.ALGO_PHOTO_DWELL_SEC] = newPhotoDwell
            prefs[Keys.ALGO_VIDEO_DWELL_SEC] = newVideoDwell

            if (isVideo) {
                prefs[Keys.ALGO_VIDEO_VIEWS] = (prefs[Keys.ALGO_VIDEO_VIEWS] ?: 0) + 1
            } else {
                prefs[Keys.ALGO_PHOTO_VIEWS] = (prefs[Keys.ALGO_PHOTO_VIEWS] ?: 0) + 1
            }

            if (wasLiked) {
                prefs[Keys.ALGO_LIKES] = (prefs[Keys.ALGO_LIKES] ?: 0) + 1
            }
            if (wasSkipped) {
                prefs[Keys.ALGO_SKIPS] = (prefs[Keys.ALGO_SKIPS] ?: 0) + 1
            }

            if (authorUsername.isNotBlank()) {
                val existingAuthors = prefs[Keys.ALGO_ENGAGED_AUTHORS].orEmpty()
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .toMutableList()
                existingAuthors.remove(authorUsername)
                existingAuthors.add(0, authorUsername)
                val trimmed = existingAuthors.take(15).joinToString(",")
                prefs[Keys.ALGO_ENGAGED_AUTHORS] = trimmed
            }

            // Adapt media ratio if in AUTO mode
            if (currentPrefs.mediaTypePreference == MediaTypePreference.AUTO) {
                val totalDwell = newPhotoDwell + newVideoDwell
                if (totalDwell > 10L) {
                    val ratio = (newVideoDwell.toFloat() / totalDwell.toFloat()).coerceIn(0.1f, 0.9f)
                    prefs[Keys.ALGO_MEDIA_RATIO] = ratio
                }
            }
        }
    }

    suspend fun resetAlgorithmData() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.ALGO_RECENCY_WEIGHT)
            prefs.remove(Keys.ALGO_CLOSE_FRIENDS_WEIGHT)
            prefs.remove(Keys.ALGO_POPULARITY_WEIGHT)
            prefs.remove(Keys.ALGO_LOCAL_BUZZ_WEIGHT)
            prefs.remove(Keys.ALGO_FRESH_CREATORS_WEIGHT)
            prefs.remove(Keys.ALGO_DIAL_POSITION)
            prefs.remove(Keys.ALGO_MEDIA_PREF)
            prefs.remove(Keys.ALGO_MEDIA_RATIO)
            prefs.remove(Keys.ALGO_ADAPTIVE_ENABLED)
            prefs.remove(Keys.ALGO_PRESET)

            prefs.remove(Keys.ALGO_PHOTO_DWELL_SEC)
            prefs.remove(Keys.ALGO_VIDEO_DWELL_SEC)
            prefs.remove(Keys.ALGO_PHOTO_VIEWS)
            prefs.remove(Keys.ALGO_VIDEO_VIEWS)
            prefs.remove(Keys.ALGO_LIKES)
            prefs.remove(Keys.ALGO_SKIPS)
            prefs.remove(Keys.ALGO_ENGAGED_AUTHORS)
        }
    }

    // ==========================================
    // Founder Invite Passes & Username Scarcity
    // ==========================================

    fun founderPassStateFlow(userId: String): Flow<FounderPassState> = dataStore.data.map { prefs ->
        if (userId.isBlank()) {
            FounderPassState()
        } else {
            val raw = prefs[Keys.founderStateKey(userId)].orEmpty()
            parseFounderState(raw) ?: buildDefaultFounderState(userId)
        }
    }

    suspend fun ensureFounderPassesInitialized(
        userId: String,
        unlockRing: Boolean = false,
        redeemedCode: String? = null,
        queuedHandle: String? = null,
        queuePosition: Int = 0,
    ): FounderPassState {
        if (userId.isBlank()) return FounderPassState()
        val key = Keys.founderStateKey(userId)
        var finalState = FounderPassState()
        dataStore.edit { prefs ->
            val current = parseFounderState(prefs[key].orEmpty()) ?: buildDefaultFounderState(userId)
            val updated = current.copy(
                hasFounderRing = current.hasFounderRing || unlockRing,
                redeemedCode = redeemedCode?.takeIf { it.isNotBlank() } ?: current.redeemedCode,
                queuedHandle = queuedHandle?.takeIf { it.isNotBlank() } ?: current.queuedHandle,
                queuePosition = if (queuePosition > 0) queuePosition else current.queuePosition,
            )
            prefs[key] = serializeFounderState(updated)
            finalState = updated
        }
        return finalState
    }

    suspend fun markFounderCodeStatus(
        userId: String,
        code: String,
        status: FounderInviteStatus,
    ) {
        if (userId.isBlank() || code.isBlank()) return
        val key = Keys.founderStateKey(userId)
        dataStore.edit { prefs ->
            val current = parseFounderState(prefs[key].orEmpty()) ?: buildDefaultFounderState(userId)
            val updatedCodes = current.codes.map { item ->
                if (item.code.equals(code, ignoreCase = true)) item.copy(status = status) else item
            }
            prefs[key] = serializeFounderState(current.copy(codes = updatedCodes))
        }
    }

    suspend fun redeemFounderCodeForUser(
        userId: String,
        rawCode: String,
    ): Boolean {
        val normalized = rawCode.trim().uppercase()
        if (!isValidFounderCodeFormat(normalized) || userId.isBlank()) return false
        val key = Keys.founderStateKey(userId)
        dataStore.edit { prefs ->
            val current = parseFounderState(prefs[key].orEmpty()) ?: buildDefaultFounderState(userId)
            val updatedCodes = current.codes.map { item ->
                if (item.code.equals(normalized, ignoreCase = true)) {
                    item.copy(status = FounderInviteStatus.CLAIMED)
                } else {
                    item
                }
            }
            val updated = current.copy(
                codes = updatedCodes,
                hasFounderRing = true,
                redeemedCode = normalized,
                queuePosition = 0,
            )
            prefs[key] = serializeFounderState(updated)
        }
        return true
    }

    private fun buildDefaultFounderState(userId: String): FounderPassState {
        val seedBase = userId.hashCode().toLong() and 0x7FFFFFFFL
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val now = System.currentTimeMillis()
        val codes = (0 until 5).map { idx ->
            var state = seedBase + (idx + 1) * 2654435761L
            fun nextChars(count: Int): String = buildString {
                repeat(count) {
                    state = (state * 1103515245L + 12345L) and 0x7FFFFFFFL
                    append(alphabet[(state % alphabet.length).toInt()])
                }
            }
            FounderInviteCode(
                code = "MONO-${nextChars(4)}-${nextChars(2)}",
                status = FounderInviteStatus.AVAILABLE,
                createdAtMs = now,
            )
        }
        return FounderPassState(codes = codes)
    }

    private fun parseFounderState(raw: String): FounderPassState? {
        if (raw.isBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val codesArr = obj.optJSONArray("codes") ?: JSONArray()
            val codes = buildList {
                for (i in 0 until codesArr.length()) {
                    val item = codesArr.optJSONObject(i) ?: continue
                    val code = item.optString("code")
                    if (code.isNotBlank()) {
                        add(
                            FounderInviteCode(
                                code = code,
                                status = FounderInviteStatus.fromWire(item.optString("status")),
                                createdAtMs = item.optLong("createdAtMs", 0L),
                            ),
                        )
                    }
                }
            }
            if (codes.isEmpty()) return null
            FounderPassState(
                codes = codes,
                hasFounderRing = obj.optBoolean("hasFounderRing", false),
                redeemedCode = obj.optString("redeemedCode").takeIf { it.isNotBlank() },
                queuedHandle = obj.optString("queuedHandle").takeIf { it.isNotBlank() },
                queuePosition = obj.optInt("queuePosition", 0),
            )
        }.getOrNull()
    }

    private fun serializeFounderState(state: FounderPassState): String {
        val codesArr = JSONArray()
        state.codes.forEach { code ->
            codesArr.put(
                JSONObject().apply {
                    put("code", code.code)
                    put("status", code.status.name)
                    put("createdAtMs", code.createdAtMs)
                },
            )
        }
        return JSONObject().apply {
            put("codes", codesArr)
            put("hasFounderRing", state.hasFounderRing)
            put("redeemedCode", state.redeemedCode.orEmpty())
            put("queuedHandle", state.queuedHandle.orEmpty())
            put("queuePosition", state.queuePosition)
        }.toString()
    }

    // ==========================================
    // Remix Style Recipes (Local Post Look Metadata)
    // ==========================================

    val remixRecipesFlow: Flow<Map<String, RemixStyleRecipe>> = dataStore.data.map { prefs ->
        parseRemixRecipes(prefs[Keys.REMIX_RECIPES_JSON].orEmpty())
    }

    suspend fun saveRemixRecipe(recipe: RemixStyleRecipe) {
        if (recipe.postId.isBlank()) return
        dataStore.edit { prefs ->
            val current = parseRemixRecipes(prefs[Keys.REMIX_RECIPES_JSON].orEmpty()).toMutableMap()
            current[recipe.postId] = recipe
            // Keep latest 120 recipes locally
            val trimmed = current.values
                .sortedByDescending { it.createdAtMs }
                .take(120)
            val arr = JSONArray()
            trimmed.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("postId", r.postId)
                        put("authorUsername", r.authorUsername)
                        put("filterPresetName", r.filterPresetName)
                        put("filterIntensity", r.filterIntensity.toDouble())
                        put("brightness", r.brightness.toDouble())
                        put("contrast", r.contrast.toDouble())
                        put("saturation", r.saturation.toDouble())
                        put("warmth", r.warmth.toDouble())
                        put("vignette", r.vignette.toDouble())
                        put("fade", r.fade.toDouble())
                        put("aiPrompt", r.aiPrompt)
                        put("aiStyleLabel", r.aiStyleLabel)
                        put("createdAtMs", r.createdAtMs)
                    },
                )
            }
            prefs[Keys.REMIX_RECIPES_JSON] = arr.toString()
        }
    }

    private fun parseRemixRecipes(raw: String): Map<String, RemixStyleRecipe> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val postId = obj.optString("postId")
                    if (postId.isNotBlank()) {
                        put(
                            postId,
                            RemixStyleRecipe(
                                postId = postId,
                                authorUsername = obj.optString("authorUsername"),
                                filterPresetName = obj.optString("filterPresetName", "ORIGINAL"),
                                filterIntensity = obj.optDouble("filterIntensity", 1.0).toFloat(),
                                brightness = obj.optDouble("brightness", 0.0).toFloat(),
                                contrast = obj.optDouble("contrast", 1.0).toFloat(),
                                saturation = obj.optDouble("saturation", 1.0).toFloat(),
                                warmth = obj.optDouble("warmth", 0.0).toFloat(),
                                vignette = obj.optDouble("vignette", 0.0).toFloat(),
                                fade = obj.optDouble("fade", 0.0).toFloat(),
                                aiPrompt = obj.optString("aiPrompt"),
                                aiStyleLabel = obj.optString("aiStyleLabel"),
                                createdAtMs = obj.optLong("createdAtMs", 0L),
                            ),
                        )
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    // ==========================================
    // Stealth DM Vault (Locked Partner IDs)
    // ==========================================

    fun lockedDmPartnerIdsFlow(userId: String): Flow<Set<String>> = dataStore.data.map { prefs ->
        if (userId.isBlank()) {
            emptySet()
        } else {
            prefs[Keys.lockedDmPartnersKey(userId)].orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
        }
    }

    suspend fun toggleLockedDmPartner(userId: String, partnerId: String): Boolean {
        if (userId.isBlank() || partnerId.isBlank()) return false
        val key = Keys.lockedDmPartnersKey(userId)
        var isNowLocked = false
        dataStore.edit { prefs ->
            val current = prefs[key].orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            isNowLocked = if (current.contains(partnerId)) {
                current.remove(partnerId)
                false
            } else {
                current.add(partnerId)
                true
            }
            prefs[key] = current.joinToString(",")
        }
        return isNowLocked
    }

    // ==========================================
    // Hardware Ghost Mode (Per-Chat FLAG_SECURE)
    // ==========================================

    fun ghostChatKeysFlow(userId: String): Flow<Set<String>> = dataStore.data.map { prefs ->
        if (userId.isBlank()) {
            emptySet()
        } else {
            prefs[Keys.ghostChatsKey(userId)].orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
        }
    }

    suspend fun toggleGhostChat(userId: String, chatKey: String): Boolean {
        if (userId.isBlank() || chatKey.isBlank()) return false
        val key = Keys.ghostChatsKey(userId)
        var isNowGhost = false
        dataStore.edit { prefs ->
            val current = prefs[key].orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            isNowGhost = if (current.contains(chatKey)) {
                current.remove(chatKey)
                false
            } else {
                current.add(chatKey)
                true
            }
            prefs[key] = current.joinToString(",")
        }
        return isNowGhost
    }

    // ==========================================
    // End-to-End Encryption (ECDH P-256 Identity & Peer Keys)
    // ==========================================

    val verifiedPeerPublicKeysFlow: Flow<Map<String, String>> = dataStore.data.map { prefs ->
        parsePeerPublicKeys(prefs[Keys.E2EE_PEER_PUBKEYS_JSON].orEmpty())
    }

    suspend fun getOrCreateE2eeIdentity(userId: String): E2eeKeyPair {
        if (userId.isBlank()) return E2eeCryptoEngine.generateIdentityKeyPair()
        val key = Keys.e2eeIdentityKey(userId)
        val existingRaw = dataStore.data.first()[key].orEmpty()
        parseKeyPair(existingRaw)?.let { return it }

        val generated = E2eeCryptoEngine.generateIdentityKeyPair()
        dataStore.edit { prefs ->
            val current = parseKeyPair(prefs[key].orEmpty())
            if (current == null) {
                prefs[key] = JSONObject().apply {
                    put("pub", generated.publicKeyB64)
                    put("priv", generated.privateKeyB64)
                }.toString()
            }
        }
        return parseKeyPair(dataStore.data.first()[key].orEmpty()) ?: generated
    }

    suspend fun savePeerPublicKey(peerUserId: String, publicKeyB64: String): Boolean {
        val cleanId = peerUserId.trim()
        val cleanPub = publicKeyB64.trim()
        if (cleanId.isBlank() || !E2eeCryptoEngine.isValidPublicKey(cleanPub)) return false
        dataStore.edit { prefs ->
            val current = parsePeerPublicKeys(prefs[Keys.E2EE_PEER_PUBKEYS_JSON].orEmpty()).toMutableMap()
            current[cleanId] = cleanPub
            val obj = JSONObject()
            current.forEach { (id, pk) -> obj.put(id, pk) }
            prefs[Keys.E2EE_PEER_PUBKEYS_JSON] = obj.toString()
        }
        return true
    }

    suspend fun getPeerPublicKey(peerUserId: String): String? {
        if (peerUserId.isBlank()) return null
        val map = parsePeerPublicKeys(dataStore.data.first()[Keys.E2EE_PEER_PUBKEYS_JSON].orEmpty())
        return map[peerUserId.trim()]
    }

    private fun parseKeyPair(raw: String): E2eeKeyPair? {
        if (raw.isBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val pub = obj.optString("pub").trim()
            val priv = obj.optString("priv").trim()
            if (pub.isNotBlank() && priv.isNotBlank()) E2eeKeyPair(pub, priv) else null
        }.getOrNull()
    }

    private fun parsePeerPublicKeys(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val id = iter.next()
                    val pk = obj.optString(id).trim()
                    if (id.isNotBlank() && pk.isNotBlank()) {
                        put(id, pk)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    // ==========================================
    // Auto DM on Comment Rules & Delivery State
    // ==========================================

    val autoDmRulesFlow: Flow<Map<String, AutoDmRule>> = dataStore.data.map { prefs ->
        parseAutoDmRules(prefs[Keys.AUTO_DM_RULES_JSON].orEmpty())
    }

    suspend fun getSavedSessionForUser(userId: String): UserSession? {
        if (userId.isBlank()) return null
        val prefs = dataStore.data.first()
        return readSavedAccounts(prefs).firstOrNull { it.userId == userId }
    }

    suspend fun getAutoDmRulesMap(): Map<String, AutoDmRule> {
        return parseAutoDmRules(dataStore.data.first()[Keys.AUTO_DM_RULES_JSON].orEmpty())
    }

    suspend fun getAutoDmRule(postId: String): AutoDmRule? {
        if (postId.isBlank()) return null
        return getAutoDmRulesMap()[postId]
    }

    suspend fun saveAutoDmRule(rule: AutoDmRule) {
        if (rule.postId.isBlank()) return
        dataStore.edit { prefs ->
            val current = parseAutoDmRules(prefs[Keys.AUTO_DM_RULES_JSON].orEmpty()).toMutableMap()
            current[rule.postId] = rule.copy(
                updatedAtMs = if (rule.updatedAtMs > 0L) rule.updatedAtMs else System.currentTimeMillis(),
            )
            val trimmed = current.values
                .sortedByDescending { it.updatedAtMs }
                .take(200)
            prefs[Keys.AUTO_DM_RULES_JSON] = serializeAutoDmRules(trimmed)
        }
    }

    suspend fun removeAutoDmRule(postId: String) {
        if (postId.isBlank()) return
        dataStore.edit { prefs ->
            val current = parseAutoDmRules(prefs[Keys.AUTO_DM_RULES_JSON].orEmpty()).toMutableMap()
            if (current.remove(postId) != null) {
                prefs[Keys.AUTO_DM_RULES_JSON] = serializeAutoDmRules(current.values.toList())
            }
        }
    }

    suspend fun incrementAutoDmSentCount(postId: String) {
        if (postId.isBlank()) return
        dataStore.edit { prefs ->
            val current = parseAutoDmRules(prefs[Keys.AUTO_DM_RULES_JSON].orEmpty()).toMutableMap()
            val existing = current[postId] ?: return@edit
            current[postId] = existing.copy(
                sentCount = existing.sentCount + 1,
                updatedAtMs = System.currentTimeMillis(),
            )
            prefs[Keys.AUTO_DM_RULES_JSON] = serializeAutoDmRules(current.values.toList())
        }
    }

    suspend fun hasAutoDmDelivered(postId: String, commenterUserId: String): Boolean {
        if (postId.isBlank() || commenterUserId.isBlank()) return false
        val key = "$postId|$commenterUserId"
        val set = parseStringSetJson(dataStore.data.first()[Keys.AUTO_DM_DELIVERED_JSON].orEmpty())
        return key in set
    }

    suspend fun markAutoDmDelivered(postId: String, commenterUserId: String) {
        if (postId.isBlank() || commenterUserId.isBlank()) return
        val key = "$postId|$commenterUserId"
        dataStore.edit { prefs ->
            val current = parseStringSetJson(prefs[Keys.AUTO_DM_DELIVERED_JSON].orEmpty()).toMutableList()
            if (key !in current) {
                current.add(key)
            }
            val arr = JSONArray()
            current.takeLast(400).forEach { arr.put(it) }
            prefs[Keys.AUTO_DM_DELIVERED_JSON] = arr.toString()
        }
    }

    suspend fun saveLocalAutoDmMessage(message: DmMessage) {
        dataStore.edit { prefs ->
            val current = parseLocalAutoDmMessages(prefs[Keys.AUTO_DM_OVERLAY_DMS_JSON].orEmpty())
                .filterNot { it.id == message.id }
                .toMutableList()
            current.add(message)
            val arr = JSONArray()
            current.takeLast(120).forEach { msg ->
                arr.put(
                    JSONObject().apply {
                        put("id", msg.id)
                        put("senderId", msg.senderId)
                        put("senderUsername", msg.senderUsername)
                        put("recipientId", msg.recipientId)
                        put("body", msg.body)
                        put("sharedPostId", msg.sharedPostId.orEmpty())
                        put("messageType", msg.messageType.wireValue)
                        put("createdAt", msg.createdAt)
                    },
                )
            }
            prefs[Keys.AUTO_DM_OVERLAY_DMS_JSON] = arr.toString()
        }
    }

    suspend fun getLocalAutoDmMessagesForUser(userId: String, partnerId: String? = null): List<DmMessage> {
        if (userId.isBlank()) return emptyList()
        val all = parseLocalAutoDmMessages(dataStore.data.first()[Keys.AUTO_DM_OVERLAY_DMS_JSON].orEmpty())
        return all.filter { msg ->
            val involvesMe = msg.senderId == userId || msg.recipientId == userId
            if (!involvesMe) return@filter false
            if (partnerId.isNullOrBlank()) {
                true
            } else {
                (msg.senderId == userId && msg.recipientId == partnerId) ||
                    (msg.senderId == partnerId && msg.recipientId == userId)
            }
        }
    }

    suspend fun saveLocalAutoDmPublicReply(comment: CommentItem) {
        dataStore.edit { prefs ->
            val current = parseLocalAutoDmReplies(prefs[Keys.AUTO_DM_OVERLAY_REPLIES_JSON].orEmpty())
                .filterNot { it.id == comment.id }
                .toMutableList()
            current.add(comment)
            val arr = JSONArray()
            current.takeLast(150).forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("postId", item.postId)
                        put("userId", item.userId)
                        put("authorUsername", item.authorUsername)
                        put("body", item.body)
                        put("createdAt", item.createdAt)
                    },
                )
            }
            prefs[Keys.AUTO_DM_OVERLAY_REPLIES_JSON] = arr.toString()
        }
    }

    suspend fun getLocalAutoDmRepliesForPost(postId: String): List<CommentItem> {
        if (postId.isBlank()) return emptyList()
        return parseLocalAutoDmReplies(dataStore.data.first()[Keys.AUTO_DM_OVERLAY_REPLIES_JSON].orEmpty())
            .filter { it.postId == postId }
    }

    fun serializeAutoDmRuleJson(rule: AutoDmRule): String = JSONObject().apply {
        put("postId", rule.postId)
        put("enabled", rule.enabled)
        put("triggerMode", rule.triggerMode.wireValue)
        put("keywords", rule.keywords)
        put("dmMessage", rule.dmMessage)
        put("ctaLabel", rule.ctaLabel)
        put("ctaUrl", rule.ctaUrl)
        put("requireFollower", rule.requireFollower)
        put("publicReplyEnabled", rule.publicReplyEnabled)
        put("publicReplyText", rule.publicReplyText)
        put("sentCount", rule.sentCount)
        put("updatedAtMs", rule.updatedAtMs)
    }.toString()

    fun parseSingleAutoDmRule(rawJson: String?, postIdFallback: String = ""): AutoDmRule? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(rawJson)
            val pid = obj.optString("postId").ifBlank { postIdFallback }
            if (pid.isBlank()) return null
            AutoDmRule(
                postId = pid,
                enabled = obj.optBoolean("enabled", false),
                triggerMode = AutoDmTriggerMode.fromWire(obj.optString("triggerMode")),
                keywords = obj.optString("keywords", ""),
                dmMessage = obj.optString("dmMessage", ""),
                ctaLabel = obj.optString("ctaLabel", ""),
                ctaUrl = obj.optString("ctaUrl", ""),
                requireFollower = obj.optBoolean("requireFollower", true),
                publicReplyEnabled = obj.optBoolean("publicReplyEnabled", false),
                publicReplyText = obj.optString("publicReplyText", "Sent to your DMs!"),
                sentCount = obj.optInt("sentCount", 0),
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
            )
        }.getOrNull()
    }

    private fun serializeAutoDmRules(rules: List<AutoDmRule>): String {
        val arr = JSONArray()
        rules.forEach { rule ->
            arr.put(JSONObject(serializeAutoDmRuleJson(rule)))
        }
        return arr.toString()
    }

    private fun parseAutoDmRules(raw: String): Map<String, AutoDmRule> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rule = parseSingleAutoDmRule(obj.toString()) ?: continue
                    put(rule.postId, rule)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun parseStringSetJson(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseLocalAutoDmMessages(raw: String): List<DmMessage> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val senderId = obj.optString("senderId")
                    val recipientId = obj.optString("recipientId")
                    if (id.isNotBlank() && senderId.isNotBlank() && recipientId.isNotBlank()) {
                        add(
                            DmMessage(
                                id = id,
                                senderId = senderId,
                                senderUsername = obj.optString("senderUsername", "creator"),
                                recipientId = recipientId,
                                body = obj.optString("body"),
                                sharedPostId = obj.optString("sharedPostId").takeIf { it.isNotBlank() },
                                messageType = DmMessageType.fromWire(
                                    obj.optString("messageType", "text"),
                                    hasSharedPost = obj.optString("sharedPostId").isNotBlank(),
                                ),
                                isRead = false,
                                createdAt = obj.optString("createdAt"),
                            ),
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseLocalAutoDmReplies(raw: String): List<CommentItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val postId = obj.optString("postId")
                    val userId = obj.optString("userId")
                    if (id.isNotBlank() && postId.isNotBlank() && userId.isNotBlank()) {
                        add(
                            CommentItem(
                                id = id,
                                postId = postId,
                                userId = userId,
                                authorUsername = obj.optString("authorUsername", "creator"),
                                body = obj.optString("body"),
                                createdAt = obj.optString("createdAt"),
                            ),
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    // ==========================================
    // Chrono-Vault Time Capsules
    // ==========================================

    val timeCapsulesFlow: Flow<Map<String, TimeCapsuleConfig>> = dataStore.data.map { prefs ->
        parseTimeCapsules(prefs[Keys.TIME_CAPSULES_JSON].orEmpty())
    }

    suspend fun getTimeCapsulesMap(): Map<String, TimeCapsuleConfig> {
        return parseTimeCapsules(dataStore.data.first()[Keys.TIME_CAPSULES_JSON].orEmpty())
    }

    suspend fun getTimeCapsule(postId: String): TimeCapsuleConfig? {
        if (postId.isBlank()) return null
        return getTimeCapsulesMap()[postId]
    }

    suspend fun saveTimeCapsule(config: TimeCapsuleConfig) {
        if (config.postId.isBlank()) return
        dataStore.edit { prefs ->
            val current = parseTimeCapsules(prefs[Keys.TIME_CAPSULES_JSON].orEmpty()).toMutableMap()
            current[config.postId] = config.copy(
                updatedAtMs = if (config.updatedAtMs > 0L) config.updatedAtMs else System.currentTimeMillis(),
            )
            val trimmed = current.values
                .sortedByDescending { it.updatedAtMs }
                .take(200)
            prefs[Keys.TIME_CAPSULES_JSON] = serializeTimeCapsules(trimmed)
        }
    }

    suspend fun unlockTimeCapsuleEarly(postId: String): TimeCapsuleConfig? {
        if (postId.isBlank()) return null
        var updated: TimeCapsuleConfig? = null
        dataStore.edit { prefs ->
            val current = parseTimeCapsules(prefs[Keys.TIME_CAPSULES_JSON].orEmpty()).toMutableMap()
            val existing = current[postId] ?: return@edit
            val now = System.currentTimeMillis()
            val unlocked = existing.copy(
                unlockedEarly = true,
                updatedAtMs = now,
            )
            current[postId] = unlocked
            updated = unlocked
            prefs[Keys.TIME_CAPSULES_JSON] = serializeTimeCapsules(current.values.toList())
        }
        return updated
    }

    fun serializeTimeCapsuleJson(config: TimeCapsuleConfig): String = JSONObject().apply {
        put("postId", config.postId)
        put("enabled", config.enabled)
        put("preset", config.preset.wireValue)
        put("customHours", config.customHours)
        put("teaserNote", config.teaserNote)
        put("sealedAtMs", config.sealedAtMs)
        put("unlockAtMs", config.unlockAtMs)
        put("unlockedEarly", config.unlockedEarly)
        put("updatedAtMs", config.updatedAtMs)
    }.toString()

    fun parseSingleTimeCapsule(rawJson: String?, postIdFallback: String = ""): TimeCapsuleConfig? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(rawJson)
            val pid = obj.optString("postId").ifBlank { postIdFallback }
            if (pid.isBlank()) return null
            TimeCapsuleConfig(
                postId = pid,
                enabled = obj.optBoolean("enabled", false),
                preset = TimeCapsulePreset.fromWire(obj.optString("preset")),
                customHours = obj.optInt("customHours", 12).coerceIn(1, 168),
                teaserNote = obj.optString("teaserNote", ""),
                sealedAtMs = obj.optLong("sealedAtMs", 0L),
                unlockAtMs = obj.optLong("unlockAtMs", 0L),
                unlockedEarly = obj.optBoolean("unlockedEarly", false),
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
            )
        }.getOrNull()
    }

    private fun serializeTimeCapsules(capsules: List<TimeCapsuleConfig>): String {
        val arr = JSONArray()
        capsules.forEach { capsule ->
            arr.put(JSONObject(serializeTimeCapsuleJson(capsule)))
        }
        return arr.toString()
    }

    private fun parseTimeCapsules(raw: String): Map<String, TimeCapsuleConfig> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val capsule = parseSingleTimeCapsule(obj.toString()) ?: continue
                    put(capsule.postId, capsule)
                }
            }
        }.getOrDefault(emptyMap())
    }

    companion object {
        fun isValidFounderCodeFormat(raw: String): Boolean {
            val clean = raw.trim().uppercase()
            return Regex("^MONO-[A-Z0-9]{4}-[A-Z0-9]{2}$").matches(clean)
        }
    }
}
