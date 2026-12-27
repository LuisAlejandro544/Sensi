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
import com.pulsosensi.app.data.storage.ErrorReportStore
import com.pulsosensi.app.domain.model.BoosterDownscaleOption
import com.pulsosensi.app.domain.model.BoosterPolicy
import com.pulsosensi.app.domain.model.BoosterScriptId
import com.pulsosensi.app.domain.model.BoosterScriptResult
import com.pulsosensi.app.domain.model.BoosterSessionState
import com.pulsosensi.app.domain.model.BoosterStepStatus
import com.pulsosensi.app.domain.model.ErrorReport
import com.pulsosensi.app.domain.model.ErrorReportBuilder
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
 * Excepción detallada emitida cuando falla el arranque, enlace o ejecución
 * dentro del `BoosterUserService` de Shizuku.
 */
class BoosterDiagnosticException(
    val report: ErrorReport,
    cause: Throwable? = null
) : RuntimeException(report.summary, cause)

private sealed class UserServiceBindResult {
    data class Connected(val service: IBoosterUserService) : UserServiceBindResult()
    data class Failed(val reason: String, val cause: Throwable? = null, val diagnostics: Map<String, String>) : UserServiceBindResult()
}

/**
 * Orquestador exclusivo de Shizuku para los scripts `.sh` empaquetados en
 * `assets/booster/`.
 *
 * - NO existe fallback sin Shizuku (ni `Runtime.exec`, ni root directo).
 * - Los scripts se leen directamente de `assets/booster/` en memoria y se envían
 *   por AIDL al `BoosterUserService` (nunca se copian a `/sdcard`).
 * - Publica el progreso real paso a paso (script en ejecución, índice y porcentaje).
 * - Al fallar Shizuku UserService o cualquier script, genera un [ErrorReport]
 *   listo para mostrar en un diálogo copiable.
 * - Al pulsar «Abrir Free Fire», ejecuta los 8 scripts de activación, inicia el
 *   monitor de salida (`GameBoosterMonitorService`) y lanza el juego.
 * - Al salir de Free Fire, apagar o reiniciar el equipo, ejecuta
 *   `restaurar_modo_juego.sh` (desbloqueando apps, No Molestar, red, batería y GameManager)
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
            restrictMetaServices = store.restrictMetaServices,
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

    fun updateRestrictMetaServices(enabled: Boolean) {
        store.restrictMetaServices = enabled
        _stateFlow.update { it.copy(restrictMetaServices = enabled) }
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
        val service = boundService ?: when (val res = ensureUserServiceBound()) {
            is UserServiceBindResult.Connected -> res.service
            is UserServiceBindResult.Failed -> return@withContext null
        }
        runCatching { service.foregroundPackage }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    /**
     * Activa los 8 scripts `.sh` en orden usando exclusivamente Shizuku UserService,
     * publicando progreso en vivo, inicia el monitor temporal de sesión y abre Free Fire.
     */
    suspend fun activateAndLaunch(targetPackage: String): Result<Unit> = mutex.withLock {
        if (!BoosterPolicy.isAllowedPackage(targetPackage)) {
            return@withLock Result.failure(
                buildDiagnosticFailure(
                    title = "Paquete no autorizado",
                    summary = "Paquete no permitido para el Game Booster: $targetPackage",
                    targetPackage = targetPackage
                )
            )
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@withLock Result.failure(
                buildDiagnosticFailure(
                    title = "Android no compatible",
                    summary = "El Game Booster con Shizuku requiere Android 11 o superior.",
                    targetPackage = targetPackage
                )
            )
        }
        if (!isShizukuReady()) {
            return@withLock Result.failure(
                buildDiagnosticFailure(
                    title = "Shizuku no está listo",
                    summary = "Conecta y autoriza Shizuku primero para activar los scripts .sh.",
                    targetPackage = targetPackage
                )
            )
        }

        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(targetPackage)
            ?: return@withLock Result.failure(
                buildDiagnosticFailure(
                    title = "Juego no encontrado",
                    summary = "No se encontró ${displayGameName(targetPackage)} instalado.",
                    targetPackage = targetPackage
                )
            )

        val sequence = BoosterPolicy.buildActivationSequence(store.restrictMetaServices)
        val initialStatuses = sequence.associateWith { BoosterStepStatus.PENDING }.toMutableMap()

        _stateFlow.update {
            it.copy(
                isRunning = true,
                currentScript = null,
                currentStepIndex = 0,
                totalSteps = sequence.size,
                progressFraction = 0.04f,
                stepStatuses = initialStatuses.toMap(),
                lastResults = emptyList(),
                statusMessage = "Conectando con Shizuku UserService..."
            )
        }

        val bindResult = ensureUserServiceBound()
        val service = when (bindResult) {
            is UserServiceBindResult.Connected -> bindResult.service
            is UserServiceBindResult.Failed -> {
                val report = buildUserServiceErrorReport(targetPackage, bindResult)
                _stateFlow.update {
                    it.copy(
                        isRunning = false,
                        currentScript = null,
                        progressFraction = 0f,
                        statusMessage = bindResult.reason
                    )
                }
                return@withLock Result.failure(BoosterDiagnosticException(report, bindResult.cause))
            }
        }

        val downscale = store.selectedDownscale.value
        val results = mutableListOf<BoosterScriptResult>()
        val failedScripts = mutableListOf<BoosterScriptResult>()

        sequence.forEachIndexed { index, scriptId ->
            val stepNumber = index + 1
            initialStatuses[scriptId] = BoosterStepStatus.RUNNING
            val startFraction = (index.toFloat() / sequence.size.toFloat()).coerceIn(0.06f, 0.98f)

            _stateFlow.update {
                it.copy(
                    currentScript = scriptId,
                    currentStepIndex = stepNumber,
                    totalSteps = sequence.size,
                    progressFraction = startFraction,
                    stepStatuses = initialStatuses.toMap(),
                    statusMessage = "Ejecutando ${scriptId.fileName} ($stepNumber/${sequence.size})..."
                )
            }

            val result = executeAssetScript(service, scriptId, targetPackage, downscale)
            results.add(result)
            initialStatuses[scriptId] = if (result.succeeded) BoosterStepStatus.SUCCESS else BoosterStepStatus.ERROR
            if (!result.succeeded) {
                failedScripts.add(result)
            }

            _stateFlow.update {
                it.copy(
                    progressFraction = (stepNumber.toFloat() / sequence.size.toFloat()).coerceIn(0f, 1f),
                    stepStatuses = initialStatuses.toMap(),
                    lastResults = results.toList()
                )
            }
        }

        store.markActive(targetPackage)
        _stateFlow.update {
            it.copy(
                isActive = true,
                isRunning = false,
                pendingRestoreAfterReboot = false,
                activePackage = targetPackage,
                currentScript = null,
                currentStepIndex = sequence.size,
                totalSteps = sequence.size,
                progressFraction = 1f,
                stepStatuses = initialStatuses.toMap(),
                lastResults = results.toList(),
                statusMessage = if (failedScripts.isEmpty()) {
                    "Booster activo para ${displayGameName(targetPackage)}. Se desactivará al salir del juego."
                } else {
                    "Booster activo con ${failedScripts.size} aviso(s). Revisa el reporte de error o la salida."
                }
            )
        }

        startMonitorService(targetPackage)

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(launchIntent) }
            .onFailure { error ->
                deactivateInternal("No se pudo abrir ${displayGameName(targetPackage)}; cambios restaurados.")
                return@withLock Result.failure(
                    buildDiagnosticFailure(
                        title = "No se pudo abrir Free Fire",
                        summary = "Falló startActivity para ${displayGameName(targetPackage)}.",
                        targetPackage = targetPackage,
                        cause = error
                    )
                )
            }

        if (failedScripts.isNotEmpty()) {
            val summary = failedScripts.joinToString("\n") {
                "• ${it.scriptId.fileName} (código ${it.exitCode}): ${it.output.take(180)}"
            }
            val report = ErrorReport(
                title = "Advertencia en scripts de Game Booster",
                summary = "${failedScripts.size} script(s) devolvieron error. Free Fire se abrió igualmente.",
                detailText = ErrorReportBuilder.buildText(
                    title = "Advertencia en scripts de Game Booster",
                    source = "BoosterScriptManager",
                    summary = summary,
                    timestamp = ErrorReportStore.formatNow(),
                    deviceInfo = ErrorReportStore.deviceSummary(),
                    appInfo = ErrorReportStore.appSummary(),
                    extraDiagnostics = collectShizukuDiagnostics(targetPackage) + mapOf(
                        "Scripts fallidos" to failedScripts.joinToString(", ") { "${it.scriptId.fileName}(${it.exitCode})" }
                    ),
                    errorMessage = results.joinToString("\n\n") {
                        "[${it.scriptId.fileName} · exit=${it.exitCode}]\n${it.output}"
                    }
                ),
                source = "Game Booster (.sh)"
            )
            return@withLock Result.failure(BoosterDiagnosticException(report))
        }

        Result.success(Unit)
    }

    /**
     * Ejecuta bajo demanda un script `.sh` de solo lectura (`verificar_restauracion.sh`
     * o `diagnostico_ping_red.sh`) exclusivamente mediante Shizuku UserService.
     */
    suspend fun runDiagnosticScript(
        scriptId: BoosterScriptId,
        targetPackage: String = store.activePackage ?: BoosterPolicy.FREE_FIRE_PACKAGE
    ): Result<BoosterScriptResult> = mutex.withLock {
        if (!scriptId.isDiagnosticOnly) {
            return@withLock Result.failure(
                buildDiagnosticFailure(
                    title = "Script no diagnóstico",
                    summary = "Solo se permiten scripts de solo lectura desde este botón.",
                    targetPackage = targetPackage
                )
            )
        }
        val safePkg = if (BoosterPolicy.isAllowedPackage(targetPackage)) {
            targetPackage
        } else {
            BoosterPolicy.FREE_FIRE_PACKAGE
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@withLock Result.failure(
                buildDiagnosticFailure(
                    title = "Android no compatible",
                    summary = "Los diagnósticos vía Shizuku requieren Android 11 o superior.",
                    targetPackage = safePkg
                )
            )
        }
        if (!isShizukuReady()) {
            return@withLock Result.failure(
                buildDiagnosticFailure(
                    title = "Shizuku no está listo",
                    summary = "Conecta y autoriza Shizuku primero para ejecutar ${scriptId.fileName}.",
                    targetPackage = safePkg
                )
            )
        }

        _stateFlow.update {
            it.copy(
                isRunning = true,
                currentScript = scriptId,
                currentStepIndex = 1,
                totalSteps = 1,
                progressFraction = 0.4f,
                statusMessage = "Ejecutando ${scriptId.fileName}..."
            )
        }

        val bindResult = ensureUserServiceBound()
        val service = when (bindResult) {
            is UserServiceBindResult.Connected -> bindResult.service
            is UserServiceBindResult.Failed -> {
                val report = buildUserServiceErrorReport(safePkg, bindResult)
                _stateFlow.update {
                    it.copy(
                        isRunning = false,
                        currentScript = null,
                        currentStepIndex = 0,
                        totalSteps = 0,
                        progressFraction = 0f,
                        statusMessage = bindResult.reason
                    )
                }
                return@withLock Result.failure(BoosterDiagnosticException(report, bindResult.cause))
            }
        }

        val scriptResult = executeAssetScript(service, scriptId, safePkg, "1.0")
        val updatedResults = _stateFlow.value.lastResults
            .filterNot { it.scriptId == scriptId }
            .plus(scriptResult)

        if (!store.isSessionActive) {
            unbindUserService()
        }

        _stateFlow.update {
            it.copy(
                isRunning = false,
                currentScript = null,
                currentStepIndex = 0,
                totalSteps = 0,
                progressFraction = 0f,
                lastResults = updatedResults,
                statusMessage = if (scriptResult.succeeded) {
                    "${scriptId.displayName} completado. Revisa la salida real abajo."
                } else {
                    "${scriptId.fileName} devolvió código ${scriptResult.exitCode}."
                }
            )
        }

        if (!scriptResult.succeeded) {
            return@withLock Result.failure(
                buildDiagnosticFailure(
                    title = "Error en ${scriptId.displayName}",
                    summary = "${scriptId.fileName} devolvió código ${scriptResult.exitCode}.",
                    targetPackage = safePkg,
                    extraDetails = mapOf("Salida" to scriptResult.output)
                )
            )
        }

        Result.success(scriptResult)
    }

    /**
     * Desactiva el booster, ejecuta `restaurar_modo_juego.sh` vía Shizuku,
     * detiene el monitor y desvincula el `UserService`.
     */
    suspend fun deactivateAndRestore(reason: String = "Sesión finalizada. Android restaurado."): Result<Unit> =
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

    private suspend fun deactivateInternal(reason: String): Result<Unit> {
        val pkg = store.activePackage
        stopMonitorService()

        _stateFlow.update {
            it.copy(
                isRunning = true,
                currentScript = BoosterScriptId.RESTAURAR_MODO_JUEGO,
                currentStepIndex = 0,
                totalSteps = 0,
                progressFraction = 0f,
                statusMessage = "Restaurando No Molestar, red, batería, GameManager y apps vía Shizuku..."
            )
        }

        val results = _stateFlow.value.lastResults.toMutableList()
        var restoredCleanly = false
        var restoreError: BoosterDiagnosticException? = null

        if (pkg != null && isShizukuReady()) {
            val service = boundService ?: when (val bindResult = ensureUserServiceBound()) {
                is UserServiceBindResult.Connected -> bindResult.service
                is UserServiceBindResult.Failed -> {
                    restoreError = BoosterDiagnosticException(
                        buildUserServiceErrorReport(pkg, bindResult),
                        bindResult.cause
                    )
                    null
                }
            }
            if (service != null) {
                val restoreResult = executeAssetScript(
                    service = service,
                    scriptId = BoosterScriptId.RESTAURAR_MODO_JUEGO,
                    targetPackage = pkg,
                    extraArg = "1.0"
                )
                results.add(restoreResult)
                restoredCleanly = restoreResult.succeeded
                if (!restoreResult.succeeded) {
                    restoreError = buildDiagnosticFailure(
                        title = "Error al restaurar Game Booster",
                        summary = "restaurar_modo_juego.sh devolvió código ${restoreResult.exitCode}.",
                        targetPackage = pkg,
                        extraDetails = mapOf("Salida" to restoreResult.output)
                    )
                }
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
                currentScript = null,
                progressFraction = 0f,
                lastResults = results,
                statusMessage = if (restoredCleanly || pkg == null) {
                    reason
                } else {
                    "Booster desactivado localmente. Conecta Shizuku para completar restaurar_modo_juego.sh."
                }
            )
        }

        return if (restoreError != null) Result.failure(restoreError) else Result.success(Unit)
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
                output = "No se pudo leer ${scriptId.assetPath}: ${error.javaClass.simpleName}: ${error.localizedMessage ?: "error"}"
            )
        }

        val rawResponse = runCatching {
            service.executeScript(scriptText, targetPackage, BoosterPolicy.sanitizeDownscale(extraArg))
        }.getOrElse { error ->
            "1|Error llamando a BoosterUserService: ${error.javaClass.simpleName}: ${error.localizedMessage ?: "desconocido"}"
        }

        BoosterPolicy.parseServiceResult(scriptId, rawResponse)
    }

    private suspend fun ensureUserServiceBound(): UserServiceBindResult {
        boundService?.let { existing ->
            if (runCatching { existing.asBinder().isBinderAlive }.getOrDefault(false)) {
                return UserServiceBindResult.Connected(existing)
            }
        }

        val preDiagnostics = collectShizukuDiagnostics(store.activePackage ?: BoosterPolicy.FREE_FIRE_PACKAGE)
        var capturedError: Throwable? = null
        var capturedReason: String? = null
        var pendingConn: ServiceConnection? = null

        val result = withContext(Dispatchers.Main) {
            withTimeoutOrNull(USER_SERVICE_TIMEOUT_MS) {
                suspendCancellableCoroutine<UserServiceBindResult> { continuation ->
                    val args = buildUserServiceArgs()
                    val conn = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                            if (binder == null) {
                                capturedReason = "Shizuku llamó a onServiceConnected pero devolvió un Binder nulo."
                                if (continuation.isActive) {
                                    continuation.resume(
                                        UserServiceBindResult.Failed(
                                            reason = capturedReason!!,
                                            diagnostics = preDiagnostics + ("ComponentName" to (name?.flattenToShortString() ?: "null"))
                                        )
                                    )
                                }
                                return
                            }
                            val stub = runCatching { IBoosterUserService.Stub.asInterface(binder) }
                                .onFailure { capturedError = it }
                                .getOrNull()
                            if (stub == null) {
                                capturedReason = "No se pudo convertir el Binder a IBoosterUserService."
                                if (continuation.isActive) {
                                    continuation.resume(
                                        UserServiceBindResult.Failed(
                                            reason = capturedReason!!,
                                            cause = capturedError,
                                            diagnostics = preDiagnostics
                                        )
                                    )
                                }
                                return
                            }
                            boundService = stub
                            if (continuation.isActive) {
                                continuation.resume(UserServiceBindResult.Connected(stub))
                            }
                        }

                        override fun onServiceDisconnected(name: ComponentName?) {
                            boundService = null
                            capturedReason = "BoosterUserService se desconectó inmediatamente al arrancar (el proceso privilegiado se cerró o falló)."
                            if (continuation.isActive) {
                                continuation.resume(
                                    UserServiceBindResult.Failed(
                                        reason = capturedReason!!,
                                        diagnostics = preDiagnostics + ("ComponentName" to (name?.flattenToShortString() ?: "null"))
                                    )
                                )
                            }
                        }
                    }
                    pendingConn = conn
                    serviceConnection = conn
                    runCatching {
                        Shizuku.bindUserService(args, conn)
                    }.onFailure { error ->
                        capturedError = error
                        capturedReason = "Shizuku.bindUserService lanzó ${error.javaClass.simpleName}: ${error.localizedMessage ?: "sin mensaje"}"
                        serviceConnection = null
                        if (continuation.isActive) {
                            continuation.resume(
                                UserServiceBindResult.Failed(
                                    reason = capturedReason!!,
                                    cause = error,
                                    diagnostics = preDiagnostics
                                )
                            )
                        }
                    }
                }
            }
        }

        if (result == null) {
            // Limpia el intento colgado para que el próximo reintento funcione limpio.
            val staleConn = pendingConn
            if (staleConn != null) {
                runCatching {
                    Shizuku.unbindUserService(buildUserServiceArgs(), staleConn, true)
                }
                if (serviceConnection === staleConn) {
                    serviceConnection = null
                }
            }
            return UserServiceBindResult.Failed(
                reason = capturedReason
                    ?: "Tiempo de espera agotado (${USER_SERVICE_TIMEOUT_MS / 1000}s) esperando a BoosterUserService de Shizuku.",
                cause = capturedError,
                diagnostics = preDiagnostics + mapOf(
                    "TimeoutMs" to USER_SERVICE_TIMEOUT_MS.toString(),
                    "CausaProbable" to "Shizuku tardó demasiado en levantar app_process o el fabricante mató el proceso en segundo plano."
                )
            )
        }
        return result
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
            .debuggable(false)
            .version(BuildConfig.VERSION_CODE)
            .tag(USER_SERVICE_TAG)
    }

    private fun buildUserServiceErrorReport(
        targetPackage: String,
        failed: UserServiceBindResult.Failed
    ): ErrorReport {
        val detail = ErrorReportBuilder.buildText(
            title = "No se pudo iniciar Shizuku UserService",
            source = "BoosterScriptManager.ensureUserServiceBound",
            summary = failed.reason,
            timestamp = ErrorReportStore.formatNow(),
            deviceInfo = ErrorReportStore.deviceSummary(),
            appInfo = ErrorReportStore.appSummary(),
            extraDiagnostics = failed.diagnostics + mapOf(
                "Paquete objetivo" to targetPackage,
                "ServiceTag" to USER_SERVICE_TAG,
                "ServiceVersion" to BuildConfig.VERSION_CODE.toString(),
                "Nota" to "No se ejecutó ningún script .sh porque falló el enlace con Shizuku UserService."
            ),
            errorClass = failed.cause?.javaClass?.name,
            errorMessage = failed.cause?.message ?: failed.reason,
            stackTrace = failed.cause?.let { ErrorReportStore.stackTraceOf(it) }
        )
        return ErrorReport(
            title = "Error al iniciar Shizuku UserService",
            summary = failed.reason,
            detailText = detail,
            source = "Shizuku UserService"
        )
    }

    private fun buildDiagnosticFailure(
        title: String,
        summary: String,
        targetPackage: String,
        cause: Throwable? = null,
        extraDetails: Map<String, String> = emptyMap()
    ): BoosterDiagnosticException {
        val report = ErrorReport(
            title = title,
            summary = summary,
            detailText = ErrorReportBuilder.buildText(
                title = title,
                source = "BoosterScriptManager",
                summary = summary,
                timestamp = ErrorReportStore.formatNow(),
                deviceInfo = ErrorReportStore.deviceSummary(),
                appInfo = ErrorReportStore.appSummary(),
                extraDiagnostics = collectShizukuDiagnostics(targetPackage) + extraDetails,
                errorClass = cause?.javaClass?.name,
                errorMessage = cause?.message ?: summary,
                stackTrace = cause?.let { ErrorReportStore.stackTraceOf(it) }
            ),
            source = "Game Booster"
        )
        return BoosterDiagnosticException(report, cause)
    }

    private fun collectShizukuDiagnostics(targetPackage: String): Map<String, String> {
        val ping = runCatching { Shizuku.pingBinder() }.getOrElse { "error:${it.javaClass.simpleName}" }
        val preV11 = if (ping == true) runCatching { Shizuku.isPreV11() }.getOrElse { "error:${it.javaClass.simpleName}" } else "n/a"
        val version = if (ping == true && preV11 == false) runCatching { Shizuku.getVersion() }.getOrElse { -1 } else -1
        val perm = if (ping == true && preV11 == false) runCatching { Shizuku.checkSelfPermission() }.getOrElse { -1 } else -1
        val uid = if (ping == true && preV11 == false && perm == PackageManager.PERMISSION_GRANTED) {
            runCatching { Shizuku.getUid() }.getOrElse { -1 }
        } else {
            -1
        }
        return linkedMapOf(
            "Shizuku pingBinder" to ping.toString(),
            "Shizuku isPreV11" to preV11.toString(),
            "Shizuku API version" to version.toString(),
            "Shizuku permission" to if (perm == PackageManager.PERMISSION_GRANTED) "GRANTED" else "CODE($perm)",
            "Shizuku UID" to uid.toString(),
            "Target package" to targetPackage,
            "Downscale" to store.selectedDownscale.value
        )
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
        private const val USER_SERVICE_TIMEOUT_MS = 20_000L

        fun displayGameName(pkg: String?): String = when (pkg) {
            BoosterPolicy.FREE_FIRE_MAX_PACKAGE -> "Free Fire MAX"
            BoosterPolicy.FREE_FIRE_PACKAGE -> "Free Fire"
            else -> "Free Fire"
        }
    }
}
