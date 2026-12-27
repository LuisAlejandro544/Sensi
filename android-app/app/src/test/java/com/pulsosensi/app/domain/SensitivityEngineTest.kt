package com.pulsosensi.app.domain

import com.pulsosensi.app.domain.engine.SensitivityEngine
import com.pulsosensi.app.domain.model.DeviceProfile
import com.pulsosensi.app.domain.model.DpiMode
import com.pulsosensi.app.domain.model.GripStyle
import com.pulsosensi.app.domain.model.SensitivityPreference
import com.pulsosensi.app.domain.model.SensitivityRequest
import com.pulsosensi.app.domain.model.SensitivityScale
import com.pulsosensi.app.domain.model.TouchCalibrationSample
import com.pulsosensi.app.domain.model.WeaponClass
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Suite de pruebas unitarias JVM para verificar que SensitivityEngine produce
 * resultados deterministas, físicamente coherentes y seguros en todo tipo de equipos.
 */
class SensitivityEngineTest {

    private val engine = SensitivityEngine()

    private fun samplePhone(
        widthPx: Int = 1080,
        heightPx: Int = 2400,
        densityDpi: Int = 440,
        xdpi: Float = 395f,
        ydpi: Float = 395f,
        swDp: Int = 392,
        hz: Float = 120f,
        ramMb: Long = 8192L,
        isLowRam: Boolean = false,
        hasGyro: Boolean = true
    ): DeviceProfile = DeviceProfile(
        manufacturer = "Generico",
        model = "Modelo Test",
        deviceCode = "test_dev",
        androidVersion = "15",
        sdkInt = 35,
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        widthPx = widthPx,
        heightPx = heightPx,
        densityDpi = densityDpi,
        xdpi = xdpi,
        ydpi = ydpi,
        densityScale = densityDpi / 160f,
        smallestWidthDp = swDp,
        screenWidthDp = swDp,
        screenHeightDp = 872,
        refreshRateHz = hz,
        maxSupportedRefreshRateHz = hz,
        totalRamMb = ramMb,
        isLowRamDevice = isLowRam,
        touchSlopPx = 24,
        minFlingVelocityPxPerSec = 150,
        maxFlingVelocityPxPerSec = 24000,
        systemPointerSpeed = 0,
        hasGyroscope = hasGyro,
        gyroscopeMaxRateHz = if (hasGyro) 200f else 0f,
        isUsingEstimatedPpi = false
    )

    @Test
    fun deberia_ser_determinista_para_misma_entrada() {
        val device = samplePhone()
        val request = SensitivityRequest(
            preference = SensitivityPreference.MEDIUM,
            dpiMode = DpiMode.WITHOUT_DPI,
            selectedWeapons = listOf(WeaponClass.SHOTGUN, WeaponClass.SMG)
        )
        val first = engine.generate(device, request, nowMillis = 100L, profileId = "id-1")
        val second = engine.generate(device, request, nowMillis = 100L, profileId = "id-1")
        assertEquals(first, second)
    }

    @Test
    fun sin_dpi_conserva_el_smallest_width_real() {
        val device = samplePhone(swDp = 411)
        val result = engine.generate(
            device,
            SensitivityRequest(dpiMode = DpiMode.WITHOUT_DPI, preference = SensitivityPreference.HIGH)
        )
        assertEquals(411, result.currentDpi)
        assertEquals(411, result.recommendedDpi)
        assertEquals(1.04f, result.breakdown.dpiTransitionFactor)
    }

    @Test
    fun curva_dic2026_coloca_valores_media_en_rango_competitivo() {
        val device = samplePhone(widthPx = 1080, heightPx = 2400, swDp = 392, hz = 120f, ramMb = 6144L)
        val result = engine.generate(
            device,
            SensitivityRequest(
                preference = SensitivityPreference.MEDIUM,
                dpiMode = DpiMode.WITHOUT_DPI,
                selectedWeapons = listOf(WeaponClass.ASSAULT_RIFLE, WeaponClass.SMG)
            )
        )
        assertTrue(result.unifiedValues.general in 170..200)
        assertTrue(result.unifiedValues.redDot in 170..200)
        assertTrue(result.unifiedValues.scope2x in 148..185)
        assertTrue(result.unifiedValues.scope4x in 130..168)
        assertTrue(result.unifiedValues.sniperScope in 85..125)
        assertTrue(result.unifiedValues.freeLook in 55..100)
        assertTrue(result.fireButtonPercent in 40..52)
        assertTrue(result.weaponResults.all { it.fireButtonPercent in 40..52 })
        assertTrue(result.weaponResults.all { it.fireButtonPercent in 40..52 })
    }

    @Test
    fun equipo_ram_baja_recibe_impulso_para_evitar_mira_pesada() {
        val lowRam = samplePhone(ramMb = 3072L, isLowRam = true, hz = 60f)
        val highRam = samplePhone(ramMb = 8192L, isLowRam = false, hz = 60f)
        val req = SensitivityRequest(preference = SensitivityPreference.LOW, dpiMode = DpiMode.WITH_DPI)
        val lowRes = engine.generate(lowRam, req)
        val highRes = engine.generate(highRam, req)
        assertTrue(lowRes.breakdown.ramStabilityFactor > highRes.breakdown.ramStabilityFactor)
        assertTrue(lowRes.unifiedValues.general >= highRes.unifiedValues.general)
    }

    @Test
    fun con_dpi_respeta_limites_seguros_en_pantalla_pequena() {
        val smallDevice = samplePhone(widthPx = 720, heightPx = 1520, xdpi = 320f, ydpi = 320f, swDp = 500, hz = 60f)
        val result = engine.generate(
            smallDevice,
            SensitivityRequest(dpiMode = DpiMode.WITH_DPI, preference = SensitivityPreference.HIGH)
        )
        assertTrue(result.recommendedDpi in result.minSafeDpi..result.maxSafeDpi)
    }

    @Test
    fun preferencia_alta_genera_mayor_sensibilidad_que_baja() {
        val device = samplePhone()
        val low = engine.generate(device, SensitivityRequest(preference = SensitivityPreference.LOW, dpiMode = DpiMode.WITH_DPI))
        val high = engine.generate(device, SensitivityRequest(preference = SensitivityPreference.HIGH, dpiMode = DpiMode.WITH_DPI))
        assertTrue(high.unifiedValues.general > low.unifiedValues.general)
        assertTrue(high.unifiedValues.redDot > low.unifiedValues.redDot)
    }

    @Test
    fun escopeta_produce_general_mas_alto_que_francotirador() {
        val device = samplePhone()
        val result = engine.generate(
            device,
            SensitivityRequest(selectedWeapons = listOf(WeaponClass.SHOTGUN, WeaponClass.SNIPER))
        )
        val shotgun = result.weaponResults.first { it.weapon == WeaponClass.SHOTGUN }
        val sniper = result.weaponResults.first { it.weapon == WeaponClass.SNIPER }
        assertTrue(shotgun.values.general > sniper.values.general)
        assertTrue(sniper.values.sniperScope > shotgun.values.sniperScope)
    }

    @Test
    fun escala_100_y_escala_200_mantienen_proporcion() {
        val device = samplePhone()
        val base200 = engine.generate(device, SensitivityRequest(scale = SensitivityScale.SCALE_200))
        val base100 = engine.generate(device, SensitivityRequest(scale = SensitivityScale.SCALE_100))
        assertTrue(base100.unifiedValues.general in 1..100)
        assertTrue(base200.unifiedValues.general in 1..200)
        assertTrue(base200.unifiedValues.general > base100.unifiedValues.general)
    }

    @Test
    fun giroscopio_solo_se_genera_cuando_existe_sensor_fisico() {
        val withoutGyro = samplePhone(hasGyro = false)
        val withGyro = samplePhone(hasGyro = true)
        val resNoGyro = engine.generate(withoutGyro, SensitivityRequest(useGyroscope = true))
        val resWithGyro = engine.generate(withGyro, SensitivityRequest(useGyroscope = true))
        assertNull(resNoGyro.gyroscopeValues)
        assertNotNull(resWithGyro.gyroscopeValues)
    }

    @Test
    fun xdpi_corrupto_no_rompe_calculo_y_usa_density_dpi() {
        val broken = samplePhone(xdpi = 1.0f, ydpi = 25.4f, densityDpi = 420)
        val result = engine.generate(broken, SensitivityRequest(gripStyle = GripStyle.THREE_FINGERS))
        assertEquals(420f, broken.effectivePpi)
        assertTrue(result.unifiedValues.general in 1..200)
    }

    @Test
    fun calibracion_tactil_rapida_reduce_sensibilidad_para_evitar_sobregiro() {
        val device = samplePhone()
        val slow = engine.generate(
            device,
            SensitivityRequest(
                preference = SensitivityPreference.LOW,
                dpiMode = DpiMode.WITH_DPI,
                calibrationSample = TouchCalibrationSample(
                    averageSpeedCmPerSec = 9.0f,
                    averageDistanceCm = 3.0f,
                    sampleCount = 3,
                    measuredAtMillis = 1L
                )
            )
        )
        val fast = engine.generate(
            device,
            SensitivityRequest(
                preference = SensitivityPreference.LOW,
                dpiMode = DpiMode.WITH_DPI,
                calibrationSample = TouchCalibrationSample(
                    averageSpeedCmPerSec = 32.0f,
                    averageDistanceCm = 4.2f,
                    sampleCount = 3,
                    measuredAtMillis = 1L
                )
            )
        )
        assertTrue(slow.unifiedValues.general > fast.unifiedValues.general)
    }

    @Test
    fun calibracion_inclinada_y_curva_compensa_al_alza_frente_a_vertical_recta() {
        val device = samplePhone()
        val straight = engine.generate(
            device,
            SensitivityRequest(
                preference = SensitivityPreference.LOW,
                dpiMode = DpiMode.WITH_DPI,
                calibrationSample = TouchCalibrationSample(
                    averageSpeedCmPerSec = 18.0f,
                    averageDistanceCm = 3.0f,
                    sampleCount = 4,
                    measuredAtMillis = 1L,
                    averageLiftAngleDeg = 82.0f,
                    averageCurvatureRatio = 1.03f
                )
            )
        )
        val slantedCurved = engine.generate(
            device,
            SensitivityRequest(
                preference = SensitivityPreference.LOW,
                dpiMode = DpiMode.WITH_DPI,
                calibrationSample = TouchCalibrationSample(
                    averageSpeedCmPerSec = 18.0f,
                    averageDistanceCm = 3.0f,
                    sampleCount = 4,
                    measuredAtMillis = 1L,
                    averageLiftAngleDeg = 22.0f,
                    averageCurvatureRatio = 1.38f
                )
            )
        )
        assertTrue(slantedCurved.breakdown.calibrationFactor > straight.breakdown.calibrationFactor)
        assertTrue(slantedCurved.unifiedValues.general > straight.unifiedValues.general)
    }
}
