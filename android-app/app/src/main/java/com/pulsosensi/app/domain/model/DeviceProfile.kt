package com.pulsosensi.app.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Representa los datos reales de hardware y pantalla leídos directamente
 * desde las APIs oficiales de Android (sin root ni propiedades persist.sys.*).
 *
 * Todos estos valores se utilizan en SensitivityEngine para calcular
 * sensibilidades reproducibles y ajustadas al dispositivo físico real.
 */
@Serializable
data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    val deviceCode: String,
    val androidVersion: String,
    val sdkInt: Int,
    val supportedAbis: List<String>,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val xdpi: Float,
    val ydpi: Float,
    val densityScale: Float,
    val smallestWidthDp: Int,
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val refreshRateHz: Float,
    val maxSupportedRefreshRateHz: Float,
    val totalRamMb: Long,
    val isLowRamDevice: Boolean,
    val touchSlopPx: Int,
    val minFlingVelocityPxPerSec: Int,
    val maxFlingVelocityPxPerSec: Int,
    val systemPointerSpeed: Int,
    val hasGyroscope: Boolean,
    val gyroscopeMaxRateHz: Float,
    val isUsingEstimatedPpi: Boolean
) {
    /** Lado corto en píxeles (orientación vertical o altura en horizontal). */
    val shortSidePx: Int get() = min(widthPx, heightPx).coerceAtLeast(1)

    /** Lado largo en píxeles (ancho útil en modo horizontal de juego). */
    val longSidePx: Int get() = max(widthPx, heightPx).coerceAtLeast(1)

    /** Relación de aspecto normalizada (ej: 2.22 para 20:9, 1.78 para 16:9). */
    val aspectRatio: Float get() = longSidePx.toFloat() / shortSidePx.toFloat()

    /**
     * Densidad física efectiva (píxeles por pulgada reales).
     * Algunos fabricantes reportan valores corruptos de xdpi/ydpi (como 1.0 o 25.4),
     * por lo que se valida el rango realista [80..800] con respaldo a densityDpi.
     */
    val effectivePpi: Float
        get() {
            val validX = xdpi in 80f..800f
            val validY = ydpi in 80f..800f
            return if (validX && validY) {
                (xdpi + ydpi) / 2f
            } else {
                densityDpi.coerceIn(120, 640).toFloat()
            }
        }

    /** Diagonal física real en pulgadas calculada por el teorema de Pitágoras. */
    val physicalDiagonalInches: Float
        get() {
            val widthIn = shortSidePx / effectivePpi
            val heightIn = longSidePx / effectivePpi
            return sqrt(widthIn * widthIn + heightIn * heightIn)
        }

    /** Ancho físico del lado corto en centímetros (espacio real de barrido del pulgar). */
    val shortSideCm: Float
        get() = (shortSidePx / effectivePpi) * 2.54f

    /** Ancho físico del lado largo en centímetros. */
    val longSideCm: Float
        get() = (longSidePx / effectivePpi) * 2.54f

    /** Indica si el dispositivo dispone de soporte de arquitectura 64 bits. */
    val is64BitSupported: Boolean
        get() = supportedAbis.any { it.contains("64") }

    /** Etiqueta legible de arquitectura principal (64 bits o 32 bits). */
    val architectureLabel: String
        get() {
            val primary = supportedAbis.firstOrNull() ?: "desconocida"
            return if (primary.contains("64")) "$primary (64-bit)" else "$primary (32-bit)"
        }

    /** RAM total expresada en gigabytes con un decimal aproximado. */
    val totalRamGb: Float
        get() = totalRamMb / 1024f

    /** Tiempo teórico entre fotogramas en milisegundos según los Hz activos. */
    val frameTimeMs: Float
        get() = 1000f / refreshRateHz.coerceIn(30f, 240f)
}
