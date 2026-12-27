package com.pulsosensi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.domain.model.SensitivityProfile
import com.pulsosensi.app.ui.components.MetricTile
import com.pulsosensi.app.ui.components.SectionCard
import com.pulsosensi.app.ui.components.SectionHeader
import com.pulsosensi.app.ui.state.PulsoSensiUiState
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalEmerald
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateBorder
import com.pulsosensi.app.ui.theme.SlateSurface
import com.pulsosensi.app.ui.theme.SlateSurfaceElevated
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pantalla principal (Inicio).
 * Presenta el resumen real del dispositivo detectado, el acceso principal al asistente
 * generador de sensibilidad, accesos rápidos a otras pantallas y el último perfil guardado.
 */
@Composable
fun HomeScreen(
    uiState: PulsoSensiUiState,
    onStartWizard: () -> Unit,
    onOpenDeviceAudit: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenVideoAnalysis: () -> Unit,
    onOpenShizuku: () -> Unit,
    onRefreshHardware: () -> Unit,
    onOpenProfileResult: (SensitivityProfile) -> Unit
) {
    val device = uiState.deviceProfile
    val latestProfile = uiState.savedProfiles.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Tarjeta heroica principal con CTA claro
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF1F2B3A), Color(0xFF121821))
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SignalOrange.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GpsFixed,
                                contentDescription = null,
                                tint = SignalOrange,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Calibración real de precisión",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = "Calculada desde la pantalla, DPI y respuesta táctil de tu teléfono.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    Button(
                        onClick = onStartWizard,
                        colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Crear nueva sensibilidad",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        // Resumen real de hardware detectado
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            title = device?.let { "${it.manufacturer} ${it.model}" } ?: "Leyendo equipo...",
                            subtitle = device?.let {
                                "Android ${it.androidVersion} · ${it.architectureLabel}"
                            } ?: "Consultando APIs reales de pantalla y sensores",
                            icon = Icons.Rounded.Devices,
                            accent = SignalCyan,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onRefreshHardware, enabled = !uiState.isLoadingHardware) {
                            if (uiState.isLoadingHardware) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = SignalCyan
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Actualizar datos del teléfono",
                                    tint = SignalCyan
                                )
                            }
                        }
                    }

                    if (device != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "DPI actual",
                                value = "${device.smallestWidthDp} dp",
                                accent = SignalOrange,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Refresco",
                                value = "${device.refreshRateHz.roundToInt()} Hz",
                                accent = SignalCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "Resolución",
                                value = "${device.shortSidePx}×${device.longSidePx}",
                                accent = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Pantalla / RAM",
                                value = "${String.format(Locale.US, "%.1f\"", device.physicalDiagonalInches)} · ${String.format(Locale.US, "%.0f", device.totalRamGb)} GB",
                                accent = SignalEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Accesos rápidos a pantallas dedicadas y herramientas
        item {
            Text(
                text = "Herramientas y apartados",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    title = "Calibrar dedo",
                    subtitle = uiState.lastCalibration?.let {
                        String.format(Locale.US, "%.1f cm/s", it.averageSpeedCmPerSec)
                    } ?: "Medir arrastre real",
                    icon = Icons.Rounded.TouchApp,
                    accent = SignalEmerald,
                    onClick = onOpenCalibration,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "Auditoría total",
                    subtitle = "Sensores y pantalla",
                    icon = Icons.Rounded.Devices,
                    accent = SignalCyan,
                    onClick = onOpenDeviceAudit,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            QuickActionTile(
                title = "Perfiles guardados (${uiState.savedProfiles.size})",
                subtitle = "Consulta, copia o compara configuraciones que ya guardaste",
                icon = Icons.Rounded.Bookmark,
                accent = SignalOrange,
                onClick = onOpenProfiles,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            QuickActionTile(
                title = "Analizar video (Rust)",
                subtitle = "Mide tu tirón real grabando con «Mostrar toques» y elige tus FPS",
                icon = Icons.Rounded.Videocam,
                accent = SignalCyan,
                onClick = onOpenVideoAnalysis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            QuickActionTile(
                title = "Shizuku / Game Booster",
                subtitle = "Estado: ${uiState.shizukuStatus.connectionState.label} · Base para Free Fire",
                icon = Icons.Rounded.AdminPanelSettings,
                accent = if (uiState.shizukuStatus.isReadyForBooster) SignalEmerald else SignalOrange,
                onClick = onOpenShizuku,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Acceso directo al último perfil guardado si existe
        if (latestProfile != null) {
            item {
                SectionCard(
                    containerColor = SlateSurface,
                    borderColor = SignalOrange.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfileResult(latestProfile) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Último perfil guardado",
                                style = MaterialTheme.typography.labelMedium,
                                color = SignalOrange
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = latestProfile.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "General ${latestProfile.unifiedValues.general} · Punto Rojo ${latestProfile.unifiedValues.redDot} · DPI ${latestProfile.recommendedDpi}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Abrir último perfil",
                            tint = SignalOrange
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = SlateSurfaceElevated,
        border = androidx.compose.foundation.BorderStroke(1.dp, SlateBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
    }
}
