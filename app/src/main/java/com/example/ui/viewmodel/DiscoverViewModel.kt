package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AiExploreAssistResult
import com.example.data.AiStudioRepository
import com.example.data.AiVibePreset
import com.example.data.MonogramRepository
import com.example.data.RankedExplorePost
import com.example.domain.AlgorithmTelemetry
import com.example.domain.AppResult
import com.example.domain.ExploreDiscoveryMode
import com.example.domain.ExploreFilter
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.PublicProfile
import com.example.domain.TrendingPopularityScorer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiscoverUiState(
    val posts: List<PostItem> = emptyList(),
    val rankedPosts: List<RankedExplorePost> = emptyList(),
    val discoveryMode: ExploreDiscoveryMode = ExploreDiscoveryMode.FOR_YOU,
    val filter: ExploreFilter = ExploreFilter.ALL,
    val depthOnly: Boolean = false,
    val showAccountsOnly: Boolean = false,
    val query: String = "",
    val matchingUsers: List<PublicProfile> = emptyList(),
    val isSearchingUsers: Boolean = false,
    val activeVibe: AiVibePreset? = null,
    val aiAssist: AiExploreAssistResult? = null,
    val isExpandingAi: Boolean = false,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val followingInProgressIds: Set<String> = emptySet(),
    val followedUserIds: Set<String> = emptySet(),
    val requestedUserIds: Set<String> = emptySet(),
    val closeFriendUserIds: Set<String> = emptySet(),
) {
    val filteredPosts: List<PostItem>
        get() = rankedPosts.map { it.post }
}

class DiscoverViewModel(
    private val repository: MonogramRepository,
    private val aiStudioRepository: AiStudioRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var vibeJob: Job? = null
    private var userSearchJob: Job? = null
    private var currentTelemetry: AlgorithmTelemetry = AlgorithmTelemetry()

    init {
        observePersonalizationSignals()
        loadDiscover(silent = false)
    }

    private fun observePersonalizationSignals() {
        viewModelScope.launch {
            launch {
                repository.algorithmTelemetryFlow.collect { telemetry ->
                    currentTelemetry = telemetry
                    _uiState.update { state ->
                        if (state.posts.isEmpty()) state
                        else state.copy(rankedPosts = computeRanked(state))
                    }
                }
            }
            launch {
                when (val res = repository.loadCloseFriends()) {
                    is AppResult.Success -> {
                        val cfIds = res.data.map { it.id }.toSet()
                        _uiState.update { state ->
                            val next = state.copy(closeFriendUserIds = cfIds)
                            if (next.posts.isEmpty()) next
                            else next.copy(rankedPosts = computeRanked(next))
                        }
                    }
                    is AppResult.Error -> Unit
                }
            }
        }
    }

    fun loadDiscover(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            when (val res = repository.loadExploreTrendingPosts(limit = 80)) {
                is AppResult.Success -> {
                    val (posts, followedIds, requestedIds) = res.data
                    _uiState.update { state ->
                        val next = state.copy(
                            posts = posts,
                            isLoading = false,
                            errorMessage = null,
                            followedUserIds = followedIds,
                            requestedUserIds = requestedIds,
                        )
                        next.copy(rankedPosts = computeRanked(next))
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = res.message,
                        )
                    }
                }
            }
        }
    }

    fun setDiscoveryMode(mode: ExploreDiscoveryMode) {
        if (_uiState.value.discoveryMode == mode) return
        _uiState.update { state ->
            val next = state.copy(discoveryMode = mode)
            next.copy(rankedPosts = computeRanked(next))
        }
    }

    fun setFilter(filter: ExploreFilter) {
        _uiState.update { state ->
            val next = state.copy(filter = filter, depthOnly = false, showAccountsOnly = false)
            next.copy(rankedPosts = computeRanked(next))
        }
    }

    fun setDepthOnly(enabled: Boolean) {
        _uiState.update { state ->
            val next = state.copy(
                depthOnly = enabled,
                showAccountsOnly = false,
                filter = if (enabled) ExploreFilter.PHOTOS else ExploreFilter.ALL,
            )
            next.copy(rankedPosts = computeRanked(next))
        }
    }

    fun setShowAccountsOnly(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(showAccountsOnly = enabled, depthOnly = false)
        }
        if (enabled && _uiState.value.matchingUsers.isEmpty()) {
            fetchMatchingUsers(_uiState.value.query)
        }
    }

    fun onQueryChanged(raw: String) {
        _uiState.update { state ->
            val next = state.copy(query = raw)
            next.copy(rankedPosts = computeRanked(next))
        }
        userSearchJob?.cancel()
        val clean = raw.trim()
        if (clean.isEmpty() && !_uiState.value.showAccountsOnly) {
            _uiState.update { it.copy(matchingUsers = emptyList(), isSearchingUsers = false) }
            return
        }
        userSearchJob = viewModelScope.launch {
            delay(220L)
            fetchMatchingUsers(clean)
        }
    }

    private fun fetchMatchingUsers(query: String) {
        userSearchJob?.cancel()
        userSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingUsers = true) }
            when (val res = repository.searchUsers(query)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(matchingUsers = res.data, isSearchingUsers = false) }
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isSearchingUsers = false) }
                }
            }
        }
    }

    fun selectVibe(vibe: AiVibePreset?) {
        val current = _uiState.value
        val nextVibe = if (current.activeVibe?.id == vibe?.id) null else vibe
        vibeJob?.cancel()
        if (nextVibe == null) {
            _uiState.update { state ->
                val next = state.copy(activeVibe = null, aiAssist = null, isExpandingAi = false)
                next.copy(rankedPosts = computeRanked(next))
            }
            return
        }

        _uiState.update { state ->
            val next = state.copy(activeVibe = nextVibe, isExpandingAi = true)
            next.copy(rankedPosts = computeRanked(next))
        }
        vibeJob = viewModelScope.launch {
            val assist = aiStudioRepository.assistExploreQuery(nextVibe.query)
            _uiState.update { state ->
                val next = state.copy(aiAssist = assist, isExpandingAi = false)
                next.copy(rankedPosts = computeRanked(next))
            }
        }
    }

    fun toggleLike(postId: String) {
        val target = _uiState.value.posts.firstOrNull { it.id == postId } ?: return
        val optimisticLiked = !target.isLikedByMe
        val optimisticCount = (target.likeCount + if (optimisticLiked) 1 else -1).coerceAtLeast(0)
        updatePost(postId) { it.copy(isLikedByMe = optimisticLiked, likeCount = optimisticCount) }

        if (optimisticLiked) {
            viewModelScope.launch {
                repository.recordPostInteraction(
                    authorUsername = target.authorUsername,
                    isVideo = target.mediaType == MediaType.VIDEO,
                    dwellSeconds = 3L,
                    wasLiked = true,
                    wasSkipped = false,
                )
            }
        }

        viewModelScope.launch {
            when (val res = repository.toggleLike(postId)) {
                is AppResult.Success -> {
                    updatePost(postId) {
                        it.copy(isLikedByMe = res.data.first, likeCount = res.data.second)
                    }
                }
                is AppResult.Error -> {
                    updatePost(postId) {
                        it.copy(isLikedByMe = target.isLikedByMe, likeCount = target.likeCount)
                    }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun toggleSave(postId: String) {
        val target = _uiState.value.posts.firstOrNull { it.id == postId } ?: return
        val optimisticSaved = !target.isSavedByMe
        updatePost(postId) { it.copy(isSavedByMe = optimisticSaved) }

        viewModelScope.launch {
            when (val res = repository.toggleSavePost(postId)) {
                is AppResult.Success -> {
                    updatePost(postId) { it.copy(isSavedByMe = res.data) }
                    _events.tryEmit(if (res.data) "Saved to collection." else "Removed from saved.")
                }
                is AppResult.Error -> {
                    updatePost(postId) { it.copy(isSavedByMe = target.isSavedByMe) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun toggleFollowCreator(userId: String, username: String, onFollowChanged: () -> Unit = {}) {
        if (userId in _uiState.value.followingInProgressIds) return
        viewModelScope.launch {
            _uiState.update { it.copy(followingInProgressIds = it.followingInProgressIds + userId) }
            when (val res = repository.toggleFollow(userId)) {
                is AppResult.Success -> {
                    val result = res.data
                    _uiState.update { state ->
                        val nextFollowed = if (result.isFollowing) {
                            state.followedUserIds + userId
                        } else {
                            state.followedUserIds - userId
                        }
                        val nextRequested = if (result.isRequested) {
                            state.requestedUserIds + userId
                        } else {
                            state.requestedUserIds - userId
                        }
                        val next = state.copy(
                            followingInProgressIds = state.followingInProgressIds - userId,
                            followedUserIds = nextFollowed,
                            requestedUserIds = nextRequested,
                        )
                        next.copy(rankedPosts = computeRanked(next))
                    }
                    val feedback = when {
                        result.isFollowing -> "Now following @$username."
                        result.isRequested -> "Follow request sent to @$username."
                        else -> "Unfollowed @$username."
                    }
                    _events.tryEmit(feedback)
                    onFollowChanged()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(followingInProgressIds = it.followingInProgressIds - userId) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    private fun updatePost(postId: String, transform: (PostItem) -> PostItem) {
        _uiState.update { state ->
            val updated = state.posts.map { post ->
                if (post.id == postId) transform(post) else post
            }
            val next = state.copy(posts = updated)
            next.copy(rankedPosts = computeRanked(next))
        }
    }

    private fun computeRanked(state: DiscoverUiState): List<RankedExplorePost> {
        val byType = when {
            state.depthOnly -> state.posts.filter { it.mediaType == MediaType.IMAGE }
            state.filter == ExploreFilter.ALL -> state.posts
            state.filter == ExploreFilter.PHOTOS -> state.posts.filter { it.mediaType == MediaType.IMAGE }
            else -> state.posts.filter { it.mediaType == MediaType.VIDEO }
        }
        val q = state.query.trim().lowercase()
        val byQuery = if (q.isEmpty()) {
            byType
        } else {
            byType.filter { post ->
                post.caption.lowercase().contains(q) ||
                    post.authorUsername.lowercase().contains(q) ||
                    post.location.lowercase().contains(q)
            }
        }
        val byModePool = if (state.discoveryMode == ExploreDiscoveryMode.FOLLOWING) {
            byQuery.filter { it.userId in state.followedUserIds }
        } else {
            byQuery
        }
        val vibe = state.activeVibe
        if (vibe == null) {
            return TrendingPopularityScorer.rankPersonalizedDiscovery(
                posts = byModePool,
                followedUserIds = state.followedUserIds,
                closeFriendUserIds = state.closeFriendUserIds,
                topEngagedAuthors = currentTelemetry.topEngagedAuthors,
                photoAffinityPercent = currentTelemetry.photoAffinityPercent,
                mode = state.discoveryMode,
            ).map { scored ->
                RankedExplorePost(
                    post = scored.post,
                    matchReason = scored.reasonLabel,
                    trendingScore = scored.displayScore,
                )
            }
        }
        return aiStudioRepository.rankExplorePosts(
            posts = byModePool,
            query = vibe.query,
            assist = state.aiAssist,
            preferVideo = vibe.preferVideo,
        ).map { ranked ->
            val reason = when {
                ranked.post.userId in state.followedUserIds && !ranked.matchReason.isNullOrBlank() ->
                    "Following · ${ranked.matchReason}"
                else -> ranked.matchReason
            }
            ranked.copy(
                matchReason = reason,
                trendingScore = TrendingPopularityScorer.scorePost(ranked.post).displayScore,
            )
        }
    }

    class Factory(
        private val repository: MonogramRepository,
        private val aiStudioRepository: AiStudioRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DiscoverViewModel(repository, aiStudioRepository) as T
    }
}
