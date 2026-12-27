package com.pulsosensi.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.data.video.VideoFrameAnalyzer
import com.pulsosensi.app.domain.model.DeviceProfile
import com.pulsosensi.app.domain.model.GameFpsMode
import com.pulsosensi.app.domain.model.TouchCalibrationSample
import com.pulsosensi.app.domain.model.VideoAnalysisResult
import com.pulsosensi.app.ui.components.InfoKeyValueRow
import com.pulsosensi.app.ui.components.SectionCard
import com.pulsosensi.app.ui.components.SectionHeader
import com.pulsosensi.app.ui.components.SelectableOptionCard
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalEmerald
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateBorder
import com.pulsosensi.app.ui.theme.SlateSurfaceElevated
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pantalla dedicada de análisis de video real (con "Mostrar toques" de Android activo).
 *
 * Flujo:
 * 1. El usuario selecciona a cuántos FPS jugaba (Normal ~30, Alto ~60, Alto ~90, Alto ~120).
 * 2. Elige el video grabado con el selector seguro de Android (sin permisos invasivos).
 * 3. Toca sobre un fotograma real para marcar la zona (ROI) del botón de disparo.
 * 4. El motor nativo en Rust rastrea el indicador táctil y entrega métricas reales.
 */
@Composable
fun VideoAnalysisScreen(
    device: DeviceProfile?,
    onApplyCalibration: (TouchCalibrationSample) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val analyzer = remember(context) { VideoFrameAnalyzer(context) }

    var selectedFps by remember { mutableStateOf(GameFpsMode.HIGH_60) }
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var roiX by remember { mutableFloatStateOf(0.80f) }
    var roiY by remember { mutableFloatStateOf(0.72f) }
    var roiRadius by remember { mutableFloatStateOf(0.24f) }

    var isAnalyzing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var analysisResult by remember { mutableStateOf<VideoAnalysisResult?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            videoUri = uri
            analysisResult = null
            progress = 0f
            scope.launch {
                val frame = analyzer.loadPreviewFrame(uri)
                previewBitmap = frame
                if (frame == null) {
                    onNotify("No se pudo obtener la vista previa de este video.")
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Análisis de video (Rust)",
                subtitle = "Analiza un clip grabado con «Mostrar toques» activo para medir tu levantamiento real sin riesgo de baneo.",
                icon = Icons.Rounded.Videocam,
                accent = SignalOrange
            )
        }

        // Paso 1: Selección obligatoria de FPS antes de analizar
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "1. ¿A cuántos FPS estabas jugando?",
                        subtitle = "Ajusta la cadencia exacta antes de procesar el video con el motor Rust.",
                        icon = Icons.Rounded.Speed,
                        accent = SignalCyan
                    )
                    GameFpsMode.entries.forEach { mode ->
                        SelectableOptionCard(
                            title = mode.displayName,
                            subtitle = mode.description,
                            selected = selectedFps == mode,
                            onClick = { if (!isAnalyzing) selectedFps = mode },
                            badgeText = mode.badgeText,
                            accent = SignalCyan
                        )
                    }
                }
            }
        }

        // Paso 2: Selección de video
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "2. Selecciona tu grabación",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Graba 15–25 segundos en Entrenamiento con «Mostrar toques» encendido y elige el archivo aquí.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        enabled = !isAnalyzing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (videoUri == null) "Elegir video grabado" else "Cambiar video")
                    }
                }
            }
        }

        // Paso 3: Vista previa interactiva para fijar la zona del botón de disparo
        previewBitmap?.let { bitmap ->
            item {
                val ratio = (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.45f, 2.4f)
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "3. Toca dónde está tu botón de disparo",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.5.dp, SlateBorder, RoundedCornerShape(14.dp))
                                .pointerInput(Unit) {
                                    detectTapGestures { offset ->
                                        if (!isAnalyzing) {
                                            roiX = (offset.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                                            roiY = (offset.y / size.height.toFloat()).coerceIn(0.05f, 0.95f)
                                        }
                                    }
                                }
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Vista previa del video",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val minDim = min(size.width, size.height)
                                val center = Offset(roiX * size.width, roiY * size.height)
                                val radiusPx = roiRadius * minDim
                                drawCircle(
                                    color = SignalOrange.copy(alpha = 0.22f),
                                    radius = radiusPx,
                                    center = center
                                )
                                drawCircle(
                                    color = SignalOrange,
                                    radius = radiusPx,
                                    center = center,
                                    style = Stroke(width = 4f)
                                )
                                drawCircle(
                                    color = SignalCyan,
                                    radius = 8f,
                                    center = center
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Radio de búsqueda", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            Text("${(roiRadius * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = SignalOrange)
                        }
                        Slider(
                            value = roiRadius,
                            onValueChange = { if (!isAnalyzing) roiRadius = it },
                            valueRange = 0.10f..0.42f,
                            colors = SliderDefaults.colors(
                                thumbColor = SignalOrange,
                                activeTrackColor = SignalOrange
                            )
                        )
                    }
                }
            }
        }

        // Paso 4: Botón para ejecutar el análisis nativo en Rust
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val currentUri = videoUri ?: return@Button
                        val currentDevice = device ?: return@Button
                        isAnalyzing = true
                        progress = 0f
                        analysisResult = null
                        scope.launch {
                            runCatching {
                                analyzer.analyzeVideo(
                                    videoUri = currentUri,
                                    device = currentDevice,
                                    fpsMode = selectedFps,
                                    roiCenterXNorm = roiX,
                                    roiCenterYNorm = roiY,
                                    roiRadiusNorm = roiRadius,
                                    onProgress = { progress = it }
                                )
                            }.onSuccess { result ->
                                analysisResult = result
                            }.onFailure { error ->
                                onNotify("Error en el motor nativo Rust: ${error.localizedMessage ?: "desconocido"}")
                            }
                            isAnalyzing = false
                        }
                    },
                    enabled = videoUri != null && device != null && !isAnalyzing,
                    colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (isAnalyzing) "Analizando con Rust (${(progress * 100).roundToInt()}%)..."
                        else "Analizar video (${selectedFps.badgeText})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                if (isAnalyzing) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        color = SignalCyan,
                        trackColor = SlateSurfaceElevated,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        // Resultados entregados por el motor Rust
        analysisResult?.let { res ->
            item {
                SectionCard(
                    borderColor = if (res.flick_count > 0) SignalEmerald.copy(alpha = 0.6f) else SlateBorder
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = if (res.flick_count > 0) "Levantamientos detectados" else "Sin tirones claros",
                            subtitle = res.status_message,
                            icon = Icons.Rounded.CheckCircle,
                            accent = if (res.flick_count > 0) SignalEmerald else SignalOrange
                        )
                        InfoKeyValueRow("Fotogramas analizados", "${res.processed_frames}")
                        InfoKeyValueRow("Detecciones de punto", "${res.dot_detections}")
                        InfoKeyValueRow("Levantamientos válidos", "${res.flick_count}", SignalCyan)
                        InfoKeyValueRow("FPS seleccionados", "${res.game_fps_target} FPS")

                        if (res.flick_count > 0) {
                            InfoKeyValueRow(
                                "Velocidad mediana",
                                String.format(Locale.US, "%.1f cm/s", res.median_speed_cm_per_sec),
                                SignalOrange
                            )
                            InfoKeyValueRow(
                                "Distancia mediana",
                                String.format(Locale.US, "%.2f cm", res.median_distance_cm)
                            )
                            InfoKeyValueRow(
                                "Duración mediana",
                                String.format(Locale.US, "%.0f ms", res.median_duration_ms)
                            )
                            InfoKeyValueRow(
                                "Ángulo de subida",
                                String.format(Locale.US, "%.0f°", res.median_lift_angle_deg)
                            )
                            InfoKeyValueRow("Estilo detectado", res.flick_style, SignalEmerald)
                            InfoKeyValueRow("Confianza", res.confidence)

                            Button(
                                onClick = {
                                    onApplyCalibration(
                                        TouchCalibrationSample(
                                            averageSpeedCmPerSec = res.median_speed_cm_per_sec,
                                            averageDistanceCm = res.median_distance_cm,
                                            sampleCount = res.flick_count,
                                            measuredAtMillis = System.currentTimeMillis(),
                                            averageLiftAngleDeg = res.median_lift_angle_deg,
                                            averageCurvatureRatio = res.median_curvature_ratio
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Aplicar esta calibración real", color = ObsidianBg, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}
