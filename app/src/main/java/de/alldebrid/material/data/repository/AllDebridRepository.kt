package de.alldebrid.material.data.repository

import de.alldebrid.material.data.api.AllDebridApi
import de.alldebrid.material.data.local.SecureTokenStorage
import de.alldebrid.material.data.model.ApiResult
import de.alldebrid.material.data.model.UserInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface AuthState {
    data object LoggedOut : AuthState
    data object Loading : AuthState
    data class EmailVerificationRequired(
        val token: String,
        val message: String,
        val pendingApiKey: String? = null
    ) : AuthState
    data class LoggedIn(val user: UserInfo) : AuthState
}

class AllDebridRepository(
    val api: AllDebridApi,
    private val tokenStorage: SecureTokenStorage
) {
    private val _authState = MutableStateFlow<AuthState>(
        if (tokenStorage.getApiKey().isNullOrBlank()) AuthState.LoggedOut else AuthState.Loading
    )
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    val isLoggedIn: Boolean
        get() = !tokenStorage.getApiKey().isNullOrBlank()

    suspend fun refreshUser(): ApiResult<UserInfo> {
        val key = tokenStorage.getApiKey()
        if (key.isNullOrBlank()) {
            _authState.value = AuthState.LoggedOut
            return ApiResult.Error("AUTH_MISSING_APIKEY", "Not signed in")
        }
        return when (val result = api.getUser(key)) {
            is ApiResult.Success -> {
                _authState.value = AuthState.LoggedIn(result.data)
                result
            }
            is ApiResult.Error -> {
                when {
                    result.code == "AUTH_BLOCKED" && !result.verifToken.isNullOrBlank() -> {
                        _authState.value = AuthState.EmailVerificationRequired(
                            token = result.verifToken,
                            message = result.message,
                            pendingApiKey = key
                        )
                    }
                    result.code == "AUTH_BAD_APIKEY" || result.code == "AUTH_MISSING_APIKEY" -> {
                        tokenStorage.clearApiKey()
                        _authState.value = AuthState.LoggedOut
                    }
                    _authState.value is AuthState.Loading -> {
                        // Keep key for offline retry, but don't stay stuck on Loading forever
                    }
                }
                result
            }
        }
    }

    suspend fun signInWithApiKey(apiKey: String): ApiResult<UserInfo> {
        val cleaned = apiKey.trim()
        if (cleaned.isEmpty()) {
            return ApiResult.Error("AUTH_MISSING_APIKEY", "API key is empty")
        }
        _authState.value = AuthState.Loading
        return when (val result = api.getUser(explicitKey = cleaned)) {
            is ApiResult.Success -> {
                tokenStorage.saveApiKey(cleaned)
                _authState.value = AuthState.LoggedIn(result.data)
                result
            }
            is ApiResult.Error -> {
                if (result.code == "AUTH_BLOCKED" && !result.verifToken.isNullOrBlank()) {
                    _authState.value = AuthState.EmailVerificationRequired(
                        token = result.verifToken,
                        message = result.message,
                        pendingApiKey = cleaned
                    )
                } else {
                    _authState.value = AuthState.LoggedOut
                }
                result
            }
        }
    }

    fun logout() {
        tokenStorage.clearApiKey()
        _authState.value = AuthState.LoggedOut
    }
}
