package com.pulsosensi.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.domain.model.DpiMode
import com.pulsosensi.app.domain.model.SensitivityProfile
import com.pulsosensi.app.domain.model.WeaponClass
import com.pulsosensi.app.ui.components.DpiGuideDialog
import com.pulsosensi.app.ui.components.InfoKeyValueRow
import com.pulsosensi.app.ui.components.MathBreakdownDialog
import com.pulsosensi.app.ui.components.MetricTile
import com.pulsosensi.app.ui.components.SaveProfileDialog
import com.pulsosensi.app.ui.components.SectionCard
import com.pulsosensi.app.ui.components.SectionHeader
import com.pulsosensi.app.ui.components.SensitivityBarRow
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalAmber
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalEmerald
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateSurfaceElevated
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary

/**
 * Pantalla de resultados que muestra los valores calculados de sensibilidad,
 * selector de vista Unificada o por cada arma elegida, botón de disparo sugerido,
 * giroscopio real opcional, popups explicativos y acciones de guardar/copiar.
 */
@Composable
fun ResultScreen(
    profile: SensitivityProfile?,
    formatProfileText: (SensitivityProfile) -> String,
    onSaveProfile: (String) -> Unit,
    onStartNewWizard: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current

    if (profile == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = SignalOrange,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Aún no generaste una sensibilidad",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Responde el asistente rápido para calcular valores reales con tu pantalla y DPI.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onStartNewWizard,
                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange)
            ) {
                Text("Ir al asistente")
            }
        }
        return
    }

    var selectedWeaponFilter by remember(profile.id) { mutableStateOf<WeaponClass?>(null) }
    var showBreakdownDialog by remember { mutableStateOf(false) }
    var showDpiGuideDialog by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }

    val activeWeaponResult = profile.weaponResults.firstOrNull { it.weapon == selectedWeaponFilter }
    val activeValues = activeWeaponResult?.values ?: profile.unifiedValues
    val activeButtonPercent = activeWeaponResult?.fireButtonPercent ?: profile.fireButtonPercent
    val maxScale = profile.request.scale.maxValue

    fun copyToClipboard(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        onNotify("$label copiado al portapapeles.")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Encabezado resumen del perfil calculado
        item {
            SectionCard(borderColor = SignalOrange.copy(alpha = 0.5f)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = profile.deviceSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = if (profile.request.dpiMode == DpiMode.WITH_DPI) "DPI sugerido" else "DPI actual",
                            value = "${profile.recommendedDpi} dp",
                            accent = SignalOrange,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Botón (juego)",
                            value = "$activeButtonPercent%",
                            accent = SignalCyan,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Puntero",
                            value = "${profile.suggestedPointerSpeed}/7",
                            accent = SignalEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { copyToClipboard("Perfil completo", formatProfileText(profile)) },
                            colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copiar todo")
                        }
                        OutlinedButton(
                            onClick = { showSaveDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Guardar")
                        }
                    }
                }
            }
        }

        // Selector entre ajuste unificado y sub-perfil específico por arma
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Vista por arma",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedWeaponFilter == null,
                            onClick = { selectedWeaponFilter = null },
                            label = { Text("Unificada") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalOrange.copy(alpha = 0.2f),
                                selectedLabelColor = SignalOrange
                            )
                        )
                    }
                    items(profile.weaponResults) { result ->
                        FilterChip(
                            selected = selectedWeaponFilter == result.weapon,
                            onClick = { selectedWeaponFilter = result.weapon },
                            label = { Text(result.weapon.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalCyan.copy(alpha = 0.2f),
                                selectedLabelColor = SignalCyan
                            )
                        )
                    }
                }
            }
        }

        // Tabla principal de valores de sensibilidad con barras animadas
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = selectedWeaponFilter?.displayName ?: "Sensibilidad unificada",
                        subtitle = "Escala 0 - $maxScale · Toca el icono de copia para llevar un valor exacto.",
                        icon = Icons.Rounded.Tune,
                        accent = if (selectedWeaponFilter == null) SignalOrange else SignalCyan
                    )

                    SensitivityBarRow(
                        label = "General",
                        value = activeValues.general,
                        maxScale = maxScale,
                        accent = SignalOrange,
                        onCopy = { copyToClipboard("General", activeValues.general.toString()) }
                    )
                    SensitivityBarRow(
                        label = "Mira de punto rojo",
                        value = activeValues.redDot,
                        maxScale = maxScale,
                        accent = SignalCyan,
                        onCopy = { copyToClipboard("Punto rojo", activeValues.redDot.toString()) }
                    )
                    SensitivityBarRow(
                        label = "Mira x2",
                        value = activeValues.scope2x,
                        maxScale = maxScale,
                        accent = SignalEmerald,
                        onCopy = { copyToClipboard("Mira x2", activeValues.scope2x.toString()) }
                    )
                    SensitivityBarRow(
                        label = "Mira x4",
                        value = activeValues.scope4x,
                        maxScale = maxScale,
                        accent = SignalAmber,
                        onCopy = { copyToClipboard("Mira x4", activeValues.scope4x.toString()) }
                    )
                    SensitivityBarRow(
                        label = "Mira de francotirador",
                        value = activeValues.sniperScope,
                        maxScale = maxScale,
                        accent = SignalCyan,
                        onCopy = { copyToClipboard("Francotirador", activeValues.sniperScope.toString()) }
                    )
                    SensitivityBarRow(
                        label = "Cámara / Vista libre",
                        value = activeValues.freeLook,
                        maxScale = maxScale,
                        accent = SignalOrange,
                        onCopy = { copyToClipboard("Vista libre", activeValues.freeLook.toString()) }
                    )
                }
            }
        }

        // Bloque opcional de giroscopio real si se activó y el hardware lo soporta
        profile.gyroscopeValues?.let { gyro ->
            item {
                SectionCard(containerColor = SlateSurfaceElevated) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = "Valores para giroscopio",
                            subtitle = "Calculados porque tu equipo reporta giroscopio físico real.",
                            icon = Icons.Rounded.ScreenRotation,
                            accent = SignalEmerald
                        )
                        InfoKeyValueRow("General (giro)", "${gyro.general} / $maxScale", SignalEmerald)
                        InfoKeyValueRow("Punto rojo (giro)", "${gyro.redDot} / $maxScale", SignalEmerald)
                        InfoKeyValueRow("Mira x2 (giro)", "${gyro.scope2x} / $maxScale", SignalEmerald)
                        InfoKeyValueRow("Mira x4 (giro)", "${gyro.scope4x} / $maxScale", SignalEmerald)
                        InfoKeyValueRow("Francotirador (giro)", "${gyro.sniperScope} / $maxScale", SignalEmerald)
                    }
                }
            }
        }

        // Botones para popups transparentes (Desglose matemático + Guía DPI seguro)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showBreakdownDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ver cálculo")
                }
                OutlinedButton(
                    onClick = { showDpiGuideDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Guía DPI")
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }

    if (showBreakdownDialog) {
        MathBreakdownDialog(
            profile = profile,
            onDismiss = { showBreakdownDialog = false }
        )
    }
    if (showDpiGuideDialog) {
        DpiGuideDialog(
            currentDpi = profile.currentDpi,
            recommendedDpi = profile.recommendedDpi,
            minSafeDpi = profile.minSafeDpi,
            maxSafeDpi = profile.maxSafeDpi,
            onDismiss = { showDpiGuideDialog = false }
        )
    }
    if (showSaveDialog) {
        SaveProfileDialog(
            defaultName = profile.name,
            onSave = { customName ->
                onSaveProfile(customName)
                showSaveDialog = false
            },
            onDismiss = { showSaveDialog = false }
        )
    }
}
