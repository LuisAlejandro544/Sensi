package com.pulsosensi.app

import android.app.Application
import android.os.Build
import com.pulsosensi.app.data.hardware.DeviceTelemetryReader
import com.pulsosensi.app.data.shizuku.BoosterScriptManager
import com.pulsosensi.app.data.shizuku.ShizukuManager
import com.pulsosensi.app.data.storage.ErrorReportStore
import com.pulsosensi.app.data.storage.ProfilePreferencesRepository
import com.pulsosensi.app.domain.engine.SensitivityEngine
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Clase Application de PulsoSensi.
 * Mantiene dependencias únicas y ligeras (sin contenedores pesados ni reflexión)
 * para compartir el lector de hardware, el motor de sensibilidad, el repositorio local,
 * el gestor oficial de Shizuku/Sui, el orquestador de scripts `.sh` del Game Booster
 * y el registro síncrono del último cierre inesperado para poder copiarlo sin PC.
 */
class PulsoSensiApp : Application() {
    lateinit var telemetryReader: DeviceTelemetryReader
        private set

    lateinit var repository: ProfilePreferencesRepository
        private set

    lateinit var errorReportStore: ErrorReportStore
        private set

    lateinit var sensitivityEngine: SensitivityEngine
        private set

    lateinit var boosterScriptManager: BoosterScriptManager
        private set

    lateinit var shizukuManager: ShizukuManager
        private set

    override fun onCreate() {
        super.onCreate()

        errorReportStore = ErrorReportStore(this)
        installCrashRecorder(errorReportStore)

        // Necesario en Android 9+ (API 28) para acceder a IPackageManager vía ShizukuBinderWrapper.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                HiddenApiBypass.addHiddenApiExemptions(
                    "Landroid/content/pm/IPackageManager",
                    "Landroid/content/pm/IPackageManager\$Stub"
                )
            }
        }

        telemetryReader = DeviceTelemetryReader(this)
        repository = ProfilePreferencesRepository(this)
        sensitivityEngine = SensitivityEngine()
        boosterScriptManager = BoosterScriptManager(this)
        shizukuManager = ShizukuManager(
            context = this,
            onShizukuReady = { boosterScriptManager.onShizukuBinderReady() }
        )
    }

    private fun installCrashRecorder(store: ErrorReportStore) {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                store.savePendingCrash(throwable, thread.name)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
