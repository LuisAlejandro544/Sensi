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
import kotlin.math.roundToInt
import kotlin.math.sqrt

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
        // Pantallas más pequeñas ofrecen menos centímetros de arrastre útil para el pulgar,
        // por lo que requieren un ligero incremento de sensibilidad; pantallas grandes o tablets
        // tienen mayor recorrido físico y permiten mayor precisión con un valor menor.
        val diagonalRefInches = 6.5f
        val diagonal = device.physicalDiagonalInches.coerceIn(4.2f, 13.5f)
        val displaySizeFactor = (diagonalRefInches / diagonal).let { raw ->
            (1f + (raw - 1f) * 0.42f).coerceIn(0.84f, 1.14f)
        }
        if (device.isUsingEstimatedPpi) {
            notes.add("El fabricante reportó xdpi/ydpi atípicos; se usó densityDpi (${device.densityDpi} dpi) como referencia física.")
        }

        // 3. Factor de frecuencia de refresco (Hz):
        // En pantallas de 90/120/144Hz cada fotograma tiene menor latencia visual y táctil,
        // permitiendo precisión algo más fina; en 60Hz se añade una ligera compensación de fluidez.
        val hz = device.refreshRateHz.coerceIn(45f, 165f)
        val refreshRateFactor = when {
            hz >= 140f -> 0.965f
            hz >= 115f -> 0.978f
            hz >= 85f -> 0.990f
            else -> 1.022f
        }
        if (device.maxSupportedRefreshRateHz - device.refreshRateHz >= 25f) {
            notes.add(
                "Tu pantalla soporta hasta ${device.maxSupportedRefreshRateHz.roundToInt()} Hz, " +
                    "pero actualmente está a ${device.refreshRateHz.roundToInt()} Hz. Subirlo mejora la estabilidad táctil."
            )
        }

        // 4. Factor de transición DPI:
        // Si el usuario activa "Con DPI" y aumenta su swDp, la respuesta táctil de Android ya
        // se vuelve más rápida por hardware; compensamos la sensibilidad dentro del juego para
        // evitar sobre-giro excesivo. Si elige "Sin DPI", este factor vale exactamente 1.0.
        val dpiTransitionFactor = if (request.dpiMode == DpiMode.WITH_DPI && recommendedDpi != currentDpi) {
            sqrt(currentDpi.toFloat() / recommendedDpi.toFloat()).coerceIn(0.82f, 1.12f)
        } else {
            1.0f
        }

        // 5. Factor de umbral táctil (scaledTouchSlop):
        // Cuanto mayor es el umbral de píxeles antes de detectar arrastre respecto al ancho real,
        // más pequeño impulso extra necesita el movimiento inicial.
        val slopFraction = device.touchSlopPx.toFloat() / device.shortSidePx.toFloat()
        val baselineSlopFraction = 0.022f
        val touchSlopFactor = (1f + (slopFraction - baselineSlopFraction) * 3.0f).coerceIn(0.96f, 1.06f)

        // 6. Factor de relación de aspecto:
        // Teléfonos muy alargados (20:9 / 21:9) ofrecen menos área vertical en horizontal.
        val aspect = device.aspectRatio.coerceIn(1.33f, 2.40f)
        val aspectRatioFactor = (1f + (aspect - 1.95f) * 0.08f).coerceIn(0.94f, 1.05f)

        // 7. Factor de estabilidad de memoria / gama:
        // Dispositivos con poca RAM pueden experimentar micro-tirones; reducir levemente
        // la ganancia evita saltos bruscos de mira en esos fotogramas.
        val ramStabilityFactor = when {
            device.isLowRamDevice || device.totalRamMb in 1..3200L -> 0.965f
            device.totalRamMb in 3201L..4600L -> 0.985f
            else -> 1.00f
        }
        if (ramStabilityFactor < 1.0f) {
            notes.add("Compensación de estabilidad aplicada por memoria RAM limitada (${String.format(java.util.Locale.US, "%.1f", device.totalRamGb)} GB).")
        }

        // 8. Factor de agarre (dedos) y ajuste fino manual (-10% a +10%).
        val gripFactor = request.gripStyle.speedFactor
        val fineTuneFactor = 1f + (request.fineTunePercent.coerceIn(-10, 10) / 100f)

        // 9. Factor real de calibración táctil (solo si el usuario deslizó en el panel).
        val calibrationSample = request.calibrationSample
        val calibrationFactor = if (calibrationSample != null && calibrationSample.averageSpeedCmPerSec > 0f) {
            // Referencia: velocidad media cómoda de barrido de pulgar = 18.0 cm/s.
            // Si el jugador mueve el dedo más rápido que el promedio, bajamos ligeramente
            // la sensibilidad para no pasarse; si mueve más lento, la subimos.
            val speedRefCmPerSec = 18.0f
            val ratio = speedRefCmPerSec / calibrationSample.averageSpeedCmPerSec.coerceIn(6f, 45f)
            (1f + (ratio - 1f) * 0.22f).coerceIn(0.88f, 1.14f).also {
                notes.add(
                    "Calibración táctil real integrada (${calibrationSample.sampleCount} muestras, " +
                        "${String.format(java.util.Locale.US, "%.1f", calibrationSample.averageSpeedCmPerSec)} cm/s)."
                )
            }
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
            ).coerceIn(0.68f, 1.28f)

        val effectiveBaseRatio = (request.preference.baseRatio * combinedFactor).coerceIn(0.32f, 0.99f)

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
        val fireButtonPercent = ((baseFireButtonDp.toFloat() / device.smallestWidthDp.coerceAtLeast(300)) * 100f)
            .roundToInt()
            .coerceIn(10, 28)

        // Sub-perfiles individuales por cada arma elegida.
        val weaponResults = weapons.map { weapon ->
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
                fireButtonDp = computeFireButtonDp(device, request, weapon.fireButtonScaleOffset)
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
            general = compute(1.06f, generalMul),
            redDot = compute(0.95f, redDotMul),
            scope2x = compute(0.84f, scope2xMul),
            scope4x = compute(0.71f, scope4xMul),
            sniperScope = compute(0.46f, sniperMul),
            freeLook = compute(0.68f, freeLookMul)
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
}
