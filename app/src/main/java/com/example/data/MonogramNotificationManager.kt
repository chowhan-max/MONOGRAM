package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.ActivityNotification
import com.example.domain.CallScope
import com.example.domain.CallSessionInfo
import com.example.domain.CallType
import com.example.domain.NotificationDeepLink
import com.example.domain.NotificationType
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class FcmPushPayload(
    val id: String,
    val wireType: String,
    val recipientId: String,
    val actorId: String,
    val actorUsername: String,
    val actorAvatarUrl: String?,
    val postId: String?,
    val partnerId: String?,
    val title: String,
    val body: String,
    val createdAt: String,
    val isDirectMessage: Boolean,
) {
    fun toActivityNotification(): ActivityNotification? {
        if (isDirectMessage) return null
        return ActivityNotification(
            id = id,
            recipientId = recipientId,
            actorId = actorId,
            actorUsername = actorUsername,
            actorAvatarUrl = actorAvatarUrl,
            type = NotificationType.fromWire(wireType),
            postId = postId,
            postPreviewUrl = null,
            message = body,
            isRead = false,
            createdAt = createdAt,
        )
    }
}

class MonogramNotificationManager(
    private val context: Context,
    private val sessionStore: SessionStore,
) {
    private val appContext = context.applicationContext
    private val dispatchMutex = Mutex()

    init {
        ensureNotificationChannels()
    }

    fun hasSystemNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val systemManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_LIKES,
                appContext.getString(R.string.notif_channel_likes),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = appContext.getString(R.string.notif_channel_likes_desc)
            },
            NotificationChannel(
                CHANNEL_COMMENTS,
                appContext.getString(R.string.notif_channel_comments),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = appContext.getString(R.string.notif_channel_comments_desc)
            },
            NotificationChannel(
                CHANNEL_FOLLOWERS,
                appContext.getString(R.string.notif_channel_followers),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = appContext.getString(R.string.notif_channel_followers_desc)
            },
            NotificationChannel(
                CHANNEL_MESSAGES,
                appContext.getString(R.string.notif_channel_messages),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = appContext.getString(R.string.notif_channel_messages_desc)
            },
            NotificationChannel(
                CHANNEL_CALLS,
                appContext.getString(R.string.notif_channel_calls),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = appContext.getString(R.string.notif_channel_calls_desc)
                enableVibration(true)
            },
        )
        systemManager.createNotificationChannels(channels)
    }

    /**
     * Evaluates fetched notifications strictly against the currently active local user session.
     * - Never alerts if logged out or if the active local user changed while the request was in flight.
     * - Never alerts for self-triggered events or notifications addressed to another recipient.
     * - Deduplicates per-user so switching accounts never leaks alerts across sessions.
     * Returns newly alerted unread notifications for optional in-app banner display.
     */
    suspend fun processIncomingNotifications(
        expectedUserId: String,
        notifications: List<ActivityNotification>,
    ): List<ActivityNotification> = dispatchMutex.withLock {
        if (expectedUserId.isBlank() || notifications.isEmpty()) return emptyList()

        val activeSession = sessionStore.currentSession()
        if (activeSession == null || activeSession.userId != expectedUserId) {
            return emptyList()
        }

        val targetOnly = notifications.filter { item ->
            val recipientMatches = item.recipientId.isBlank() || item.recipientId == activeSession.userId
            val notSelf = item.actorId != activeSession.userId
            recipientMatches && notSelf
        }
        if (targetOnly.isEmpty()) return emptyList()

        val alreadySeenIds = sessionStore.getSeenNotificationIds(activeSession.userId)
        val newUnread = targetOnly.filter { !it.isRead && it.id !in alreadySeenIds }

        // Persist all observed IDs for this user so read/old entries never alert later
        sessionStore.addSeenNotificationIds(activeSession.userId, targetOnly.map { it.id })

        if (newUnread.isEmpty()) return emptyList()
        if (!sessionStore.isPushNotificationsEnabled()) return emptyList()

        // Re-verify active local session right before emitting OS notifications
        val confirmedSession = sessionStore.currentSession()
        if (confirmedSession == null || confirmedSession.userId != expectedUserId) {
            return emptyList()
        }

        val toAlert = newUnread.take(MAX_BATCH_ALERTS)
        if (hasSystemNotificationPermission()) {
            // Post oldest-to-newest so the most recent alert appears first in the shade
            toAlert.asReversed().forEach { notif ->
                postSystemNotification(
                    targetUserId = confirmedSession.userId,
                    notification = notif,
                )
            }
        }
        return toAlert
    }

    /**
     * Processes an incoming Firebase Cloud Messaging push message (likes, comments, follows, or DMs),
     * deduplicates against seen notification IDs, emits live in-app updates, and posts an Android
     * system notification when enabled for the active account.
     */
    suspend fun handleRemotePushMessage(
        data: Map<String, String>,
        titleFallback: String? = null,
        bodyFallback: String? = null,
        messageId: String? = null,
    ): FcmPushPayload? = dispatchMutex.withLock {
        val payload = parseFcmPayload(
            data = data,
            titleFallback = titleFallback,
            bodyFallback = bodyFallback,
            messageId = messageId,
            context = appContext,
        ) ?: return null

        val activeSession = sessionStore.currentSession() ?: return null
        if (payload.recipientId.isNotBlank() && payload.recipientId != activeSession.userId) {
            return null
        }
        if (payload.actorId.isNotBlank() && payload.actorId == activeSession.userId) {
            return null
        }

        val alreadySeenIds = sessionStore.getSeenNotificationIds(activeSession.userId)
        if (payload.id in alreadySeenIds) {
            return null
        }
        sessionStore.addSeenNotificationIds(activeSession.userId, listOf(payload.id))

        if (!sessionStore.isPushNotificationsEnabled()) {
            return null
        }

        val activityItem = payload.toActivityNotification()
        if (activityItem != null) {
            _incomingPushEvents.tryEmit(activityItem)
        }

        if (hasSystemNotificationPermission()) {
            postRemotePushNotification(
                targetUserId = activeSession.userId,
                payload = payload,
            )
        }
        return payload
    }

    fun cancelAllNotifications() {
        runCatching {
            NotificationManagerCompat.from(appContext).cancelAll()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun postIncomingCallNotification(
        targetUserId: String,
        call: CallSessionInfo,
    ) {
        if (targetUserId.isBlank() || call.callId.isBlank()) return
        val activeSession = sessionStore.currentSession()
        if (activeSession == null || activeSession.userId != targetUserId) return
        if (!hasSystemNotificationPermission()) return
        ensureNotificationChannels()

        val title = appContext.getString(
            if (call.callType == CallType.VIDEO) R.string.call_notif_incoming_video_title
            else R.string.call_notif_incoming_voice_title,
        )
        val body = if (call.scope == CallScope.GROUP) {
            appContext.getString(
                R.string.call_notif_incoming_group_body,
                call.callerUsername,
                call.groupName.orEmpty().ifBlank { "Group Chat" },
            )
        } else {
            appContext.getString(R.string.call_notif_incoming_body, call.callerUsername)
        }

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_USER_ID, targetUserId)
            putExtra(EXTRA_CALL_ID, call.callId)
            if (call.callerId.isNotBlank()) {
                putExtra(EXTRA_ACTOR_ID, call.callerId)
            }
        }

        val notificationId = callNotificationId(call.callId)
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(appContext, CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)

        runCatching {
            NotificationManagerCompat.from(appContext).notify(notificationId, builder.build())
        }
    }

    fun cancelIncomingCallNotification(callId: String) {
        if (callId.isBlank()) return
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(callNotificationId(callId))
        }
    }

    private fun callNotificationId(callId: String): Int =
        0x43414C4C xor callId.hashCode()

    @SuppressLint("MissingPermission")
    private fun postSystemNotification(
        targetUserId: String,
        notification: ActivityNotification,
    ) {
        if (!hasSystemNotificationPermission()) return
        ensureNotificationChannels()

        val channelId = when (notification.type) {
            NotificationType.LIKE -> CHANNEL_LIKES
            NotificationType.COMMENT -> CHANNEL_COMMENTS
            NotificationType.FOLLOW, NotificationType.FOLLOW_REQUEST -> CHANNEL_FOLLOWERS
        }
        val title = when (notification.type) {
            NotificationType.LIKE -> appContext.getString(R.string.notif_title_like)
            NotificationType.COMMENT -> appContext.getString(R.string.notif_title_comment)
            NotificationType.FOLLOW -> appContext.getString(R.string.notif_title_follow)
            NotificationType.FOLLOW_REQUEST -> appContext.getString(R.string.notif_title_follow_request)
        }
        val body = "@${notification.actorUsername} ${notification.message}".trim()

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_USER_ID, targetUserId)
            putExtra(EXTRA_OPEN_ACTIVITY, true)
            if (!notification.postId.isNullOrBlank()) {
                putExtra(EXTRA_POST_ID, notification.postId)
            }
            if (notification.actorId.isNotBlank()) {
                putExtra(EXTRA_ACTOR_ID, notification.actorId)
            }
        }

        val requestCode = notification.id.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        runCatching {
            NotificationManagerCompat.from(appContext).notify(requestCode, builder.build())
        }
    }

    @SuppressLint("MissingPermission")
    private fun postRemotePushNotification(
        targetUserId: String,
        payload: FcmPushPayload,
    ) {
        if (!hasSystemNotificationPermission()) return
        ensureNotificationChannels()

        val channelId = when {
            payload.isDirectMessage -> CHANNEL_MESSAGES
            payload.wireType == "comment" -> CHANNEL_COMMENTS
            payload.wireType == "follow" || payload.wireType == "follow_request" -> CHANNEL_FOLLOWERS
            else -> CHANNEL_LIKES
        }

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_USER_ID, targetUserId)
            if (payload.isDirectMessage) {
                putExtra(EXTRA_OPEN_MESSAGES, true)
                val partnerId = payload.partnerId ?: payload.actorId
                if (partnerId.isNotBlank()) {
                    putExtra(EXTRA_DM_PARTNER_ID, partnerId)
                    putExtra(EXTRA_DM_PARTNER_USERNAME, payload.actorUsername)
                }
            } else {
                putExtra(EXTRA_OPEN_ACTIVITY, true)
                if (!payload.postId.isNullOrBlank()) {
                    putExtra(EXTRA_POST_ID, payload.postId)
                }
                if (payload.actorId.isNotBlank()) {
                    putExtra(EXTRA_ACTOR_ID, payload.actorId)
                }
            }
        }

        val requestCode = payload.id.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(payload.title)
            .setContentText(payload.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(payload.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (payload.isDirectMessage) {
                    NotificationCompat.CATEGORY_MESSAGE
                } else {
                    NotificationCompat.CATEGORY_SOCIAL
                },
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        runCatching {
            NotificationManagerCompat.from(appContext).notify(requestCode, builder.build())
        }
    }

    companion object {
        const val CHANNEL_LIKES = "monogram_likes"
        const val CHANNEL_COMMENTS = "monogram_comments"
        const val CHANNEL_FOLLOWERS = "monogram_followers"
        const val CHANNEL_MESSAGES = "monogram_messages"
        const val CHANNEL_CALLS = "monogram_calls"

        const val EXTRA_TARGET_USER_ID = "monogram_notif_target_user_id"
        const val EXTRA_POST_ID = "monogram_notif_post_id"
        const val EXTRA_ACTOR_ID = "monogram_notif_actor_id"
        const val EXTRA_OPEN_ACTIVITY = "monogram_notif_open_activity"
        const val EXTRA_CALL_ID = "monogram_notif_call_id"
        const val EXTRA_OPEN_MESSAGES = "monogram_notif_open_messages"
        const val EXTRA_DM_PARTNER_ID = "monogram_notif_dm_partner_id"
        const val EXTRA_DM_PARTNER_USERNAME = "monogram_notif_dm_partner_username"

        private const val MAX_BATCH_ALERTS = 4

        private val _incomingPushEvents = MutableSharedFlow<ActivityNotification>(extraBufferCapacity = 16)
        val incomingPushEvents: SharedFlow<ActivityNotification> = _incomingPushEvents.asSharedFlow()

        fun fetchAndSyncTokenSafely(
            context: Context,
            onTokenReceived: (String) -> Unit,
        ) {
            runCatching {
                val appCtx = context.applicationContext
                val initialized = FirebaseApp.getApps(appCtx).isNotEmpty() ||
                    FirebaseApp.initializeApp(appCtx) != null
                if (!initialized) return@runCatching
                FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        onTokenReceived(token.trim())
                    }
                }
            }
        }

        fun parseFcmPayload(
            data: Map<String, String>,
            titleFallback: String? = null,
            bodyFallback: String? = null,
            messageId: String? = null,
            context: Context? = null,
        ): FcmPushPayload? {
            if (data.isEmpty() && titleFallback.isNullOrBlank() && bodyFallback.isNullOrBlank()) {
                return null
            }

            val rawType = (data["type"] ?: data["notification_type"] ?: data["event_type"] ?: "like")
                .trim()
                .lowercase()
            val isDm = rawType == "dm" || rawType == "message"
            val normalizedWireType = when (rawType) {
                "comment" -> "comment"
                "follow" -> "follow"
                "follow_request" -> "follow_request"
                "dm", "message" -> "dm"
                else -> "like"
            }

            val actorUsername = (data["actor_username"] ?: data["username"] ?: data["sender_username"])
                ?.trim()
                ?.removePrefix("@")
                ?.takeIf { it.isNotBlank() }
                ?: "someone"
            val actorHandle = "@$actorUsername"
            val actorId = (data["actor_id"] ?: data["sender_id"]).orEmpty().trim()
            val recipientId = (data["recipient_id"] ?: data["target_user_id"]).orEmpty().trim()
            val postId = (data["post_id"] ?: data["postId"])?.trim()?.takeIf { it.isNotBlank() }
            val partnerId = (data["partner_id"] ?: data["sender_id"])?.trim()?.takeIf { it.isNotBlank() }
            val actorAvatarUrl = (data["actor_avatar_url"] ?: data["avatar_url"])?.trim()?.takeIf { it.isNotBlank() }

            val rawId = (data["notification_id"] ?: data["id"] ?: messageId)
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "${normalizedWireType}_${actorId}_${postId.orEmpty()}_${bodyFallback.orEmpty().hashCode()}"

            val resolvedTitle = titleFallback?.trim()?.takeIf { it.isNotBlank() }
                ?: data["title"]?.trim()?.takeIf { it.isNotBlank() }
                ?: when (normalizedWireType) {
                    "comment" -> context?.getString(R.string.notif_title_comment) ?: "New Comment"
                    "follow" -> context?.getString(R.string.notif_title_follow) ?: "New Follower"
                    "follow_request" -> context?.getString(R.string.notif_title_follow_request) ?: "Follow Request"
                    "dm" -> context?.getString(R.string.notif_channel_messages) ?: "Direct Messages"
                    else -> context?.getString(R.string.notif_title_like) ?: "New Like"
                }

            val rawCustomMessage = (data["message"] ?: data["body"] ?: bodyFallback)?.trim().orEmpty()
            val resolvedBody = if (rawCustomMessage.isNotBlank()) {
                if (rawCustomMessage.startsWith("@") || normalizedWireType == "dm") {
                    rawCustomMessage
                } else {
                    "$actorHandle $rawCustomMessage"
                }
            } else {
                when (normalizedWireType) {
                    "comment" -> context?.getString(R.string.fcm_comment_body, actorHandle)
                        ?: "$actorHandle commented on your post."
                    "follow" -> context?.getString(R.string.fcm_follow_body, actorHandle)
                        ?: "$actorHandle started following you."
                    "follow_request" -> context?.getString(R.string.fcm_follow_request_body, actorHandle)
                        ?: "$actorHandle requested to follow you."
                    "dm" -> context?.getString(R.string.fcm_dm_body, actorHandle)
                        ?: "$actorHandle sent you a message."
                    else -> context?.getString(R.string.fcm_like_body, actorHandle)
                        ?: "$actorHandle liked your post."
                }
            }

            return FcmPushPayload(
                id = rawId,
                wireType = normalizedWireType,
                recipientId = recipientId,
                actorId = actorId,
                actorUsername = actorUsername,
                actorAvatarUrl = actorAvatarUrl,
                postId = postId,
                partnerId = partnerId,
                title = resolvedTitle,
                body = resolvedBody,
                createdAt = data["created_at"].orEmpty(),
                isDirectMessage = isDm,
            )
        }

        fun parseDeepLink(intent: Intent?): NotificationDeepLink? {
            if (intent == null) return null
            val targetUserId = intent.getStringExtra(EXTRA_TARGET_USER_ID).orEmpty().trim()
            val openActivity = intent.getBooleanExtra(EXTRA_OPEN_ACTIVITY, false)
            val openMessages = intent.getBooleanExtra(EXTRA_OPEN_MESSAGES, false)
            val callId = intent.getStringExtra(EXTRA_CALL_ID)?.trim()?.takeIf { it.isNotBlank() }
            val dmPartnerId = intent.getStringExtra(EXTRA_DM_PARTNER_ID)?.trim()?.takeIf { it.isNotBlank() }
            if (targetUserId.isBlank() || (!openActivity && !openMessages && callId == null && dmPartnerId == null)) {
                return null
            }
            return NotificationDeepLink(
                targetUserId = targetUserId,
                postId = intent.getStringExtra(EXTRA_POST_ID)?.trim()?.takeIf { it.isNotBlank() },
                actorId = intent.getStringExtra(EXTRA_ACTOR_ID)?.trim()?.takeIf { it.isNotBlank() },
                openActivity = openActivity,
                callId = callId,
                openMessages = openMessages,
                dmPartnerId = dmPartnerId,
                dmPartnerUsername = intent.getStringExtra(EXTRA_DM_PARTNER_USERNAME)?.trim()?.takeIf { it.isNotBlank() },
            )
        }
    }
}
