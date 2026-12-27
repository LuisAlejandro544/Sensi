package com.pulsosensi.app.data.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import com.pulsosensi.app.domain.model.ShizukuStateResolver
import com.pulsosensi.app.domain.model.ShizukuStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import rikka.sui.Sui

/**
 * Gestor central del ciclo de vida de Shizuku y Sui dentro de PulsoSensi.
 *
 * Responsabilidades:
 * - Restringir el Game Booster vía Shizuku a **Android 11 o superior (API 30+)**,
 *   manteniendo el resto de PulsoSensi compatible con Android 7.0+ (`minSdk = 24`).
 * - Suscribirse a `addBinderReceivedListenerSticky`, `addBinderDeadListener` y
 *   `addRequestPermissionResultListener` siguiendo la documentación oficial de Shizuku-API.
 * - Comprobar `pingBinder()` antes de llamar a `isPreV11()`, `getVersion()`, `getUid()`
 *   o `checkSelfPermission()` para evitar `IllegalStateException`.
 * - Exponer `grantRuntimePermission(...)` delegando al puente Java exacto
 *   `ShizukuPackageManager.grantRuntimePermission(...)`.
 */
class ShizukuManager(
    private val context: Context,
    private val onShizukuReady: (() -> Unit)? = null
) {
    private val _statusFlow = MutableStateFlow(ShizukuStatus())
    val statusFlow: StateFlow<ShizukuStatus> = _statusFlow.asStateFlow()

    private var listenersRegistered = false

    private val isAndroid11OrAbove: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                refreshStatus(
                    errorOverride = if (granted) null else "Permiso de Shizuku rechazado por el usuario."
                )
            }
        }

    /** Registra los listeners oficiales de Shizuku/Sui una sola vez. */
    fun start() {
        if (!listenersRegistered) {
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
                listenersRegistered = true
            }.onFailure { error ->
                _statusFlow.value = buildSnapshot(
                    errorOverride = "Error inicializando Shizuku: ${error.localizedMessage ?: "desconocido"}"
                )
                return
            }
        }
        refreshStatus()
    }

    /** Libera los listeners para evitar fugas de memoria. */
    fun release() {
        if (!listenersRegistered) return
        runCatching { Shizuku.removeBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.removeRequestPermissionResultListener(permissionResultListener) }
        listenersRegistered = false
    }

    /** Recalcula el estado real de Android 11+, Shizuku, Sui y juegos instalados. */
    fun refreshStatus(errorOverride: String? = null) {
        val snapshot = buildSnapshot(errorOverride)
        _statusFlow.value = snapshot
        if (snapshot.isReadyForBooster) {
            onShizukuReady?.invoke()
        }
    }

    /**
     * Solicita el permiso de Shizuku siguiendo el flujo exacto de la documentación oficial:
     * valida Android 11+, binder vivo, versión >= v11 y estado previo del permiso.
     */
    fun requestPermission(): String? {
        if (!isAndroid11OrAbove) {
            refreshStatus()
            return "El Game Booster con Shizuku requiere Android 11 o superior."
        }

        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            refreshStatus()
            return "Inicia primero el servicio Shizuku (o Sui) para poder pedir permiso."
        }

        return runCatching {
            when {
                Shizuku.isPreV11() -> {
                    refreshStatus()
                    "Tu versión de Shizuku es anterior a v11 y no es compatible. Actualízala."
                }
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> {
                    refreshStatus()
                    "PulsoSensi ya tiene permiso de Shizuku."
                }
                Shizuku.shouldShowRequestPermissionRationale() -> {
                    refreshStatus()
                    "El permiso fue denegado permanentemente. Habilítalo desde la app Shizuku."
                }
                else -> {
                    Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
                    null
                }
            }
        }.getOrElse { error ->
            val msg = "No se pudo solicitar permiso a Shizuku: ${error.localizedMessage ?: "error desconocido"}"
            refreshStatus(errorOverride = msg)
            msg
        }
    }

    /**
     * Invoca `ShizukuPackageManager.grantRuntimePermission` solo cuando el equipo
     * es Android 11+, Shizuku está en línea y el permiso de Shizuku fue concedido.
     */
    fun grantRuntimePermission(
        packageName: String,
        permissionName: String,
        userId: Int = Process.myUid() / PER_USER_RANGE
    ): Result<Unit> {
        if (!isAndroid11OrAbove) {
            return Result.failure(UnsupportedOperationException("El Game Booster con Shizuku requiere Android 11 o superior."))
        }
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            return Result.failure(IllegalStateException("El servicio Shizuku no está activo."))
        }
        if (Shizuku.isPreV11() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return Result.failure(SecurityException("PulsoSensi no tiene permiso de Shizuku."))
        }
        return runCatching {
            ShizukuPackageManager.grantRuntimePermission(packageName, permissionName, userId)
        }
    }

    /** Intenta construir un Intent para abrir la app Shizuku si está instalada. */
    fun createOpenShizukuIntent(): Intent? {
        return runCatching {
            context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        }.getOrNull()
    }

    /** Intenta construir un Intent para abrir la página oficial de descarga de Shizuku. */
    fun createDownloadShizukuIntent(): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_DOWNLOAD_URL))
    }

    private fun buildSnapshot(errorOverride: String?): ShizukuStatus {
        val supportedAndroid = isAndroid11OrAbove
        val isInstalled = isPackageInstalled(SHIZUKU_PACKAGE)
        val isSui = runCatching { Sui.isSui() }.getOrDefault(false)
        val isFreeFire = isPackageInstalled(FREE_FIRE_PACKAGE)
        val isFreeFireMax = isPackageInstalled(FREE_FIRE_MAX_PACKAGE)
        val isBinderAlive = supportedAndroid && runCatching { Shizuku.pingBinder() }.getOrDefault(false)

        var isPreV11 = false
        var hasPermission = false
        var shouldShowRationale = false
        var version = -1
        var uid = -1
        var error = errorOverride

        if (isBinderAlive) {
            runCatching {
                isPreV11 = Shizuku.isPreV11()
                if (!isPreV11) {
                    version = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
                    hasPermission = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                    shouldShowRationale = !hasPermission && Shizuku.shouldShowRequestPermissionRationale()
                    if (hasPermission) {
                        uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
                    }
                }
            }.onFailure { throwable ->
                error = throwable.localizedMessage ?: "No se pudo consultar el estado del binder."
            }
        }

        val connectionState = ShizukuStateResolver.resolveConnectionState(
            isAndroid11OrAbove = supportedAndroid,
            isShizukuAppInstalled = isInstalled,
            isSuiDetected = isSui,
            isBinderAlive = isBinderAlive,
            isPreV11 = isPreV11,
            hasPermission = hasPermission,
            shouldShowRationale = shouldShowRationale
        )
        val privilegeMode = ShizukuStateResolver.resolvePrivilegeMode(
            isAndroid11OrAbove = supportedAndroid,
            isBinderAlive = isBinderAlive,
            hasPermission = hasPermission,
            uid = uid
        )

        return ShizukuStatus(
            isAndroid11OrAbove = supportedAndroid,
            isShizukuAppInstalled = isInstalled,
            isSuiDetected = isSui,
            isBinderAlive = isBinderAlive,
            isPreV11 = isPreV11,
            hasPermission = hasPermission,
            shouldShowRationale = shouldShowRationale,
            version = version,
            uid = uid,
            connectionState = connectionState,
            privilegeMode = privilegeMode,
            isFreeFireInstalled = isFreeFire,
            isFreeFireMaxInstalled = isFreeFireMax,
            lastError = error
        )
    }

    @Suppress("DEPRECATION")
    private fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        const val REQUEST_CODE_SHIZUKU = 4102
        const val PER_USER_RANGE = 100_000
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val SHIZUKU_DOWNLOAD_URL = "https://shizuku.rikka.app/download/"
        const val FREE_FIRE_PACKAGE = "com.dts.freefireth"
        const val FREE_FIRE_MAX_PACKAGE = "com.dts.freefiremax"
    }
}
