package de.alldebrid.material.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.alldebrid.material.data.local.AppAccentColor
import de.alldebrid.material.data.local.AppSettings
import de.alldebrid.material.data.local.DownloaderPreference
import de.alldebrid.material.data.local.PlayerPreference
import de.alldebrid.material.data.local.SettingsRepository
import de.alldebrid.material.data.local.ThemeMode
import de.alldebrid.material.data.model.ApiResult
import de.alldebrid.material.data.model.PinData
import de.alldebrid.material.data.repository.AllDebridRepository
import de.alldebrid.material.data.repository.AuthState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AccountUiState(
    val pinData: PinData? = null,
    val pinRemainingSeconds: Int = 0,
    val isPinLoading: Boolean = false,
    val isManualKeyLoading: Boolean = false,
    val isRefreshingUser: Boolean = false,
    val manualApiKeyInput: String = "",
    val showManualApiKeyForm: Boolean = false,
    val verifResendable: Boolean = true,
    val verifResentMessage: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

class AccountViewModel(
    private val repository: AllDebridRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val authState: StateFlow<AuthState> = repository.authState

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    private val _uiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    private var pinPollingJob: Job? = null
    private var verifPollingJob: Job? = null

    fun startPinLogin() {
        cancelPinLogin()
        viewModelScope.launch {
            _uiState.update { it.copy(isPinLoading = true, errorMessage = null, infoMessage = null) }
            when (val res = repository.api.getPin()) {
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isPinLoading = false, errorMessage = "${res.code}: ${res.message}")
                    }
                }
                is ApiResult.Success -> {
                    val pin = res.data
                    _uiState.update {
                        it.copy(
                            isPinLoading = false,
                            pinData = pin,
                            pinRemainingSeconds = pin.expiresIn
                        )
                    }
                    startPinPolling(pin)
                }
            }
        }
    }

    private fun startPinPolling(pinData: PinData) {
        pinPollingJob?.cancel()
        pinPollingJob = viewModelScope.launch {
            var remaining = pinData.expiresIn
            var secondsSinceLastCheck = 0
            while (isActive && remaining > 0) {
                delay(1_000L)
                remaining -= 1
                secondsSinceLastCheck += 1
                _uiState.update { it.copy(pinRemainingSeconds = remaining) }

                if (secondsSinceLastCheck >= 4) {
                    secondsSinceLastCheck = 0
                    when (val check = repository.api.checkPin(pinData.pin, pinData.check)) {
                        is ApiResult.Error -> {
                            if (check.code == "PIN_EXPIRED" || check.code == "PIN_INVALID") {
                                _uiState.update {
                                    it.copy(
                                        pinData = null,
                                        pinRemainingSeconds = 0,
                                        errorMessage = check.message
                                    )
                                }
                                return@launch
                            }
                        }
                        is ApiResult.Success -> {
                            val d = check.data
                            remaining = d.expiresIn
                            _uiState.update { it.copy(pinRemainingSeconds = remaining) }
                            if (d.activated && !d.apiKey.isNullOrBlank()) {
                                _uiState.update { it.copy(pinData = null, pinRemainingSeconds = 0) }
                                val signInRes = repository.signInWithApiKey(d.apiKey)
                                if (signInRes is ApiResult.Error) {
                                    _uiState.update { it.copy(errorMessage = signInRes.message) }
                                    if (signInRes.code == "AUTH_BLOCKED" && !signInRes.verifToken.isNullOrBlank()) {
                                        startVerificationPolling(signInRes.verifToken)
                                    }
                                }
                                return@launch
                            }
                        }
                    }
                }
            }
            if (remaining <= 0) {
                _uiState.update { it.copy(pinData = null, pinRemainingSeconds = 0) }
            }
        }
    }

    fun cancelPinLogin() {
        pinPollingJob?.cancel()
        pinPollingJob = null
        _uiState.update { it.copy(pinData = null, pinRemainingSeconds = 0, isPinLoading = false) }
    }

    fun toggleManualApiKeyForm() {
        _uiState.update { it.copy(showManualApiKeyForm = !it.showManualApiKeyForm, errorMessage = null) }
    }

    fun updateManualApiKeyInput(value: String) {
        _uiState.update { it.copy(manualApiKeyInput = value) }
    }

    fun submitManualApiKey() {
        val key = _uiState.value.manualApiKeyInput.trim()
        if (key.isEmpty()) return
        cancelPinLogin()
        viewModelScope.launch {
            _uiState.update { it.copy(isManualKeyLoading = true, errorMessage = null) }
            when (val res = repository.signInWithApiKey(key)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isManualKeyLoading = false,
                            manualApiKeyInput = "",
                            showManualApiKeyForm = false
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isManualKeyLoading = false, errorMessage = "${res.code}: ${res.message}")
                    }
                    if (res.code == "AUTH_BLOCKED" && !res.verifToken.isNullOrBlank()) {
                        startVerificationPolling(res.verifToken)
                    }
                }
            }
        }
    }

    fun startVerificationPolling(token: String) {
        verifPollingJob?.cancel()
        verifPollingJob = viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                when (val res = repository.api.checkEmailVerification(token)) {
                    is ApiResult.Error -> {
                        _uiState.update { it.copy(errorMessage = res.message) }
                        return@launch
                    }
                    is ApiResult.Success -> {
                        val d = res.data
                        _uiState.update { it.copy(verifResendable = d.resendable) }
                        when (d.verif) {
                            "allowed" -> {
                                val approvedKey = d.apiKey
                                if (!approvedKey.isNullOrBlank()) {
                                    repository.signInWithApiKey(approvedKey)
                                } else {
                                    repository.refreshUser()
                                }
                                return@launch
                            }
                            "denied" -> {
                                repository.logout()
                                _uiState.update { it.copy(errorMessage = "Login verification denied") }
                                return@launch
                            }
                        }
                    }
                }
            }
        }
    }

    fun resendVerificationEmail(token: String, pendingApiKey: String?) {
        viewModelScope.launch {
            when (val res = repository.api.resendEmailVerification(token, pendingApiKey)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(verifResendable = false, verifResentMessage = true) }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(errorMessage = res.message) }
                }
            }
        }
    }

    fun refreshUser() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingUser = true, errorMessage = null) }
            val res = repository.refreshUser()
            if (res is ApiResult.Error) {
                _uiState.update { it.copy(errorMessage = res.message) }
                if (res.code == "AUTH_BLOCKED" && !res.verifToken.isNullOrBlank()) {
                    startVerificationPolling(res.verifToken)
                }
            }
            _uiState.update { it.copy(isRefreshingUser = false) }
        }
    }

    fun clearNotification(code: String) {
        viewModelScope.launch {
            when (val res = repository.api.clearNotification(code)) {
                is ApiResult.Success -> repository.refreshUser()
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun logout() {
        cancelPinLogin()
        verifPollingJob?.cancel()
        repository.logout()
        _uiState.update { AccountUiState() }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    }

    fun setAccentColor(color: AppAccentColor) {
        viewModelScope.launch { settingsRepository.setAccentColor(color) }
    }

    fun setGlassDesign(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setGlassDesign(enabled) }
    }

    fun setShowNavLabels(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowNavLabels(enabled) }
    }

    fun setPlayerPreference(preference: PlayerPreference) {
        viewModelScope.launch { settingsRepository.setPlayerPreference(preference) }
    }

    fun setDownloaderPreference(preference: DownloaderPreference) {
        viewModelScope.launch { settingsRepository.setDownloaderPreference(preference) }
    }

    fun setClipboardDetection(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setClipboardDetection(enabled) }
    }

    fun setMagnetNotifications(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setMagnetNotifications(enabled) }
    }

    fun setAutoUpdateCheck(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoUpdateCheck(enabled) }
    }

    fun setIncludePrereleases(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setIncludePrereleases(enabled) }
    }

    override fun onCleared() {
        super.onCleared()
        pinPollingJob?.cancel()
        verifPollingJob?.cancel()
    }

    class Factory(
        private val repository: AllDebridRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AccountViewModel(repository, settingsRepository) as T
        }
    }
}
