package de.alldebrid.material.ui.hosts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.alldebrid.material.data.model.ApiResult
import de.alldebrid.material.data.model.HostServiceInfo
import de.alldebrid.material.data.repository.AllDebridRepository
import de.alldebrid.material.data.repository.AuthState
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HostsTab { HOSTS, QUOTAS, STREAMS, REDIRECTORS }

data class HostsUiState(
    val selectedTab: HostsTab = HostsTab.HOSTS,
    val searchQuery: String = "",
    val onlineOnly: Boolean = false,
    val isLoading: Boolean = false,
    val hosts: List<HostServiceInfo> = emptyList(),
    val streams: List<HostServiceInfo> = emptyList(),
    val redirectors: List<HostServiceInfo> = emptyList(),
    val errorMessage: String? = null
) {
    val quotaHosts: List<HostServiceInfo>
        get() = hosts.filter { it.quota != null || it.quotaMax != null || it.limitSimuDl != null }

    val displayedItems: List<HostServiceInfo>
        get() {
            val base = when (selectedTab) {
                HostsTab.HOSTS -> hosts
                HostsTab.QUOTAS -> quotaHosts
                HostsTab.STREAMS -> streams
                HostsTab.REDIRECTORS -> redirectors
            }
            return base.filter { item ->
                val matchesOnline = !onlineOnly || item.status != false
                val q = searchQuery.trim()
                val matchesQuery = q.isEmpty() ||
                    item.name.contains(q, ignoreCase = true) ||
                    item.key.contains(q, ignoreCase = true) ||
                    item.domains.any { it.contains(q, ignoreCase = true) }
                matchesOnline && matchesQuery
            }
        }
}

class HostsViewModel(
    private val repository: AllDebridRepository
) : ViewModel() {

    val authState: StateFlow<AuthState> = repository.authState

    private val _uiState = MutableStateFlow(HostsUiState())
    val uiState: StateFlow<HostsUiState> = _uiState.asStateFlow()

    fun loadHosts() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val publicHostsDeferred = async { repository.api.getHosts() }
            val priorityDeferred = async { repository.api.getHostsPriority() }
            val userHostsDeferred = if (repository.isLoggedIn) {
                async { repository.api.getUserHosts() }
            } else {
                null
            }

            val publicHostsRes = publicHostsDeferred.await()
            val priorityMap = (priorityDeferred.await() as? ApiResult.Success)?.data ?: emptyMap()
            val userHostsMap = (userHostsDeferred?.await() as? ApiResult.Success)?.data ?: emptyMap()

            when (publicHostsRes) {
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = "${publicHostsRes.code}: ${publicHostsRes.message}")
                    }
                }
                is ApiResult.Success -> {
                    val bundle = publicHostsRes.data
                    val mergedHosts = bundle.hosts.map { host ->
                        val userHost = userHostsMap[host.key]
                        host.copy(
                            status = userHost?.status ?: host.status,
                            priority = priorityMap[host.key],
                            quota = userHost?.quota ?: host.quota,
                            quotaMax = userHost?.quotaMax ?: host.quotaMax,
                            quotaType = userHost?.quotaType ?: host.quotaType,
                            limitSimuDl = userHost?.limitSimuDl ?: host.limitSimuDl
                        )
                    }.sortedWith(
                        compareBy<HostServiceInfo> { it.priority ?: Int.MAX_VALUE }
                            .thenByDescending { it.status == true }
                            .thenBy { it.name.lowercase() }
                    )

                    val sortedStreams = bundle.streams.sortedBy { it.name.lowercase() }
                    val sortedRedirectors = bundle.redirectors.sortedBy { it.name.lowercase() }

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            hosts = mergedHosts,
                            streams = sortedStreams,
                            redirectors = sortedRedirectors
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: HostsTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleOnlineOnly() {
        _uiState.update { it.copy(onlineOnly = !it.onlineOnly) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    class Factory(
        private val repository: AllDebridRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HostsViewModel(repository) as T
        }
    }
}
