package com.example.data

import com.squareup.moshi.Json
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

data class AuthRpcRequest(
    @Json(name = "p_username") val username: String,
    @Json(name = "p_pin_digest") val pinDigest: String,
    @Json(name = "p_device_name") val deviceName: String,
    @Json(name = "p_device_os") val deviceOs: String,
    @Json(name = "p_location_label") val locationLabel: String,
)

data class LegacyAuthRpcRequest(
    @Json(name = "p_username") val username: String,
    @Json(name = "p_pin_digest") val pinDigest: String,
)

data class AuthSessionDto(
    val id: String,
    val username: String,
    val bio: String? = "",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "session_token") val sessionToken: String,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "is_developer") val isDeveloper: Boolean? = false,
)

data class SessionOnlyRequest(
    @Json(name = "p_session_token") val sessionToken: String,
)

data class RegisterSessionDeviceRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_device_name") val deviceName: String,
    @Json(name = "p_device_os") val deviceOs: String,
    @Json(name = "p_location_label") val locationLabel: String,
)

data class ConnectedDeviceDto(
    @Json(name = "session_id") val sessionId: String,
    @Json(name = "device_name") val deviceName: String? = "Android Device",
    @Json(name = "device_os") val deviceOs: String? = "Android",
    @Json(name = "location_label") val locationLabel: String? = "Unknown location",
    @Json(name = "created_at") val createdAt: String? = "",
    @Json(name = "last_active_at") val lastActiveAt: String? = "",
    @Json(name = "is_current") val isCurrent: Boolean? = false,
)

data class RevokeSessionRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_session_id") val sessionId: String,
)

data class ChangePinRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_new_pin_digest") val newPinDigest: String,
)

data class UpdateBioRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_bio") val bio: String,
)

data class UpdateAvatarRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_avatar_url") val avatarUrl: String,
)

data class UpdateUsernameRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_username") val username: String,
)

data class PostMediaItemDto(
    @Json(name = "media_type") val mediaType: String = "image",
    @Json(name = "media_url") val mediaUrl: String = "",
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    @Json(name = "duration_ms") val durationMs: Long? = 0L,
    @Json(name = "aspect_ratio") val aspectRatio: Float? = 1f,
)

data class CreatePostRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_media_type") val mediaType: String,
    @Json(name = "p_media_url") val mediaUrl: String,
    @Json(name = "p_thumbnail_url") val thumbnailUrl: String?,
    @Json(name = "p_duration_ms") val durationMs: Long,
    @Json(name = "p_aspect_ratio") val aspectRatio: Float,
    @Json(name = "p_caption") val caption: String,
    @Json(name = "p_location") val location: String = "",
    @Json(name = "p_is_private") val isPrivate: Boolean = false,
    @Json(name = "p_media_items") val mediaItems: List<PostMediaItemDto> = emptyList(),
)

data class LegacyCreatePostWithPrivateRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_media_type") val mediaType: String,
    @Json(name = "p_media_url") val mediaUrl: String,
    @Json(name = "p_thumbnail_url") val thumbnailUrl: String?,
    @Json(name = "p_duration_ms") val durationMs: Long,
    @Json(name = "p_aspect_ratio") val aspectRatio: Float,
    @Json(name = "p_caption") val caption: String,
    @Json(name = "p_location") val location: String = "",
    @Json(name = "p_is_private") val isPrivate: Boolean = false,
)

data class LegacyCreatePostRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_media_type") val mediaType: String,
    @Json(name = "p_media_url") val mediaUrl: String,
    @Json(name = "p_thumbnail_url") val thumbnailUrl: String?,
    @Json(name = "p_duration_ms") val durationMs: Long,
    @Json(name = "p_aspect_ratio") val aspectRatio: Float,
    @Json(name = "p_caption") val caption: String,
    @Json(name = "p_location") val location: String = "",
)

data class UpdatePostRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_post_id") val postId: String,
    @Json(name = "p_caption") val caption: String,
    @Json(name = "p_location") val location: String = "",
)

data class DeletePostRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_post_id") val postId: String,
)

data class ToggleLikeRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_post_id") val postId: String,
)

data class ToggleLikeResponseDto(
    @Json(name = "is_liked") val isLiked: Boolean,
    @Json(name = "like_count") val likeCount: Long,
)

data class AddCommentRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_post_id") val postId: String,
    @Json(name = "p_body") val body: String,
)

data class DeleteCommentRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_comment_id") val commentId: String,
)

data class ToggleSavePostRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_post_id") val postId: String,
)

data class SavedPostIdDto(
    @Json(name = "post_id") val postId: String,
    @Json(name = "created_at") val createdAt: String? = null,
)

data class CreateStoryRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_media_type") val mediaType: String,
    @Json(name = "p_media_url") val mediaUrl: String,
    @Json(name = "p_thumbnail_url") val thumbnailUrl: String?,
    @Json(name = "p_duration_ms") val durationMs: Long,
    @Json(name = "p_caption") val caption: String,
    @Json(name = "p_is_close_friends") val isCloseFriends: Boolean = false,
    @Json(name = "p_is_private") val isPrivate: Boolean = false,
)

data class LegacyCreateStoryRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_media_type") val mediaType: String,
    @Json(name = "p_media_url") val mediaUrl: String,
    @Json(name = "p_thumbnail_url") val thumbnailUrl: String?,
    @Json(name = "p_duration_ms") val durationMs: Long,
    @Json(name = "p_caption") val caption: String,
    @Json(name = "p_is_close_friends") val isCloseFriends: Boolean = false,
)

data class StoryIdRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_story_id") val storyId: String,
)

data class StoryDto(
    val id: String,
    @Json(name = "user_id") val userId: String,
    val username: String,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "media_type") val mediaType: String,
    @Json(name = "media_url") val mediaUrl: String,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    @Json(name = "duration_ms") val durationMs: Long? = 5000L,
    val caption: String? = "",
    @Json(name = "created_at") val createdAt: String? = "",
    @Json(name = "expires_at") val expiresAt: String? = "",
    @Json(name = "is_viewed") val isViewed: Boolean? = false,
    @Json(name = "view_count") val viewCount: Long? = 0L,
    @Json(name = "is_close_friends") val isCloseFriends: Boolean? = false,
    @Json(name = "is_private") val isPrivate: Boolean? = false,
)

data class SendDmRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_recipient_id") val recipientId: String,
    @Json(name = "p_body") val body: String = "",
    @Json(name = "p_shared_post_id") val sharedPostId: String? = null,
    @Json(name = "p_message_type") val messageType: String = "text",
    @Json(name = "p_media_url") val mediaUrl: String? = null,
    @Json(name = "p_audio_duration_ms") val audioDurationMs: Long = 0L,
    @Json(name = "p_reply_to_id") val replyToId: String? = null,
)

data class GetDmMessagesRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_partner_id") val partnerId: String,
)

data class ReactToDmRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_message_id") val messageId: String,
    @Json(name = "p_reaction") val reaction: String? = null,
)

data class UnsendDmRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_message_id") val messageId: String,
)

data class UpsertNoteRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_body") val body: String,
)

data class RegisterFcmTokenRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_fcm_token") val fcmToken: String,
    @Json(name = "p_device_id") val deviceId: String,
    @Json(name = "p_platform") val platform: String = "android",
)

data class UserNoteDto(
    @Json(name = "user_id") val userId: String = "",
    val username: String = "",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    val body: String? = "",
    @Json(name = "created_at") val createdAt: String? = "",
    @Json(name = "expires_at") val expiresAt: String? = "",
)

data class DmConversationDto(
    @Json(name = "partner_id") val partnerId: String = "",
    @Json(name = "partner_username") val partnerUsername: String? = null,
    @Json(name = "username") val usernameFallback: String? = null,
    @Json(name = "partner_avatar_url") val partnerAvatarUrl: String? = null,
    @Json(name = "avatar_url") val avatarUrlFallback: String? = null,
    @Json(name = "last_message") val lastMessage: String? = "",
    @Json(name = "last_message_at") val lastMessageAt: String? = "",
    @Json(name = "unread_count") val unreadCount: Long? = 0L,
) {
    val effectivePartnerUsername: String
        get() = partnerUsername?.takeIf { it.isNotBlank() }
            ?: usernameFallback?.takeIf { it.isNotBlank() }
            ?: "user"

    val effectivePartnerAvatarUrl: String?
        get() = partnerAvatarUrl?.takeIf { it.isNotBlank() }
            ?: avatarUrlFallback?.takeIf { it.isNotBlank() }
}

data class DmMessageDto(
    val id: String = "",
    @Json(name = "sender_id") val senderId: String = "",
    @Json(name = "sender_username") val senderUsername: String? = null,
    @Json(name = "username") val usernameFallback: String? = null,
    @Json(name = "recipient_id") val recipientId: String = "",
    val body: String? = "",
    @Json(name = "shared_post_id") val sharedPostId: String? = null,
    @Json(name = "message_type") val messageType: String? = "text",
    @Json(name = "media_url") val mediaUrl: String? = null,
    @Json(name = "audio_duration_ms") val audioDurationMs: Long? = 0L,
    @Json(name = "reply_to_id") val replyToId: String? = null,
    @Json(name = "reply_preview") val replyPreview: String? = null,
    @Json(name = "reply_sender_username") val replySenderUsername: String? = null,
    val reaction: String? = null,
    @Json(name = "is_read") val isRead: Boolean? = false,
    @Json(name = "created_at") val createdAt: String? = "",
) {
    val effectiveSenderUsername: String
        get() = senderUsername?.takeIf { it.isNotBlank() }
            ?: usernameFallback?.takeIf { it.isNotBlank() }
            ?: "user"
}

data class NotificationDto(
    val id: String,
    @Json(name = "recipient_id") val recipientId: String? = null,
    @Json(name = "actor_id") val actorId: String,
    @Json(name = "actor_username") val actorUsername: String,
    @Json(name = "actor_avatar_url") val actorAvatarUrl: String? = null,
    val type: String,
    @Json(name = "post_id") val postId: String? = null,
    @Json(name = "post_preview_url") val postPreviewUrl: String? = null,
    val message: String? = "",
    @Json(name = "is_read") val isRead: Boolean? = false,
    @Json(name = "created_at") val createdAt: String? = "",
)

data class ToggleFollowRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_target_user_id") val targetUserId: String,
)

data class ToggleFollowResponseDto(
    @Json(name = "is_following") val isFollowing: Boolean,
    @Json(name = "is_requested") val isRequested: Boolean? = false,
    @Json(name = "follower_count") val followerCount: Long,
)

data class SetPrivacyRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_is_private") val isPrivate: Boolean,
)

data class RespondFollowRequestBody(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_requester_id") val requesterId: String,
    @Json(name = "p_approve") val approve: Boolean,
)

data class SentFollowRequestIdDto(
    @Json(name = "target_id") val targetId: String,
)

data class ToggleCloseFriendRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_friend_id") val friendId: String,
)

data class SetPostArchivedRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_post_id") val postId: String,
    @Json(name = "p_archived") val archived: Boolean,
)

data class VisibleFeedRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_limit") val limit: Int = 80,
)

data class VisibleUserPostsRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_target_user_id") val targetUserId: String,
)

data class BlockUserRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_blocked_user_id") val blockedUserId: String,
)

data class ReportContentRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_target_post_id") val targetPostId: String?,
    @Json(name = "p_target_user_id") val targetUserId: String?,
    @Json(name = "p_reason") val reason: String,
)

data class SearchProfilesRequest(
    @Json(name = "p_query") val query: String,
    @Json(name = "p_session_token") val sessionToken: String?,
)

data class GetStorageProfilesRequest(
    @Json(name = "p_media_scope") val mediaScope: String = "all",
)

data class StorageProfileDto(
    val id: String,
    val label: String = "",
    val provider: String = "",
    @Json(name = "endpoint_url") val endpointUrl: String? = "",
    @Json(name = "upload_preset") val uploadPreset: String? = "",
    @Json(name = "public_key") val publicKey: String? = "",
    @Json(name = "media_scope") val mediaScope: String? = "all",
    val priority: Int? = 100,
)

data class ReportStorageUsageRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_profile_id") val profileId: String,
    @Json(name = "p_bytes") val bytes: Long,
)

data class MarkStorageFullRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_profile_id") val profileId: String,
    @Json(name = "p_error") val error: String = "",
)

data class PublicProfileDto(
    val id: String,
    val username: String,
    val bio: String? = "",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "created_at") val createdAt: String? = "",
    @Json(name = "is_private") val isPrivate: Boolean? = false,
    @Json(name = "is_suspended") val isSuspended: Boolean? = false,
)

data class ClaimDeveloperRequest(
    @Json(name = "p_pin_digest") val pinDigest: String,
    @Json(name = "p_device_id") val deviceId: String,
    @Json(name = "p_device_name") val deviceName: String,
    @Json(name = "p_device_os") val deviceOs: String,
    @Json(name = "p_location_label") val locationLabel: String,
)

data class LoginDeveloperRequest(
    @Json(name = "p_username") val username: String,
    @Json(name = "p_pin_digest") val pinDigest: String,
    @Json(name = "p_device_id") val deviceId: String,
    @Json(name = "p_device_name") val deviceName: String,
    @Json(name = "p_device_os") val deviceOs: String,
    @Json(name = "p_location_label") val locationLabel: String,
)

data class DevUserAccountDto(
    val id: String,
    val username: String,
    val bio: String? = "",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "is_private") val isPrivate: Boolean? = false,
    @Json(name = "is_suspended") val isSuspended: Boolean? = false,
    @Json(name = "post_count") val postCount: Long? = 0L,
    @Json(name = "follower_count") val followerCount: Long? = 0L,
    @Json(name = "created_at") val createdAt: String? = "",
)

data class DevCommentDto(
    val id: String,
    @Json(name = "post_id") val postId: String,
    @Json(name = "user_id") val userId: String,
    val username: String,
    val body: String,
    @Json(name = "post_caption") val postCaption: String? = "",
    @Json(name = "post_author_username") val postAuthorUsername: String? = "",
    @Json(name = "created_at") val createdAt: String? = "",
)

data class DevReportDto(
    val id: String,
    @Json(name = "reporter_id") val reporterId: String,
    @Json(name = "reporter_username") val reporterUsername: String? = "user",
    @Json(name = "target_post_id") val targetPostId: String? = null,
    @Json(name = "target_user_id") val targetUserId: String? = null,
    @Json(name = "target_username") val targetUsername: String? = "",
    val reason: String? = "",
    @Json(name = "created_at") val createdAt: String? = "",
)

data class DevSuspendUserRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_target_user_id") val targetUserId: String,
    @Json(name = "p_suspended") val suspended: Boolean,
)

data class DevDeleteUserRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_target_user_id") val targetUserId: String,
)

data class PostDto(
    val id: String,
    @Json(name = "user_id") val userId: String,
    val username: String,
    @Json(name = "media_type") val mediaType: String,
    @Json(name = "media_url") val mediaUrl: String,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    @Json(name = "duration_ms") val durationMs: Long? = 0L,
    @Json(name = "aspect_ratio") val aspectRatio: Float? = 1f,
    val caption: String? = "",
    val location: String? = "",
    @Json(name = "created_at") val createdAt: String? = "",
    @Json(name = "is_archived") val isArchived: Boolean? = false,
    @Json(name = "is_private") val isPrivate: Boolean? = false,
    @Json(name = "media_items") val mediaItems: List<PostMediaItemDto>? = null,
    @Json(name = "auto_dm_rule") val autoDmRuleJson: String? = null,
    @Json(name = "time_capsule") val timeCapsuleJson: String? = null,
)

data class CreateGroupChatRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_name") val name: String,
    @Json(name = "p_member_ids") val memberIds: List<String>,
)

data class GroupIdRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_group_id") val groupId: String,
)

data class SendGroupMessageRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_group_id") val groupId: String,
    @Json(name = "p_body") val body: String = "",
    @Json(name = "p_message_type") val messageType: String = "text",
    @Json(name = "p_media_url") val mediaUrl: String? = null,
    @Json(name = "p_audio_duration_ms") val audioDurationMs: Long = 0L,
    @Json(name = "p_reply_to_id") val replyToId: String? = null,
)

data class RenameGroupRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_group_id") val groupId: String,
    @Json(name = "p_name") val name: String,
)

data class AddGroupMembersRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_group_id") val groupId: String,
    @Json(name = "p_member_ids") val memberIds: List<String>,
)

data class RemoveGroupMemberRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_group_id") val groupId: String,
    @Json(name = "p_target_user_id") val targetUserId: String,
)

data class GroupConversationDto(
    @Json(name = "group_id") val groupId: String = "",
    val name: String = "",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "member_count") val memberCount: Long? = 1L,
    @Json(name = "last_message") val lastMessage: String? = "",
    @Json(name = "last_message_at") val lastMessageAt: String? = "",
    @Json(name = "unread_count") val unreadCount: Long? = 0L,
    @Json(name = "is_admin") val isAdmin: Boolean? = false,
)

data class GroupMemberDto(
    @Json(name = "user_id") val userId: String = "",
    val username: String = "",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    val role: String? = "member",
    @Json(name = "joined_at") val joinedAt: String? = "",
)

data class GroupMessageDto(
    val id: String = "",
    @Json(name = "group_id") val groupId: String = "",
    @Json(name = "sender_id") val senderId: String = "",
    @Json(name = "sender_username") val senderUsername: String? = "user",
    @Json(name = "sender_avatar_url") val senderAvatarUrl: String? = null,
    val body: String? = "",
    @Json(name = "message_type") val messageType: String? = "text",
    @Json(name = "media_url") val mediaUrl: String? = null,
    @Json(name = "audio_duration_ms") val audioDurationMs: Long? = 0L,
    @Json(name = "reply_to_id") val replyToId: String? = null,
    @Json(name = "reply_preview") val replyPreview: String? = null,
    @Json(name = "reply_sender_username") val replySenderUsername: String? = null,
    @Json(name = "created_at") val createdAt: String? = "",
)

data class StartCallSessionRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_scope") val scope: String,
    @Json(name = "p_call_type") val callType: String,
    @Json(name = "p_recipient_id") val recipientId: String? = null,
    @Json(name = "p_group_id") val groupId: String? = null,
)

data class RespondToCallRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_call_id") val callId: String,
    @Json(name = "p_accept") val accept: Boolean,
)

data class CallIdRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_call_id") val callId: String,
)

data class SendCallSignalRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_call_id") val callId: String,
    @Json(name = "p_target_id") val targetId: String? = null,
    @Json(name = "p_signal_type") val signalType: String,
    @Json(name = "p_payload") val payload: String,
)

data class PollCallSignalsRequest(
    @Json(name = "p_session_token") val sessionToken: String,
    @Json(name = "p_call_id") val callId: String,
    @Json(name = "p_after_id") val afterId: Long = 0L,
)

data class CallSessionDto(
    @Json(name = "call_id") val callId: String = "",
    val scope: String? = "direct",
    @Json(name = "call_type") val callType: String? = "audio",
    @Json(name = "caller_id") val callerId: String = "",
    @Json(name = "caller_username") val callerUsername: String? = "user",
    @Json(name = "caller_avatar_url") val callerAvatarUrl: String? = null,
    @Json(name = "group_id") val groupId: String? = null,
    @Json(name = "group_name") val groupName: String? = null,
    val status: String? = "ringing",
    @Json(name = "my_state") val myState: String? = "ringing",
    @Json(name = "participant_count") val participantCount: Long? = 1L,
    @Json(name = "created_at") val createdAt: String? = "",
)

data class CallParticipantDto(
    @Json(name = "call_status") val callStatus: String? = "active",
    @Json(name = "user_id") val userId: String = "",
    val username: String? = "user",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    val state: String? = "ringing",
)

data class CallSignalDto(
    val id: Long = 0L,
    @Json(name = "sender_id") val senderId: String = "",
    @Json(name = "sender_username") val senderUsername: String? = "user",
    @Json(name = "target_id") val targetId: String? = null,
    @Json(name = "signal_type") val signalType: String = "",
    val payload: String? = "{}",
    @Json(name = "created_at") val createdAt: String? = "",
)

data class LikeRowDto(
    @Json(name = "post_id") val postId: String,
    @Json(name = "user_id") val userId: String,
)

data class CommentIdRowDto(
    val id: String,
    @Json(name = "post_id") val postId: String,
)

data class CommentDto(
    val id: String,
    @Json(name = "post_id") val postId: String,
    @Json(name = "user_id") val userId: String,
    val username: String,
    val body: String,
    @Json(name = "created_at") val createdAt: String? = "",
)

data class FollowRowDto(
    @Json(name = "follower_id") val followerId: String,
    @Json(name = "following_id") val followingId: String,
)

interface SupabaseApi {
    @POST("rest/v1/rpc/claim_username")
    suspend fun claimUsername(@Body body: AuthRpcRequest): Response<List<AuthSessionDto>>

    @POST("rest/v1/rpc/claim_username")
    suspend fun claimUsernameLegacy(@Body body: LegacyAuthRpcRequest): Response<List<AuthSessionDto>>

    @POST("rest/v1/rpc/login_username")
    suspend fun loginUsername(@Body body: AuthRpcRequest): Response<List<AuthSessionDto>>

    @POST("rest/v1/rpc/login_username")
    suspend fun loginUsernameLegacy(@Body body: LegacyAuthRpcRequest): Response<List<AuthSessionDto>>

    @POST("rest/v1/rpc/logout_session")
    suspend fun logoutSession(@Body body: SessionOnlyRequest): Response<Unit>

    @POST("rest/v1/rpc/register_session_device")
    suspend fun registerSessionDevice(@Body body: RegisterSessionDeviceRequest): Response<Boolean>

    @POST("rest/v1/rpc/get_connected_devices")
    suspend fun getConnectedDevices(@Body body: SessionOnlyRequest): Response<List<ConnectedDeviceDto>>

    @POST("rest/v1/rpc/revoke_user_session")
    suspend fun revokeUserSession(@Body body: RevokeSessionRequest): Response<Boolean>

    @POST("rest/v1/rpc/revoke_other_sessions")
    suspend fun revokeOtherSessions(@Body body: SessionOnlyRequest): Response<Int>

    @POST("rest/v1/rpc/change_own_pin")
    suspend fun changeOwnPin(@Body body: ChangePinRequest): Response<Boolean>

    @POST("rest/v1/rpc/delete_own_account")
    suspend fun deleteOwnAccount(@Body body: SessionOnlyRequest): Response<Boolean>

    @POST("rest/v1/rpc/update_own_bio")
    suspend fun updateOwnBio(@Body body: UpdateBioRequest): Response<String>

    @POST("rest/v1/rpc/update_own_avatar")
    suspend fun updateOwnAvatar(@Body body: UpdateAvatarRequest): Response<String>

    @POST("rest/v1/rpc/update_own_username")
    suspend fun updateOwnUsername(@Body body: UpdateUsernameRequest): Response<String>

    @POST("rest/v1/rpc/create_user_post")
    suspend fun createPost(@Body body: CreatePostRequest): Response<PostDto>

    @POST("rest/v1/rpc/create_user_post")
    suspend fun createPostLegacyWithPrivate(@Body body: LegacyCreatePostWithPrivateRequest): Response<PostDto>

    @POST("rest/v1/rpc/create_user_post")
    suspend fun createPostLegacy(@Body body: LegacyCreatePostRequest): Response<PostDto>

    @POST("rest/v1/rpc/get_visible_post_by_id")
    suspend fun getVisiblePostById(@Body body: DeletePostRequest): Response<List<PostDto>>

    @POST("rest/v1/rpc/update_own_post")
    suspend fun updateOwnPost(@Body body: UpdatePostRequest): Response<PostDto>

    @POST("rest/v1/rpc/delete_own_post")
    suspend fun deleteOwnPost(@Body body: DeletePostRequest): Response<Boolean>

    @POST("rest/v1/rpc/toggle_post_like")
    suspend fun togglePostLike(@Body body: ToggleLikeRequest): Response<List<ToggleLikeResponseDto>>

    @POST("rest/v1/rpc/add_post_comment")
    suspend fun addPostComment(@Body body: AddCommentRequest): Response<CommentDto>

    @POST("rest/v1/rpc/delete_own_comment")
    suspend fun deleteOwnComment(@Body body: DeleteCommentRequest): Response<Boolean>

    @POST("rest/v1/rpc/toggle_save_post")
    suspend fun toggleSavePost(@Body body: ToggleSavePostRequest): Response<Boolean>

    @POST("rest/v1/rpc/get_my_saved_post_ids")
    suspend fun getMySavedPostIds(@Body body: SessionOnlyRequest): Response<List<SavedPostIdDto>>

    @POST("rest/v1/rpc/create_story")
    suspend fun createStory(@Body body: CreateStoryRequest): Response<StoryDto>

    @POST("rest/v1/rpc/create_story")
    suspend fun createStoryLegacy(@Body body: LegacyCreateStoryRequest): Response<StoryDto>

    @POST("rest/v1/rpc/get_active_stories")
    suspend fun getActiveStories(@Body body: SessionOnlyRequest): Response<List<StoryDto>>

    @POST("rest/v1/rpc/mark_story_viewed")
    suspend fun markStoryViewed(@Body body: StoryIdRequest): Response<Boolean>

    @POST("rest/v1/rpc/delete_own_story")
    suspend fun deleteOwnStory(@Body body: StoryIdRequest): Response<Boolean>

    @POST("rest/v1/rpc/send_direct_message")
    suspend fun sendDirectMessage(@Body body: SendDmRequest): Response<List<DmMessageDto>>

    @POST("rest/v1/rpc/get_dm_conversations")
    suspend fun getDmConversations(@Body body: SessionOnlyRequest): Response<List<DmConversationDto>>

    @POST("rest/v1/rpc/get_dm_messages")
    suspend fun getDmMessages(@Body body: GetDmMessagesRequest): Response<List<DmMessageDto>>

    @POST("rest/v1/rpc/react_to_dm")
    suspend fun reactToDm(@Body body: ReactToDmRequest): Response<String>

    @POST("rest/v1/rpc/unsend_dm")
    suspend fun unsendDm(@Body body: UnsendDmRequest): Response<Boolean>

    @POST("rest/v1/rpc/upsert_user_note")
    suspend fun upsertUserNote(@Body body: UpsertNoteRequest): Response<Boolean>

    @POST("rest/v1/rpc/get_active_notes")
    suspend fun getActiveNotes(@Body body: SessionOnlyRequest): Response<List<UserNoteDto>>

    @POST("rest/v1/rpc/get_my_notifications")
    suspend fun getMyNotifications(@Body body: SessionOnlyRequest): Response<List<NotificationDto>>

    @POST("rest/v1/rpc/mark_notifications_read")
    suspend fun markNotificationsRead(@Body body: SessionOnlyRequest): Response<Boolean>

    @POST("rest/v1/rpc/toggle_follow_user")
    suspend fun toggleFollowUser(@Body body: ToggleFollowRequest): Response<List<ToggleFollowResponseDto>>

    @POST("rest/v1/rpc/set_account_privacy")
    suspend fun setAccountPrivacy(@Body body: SetPrivacyRequest): Response<Boolean>

    @POST("rest/v1/rpc/get_pending_follow_requests")
    suspend fun getPendingFollowRequests(@Body body: SessionOnlyRequest): Response<List<PublicProfileDto>>

    @POST("rest/v1/rpc/get_my_sent_follow_request_ids")
    suspend fun getMySentFollowRequestIds(@Body body: SessionOnlyRequest): Response<List<SentFollowRequestIdDto>>

    @POST("rest/v1/rpc/respond_follow_request")
    suspend fun respondFollowRequest(@Body body: RespondFollowRequestBody): Response<Boolean>

    @POST("rest/v1/rpc/toggle_close_friend")
    suspend fun toggleCloseFriend(@Body body: ToggleCloseFriendRequest): Response<Boolean>

    @POST("rest/v1/rpc/get_my_close_friends")
    suspend fun getMyCloseFriends(@Body body: SessionOnlyRequest): Response<List<PublicProfileDto>>

    @POST("rest/v1/rpc/set_post_archived")
    suspend fun setPostArchived(@Body body: SetPostArchivedRequest): Response<Boolean>

    @POST("rest/v1/rpc/get_my_archived_posts")
    suspend fun getMyArchivedPosts(@Body body: SessionOnlyRequest): Response<List<PostDto>>

    @POST("rest/v1/rpc/get_visible_feed_posts")
    suspend fun getVisibleFeedPosts(@Body body: VisibleFeedRequest): Response<List<PostDto>>

    @POST("rest/v1/rpc/get_discover_posts")
    suspend fun getDiscoverPosts(@Body body: VisibleFeedRequest): Response<List<PostDto>>

    @POST("rest/v1/rpc/get_explore_trending_posts")
    suspend fun getExploreTrendingPosts(@Body body: VisibleFeedRequest): Response<List<PostDto>>

    @POST("rest/v1/rpc/get_visible_user_posts")
    suspend fun getVisibleUserPosts(@Body body: VisibleUserPostsRequest): Response<List<PostDto>>

    @POST("rest/v1/rpc/block_target_user")
    suspend fun blockUser(@Body body: BlockUserRequest): Response<Boolean>

    @POST("rest/v1/rpc/unblock_target_user")
    suspend fun unblockUser(@Body body: BlockUserRequest): Response<Boolean>

    @POST("rest/v1/rpc/get_my_blocked_users")
    suspend fun getMyBlockedUsers(@Body body: SessionOnlyRequest): Response<List<PublicProfileDto>>

    @POST("rest/v1/rpc/report_content")
    suspend fun reportContent(@Body body: ReportContentRequest): Response<Boolean>

    @POST("rest/v1/rpc/search_profiles")
    suspend fun searchProfiles(@Body body: SearchProfilesRequest): Response<List<PublicProfileDto>>

    @POST("rest/v1/rpc/get_active_storage_profiles")
    suspend fun getActiveStorageProfiles(@Body body: GetStorageProfilesRequest): Response<List<StorageProfileDto>>

    @POST("rest/v1/rpc/report_storage_profile_usage")
    suspend fun reportStorageProfileUsage(@Body body: ReportStorageUsageRequest): Response<Boolean>

    @POST("rest/v1/rpc/mark_storage_profile_full")
    suspend fun markStorageProfileFull(@Body body: MarkStorageFullRequest): Response<Boolean>

    @POST("rest/v1/rpc/get_developer_claim_status")
    suspend fun getDeveloperClaimStatus(@Body body: Map<String, String> = emptyMap()): Response<Boolean>

    @POST("rest/v1/rpc/claim_developer_account")
    suspend fun claimDeveloperAccount(@Body body: ClaimDeveloperRequest): Response<List<AuthSessionDto>>

    @POST("rest/v1/rpc/login_developer_account")
    suspend fun loginDeveloperAccount(@Body body: LoginDeveloperRequest): Response<List<AuthSessionDto>>

    @POST("rest/v1/rpc/dev_get_all_users")
    suspend fun devGetAllUsers(@Body body: SessionOnlyRequest): Response<List<DevUserAccountDto>>

    @POST("rest/v1/rpc/dev_get_recent_comments")
    suspend fun devGetRecentComments(@Body body: VisibleFeedRequest): Response<List<DevCommentDto>>

    @POST("rest/v1/rpc/dev_get_reports")
    suspend fun devGetReports(@Body body: SessionOnlyRequest): Response<List<DevReportDto>>

    @POST("rest/v1/rpc/dev_set_user_suspended")
    suspend fun devSetUserSuspended(@Body body: DevSuspendUserRequest): Response<Boolean>

    @POST("rest/v1/rpc/dev_delete_user_account")
    suspend fun devDeleteUserAccount(@Body body: DevDeleteUserRequest): Response<Boolean>

    @POST("rest/v1/rpc/create_group_chat")
    suspend fun createGroupChat(@Body body: CreateGroupChatRequest): Response<List<GroupConversationDto>>

    @POST("rest/v1/rpc/get_group_conversations")
    suspend fun getGroupConversations(@Body body: SessionOnlyRequest): Response<List<GroupConversationDto>>

    @POST("rest/v1/rpc/get_group_messages")
    suspend fun getGroupMessages(@Body body: GroupIdRequest): Response<List<GroupMessageDto>>

    @POST("rest/v1/rpc/send_group_message")
    suspend fun sendGroupMessage(@Body body: SendGroupMessageRequest): Response<List<GroupMessageDto>>

    @POST("rest/v1/rpc/unsend_group_message")
    suspend fun unsendGroupMessage(@Body body: UnsendDmRequest): Response<Boolean>

    @POST("rest/v1/rpc/get_group_members")
    suspend fun getGroupMembers(@Body body: GroupIdRequest): Response<List<GroupMemberDto>>

    @POST("rest/v1/rpc/rename_group_chat")
    suspend fun renameGroupChat(@Body body: RenameGroupRequest): Response<String>

    @POST("rest/v1/rpc/add_group_members")
    suspend fun addGroupMembers(@Body body: AddGroupMembersRequest): Response<Int>

    @POST("rest/v1/rpc/remove_group_member")
    suspend fun removeGroupMember(@Body body: RemoveGroupMemberRequest): Response<Boolean>

    @POST("rest/v1/rpc/leave_group_chat")
    suspend fun leaveGroupChat(@Body body: GroupIdRequest): Response<Boolean>

    @POST("rest/v1/rpc/start_call_session")
    suspend fun startCallSession(@Body body: StartCallSessionRequest): Response<List<CallSessionDto>>

    @POST("rest/v1/rpc/get_incoming_and_active_calls")
    suspend fun getIncomingAndActiveCalls(@Body body: SessionOnlyRequest): Response<List<CallSessionDto>>

    @POST("rest/v1/rpc/respond_to_call")
    suspend fun respondToCall(@Body body: RespondToCallRequest): Response<Boolean>

    @POST("rest/v1/rpc/end_or_leave_call")
    suspend fun endOrLeaveCall(@Body body: CallIdRequest): Response<Boolean>

    @POST("rest/v1/rpc/send_call_signal")
    suspend fun sendCallSignal(@Body body: SendCallSignalRequest): Response<Long>

    @POST("rest/v1/rpc/poll_call_signals")
    suspend fun pollCallSignals(@Body body: PollCallSignalsRequest): Response<List<CallSignalDto>>

    @POST("rest/v1/rpc/get_call_state")
    suspend fun getCallState(@Body body: CallIdRequest): Response<List<CallParticipantDto>>

    @GET("rest/v1/posts")
    suspend fun getPosts(
        @Query("select") select: String = "*",
        @Query("order") order: String = "created_at.desc",
        @Query("limit") limit: Int = 80,
    ): Response<List<PostDto>>

    @GET("rest/v1/posts")
    suspend fun getPostsByIds(
        @Query("id") idsFilter: String,
        @Query("select") select: String = "*",
        @Query("order") order: String = "created_at.desc",
    ): Response<List<PostDto>>

    @GET("rest/v1/posts")
    suspend fun getPostsByUser(
        @Query("user_id") userIdFilter: String,
        @Query("select") select: String = "*",
        @Query("order") order: String = "created_at.desc",
    ): Response<List<PostDto>>

    @GET("rest/v1/posts")
    suspend fun getPostById(
        @Query("id") idFilter: String,
        @Query("select") select: String = "*",
        @Query("limit") limit: Int = 1,
    ): Response<List<PostDto>>

    @GET("rest/v1/likes")
    suspend fun getLikesForPosts(
        @Query("post_id") postIdsFilter: String,
        @Query("select") select: String = "post_id,user_id",
    ): Response<List<LikeRowDto>>

    @GET("rest/v1/comments")
    suspend fun getCommentCountsForPosts(
        @Query("post_id") postIdsFilter: String,
        @Query("select") select: String = "id,post_id",
    ): Response<List<CommentIdRowDto>>

    @GET("rest/v1/comments")
    suspend fun getCommentsForPost(
        @Query("post_id") postIdFilter: String,
        @Query("select") select: String = "*",
        @Query("order") order: String = "created_at.asc",
    ): Response<List<CommentDto>>

    @GET("rest/v1/public_profiles")
    suspend fun getPublicProfileById(
        @Query("id") idFilter: String,
        @Query("select") select: String = "*",
        @Query("limit") limit: Int = 1,
    ): Response<List<PublicProfileDto>>

    @GET("rest/v1/public_profiles")
    suspend fun getPublicProfilesByIds(
        @Query("id") idsFilter: String,
        @Query("select") select: String = "*",
    ): Response<List<PublicProfileDto>>

    @GET("rest/v1/follows")
    suspend fun getFollowers(
        @Query("following_id") followingFilter: String,
        @Query("select") select: String = "follower_id,following_id",
    ): Response<List<FollowRowDto>>

    @GET("rest/v1/follows")
    suspend fun getFollowing(
        @Query("follower_id") followerFilter: String,
        @Query("select") select: String = "follower_id,following_id",
    ): Response<List<FollowRowDto>>

    @POST("rest/v1/rpc/register_fcm_token")
    suspend fun registerFcmToken(@Body body: RegisterFcmTokenRequest): Response<Boolean>
}
