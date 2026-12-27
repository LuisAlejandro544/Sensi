package com.pulsosensi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.domain.model.TouchCalibrationSample
import com.pulsosensi.app.ui.components.InfoKeyValueRow
import com.pulsosensi.app.ui.components.SectionCard
import com.pulsosensi.app.ui.components.SectionHeader
import com.pulsosensi.app.ui.components.TouchCalibrationDialog
import com.pulsosensi.app.ui.state.PulsoSensiUiState
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalEmerald
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateBorder
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pantalla dedicada de auditoría real del teléfono.
 * Muestra cada parámetro físico y de sistema leído por DeviceTelemetryReader
 * y permite abrir el calibrador táctil real para medir la velocidad del pulgar.
 */
@Composable
fun DeviceAuditScreen(
    uiState: PulsoSensiUiState,
    onRefreshHardware: () -> Unit,
    onSaveCalibration: (TouchCalibrationSample) -> Unit,
    onClearCalibration: () -> Unit
) {
    val device = uiState.deviceProfile
    val metric = uiState.settings.useMetricUnits
    var showCalibrationDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Configuración real del equipo",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Lectura directa de Android APIs sin root ni ajustes invasivos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        if (device != null) {
            // Pantalla y densidad física
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader(
                            title = "Pantalla y DPI",
                            subtitle = "Geometría real usada para calcular tus miras",
                            icon = Icons.Rounded.Smartphone,
                            accent = SignalCyan
                        )
                        HorizontalDivider(color = SlateBorder, modifier = Modifier.padding(vertical = 4.dp))
                        InfoKeyValueRow("Resolución real", "${device.shortSidePx} × ${device.longSidePx} px")
                        InfoKeyValueRow("Ancho más pequeño (DPI)", "${device.smallestWidthDp} dp", SignalOrange)
                        InfoKeyValueRow("Density DPI lógico", "${device.densityDpi} dpi")
                        InfoKeyValueRow("PPI físico efectivo", String.format(Locale.US, "%.1f ppi", device.effectivePpi))
                        InfoKeyValueRow("Diagonal real", String.format(Locale.US, "%.2f pulgadas", device.physicalDiagonalInches))
                        val sizeText = if (metric) {
                            String.format(Locale.US, "%.1f × %.1f cm", device.shortSideCm, device.longSideCm)
                        } else {
                            String.format(
                                Locale.US,
                                "%.2f × %.2f in",
                                device.shortSideCm / 2.54f,
                                device.longSideCm / 2.54f
                            )
                        }
                        InfoKeyValueRow("Área física útil", sizeText)
                        InfoKeyValueRow("Refresco activo / máx", "${device.refreshRateHz.roundToInt()} / ${device.maxSupportedRefreshRateHz.roundToInt()} Hz", SignalCyan)
                        InfoKeyValueRow("Tiempo por fotograma", String.format(Locale.US, "%.1f ms", device.frameTimeMs))
                        InfoKeyValueRow("Relación de aspecto", String.format(Locale.US, "%.2f : 1", device.aspectRatio))
                    }
                }
            }

            // Parámetros táctiles y calibración real del pulgar
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = "Respuesta táctil y sensores",
                            subtitle = "Parámetros de entrada de ViewConfiguration y SensorManager",
                            icon = Icons.Rounded.TouchApp,
                            accent = SignalEmerald
                        )
                        HorizontalDivider(color = SlateBorder, modifier = Modifier.padding(vertical = 2.dp))
                        InfoKeyValueRow("Touch Slop (arrastre mínimo)", "${device.touchSlopPx} px")
                        InfoKeyValueRow("Velocidad fling mínima", "${device.minFlingVelocityPxPerSec} px/s")
                        InfoKeyValueRow("Velocidad fling máxima", "${device.maxFlingVelocityPxPerSec} px/s")
                        InfoKeyValueRow("Velocidad puntero sistema", "${device.systemPointerSpeed} (-7 a +7)")
                        InfoKeyValueRow(
                            "Giroscopio físico",
                            if (device.hasGyroscope) "Sí (${device.gyroscopeMaxRateHz.roundToInt()} Hz)" else "No detectado",
                            if (device.hasGyroscope) SignalEmerald else TextSecondary
                        )

                        uiState.lastCalibration?.let { sample ->
                            HorizontalDivider(color = SlateBorder, modifier = Modifier.padding(vertical = 2.dp))
                            InfoKeyValueRow(
                                "Calibración de tu pulgar",
                                String.format(Locale.US, "%.1f cm/s (%d trazos)", sample.averageSpeedCmPerSec, sample.sampleCount),
                                SignalOrange
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showCalibrationDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Calibrar dedo")
                            }
                            if (uiState.lastCalibration != null) {
                                OutlinedButton(
                                    onClick = onClearCalibration,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Limpiar")
                                }
                            }
                        }
                    }
                }
            }

            // Arquitectura y sistema (32/64 bits)
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader(
                            title = "Sistema y arquitectura",
                            subtitle = "Compatibilidad nativa 32 y 64 bits verificada",
                            icon = Icons.Rounded.Memory,
                            accent = SignalOrange
                        )
                        HorizontalDivider(color = SlateBorder, modifier = Modifier.padding(vertical = 4.dp))
                        InfoKeyValueRow("Fabricante / Modelo", "${device.manufacturer} ${device.model}")
                        InfoKeyValueRow("Código interno", device.deviceCode)
                        InfoKeyValueRow("Android", "${device.androidVersion} (API ${device.sdkInt})")
                        InfoKeyValueRow("ABI principal", device.architectureLabel, SignalCyan)
                        InfoKeyValueRow("ABIs soportadas", device.supportedAbis.joinToString(", "))
                        InfoKeyValueRow("Memoria RAM total", String.format(Locale.US, "%.2f GB", device.totalRamGb))
                        InfoKeyValueRow(
                            "Perfil RAM baja",
                            if (device.isLowRamDevice) "Sí (compensación activa)" else "No"
                        )
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onRefreshHardware,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Volver a leer hardware")
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showCalibrationDialog && device != null) {
        TouchCalibrationDialog(
            device = device,
            onSaveCalibration = onSaveCalibration,
            onDismiss = { showCalibrationDialog = false }
        )
    }
}
