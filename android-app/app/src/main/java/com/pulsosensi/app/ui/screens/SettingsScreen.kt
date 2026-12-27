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
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.data.storage.AppSettings
import com.pulsosensi.app.domain.model.SensitivityScale
import com.pulsosensi.app.ui.components.SectionCard
import com.pulsosensi.app.ui.components.SectionHeader
import com.pulsosensi.app.ui.components.SelectableOptionCard
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SignalRose
import com.pulsosensi.app.ui.theme.SlateSurface
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary

/**
 * Pantalla dedicada de ajustes de la aplicación.
 * Permite configurar la escala predeterminada, unidades métricas/imperiales,
 * vibración háptica, limpiar el historial local y revisar información de la app.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    savedCount: Int,
    onUpdateSettings: (AppSettings) -> Unit,
    onClearHistory: () -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Ajustes de PulsoSensi",
                subtitle = "Preferencias locales almacenadas con Jetpack DataStore.",
                icon = Icons.Rounded.Settings,
                accent = SignalOrange
            )
        }

        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Escala predeterminada del asistente",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    SensitivityScale.entries.forEach { scale ->
                        SelectableOptionCard(
                            title = scale.displayName,
                            subtitle = scale.subtitle,
                            selected = settings.defaultScale == scale,
                            onClick = { onUpdateSettings(settings.copy(defaultScale = scale)) },
                            accent = SignalOrange
                        )
                    }
                }
            }
        }

        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Vibration, contentDescription = null, tint = SignalCyan)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Respuesta háptica", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Vibración suave al interactuar con controles clave.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Switch(
                            checked = settings.hapticFeedbackEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(hapticFeedbackEnabled = it)) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Straighten, contentDescription = null, tint = SignalOrange)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Unidades métricas (cm)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Desactívalo para mostrar el tamaño físico en pulgadas.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Switch(
                            checked = settings.useMetricUnits,
                            onCheckedChange = { onUpdateSettings(settings.copy(useMetricUnits = it)) }
                        )
                    }
                }
            }
        }

        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Datos locales", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "Tienes $savedCount perfil(es) guardados en tu teléfono. Ningún dato sale de tu dispositivo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        enabled = savedCount > 0,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = if (savedCount > 0) SignalRose else TextSecondary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Vaciar historial de perfiles")
                    }
                }
            }
        }

        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "Acerca de PulsoSensi",
                        subtitle = "Versión 1.0.0 · Arquitectura modular Kotlin + Compose",
                        icon = Icons.Rounded.Info,
                        accent = SignalCyan
                    )
                    Text(
                        text = "Todas las librerías de tiempo de ejecución usan licencias permisivas (Apache-2.0). Compatible con arquitecturas de 32 y 64 bits (armeabi-v7a, arm64-v8a y x86_64) desde Android 7.0 (API 24) hasta Android 16 (API 36).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = SlateSurface,
            title = { Text("Vaciar historial", color = TextPrimary) },
            text = { Text("¿Deseas eliminar todos los perfiles guardados en este teléfono?", color = TextSecondary) },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearHistory()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalRose)
                ) {
                    Text("Vaciar todo")
                }
            }
        )
    }
}
