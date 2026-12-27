package com.pulsosensi.app.ui.screens

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.domain.model.DpiMode
import com.pulsosensi.app.domain.model.GripStyle
import com.pulsosensi.app.domain.model.SensitivityPreference
import com.pulsosensi.app.domain.model.SensitivityScale
import com.pulsosensi.app.domain.model.WeaponClass
import com.pulsosensi.app.ui.components.SectionCard
import com.pulsosensi.app.ui.components.SectionHeader
import com.pulsosensi.app.ui.components.SelectableOptionCard
import com.pulsosensi.app.ui.state.PulsoSensiUiState
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalEmerald
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateSurfaceElevated
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Asistente multipaso que recopila las preferencias reales del jugador:
 * 1. Velocidad preferida (Baja / Media / Alta) + ajuste fino.
 * 2. Modo DPI (Con DPI / Sin DPI) mostrando el ancho más pequeño actual.
 * 3. Armas objetivo (Escopetas, Subfusiles, AR, DMR, Francotiradores, Pistolas).
 * 4. Agarre (2/3/4+ dedos), escala (0-200 / 0-100), giroscopio y nombre opcional.
 */
@Composable
fun QuestionnaireScreen(
    uiState: PulsoSensiUiState,
    onStepChange: (Int) -> Unit,
    onPreferenceSelected: (SensitivityPreference) -> Unit,
    onFineTuneChange: (Int) -> Unit,
    onDpiModeSelected: (DpiMode) -> Unit,
    onToggleWeapon: (WeaponClass) -> Unit,
    onGripSelected: (GripStyle) -> Unit,
    onScaleSelected: (SensitivityScale) -> Unit,
    onGyroToggle: (Boolean) -> Unit,
    onProfileNameChange: (String) -> Unit,
    onGenerateClick: () -> Unit
) {
    val step = uiState.wizardStep
    val request = uiState.draftRequest
    val device = uiState.deviceProfile
    val totalSteps = 4

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Barra superior de progreso del asistente
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Paso ${step + 1} de $totalSteps",
                    style = MaterialTheme.typography.labelLarge,
                    color = SignalOrange
                )
                Text(
                    text = when (step) {
                        0 -> "Sensibilidad base"
                        1 -> "Configuración DPI"
                        2 -> "Armas objetivo"
                        else -> "Agarre y escala"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / totalSteps },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = SignalOrange,
                trackColor = SlateSurfaceElevated,
                strokeCap = StrokeCap.Round
            )
        }

        AnimatedContent(
            targetState = step,
            label = "wizardStep",
            modifier = Modifier.weight(1f)
        ) { activeStep ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeStep) {
                    0 -> {
                        item {
                            SectionHeader(
                                title = "¿Qué sensibilidad prefieres?",
                                subtitle = "Tu elección define la velocidad base que luego se calibra con tu pantalla real.",
                                icon = Icons.Rounded.Speed,
                                accent = SignalOrange
                            )
                        }
                        SensitivityPreference.entries.forEach { pref ->
                            item {
                                SelectableOptionCard(
                                    title = pref.displayName,
                                    subtitle = pref.description,
                                    selected = request.preference == pref,
                                    onClick = { onPreferenceSelected(pref) },
                                    icon = Icons.Rounded.Tune,
                                    badgeText = when (pref) {
                                        SensitivityPreference.LOW -> "Precisión"
                                        SensitivityPreference.MEDIUM -> "Recomendada"
                                        SensitivityPreference.HIGH -> "Velocidad"
                                    },
                                    accent = SignalOrange
                                )
                            }
                        }
                        item {
                            SectionCard {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Ajuste fino adicional",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = if (request.fineTunePercent > 0) "+${request.fineTunePercent}%"
                                            else "${request.fineTunePercent}%",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = SignalCyan
                                        )
                                    }
                                    Text(
                                        text = "Úsalo solo si ya sabes que prefieres tu mira ligeramente más lenta o más rápida.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                    Slider(
                                        value = request.fineTunePercent.toFloat(),
                                        onValueChange = { onFineTuneChange(it.roundToInt()) },
                                        valueRange = -10f..10f,
                                        steps = 19,
                                        colors = SliderDefaults.colors(
                                            thumbColor = SignalCyan,
                                            activeTrackColor = SignalCyan
                                        )
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        item {
                            SectionHeader(
                                title = "¿La quieres con DPI o sin DPI?",
                                subtitle = device?.let {
                                    "Tu teléfono reporta un ancho más pequeño actual de ${it.smallestWidthDp} dp."
                                } ?: "Usamos tu ancho más pequeño real leído de Android.",
                                icon = Icons.Rounded.ZoomOutMap,
                                accent = SignalCyan
                            )
                        }
                        item {
                            SelectableOptionCard(
                                title = DpiMode.WITHOUT_DPI.displayName,
                                subtitle = DpiMode.WITHOUT_DPI.description,
                                selected = request.dpiMode == DpiMode.WITHOUT_DPI,
                                onClick = { onDpiModeSelected(DpiMode.WITHOUT_DPI) },
                                icon = Icons.Rounded.CloseFullscreen,
                                badgeText = "Más seguro",
                                accent = SignalEmerald
                            )
                        }
                        item {
                            SelectableOptionCard(
                                title = DpiMode.WITH_DPI.displayName,
                                subtitle = DpiMode.WITH_DPI.description,
                                selected = request.dpiMode == DpiMode.WITH_DPI,
                                onClick = { onDpiModeSelected(DpiMode.WITH_DPI) },
                                icon = Icons.Rounded.ZoomOutMap,
                                badgeText = "Avanzado",
                                accent = SignalCyan
                            )
                        }
                        item {
                            SectionCard {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "¿Por qué importa el DPI?",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "El valor «Ancho más pequeño» (smallestWidthDp) cambia cuántos dp caben en tu pantalla. Si eliges Con DPI, PulsoSensi calcula un valor dentro del rango seguro para tu panel y compensa las miras para que no tengas sobre-giro.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        item {
                            SectionHeader(
                                title = "¿Para cuáles armas la necesitas?",
                                subtitle = "Puedes elegir una o varias. Generaremos un perfil general y uno específico por cada arma.",
                                icon = Icons.Rounded.GpsFixed,
                                accent = SignalOrange
                            )
                        }
                        WeaponClass.entries.forEach { weapon ->
                            val isSelected = request.selectedWeapons.contains(weapon)
                            item {
                                SelectableOptionCard(
                                    title = weapon.displayName,
                                    subtitle = weapon.description,
                                    selected = isSelected,
                                    onClick = { onToggleWeapon(weapon) },
                                    icon = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.GpsFixed,
                                    badgeText = weapon.rangeTag,
                                    accent = SignalOrange
                                )
                            }
                        }
                    }

                    else -> {
                        item {
                            SectionHeader(
                                title = "Agarre, escala y extras",
                                subtitle = "Últimos detalles para ajustar el botón de disparo y el formato exacto de tu juego.",
                                icon = Icons.Rounded.PanTool,
                                accent = SignalCyan
                            )
                        }
                        GripStyle.entries.forEach { grip ->
                            item {
                                SelectableOptionCard(
                                    title = grip.displayName,
                                    subtitle = grip.description,
                                    selected = request.gripStyle == grip,
                                    onClick = { onGripSelected(grip) },
                                    icon = Icons.Rounded.PanTool,
                                    accent = SignalCyan
                                )
                            }
                        }
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Escala del juego",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SensitivityScale.entries.forEach { scale ->
                                    SelectableOptionCard(
                                        title = scale.displayName,
                                        subtitle = if (scale == SensitivityScale.SCALE_200) "Moderna" else "Clásica",
                                        selected = request.scale == scale,
                                        onClick = { onScaleSelected(scale) },
                                        accent = SignalOrange,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        item {
                            val hasGyro = device?.hasGyroscope == true
                            SectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ScreenRotation,
                                        contentDescription = null,
                                        tint = if (hasGyro) SignalEmerald else TextSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Incluir bloque de giroscopio",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = if (hasGyro) {
                                                "Giroscopio físico detectado en tu equipo."
                                            } else {
                                                "Tu equipo no reporta giroscopio físico."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary
                                        )
                                    }
                                    Switch(
                                        checked = request.useGyroscope && hasGyro,
                                        onCheckedChange = onGyroToggle,
                                        enabled = hasGyro
                                    )
                                }
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = request.profileName,
                                onValueChange = onProfileNameChange,
                                label = { Text("Nombre del perfil (opcional)") },
                                placeholder = { Text("Ej: Escopeta Rush 120Hz") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(10.dp)) }
            }
        }

        // Barra inferior fija con botones Atrás / Siguiente o Calcular
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianBg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onStepChange(step - 1) },
                enabled = step > 0 && !uiState.isGenerating,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Anterior")
            }

            if (step < totalSteps - 1) {
                Button(
                    onClick = { onStepChange(step + 1) },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                ) {
                    Text("Siguiente")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Button(
                    onClick = onGenerateClick,
                    enabled = !uiState.isGenerating && uiState.deviceProfile != null,
                    colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                ) {
                    if (uiState.isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianBg
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Calcular sensi")
                    }
                }
            }
        }
    }
}
