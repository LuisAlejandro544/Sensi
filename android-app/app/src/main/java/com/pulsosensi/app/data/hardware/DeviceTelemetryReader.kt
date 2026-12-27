package com.pulsosensi.app.data.hardware

import android.app.ActivityManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.ViewConfiguration
import android.view.WindowManager
import com.pulsosensi.app.domain.model.DeviceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lee los parámetros físicos y de configuración reales del teléfono usando
 * únicamente APIs públicas de Android (sin root, sin permisos invasivos y
 * sin tocar propiedades del sistema persist.sys.*).
 *
 * Se ejecuta dentro de Dispatchers.IO / Default mediante corrutinas para
 * nunca bloquear el hilo principal de la interfaz.
 */
class DeviceTelemetryReader(
    private val context: Context
) {

    /**
     * Recolecta una instantánea fresca de pantalla, DPI (smallestWidthDp),
     * frecuencia de refresco (Hz), RAM total, touch slop, ABI y giroscopio.
     */
    suspend fun readDeviceProfile(): DeviceProfile = withContext(Dispatchers.IO) {
        val resources = context.resources
        val metrics = resources.displayMetrics
        val config = resources.configuration

        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

        val display: Display? = displayManager.getDisplay(Display.DEFAULT_DISPLAY)

        // Resolución real física del panel (incluyendo barras del sistema).
        val (realWidthPx, realHeightPx) = readRealResolution(windowManager, display, metrics)

        // Frecuencia de refresco actual y máxima soportada por el panel.
        val activeHz = display?.refreshRate ?: 60f
        val maxHz = display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: activeHz

        // Memoria RAM total y bandera de dispositivo de baja memoria.
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        val totalRamMb = (memoryInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L)

        // Parámetros táctiles internos usados por Android para distinguir toque vs arrastre.
        val viewConfig = ViewConfiguration.get(context)

        // Lectura de solo lectura de la velocidad de puntero del sistema (-7 a +7).
        val pointerSpeed = runCatching {
            Settings.System.getInt(context.contentResolver, "pointer_speed", 0)
        }.getOrDefault(0).coerceIn(-7, 7)

        // Verificación real de giroscopio físico y frecuencia máxima en Hz.
        val gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val gyroMaxHz = if (gyroSensor != null && gyroSensor.minDelay > 0) {
            (1_000_000f / gyroSensor.minDelay.toFloat()).coerceIn(25f, 1000f)
        } else {
            0f
        }

        val xdpi = metrics.xdpi
        val ydpi = metrics.ydpi
        val isEstimatedPpi = !(xdpi in 80f..800f && ydpi in 80f..800f)

        DeviceProfile(
            manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }.ifBlank { "Android" },
            model = Build.MODEL.orEmpty().ifBlank { "Dispositivo" },
            deviceCode = Build.DEVICE.orEmpty().ifBlank { "generic" },
            androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "?" },
            sdkInt = Build.VERSION.SDK_INT,
            supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty().ifEmpty { listOf("arm64-v8a") },
            widthPx = realWidthPx,
            heightPx = realHeightPx,
            densityDpi = metrics.densityDpi,
            xdpi = xdpi,
            ydpi = ydpi,
            densityScale = metrics.density,
            smallestWidthDp = config.smallestScreenWidthDp.coerceAtLeast(240),
            screenWidthDp = config.screenWidthDp,
            screenHeightDp = config.screenHeightDp,
            refreshRateHz = activeHz,
            maxSupportedRefreshRateHz = maxHz.coerceAtLeast(activeHz),
            totalRamMb = totalRamMb,
            isLowRamDevice = activityManager.isLowRamDevice,
            touchSlopPx = viewConfig.scaledTouchSlop.coerceAtLeast(4),
            minFlingVelocityPxPerSec = viewConfig.scaledMinimumFlingVelocity,
            maxFlingVelocityPxPerSec = viewConfig.scaledMaximumFlingVelocity,
            systemPointerSpeed = pointerSpeed,
            hasGyroscope = gyroSensor != null,
            gyroscopeMaxRateHz = gyroMaxHz,
            isUsingEstimatedPpi = isEstimatedPpi
        )
    }

    /**
     * Obtiene la resolución real compatible con Android 7.0+ (minSdk 24).
     * En Android 11+ (API 30) usa maximumWindowMetrics; en versiones anteriores
     * recurre a getRealMetrics protegido contra excepciones.
     */
    @Suppress("DEPRECATION")
    private fun readRealResolution(
        windowManager: WindowManager,
        display: Display?,
        fallbackMetrics: DisplayMetrics
    ): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width().coerceAtLeast(1) to bounds.height().coerceAtLeast(1)
        } else {
            val realMetrics = DisplayMetrics()
            runCatching {
                display?.getRealMetrics(realMetrics)
            }
            val w = if (realMetrics.widthPixels > 0) realMetrics.widthPixels else fallbackMetrics.widthPixels
            val h = if (realMetrics.heightPixels > 0) realMetrics.heightPixels else fallbackMetrics.heightPixels
            w.coerceAtLeast(1) to h.coerceAtLeast(1)
        }
    }
}
