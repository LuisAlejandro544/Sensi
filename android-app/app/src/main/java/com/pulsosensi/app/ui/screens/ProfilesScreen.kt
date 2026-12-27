package com.pulsosensi.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.domain.model.SensitivityProfile
import com.pulsosensi.app.ui.components.CompareProfilesDialog
import com.pulsosensi.app.ui.components.SectionCard
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SignalRose
import com.pulsosensi.app.ui.theme.SlateSurface
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary

/**
 * Pantalla de perfiles guardados en DataStore local.
 * Permite buscar por nombre/arma, abrir resultados completos, copiar al portapapeles,
 * eliminar con confirmación y comparar dos configuraciones lado a lado mediante popup.
 */
@Composable
fun ProfilesScreen(
    profiles: List<SensitivityProfile>,
    formatProfileText: (SensitivityProfile) -> String,
    onOpenProfile: (SensitivityProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onStartNewWizard: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var profileToDelete by remember { mutableStateOf<SensitivityProfile?>(null) }
    val selectedForCompare = remember { mutableStateListOf<SensitivityProfile>() }
    var showCompareDialog by remember { mutableStateOf(false) }

    val filteredProfiles = remember(profiles, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) profiles
        else profiles.filter { profile ->
            profile.name.lowercase().contains(q) ||
                profile.deviceSummary.lowercase().contains(q) ||
                profile.request.selectedWeapons.any { it.displayName.lowercase().contains(q) }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Perfiles guardados",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                if (profiles.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = { Text("Buscar por nombre, equipo o arma") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (selectedForCompare.size == 2) {
            item {
                Button(
                    onClick = { showCompareDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalCyan),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Comparar ${selectedForCompare[0].name.take(12)} vs ${selectedForCompare[1].name.take(12)}")
                }
            }
        }

        if (filteredProfiles.isEmpty()) {
            item {
                SectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmark,
                            contentDescription = null,
                            tint = SignalOrange,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = if (profiles.isEmpty()) "No tienes perfiles guardados" else "Sin coincidencias",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (profiles.isEmpty()) {
                                "Genera una sensibilidad y pulsa Guardar para tenerla siempre lista."
                            } else {
                                "Prueba con otro término de búsqueda."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        if (profiles.isEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = onStartNewWizard,
                                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange)
                            ) {
                                Text("Crear sensibilidad")
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredProfiles, key = { it.id }) { profile ->
                val isMarkedForCompare = selectedForCompare.any { it.id == profile.id }
                SectionCard(
                    borderColor = if (isMarkedForCompare) SignalCyan else com.pulsosensi.app.ui.theme.SlateBorder
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(profile) },
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${profile.request.dpiMode.displayName} · DPI ${profile.recommendedDpi} · Escala ${profile.request.scale.maxValue}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText(profile.name, formatProfileText(profile)))
                                    onNotify("Perfil copiado al portapapeles.")
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar perfil", tint = SignalCyan)
                            }
                            IconButton(onClick = { profileToDelete = profile }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar perfil", tint = SignalRose)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Gen: ${profile.unifiedValues.general}", style = MaterialTheme.typography.labelMedium, color = SignalOrange)
                            Text("Rojo: ${profile.unifiedValues.redDot}", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                            Text("x2: ${profile.unifiedValues.scope2x}", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            Text("x4: ${profile.unifiedValues.scope4x}", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            Text("AWM: ${profile.unifiedValues.sniperScope}", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        }

                        if (profiles.size >= 2) {
                            OutlinedButton(
                                onClick = {
                                    if (isMarkedForCompare) {
                                        selectedForCompare.removeAll { it.id == profile.id }
                                    } else {
                                        if (selectedForCompare.size >= 2) selectedForCompare.removeAt(0)
                                        selectedForCompare.add(profile)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isMarkedForCompare) "Quitar de comparación" else "Seleccionar para comparar")
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    profileToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { profileToDelete = null },
            containerColor = SlateSurface,
            title = { Text("Eliminar perfil", color = TextPrimary) },
            text = { Text("¿Seguro que quieres borrar \"${target.name}\"? Esta acción no se puede deshacer.", color = TextSecondary) },
            dismissButton = {
                TextButton(onClick = { profileToDelete = null }) {
                    Text("Cancelar", color = TextSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProfile(target.id)
                        selectedForCompare.removeAll { it.id == target.id }
                        profileToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalRose)
                ) {
                    Text("Eliminar")
                }
            }
        )
    }

    if (showCompareDialog && selectedForCompare.size == 2) {
        CompareProfilesDialog(
            first = selectedForCompare[0],
            second = selectedForCompare[1],
            onDismiss = { showCompareDialog = false }
        )
    }
}
