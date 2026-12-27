package com.pulsosensi.app

import android.app.Application
import com.pulsosensi.app.data.hardware.DeviceTelemetryReader
import com.pulsosensi.app.data.storage.ProfilePreferencesRepository
import com.pulsosensi.app.domain.engine.SensitivityEngine

/**
 * Clase Application de PulsoSensi.
 * Mantiene dependencias únicas y ligeras (sin contenedores pesados ni reflexión)
 * para compartir el lector de hardware, el motor de sensibilidad y el repositorio local.
 */
class PulsoSensiApp : Application() {
    lateinit var telemetryReader: DeviceTelemetryReader
        private set

    lateinit var repository: ProfilePreferencesRepository
        private set

    lateinit var sensitivityEngine: SensitivityEngine
        private set

    override fun onCreate() {
        super.onCreate()
        telemetryReader = DeviceTelemetryReader(this)
        repository = ProfilePreferencesRepository(this)
        sensitivityEngine = SensitivityEngine()
    }
}
