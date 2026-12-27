package com.pulsosensi.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.domain.model.DeviceProfile
import com.pulsosensi.app.domain.model.TouchCalibrationSample
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalEmerald
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateBorder
import com.pulsosensi.app.ui.theme.SlateSurfaceElevated
import com.pulsosensi.app.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.hypot

/**
 * Panel interactivo real de calibración táctil.
 * Registra 3 deslizamientos naturales del pulgar del jugador, convierte la distancia
 * recorrida en píxeles a centímetros físicos reales usando device.effectivePpi y calcula
 * su velocidad real en cm/s para alimentar SensitivityEngine.
 */
@Composable
fun SwipeCalibrationPad(
    device: DeviceProfile,
    onCalibrationReady: (TouchCalibrationSample) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trailPoints = remember { mutableStateListOf<Offset>() }
    val speedSamples = remember { mutableStateListOf<Float>() }
    val distanceSamples = remember { mutableStateListOf<Float>() }

    var startTimeMs by remember { mutableStateOf(0L) }
    var lastDistancePx by remember { mutableStateOf(0f) }
    var lastSpeedCmPerSec by remember { mutableStateOf<Float?>(null) }

    val requiredSamples = 3
    val progressCount = speedSamples.size

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Desliza tu pulgar horizontalmente como cuando levantas mira o giras en partida ($progressCount/$requiredSamples muestras).",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianBg)
                .border(1.5.dp, if (progressCount >= requiredSamples) SignalEmerald else SlateBorder, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            trailPoints.clear()
                            trailPoints.add(offset)
                            startTimeMs = System.currentTimeMillis()
                            lastDistancePx = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val last = trailPoints.lastOrNull() ?: change.position
                            val delta = hypot(dragAmount.x, dragAmount.y)
                            lastDistancePx += delta
                            if (hypot(change.position.x - last.x, change.position.y - last.y) > 4f) {
                                trailPoints.add(change.position)
                            }
                        },
                        onDragEnd = {
                            val elapsedSec = ((System.currentTimeMillis() - startTimeMs).coerceAtLeast(35L)) / 1000f
                            val distanceInches = lastDistancePx / device.effectivePpi
                            val distanceCm = distanceInches * 2.54f
                            if (distanceCm >= 0.8f && elapsedSec > 0f && speedSamples.size < requiredSamples) {
                                val speed = (distanceCm / elapsedSec).coerceIn(4f, 60f)
                                speedSamples.add(speed)
                                distanceSamples.add(distanceCm)
                                lastSpeedCmPerSec = speed
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Guía central de referencia visual
                drawLine(
                    color = SlateBorder.copy(alpha = 0.6f),
                    start = Offset(24f, size.height / 2f),
                    end = Offset(size.width - 24f, size.height / 2f),
                    strokeWidth = 2f
                )

                if (trailPoints.size > 1) {
                    val path = Path().apply {
                        moveTo(trailPoints.first().x, trailPoints.first().y)
                        for (i in 1 until trailPoints.size) {
                            lineTo(trailPoints[i].x, trailPoints[i].y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = SignalCyan,
                        style = Stroke(width = 7f, cap = StrokeCap.Round)
                    )
                }
            }

            if (trailPoints.isEmpty()) {
                Text(
                    text = "Zona táctil de calibración\nArrastra aquí →",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SlateSurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Último barrido:",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Text(
                text = lastSpeedCmPerSec?.let { String.format(Locale.US, "%.1f cm/s", it) } ?: "Esperando trazo",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = SignalCyan
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    if (progressCount == 0) {
                        onClose()
                    } else {
                        speedSamples.clear()
                        distanceSamples.clear()
                        trailPoints.clear()
                        lastSpeedCmPerSec = null
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (progressCount == 0) "Cerrar" else "Reintentar")
            }

            Button(
                onClick = {
                    val avgSpeed = speedSamples.average().toFloat()
                    val avgDist = distanceSamples.average().toFloat()
                    onCalibrationReady(
                        TouchCalibrationSample(
                            averageSpeedCmPerSec = avgSpeed,
                            averageDistanceCm = avgDist,
                            sampleCount = speedSamples.size,
                            measuredAtMillis = System.currentTimeMillis()
                        )
                    )
                    onClose()
                },
                enabled = progressCount >= requiredSamples,
                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                modifier = Modifier.weight(1f)
            ) {
                Text("Aplicar")
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}
