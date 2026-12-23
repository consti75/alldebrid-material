package de.alldebrid.material.ui.unlock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.alldebrid.material.data.local.AppSettings
import de.alldebrid.material.data.local.SettingsRepository
import de.alldebrid.material.data.model.ApiResult
import de.alldebrid.material.data.model.LinkInfoItem
import de.alldebrid.material.data.model.StreamQuality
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
import java.util.UUID

data class UnlockItemState(
    val uid: String = UUID.randomUUID().toString(),
    val originalLink: String,
    val unlocked: UnlockedLink? = null,
    val isDelayed: Boolean = false,
    val delayedSecondsLeft: Int = 0,
    val isResolvingStream: Boolean = false,
    val isSaved: Boolean = false,
    val errorMessage: String? = null
)

data class UnlockUiState(
    val inputText: String = "",
    val passwordText: String = "",
    val showPasswordField: Boolean = false,
    val isUnlocking: Boolean = false,
    val unlockProgressCurrent: Int = 0,
    val unlockProgressTotal: Int = 0,
    val isCheckingInfo: Boolean = false,
    val isResolvingRedirector: Boolean = false,
    val linkInfos: List<LinkInfoItem> = emptyList(),
    val results: List<UnlockItemState> = emptyList(),
    val activeStreamPickerItemUid: String? = null,
    val clipboardSuggestion: String? = null,
    val dismissedClipboardText: String? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class UnlockViewModel(
    private val repository: AllDebridRepository,
    settingsRepository: SettingsRepository
) : ViewModel() {

    val authState: StateFlow<AuthState> = repository.authState

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    private val _uiState = MutableStateFlow(UnlockUiState())
    val uiState: StateFlow<UnlockUiState> = _uiState.asStateFlow()

    private val delayedJobs = mutableMapOf<String, Job>()

    fun updateInputText(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun updatePasswordText(text: String) {
        _uiState.update { it.copy(passwordText = text) }
    }

    fun togglePasswordField() {
        _uiState.update { it.copy(showPasswordField = !it.showPasswordField) }
    }

    fun clearInput() {
        _uiState.update { it.copy(inputText = "", linkInfos = emptyList(), errorMessage = null) }
    }

    fun clearResults() {
        delayedJobs.values.forEach { it.cancel() }
        delayedJobs.clear()
        _uiState.update { it.copy(results = emptyList(), linkInfos = emptyList()) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun onClipboardDetected(text: String?) {
        if (!settings.value.clipboardDetection || text.isNullOrBlank()) return
        val links = Formatters.extractHttpLinks(text)
        if (links.isEmpty()) return
        val joined = links.joinToString("\n")
        val state = _uiState.value
        if (joined != state.dismissedClipboardText && joined != state.inputText.trim()) {
            _uiState.update { it.copy(clipboardSuggestion = joined) }
        }
    }

    fun dismissClipboardSuggestion() {
        _uiState.update {
            it.copy(
                dismissedClipboardText = it.clipboardSuggestion,
                clipboardSuggestion = null
            )
        }
    }

    fun applyClipboardSuggestion(autoUnlock: Boolean) {
        val suggestion = _uiState.value.clipboardSuggestion ?: return
        _uiState.update {
            it.copy(
                inputText = suggestion,
                dismissedClipboardText = suggestion,
                clipboardSuggestion = null
            )
        }
        if (autoUnlock) {
            unlockEnteredLinks()
        }
    }

    fun setIncomingLinks(linksText: String, autoUnlock: Boolean = false) {
        val extracted = Formatters.extractHttpLinks(linksText)
        val finalText = if (extracted.isNotEmpty()) extracted.joinToString("\n") else linksText.trim()
        if (finalText.isBlank()) return
        _uiState.update { it.copy(inputText = finalText, errorMessage = null) }
        if (autoUnlock && repository.isLoggedIn) {
            unlockEnteredLinks()
        }
    }

    fun checkLinkInfos() {
        val links = extractLinksFromInput()
        if (links.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingInfo = true, errorMessage = null, linkInfos = emptyList()) }
            val pwd = _uiState.value.passwordText.takeIf { it.isNotBlank() }
            when (val res = repository.api.getLinkInfos(links, pwd)) {
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isCheckingInfo = false, errorMessage = "${res.code}: ${res.message}") }
                }
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isCheckingInfo = false, linkInfos = res.data) }
                }
            }
        }
    }

    fun resolveRedirectors() {
        val links = extractLinksFromInput()
        if (links.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingRedirector = true, errorMessage = null) }
            val resolved = mutableListOf<String>()
            val errors = mutableListOf<String>()
            for (link in links) {
                when (val res = repository.api.resolveRedirector(link)) {
                    is ApiResult.Success -> resolved.addAll(res.data)
                    is ApiResult.Error -> errors.add("${res.code}: ${res.message}")
                }
            }
            _uiState.update { state ->
                state.copy(
                    isResolvingRedirector = false,
                    inputText = if (resolved.isNotEmpty()) resolved.distinct().joinToString("\n") else state.inputText,
                    errorMessage = if (resolved.isEmpty() && errors.isNotEmpty()) errors.first() else null,
                    statusMessage = if (resolved.isNotEmpty()) "${resolved.distinct().size}" else null
                )
            }
        }
    }

    fun unlockValidFromInfos() {
        val validLinks = _uiState.value.linkInfos.filter { it.errorCode == null }.map { it.link }
        if (validLinks.isEmpty()) return
        unlockLinkList(validLinks)
    }

    fun unlockEnteredLinks() {
        val links = extractLinksFromInput()
        if (links.isEmpty()) return
        unlockLinkList(links)
    }

    private fun unlockLinkList(links: List<String>) {
        val pwd = _uiState.value.passwordText.takeIf { it.isNotBlank() }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isUnlocking = true,
                    unlockProgressCurrent = 0,
                    unlockProgressTotal = links.size,
                    errorMessage = null
                )
            }

            links.forEachIndexed { index, rawLink ->
                _uiState.update { it.copy(unlockProgressCurrent = index + 1) }
                val res = repository.api.unlockLink(rawLink, pwd)
                val newItem = when (res) {
                    is ApiResult.Success -> {
                        val unlocked = res.data
                        UnlockItemState(
                            originalLink = rawLink,
                            unlocked = unlocked,
                            isDelayed = unlocked.delayedId != null && unlocked.link.isBlank(),
                            delayedSecondsLeft = 0
                        )
                    }
                    is ApiResult.Error -> {
                        UnlockItemState(
                            originalLink = rawLink,
                            errorMessage = "${res.code}: ${res.message}"
                        )
                    }
                }

                _uiState.update { state ->
                    val shouldOpenStreamPicker = newItem.unlocked != null &&
                        newItem.unlocked.link.isBlank() &&
                        newItem.unlocked.streams.isNotEmpty() &&
                        links.size == 1
                    state.copy(
                        results = listOf(newItem) + state.results,
                        activeStreamPickerItemUid = if (shouldOpenStreamPicker) newItem.uid else state.activeStreamPickerItemUid
                    )
                }

                val delayedId = newItem.unlocked?.delayedId
                if (delayedId != null && newItem.unlocked.link.isBlank()) {
                    startDelayedPolling(newItem.uid, delayedId)
                }
            }

            _uiState.update { it.copy(isUnlocking = false, unlockProgressCurrent = 0, unlockProgressTotal = 0) }
        }
    }

    fun openStreamPicker(itemUid: String) {
        _uiState.update { it.copy(activeStreamPickerItemUid = itemUid) }
    }

    fun closeStreamPicker() {
        _uiState.update { it.copy(activeStreamPickerItemUid = null) }
    }

    fun selectStreamQuality(itemUid: String, quality: StreamQuality) {
        val item = _uiState.value.results.firstOrNull { it.uid == itemUid } ?: return
        val unlocked = item.unlocked ?: return
        _uiState.update { it.copy(activeStreamPickerItemUid = null) }
        updateResultItem(itemUid) { it.copy(isResolvingStream = true, errorMessage = null) }

        viewModelScope.launch {
            when (val res = repository.api.getStreamingLink(unlocked.id, quality.id)) {
                is ApiResult.Error -> {
                    updateResultItem(itemUid) {
                        it.copy(isResolvingStream = false, errorMessage = "${res.code}: ${res.message}")
                    }
                }
                is ApiResult.Success -> {
                    val data = res.data
                    val updatedUnlocked = unlocked.copy(
                        link = data.link.orEmpty(),
                        filename = data.filename.ifBlank { unlocked.filename },
                        filesize = if (data.filesize > 0L) data.filesize else unlocked.filesize,
                        delayedId = data.delayedId
                    )
                    updateResultItem(itemUid) {
                        it.copy(
                            unlocked = updatedUnlocked,
                            isResolvingStream = false,
                            isDelayed = data.delayedId != null && data.link.isNullOrBlank()
                        )
                    }
                    if (data.delayedId != null && data.link.isNullOrBlank()) {
                        startDelayedPolling(itemUid, data.delayedId)
                    }
                }
            }
        }
    }

    private fun startDelayedPolling(itemUid: String, delayedId: Int) {
        delayedJobs[itemUid]?.cancel()
        delayedJobs[itemUid] = viewModelScope.launch {
            while (isActive) {
                when (val res = repository.api.checkDelayedLink(delayedId)) {
                    is ApiResult.Error -> {
                        updateResultItem(itemUid) {
                            it.copy(isDelayed = false, errorMessage = "${res.code}: ${res.message}")
                        }
                        return@launch
                    }
                    is ApiResult.Success -> {
                        val d = res.data
                        when (d.status) {
                            1 -> {
                                updateResultItem(itemUid) {
                                    it.copy(isDelayed = true, delayedSecondsLeft = d.timeLeft)
                                }
                            }
                            2 -> {
                                updateResultItem(itemUid) { current ->
                                    current.copy(
                                        isDelayed = false,
                                        delayedSecondsLeft = 0,
                                        unlocked = current.unlocked?.copy(
                                            link = d.link.orEmpty(),
                                            delayedId = null
                                        )
                                    )
                                }
                                return@launch
                            }
                            else -> {
                                updateResultItem(itemUid) {
                                    it.copy(isDelayed = false, errorMessage = "Delayed link generation failed")
                                }
                                return@launch
                            }
                        }
                    }
                }
                delay(5_000L)
            }
        }
    }

    fun saveLinkToAccount(itemUid: String) {
        val item = _uiState.value.results.firstOrNull { it.uid == itemUid } ?: return
        val linkToSave = item.originalLink
        viewModelScope.launch {
            when (val res = repository.api.saveLinks(listOf(linkToSave))) {
                is ApiResult.Success -> {
                    updateResultItem(itemUid) { it.copy(isSaved = true) }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(errorMessage = "${res.code}: ${res.message}") }
                }
            }
        }
    }

    fun removeResult(itemUid: String) {
        delayedJobs.remove(itemUid)?.cancel()
        _uiState.update { state -> state.copy(results = state.results.filterNot { it.uid == itemUid }) }
    }

    private fun updateResultItem(uid: String, transform: (UnlockItemState) -> UnlockItemState) {
        _uiState.update { state ->
            state.copy(results = state.results.map { if (it.uid == uid) transform(it) else it })
        }
    }

    private fun extractLinksFromInput(): List<String> {
        val raw = _uiState.value.inputText.trim()
        if (raw.isEmpty()) return emptyList()
        val extracted = Formatters.extractHttpLinks(raw)
        return if (extracted.isNotEmpty()) {
            extracted
        } else {
            raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        }
    }

    override fun onCleared() {
        super.onCleared()
        delayedJobs.values.forEach { it.cancel() }
        delayedJobs.clear()
    }

    class Factory(
        private val repository: AllDebridRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return UnlockViewModel(repository, settingsRepository) as T
        }
    }
}
