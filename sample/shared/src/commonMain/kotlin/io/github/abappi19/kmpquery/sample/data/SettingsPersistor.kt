package io.github.abappi19.kmpquery.sample.data

import com.russhwolf.settings.Settings
import io.github.abappi19.kmpquery.QueryPersistor

/**
 * Stores query data in multiplatform-settings (SharedPreferences, NSUserDefaults, Preferences, localStorage).
 * Any storage library works the same way: wrap three calls.
 */
class SettingsPersistor(private val settings: Settings = Settings()) : QueryPersistor {
    override suspend fun getItem(key: String): String? = settings.getStringOrNull(key)

    override suspend fun setItem(key: String, value: String) = settings.putString(key, value)

    override suspend fun removeItem(key: String) = settings.remove(key)
}
