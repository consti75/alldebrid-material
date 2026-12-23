package de.alldebrid.material.ui.magnets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.alldebrid.material.data.local.AppSettings
import de.alldebrid.material.data.local.SettingsRepository
import de.alldebrid.material.data.model.ApiResult
import de.alldebrid.material.data.model.FlattenedMagnetFile
import de.alldebrid.material.data.model.MagnetFileNode
import de.alldebrid.material.data.model.MagnetStatus
import de.alldebrid.material.data.model.UnlockedLink
import de.alldebrid.material.data.repository.AllDebridRepository
import de.alldebrid.material.data.repository.AuthState
import de.alldebrid.material.util.Formatters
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

enum class MagnetFilter { ALL, ACTIVE, READY, ERROR }

enum class MagnetFileActionType { DOWNLOAD, STREAM, COPY }

data class PendingFileAction(
    val actionType: MagnetFileActionType,
    val unlocked: UnlockedLink
)

data class MagnetsUiState(
    val magnets: List<MagnetStatus> = emptyList(),
    val filter: MagnetFilter = MagnetFilter.ALL,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isUploading: Boolean = false,
    val showAddDialog: Boolean = false,
    val addMagnetInput: String = "",
    val selectedMagnetForFiles: MagnetStatus? = null,
    val selectedMagnetFiles: List<MagnetFileNode> = emptyList(),
    val isLoadingFiles: Boolean = false,
    val unlockingFileLink: String? = null,
    val pendingFileAction: PendingFileAction? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null
) {
    val filteredMagnets: List<MagnetStatus>
        get() = magnets.filter { m ->
            val matchesFilter = when (filter) {
                MagnetFilter.ALL -> true
                MagnetFilter.ACTIVE -> m.isProcessing
                MagnetFilter.READY -> m.isReady
                MagnetFilter.ERROR -> m.isError
            }
            val matchesQuery = searchQuery.isBlank() ||
                m.filename.contains(searchQuery, ignoreCase = true) ||
                m.status.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
}

class MagnetsViewModel(
    private val repository: AllDebridRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val authState: StateFlow<AuthState> = repository.authState

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    private val _uiState = MutableStateFlow(MagnetsUiState())
    val uiState: StateFlow<MagnetsUiState> = _uiState.asStateFlow()

    private var autoRefreshJob: Job? = null

    fun loadMagnets(silent: Boolean = false) {
        if (!repository.isLoggedIn) return
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            when (val res = repository.api.getMagnetStatus()) {
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = if (!silent) "${res.code}: ${res.message}" else it.errorMessage
                        )
                    }
                }
                is ApiResult.Success -> {
                    val sorted = res.data.sortedByDescending { it.uploadDate }
                    _uiState.update { it.copy(isLoading = false, magnets = sorted) }
                    syncSeenReadyMagnets(sorted)
                    manageAutoRefresh(sorted.any { it.isProcessing })
                }
            }
        }
    }

    private suspend fun syncSeenReadyMagnets(magnets: List<MagnetStatus>) {
        val readyIds = magnets.filter { it.isReady }.map { it.id.toString() }
        if (readyIds.isNotEmpty()) {
            val existing = settingsRepository.getNotifiedMagnetIds()
            val merged = (existing + readyIds).toList().takeLast(200).toSet()
            settingsRepository.saveNotifiedMagnetIds(merged)
        }
    }

    private fun manageAutoRefresh(hasActive: Boolean) {
        if (hasActive && autoRefreshJob?.isActive != true) {
            autoRefreshJob = viewModelScope.launch {
                while (isActive) {
                    delay(8_000L)
                    if (!repository.isLoggedIn) break
                    val res = repository.api.getMagnetStatus()
                    if (res is ApiResult.Success) {
                        val sorted = res.data.sortedByDescending { it.uploadDate }
                        _uiState.update { it.copy(magnets = sorted) }
                        if (sorted.none { it.isProcessing }) break
                    }
                }
            }
        } else if (!hasActive) {
            autoRefreshJob?.cancel()
            autoRefreshJob = null
        }
    }

    fun setFilter(filter: MagnetFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun openAddDialog(prefill: String = "") {
        _uiState.update {
            it.copy(
                showAddDialog = true,
                addMagnetInput = if (prefill.isNotBlank()) prefill else it.addMagnetInput
            )
        }
    }

    fun closeAddDialog() {
        _uiState.update { it.copy(showAddDialog = false) }
    }

    fun updateAddMagnetInput(text: String) {
        _uiState.update { it.copy(addMagnetInput = text) }
    }

    fun uploadMagnetsFromInput() {
        val raw = _uiState.value.addMagnetInput.trim()
        if (raw.isEmpty()) return
        val extracted = Formatters.extractMagnets(raw).ifEmpty {
            raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        }
        uploadMagnets(extracted)
    }

    fun uploadMagnets(magnets: List<String>) {
        if (magnets.isEmpty() || !repository.isLoggedIn) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, showAddDialog = false, errorMessage = null) }
            when (val res = repository.api.uploadMagnets(magnets)) {
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isUploading = false, errorMessage = "${res.code}: ${res.message}") }
                }
                is ApiResult.Success -> {
                    val errors = res.data.mapNotNull { it.errorMessage }
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            addMagnetInput = "",
                            errorMessage = errors.firstOrNull()
                        )
                    }
                    loadMagnets()
                }
            }
        }
    }

    fun uploadTorrentFile(fileName: String, bytes: ByteArray) {
        if (!repository.isLoggedIn) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, errorMessage = null) }
            when (val res = repository.api.uploadTorrentFile(fileName, bytes)) {
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isUploading = false, errorMessage = "${res.code}: ${res.message}") }
                }
                is ApiResult.Success -> {
                    val err = res.data.firstOrNull { it.errorMessage != null }?.errorMessage
                    _uiState.update { it.copy(isUploading = false, errorMessage = err) }
                    loadMagnets()
                }
            }
        }
    }

    fun restartMagnet(magnetId: Long) {
        viewModelScope.launch {
            when (val res = repository.api.restartMagnet(magnetId)) {
                is ApiResult.Success -> loadMagnets()
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = "${res.code}: ${res.message}") }
            }
        }
    }

    fun deleteMagnet(magnetId: Long) {
        viewModelScope.launch {
            when (val res = repository.api.deleteMagnet(magnetId)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            magnets = state.magnets.filterNot { it.id == magnetId },
                            selectedMagnetForFiles = if (state.selectedMagnetForFiles?.id == magnetId) null else state.selectedMagnetForFiles
                        )
                    }
                }
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = "${res.code}: ${res.message}") }
            }
        }
    }

    fun openMagnetFiles(magnet: MagnetStatus) {
        _uiState.update {
            it.copy(
                selectedMagnetForFiles = magnet,
                selectedMagnetFiles = magnet.files,
                isLoadingFiles = magnet.files.isEmpty(),
                errorMessage = null
            )
        }
        viewModelScope.launch {
            when (val res = repository.api.getMagnetFiles(magnet.id)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoadingFiles = false,
                            selectedMagnetFiles = res.data
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingFiles = false,
                            errorMessage = "${res.code}: ${res.message}"
                        )
                    }
                }
            }
        }
    }

    fun closeMagnetFiles() {
        _uiState.update {
            it.copy(
                selectedMagnetForFiles = null,
                selectedMagnetFiles = emptyList(),
                isLoadingFiles = false,
                unlockingFileLink = null
            )
        }
    }

    fun unlockAndPerformFileAction(file: FlattenedMagnetFile, actionType: MagnetFileActionType) {
        viewModelScope.launch {
            _uiState.update { it.copy(unlockingFileLink = file.link, errorMessage = null) }
            when (val res = repository.api.unlockLink(file.link)) {
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(unlockingFileLink = null, errorMessage = "${res.code}: ${res.message}")
                    }
                }
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            unlockingFileLink = null,
                            pendingFileAction = PendingFileAction(actionType, res.data)
                        )
                    }
                }
            }
        }
    }

    fun saveMagnetFileLink(file: FlattenedMagnetFile) {
        viewModelScope.launch {
            when (val res = repository.api.saveLinks(listOf(file.link))) {
                is ApiResult.Success -> _uiState.update { it.copy(infoMessage = file.name) }
                is ApiResult.Error -> _uiState.update { it.copy(errorMessage = "${res.code}: ${res.message}") }
            }
        }
    }

    fun consumePendingFileAction() {
        _uiState.update { it.copy(pendingFileAction = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun consumeInfoMessage() {
        _uiState.update { it.copy(infoMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        autoRefreshJob?.cancel()
    }

    class Factory(
        private val repository: AllDebridRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MagnetsViewModel(repository, settingsRepository) as T
        }
    }
}
