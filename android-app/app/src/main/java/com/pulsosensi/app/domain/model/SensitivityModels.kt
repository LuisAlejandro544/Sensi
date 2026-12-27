package com.pulsosensi.app.domain.model

import kotlinx.serialization.Serializable

/** Preferencia global de velocidad de cámara elegida por el jugador. */
@Serializable
enum class SensitivityPreference(
    val displayName: String,
    val description: String,
    val baseRatio: Float,
    val dpiDeltaRatio: Float
) {
    LOW(
        displayName = "Baja (Control)",
        description = "Mayor precisión y menos sobre-giro. Ideal para mantener estabilidad a media y larga distancia.",
        baseRatio = 0.62f,
        dpiDeltaRatio = -0.04f
    ),
    MEDIUM(
        displayName = "Media (Equilibrada)",
        description = "Balance real entre velocidad de giro y control fino de mira para todo tipo de partidas.",
        baseRatio = 0.76f,
        dpiDeltaRatio = 0.14f
    ),
    HIGH(
        displayName = "Alta (Agresiva)",
        description = "Respuesta inmediata para giros de 180°, levantamientos rápidos y reflejos cercanos.",
        baseRatio = 0.89f,
        dpiDeltaRatio = 0.32f
    )
}

/** Define si el perfil calcula un nuevo "Ancho más pequeño" (DPI) o conserva el real del teléfono. */
@Serializable
enum class DpiMode(
    val displayName: String,
    val description: String
) {
    WITHOUT_DPI(
        displayName = "Sin DPI",
        description = "Conserva tu ancho más pequeño actual y adapta cada mira a la densidad real de tu pantalla."
    ),
    WITH_DPI(
        displayName = "Con DPI",
        description = "Calcula un DPI seguro recomendado dentro de límites estables y calibra las miras en base a ese valor."
    )
}

/** Cantidad de dedos / estilo de agarre usado al jugar. */
@Serializable
enum class GripStyle(
    val displayName: String,
    val description: String,
    val speedFactor: Float,
    val fireButtonFactor: Float
) {
    TWO_FINGERS(
        displayName = "2 dedos (Pulgares)",
        description = "Control clásico con pulgares; requiere un botón de disparo cómodo y fácil de alcanzar.",
        speedFactor = 1.03f,
        fireButtonFactor = 1.04f
    ),
    THREE_FINGERS(
        displayName = "3 dedos",
        description = "Un dedo superior dedica control independiente, permitiendo mayor precisión en movimiento.",
        speedFactor = 0.99f,
        fireButtonFactor = 0.97f
    ),
    FOUR_FINGERS(
        displayName = "4+ dedos (Garra)",
        description = "Control simultáneo avanzado; permite bajar un poco el sobre-giro sin perder rapidez.",
        speedFactor = 0.96f,
        fireButtonFactor = 0.92f
    )
}

/** Escala numérica del juego donde el usuario aplicará los valores calculados. */
@Serializable
enum class SensitivityScale(
    val maxValue: Int,
    val displayName: String,
    val subtitle: String
) {
    SCALE_200(
        maxValue = 200,
        displayName = "Escala 0 - 200",
        subtitle = "Estándar actual en la mayoría de shooters móviles modernos"
    ),
    SCALE_100(
        maxValue = 100,
        displayName = "Escala 0 - 100",
        subtitle = "Formato clásico porcentual para ajustes tradicionales"
    )
}

/**
 * Medición opcional real obtenida del panel táctil de calibración dentro de la app.
 * Reemplaza estimaciones teóricas cuando el jugador realiza sus propios deslizamientos.
 */
@Serializable
data class TouchCalibrationSample(
    val averageSpeedCmPerSec: Float,
    val averageDistanceCm: Float,
    val sampleCount: Int,
    val measuredAtMillis: Long
)

/**
 * Parámetros de entrada recopilados en el asistente multipaso.
 */
@Serializable
data class SensitivityRequest(
    val profileName: String = "",
    val preference: SensitivityPreference = SensitivityPreference.MEDIUM,
    val dpiMode: DpiMode = DpiMode.WITHOUT_DPI,
    val selectedWeapons: List<WeaponClass> = listOf(WeaponClass.ASSAULT_RIFLE, WeaponClass.SMG),
    val gripStyle: GripStyle = GripStyle.TWO_FINGERS,
    val scale: SensitivityScale = SensitivityScale.SCALE_200,
    val useGyroscope: Boolean = false,
    val fineTunePercent: Int = 0, // Rango [-10, +10]
    val calibrationSample: TouchCalibrationSample? = null
)

/** Valores numéricos finales de cada mira para un ajuste o arma específica. */
@Serializable
data class SensitivityValues(
    val general: Int,
    val redDot: Int,
    val scope2x: Int,
    val scope4x: Int,
    val sniperScope: Int,
    val freeLook: Int
)

/** Perfil específico calculado para una clase de arma concreta. */
@Serializable
data class WeaponSensitivityResult(
    val weapon: WeaponClass,
    val values: SensitivityValues,
    val fireButtonDp: Int
)

/** Explicación auditable de cada factor real que intervino en el cálculo. */
@Serializable
data class CalculationBreakdown(
    val effectivePpi: Float,
    val diagonalInches: Float,
    val aspectRatio: Float,
    val currentSmallestWidthDp: Int,
    val targetSmallestWidthDp: Int,
    val baseRatio: Float,
    val displaySizeFactor: Float,
    val refreshRateFactor: Float,
    val dpiTransitionFactor: Float,
    val touchSlopFactor: Float,
    val aspectRatioFactor: Float,
    val ramStabilityFactor: Float,
    val gripFactor: Float,
    val calibrationFactor: Float,
    val fineTuneFactor: Float,
    val finalFactor: Float,
    val usedGyroAdjustment: Boolean,
    val notes: List<String>
)

/** Resultado completo devuelto por SensitivityEngine y almacenable en DataStore. */
@Serializable
data class SensitivityProfile(
    val id: String,
    val name: String,
    val createdAtMillis: Long,
    val deviceSummary: String,
    val request: SensitivityRequest,
    val unifiedValues: SensitivityValues,
    val weaponResults: List<WeaponSensitivityResult>,
    val currentDpi: Int,
    val recommendedDpi: Int,
    val minSafeDpi: Int,
    val maxSafeDpi: Int,
    val fireButtonDp: Int,
    val fireButtonPercent: Int,
    val suggestedPointerSpeed: Int,
    val gyroscopeValues: SensitivityValues?,
    val breakdown: CalculationBreakdown
)
