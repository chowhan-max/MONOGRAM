package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AiExploreAssistResult
import com.example.data.AiStudioRepository
import com.example.data.AiVibePreset
import com.example.data.MonogramRepository
import com.example.data.RankedExplorePost
import com.example.domain.AppResult
import com.example.domain.ExploreFilter
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.PublicProfile
import com.example.domain.TrendingPopularityScorer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val exploreFilter: ExploreFilter = ExploreFilter.ALL,
    val isAiVibeMode: Boolean = true,
    val activeVibe: AiVibePreset? = null,
    val aiAssist: AiExploreAssistResult? = null,
    val isExpandingAi: Boolean = false,
    val userResults: List<PublicProfile> = emptyList(),
    val explorePosts: List<PostItem> = emptyList(),
    val rankedExplorePosts: List<RankedExplorePost> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    val filteredExplorePosts: List<PostItem>
        get() = rankedExplorePosts.map { it.post }
}

class SearchViewModel(
    private val repository: MonogramRepository,
    private val aiStudioRepository: AiStudioRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var aiExpandJob: Job? = null

    init {
        viewModelScope.launch {
            repository.sessionFlow.collect { session ->
                if (session != null) {
                    _uiState.update { state ->
                        val updatedPosts = state.explorePosts.map { post ->
                            if (post.userId == session.userId) {
                                post.copy(authorUsername = session.username, authorAvatarUrl = session.avatarUrl)
                            } else {
                                post
                            }
                        }
                        val updatedUsers = state.userResults.map { user ->
                            if (user.id == session.userId) {
                                user.copy(username = session.username, avatarUrl = session.avatarUrl)
                            } else {
                                user
                            }
                        }
                        val next = state.copy(explorePosts = updatedPosts, userResults = updatedUsers)
                        next.copy(rankedExplorePosts = computeRanked(next))
                    }
                }
            }
        }
        refresh()
    }

    fun setExploreFilter(filter: ExploreFilter) {
        _uiState.update { state ->
            val next = state.copy(exploreFilter = filter)
            next.copy(rankedExplorePosts = computeRanked(next))
        }
    }

    fun toggleAiVibeMode() {
        _uiState.update { state ->
            val enabled = !state.isAiVibeMode
            val next = state.copy(
                isAiVibeMode = enabled,
                activeVibe = if (enabled) state.activeVibe else null,
                aiAssist = if (enabled) state.aiAssist else null,
            )
            next.copy(rankedExplorePosts = computeRanked(next))
        }
        val current = _uiState.value
        val activeQuery = current.activeVibe?.query ?: current.query
        if (current.isAiVibeMode && activeQuery.trim().length >= 2) {
            triggerAiExpansion(activeQuery)
        }
    }

    fun selectVibe(vibe: AiVibePreset?) {
        val current = _uiState.value
        val nextVibe = if (current.activeVibe?.id == vibe?.id) null else vibe
        _uiState.update { state ->
            val next = state.copy(
                isAiVibeMode = true,
                activeVibe = nextVibe,
                query = nextVibe?.label ?: "",
                aiAssist = if (nextVibe == null) null else state.aiAssist,
            )
            next.copy(rankedExplorePosts = computeRanked(next))
        }
        if (nextVibe != null) {
            triggerAiExpansion(nextVibe.query)
        } else {
            aiExpandJob?.cancel()
            _uiState.update { it.copy(isExpandingAi = false, aiAssist = null) }
        }
    }

    fun onQueryChanged(raw: String) {
        val clean = raw.replace("\n", "").take(80)
        _uiState.update { state ->
            val next = state.copy(
                query = clean,
                activeVibe = null,
                aiAssist = if (clean.isBlank()) null else state.aiAssist,
                errorMessage = null,
            )
            next.copy(rankedExplorePosts = computeRanked(next))
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(250L)
            executeUserSearch(clean.take(30))
        }

        if (_uiState.value.isAiVibeMode && clean.trim().length >= 2) {
            triggerAiExpansion(clean)
        } else {
            aiExpandJob?.cancel()
            _uiState.update { state ->
                val next = state.copy(isExpandingAi = false, aiAssist = null)
                next.copy(rankedExplorePosts = computeRanked(next))
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val postsRes = repository.loadHomeFeed(onlyFollowing = false)
            val usersRes = repository.searchUsers(_uiState.value.query.take(30))
            _uiState.update { state ->
                val next = state.copy(
                    explorePosts = (postsRes as? AppResult.Success)?.data ?: state.explorePosts,
                    userResults = (usersRes as? AppResult.Success)?.data ?: state.userResults,
                    isLoading = false,
                    errorMessage = (postsRes as? AppResult.Error)?.message
                        ?: (usersRes as? AppResult.Error)?.message,
                )
                next.copy(rankedExplorePosts = computeRanked(next))
            }
        }
    }

    private fun triggerAiExpansion(rawQuery: String) {
        aiExpandJob?.cancel()
        aiExpandJob = viewModelScope.launch {
            delay(280L)
            _uiState.update { it.copy(isExpandingAi = true) }
            val assist = aiStudioRepository.assistExploreQuery(rawQuery)
            _uiState.update { state ->
                val next = state.copy(
                    aiAssist = assist,
                    isExpandingAi = false,
                )
                next.copy(rankedExplorePosts = computeRanked(next))
            }
        }
    }

    private fun computeRanked(state: SearchUiState): List<RankedExplorePost> {
        val byType = when (state.exploreFilter) {
            ExploreFilter.ALL -> state.explorePosts
            ExploreFilter.PHOTOS -> state.explorePosts.filter { it.mediaType == MediaType.IMAGE }
            ExploreFilter.VIDEOS -> state.explorePosts.filter { it.mediaType == MediaType.VIDEO }
        }
        val activeQuery = state.activeVibe?.query ?: state.query
        val clean = activeQuery.trim().lowercase()
        if (clean.isEmpty()) {
            return TrendingPopularityScorer.rankPosts(byType).map { scored ->
                RankedExplorePost(
                    post = scored.post,
                    matchReason = null,
                    trendingScore = scored.trendingScore.displayScore,
                )
            }
        }
        if (!state.isAiVibeMode) {
            return byType.filter {
                it.caption.lowercase().contains(clean) ||
                    it.authorUsername.lowercase().contains(clean) ||
                    it.location.lowercase().contains(clean)
            }.map { RankedExplorePost(post = it, matchReason = null) }
        }
        return aiStudioRepository.rankExplorePosts(
            posts = byType,
            query = activeQuery,
            assist = state.aiAssist,
            preferVideo = state.activeVibe?.preferVideo == true,
        )
    }

    private fun executeUserSearch(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.searchUsers(query)) {
                is AppResult.Success -> _uiState.update { it.copy(userResults = res.data, isLoading = false) }
                is AppResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    class Factory(
        private val repository: MonogramRepository,
        private val aiStudioRepository: AiStudioRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SearchViewModel(repository, aiStudioRepository) as T
    }
}
