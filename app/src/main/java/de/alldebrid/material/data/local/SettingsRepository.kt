package de.alldebrid.material.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "alldebrid_settings")

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class AppAccentColor {
    DYNAMIC,
    BLUE,
    EMERALD,
    PURPLE,
    TEAL,
    AMBER,
    ROSE
}

enum class PlayerPreference {
    INTERNAL_MEDIA3,
    EXTERNAL_CHOOSER,
    VLC,
    MPV,
    MX_PLAYER
}

enum class DownloaderPreference {
    SYSTEM_DOWNLOAD_MANAGER,
    MY_JDOWNLOADER,
    EXTERNAL_CHOOSER,
    IDM,
    ADM
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val accentColor: AppAccentColor = AppAccentColor.DYNAMIC,
    val glassDesign: Boolean = true,
    val showNavLabels: Boolean = true,
    val playerPreference: PlayerPreference = PlayerPreference.INTERNAL_MEDIA3,
    val downloaderPreference: DownloaderPreference = DownloaderPreference.SYSTEM_DOWNLOAD_MANAGER,
    val clipboardDetection: Boolean = true,
    val magnetNotifications: Boolean = false,
    val autoUpdateCheck: Boolean = true,
    val includePrereleases: Boolean = de.alldebrid.material.BuildConfig.VERSION_NAME.contains("-")
)

class SettingsRepository(private val context: Context) {

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val storedDynamic = prefs[KEY_DYNAMIC_COLOR] ?: true
        val storedAccent = prefs[KEY_ACCENT_COLOR]?.let {
            runCatching { AppAccentColor.valueOf(it) }.getOrNull()
        } ?: if (storedDynamic) AppAccentColor.DYNAMIC else AppAccentColor.EMERALD

        AppSettings(
            themeMode = prefs[KEY_THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            dynamicColor = storedAccent == AppAccentColor.DYNAMIC,
            accentColor = storedAccent,
            glassDesign = prefs[KEY_GLASS_DESIGN] ?: true,
            showNavLabels = prefs[KEY_SHOW_NAV_LABELS] ?: true,
            playerPreference = prefs[KEY_PLAYER]?.let { runCatching { PlayerPreference.valueOf(it) }.getOrNull() }
                ?: PlayerPreference.INTERNAL_MEDIA3,
            downloaderPreference = prefs[KEY_DOWNLOADER]?.let { runCatching { DownloaderPreference.valueOf(it) }.getOrNull() }
                ?: DownloaderPreference.SYSTEM_DOWNLOAD_MANAGER,
            clipboardDetection = prefs[KEY_CLIPBOARD_DETECTION] ?: true,
            magnetNotifications = prefs[KEY_MAGNET_NOTIFICATIONS] ?: false,
            autoUpdateCheck = prefs[KEY_AUTO_UPDATE_CHECK] ?: true,
            includePrereleases = prefs[KEY_INCLUDE_PRERELEASES]
                ?: de.alldebrid.material.BuildConfig.VERSION_NAME.contains("-")
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[KEY_DYNAMIC_COLOR] = enabled
            it[KEY_ACCENT_COLOR] = if (enabled) AppAccentColor.DYNAMIC.name else AppAccentColor.BLUE.name
        }
    }

    suspend fun setAccentColor(color: AppAccentColor) {
        context.settingsDataStore.edit {
            it[KEY_ACCENT_COLOR] = color.name
            it[KEY_DYNAMIC_COLOR] = (color == AppAccentColor.DYNAMIC)
        }
    }

    suspend fun setGlassDesign(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_GLASS_DESIGN] = enabled }
    }

    suspend fun setShowNavLabels(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_SHOW_NAV_LABELS] = enabled }
    }

    suspend fun setPlayerPreference(preference: PlayerPreference) {
        context.settingsDataStore.edit { it[KEY_PLAYER] = preference.name }
    }

    suspend fun setDownloaderPreference(preference: DownloaderPreference) {
        context.settingsDataStore.edit { it[KEY_DOWNLOADER] = preference.name }
    }

    suspend fun setClipboardDetection(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_CLIPBOARD_DETECTION] = enabled }
    }

    suspend fun setMagnetNotifications(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_MAGNET_NOTIFICATIONS] = enabled }
    }

    suspend fun setAutoUpdateCheck(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AUTO_UPDATE_CHECK] = enabled }
    }

    suspend fun setIncludePrereleases(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_INCLUDE_PRERELEASES] = enabled }
    }

    suspend fun getNotifiedMagnetIds(): Set<String> {
        return context.settingsDataStore.data.first()[KEY_NOTIFIED_MAGNET_IDS] ?: emptySet()
    }

    suspend fun saveNotifiedMagnetIds(ids: Set<String>) {
        context.settingsDataStore.edit { it[KEY_NOTIFIED_MAGNET_IDS] = ids }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_ACCENT_COLOR = stringPreferencesKey("accent_color")
        private val KEY_GLASS_DESIGN = booleanPreferencesKey("glass_design")
        private val KEY_SHOW_NAV_LABELS = booleanPreferencesKey("show_nav_labels")
        private val KEY_PLAYER = stringPreferencesKey("player_preference")
        private val KEY_DOWNLOADER = stringPreferencesKey("downloader_preference")
        private val KEY_CLIPBOARD_DETECTION = booleanPreferencesKey("clipboard_detection")
        private val KEY_MAGNET_NOTIFICATIONS = booleanPreferencesKey("magnet_notifications")
        private val KEY_AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")
        private val KEY_INCLUDE_PRERELEASES = booleanPreferencesKey("include_prereleases")
        private val KEY_NOTIFIED_MAGNET_IDS = stringSetPreferencesKey("notified_magnet_ids")
    }
}
