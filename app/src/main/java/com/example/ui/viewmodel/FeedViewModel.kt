package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.MonogramRepository
import com.example.domain.AlgorithmPreferences
import com.example.domain.AlgorithmTelemetry
import com.example.domain.AppResult
import com.example.domain.AutoDmRule
import com.example.domain.AutoDmTriggerOutcome
import com.example.domain.CommentItem
import com.example.domain.FeedFilter
import com.example.domain.FeedRankingEngine
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.RemixStyleRecipe
import com.example.domain.SerendipityShuffleEngine
import com.example.domain.StoryGroup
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

data class CommentsSheetState(
    val postId: String? = null,
    val comments: List<CommentItem> = emptyList(),
    val isLoading: Boolean = false,
    val isPosting: Boolean = false,
    val draftText: String = "",
    val errorMessage: String? = null,
    val autoDmOutcome: AutoDmTriggerOutcome = AutoDmTriggerOutcome.None,
    val isCompletingAutoDmFollow: Boolean = false,
)

data class FeedUiState(
    val posts: List<PostItem> = emptyList(),
    val stories: List<StoryGroup> = emptyList(),
    val activeStoryGroupIndex: Int? = null,
    val feedFilter: FeedFilter = FeedFilter.FOR_YOU,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val errorMessage: String? = null,
    val isMuted: Boolean = true,
    val isKineticallyShuffled: Boolean = false,
)

class FeedViewModel(
    private val repository: MonogramRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    private val _commentsState = MutableStateFlow(CommentsSheetState())
    val commentsState: StateFlow<CommentsSheetState> = _commentsState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _pendingReelPostId = MutableStateFlow<String?>(null)
    val pendingReelPostId: StateFlow<String?> = _pendingReelPostId.asStateFlow()

    fun focusReelPost(postId: String) {
        _pendingReelPostId.value = postId
    }

    fun consumePendingReelPostId() {
        _pendingReelPostId.value = null
    }

    private var rawCandidates: List<PostItem> = emptyList()
    private var closeFriendUserIds: Set<String> = emptySet()
    private var currentAlgorithmPrefs: AlgorithmPreferences = AlgorithmPreferences()
    private var currentTelemetry: AlgorithmTelemetry = AlgorithmTelemetry()

    val algorithmPreferences: StateFlow<AlgorithmPreferences> = repository.algorithmPreferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AlgorithmPreferences(),
    )

    val remixRecipes: StateFlow<Map<String, RemixStyleRecipe>> = repository.remixRecipesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyMap(),
    )

    fun updateAlgorithmDial(dialPosition: Float) {
        val updated = FeedRankingEngine.preferencesForDialPosition(currentAlgorithmPrefs, dialPosition)
        currentAlgorithmPrefs = updated
        reapplyFeedRanking()
        viewModelScope.launch {
            repository.saveAlgorithmPreferences(updated)
        }
    }

    init {
        observeAlgorithmAndFriends()
        loadFeed(initial = true)
    }

    private fun observeAlgorithmAndFriends() {
        viewModelScope.launch {
            launch {
                repository.algorithmPreferencesFlow.collect { prefs ->
                    currentAlgorithmPrefs = prefs
                    reapplyFeedRanking()
                }
            }
            launch {
                repository.algorithmTelemetryFlow.collect { tele ->
                    currentTelemetry = tele
                }
            }
            launch {
                repository.sessionFlow.collect { session ->
                    if (session != null) {
                        applyOwnIdentityUpdate(session.userId, session.username, session.avatarUrl)
                    }
                }
            }
            launch {
                repository.autoDmRulesFlow.collect { rulesMap ->
                    rawCandidates = rawCandidates.map { post ->
                        val updatedRule = rulesMap[post.id] ?: post.autoDmRule
                        if (updatedRule != post.autoDmRule) post.copy(autoDmRule = updatedRule) else post
                    }
                    _uiState.update { state ->
                        state.copy(
                            posts = state.posts.map { post ->
                                val updatedRule = rulesMap[post.id] ?: post.autoDmRule
                                if (updatedRule != post.autoDmRule) post.copy(autoDmRule = updatedRule) else post
                            },
                        )
                    }
                }
            }
            launch {
                repository.timeCapsulesFlow.collect { capsulesMap ->
                    rawCandidates = rawCandidates.map { post ->
                        val updatedCapsule = capsulesMap[post.id] ?: post.timeCapsule
                        if (updatedCapsule != post.timeCapsule) post.copy(timeCapsule = updatedCapsule) else post
                    }
                    _uiState.update { state ->
                        state.copy(
                            posts = state.posts.map { post ->
                                val updatedCapsule = capsulesMap[post.id] ?: post.timeCapsule
                                if (updatedCapsule != post.timeCapsule) post.copy(timeCapsule = updatedCapsule) else post
                            },
                        )
                    }
                }
            }
            launch {
                when (val res = repository.loadCloseFriends()) {
                    is AppResult.Success -> {
                        closeFriendUserIds = res.data.map { it.id }.toSet()
                        reapplyFeedRanking()
                    }
                    is AppResult.Error -> Unit
                }
            }
        }
    }

    private fun applyOwnIdentityUpdate(userId: String, username: String, avatarUrl: String?) {
        rawCandidates = rawCandidates.map { post ->
            if (post.userId == userId) {
                post.copy(authorUsername = username, authorAvatarUrl = avatarUrl)
            } else {
                post
            }
        }
        _uiState.update { state ->
            state.copy(
                posts = state.posts.map { post ->
                    if (post.userId == userId) {
                        post.copy(authorUsername = username, authorAvatarUrl = avatarUrl)
                    } else {
                        post
                    }
                },
                stories = state.stories.map { group ->
                    if (group.userId == userId) {
                        group.copy(
                            username = username,
                            avatarUrl = avatarUrl,
                            stories = group.stories.map { story ->
                                story.copy(username = username, avatarUrl = avatarUrl)
                            },
                        )
                    } else {
                        group
                    }
                },
            )
        }
        _commentsState.update { state ->
            state.copy(
                comments = state.comments.map { comment ->
                    if (comment.userId == userId) {
                        comment.copy(authorUsername = username)
                    } else {
                        comment
                    }
                },
            )
        }
    }

    private fun reapplyFeedRanking() {
        if (_uiState.value.feedFilter == FeedFilter.FOR_YOU && rawCandidates.isNotEmpty()) {
            val ranked = FeedRankingEngine.rankFeed(
                posts = rawCandidates,
                preferences = currentAlgorithmPrefs,
                closeFriendUserIds = closeFriendUserIds,
                topEngagedAuthors = currentTelemetry.topEngagedAuthors,
            )
            _uiState.update { it.copy(posts = ranked, isKineticallyShuffled = false) }
        } else if (_uiState.value.feedFilter == FeedFilter.FOLLOWING) {
            _uiState.update { it.copy(posts = rawCandidates, isKineticallyShuffled = false) }
        }
    }

    fun applyKineticShuffle(spotlightPostId: String? = null) {
        val currentPosts = _uiState.value.posts
        if (currentPosts.size <= 1) return
        val shuffled = SerendipityShuffleEngine.kineticShuffleFeed(
            posts = currentPosts,
            spotlightPostId = spotlightPostId,
        )
        _uiState.update {
            it.copy(
                posts = shuffled,
                isKineticallyShuffled = true,
            )
        }
    }

    fun restoreRankedFeedOrder() {
        reapplyFeedRanking()
    }

    fun setFeedFilter(filter: FeedFilter) {
        if (_uiState.value.feedFilter == filter) return
        _uiState.update { it.copy(feedFilter = filter, isKineticallyShuffled = false) }
        loadFeed(initial = false)
    }

    fun loadFeed(initial: Boolean = false) {
        viewModelScope.launch {
            val onlyFollowing = _uiState.value.feedFilter == FeedFilter.FOLLOWING
            _uiState.update {
                it.copy(
                    isInitialLoading = initial && it.posts.isEmpty(),
                    isRefreshing = !initial,
                    errorMessage = null,
                )
            }
            // Refresh 24h stories in parallel without failing the main feed if schema not upgraded yet
            launch { loadStoriesInternal() }

            when (val res = repository.loadHomeFeed(onlyFollowing = onlyFollowing)) {
                is AppResult.Success -> {
                    rawCandidates = res.data
                    val displayPosts = if (onlyFollowing) {
                        res.data
                    } else {
                        FeedRankingEngine.rankFeed(
                            posts = res.data,
                            preferences = currentAlgorithmPrefs,
                            closeFriendUserIds = closeFriendUserIds,
                            topEngagedAuthors = currentTelemetry.topEngagedAuthors,
                        )
                    }
                    _uiState.update {
                        it.copy(
                            posts = displayPosts,
                            isInitialLoading = false,
                            isRefreshing = false,
                            isOffline = false,
                            errorMessage = null,
                            isKineticallyShuffled = false,
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isInitialLoading = false,
                            isRefreshing = false,
                            isOffline = res.isOffline,
                            errorMessage = res.message,
                        )
                    }
                }
            }
        }
    }

    fun refreshStories() {
        viewModelScope.launch { loadStoriesInternal() }
    }

    private suspend fun loadStoriesInternal() {
        when (val res = repository.loadActiveStories()) {
            is AppResult.Success -> _uiState.update { it.copy(stories = res.data) }
            is AppResult.Error -> Unit
        }
    }

    fun openStoryGroup(groupIndex: Int) {
        if (groupIndex in _uiState.value.stories.indices) {
            _uiState.update { it.copy(activeStoryGroupIndex = groupIndex) }
        }
    }

    fun dismissStoryViewer() {
        _uiState.update { it.copy(activeStoryGroupIndex = null) }
    }

    fun markStoryViewed(storyId: String) {
        _uiState.update { state ->
            state.copy(
                stories = state.stories.map { group ->
                    group.copy(
                        stories = group.stories.map { story ->
                            if (story.id == storyId && !story.isViewed) {
                                story.copy(isViewed = true, viewCount = story.viewCount + 1)
                            } else {
                                story
                            }
                        },
                    )
                },
            )
        }
        viewModelScope.launch { repository.markStoryViewed(storyId) }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            when (val res = repository.deleteOwnStory(storyId)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        val updatedGroups = state.stories.mapNotNull { group ->
                            val remaining = group.stories.filterNot { it.id == storyId }
                            if (remaining.isEmpty()) null else group.copy(stories = remaining)
                        }
                        state.copy(
                            stories = updatedGroups,
                            activeStoryGroupIndex = null,
                        )
                    }
                    _snackbarMessages.tryEmit("Story deleted.")
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun replyToStory(recipientId: String, authorUsername: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            when (val res = repository.sendDirectMessage(recipientId, "Replied to your story: $clean")) {
                is AppResult.Success -> _snackbarMessages.tryEmit("Reply sent to @$authorUsername.")
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun toggleMute() {
        _uiState.update { it.copy(isMuted = !it.isMuted) }
    }

    fun onLikeToggle(postId: String, onlyLikeIfUnliked: Boolean = false) {
        val currentPost = _uiState.value.posts.firstOrNull { it.id == postId } ?: return
        if (onlyLikeIfUnliked && currentPost.isLikedByMe) return

        val optimisticLiked = !currentPost.isLikedByMe
        val optimisticCount = (currentPost.likeCount + if (optimisticLiked) 1 else -1).coerceAtLeast(0)
        updatePostInList(postId) { it.copy(isLikedByMe = optimisticLiked, likeCount = optimisticCount) }

        if (optimisticLiked) {
            recordPostDwell(
                authorUsername = currentPost.authorUsername,
                isVideo = currentPost.mediaType == MediaType.VIDEO,
                dwellSeconds = 3L,
                wasLiked = true,
                wasSkipped = false,
            )
        }

        viewModelScope.launch {
            when (val res = repository.toggleLike(postId)) {
                is AppResult.Success -> {
                    val (serverLiked, serverCount) = res.data
                    updatePostInList(postId) {
                        it.copy(isLikedByMe = serverLiked, likeCount = serverCount)
                    }
                }
                is AppResult.Error -> {
                    updatePostInList(postId) {
                        it.copy(isLikedByMe = currentPost.isLikedByMe, likeCount = currentPost.likeCount)
                    }
                    _snackbarMessages.tryEmit(res.message)
                }
            }
        }
    }

    fun onSaveToggle(postId: String) {
        val currentPost = _uiState.value.posts.firstOrNull { it.id == postId } ?: return
        val optimisticSaved = !currentPost.isSavedByMe
        updatePostInList(postId) { it.copy(isSavedByMe = optimisticSaved) }

        viewModelScope.launch {
            when (val res = repository.toggleSavePost(postId)) {
                is AppResult.Success -> {
                    updatePostInList(postId) { it.copy(isSavedByMe = res.data) }
                    _snackbarMessages.tryEmit(if (res.data) "Saved to collection." else "Removed from saved.")
                }
                is AppResult.Error -> {
                    updatePostInList(postId) { it.copy(isSavedByMe = currentPost.isSavedByMe) }
                    _snackbarMessages.tryEmit(res.message)
                }
            }
        }
    }

    fun syncPostLike(postId: String, isLiked: Boolean, likeCount: Int) {
        updatePostInList(postId) { it.copy(isLikedByMe = isLiked, likeCount = likeCount) }
    }

    fun syncPostSaved(postId: String, isSaved: Boolean) {
        updatePostInList(postId) { it.copy(isSavedByMe = isSaved) }
    }

    fun editPost(postId: String, newCaption: String, newLocation: String) {
        viewModelScope.launch {
            when (val res = repository.updateOwnPost(postId, newCaption, newLocation)) {
                is AppResult.Success -> {
                    updatePostInList(postId) {
                        it.copy(caption = res.data.caption, location = res.data.location)
                    }
                    _snackbarMessages.tryEmit("Post updated.")
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun openComments(postId: String) {
        _commentsState.value = CommentsSheetState(postId = postId, isLoading = true)
        viewModelScope.launch {
            when (val res = repository.loadComments(postId)) {
                is AppResult.Success -> {
                    _commentsState.update { it.copy(comments = res.data, isLoading = false) }
                }
                is AppResult.Error -> {
                    _commentsState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun dismissComments() {
        _commentsState.value = CommentsSheetState()
    }

    fun onCommentDraftChanged(value: String) {
        _commentsState.update { it.copy(draftText = value.take(500), errorMessage = null) }
    }

    fun submitComment(onAdded: (Int) -> Unit = {}) {
        val state = _commentsState.value
        val postId = state.postId ?: return
        val body = state.draftText.trim()
        if (body.isEmpty() || state.isPosting) return

        viewModelScope.launch {
            _commentsState.update { it.copy(isPosting = true, errorMessage = null) }
            when (val res = repository.addCommentWithAutoDm(postId, body)) {
                is AppResult.Success -> {
                    val submission = res.data
                    val replyComment = (submission.autoDmOutcome as? AutoDmTriggerOutcome.Delivered)?.publicReplyComment
                    val addedComments = buildList {
                        add(submission.comment)
                        if (replyComment != null) add(replyComment)
                    }
                    _commentsState.update { current ->
                        current.copy(
                            comments = current.comments + addedComments,
                            draftText = "",
                            isPosting = false,
                            autoDmOutcome = submission.autoDmOutcome,
                        )
                    }
                    updatePostInList(postId) { it.copy(commentCount = it.commentCount + addedComments.size) }
                    if (submission.autoDmOutcome is AutoDmTriggerOutcome.Delivered) {
                        _snackbarMessages.tryEmit(
                            "Auto DM sent from @${submission.autoDmOutcome.creatorUsername}",
                        )
                    }
                    onAdded(addedComments.size)
                }
                is AppResult.Error -> {
                    _commentsState.update { it.copy(isPosting = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun completeAutoDmFollowAndUnlock(onAddedReplyCount: (Int) -> Unit = {}) {
        val state = _commentsState.value
        val outcome = state.autoDmOutcome as? AutoDmTriggerOutcome.FollowRequired ?: return
        if (state.isCompletingAutoDmFollow) return

        viewModelScope.launch {
            _commentsState.update { it.copy(isCompletingAutoDmFollow = true, errorMessage = null) }
            when (
                val res = repository.completeAutoDmAfterFollow(
                    postId = outcome.postId,
                    creatorId = outcome.creatorId,
                    commentBody = outcome.commentBody,
                )
            ) {
                is AppResult.Success -> {
                    val nextOutcome = res.data
                    val replyComment = (nextOutcome as? AutoDmTriggerOutcome.Delivered)?.publicReplyComment
                    _commentsState.update { current ->
                        current.copy(
                            comments = if (replyComment != null) {
                                current.comments + replyComment
                            } else {
                                current.comments
                            },
                            autoDmOutcome = nextOutcome,
                            isCompletingAutoDmFollow = false,
                        )
                    }
                    if (replyComment != null) {
                        updatePostInList(outcome.postId) { it.copy(commentCount = it.commentCount + 1) }
                        onAddedReplyCount(1)
                    }
                    if (nextOutcome is AutoDmTriggerOutcome.Delivered) {
                        _snackbarMessages.tryEmit("Followed @${outcome.creatorUsername} — Auto DM sent!")
                    }
                }
                is AppResult.Error -> {
                    _commentsState.update {
                        it.copy(isCompletingAutoDmFollow = false, errorMessage = res.message)
                    }
                }
            }
        }
    }

    fun dismissAutoDmCommentBanner() {
        _commentsState.update { it.copy(autoDmOutcome = AutoDmTriggerOutcome.None) }
    }

    fun savePostAutoDmRule(postId: String, rule: AutoDmRule) {
        viewModelScope.launch {
            when (val res = repository.savePostAutoDmRule(postId, rule)) {
                is AppResult.Success -> {
                    updatePostInList(postId) { it.copy(autoDmRule = res.data) }
                    _snackbarMessages.tryEmit(
                        if (res.data.enabled) "Auto DM rule active." else "Auto DM rule paused.",
                    )
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun togglePostAutoDmRule(postId: String, enabled: Boolean) {
        viewModelScope.launch {
            when (val res = repository.togglePostAutoDmRuleEnabled(postId, enabled)) {
                is AppResult.Success -> {
                    val updatedRule = res.data
                    if (updatedRule != null) {
                        updatePostInList(postId) { it.copy(autoDmRule = updatedRule) }
                        _snackbarMessages.tryEmit(
                            if (updatedRule.enabled) "Auto DM resumed." else "Auto DM paused.",
                        )
                    }
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun deleteComment(commentId: String) {
        val postId = _commentsState.value.postId ?: return
        viewModelScope.launch {
            when (val res = repository.deleteOwnComment(commentId)) {
                is AppResult.Success -> {
                    _commentsState.update { current ->
                        current.copy(comments = current.comments.filterNot { it.id == commentId })
                    }
                    updatePostInList(postId) { it.copy(commentCount = (it.commentCount - 1).coerceAtLeast(0)) }
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            when (val res = repository.deleteOwnPost(postId)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(posts = state.posts.filterNot { it.id == postId })
                    }
                    _snackbarMessages.tryEmit("Post deleted.")
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun reportPost(postId: String, authorId: String, reason: String) {
        viewModelScope.launch {
            when (val res = repository.reportContent(postId, authorId, reason)) {
                is AppResult.Success -> _snackbarMessages.tryEmit("Report submitted. Thank you.")
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun blockUser(targetUserId: String, username: String) {
        viewModelScope.launch {
            when (val res = repository.blockUser(targetUserId)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            posts = state.posts.filterNot { it.userId == targetUserId },
                            stories = state.stories.filterNot { it.userId == targetUserId },
                        )
                    }
                    _snackbarMessages.tryEmit("Blocked @$username. Their content is now hidden.")
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun archivePost(postId: String) {
        viewModelScope.launch {
            when (val res = repository.setPostArchived(postId, archived = true)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(posts = state.posts.filterNot { it.id == postId })
                    }
                    _snackbarMessages.tryEmit("Moved to Archive.")
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun followAuthorFromFeed(targetUserId: String, username: String) {
        viewModelScope.launch {
            when (val res = repository.toggleFollow(targetUserId)) {
                is AppResult.Success -> {
                    val label = when {
                        res.data.isFollowing -> "Following @$username"
                        res.data.isRequested -> "Follow request sent to @$username"
                        else -> "Unfollowed @$username"
                    }
                    _snackbarMessages.tryEmit(label)
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun prependPublishedPost(post: PostItem) {
        _uiState.update { state ->
            state.copy(posts = listOf(post) + state.posts.filterNot { it.id == post.id })
        }
    }

    fun unlockTimeCapsuleEarly(postId: String) {
        viewModelScope.launch {
            when (val res = repository.unlockTimeCapsuleEarly(postId)) {
                is AppResult.Success -> {
                    val unlocked = res.data
                    if (unlocked != null) {
                        updatePostInList(postId) { it.copy(timeCapsule = unlocked) }
                        _snackbarMessages.tryEmit("Chrono-Vault unlocked.")
                    }
                }
                is AppResult.Error -> _snackbarMessages.tryEmit(res.message)
            }
        }
    }

    fun recordPostDwell(
        authorUsername: String,
        isVideo: Boolean,
        dwellSeconds: Long,
        wasLiked: Boolean,
        wasSkipped: Boolean,
    ) {
        viewModelScope.launch {
            repository.recordPostInteraction(
                authorUsername = authorUsername,
                isVideo = isVideo,
                dwellSeconds = dwellSeconds,
                wasLiked = wasLiked,
                wasSkipped = wasSkipped,
            )
        }
    }

    private fun updatePostInList(postId: String, transform: (PostItem) -> PostItem) {
        rawCandidates = rawCandidates.map { if (it.id == postId) transform(it) else it }
        _uiState.update { state ->
            state.copy(posts = state.posts.map { if (it.id == postId) transform(it) else it })
        }
    }

    class Factory(private val repository: MonogramRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            FeedViewModel(repository) as T
    }
}
