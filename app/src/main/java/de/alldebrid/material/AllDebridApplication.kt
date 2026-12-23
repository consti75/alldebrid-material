package de.alldebrid.material

import android.app.Application
import de.alldebrid.material.data.api.AllDebridApi
import de.alldebrid.material.data.local.SecureTokenStorage
import de.alldebrid.material.data.local.SettingsRepository
import de.alldebrid.material.data.repository.AllDebridRepository
import de.alldebrid.material.worker.MagnetCheckWorker

class AppContainer(application: Application) {
    val tokenStorage = SecureTokenStorage(application)
    val settingsRepository = SettingsRepository(application)
    val api = AllDebridApi(apiKeyProvider = { tokenStorage.getApiKey() })
    val repository = AllDebridRepository(api = api, tokenStorage = tokenStorage)
}

class AllDebridApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        MagnetCheckWorker.createNotificationChannel(this)
    }
}
