package com.pulsosensi.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.domain.model.DeviceProfile
import com.pulsosensi.app.domain.model.ErrorReport
import com.pulsosensi.app.domain.model.SensitivityProfile
import com.pulsosensi.app.domain.model.TouchCalibrationSample
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalEmerald
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateBorder
import com.pulsosensi.app.ui.theme.SlateSurface
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary
import java.util.Locale

/**
 * Popup que explica con transparencia matemática cada factor real leído del teléfono
 * que produjo los números finales de sensibilidad.
 */
@Composable
fun MathBreakdownDialog(
    profile: SensitivityProfile,
    onDismiss: () -> Unit
) {
    val b = profile.breakdown
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = {
            Text("Desglose técnico real", color = TextPrimary)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Ningún valor es aleatorio. Estos son los factores exactos calculados a partir de tu dispositivo:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                InfoKeyValueRow("Densidad física efectiva", "${String.format(Locale.US, "%.1f", b.effectivePpi)} ppi")
                InfoKeyValueRow("Diagonal real calculada", "${String.format(Locale.US, "%.2f", b.diagonalInches)} in")
                InfoKeyValueRow("Relación de aspecto", String.format(Locale.US, "%.2f : 1", b.aspectRatio))
                InfoKeyValueRow("Ancho más pequeño (DPI)", "${b.currentSmallestWidthDp} → ${b.targetSmallestWidthDp} dp", SignalCyan)
                HorizontalDivider(color = SlateBorder, modifier = Modifier.padding(vertical = 4.dp))
                InfoKeyValueRow("Base por preferencia", String.format(Locale.US, "%.2f", b.baseRatio))
                InfoKeyValueRow("Factor tamaño de pantalla", "×${String.format(Locale.US, "%.3f", b.displaySizeFactor)}")
                InfoKeyValueRow("Factor refresco (Hz)", "×${String.format(Locale.US, "%.3f", b.refreshRateFactor)}")
                InfoKeyValueRow("Compensación DPI", "×${String.format(Locale.US, "%.3f", b.dpiTransitionFactor)}")
                InfoKeyValueRow("Factor umbral táctil", "×${String.format(Locale.US, "%.3f", b.touchSlopFactor)}")
                InfoKeyValueRow("Factor aspecto", "×${String.format(Locale.US, "%.3f", b.aspectRatioFactor)}")
                InfoKeyValueRow("Estabilidad RAM", "×${String.format(Locale.US, "%.3f", b.ramStabilityFactor)}")
                InfoKeyValueRow("Estilo de agarre", "×${String.format(Locale.US, "%.3f", b.gripFactor)}")
                InfoKeyValueRow("Calibración táctil real", "×${String.format(Locale.US, "%.3f", b.calibrationFactor)}")
                InfoKeyValueRow("Ajuste fino manual", "×${String.format(Locale.US, "%.3f", b.fineTuneFactor)}")
                HorizontalDivider(color = SlateBorder, modifier = Modifier.padding(vertical = 4.dp))
                InfoKeyValueRow("Multiplicador final", "×${String.format(Locale.US, "%.3f", b.finalFactor)}", SignalOrange)

                if (b.notes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Notas del diagnóstico:",
                        style = MaterialTheme.typography.labelLarge,
                        color = SignalEmerald
                    )
                    b.notes.forEach { note ->
                        Text(
                            text = "• $note",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Entendido", color = SignalOrange)
            }
        }
    )
}

/**
 * Popup con instrucciones seguras para aplicar "Ancho más pequeño" (DPI) manualmente
 * en Opciones de desarrollador y cómo revertirlo al valor original.
 */
@Composable
fun DpiGuideDialog(
    currentDpi: Int,
    recommendedDpi: Int,
    minSafeDpi: Int,
    maxSafeDpi: Int,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = { Text("Cómo aplicar DPI seguro", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InfoKeyValueRow("Tu DPI original (anótalo)", "$currentDpi dp", SignalCyan)
                InfoKeyValueRow("DPI sugerido", "$recommendedDpi dp", SignalOrange)
                InfoKeyValueRow("Rango seguro del panel", "$minSafeDpi – $maxSafeDpi dp", SignalEmerald)
                HorizontalDivider(color = SlateBorder)
                Text("1. Abre Ajustes → Acerca del teléfono.", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text("2. Toca 7 veces en «Número de compilación» para activar Opciones de desarrollador.", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text("3. Entra en Sistema → Opciones de desarrollador y busca «Ancho más pequeño».", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text("4. Introduce $recommendedDpi y prueba una partida de entrenamiento.", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text(
                    "Si en algún momento quieres volver a como estaba antes, solo regresa el valor a $currentDpi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = SignalOrange)
            }
        }
    )
}

/**
 * Popup para guardar el perfil actual con un nombre personalizado.
 */
@Composable
fun SaveProfileDialog(
    defaultName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(defaultName) { mutableStateOf(defaultName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = { Text("Guardar perfil", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Así podrás volver a abrirlo, copiarlo o compararlo con otras configuraciones.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Nombre del perfil") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.ifBlank { defaultName }) },
                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange)
            ) {
                Text("Guardar")
            }
        }
    )
}

/**
 * Popup que envuelve el panel táctil real SwipeCalibrationPad.
 */
@Composable
fun TouchCalibrationDialog(
    device: DeviceProfile,
    onSaveCalibration: (TouchCalibrationSample) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = { Text("Calibración táctil real", color = TextPrimary) },
        text = {
            SwipeCalibrationPad(
                device = device,
                onCalibrationReady = onSaveCalibration,
                onClose = onDismiss
            )
        },
        confirmButton = {}
    )
}

/**
 * Popup comparativo lado a lado entre dos perfiles guardados.
 */
@Composable
fun CompareProfilesDialog(
    first: SensitivityProfile,
    second: SensitivityProfile,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = { Text("Comparar perfiles", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = first.name.take(16),
                        style = MaterialTheme.typography.labelLarge,
                        color = SignalOrange
                    )
                    Text(
                        text = "vs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = second.name.take(16),
                        style = MaterialTheme.typography.labelLarge,
                        color = SignalCyan
                    )
                }
                HorizontalDivider(color = SlateBorder)
                CompareRow("DPI", "${first.recommendedDpi}", "${second.recommendedDpi}")
                CompareRow("General", "${first.unifiedValues.general}", "${second.unifiedValues.general}")
                CompareRow("Punto Rojo", "${first.unifiedValues.redDot}", "${second.unifiedValues.redDot}")
                CompareRow("Mira x2", "${first.unifiedValues.scope2x}", "${second.unifiedValues.scope2x}")
                CompareRow("Mira x4", "${first.unifiedValues.scope4x}", "${second.unifiedValues.scope4x}")
                CompareRow("Francotirador", "${first.unifiedValues.sniperScope}", "${second.unifiedValues.sniperScope}")
                CompareRow("Cámara libre", "${first.unifiedValues.freeLook}", "${second.unifiedValues.freeLook}")
                CompareRow("Botón disparo", "${first.fireButtonPercent}%", "${second.fireButtonPercent}%")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = SignalOrange)
            }
        }
    )
}

@Composable
private fun CompareRow(label: String, left: String, right: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = left,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = SignalOrange
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Text(
            text = right,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = SignalCyan
        )
    }
}

/**
 * Popup global para mostrar cualquier error de Shizuku, scripts `.sh` o de la app
 * con todo el detalle técnico seleccionable y un botón para copiarlo al portapapeles.
 */
@Composable
fun ErrorDetailDialog(
    report: ErrorReport,
    onCopied: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = {
            Text(report.title, color = SignalOrange)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Origen: ${report.source}",
                    style = MaterialTheme.typography.labelLarge,
                    color = SignalCyan
                )
                if (report.summary.isNotBlank()) {
                    Text(
                        text = report.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 280.dp)
                        .background(ObsidianBg, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    SelectionContainer {
                        Text(
                            text = report.detailText,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = TextSecondary
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("PulsoSensi Error", report.detailText))
                    onCopied()
                },
                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange)
            ) {
                Text("Copiar error")
            }
        }
    )
}
