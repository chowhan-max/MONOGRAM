package com.example.domain

enum class ThemeMode {
    DARK,
    LIGHT,
}

data class BackdropConfig(
    val customPhotoUri: String? = null,
    val blurRadiusDp: Float = 14f,
) {
    val hasCustomPhoto: Boolean get() = !customPhotoUri.isNullOrBlank()
}

enum class MediaType(val wireValue: String) {
    IMAGE("image"),
    VIDEO("video");

    companion object {
        fun fromWire(value: String?): MediaType =
            if (value.equals("video", ignoreCase = true)) VIDEO else IMAGE
    }
}

enum class UploadProvider(val label: String) {
    FREEIMAGE("Freeimage CDN"),
    LITTERBOX("Litterbox 24h"),
    CLOUDINARY("Cloudinary CDN"),
    CATBOX("Catbox"),
    QUAX("qu.ax CDN"),
    SUPABASE("Supabase Storage"),
    GOFILE("GoFile"),
}

data class StorageProfile(
    val id: String,
    val label: String,
    val provider: String,
    val endpointUrl: String,
    val uploadPreset: String,
    val publicKey: String,
    val mediaScope: String,
    val priority: Int,
)

enum class FeedFilter {
    FOR_YOU,
    FOLLOWING,
}

enum class ExploreFilter {
    ALL,
    PHOTOS,
    VIDEOS,
}

enum class ExploreDiscoveryMode {
    FOR_YOU,
    TRENDING,
    FOLLOWING,
}

enum class ProfileTab {
    POSTS,
    REELS,
    SAVED,
}

enum class CreateContentMode {
    POST,
    REEL,
    STORY,
}

data class UserSession(
    val userId: String,
    val username: String,
    val bio: String,
    val avatarUrl: String? = null,
    val sessionToken: String,
    val isPrivate: Boolean = false,
    val isDeveloper: Boolean = false,
)

data class ConnectedDevice(
    val sessionId: String,
    val deviceName: String,
    val deviceOs: String,
    val locationLabel: String,
    val createdAt: String,
    val lastActiveAt: String,
    val isCurrent: Boolean,
)

data class PublicProfile(
    val id: String,
    val username: String,
    val bio: String,
    val avatarUrl: String? = null,
    val createdAt: String,
    val isPrivate: Boolean = false,
    val isSuspended: Boolean = false,
)

data class FollowToggleResult(
    val isFollowing: Boolean,
    val isRequested: Boolean,
    val followerCount: Int,
)

data class ProfileDetails(
    val profile: PublicProfile,
    val posts: List<PostItem>,
    val savedPosts: List<PostItem> = emptyList(),
    val archivedPosts: List<PostItem> = emptyList(),
    val followerProfiles: List<PublicProfile> = emptyList(),
    val followingProfiles: List<PublicProfile> = emptyList(),
    val followerCount: Int,
    val followingCount: Int,
    val isFollowedByMe: Boolean,
    val isRequestedByMe: Boolean = false,
    val isBlockedByMe: Boolean,
)

data class PostMediaItem(
    val mediaType: MediaType,
    val mediaUrl: String,
    val thumbnailUrl: String? = null,
    val durationMs: Long = 0L,
    val aspectRatio: Float = 1f,
) {
    val isDirectStreamable: Boolean
        get() = mediaUrl.startsWith("https://", ignoreCase = true) ||
            mediaUrl.startsWith("http://", ignoreCase = true)
}

data class PostItem(
    val id: String,
    val userId: String,
    val authorUsername: String,
    val authorAvatarUrl: String? = null,
    val mediaType: MediaType,
    val mediaUrl: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val aspectRatio: Float,
    val caption: String,
    val location: String = "",
    val createdAt: String,
    val likeCount: Int,
    val commentCount: Int,
    val isLikedByMe: Boolean,
    val isSavedByMe: Boolean = false,
    val isArchived: Boolean = false,
    val isPrivate: Boolean = false,
    val authorIsPrivateAccount: Boolean = false,
    val mediaItems: List<PostMediaItem> = emptyList(),
    val autoDmRule: AutoDmRule? = null,
    val timeCapsule: TimeCapsuleConfig? = null,
) {
    val isDirectStreamable: Boolean
        get() = mediaUrl.startsWith("https://", ignoreCase = true) ||
            mediaUrl.startsWith("http://", ignoreCase = true)

    val effectiveMediaItems: List<PostMediaItem>
        get() = if (mediaItems.isNotEmpty()) {
            mediaItems
        } else {
            listOf(
                PostMediaItem(
                    mediaType = mediaType,
                    mediaUrl = mediaUrl,
                    thumbnailUrl = thumbnailUrl,
                    durationMs = durationMs,
                    aspectRatio = aspectRatio,
                ),
            )
        }

    val isCarousel: Boolean
        get() = effectiveMediaItems.size > 1

    val hasVideo: Boolean
        get() = mediaType == MediaType.VIDEO || effectiveMediaItems.any { it.mediaType == MediaType.VIDEO }

    val primaryVideoSlide: PostMediaItem?
        get() = effectiveMediaItems.firstOrNull { it.mediaType == MediaType.VIDEO }
}

data class CommentItem(
    val id: String,
    val postId: String,
    val userId: String,
    val authorUsername: String,
    val body: String,
    val createdAt: String,
)

data class StoryItem(
    val id: String,
    val userId: String,
    val username: String,
    val avatarUrl: String?,
    val mediaType: MediaType,
    val mediaUrl: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val caption: String,
    val createdAt: String,
    val expiresAt: String,
    val isViewed: Boolean,
    val viewCount: Int,
    val isCloseFriends: Boolean = false,
    val isPrivate: Boolean = false,
) {
    val isDirectStreamable: Boolean
        get() = mediaUrl.startsWith("https://", ignoreCase = true) ||
            mediaUrl.startsWith("http://", ignoreCase = true)
}

data class StoryGroup(
    val userId: String,
    val username: String,
    val avatarUrl: String?,
    val stories: List<StoryItem>,
) {
    val hasUnviewed: Boolean
        get() = stories.any { !it.isViewed }

    val hasCloseFriendsStory: Boolean
        get() = stories.any { it.isCloseFriends }
}

data class UserNote(
    val userId: String,
    val username: String,
    val avatarUrl: String?,
    val body: String,
    val createdAt: String,
    val expiresAt: String,
)

enum class DmMessageType(val wireValue: String) {
    TEXT("text"),
    IMAGE("image"),
    AUDIO("audio"),
    POST("post");

    companion object {
        fun fromWire(value: String?, hasSharedPost: Boolean = false): DmMessageType = when (value?.lowercase()) {
            "image" -> IMAGE
            "audio" -> AUDIO
            "post" -> POST
            else -> if (hasSharedPost) POST else TEXT
        }
    }
}

data class DmConversation(
    val partnerId: String,
    val partnerUsername: String,
    val partnerAvatarUrl: String?,
    val lastMessage: String,
    val lastMessageAt: String,
    val unreadCount: Int,
)

data class DmMessage(
    val id: String,
    val senderId: String,
    val senderUsername: String,
    val recipientId: String,
    val body: String,
    val sharedPostId: String?,
    val messageType: DmMessageType = DmMessageType.TEXT,
    val mediaUrl: String? = null,
    val audioDurationMs: Long = 0L,
    val replyToId: String? = null,
    val replyPreview: String? = null,
    val replySenderUsername: String? = null,
    val reaction: String? = null,
    val isRead: Boolean,
    val createdAt: String,
)

enum class NotificationType {
    LIKE,
    COMMENT,
    FOLLOW,
    FOLLOW_REQUEST;

    companion object {
        fun fromWire(value: String?): NotificationType = when (value?.lowercase()) {
            "comment" -> COMMENT
            "follow" -> FOLLOW
            "follow_request" -> FOLLOW_REQUEST
            else -> LIKE
        }
    }
}

data class ActivityNotification(
    val id: String,
    val recipientId: String = "",
    val actorId: String,
    val actorUsername: String,
    val actorAvatarUrl: String?,
    val type: NotificationType,
    val postId: String?,
    val postPreviewUrl: String?,
    val message: String,
    val isRead: Boolean,
    val createdAt: String,
)

data class NotificationDeepLink(
    val targetUserId: String,
    val postId: String?,
    val actorId: String?,
    val openActivity: Boolean,
    val callId: String? = null,
    val openMessages: Boolean = false,
    val dmPartnerId: String? = null,
    val dmPartnerUsername: String? = null,
)

enum class UploadStage {
    IDLE,
    EXTRACTING_THUMBNAIL,
    COMPRESSING,
    OPTIMIZING_WEB_FORMAT,
    UPLOADING_PRIMARY,
    UPLOADING_FALLBACK,
    PUBLISHING,
    DONE,
}

data class UploadProgress(
    val stage: UploadStage = UploadStage.IDLE,
    val percent: Int = 0,
    val statusMessage: String = "",
    val detailSubtitle: String? = null,
)

data class UploadResult(
    val url: String,
    val provider: UploadProvider,
    val storageProfileId: String? = null,
    val uploadedBytes: Long = 0L,
)

sealed interface AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>
    data class Error(val message: String, val isOffline: Boolean = false) : AppResult<Nothing>
}

enum class MediaTypePreference {
    AUTO,
    PHOTOS_ONLY,
    REELS_ONLY;

    companion object {
        fun fromWire(value: String?): MediaTypePreference = when (value?.uppercase()) {
            "PHOTOS_ONLY" -> PHOTOS_ONLY
            "REELS_ONLY" -> REELS_ONLY
            else -> AUTO
        }
    }
}

enum class AlgorithmPreset {
    BALANCED,
    CHRONOLOGICAL,
    CLOSE_FRIENDS_FIRST,
    VIRAL_TRENDING,
    PHOTO_JOURNAL;

    companion object {
        fun fromWire(value: String?): AlgorithmPreset = when (value?.uppercase()) {
            "CHRONOLOGICAL" -> CHRONOLOGICAL
            "CLOSE_FRIENDS_FIRST" -> CLOSE_FRIENDS_FIRST
            "VIRAL_TRENDING" -> VIRAL_TRENDING
            "PHOTO_JOURNAL" -> PHOTO_JOURNAL
            else -> BALANCED
        }
    }
}

data class AlgorithmPreferences(
    val recencyWeight: Float = 0.5f,
    val closeFriendsWeight: Float = 1.0f,
    val popularityWeight: Float = 0.4f,
    val localBuzzWeight: Float = 0.25f,
    val freshCreatorsWeight: Float = 0.25f,
    val dialPosition: Float = 0.0f, // 0.0=Chrono Friends, 1.0=Local Buzz, 2.0=Viral Heat, 3.0=Fresh Creators
    val mediaTypePreference: MediaTypePreference = MediaTypePreference.AUTO,
    val mediaTypeRatio: Float = 0.5f, // 0.0 = 100% Photos, 0.5 = Auto, 1.0 = 100% Reels
    val adaptiveLearningEnabled: Boolean = true,
    val preset: AlgorithmPreset = AlgorithmPreset.BALANCED,
)

data class AlgorithmTelemetry(
    val photoDwellSeconds: Long = 0L,
    val videoDwellSeconds: Long = 0L,
    val photoViewsCount: Int = 0,
    val videoViewsCount: Int = 0,
    val likesCount: Int = 0,
    val skipsCount: Int = 0,
    val topEngagedAuthors: List<String> = emptyList(),
) {
    val totalDwellSeconds: Long get() = photoDwellSeconds + videoDwellSeconds
    val photoAffinityPercent: Int get() {
        val total = photoDwellSeconds + videoDwellSeconds
        return if (total <= 0L) 50 else ((photoDwellSeconds.toDouble() / total.toDouble()) * 100).toInt()
    }
    val videoAffinityPercent: Int get() = 100 - photoAffinityPercent
}

data class DeveloperUserAccount(
    val id: String,
    val username: String,
    val bio: String,
    val avatarUrl: String?,
    val isPrivate: Boolean,
    val isSuspended: Boolean,
    val postCount: Int,
    val followerCount: Int,
    val createdAt: String,
)

data class DeveloperCommentItem(
    val id: String,
    val postId: String,
    val userId: String,
    val username: String,
    val body: String,
    val postCaption: String,
    val postAuthorUsername: String,
    val createdAt: String,
)

data class DeveloperReportItem(
    val id: String,
    val reporterId: String,
    val reporterUsername: String,
    val targetPostId: String?,
    val targetUserId: String?,
    val targetUsername: String,
    val reason: String,
    val createdAt: String,
)

data class GroupConversation(
    val groupId: String,
    val name: String,
    val avatarUrl: String?,
    val memberCount: Int,
    val lastMessage: String,
    val lastMessageAt: String,
    val unreadCount: Int,
    val isAdmin: Boolean,
)

data class GroupMember(
    val userId: String,
    val username: String,
    val avatarUrl: String?,
    val role: String,
    val joinedAt: String,
) {
    val isAdmin: Boolean get() = role.equals("admin", ignoreCase = true)
}

enum class GroupMessageType(val wireValue: String) {
    TEXT("text"),
    IMAGE("image"),
    AUDIO("audio"),
    SYSTEM("system");

    companion object {
        fun fromWire(value: String?): GroupMessageType = when (value?.lowercase()) {
            "image" -> IMAGE
            "audio" -> AUDIO
            "system" -> SYSTEM
            else -> TEXT
        }
    }
}

data class GroupMessage(
    val id: String,
    val groupId: String,
    val senderId: String,
    val senderUsername: String,
    val senderAvatarUrl: String?,
    val body: String,
    val messageType: GroupMessageType,
    val mediaUrl: String?,
    val audioDurationMs: Long,
    val replyToId: String?,
    val replyPreview: String?,
    val replySenderUsername: String?,
    val createdAt: String,
)

enum class CallType(val wireValue: String) {
    AUDIO("audio"),
    VIDEO("video");

    companion object {
        fun fromWire(value: String?): CallType =
            if (value.equals("video", ignoreCase = true)) VIDEO else AUDIO
    }
}

enum class CallScope(val wireValue: String) {
    DIRECT("direct"),
    GROUP("group");

    companion object {
        fun fromWire(value: String?): CallScope =
            if (value.equals("group", ignoreCase = true)) GROUP else DIRECT
    }
}

data class CallSessionInfo(
    val callId: String,
    val scope: CallScope,
    val callType: CallType,
    val callerId: String,
    val callerUsername: String,
    val callerAvatarUrl: String?,
    val groupId: String?,
    val groupName: String?,
    val status: String,
    val myState: String,
    val participantCount: Int,
    val createdAt: String,
) {
    val displayTitle: String
        get() = if (scope == CallScope.GROUP) groupName.orEmpty().ifBlank { "Group Call" } else "@$callerUsername"
}

data class CallParticipantInfo(
    val callStatus: String,
    val userId: String,
    val username: String,
    val avatarUrl: String?,
    val state: String,
)

data class CallSignalEvent(
    val id: Long,
    val senderId: String,
    val senderUsername: String,
    val targetId: String?,
    val signalType: String,
    val payload: String,
    val createdAt: String,
)

// ==========================================
// Founder Invite Passes & Username Scarcity
// ==========================================

enum class FounderInviteStatus {
    AVAILABLE,
    SENT,
    CLAIMED,
    ;

    companion object {
        fun fromWire(raw: String?): FounderInviteStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AVAILABLE
    }
}

data class FounderInviteCode(
    val code: String,
    val status: FounderInviteStatus = FounderInviteStatus.AVAILABLE,
    val createdAtMs: Long = 0L,
)

data class FounderPassState(
    val codes: List<FounderInviteCode> = emptyList(),
    val hasFounderRing: Boolean = false,
    val redeemedCode: String? = null,
    val queuedHandle: String? = null,
    val queuePosition: Int = 0,
) {
    val availableCount: Int get() = codes.count { it.status == FounderInviteStatus.AVAILABLE }
}

// ==========================================
// Offline QR / NFC Handshake Drops
// ==========================================

enum class HandshakeType(val wireValue: String) {
    PROFILE("profile"),
    CHAT("chat"),
    GROUP_DROP("group"),
    ;

    companion object {
        fun fromWire(raw: String?): HandshakeType = when (raw?.lowercase()) {
            "chat" -> CHAT
            "group", "group_drop", "drop" -> GROUP_DROP
            else -> PROFILE
        }
    }
}

data class HandshakePayload(
    val type: HandshakeType,
    val targetId: String,
    val label: String,
    val expiresAtMs: Long? = null,
    val publicKeyB64: String? = null,
) {
    val isExpired: Boolean
        get() = expiresAtMs != null && expiresAtMs > 0L && System.currentTimeMillis() > expiresAtMs
}

// ==========================================
// One-Tap Remix Style Recipes
// ==========================================

data class RemixStyleRecipe(
    val postId: String,
    val authorUsername: String,
    val filterPresetName: String = "ORIGINAL",
    val filterIntensity: Float = 1f,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val warmth: Float = 0f,
    val vignette: Float = 0f,
    val fade: Float = 0f,
    val aiPrompt: String = "",
    val aiStyleLabel: String = "",
    val createdAtMs: Long = 0L,
) {
    val displayStyleLabel: String
        get() = when {
            aiStyleLabel.isNotBlank() -> aiStyleLabel
            aiPrompt.isNotBlank() -> "AI Remix"
            filterPresetName != "ORIGINAL" -> filterPresetName.lowercase().replaceFirstChar { it.uppercase() }
            else -> "Studio Look"
        }
}

// ==========================================
// Live Co-Watch Reactions
// ==========================================

data class CoWatchReactionBurst(
    val id: String,
    val emoji: String,
    val senderUsername: String,
    val timestampMs: Long = System.currentTimeMillis(),
)




