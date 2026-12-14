package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.MonogramRepository
import com.example.domain.AlgorithmPreferences
import com.example.domain.AlgorithmPreset
import com.example.domain.AlgorithmTelemetry
import com.example.domain.AppResult
import com.example.domain.AuthCrypto
import com.example.domain.AutoDmRule
import com.example.domain.ConnectedDevice
import com.example.domain.PostItem
import com.example.domain.ProfileDetails
import com.example.domain.ProfileTab
import com.example.domain.PublicProfile
import com.example.domain.TimeCapsuleConfig
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val details: ProfileDetails? = null,
    val selectedTab: ProfileTab = ProfileTab.POSTS,
    val isLoading: Boolean = true,
    val isTogglingFollow: Boolean = false,
    val isSavingBio: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val isUpdatingPrivacy: Boolean = false,
    val blockedUsers: List<PublicProfile> = emptyList(),
    val isLoadingBlocked: Boolean = false,
    val closeFriends: List<PublicProfile> = emptyList(),
    val closeFriendsDirectory: List<PublicProfile> = emptyList(),
    val isLoadingCloseFriends: Boolean = false,
    val connectedDevices: List<ConnectedDevice> = emptyList(),
    val isLoadingDevices: Boolean = false,
    val revokingSessionId: String? = null,
    val isRevokingOthers: Boolean = false,
    val devicesErrorMessage: String? = null,
    val isChangingPin: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val errorMessage: String? = null,
)

data class PostDetailUiState(
    val post: PostItem? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

class ProfileViewModel(
    private val repository: MonogramRepository,
) : ViewModel() {

    private val _profileState = MutableStateFlow(ProfileUiState())
    val profileState: StateFlow<ProfileUiState> = _profileState.asStateFlow()

    private val _postDetailState = MutableStateFlow(PostDetailUiState())
    val postDetailState: StateFlow<PostDetailUiState> = _postDetailState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val algorithmPreferences: StateFlow<AlgorithmPreferences> = repository.algorithmPreferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AlgorithmPreferences())

    val algorithmTelemetry: StateFlow<AlgorithmTelemetry> = repository.algorithmTelemetryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AlgorithmTelemetry())

    fun updateAlgorithmPreferences(preferences: AlgorithmPreferences) {
        viewModelScope.launch {
            repository.saveAlgorithmPreferences(preferences)
        }
    }

    fun applyAlgorithmPreset(preset: AlgorithmPreset) {
        viewModelScope.launch {
            repository.applyAlgorithmPreset(preset)
        }
    }

    fun resetAlgorithmData() {
        viewModelScope.launch {
            repository.resetAlgorithmData()
        }
    }

    fun selectTab(tab: ProfileTab) {
        _profileState.update { it.copy(selectedTab = tab) }
    }

    fun loadProfile(userId: String) {
        viewModelScope.launch {
            _profileState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    selectedTab = ProfileTab.POSTS,
                )
            }
            when (val res = repository.loadProfile(userId)) {
                is AppResult.Success -> {
                    _profileState.update { it.copy(details = res.data, isLoading = false) }
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun updateBio(newBio: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _profileState.update { it.copy(isSavingBio = true) }
            when (val res = repository.updateOwnBio(newBio)) {
                is AppResult.Success -> {
                    _profileState.update { state ->
                        val updated = state.details?.let { d ->
                            d.copy(profile = d.profile.copy(bio = res.data))
                        }
                        state.copy(details = updated, isSavingBio = false)
                    }
                    _events.tryEmit("Bio updated.")
                    onDone()
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(isSavingBio = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    init {
        viewModelScope.launch {
            launch {
                repository.sessionFlow.collect { session ->
                    if (session != null) {
                        applyOwnIdentityUpdate(session.userId, session.username, session.avatarUrl)
                    }
                }
            }
            launch {
                repository.timeCapsulesFlow.collect { capsulesMap ->
                    _postDetailState.update { state ->
                        val post = state.post ?: return@update state
                        val updatedCapsule = capsulesMap[post.id] ?: post.timeCapsule
                        if (updatedCapsule != post.timeCapsule) {
                            state.copy(post = post.copy(timeCapsule = updatedCapsule))
                        } else {
                            state
                        }
                    }
                    _profileState.update { state ->
                        val details = state.details ?: return@update state
                        state.copy(
                            details = details.copy(
                                posts = details.posts.map { item ->
                                    val updatedCapsule = capsulesMap[item.id] ?: item.timeCapsule
                                    if (updatedCapsule != item.timeCapsule) item.copy(timeCapsule = updatedCapsule) else item
                                },
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun applyOwnIdentityUpdate(userId: String, username: String, avatarUrl: String?) {
        _profileState.update { state ->
            val details = state.details ?: return@update state
            val updatedProfile = if (details.profile.id == userId) {
                details.profile.copy(username = username, avatarUrl = avatarUrl)
            } else {
                details.profile
            }
            state.copy(
                details = details.copy(
                    profile = updatedProfile,
                    posts = details.posts.map { post ->
                        if (post.userId == userId) {
                            post.copy(authorUsername = username, authorAvatarUrl = avatarUrl)
                        } else {
                            post
                        }
                    },
                    savedPosts = details.savedPosts.map { post ->
                        if (post.userId == userId) {
                            post.copy(authorUsername = username, authorAvatarUrl = avatarUrl)
                        } else {
                            post
                        }
                    },
                    archivedPosts = details.archivedPosts.map { post ->
                        if (post.userId == userId) {
                            post.copy(authorUsername = username, authorAvatarUrl = avatarUrl)
                        } else {
                            post
                        }
                    },
                    followerProfiles = details.followerProfiles.map { u ->
                        if (u.id == userId) u.copy(username = username, avatarUrl = avatarUrl) else u
                    },
                    followingProfiles = details.followingProfiles.map { u ->
                        if (u.id == userId) u.copy(username = username, avatarUrl = avatarUrl) else u
                    },
                ),
            )
        }
        _postDetailState.update { state ->
            val post = state.post ?: return@update state
            if (post.userId == userId) {
                state.copy(post = post.copy(authorUsername = username, authorAvatarUrl = avatarUrl))
            } else {
                state
            }
        }
    }

    fun updateUsername(newUsername: String, onDone: () -> Unit) {
        viewModelScope.launch {
            when (val res = repository.updateOwnUsername(newUsername)) {
                is AppResult.Success -> {
                    _events.tryEmit("Username updated to @${res.data}.")
                    onDone()
                }
                is AppResult.Error -> {
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun uploadAvatar(uri: Uri) {
        if (_profileState.value.isUploadingAvatar) return
        viewModelScope.launch {
            _profileState.update { it.copy(isUploadingAvatar = true) }
            when (val res = repository.updateOwnAvatar(uri)) {
                is AppResult.Success -> {
                    _profileState.update { state ->
                        val updated = state.details?.let { d ->
                            d.copy(profile = d.profile.copy(avatarUrl = res.data))
                        }
                        state.copy(details = updated, isUploadingAvatar = false)
                    }
                    _events.tryEmit("Profile photo updated.")
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(isUploadingAvatar = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun toggleFollow(targetUserId: String) {
        if (_profileState.value.isTogglingFollow) return
        viewModelScope.launch {
            _profileState.update { it.copy(isTogglingFollow = true) }
            when (val res = repository.toggleFollow(targetUserId)) {
                is AppResult.Success -> {
                    val result = res.data
                    _profileState.update { state ->
                        val updated = state.details?.copy(
                            isFollowedByMe = result.isFollowing,
                            isRequestedByMe = result.isRequested,
                            followerCount = result.followerCount,
                        )
                        state.copy(details = updated, isTogglingFollow = false)
                    }
                    if (result.isRequested) {
                        _events.tryEmit("Follow request sent.")
                    }
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(isTogglingFollow = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun setPrivateAccount(isPrivate: Boolean) {
        if (_profileState.value.isUpdatingPrivacy) return
        viewModelScope.launch {
            _profileState.update { it.copy(isUpdatingPrivacy = true) }
            when (val res = repository.setAccountPrivacy(isPrivate)) {
                is AppResult.Success -> {
                    _profileState.update { state ->
                        val updated = state.details?.let { d ->
                            d.copy(profile = d.profile.copy(isPrivate = res.data))
                        }
                        state.copy(details = updated, isUpdatingPrivacy = false)
                    }
                    _events.tryEmit(
                        if (res.data) "Account is now private."
                        else "Account is now public.",
                    )
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(isUpdatingPrivacy = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun loadCloseFriends(query: String = "") {
        viewModelScope.launch {
            _profileState.update { it.copy(isLoadingCloseFriends = true) }
            val cfRes = repository.loadCloseFriends()
            val dirRes = repository.searchUsers(query)
            _profileState.update { state ->
                state.copy(
                    closeFriends = (cfRes as? AppResult.Success)?.data ?: state.closeFriends,
                    closeFriendsDirectory = (dirRes as? AppResult.Success)?.data ?: state.closeFriendsDirectory,
                    isLoadingCloseFriends = false,
                )
            }
            if (cfRes is AppResult.Error) {
                _events.tryEmit(cfRes.message)
            }
        }
    }

    fun searchCloseFriendsDirectory(query: String) {
        viewModelScope.launch {
            when (val res = repository.searchUsers(query)) {
                is AppResult.Success -> _profileState.update { it.copy(closeFriendsDirectory = res.data) }
                is AppResult.Error -> Unit
            }
        }
    }

    fun toggleCloseFriend(targetUser: PublicProfile) {
        viewModelScope.launch {
            when (val res = repository.toggleCloseFriend(targetUser.id)) {
                is AppResult.Success -> {
                    _profileState.update { state ->
                        val next = if (res.data) {
                            listOf(targetUser) + state.closeFriends.filterNot { it.id == targetUser.id }
                        } else {
                            state.closeFriends.filterNot { it.id == targetUser.id }
                        }
                        state.copy(closeFriends = next)
                    }
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun archivePost(postId: String, archived: Boolean, onChanged: () -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.setPostArchived(postId, archived)) {
                is AppResult.Success -> {
                    _profileState.update { state ->
                        val details = state.details ?: return@update state
                        val updated = if (archived) {
                            val moved = details.posts.firstOrNull { it.id == postId }
                            details.copy(
                                posts = details.posts.filterNot { it.id == postId },
                                archivedPosts = if (moved != null) {
                                    listOf(moved.copy(isArchived = true)) + details.archivedPosts.filterNot { it.id == postId }
                                } else {
                                    details.archivedPosts
                                },
                            )
                        } else {
                            val restored = details.archivedPosts.firstOrNull { it.id == postId }
                            details.copy(
                                archivedPosts = details.archivedPosts.filterNot { it.id == postId },
                                posts = if (restored != null) {
                                    (listOf(restored.copy(isArchived = false)) + details.posts.filterNot { it.id == postId })
                                        .sortedByDescending { it.createdAt }
                                } else {
                                    details.posts
                                },
                            )
                        }
                        state.copy(details = updated)
                    }
                    _events.tryEmit(if (archived) "Moved to Archive." else "Restored to profile.")
                    onChanged()
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun blockProfileUser(targetUserId: String, username: String, onBlocked: () -> Unit) {
        viewModelScope.launch {
            when (val res = repository.blockUser(targetUserId)) {
                is AppResult.Success -> {
                    _events.tryEmit("Blocked @$username.")
                    onBlocked()
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun reportProfileUser(targetUserId: String, reason: String) {
        viewModelScope.launch {
            when (val res = repository.reportContent(null, targetUserId, reason)) {
                is AppResult.Success -> _events.tryEmit("Report submitted.")
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun suspendTargetUser(targetUserId: String, suspend: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.setUserSuspended(targetUserId, suspend)) {
                is AppResult.Success -> {
                    _profileState.update { state ->
                        val updated = state.details?.let { d ->
                            if (d.profile.id == targetUserId) {
                                d.copy(profile = d.profile.copy(isSuspended = suspend))
                            } else d
                        }
                        state.copy(details = updated)
                    }
                    _events.tryEmit(if (suspend) "Account suspended." else "Account restored.")
                    onDone()
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun deleteTargetUserAccount(targetUserId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            when (val res = repository.deleteUserAccount(targetUserId)) {
                is AppResult.Success -> {
                    _events.tryEmit("Account permanently deleted.")
                    onDone()
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun loadBlockedUsers() {
        viewModelScope.launch {
            _profileState.update { it.copy(isLoadingBlocked = true) }
            when (val res = repository.loadBlockedUsers()) {
                is AppResult.Success -> {
                    _profileState.update { it.copy(blockedUsers = res.data, isLoadingBlocked = false) }
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(isLoadingBlocked = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun unblockUser(userId: String, onUnblocked: () -> Unit) {
        viewModelScope.launch {
            when (val res = repository.unblockUser(userId)) {
                is AppResult.Success -> {
                    _profileState.update { state ->
                        state.copy(blockedUsers = state.blockedUsers.filterNot { it.id == userId })
                    }
                    _events.tryEmit("User unblocked.")
                    onUnblocked()
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun preloadSettingsMetadata() {
        viewModelScope.launch {
            repository.registerCurrentDevice()
            when (val devRes = repository.loadConnectedDevices()) {
                is AppResult.Success -> _profileState.update {
                    it.copy(connectedDevices = devRes.data, devicesErrorMessage = null)
                }
                is AppResult.Error -> Unit
            }
        }
        viewModelScope.launch {
            when (val cfRes = repository.loadCloseFriends()) {
                is AppResult.Success -> _profileState.update { it.copy(closeFriends = cfRes.data) }
                is AppResult.Error -> Unit
            }
        }
        viewModelScope.launch {
            when (val blkRes = repository.loadBlockedUsers()) {
                is AppResult.Success -> _profileState.update { it.copy(blockedUsers = blkRes.data) }
                is AppResult.Error -> Unit
            }
        }
    }

    fun loadConnectedDevices() {
        viewModelScope.launch {
            _profileState.update { it.copy(isLoadingDevices = true, devicesErrorMessage = null) }
            repository.registerCurrentDevice()
            when (val res = repository.loadConnectedDevices()) {
                is AppResult.Success -> {
                    _profileState.update {
                        it.copy(
                            connectedDevices = res.data,
                            isLoadingDevices = false,
                            devicesErrorMessage = null,
                        )
                    }
                }
                is AppResult.Error -> {
                    _profileState.update {
                        it.copy(
                            isLoadingDevices = false,
                            devicesErrorMessage = res.message,
                        )
                    }
                }
            }
        }
    }

    fun removeConnectedDevice(
        device: ConnectedDevice,
        onCurrentDeviceRemoved: () -> Unit,
    ) {
        if (_profileState.value.revokingSessionId != null) return
        viewModelScope.launch {
            _profileState.update { it.copy(revokingSessionId = device.sessionId) }
            when (val res = repository.revokeConnectedDevice(device.sessionId)) {
                is AppResult.Success -> {
                    if (device.isCurrent) {
                        _profileState.update { it.copy(revokingSessionId = null) }
                        _events.tryEmit("Removed this device. Logging out…")
                        onCurrentDeviceRemoved()
                    } else {
                        _profileState.update { state ->
                            state.copy(
                                connectedDevices = state.connectedDevices.filterNot {
                                    it.sessionId == device.sessionId
                                },
                                revokingSessionId = null,
                            )
                        }
                        _events.tryEmit("Removed ${device.deviceName} from your account.")
                    }
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(revokingSessionId = null) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun removeAllOtherDevices() {
        if (_profileState.value.isRevokingOthers) return
        viewModelScope.launch {
            _profileState.update { it.copy(isRevokingOthers = true) }
            when (val res = repository.revokeAllOtherDevices()) {
                is AppResult.Success -> {
                    val count = res.data
                    _profileState.update { state ->
                        state.copy(
                            connectedDevices = state.connectedDevices.filter { it.isCurrent },
                            isRevokingOthers = false,
                        )
                    }
                    _events.tryEmit(
                        if (count > 0) {
                            "Logged out of $count other device${if (count == 1) "" else "s"}."
                        } else {
                            "No other devices were connected."
                        },
                    )
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(isRevokingOthers = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun changePin(newPassword: String, onDone: () -> Unit) {
        val currentUsername = _profileState.value.details?.profile?.username.orEmpty()
        val validationError = AuthCrypto.validateNewPassword(newPassword, currentUsername)
        if (validationError != null) {
            _events.tryEmit(validationError)
            return
        }
        if (_profileState.value.isChangingPin) return
        viewModelScope.launch {
            _profileState.update { it.copy(isChangingPin = true) }
            when (val res = repository.changeOwnPassword(newPassword)) {
                is AppResult.Success -> {
                    _profileState.update { it.copy(isChangingPin = false) }
                    _events.tryEmit("Password updated.")
                    onDone()
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(isChangingPin = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun deleteOwnAccount(
        onDeleted: () -> Unit,
        onError: (String) -> Unit = {},
    ) {
        if (_profileState.value.isDeletingAccount) return
        viewModelScope.launch {
            _profileState.update { it.copy(isDeletingAccount = true) }
            when (val res = repository.deleteOwnAccount()) {
                is AppResult.Success -> {
                    _profileState.update { it.copy(isDeletingAccount = false) }
                    if (res.data) {
                        onDeleted()
                    } else {
                        val msg = "Could not permanently delete account."
                        _events.tryEmit(msg)
                        onError(msg)
                    }
                }
                is AppResult.Error -> {
                    _profileState.update { it.copy(isDeletingAccount = false) }
                    _events.tryEmit(res.message)
                    onError(res.message)
                }
            }
        }
    }

    fun loadPostDetail(postId: String) {
        viewModelScope.launch {
            _postDetailState.value = PostDetailUiState(isLoading = true)
            when (val res = repository.loadPostDetail(postId)) {
                is AppResult.Success -> {
                    _postDetailState.value = PostDetailUiState(post = res.data, isLoading = false)
                }
                is AppResult.Error -> {
                    _postDetailState.value = PostDetailUiState(
                        post = null,
                        isLoading = false,
                        errorMessage = res.message,
                    )
                }
            }
        }
    }

    fun toggleDetailLike(
        onlyLikeIfUnliked: Boolean = false,
        onSynced: (Boolean, Int) -> Unit = { _, _ -> },
    ) {
        val current = _postDetailState.value.post ?: return
        if (onlyLikeIfUnliked && current.isLikedByMe) return
        val optimisticLiked = !current.isLikedByMe
        val optimisticCount = (current.likeCount + if (optimisticLiked) 1 else -1).coerceAtLeast(0)
        _postDetailState.update {
            it.copy(post = current.copy(isLikedByMe = optimisticLiked, likeCount = optimisticCount))
        }
        onSynced(optimisticLiked, optimisticCount)
        viewModelScope.launch {
            when (val res = repository.toggleLike(current.id)) {
                is AppResult.Success -> {
                    _postDetailState.update { state ->
                        state.copy(
                            post = state.post?.copy(
                                isLikedByMe = res.data.first,
                                likeCount = res.data.second,
                            ),
                        )
                    }
                    onSynced(res.data.first, res.data.second)
                }
                is AppResult.Error -> {
                    _postDetailState.update { it.copy(post = current) }
                    onSynced(current.isLikedByMe, current.likeCount)
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun toggleDetailSave(onSynced: (Boolean) -> Unit = {}) {
        val current = _postDetailState.value.post ?: return
        val optimisticSaved = !current.isSavedByMe
        _postDetailState.update { it.copy(post = current.copy(isSavedByMe = optimisticSaved)) }
        onSynced(optimisticSaved)
        viewModelScope.launch {
            when (val res = repository.toggleSavePost(current.id)) {
                is AppResult.Success -> {
                    _postDetailState.update { state ->
                        state.copy(post = state.post?.copy(isSavedByMe = res.data))
                    }
                    onSynced(res.data)
                    _events.tryEmit(if (res.data) "Saved to collection." else "Removed from saved.")
                }
                is AppResult.Error -> {
                    _postDetailState.update { it.copy(post = current) }
                    onSynced(current.isSavedByMe)
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun editDetailPost(postId: String, caption: String, location: String, onUpdated: () -> Unit) {
        viewModelScope.launch {
            when (val res = repository.updateOwnPost(postId, caption, location)) {
                is AppResult.Success -> {
                    _postDetailState.update { it.copy(post = res.data) }
                    _events.tryEmit("Post updated.")
                    onUpdated()
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun incrementDetailCommentCount(postId: String, delta: Int = 1) {
        if (delta == 0) return
        _postDetailState.update { state ->
            if (state.post?.id == postId) {
                state.copy(post = state.post.copy(commentCount = (state.post.commentCount + delta).coerceAtLeast(0)))
            } else {
                state
            }
        }
    }

    fun saveDetailPostAutoDmRule(
        postId: String,
        rule: AutoDmRule,
        onUpdated: (AutoDmRule) -> Unit = {},
    ) {
        viewModelScope.launch {
            when (val res = repository.savePostAutoDmRule(postId, rule)) {
                is AppResult.Success -> {
                    val savedRule = res.data
                    _postDetailState.update { state ->
                        if (state.post?.id == postId) {
                            state.copy(post = state.post.copy(autoDmRule = savedRule))
                        } else {
                            state
                        }
                    }
                    _profileState.update { state ->
                        val details = state.details ?: return@update state
                        state.copy(
                            details = details.copy(
                                posts = details.posts.map { item ->
                                    if (item.id == postId) item.copy(autoDmRule = savedRule) else item
                                },
                            ),
                        )
                    }
                    _events.tryEmit(if (savedRule.enabled) "Auto DM rule active." else "Auto DM rule paused.")
                    onUpdated(savedRule)
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun unlockDetailTimeCapsuleEarly(
        postId: String,
        onUnlocked: (TimeCapsuleConfig) -> Unit = {},
    ) {
        viewModelScope.launch {
            when (val res = repository.unlockTimeCapsuleEarly(postId)) {
                is AppResult.Success -> {
                    val unlocked = res.data ?: return@launch
                    _postDetailState.update { state ->
                        if (state.post?.id == postId) {
                            state.copy(post = state.post.copy(timeCapsule = unlocked))
                        } else {
                            state
                        }
                    }
                    _profileState.update { state ->
                        val details = state.details ?: return@update state
                        state.copy(
                            details = details.copy(
                                posts = details.posts.map { item ->
                                    if (item.id == postId) item.copy(timeCapsule = unlocked) else item
                                },
                            ),
                        )
                    }
                    _events.tryEmit("Chrono-Vault unlocked.")
                    onUnlocked(unlocked)
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun deleteDetailPost(postId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            when (val res = repository.deleteOwnPost(postId)) {
                is AppResult.Success -> {
                    _profileState.update { state ->
                        val updated = state.details?.let { d ->
                            d.copy(posts = d.posts.filterNot { it.id == postId })
                        }
                        state.copy(details = updated)
                    }
                    _events.tryEmit("Post deleted.")
                    onDeleted()
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    class Factory(private val repository: MonogramRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ProfileViewModel(repository) as T
    }
}
