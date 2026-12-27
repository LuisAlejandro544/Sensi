package com.pulsosensi.app.domain.engine

import com.pulsosensi.app.domain.model.CalculationBreakdown
import com.pulsosensi.app.domain.model.DeviceProfile
import com.pulsosensi.app.domain.model.DpiMode
import com.pulsosensi.app.domain.model.SensitivityProfile
import com.pulsosensi.app.domain.model.SensitivityRequest
import com.pulsosensi.app.domain.model.SensitivityScale
import com.pulsosensi.app.domain.model.SensitivityValues
import com.pulsosensi.app.domain.model.WeaponClass
import com.pulsosensi.app.domain.model.WeaponSensitivityResult
import java.util.UUID
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Motor matemático puro y determinista de PulsoSensi.
 *
 * No utiliza números aleatorios ni valores inventados: cada número final
 * se deriva de propiedades físicas reales del dispositivo (píxeles/pulgada,
 * diagonal física, ancho más pequeño swDp, Hz de pantalla, touch slop,
 * relación de aspecto, RAM y opcionalmente la velocidad real de arrastre
 * medida en el panel de calibración táctil).
 *
 * Al ser Kotlin puro sin dependencias de Android Context, se puede probar
 * directamente con pruebas unitarias rápidas en JVM.
 */
class SensitivityEngine {

    /**
     * Genera un perfil completo de sensibilidad y DPI seguro para el dispositivo dado.
     *
     * @param device Telemetría real leída de Android mediante DeviceTelemetryReader.
     * @param request Preferencias seleccionadas por el usuario en el asistente.
     * @param nowMillis Marca de tiempo de generación (inyectable para pruebas reproducibles).
     * @param profileId Identificador único (inyectable para pruebas reproducibles).
     */
    fun generate(
        device: DeviceProfile,
        request: SensitivityRequest,
        nowMillis: Long = System.currentTimeMillis(),
        profileId: String = UUID.randomUUID().toString()
    ): SensitivityProfile {
        val weapons = request.selectedWeapons.ifEmpty { listOf(WeaponClass.ASSAULT_RIFLE) }
        val maxScale = request.scale.maxValue
        val notes = mutableListOf<String>()

        // 1. Rango seguro de "Ancho más pequeño" (DPI en Opciones de desarrollador).
        val (minSafeDpi, maxSafeDpi) = computeSafeDpiBounds(device)
        val currentDpi = device.smallestWidthDp.coerceIn(280, 960)
        val recommendedDpi = computeRecommendedDpi(
            device = device,
            request = request,
            currentDpi = currentDpi,
            minSafeDpi = minSafeDpi,
            maxSafeDpi = maxSafeDpi,
            notes = notes
        )

        // 2. Factor físico de tamaño de pantalla:
        // Pantallas compactas ofrecen menos recorrido físico de pulgar; paneles grandes
        // requieren un recorte muy leve para no volar por encima del objetivo.
        val diagonalRefInches = 6.5f
        val diagonal = device.physicalDiagonalInches.coerceIn(4.2f, 13.5f)
        val displaySizeFactor = (diagonalRefInches / diagonal).let { raw ->
            (1f + (raw - 1f) * 0.25f).coerceIn(0.90f, 1.08f)
        }
        if (device.isUsingEstimatedPpi) {
            notes.add("El fabricante reportó xdpi/ydpi atípicos; se usó densityDpi (${device.densityDpi} dpi) como referencia física.")
        }

        // 3. Factor de frecuencia de refresco (Hz):
        // En 60Hz el panel se siente más pesado y requiere mayor margen para levantar mira;
        // en 90/120/144Hz la respuesta táctil ya es más fluida y solo se modera ligeramente.
        val hz = device.refreshRateHz.coerceIn(45f, 165f)
        val refreshRateFactor = when {
            hz >= 140f -> 0.950f
            hz >= 115f -> 0.970f
            hz >= 85f -> 0.985f
            else -> 1.040f
        }
        if (device.maxSupportedRefreshRateHz - device.refreshRateHz >= 25f) {
            notes.add(
                "Tu pantalla soporta hasta ${device.maxSupportedRefreshRateHz.roundToInt()} Hz, " +
                    "pero actualmente está a ${device.refreshRateHz.roundToInt()} Hz. Subirlo mejora la estabilidad táctil."
            )
        }

        // 4. Factor de transición DPI (curva suavizada dic-2026):
        // - Sin DPI: si el equipo conserva un swDp bajo (<= 430 dp), necesita un empujón
        //   extra en las barras del juego para que la mira no se quede pegada al pecho.
        // - Con DPI: el aumento de swDp agiliza la respuesta; se compensa suavemente
        //   con exponente 0.14 (evitando recortes bruscos que mataban el levantamiento).
        val dpiTransitionFactor = when {
            request.dpiMode == DpiMode.WITHOUT_DPI -> if (currentDpi <= 430) 1.040f else 1.00f
            recommendedDpi != currentDpi -> (currentDpi.toFloat() / recommendedDpi.toFloat())
                .pow(0.14f)
                .coerceIn(0.92f, 1.05f)
            else -> 1.0f
        }

        // 5. Factor de umbral táctil (scaledTouchSlop):
        val slopFraction = device.touchSlopPx.toFloat() / device.shortSidePx.toFloat()
        val baselineSlopFraction = 0.022f
        val touchSlopFactor = (1f + (slopFraction - baselineSlopFraction) * 2.4f).coerceIn(0.98f, 1.05f)

        // 6. Factor de relación de aspecto:
        val aspect = device.aspectRatio.coerceIn(1.33f, 2.40f)
        val aspectRatioFactor = (1f + (aspect - 1.95f) * 0.06f).coerceIn(0.97f, 1.04f)

        // 7. Factor de memoria / fluidez (corregido):
        // Equipos de gama baja (2–3 GB RAM) tienen menor fluidez de respuesta táctil y en la
        // práctica necesitan sensibilidades más altas para despegar la mira del pecho.
        val ramStabilityFactor = when {
            device.isLowRamDevice || device.totalRamMb in 1..3400L -> 1.045f
            device.totalRamMb in 3401L..6200L -> 1.015f
            else -> 1.00f
        }
        if (ramStabilityFactor > 1.0f) {
            notes.add("Impulso adicional aplicado por gama de RAM (${String.format(java.util.Locale.US, "%.1f", device.totalRamGb)} GB) para evitar mira pesada.")
        }

        // 8. Factor de agarre (dedos) y ajuste fino manual (-10% a +10%).
        val gripFactor = request.gripStyle.speedFactor
        val fineTuneFactor = 1f + (request.fineTunePercent.coerceIn(-10, 10) / 100f)

        // 9. Factor real de calibración táctil (velocidad + ángulo/curvatura opcionales de Rust).
        val calibrationSample = request.calibrationSample
        val calibrationFactor = if (calibrationSample != null && calibrationSample.averageSpeedCmPerSec > 0f) {
            val speedRefCmPerSec = 18.0f
            val ratio = speedRefCmPerSec / calibrationSample.averageSpeedCmPerSec.coerceIn(6f, 45f)
            val speedFactor = (1f + (ratio - 1f) * 0.18f).coerceIn(0.91f, 1.11f)

            // Si el levantamiento sale inclinado/chueco (< 72°), parte del movimiento se pierde en X.
            val liftAngle = calibrationSample.averageLiftAngleDeg
            val angleFactor = if (liftAngle != null && liftAngle in 1f..90f && liftAngle < 72f) {
                val clampedAngle = liftAngle.coerceIn(12f, 72f)
                (1f + ((72f - clampedAngle) / 60f) * 0.08f).coerceIn(1.00f, 1.08f)
            } else {
                1.0f
            }

            // En arrastre en J/curvo (> 1.15), parte de la trayectoria se consume en la curva inicial.
            val curvature = calibrationSample.averageCurvatureRatio
            val curvatureFactor = if (curvature != null && curvature > 1.15f) {
                val clampedCurve = curvature.coerceIn(1.15f, 1.70f)
                (1f + ((clampedCurve - 1.15f) / 0.55f) * 0.04f).coerceIn(1.00f, 1.04f)
            } else {
                1.0f
            }

            val extraParts = buildList {
                if (liftAngle != null && liftAngle in 1f..90f) {
                    add("ángulo ${String.format(java.util.Locale.US, "%.0f°", liftAngle)}")
                }
                if (curvature != null && curvature >= 1.15f) {
                    add("curvatura ${String.format(java.util.Locale.US, "%.2f", curvature)}")
                }
            }
            val extraSuffix = if (extraParts.isNotEmpty()) ", ${extraParts.joinToString(", ")}" else ""
            notes.add(
                "Calibración real integrada (${calibrationSample.sampleCount} muestras, " +
                    "${String.format(java.util.Locale.US, "%.1f", calibrationSample.averageSpeedCmPerSec)} cm/s$extraSuffix)."
            )
            if (liftAngle != null && liftAngle in 1f..35f) {
                notes.add("Se detectó levantamiento muy inclinado; se añadió un refuerzo vertical controlado para evitar tiros al pecho.")
            }

            (speedFactor * angleFactor * curvatureFactor).coerceIn(0.91f, 1.16f)
        } else {
            1.0f
        }

        val combinedFactor = (
            displaySizeFactor *
                refreshRateFactor *
                dpiTransitionFactor *
                touchSlopFactor *
                aspectRatioFactor *
                ramStabilityFactor *
                gripFactor *
                calibrationFactor *
                fineTuneFactor
            ).coerceIn(0.80f, 1.24f)

        val effectiveBaseRatio = (request.preference.baseRatio * combinedFactor).coerceIn(0.60f, 1.00f)

        // Promedio de multiplicadores de todas las armas seleccionadas para el perfil unificado.
        val avgGeneral = weapons.map { it.generalMultiplier }.average().toFloat()
        val avgRedDot = weapons.map { it.redDotMultiplier }.average().toFloat()
        val avg2x = weapons.map { it.scope2xMultiplier }.average().toFloat()
        val avg4x = weapons.map { it.scope4xMultiplier }.average().toFloat()
        val avgSniper = weapons.map { it.sniperMultiplier }.average().toFloat()
        val avgFreeLook = weapons.map { it.freeLookMultiplier }.average().toFloat()
        val avgButtonOffset = weapons.map { it.fireButtonScaleOffset }.average().toFloat()

        val unifiedValues = buildSensitivityValues(
            baseRatio = effectiveBaseRatio,
            maxScale = maxScale,
            generalMul = avgGeneral,
            redDotMul = avgRedDot,
            scope2xMul = avg2x,
            scope4xMul = avg4x,
            sniperMul = avgSniper,
            freeLookMul = avgFreeLook
        )

        val baseFireButtonDp = computeFireButtonDp(
            device = device,
            request = request,
            extraOffset = avgButtonOffset
        )
        val fireButtonPercent = computeFireButtonPercent(baseFireButtonDp)

        // Sub-perfiles individuales por cada arma elegida.
        val weaponResults = weapons.map { weapon ->
            val weaponButtonDp = computeFireButtonDp(device, request, weapon.fireButtonScaleOffset)
            WeaponSensitivityResult(
                weapon = weapon,
                values = buildSensitivityValues(
                    baseRatio = effectiveBaseRatio,
                    maxScale = maxScale,
                    generalMul = weapon.generalMultiplier,
                    redDotMul = weapon.redDotMultiplier,
                    scope2xMul = weapon.scope2xMultiplier,
                    scope4xMul = weapon.scope4xMultiplier,
                    sniperMul = weapon.sniperMultiplier,
                    freeLookMul = weapon.freeLookMultiplier
                ),
                fireButtonDp = weaponButtonDp,
                fireButtonPercent = computeFireButtonPercent(weaponButtonDp)
            )
        }

        // Velocidad de puntero sugerida en ajustes de Android (escala interna de 0 a 7 visible en algunos menús).
        val suggestedPointerSpeed = when {
            request.dpiMode == DpiMode.WITH_DPI -> when (request.preference) {
                com.pulsosensi.app.domain.model.SensitivityPreference.LOW -> 4
                com.pulsosensi.app.domain.model.SensitivityPreference.MEDIUM -> 5
                com.pulsosensi.app.domain.model.SensitivityPreference.HIGH -> 6
            }
            else -> when (request.preference) {
                com.pulsosensi.app.domain.model.SensitivityPreference.LOW -> 4
                com.pulsosensi.app.domain.model.SensitivityPreference.MEDIUM -> 5
                com.pulsosensi.app.domain.model.SensitivityPreference.HIGH -> 7
            }
        }

        // Sensibilidad específica de giroscopio únicamente si el hardware real tiene giroscopio.
        val gyroValues = if (request.useGyroscope && device.hasGyroscope) {
            notes.add("Giroscopio físico detectado (hasta ${device.gyroscopeMaxRateHz.roundToInt()} Hz). Se generó bloque separado para giroscopio.")
            buildSensitivityValues(
                baseRatio = (effectiveBaseRatio * 0.90f).coerceIn(0.30f, 0.98f),
                maxScale = maxScale,
                generalMul = 1.05f,
                redDotMul = 1.02f,
                scope2xMul = 0.94f,
                scope4xMul = 0.86f,
                sniperMul = 0.72f,
                freeLookMul = 0.92f
            )
        } else {
            if (request.useGyroscope && !device.hasGyroscope) {
                notes.add("Este teléfono no reporta sensor de giroscopio físico; se omitieron valores de giroscopio.")
            }
            null
        }

        val generatedName = request.profileName.trim().ifEmpty {
            val modeLabel = if (request.dpiMode == DpiMode.WITH_DPI) "DPI $recommendedDpi" else "Sin DPI"
            val weaponTag = if (weapons.size == 1) weapons.first().shortLabel else "${weapons.size} armas"
            "${request.preference.displayName.substringBefore(" ")} · $modeLabel · $weaponTag"
        }

        val breakdown = CalculationBreakdown(
            effectivePpi = device.effectivePpi,
            diagonalInches = diagonal,
            aspectRatio = aspect,
            currentSmallestWidthDp = currentDpi,
            targetSmallestWidthDp = recommendedDpi,
            baseRatio = request.preference.baseRatio,
            displaySizeFactor = displaySizeFactor,
            refreshRateFactor = refreshRateFactor,
            dpiTransitionFactor = dpiTransitionFactor,
            touchSlopFactor = touchSlopFactor,
            aspectRatioFactor = aspectRatioFactor,
            ramStabilityFactor = ramStabilityFactor,
            gripFactor = gripFactor,
            calibrationFactor = calibrationFactor,
            fineTuneFactor = fineTuneFactor,
            finalFactor = combinedFactor,
            usedGyroAdjustment = gyroValues != null,
            notes = notes
        )

        return SensitivityProfile(
            id = profileId,
            name = generatedName,
            createdAtMillis = nowMillis,
            deviceSummary = "${device.manufacturer} ${device.model} · ${device.shortSidePx}×${device.longSidePx} · ${hz.roundToInt()} Hz",
            request = request.copy(selectedWeapons = weapons),
            unifiedValues = unifiedValues,
            weaponResults = weaponResults,
            currentDpi = currentDpi,
            recommendedDpi = recommendedDpi,
            minSafeDpi = minSafeDpi,
            maxSafeDpi = maxSafeDpi,
            fireButtonDp = baseFireButtonDp,
            fireButtonPercent = fireButtonPercent,
            suggestedPointerSpeed = suggestedPointerSpeed,
            gyroscopeValues = gyroValues,
            breakdown = breakdown
        )
    }

    /**
     * Convierte un conjunto de sensibilidades de una escala a otra (ej. 0–200 ↔ 0–100)
     * preservando la proporción exacta sin distorsión.
     */
    fun rescale(values: SensitivityValues, from: SensitivityScale, to: SensitivityScale): SensitivityValues {
        if (from == to) return values
        val factor = to.maxValue.toFloat() / from.maxValue.toFloat()
        fun mapVal(v: Int): Int = (v * factor).roundToInt().coerceIn(1, to.maxValue)
        return SensitivityValues(
            general = mapVal(values.general),
            redDot = mapVal(values.redDot),
            scope2x = mapVal(values.scope2x),
            scope4x = mapVal(values.scope4x),
            sniperScope = mapVal(values.sniperScope),
            freeLook = mapVal(values.freeLook)
        )
    }

    /**
     * Calcula los límites seguros de DPI ("Ancho más pequeño") según la diagonal física
     * y resolución nativa para impedir que la interfaz del sistema quede ilegible.
     */
    internal fun computeSafeDpiBounds(device: DeviceProfile): Pair<Int, Int> {
        val diagonal = device.physicalDiagonalInches
        val minSafe = when {
            diagonal >= 8.0f -> 480
            else -> 360
        }
        val maxSafe = when {
            diagonal >= 9.0f -> 900
            diagonal >= 7.5f -> 760
            device.shortSidePx >= 1200 -> 680
            device.shortSidePx >= 1000 -> 640
            diagonal < 6.0f -> 560
            else -> 600
        }
        return minSafe to maxSafe
    }

    private fun computeRecommendedDpi(
        device: DeviceProfile,
        request: SensitivityRequest,
        currentDpi: Int,
        minSafeDpi: Int,
        maxSafeDpi: Int,
        notes: MutableList<String>
    ): Int {
        if (request.dpiMode == DpiMode.WITHOUT_DPI) {
            notes.add("Modo Sin DPI activo: se mantiene tu ancho más pequeño real ($currentDpi dp).")
            return currentDpi
        }

        // Redondeo al múltiplo de 10 para valores limpios y fáciles de introducir manualmente.
        val rawTarget = currentDpi * (1f + request.preference.dpiDeltaRatio)
        val resolutionBonus = if (device.shortSidePx >= 1080) 15f else 0f
        val hzBonus = if (device.refreshRateHz >= 115f) 10f else 0f
        val rounded = (((rawTarget + resolutionBonus + hzBonus) / 10f).roundToInt()) * 10

        val clamped = rounded.coerceIn(minSafeDpi, maxSafeDpi)
        if (rounded > maxSafeDpi) {
            notes.add("El DPI se limitó al máximo seguro ($maxSafeDpi dp) para proteger la lectura del sistema en tu pantalla.")
        } else {
            notes.add("DPI seguro calculado dentro del rango [$minSafeDpi - $maxSafeDpi dp] usando tu swDp actual ($currentDpi dp).")
        }
        return clamped
    }

    private fun buildSensitivityValues(
        baseRatio: Float,
        maxScale: Int,
        generalMul: Float,
        redDotMul: Float,
        scope2xMul: Float,
        scope4xMul: Float,
        sniperMul: Float,
        freeLookMul: Float
    ): SensitivityValues {
        fun compute(channelWeight: Float, weaponMul: Float): Int {
            val scaled = baseRatio * channelWeight * weaponMul * maxScale
            return scaled.roundToInt().coerceIn((maxScale * 0.12f).roundToInt(), maxScale)
        }

        return SensitivityValues(
            general = compute(1.00f, generalMul),
            redDot = compute(1.01f, redDotMul),
            scope2x = compute(0.90f, scope2xMul),
            scope4x = compute(0.81f, scope4xMul),
            sniperScope = compute(0.58f, sniperMul),
            freeLook = compute(0.44f, freeLookMul)
        )
    }

    private fun computeFireButtonDp(
        device: DeviceProfile,
        request: SensitivityRequest,
        extraOffset: Float
    ): Int {
        // Tamaño base proporcional al espacio físico de agarre del pulgar (diagonal real).
        val baseDp = when {
            device.physicalDiagonalInches < 6.0f -> 56f
            device.physicalDiagonalInches < 6.6f -> 52f
            device.physicalDiagonalInches < 7.5f -> 49f
            else -> 44f
        }
        val preferenceFactor = when (request.preference) {
            com.pulsosensi.app.domain.model.SensitivityPreference.LOW -> 1.04f
            com.pulsosensi.app.domain.model.SensitivityPreference.MEDIUM -> 1.00f
            com.pulsosensi.app.domain.model.SensitivityPreference.HIGH -> 0.95f
        }
        return (baseDp * request.gripStyle.fireButtonFactor * preferenceFactor * (1f + extraOffset))
            .roundToInt()
            .coerceIn(38, 72)
    }

    /**
     * Convierte la referencia física interna a porcentaje real del editor de botones
     * dentro del juego (rango competitivo habitual: 40% - 52%).
     */
    private fun computeFireButtonPercent(buttonDp: Int): Int {
        return ((buttonDp - 38f) / (72f - 38f) * 12f + 40f)
            .roundToInt()
            .coerceIn(40, 52)
    }
}
