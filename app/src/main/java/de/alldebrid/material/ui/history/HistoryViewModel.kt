package de.alldebrid.material.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.alldebrid.material.data.local.AppSettings
import de.alldebrid.material.data.local.SettingsRepository
import de.alldebrid.material.data.model.ApiResult
import de.alldebrid.material.data.model.UnlockedLink
import de.alldebrid.material.data.model.UserLinkItem
import de.alldebrid.material.data.repository.AllDebridRepository
import de.alldebrid.material.data.repository.AuthState
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistorySubTab { SAVED, HISTORY }

enum class HistoryActionType { DOWNLOAD, STREAM, COPY }

data class PendingHistoryAction(
    val actionType: HistoryActionType,
    val unlocked: UnlockedLink
)

data class HistoryUiState(
    val selectedTab: HistorySubTab = HistorySubTab.SAVED,
    val searchQuery: String = "",
    val savedLinks: List<UserLinkItem> = emptyList(),
    val historyLinks: List<UserLinkItem> = emptyList(),
    val isLoading: Boolean = false,
    val busyLink: String? = null,
    val pendingAction: PendingHistoryAction? = null,
    val errorMessage: String? = null,
    val savedToastName: String? = null
) {
    val displayedItems: List<UserLinkItem>
        get() {
            val base = when (selectedTab) {
                HistorySubTab.SAVED -> savedLinks
                HistorySubTab.HISTORY -> historyLinks
            }
            val q = searchQuery.trim()
            if (q.isEmpty()) return base
            return base.filter {
                it.filename.contains(q, ignoreCase = true) ||
                    it.host.contains(q, ignoreCase = true) ||
                    it.link.contains(q, ignoreCase = true)
            }
        }
}

class HistoryViewModel(
    private val repository: AllDebridRepository,
    settingsRepository: SettingsRepository
) : ViewModel() {

    val authState: StateFlow<AuthState> = repository.authState

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    fun loadAll() {
        if (!repository.isLoggedIn) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val savedDeferred = async { repository.api.getSavedLinks() }
            val historyDeferred = async { repository.api.getHistory() }

            val savedRes = savedDeferred.await()
            val historyRes = historyDeferred.await()

            val error = (savedRes as? ApiResult.Error)?.let { "${it.code}: ${it.message}" }
                ?: (historyRes as? ApiResult.Error)?.let { "${it.code}: ${it.message}" }

            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    savedLinks = (savedRes as? ApiResult.Success)?.data?.sortedByDescending { it.date }
                        ?: state.savedLinks,
                    historyLinks = (historyRes as? ApiResult.Success)?.data?.sortedByDescending { it.date }
                        ?: state.historyLinks,
                    errorMessage = error
                )
            }
        }
    }

    fun selectTab(tab: HistorySubTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun unlockAndPerform(item: UserLinkItem, actionType: HistoryActionType) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyLink = item.link, errorMessage = null) }
            when (val res = repository.api.unlockLink(item.link)) {
                is ApiResult.Error -> {
                    _uiState.update { it.copy(busyLink = null, errorMessage = "${res.code}: ${res.message}") }
                }
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            busyLink = null,
                            pendingAction = PendingHistoryAction(actionType, res.data)
                        )
                    }
                }
            }
        }
    }

    fun saveFromHistory(item: UserLinkItem) {
        viewModelScope.launch {
            when (val res = repository.api.saveLinks(listOf(item.link))) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(savedToastName = item.filename.ifBlank { item.link }) }
                    loadAll()
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(errorMessage = "${res.code}: ${res.message}") }
                }
            }
        }
    }

    fun deleteSavedLink(item: UserLinkItem) {
        viewModelScope.launch {
            when (val res = repository.api.deleteSavedLinks(listOf(item.link))) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(savedLinks = state.savedLinks.filterNot { it.link == item.link })
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(errorMessage = "${res.code}: ${res.message}") }
                }
            }
        }
    }

    fun purgeHistory() {
        viewModelScope.launch {
            when (val res = repository.api.purgeHistory()) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(historyLinks = emptyList()) }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(errorMessage = "${res.code}: ${res.message}") }
                }
            }
        }
    }

    fun consumePendingAction() {
        _uiState.update { it.copy(pendingAction = null) }
    }

    fun consumeSavedToast() {
        _uiState.update { it.copy(savedToastName = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    class Factory(
        private val repository: AllDebridRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(repository, settingsRepository) as T
        }
    }
}
