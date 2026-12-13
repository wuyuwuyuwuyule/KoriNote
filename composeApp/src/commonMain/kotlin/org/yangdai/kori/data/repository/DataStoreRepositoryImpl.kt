package org.yangdai.kori.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.yangdai.kori.domain.repository.DataStoreRepository

class DataStoreRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
    private val eagerPreload: Boolean = true
) : DataStoreRepository {

    private val snapshot = MutableStateFlow<Preferences?>(null)
    private val preloadScope: CoroutineScope? = if (eagerPreload) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope ->
            scope.launch {
                dataStore.data
                    .catch { emit(emptyPreferences()) }
                    .collect { preferences ->
                        snapshot.value = preferences
                    }
            }
        }
    } else {
        null
    }

    private val preferencesFlow: Flow<Preferences> = if (eagerPreload) {
        snapshot.filterNotNull()
    } else {
        dataStore.data.catch { emit(emptyPreferences()) }
    }

    private fun currentPreferences(): Preferences {
        snapshot.value?.let { return it }
        // Fallback ONLY if a synchronous first-frame caller (e.g. cold-start theme/read-mode)
        // arrives before the eager background IO preload finishes. Wait happens at most once
        // per process lifetime so Frame-0 theme/reading-mode never flashes.
        return runBlocking {
            preferencesFlow.first().also { snapshot.value = it }
        }
    }

    override suspend fun putString(key: String, value: String) {
        val preferencesKey = stringPreferencesKey(key)
        val updated = dataStore.edit { preferences ->
            preferences[preferencesKey] = value
        }
        snapshot.value = updated
    }

    override suspend fun putInt(key: String, value: Int) {
        val preferencesKey = intPreferencesKey(key)
        val updated = dataStore.edit { preferences ->
            preferences[preferencesKey] = value
        }
        snapshot.value = updated
    }

    override suspend fun putFloat(key: String, value: Float) {
        val preferencesKey = floatPreferencesKey(key)
        val updated = dataStore.edit { preferences ->
            preferences[preferencesKey] = value
        }
        snapshot.value = updated
    }

    override suspend fun putBoolean(key: String, value: Boolean) {
        val preferencesKey = booleanPreferencesKey(key)
        val updated = dataStore.edit { preferences ->
            preferences[preferencesKey] = value
        }
        snapshot.value = updated
    }

    override suspend fun putStringSet(key: String, value: Set<String>) {
        val preferencesKey = stringSetPreferencesKey(key)
        val updated = dataStore.edit { preferences ->
            preferences[preferencesKey] = value
        }
        snapshot.value = updated
    }

    override fun intFlow(key: String, defaultValue: Int): Flow<Int> {
        val preferencesKey = intPreferencesKey(key)
        return preferencesFlow
            .map { preferences -> preferences[preferencesKey] ?: defaultValue }
            .distinctUntilChanged()
    }

    override fun stringFlow(key: String, defaultValue: String): Flow<String> {
        val preferencesKey = stringPreferencesKey(key)
        return preferencesFlow
            .map { preferences -> preferences[preferencesKey] ?: defaultValue }
            .distinctUntilChanged()
    }

    override fun floatFlow(key: String, defaultValue: Float): Flow<Float> {
        val preferencesKey = floatPreferencesKey(key)
        return preferencesFlow
            .map { preferences -> preferences[preferencesKey] ?: defaultValue }
            .distinctUntilChanged()
    }

    override fun booleanFlow(key: String, defaultValue: Boolean): Flow<Boolean> {
        val preferencesKey = booleanPreferencesKey(key)
        return preferencesFlow
            .map { preferences -> preferences[preferencesKey] ?: defaultValue }
            .distinctUntilChanged()
    }

    override fun stringSetFlow(key: String, defaultValue: Set<String>): Flow<Set<String>> {
        val preferencesKey = stringSetPreferencesKey(key)
        return preferencesFlow
            .map { preferences -> preferences[preferencesKey] ?: defaultValue }
            .distinctUntilChanged()
    }

    override fun getString(key: String, defaultValue: String): String {
        val preferencesKey = stringPreferencesKey(key)
        return currentPreferences()[preferencesKey] ?: defaultValue
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean {
        val preferencesKey = booleanPreferencesKey(key)
        return currentPreferences()[preferencesKey] ?: defaultValue
    }

    override fun getInt(key: String, defaultValue: Int): Int {
        val preferencesKey = intPreferencesKey(key)
        return currentPreferences()[preferencesKey] ?: defaultValue
    }

    override fun getFloat(key: String, defaultValue: Float): Float {
        val preferencesKey = floatPreferencesKey(key)
        return currentPreferences()[preferencesKey] ?: defaultValue
    }

    override fun getStringSet(key: String, defaultValue: Set<String>): Set<String> {
        val preferencesKey = stringSetPreferencesKey(key)
        return currentPreferences()[preferencesKey] ?: defaultValue
    }
}
