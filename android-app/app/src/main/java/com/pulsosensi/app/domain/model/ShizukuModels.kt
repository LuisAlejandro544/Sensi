package com.pulsosensi.app.domain.model

/**
 * Estados posibles de conexión y autorización entre PulsoSensi y Shizuku/Sui.
 * Este archivo es Kotlin puro (sin dependencias Android) para poder probarse con JUnit.
 *
 * El Game Booster con Shizuku requiere Android 11 o superior (API 30+), donde
 * Shizuku funciona con depuración inalámbrica sin PC.
 */
enum class ShizukuConnectionState(val label: String) {
    /** El dispositivo ejecuta Android 10 o anterior (el Game Booster requiere Android 11+). */
    UNSUPPORTED_ANDROID_VERSION("Requiere Android 11+"),

    /** No se detecta la app Shizuku ni el módulo Sui activos. */
    NOT_INSTALLED("Shizuku no instalado"),

    /** Shizuku está instalado, pero el servicio (binder) no está iniciado. */
    NOT_RUNNING("Servicio detenido"),

    /** Versión de Shizuku anterior a v11 (no compatible según la documentación oficial). */
    UNSUPPORTED_PRE_V11("Versión antigua (pre-v11)"),

    /** El binder está activo, pero el usuario aún no autoriza a PulsoSensi. */
    PERMISSION_REQUIRED("Permiso pendiente"),

    /** El usuario marcó "Denegar y no volver a preguntar" en Shizuku. */
    PERMISSION_DENIED_PERMANENTLY("Permiso denegado"),

    /** Shizuku/Sui está activo y autorizado: listo para ejecutar acciones privilegiadas. */
    READY("Conectado y listo")
}

/**
 * Identidad (UID Linux) con la que Shizuku o Sui ejecuta llamadas de sistema.
 */
enum class ShizukuPrivilegeMode(val label: String, val uidLabel: String) {
    UNKNOWN("Sin conexión", "—"),
    ADB_SHELL("Modo ADB / Shell", "UID 2000"),
    ROOT("Modo Root", "UID 0"),
    OTHER("Modo personalizado", "UID otro")
}

/**
 * Instantánea inmutable del estado real de Shizuku/Sui y de las ediciones de Free Fire instaladas.
 */
data class ShizukuStatus(
    val isAndroid11OrAbove: Boolean = false,
    val isShizukuAppInstalled: Boolean = false,
    val isSuiDetected: Boolean = false,
    val isBinderAlive: Boolean = false,
    val isPreV11: Boolean = false,
    val hasPermission: Boolean = false,
    val shouldShowRationale: Boolean = false,
    val version: Int = -1,
    val uid: Int = -1,
    val connectionState: ShizukuConnectionState = ShizukuConnectionState.UNSUPPORTED_ANDROID_VERSION,
    val privilegeMode: ShizukuPrivilegeMode = ShizukuPrivilegeMode.UNKNOWN,
    val isFreeFireInstalled: Boolean = false,
    val isFreeFireMaxInstalled: Boolean = false,
    val lastError: String? = null
) {
    val isReadyForBooster: Boolean
        get() = isAndroid11OrAbove && connectionState == ShizukuConnectionState.READY

    val installedGameSummary: String
        get() = when {
            isFreeFireInstalled && isFreeFireMaxInstalled -> "Free Fire y Free Fire MAX"
            isFreeFireInstalled -> "Free Fire"
            isFreeFireMaxInstalled -> "Free Fire MAX"
            else -> "No detectado"
        }
}

/**
 * Resuelve de forma determinista el estado de conexión y el modo de privilegio
 * a partir de las señales crudas reportadas por Android y por la API de Shizuku/Sui.
 */
object ShizukuStateResolver {

    const val MIN_GAME_BOOSTER_SDK = 30 // Android 11 (R)
    const val UID_ROOT = 0
    const val UID_SHELL = 2000

    fun resolveConnectionState(
        isAndroid11OrAbove: Boolean,
        isShizukuAppInstalled: Boolean,
        isSuiDetected: Boolean,
        isBinderAlive: Boolean,
        isPreV11: Boolean,
        hasPermission: Boolean,
        shouldShowRationale: Boolean
    ): ShizukuConnectionState {
        if (!isAndroid11OrAbove) {
            return ShizukuConnectionState.UNSUPPORTED_ANDROID_VERSION
        }
        if (!isBinderAlive) {
            return if (isShizukuAppInstalled || isSuiDetected) {
                ShizukuConnectionState.NOT_RUNNING
            } else {
                ShizukuConnectionState.NOT_INSTALLED
            }
        }
        if (isPreV11) {
            return ShizukuConnectionState.UNSUPPORTED_PRE_V11
        }
        if (hasPermission) {
            return ShizukuConnectionState.READY
        }
        return if (shouldShowRationale) {
            ShizukuConnectionState.PERMISSION_DENIED_PERMANENTLY
        } else {
            ShizukuConnectionState.PERMISSION_REQUIRED
        }
    }

    fun resolvePrivilegeMode(
        isAndroid11OrAbove: Boolean,
        isBinderAlive: Boolean,
        hasPermission: Boolean,
        uid: Int
    ): ShizukuPrivilegeMode {
        if (!isAndroid11OrAbove || !isBinderAlive || !hasPermission || uid < 0) {
            return ShizukuPrivilegeMode.UNKNOWN
        }
        return when (uid) {
            UID_ROOT -> ShizukuPrivilegeMode.ROOT
            UID_SHELL -> ShizukuPrivilegeMode.ADB_SHELL
            else -> ShizukuPrivilegeMode.OTHER
        }
    }
}
