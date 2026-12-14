package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.MonogramRepository
import com.example.data.SessionStore
import com.example.data.SupabaseConfig
import com.example.domain.AppResult
import com.example.domain.AuthCrypto
import com.example.domain.BackdropConfig
import com.example.domain.FounderInviteStatus
import com.example.domain.FounderPassState
import com.example.domain.PasskeyConfig
import com.example.domain.PasskeyType
import com.example.domain.ThemeMode
import com.example.domain.UserSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class AuthMode {
    CLAIM,
    LOGIN,
}

sealed interface SessionState {
    data object Loading : SessionState
    data object NeedsSetup : SessionState
    data object Unauthenticated : SessionState
    data class Authenticated(val session: UserSession) : SessionState
}

data class AuthFormState(
    val mode: AuthMode = AuthMode.CLAIM,
    val usernameInput: String = "",
    val pinInput: String = "",
    val founderCodeInput: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
) {
    val normalizedPreview: String
        get() = AuthCrypto.normalizeUsername(usernameInput)

    val isRareShortHandle: Boolean
        get() = mode == AuthMode.CLAIM && normalizedPreview.length in 3..4

    val hasValidFounderCode: Boolean
        get() = SessionStore.isValidFounderCodeFormat(founderCodeInput)

    val liveQueuePosition: Int
        get() = if (normalizedPreview.isBlank()) {
            0
        } else {
            24 + (abs(normalizedPreview.hashCode()) % 180)
        }
}

data class DeveloperVaultState(
    val isOpen: Boolean = false,
    val isCheckingStatus: Boolean = false,
    val isClaimed: Boolean = true,
    val passwordInput: String = "",
    val confirmPasswordInput: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

class SessionViewModel(
    private val repository: MonogramRepository,
) : ViewModel() {

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Loading)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    private val _authForm = MutableStateFlow(AuthFormState())
    val authForm: StateFlow<AuthFormState> = _authForm.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _passkeyUnlockError = MutableStateFlow<String?>(null)
    val passkeyUnlockError: StateFlow<String?> = _passkeyUnlockError.asStateFlow()

    private val _developerVault = MutableStateFlow(DeveloperVaultState())
    val developerVault: StateFlow<DeveloperVaultState> = _developerVault.asStateFlow()

    private val _isDeveloperFaceLocked = MutableStateFlow(false)
    val isDeveloperFaceLocked: StateFlow<Boolean> = _isDeveloperFaceLocked.asStateFlow()

    private val _developerFaceLockError = MutableStateFlow<String?>(null)
    val developerFaceLockError: StateFlow<String?> = _developerFaceLockError.asStateFlow()

    private val _isAddingAccount = MutableStateFlow(false)
    val isAddingAccount: StateFlow<Boolean> = _isAddingAccount.asStateFlow()

    private val _isDecoySandboxActive = MutableStateFlow(false)
    val isDecoySandboxActive: StateFlow<Boolean> = _isDecoySandboxActive.asStateFlow()

    private val _pendingFounderPassSession = MutableStateFlow<UserSession?>(null)
    val pendingFounderPassSession: StateFlow<UserSession?> = _pendingFounderPassSession.asStateFlow()

    private var skipInitialLockOnce = false

    val savedAccounts: StateFlow<List<UserSession>> = repository.savedAccountsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList(),
    )

    val themeMode: StateFlow<ThemeMode> = repository.themeModeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ThemeMode.DARK,
    )

    val backdropConfig: StateFlow<BackdropConfig> = repository.backdropConfigFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BackdropConfig(),
    )

    val passkeyConfig: StateFlow<PasskeyConfig> = repository.passkeyConfigFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PasskeyConfig(),
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val founderPassState: StateFlow<FounderPassState> = repository.sessionFlow
        .flatMapLatest { session ->
            if (session == null) {
                flowOf(FounderPassState())
            } else {
                repository.founderPassStateFlow(session.userId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = FounderPassState(),
        )

    init {
        observeSession()
    }

    private fun observeSession() {
        if (!SupabaseConfig.isConfigured) {
            _sessionState.value = SessionState.NeedsSetup
            return
        }
        viewModelScope.launch {
            var lastRegisteredToken: String? = null
            var checkedStartupLock = false
            repository.sessionFlow.collect { session ->
                if (session != null) {
                    if (session.sessionToken != lastRegisteredToken) {
                        lastRegisteredToken = session.sessionToken
                        viewModelScope.launch {
                            repository.registerCurrentDevice()
                            repository.syncFcmToken()
                        }
                        viewModelScope.launch { repository.ensureFounderPassesInitialized(session.userId) }
                    }
                    if (!checkedStartupLock) {
                        checkedStartupLock = true
                        if (skipInitialLockOnce) {
                            skipInitialLockOnce = false
                            _isAppLocked.value = false
                            _isDeveloperFaceLocked.value = false
                        } else if (session.isDeveloper) {
                            // Developer account always requires Face verification when reopening the app
                            _isDeveloperFaceLocked.value = true
                            _isAppLocked.value = false
                        } else {
                            val cfg = repository.passkeyConfigFlow.first()
                            val appliesToUser = cfg.boundUserId.isBlank() || cfg.boundUserId == session.userId
                            _isAppLocked.value = cfg.isEnabled && cfg.lockOnOpen && appliesToUser
                            _isDeveloperFaceLocked.value = false
                        }
                    }
                    _sessionState.value = SessionState.Authenticated(session)
                } else {
                    lastRegisteredToken = null
                    checkedStartupLock = false
                    _isAddingAccount.value = false
                    _isAppLocked.value = false
                    _isDeveloperFaceLocked.value = false
                    _developerFaceLockError.value = null
                    _passkeyUnlockError.value = null
                    _pendingFounderPassSession.value = null
                    _sessionState.value = SessionState.Unauthenticated
                }
            }
        }
    }

    fun dismissFounderPassArrival() {
        _pendingFounderPassSession.value = null
    }

    fun beginAddAccount(defaultMode: AuthMode = AuthMode.LOGIN) {
        _authForm.value = AuthFormState(mode = defaultMode)
        _isAddingAccount.value = true
    }

    fun cancelAddAccount() {
        _isAddingAccount.value = false
        _authForm.value = AuthFormState()
    }

    fun switchAccount(userId: String) {
        val current = (_sessionState.value as? SessionState.Authenticated)?.session
        if (current?.userId == userId) {
            _isAddingAccount.value = false
            return
        }
        viewModelScope.launch {
            skipInitialLockOnce = true
            when (val res = repository.switchAccount(userId)) {
                is AppResult.Success -> {
                    _isAddingAccount.value = false
                    _isDecoySandboxActive.value = false
                    _authForm.value = AuthFormState()
                    _isAppLocked.value = false
                    _passkeyUnlockError.value = null
                    _developerFaceLockError.value = null
                    _isDeveloperFaceLocked.value = res.data.isDeveloper
                }
                is AppResult.Error -> {
                    skipInitialLockOnce = false
                }
            }
        }
    }

    fun removeSavedAccount(userId: String) {
        viewModelScope.launch {
            skipInitialLockOnce = true
            when (val res = repository.removeSavedAccount(userId, switchToNextIfActive = true)) {
                is AppResult.Success -> {
                    val switched = res.data
                    if (switched != null) {
                        _isAppLocked.value = false
                        _passkeyUnlockError.value = null
                        _developerFaceLockError.value = null
                        _isDeveloperFaceLocked.value = switched.isDeveloper
                    }
                }
                is AppResult.Error -> {
                    skipInitialLockOnce = false
                }
            }
        }
    }

    fun recheckConfiguration() {
        observeSession()
    }

    fun setAuthMode(mode: AuthMode) {
        _authForm.update { it.copy(mode = mode, errorMessage = null) }
    }

    fun onUsernameChanged(raw: String) {
        val sanitized = raw.replace("\n", "").take(28)
        _authForm.update { it.copy(usernameInput = sanitized, errorMessage = null) }
    }

    fun onPinChanged(raw: String) {
        // Supports strong passwords with alphabets, numbers, and symbols (up to 64 chars)
        val sanitized = raw.replace("\n", "").replace("\r", "").take(64)
        _authForm.update { it.copy(pinInput = sanitized, errorMessage = null) }
    }

    fun onFounderCodeChanged(raw: String) {
        val sanitized = raw.uppercase().replace("\n", "").replace(" ", "").take(16)
        _authForm.update { it.copy(founderCodeInput = sanitized, errorMessage = null) }
    }

    fun markFounderCodeSent(code: String) {
        val userId = (_sessionState.value as? SessionState.Authenticated)?.session?.userId ?: return
        viewModelScope.launch {
            repository.markFounderCodeStatus(userId, code, FounderInviteStatus.SENT)
        }
    }

    fun redeemFounderCode(rawCode: String, onResult: (Boolean) -> Unit = {}) {
        val userId = (_sessionState.value as? SessionState.Authenticated)?.session?.userId ?: run {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val ok = repository.redeemFounderCodeForUser(userId, rawCode)
            onResult(ok)
        }
    }

    fun submitAuth() {
        val current = _authForm.value
        if (current.isSubmitting) return

        when (AuthCrypto.validateUsername(current.usernameInput)) {
            AuthCrypto.UsernameStatus.EMPTY -> {
                _authForm.update { it.copy(errorMessage = "Enter a username to continue.") }
                return
            }
            AuthCrypto.UsernameStatus.INVALID_FORMAT -> {
                _authForm.update {
                    it.copy(errorMessage = "Use 3–24 letters, numbers, underscores, or periods only.")
                }
                return
            }
            AuthCrypto.UsernameStatus.VALID -> Unit
        }

        if (current.mode == AuthMode.CLAIM) {
            val passwordErr = AuthCrypto.validateNewPassword(current.pinInput, current.usernameInput)
            if (passwordErr != null) {
                _authForm.update { it.copy(errorMessage = passwordErr) }
                return
            }
        } else {
            if (!AuthCrypto.validateLoginSecret(current.pinInput)) {
                _authForm.update {
                    it.copy(errorMessage = "Enter your account password (or legacy PIN).")
                }
                return
            }
        }

        viewModelScope.launch {
            _authForm.update { it.copy(isSubmitting = true, errorMessage = null) }
            skipInitialLockOnce = true
            val result = when (current.mode) {
                AuthMode.CLAIM -> repository.claimUsername(current.usernameInput, current.pinInput)
                AuthMode.LOGIN -> repository.loginUsername(current.usernameInput, current.pinInput)
            }
            when (result) {
                is AppResult.Success -> {
                    if (current.mode == AuthMode.CLAIM) {
                        val validCode = current.hasValidFounderCode
                        val rareHandle = current.isRareShortHandle
                        repository.ensureFounderPassesInitialized(
                            userId = result.data.userId,
                            unlockRing = validCode,
                            redeemedCode = if (validCode) current.founderCodeInput.trim().uppercase() else null,
                            queuedHandle = if (rareHandle && !validCode) current.normalizedPreview else null,
                            queuePosition = if (rareHandle && !validCode) current.liveQueuePosition else 0,
                        )
                        _pendingFounderPassSession.value = result.data
                    }
                    _isAddingAccount.value = false
                    _authForm.value = AuthFormState()
                    _isAppLocked.value = false
                }
                is AppResult.Error -> {
                    skipInitialLockOnce = false
                    _authForm.update {
                        it.copy(isSubmitting = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun unlockWithBiometric() {
        _passkeyUnlockError.value = null
        _isDecoySandboxActive.value = false
        _isAppLocked.value = false
    }

    fun unlockWithLocalSecret(candidate: String) {
        if (candidate.isBlank()) {
            _passkeyUnlockError.value = "Connect at least 4 dots to unlock."
            return
        }
        viewModelScope.launch {
            when (val outcome = repository.verifyLocalPasskeyWithDecoy(candidate)) {
                is MonogramRepository.PasskeyVerifyOutcome.PrimaryMatch -> {
                    _passkeyUnlockError.value = null
                    _isDecoySandboxActive.value = false
                    _isAppLocked.value = false
                }
                is MonogramRepository.PasskeyVerifyOutcome.DecoyMatch -> {
                    _passkeyUnlockError.value = null
                    val targetId = outcome.targetUserId
                    val activeId = (_sessionState.value as? SessionState.Authenticated)?.session?.userId
                    val hasLinkedDecoyAccount = targetId.isNotBlank() &&
                        targetId != activeId &&
                        savedAccounts.value.any { it.userId == targetId }
                    if (hasLinkedDecoyAccount) {
                        _isDecoySandboxActive.value = false
                        skipInitialLockOnce = true
                        repository.switchAccount(targetId)
                    } else {
                        // Open completely clean, isolated Dummy Account Sandbox with zero real data
                        _isDecoySandboxActive.value = true
                    }
                    _isAppLocked.value = false
                }
                is MonogramRepository.PasskeyVerifyOutcome.NoMatch -> {
                    _passkeyUnlockError.value = when (passkeyConfig.value.type) {
                        PasskeyType.PATTERN -> "Incorrect pattern. Try again."
                        PasskeyType.PIN -> "Incorrect passkey PIN. Try again."
                        PasskeyType.PASSWORD -> "Incorrect passkey password. Try again."
                        else -> "Incorrect passkey. Try again."
                    }
                }
            }
        }
    }

    fun lockAppNow() {
        if (passkeyConfig.value.isEnabled) {
            _passkeyUnlockError.value = null
            _isDecoySandboxActive.value = false
            _isAppLocked.value = true
        }
    }

    fun savePasskey(type: PasskeyType, rawSecret: String, onMessage: (String) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.savePasskey(type, rawSecret, lockOnOpen = true)) {
                is AppResult.Success -> onMessage("${type.label} passkey enabled.")
                is AppResult.Error -> onMessage(res.message)
            }
        }
    }

    fun saveDecoyPasskey(
        type: PasskeyType,
        rawSecret: String,
        targetUserId: String,
        onMessage: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            when (val res = repository.saveDecoyPasskey(type, rawSecret, targetUserId)) {
                is AppResult.Success -> onMessage("Stealth Decoy ${type.label} saved.")
                is AppResult.Error -> onMessage(res.message)
            }
        }
    }

    fun clearDecoyPasskey(onMessage: (String) -> Unit = {}) {
        viewModelScope.launch {
            repository.clearDecoyPasskey()
            onMessage("Decoy lock removed.")
        }
    }

    fun setPasskeyLockOnOpen(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPasskeyLockOnOpen(enabled)
        }
    }

    fun clearPasskey(onMessage: (String) -> Unit = {}) {
        viewModelScope.launch {
            repository.clearPasskey()
            _isAppLocked.value = false
            onMessage("Passkey removed.")
        }
    }

    fun toggleTheme() {
        viewModelScope.launch {
            val next = if (themeMode.value == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
            repository.setThemeMode(next)
        }
    }

    fun setCustomBackdropPhoto(uri: Uri) {
        viewModelScope.launch {
            repository.setCustomBackdropPhoto(uri)
        }
    }

    fun setBackdropBlurDp(blurDp: Float) {
        viewModelScope.launch {
            repository.setBackdropBlurDp(blurDp)
        }
    }

    fun clearBackdropPhoto() {
        viewModelScope.launch {
            repository.clearBackdropPhoto()
        }
    }

    fun openDeveloperVault() {
        _developerVault.value = DeveloperVaultState(
            isOpen = true,
            isCheckingStatus = true,
        )
        viewModelScope.launch {
            when (val res = repository.getDeveloperClaimStatus()) {
                is AppResult.Success -> {
                    _developerVault.update {
                        it.copy(
                            isCheckingStatus = false,
                            isClaimed = res.data,
                            errorMessage = null,
                        )
                    }
                }
                is AppResult.Error -> {
                    _developerVault.update {
                        it.copy(
                            isCheckingStatus = false,
                            isClaimed = true,
                            errorMessage = res.message,
                        )
                    }
                }
            }
        }
    }

    fun closeDeveloperVault() {
        _developerVault.value = DeveloperVaultState()
    }

    fun onDevPasswordChanged(raw: String) {
        val sanitized = raw.replace("\n", "").replace("\r", "").take(64)
        _developerVault.update { it.copy(passwordInput = sanitized, errorMessage = null) }
    }

    fun onDevConfirmPasswordChanged(raw: String) {
        val sanitized = raw.replace("\n", "").replace("\r", "").take(64)
        _developerVault.update { it.copy(confirmPasswordInput = sanitized, errorMessage = null) }
    }

    fun validateDeveloperVaultInput(): String? {
        val current = _developerVault.value
        if (current.passwordInput.length < 6) {
            return "Enter at least 6 characters for the developer password."
        }
        if (!current.isClaimed && current.passwordInput != current.confirmPasswordInput) {
            return "Passwords do not match."
        }
        return null
    }

    fun setDeveloperVaultError(message: String) {
        _developerVault.update { it.copy(errorMessage = message) }
    }

    fun completeDeveloperAuthAfterFaceVerified() {
        val current = _developerVault.value
        if (current.isSubmitting) return
        viewModelScope.launch {
            _developerVault.update { it.copy(isSubmitting = true, errorMessage = null) }
            skipInitialLockOnce = true
            val result = if (!current.isClaimed) {
                repository.claimDeveloperAccount(current.passwordInput)
            } else {
                repository.loginDeveloperAccount("thecreator", current.passwordInput)
            }
            when (result) {
                is AppResult.Success -> {
                    _isAddingAccount.value = false
                    _developerVault.value = DeveloperVaultState()
                    _authForm.value = AuthFormState()
                    _isDeveloperFaceLocked.value = false
                    _developerFaceLockError.value = null
                }
                is AppResult.Error -> {
                    skipInitialLockOnce = false
                    _developerVault.update {
                        it.copy(isSubmitting = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun unlockDeveloperWithFace() {
        _developerFaceLockError.value = null
        _isDeveloperFaceLocked.value = false
    }

    fun setDeveloperFaceLockError(message: String) {
        _developerFaceLockError.value = message
    }

    fun lockDeveloperNow() {
        val state = _sessionState.value
        if (state is SessionState.Authenticated && state.session.isDeveloper) {
            _developerFaceLockError.value = null
            _isDeveloperFaceLocked.value = true
        }
    }

    fun logout() {
        viewModelScope.launch {
            _isAddingAccount.value = false
            _isDecoySandboxActive.value = false
            _isAppLocked.value = false
            _isDeveloperFaceLocked.value = false
            _developerFaceLockError.value = null
            _passkeyUnlockError.value = null
            repository.logout()
            _authForm.value = AuthFormState(mode = AuthMode.LOGIN)
        }
    }

    fun onAccountDeleted() {
        _isAddingAccount.value = false
        _isDecoySandboxActive.value = false
        _isAppLocked.value = false
        _isDeveloperFaceLocked.value = false
        _developerFaceLockError.value = null
        _passkeyUnlockError.value = null
        _authForm.value = AuthFormState(mode = AuthMode.CLAIM)
    }

    class Factory(private val repository: MonogramRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SessionViewModel(repository) as T
    }
}
