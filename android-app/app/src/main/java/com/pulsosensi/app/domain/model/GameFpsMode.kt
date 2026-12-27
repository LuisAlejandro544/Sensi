package com.pulsosensi.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Opciones de tasa de fotogramas del juego que el jugador selecciona ANTES
 * de analizar el video grabado con "Mostrar toques".
 * Permite ajustar el intervalo de muestreo y la tolerancia temporal en el motor Rust.
 */
@Serializable
enum class GameFpsMode(
    val displayName: String,
    val badgeText: String,
    val description: String,
    val targetFps: Int,
    val sampleIntervalMs: Long
) {
    NORMAL_30(
        displayName = "Normal",
        badgeText = "~30 FPS",
        description = "Modo ahorro o gama básica. Muestreo cada 33 ms para capturar el tirón completo.",
        targetFps = 30,
        sampleIntervalMs = 33L
    ),
    HIGH_60(
        displayName = "Alto (estándar)",
        badgeText = "~60 FPS",
        description = "Opción estándar competitiva en la mayoría de teléfonos de 60 Hz.",
        targetFps = 60,
        sampleIntervalMs = 20L
    ),
    HIGH_90(
        displayName = "Alto (fluido)",
        badgeText = "~90 FPS",
        description = "Para dispositivos con pantalla y modo de juego habilitado a 90 FPS.",
        targetFps = 90,
        sampleIntervalMs = 16L
    ),
    HIGH_120(
        displayName = "Alto (máximo)",
        badgeText = "~120 FPS",
        description = "Para equipos compatibles con 120 Hz/120 FPS y grabación fluida.",
        targetFps = 120,
        sampleIntervalMs = 14L
    )
}

/**
 * Resultado estructurado devuelto por el motor nativo en Rust tras analizar el clip.
 */
@Serializable
data class VideoAnalysisResult(
    val processed_frames: Int = 0,
    val dot_detections: Int = 0,
    val flick_count: Int = 0,
    val game_fps_target: Int = 60,
    val effective_ppi: Float = 320f,
    val median_speed_cm_per_sec: Float = 0f,
    val median_distance_cm: Float = 0f,
    val median_duration_ms: Float = 0f,
    val median_lift_angle_deg: Float = 0f,
    val median_curvature_ratio: Float = 1f,
    val flick_style: String = "Sin datos",
    val confidence: String = "Baja",
    val status_message: String = ""
)
