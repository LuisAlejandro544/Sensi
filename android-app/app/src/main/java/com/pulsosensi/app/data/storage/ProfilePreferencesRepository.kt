package com.pulsosensi.app.data.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pulsosensi.app.domain.model.SensitivityProfile
import com.pulsosensi.app.domain.model.SensitivityScale
import com.pulsosensi.app.domain.model.TouchCalibrationSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.pulsoSensiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulsosensi_preferences"
)

/**
 * Preferencias generales de usuario almacenadas localmente mediante Jetpack DataStore.
 */
data class AppSettings(
    val defaultScale: SensitivityScale = SensitivityScale.SCALE_200,
    val hapticFeedbackEnabled: Boolean = true,
    val useMetricUnits: Boolean = true
)

/**
 * Repositorio persistente local para guardar perfiles de sensibilidad generados,
 * última calibración táctil real y ajustes de interfaz.
 *
 * Todas las lecturas y escrituras se ejecutan fuera del hilo principal usando
 * corrutinas y Flow sobre Dispatchers.IO.
 */
class ProfilePreferencesRepository(
    private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val SAVED_PROFILES = stringPreferencesKey("saved_profiles_json")
        val LAST_CALIBRATION = stringPreferencesKey("last_calibration_json")
        val DEFAULT_SCALE = stringPreferencesKey("default_scale")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val USE_METRIC = booleanPreferencesKey("use_metric_units")
    }

    /** Flujo reactivo con la lista de perfiles guardados (más reciente primero). */
    val savedProfilesFlow: Flow<List<SensitivityProfile>> =
        context.pulsoSensiDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
                else throw exception
            }
            .map { prefs ->
                val raw = prefs[Keys.SAVED_PROFILES].orEmpty()
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<SensitivityProfile>>(raw) }
                    .getOrDefault(emptyList())
            }
            .flowOn(Dispatchers.IO)

    /** Flujo reactivo con la última calibración real de deslizamiento del pulgar. */
    val lastCalibrationFlow: Flow<TouchCalibrationSample?> =
        context.pulsoSensiDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
                else throw exception
            }
            .map { prefs ->
                val raw = prefs[Keys.LAST_CALIBRATION].orEmpty()
                if (raw.isBlank()) null
                else runCatching { json.decodeFromString<TouchCalibrationSample>(raw) }.getOrNull()
            }
            .flowOn(Dispatchers.IO)

    /** Flujo reactivo de ajustes de la aplicación. */
    val settingsFlow: Flow<AppSettings> =
        context.pulsoSensiDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
                else throw exception
            }
            .map { prefs ->
                val scale = prefs[Keys.DEFAULT_SCALE]?.let { stored ->
                    runCatching { SensitivityScale.valueOf(stored) }.getOrNull()
                } ?: SensitivityScale.SCALE_200

                AppSettings(
                    defaultScale = scale,
                    hapticFeedbackEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
                    useMetricUnits = prefs[Keys.USE_METRIC] ?: true
                )
            }
            .flowOn(Dispatchers.IO)

    /** Guarda o actualiza un perfil al inicio de la lista local. */
    suspend fun saveProfile(profile: SensitivityProfile) {
        context.pulsoSensiDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[Keys.SAVED_PROFILES])
            val updated = listOf(profile) + current.filterNot { it.id == profile.id }
            prefs[Keys.SAVED_PROFILES] = json.encodeToString(updated.take(40))
        }
    }

    /** Elimina un perfil concreto por su identificador único. */
    suspend fun deleteProfile(profileId: String) {
        context.pulsoSensiDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[Keys.SAVED_PROFILES])
            val updated = current.filterNot { it.id == profileId }
            prefs[Keys.SAVED_PROFILES] = json.encodeToString(updated)
        }
    }

    /** Vacía todo el historial de perfiles guardados. */
    suspend fun clearAllProfiles() {
        context.pulsoSensiDataStore.edit { prefs ->
            prefs.remove(Keys.SAVED_PROFILES)
        }
    }

    /** Guarda una nueva medición real de velocidad de arrastre táctil. */
    suspend fun saveCalibrationSample(sample: TouchCalibrationSample?) {
        context.pulsoSensiDataStore.edit { prefs ->
            if (sample == null) {
                prefs.remove(Keys.LAST_CALIBRATION)
            } else {
                prefs[Keys.LAST_CALIBRATION] = json.encodeToString(sample)
            }
        }
    }

    /** Actualiza los ajustes generales de escala, vibración y unidades. */
    suspend fun updateSettings(settings: AppSettings) {
        context.pulsoSensiDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_SCALE] = settings.defaultScale.name
            prefs[Keys.HAPTICS_ENABLED] = settings.hapticFeedbackEnabled
            prefs[Keys.USE_METRIC] = settings.useMetricUnits
        }
    }

    private fun decodeProfiles(raw: String?): List<SensitivityProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<SensitivityProfile>>(raw) }
            .getOrDefault(emptyList())
    }
}
