package com.pulsosensi.app.data.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.pulsosensi.app.BuildConfig
import com.pulsosensi.app.domain.model.BoosterDownscaleOption
import com.pulsosensi.app.domain.model.BoosterPolicy
import com.pulsosensi.app.domain.model.BoosterScriptId
import com.pulsosensi.app.domain.model.BoosterScriptResult
import com.pulsosensi.app.domain.model.BoosterSessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

/**
 * Orquestador exclusivo de Shizuku para los scripts `.sh` empaquetados en
 * `assets/booster/`.
 *
 * - NO existe fallback sin Shizuku (ni `Runtime.exec`, ni root directo).
 * - Los scripts se leen directamente de `assets/booster/` en memoria y se envían
 *   por AIDL al `BoosterUserService` (nunca se copian a `/sdcard`).
 * - Al pulsar «Abrir Free Fire», ejecuta los 7 scripts de activación, inicia el
 *   monitor de salida (`GameBoosterMonitorService`) y lanza el juego.
 * - Al salir de Free Fire, apagar o reiniciar el equipo, ejecuta
 *   `restaurar_modo_juego.sh` (desbloqueando apps, No Molestar, red y GameManager)
 *   y desvincula el `UserService`.
 */
class BoosterScriptManager(
    context: Context
) {
    private val appContext = context.applicationContext
    val store = BoosterSessionStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private var boundService: IBoosterUserService? = null
    private var serviceConnection: ServiceConnection? = null

    private val _stateFlow = MutableStateFlow(
        BoosterSessionState(
            isActive = store.isSessionActive,
            pendingRestoreAfterReboot = store.pendingRestoreAfterReboot,
            activePackage = store.activePackage,
            selectedDownscale = store.selectedDownscale,
            statusMessage = when {
                store.pendingRestoreAfterReboot ->
                    "Hay una restauración pendiente tras reiniciar. Conecta Shizuku para restaurar automáticamente."
                store.isSessionActive ->
                    "Booster activo para ${displayGameName(store.activePackage)}."
                else ->
                    "Listo. Los scripts se activan al pulsar «Abrir Free Fire» y se restauran al salir."
            }
        )
    )
    val stateFlow: StateFlow<BoosterSessionState> = _stateFlow.asStateFlow()

    fun updateDownscale(option: BoosterDownscaleOption) {
        store.selectedDownscale = option
        _stateFlow.update { it.copy(selectedDownscale = option) }
    }

    /**
     * Se invoca cuando Shizuku conecta o se reinicia el binder: si quedó una sesión
     * pendiente de restaurar tras reinicio/apagado, ejecuta `restaurar_modo_juego.sh`.
     */
    fun onShizukuBinderReady() {
        if (store.pendingRestoreAfterReboot && isShizukuReady()) {
            scope.launch {
                deactivateAndRestore("Restauración automática tras reinicio/apagado.")
            }
        }
    }

    /** Consulta al UserService qué paquete está en primer plano (usado por el monitor). */
    suspend fun queryForegroundPackage(): String? = withContext(Dispatchers.IO) {
        if (!isShizukuReady()) return@withContext null
        val service = boundService ?: ensureUserServiceBound() ?: return@withContext null
        runCatching { service.foregroundPackage }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    /**
     * Activa los 7 scripts `.sh` en orden usando exclusivamente Shizuku UserService,
     * inicia el monitor temporal de sesión y abre Free Fire / Free Fire MAX.
     */
    suspend fun activateAndLaunch(targetPackage: String): Result<Unit> = mutex.withLock {
        if (!BoosterPolicy.isAllowedPackage(targetPackage)) {
            return@withLock Result.failure(IllegalArgumentException("Paquete no permitido: $targetPackage"))
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@withLock Result.failure(
                UnsupportedOperationException("El Game Booster con Shizuku requiere Android 11 o superior.")
            )
        }
        if (!isShizukuReady()) {
            return@withLock Result.failure(
                IllegalStateException("Conecta y autoriza Shizuku primero para activar los scripts .sh.")
            )
        }

        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(targetPackage)
            ?: return@withLock Result.failure(
                IllegalStateException("No se encontró ${displayGameName(targetPackage)} instalado.")
            )

        _stateFlow.update {
            it.copy(
                isRunning = true,
                statusMessage = "Conectando con Shizuku UserService..."
            )
        }

        val service = ensureUserServiceBound()
        if (service == null) {
            _stateFlow.update {
                it.copy(
                    isRunning = false,
                    statusMessage = "No se pudo enlazar con BoosterUserService vía Shizuku."
                )
            }
            return@withLock Result.failure(IllegalStateException("No se pudo iniciar Shizuku UserService."))
        }

        val downscale = store.selectedDownscale.value
        val results = mutableListOf<BoosterScriptResult>()

        for (scriptId in BoosterPolicy.ACTIVATION_SEQUENCE) {
            _stateFlow.update {
                it.copy(statusMessage = "Ejecutando ${scriptId.fileName} vía Shizuku...")
            }
            val result = executeAssetScript(service, scriptId, targetPackage, downscale)
            results.add(result)
        }

        store.markActive(targetPackage)
        _stateFlow.update {
            it.copy(
                isActive = true,
                isRunning = false,
                pendingRestoreAfterReboot = false,
                activePackage = targetPackage,
                lastResults = results,
                statusMessage = "Booster activo para ${displayGameName(targetPackage)}. Se desactivará al salir del juego."
            )
        }

        startMonitorService(targetPackage)

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(launchIntent) }
            .onFailure {
                deactivateInternal("No se pudo abrir ${displayGameName(targetPackage)}; cambios restaurados.")
                return@withLock Result.failure(it)
            }

        Result.success(Unit)
    }

    /**
     * Desactiva el booster, ejecuta `restaurar_modo_juego.sh` vía Shizuku,
     * detiene el monitor y desvincula el `UserService`.
     */
    suspend fun deactivateAndRestore(reason: String = "Sesión finalizada. Android restaurado.") =
        mutex.withLock {
            deactivateInternal(reason)
        }

    /** Intento rápido desde `BroadcastReceiver` al apagar o reiniciar. */
    fun handleDeviceShutdownOrBoot(isBoot: Boolean) {
        if (!store.isSessionActive && !store.pendingRestoreAfterReboot) return
        val pkg = store.activePackage ?: BoosterPolicy.FREE_FIRE_PACKAGE
        if (isBoot) {
            stopMonitorService()
            store.markPendingRestore(pkg)
            _stateFlow.update {
                it.copy(
                    isActive = false,
                    pendingRestoreAfterReboot = true,
                    activePackage = pkg,
                    statusMessage = "Teléfono reiniciado: al iniciar Shizuku se restaurará automáticamente."
                )
            }
            return
        }

        // En apagado: si Shizuku sigue activo intenta restaurar; además deja la bandera por seguridad.
        stopMonitorService()
        store.markPendingRestore(pkg)
        if (isShizukuReady()) {
            scope.launch {
                deactivateAndRestore("Equipo apagándose: Game Booster restaurado.")
            }
        }
    }

    /** Libera el enlace del UserService cuando se destruye la app sin sesión activa. */
    fun releaseIfIdle() {
        if (!store.isSessionActive) {
            unbindUserService()
        }
    }

    private suspend fun deactivateInternal(reason: String) {
        val pkg = store.activePackage
        stopMonitorService()

        val results = _stateFlow.value.lastResults.toMutableList()
        var restoredCleanly = false

        if (pkg != null && isShizukuReady()) {
            val service = boundService ?: ensureUserServiceBound()
            if (service != null) {
                val restoreResult = executeAssetScript(
                    service = service,
                    scriptId = BoosterScriptId.RESTAURAR_MODO_JUEGO,
                    targetPackage = pkg,
                    extraArg = "1.0"
                )
                results.add(restoreResult)
                restoredCleanly = restoreResult.succeeded
            }
        } else if (pkg == null) {
            restoredCleanly = true
        }

        if (restoredCleanly || pkg == null) {
            store.markClean()
        } else {
            store.markPendingRestore(pkg)
        }

        unbindUserService()

        _stateFlow.update {
            it.copy(
                isActive = false,
                isRunning = false,
                pendingRestoreAfterReboot = store.pendingRestoreAfterReboot,
                activePackage = store.activePackage,
                lastResults = results,
                statusMessage = if (restoredCleanly || pkg == null) {
                    reason
                } else {
                    "Booster desactivado localmente. Conecta Shizuku para completar restaurar_modo_juego.sh."
                }
            )
        }
    }

    private suspend fun executeAssetScript(
        service: IBoosterUserService,
        scriptId: BoosterScriptId,
        targetPackage: String,
        extraArg: String
    ): BoosterScriptResult = withContext(Dispatchers.IO) {
        val scriptText = runCatching {
            appContext.assets.open(scriptId.assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { error ->
            return@withContext BoosterScriptResult(
                scriptId = scriptId,
                exitCode = -1,
                output = "No se pudo leer ${scriptId.assetPath}: ${error.localizedMessage ?: "error"}"
            )
        }

        val rawResponse = runCatching {
            service.executeScript(scriptText, targetPackage, BoosterPolicy.sanitizeDownscale(extraArg))
        }.getOrElse { error ->
            "1|Error llamando a BoosterUserService: ${error.localizedMessage ?: "desconocido"}"
        }

        BoosterPolicy.parseServiceResult(scriptId, rawResponse)
    }

    private suspend fun ensureUserServiceBound(): IBoosterUserService? {
        boundService?.let { existing ->
            if (runCatching { existing.asBinder().isBinderAlive }.getOrDefault(false)) {
                return existing
            }
        }

        return withContext(Dispatchers.Main) {
            withTimeoutOrNull(USER_SERVICE_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val args = buildUserServiceArgs()
                    val conn = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                            val stub = binder?.let { IBoosterUserService.Stub.asInterface(it) }
                            boundService = stub
                            if (continuation.isActive) {
                                continuation.resume(stub)
                            }
                        }

                        override fun onServiceDisconnected(name: ComponentName?) {
                            boundService = null
                            if (continuation.isActive) {
                                continuation.resume(null)
                            }
                        }
                    }
                    serviceConnection = conn
                    runCatching {
                        Shizuku.bindUserService(args, conn)
                    }.onFailure {
                        serviceConnection = null
                        if (continuation.isActive) {
                            continuation.resume(null)
                        }
                    }
                }
            }
        }
    }

    private fun unbindUserService() {
        val conn = serviceConnection
        boundService = null
        serviceConnection = null
        if (conn != null && runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            runCatching {
                Shizuku.unbindUserService(buildUserServiceArgs(), conn, true)
            }
        }
    }

    private fun buildUserServiceArgs(): Shizuku.UserServiceArgs {
        return Shizuku.UserServiceArgs(
            ComponentName(appContext, BoosterUserService::class.java)
        )
            .daemon(false)
            .processNameSuffix("booster")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
            .tag(USER_SERVICE_TAG)
    }

    private fun startMonitorService(targetPackage: String) {
        val intent = Intent(appContext, GameBoosterMonitorService::class.java).apply {
            action = GameBoosterMonitorService.ACTION_START_MONITOR
            putExtra(GameBoosterMonitorService.EXTRA_TARGET_PACKAGE, targetPackage)
        }
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }
    }

    private fun stopMonitorService() {
        val intent = Intent(appContext, GameBoosterMonitorService::class.java).apply {
            action = GameBoosterMonitorService.ACTION_STOP_MONITOR
        }
        runCatching {
            appContext.stopService(intent)
        }
    }

    private fun isShizukuReady(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return runCatching {
            Shizuku.pingBinder() &&
                !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    companion object {
        private const val USER_SERVICE_TAG = "pulsosensi_booster"
        private const val USER_SERVICE_TIMEOUT_MS = 8_000L

        fun displayGameName(pkg: String?): String = when (pkg) {
            BoosterPolicy.FREE_FIRE_MAX_PACKAGE -> "Free Fire MAX"
            BoosterPolicy.FREE_FIRE_PACKAGE -> "Free Fire"
            else -> "Free Fire"
        }
    }
}
