package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.MonogramRepository
import com.example.domain.AppResult
import com.example.domain.DeveloperCommentItem
import com.example.domain.DeveloperReportItem
import com.example.domain.DeveloperUserAccount
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.StoryGroup
import com.example.domain.StoryItem
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DeveloperMonitorTab(val label: String) {
    POSTS("Posts"),
    REELS("Reels"),
    STORIES("Stories"),
    ACCOUNTS("Accounts"),
    MODERATION("Comments & Reports"),
}

enum class DeveloperPostFilter(val label: String) {
    ALL("All"),
    PRIVATE_ONLY("Private Only"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
}

data class DeveloperMonitorUiState(
    val activeTab: DeveloperMonitorTab = DeveloperMonitorTab.POSTS,
    val postFilter: DeveloperPostFilter = DeveloperPostFilter.ALL,
    val searchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val posts: List<PostItem> = emptyList(),
    val storyGroups: List<StoryGroup> = emptyList(),
    val users: List<DeveloperUserAccount> = emptyList(),
    val comments: List<DeveloperCommentItem> = emptyList(),
    val reports: List<DeveloperReportItem> = emptyList(),
    val busyIds: Set<String> = emptySet(),
    val activeStoryViewerGroup: StoryGroup? = null,
) {
    val allStories: List<StoryItem>
        get() = storyGroups.flatMap { it.stories }

    val allReels: List<PostItem>
        get() = posts.filter { it.mediaType == MediaType.VIDEO }

    val privatePostCount: Int
        get() = posts.count { it.isPrivate || it.authorIsPrivateAccount }

    val privateAccountCount: Int
        get() = users.count { it.isPrivate }
}

class DeveloperMonitorViewModel(
    private val repository: MonogramRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeveloperMonitorUiState())
    val uiState: StateFlow<DeveloperMonitorUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        refresh(initial = true)
    }

    fun selectTab(tab: DeveloperMonitorTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectPostFilter(filter: DeveloperPostFilter) {
        _uiState.update { it.copy(postFilter = filter) }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query.take(64)) }
    }

    fun openStoryGroup(group: StoryGroup) {
        _uiState.update { it.copy(activeStoryViewerGroup = group) }
    }

    fun closeStoryViewer() {
        _uiState.update { it.copy(activeStoryViewerGroup = null) }
    }

    fun refresh(initial: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = initial && it.posts.isEmpty() && it.users.isEmpty(),
                    isRefreshing = !initial,
                    errorMessage = null,
                )
            }
            coroutineScope {
                val postsDeferred = async { repository.loadHomeFeed(onlyFollowing = false) }
                val storiesDeferred = async { repository.loadActiveStories() }
                val usersDeferred = async { repository.loadDeveloperAllUsers() }
                val commentsDeferred = async { repository.loadDeveloperRecentComments(120) }
                val reportsDeferred = async { repository.loadDeveloperReports() }

                val postsRes = postsDeferred.await()
                val storiesRes = storiesDeferred.await()
                val usersRes = usersDeferred.await()
                val commentsRes = commentsDeferred.await()
                val reportsRes = reportsDeferred.await()

                val firstError = listOf(postsRes, storiesRes, usersRes, commentsRes, reportsRes)
                    .filterIsInstance<AppResult.Error>()
                    .firstOrNull()
                    ?.message

                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = if (postsRes is AppResult.Error && usersRes is AppResult.Error) firstError else null,
                        posts = (postsRes as? AppResult.Success)?.data ?: state.posts,
                        storyGroups = (storiesRes as? AppResult.Success)?.data ?: state.storyGroups,
                        users = (usersRes as? AppResult.Success)?.data ?: state.users,
                        comments = (commentsRes as? AppResult.Success)?.data ?: state.comments,
                        reports = (reportsRes as? AppResult.Success)?.data ?: state.reports,
                    )
                }
            }
        }
    }

    fun deletePost(postId: String, onMutated: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyIds = it.busyIds + postId) }
            when (val res = repository.deleteOwnPost(postId)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            busyIds = state.busyIds - postId,
                            posts = state.posts.filterNot { it.id == postId },
                            comments = state.comments.filterNot { it.postId == postId },
                            reports = state.reports.filterNot { it.targetPostId == postId },
                        )
                    }
                    _events.tryEmit("Post removed.")
                    onMutated()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(busyIds = it.busyIds - postId) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun deleteStory(storyId: String, onMutated: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyIds = it.busyIds + storyId) }
            when (val res = repository.deleteOwnStory(storyId)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        val updatedGroups = state.storyGroups.mapNotNull { group ->
                            val remaining = group.stories.filterNot { it.id == storyId }
                            if (remaining.isEmpty()) null else group.copy(stories = remaining)
                        }
                        val updatedActive = state.activeStoryViewerGroup?.let { active ->
                            updatedGroups.firstOrNull { it.userId == active.userId }
                        }
                        state.copy(
                            busyIds = state.busyIds - storyId,
                            storyGroups = updatedGroups,
                            activeStoryViewerGroup = updatedActive,
                        )
                    }
                    _events.tryEmit("Story removed.")
                    onMutated()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(busyIds = it.busyIds - storyId) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun deleteComment(commentId: String, onMutated: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyIds = it.busyIds + commentId) }
            when (val res = repository.deleteOwnComment(commentId)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            busyIds = state.busyIds - commentId,
                            comments = state.comments.filterNot { it.id == commentId },
                        )
                    }
                    _events.tryEmit("Comment removed.")
                    onMutated()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(busyIds = it.busyIds - commentId) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun setUserSuspended(userId: String, suspend: Boolean, onMutated: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyIds = it.busyIds + userId) }
            when (val res = repository.setUserSuspended(userId, suspend)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            busyIds = state.busyIds - userId,
                            users = state.users.map { u ->
                                if (u.id == userId) u.copy(isSuspended = suspend) else u
                            },
                        )
                    }
                    _events.tryEmit(if (suspend) "Account suspended and signed out." else "Account restored.")
                    onMutated()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(busyIds = it.busyIds - userId) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun deleteUserAccount(userId: String, onMutated: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyIds = it.busyIds + userId) }
            when (val res = repository.deleteUserAccount(userId)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            busyIds = state.busyIds - userId,
                            users = state.users.filterNot { it.id == userId },
                            posts = state.posts.filterNot { it.userId == userId },
                            storyGroups = state.storyGroups.filterNot { it.userId == userId },
                            comments = state.comments.filterNot { it.userId == userId },
                            reports = state.reports.filterNot { it.targetUserId == userId || it.reporterId == userId },
                        )
                    }
                    _events.tryEmit("Account permanently deleted.")
                    onMutated()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(busyIds = it.busyIds - userId) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    class Factory(private val repository: MonogramRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DeveloperMonitorViewModel(repository) as T
    }
}
