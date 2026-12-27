package com.pulsosensi.app.domain.model

/**
 * Catálogo inmutable de scripts `.sh` empaquetados dentro de `assets/booster/`
 * que se ejecutan exclusivamente mediante Shizuku UserService.
 */
enum class BoosterScriptId(
    val fileName: String,
    val displayName: String,
    val description: String,
    val isRestoreScript: Boolean = false,
    val isOptional: Boolean = false,
    val isDiagnosticOnly: Boolean = false
) {
    DIAGNOSTICO_RAM_CPU(
        fileName = "diagnostico_ram_cpu.sh",
        displayName = "Diagnóstico RAM / CPU",
        description = "Lee memoria disponible, temperatura y procesos pesados."
    ),
    LIMPIAR_CACHE_SISTEMA(
        fileName = "limpiar_cache_sistema.sh",
        displayName = "Limpiar caché del sistema",
        description = "Recorta caché temporal regenerable con pm trim-caches sin borrar datos."
    ),
    CERRAR_APPS_FONDO(
        fileName = "cerrar_apps_fondo.sh",
        displayName = "Cerrar y bloquear apps en fondo",
        description = "Cierra apps de usuario e impide que se reabran durante la partida protegiendo teclado, launcher, SMS/marcador, Shizuku y Free Fire."
    ),
    RESTRINGIR_SERVICIOS_META(
        fileName = "restringir_servicios_meta.sh",
        displayName = "Restringir servicios de Meta (opcional)",
        description = "Limita temporalmente com.facebook.services, com.facebook.system y com.facebook.appmanager sin deshabilitarlos ni tocar Google Play Services o WhatsApp.",
        isOptional = true
    ),
    MODO_NO_MOLESTAR_JUEGO(
        fileName = "modo_no_molestar_juego.sh",
        displayName = "No Molestar temporal",
        description = "Silencia notificaciones emergentes (conservando alarmas) para evitar tirones."
    ),
    OPTIMIZAR_RED_JUEGO(
        fileName = "optimizar_red_juego.sh",
        displayName = "Optimizar red en partida",
        description = "Restringe datos en segundo plano y pausa auto_sync protegiendo Free Fire, Shizuku y PulsoSensi."
    ),
    ENERGIA_SIN_AHORRO_JUEGO(
        fileName = "energia_sin_ahorro_juego.sh",
        displayName = "Ignorar ahorro de batería (20%)",
        description = "Desactiva temporalmente el ahorro de batería/umbral 20% y protege Free Fire de Doze."
    ),
    COMPILAR_JUEGO(
        fileName = "compilar_juego.sh",
        displayName = "Compilar Free Fire (ART)",
        description = "Precompila el juego con speed-profile para reducir tirones de CPU."
    ),
    MODO_JUEGO_RENDIMIENTO(
        fileName = "modo_juego_rendimiento.sh",
        displayName = "Modo juego rendimiento",
        description = "Activa GameManager performance y downscale en Android 12+."
    ),
    RESTAURAR_MODO_JUEGO(
        fileName = "restaurar_modo_juego.sh",
        displayName = "Restaurar sistema",
        description = "Desbloquea apps/Meta y restaura No Molestar, red, batería y GameManager al salir, apagar o reiniciar.",
        isRestoreScript = true
    ),
    VERIFICAR_RESTAURACION(
        fileName = "verificar_restauracion.sh",
        displayName = "Verificar restauración",
        description = "Solo lectura: comprueba si quedaron archivos .state pendientes y lee los ajustes actuales.",
        isDiagnosticOnly = true
    ),
    DIAGNOSTICO_PING_RED(
        fileName = "diagnostico_ping_red.sh",
        displayName = "Diagnóstico de ping y red",
        description = "Solo lectura: mide tipo de red, señal Wi-Fi, latencia y pérdida de paquetes.",
        isDiagnosticOnly = true
    );

    val assetPath: String
        get() = "booster/$fileName"
}

/** Opciones seguras de escalado interno de resolución (Android 12+ `cmd game`). */
enum class BoosterDownscaleOption(val value: String, val label: String) {
    RES_75("0.75", "75% (Máx. fluidez)"),
    RES_80("0.80", "80% (Equilibrado bajo)"),
    RES_85("0.85", "85% (Recomendado)"),
    RES_90("0.90", "90% (Calidad alta)"),
    RES_100("1.0", "100% (Nativo)")
}

/** Resultado real devuelto por `BoosterUserService.executeScript`. */
data class BoosterScriptResult(
    val scriptId: BoosterScriptId,
    val exitCode: Int,
    val output: String
) {
    val succeeded: Boolean
        get() = exitCode == 0
}

/** Estado individual de cada script `.sh` durante la ejecución en vivo. */
enum class BoosterStepStatus(val label: String) {
    PENDING("En espera"),
    RUNNING("Ejecutando..."),
    SUCCESS("OK"),
    ERROR("Error")
}

/** Estado observable de la sesión temporal de Game Booster para Free Fire. */
data class BoosterSessionState(
    val isActive: Boolean = false,
    val isRunning: Boolean = false,
    val pendingRestoreAfterReboot: Boolean = false,
    val activePackage: String? = null,
    val selectedDownscale: BoosterDownscaleOption = BoosterDownscaleOption.RES_85,
    val restrictMetaServices: Boolean = false,
    val currentScript: BoosterScriptId? = null,
    val currentStepIndex: Int = 0,
    val totalSteps: Int = 0,
    val progressFraction: Float = 0f,
    val stepStatuses: Map<BoosterScriptId, BoosterStepStatus> = emptyMap(),
    val lastResults: List<BoosterScriptResult> = emptyList(),
    val statusMessage: String = "Listo. Los scripts se activan al pulsar «Abrir Free Fire» y se restauran al salir."
)

/**
 * Reglas puras y parseadores del Game Booster (sin dependencias Android,
 * verificables con pruebas unitarias JUnit 4).
 */
object BoosterPolicy {
    const val FREE_FIRE_PACKAGE = "com.dts.freefireth"
    const val FREE_FIRE_MAX_PACKAGE = "com.dts.freefiremax"

    val ALLOWED_PACKAGES = setOf(FREE_FIRE_PACKAGE, FREE_FIRE_MAX_PACKAGE)
    val ALLOWED_DOWNSCALES = setOf("0.75", "0.80", "0.85", "0.90", "1.0")

    val ACTIVATION_SEQUENCE = listOf(
        BoosterScriptId.DIAGNOSTICO_RAM_CPU,
        BoosterScriptId.LIMPIAR_CACHE_SISTEMA,
        BoosterScriptId.CERRAR_APPS_FONDO,
        BoosterScriptId.MODO_NO_MOLESTAR_JUEGO,
        BoosterScriptId.OPTIMIZAR_RED_JUEGO,
        BoosterScriptId.ENERGIA_SIN_AHORRO_JUEGO,
        BoosterScriptId.COMPILAR_JUEGO,
        BoosterScriptId.MODO_JUEGO_RENDIMIENTO
    )

    /**
     * Construye la secuencia de activación respetando el interruptor opcional
     * para restringir temporalmente los servicios de sistema de Meta.
     */
    fun buildActivationSequence(restrictMetaServices: Boolean = false): List<BoosterScriptId> {
        if (!restrictMetaServices) return ACTIVATION_SEQUENCE
        return listOf(
            BoosterScriptId.DIAGNOSTICO_RAM_CPU,
            BoosterScriptId.LIMPIAR_CACHE_SISTEMA,
            BoosterScriptId.CERRAR_APPS_FONDO,
            BoosterScriptId.RESTRINGIR_SERVICIOS_META,
            BoosterScriptId.MODO_NO_MOLESTAR_JUEGO,
            BoosterScriptId.OPTIMIZAR_RED_JUEGO,
            BoosterScriptId.ENERGIA_SIN_AHORRO_JUEGO,
            BoosterScriptId.COMPILAR_JUEGO,
            BoosterScriptId.MODO_JUEGO_RENDIMIENTO
        )
    }

    private val RESUMED_ACTIVITY_REGEX = Regex(
        """(?:topResumedActivity|mResumedActivity|ResumedActivity)[^\n]*?([a-zA-Z0-9._]+)/"""
    )

    fun isAllowedPackage(pkg: String?): Boolean = !pkg.isNullOrBlank() && pkg in ALLOWED_PACKAGES

    fun sanitizeDownscale(raw: String?): String = if (raw in ALLOWED_DOWNSCALES) raw!! else "0.85"

    /** Convierte la respuesta `"exitCode|salida"` del UserService a [BoosterScriptResult]. */
    fun parseServiceResult(scriptId: BoosterScriptId, raw: String?): BoosterScriptResult {
        if (raw.isNullOrBlank()) {
            return BoosterScriptResult(scriptId, exitCode = -1, output = "Sin respuesta de Shizuku UserService.")
        }
        val sep = raw.indexOf('|')
        if (sep <= 0) {
            return BoosterScriptResult(scriptId, exitCode = -1, output = raw.trim())
        }
        val exitCode = raw.substring(0, sep).toIntOrNull() ?: -1
        val output = raw.substring(sep + 1).trim()
        return BoosterScriptResult(scriptId, exitCode = exitCode, output = output)
    }

    /** Extrae el nombre de paquete en primer plano desde la salida de `dumpsys activity activities`. */
    fun extractForegroundPackage(dumpsysOutput: String): String? {
        var found: String? = null
        dumpsysOutput.lineSequence().forEach { line ->
            if (line.contains("topResumedActivity") ||
                line.contains("mResumedActivity") ||
                line.contains("ResumedActivity")
            ) {
                val pkg = RESUMED_ACTIVITY_REGEX.find(line)?.groupValues?.getOrNull(1)
                if (!pkg.isNullOrBlank()) {
                    found = pkg
                    if (line.contains("topResumedActivity")) {
                        return pkg
                    }
                }
            }
        }
        return found
    }

    /** Decide si el usuario realmente salió de Free Fire (descartando null/vacío o la propia app en transición). */
    fun shouldDeactivateForForeground(
        activePackage: String,
        foregroundPackage: String?,
        missedChecks: Int,
        requiredMissedChecks: Int = 2
    ): Boolean {
        if (foregroundPackage.isNullOrBlank()) return false
        if (foregroundPackage == activePackage) return false
        return missedChecks >= requiredMissedChecks
    }
}
