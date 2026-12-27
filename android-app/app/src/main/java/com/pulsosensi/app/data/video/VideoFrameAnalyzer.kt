package com.pulsosensi.app.data.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.pulsosensi.app.domain.model.DeviceProfile
import com.pulsosensi.app.domain.model.GameFpsMode
import com.pulsosensi.app.domain.model.VideoAnalysisResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer

/**
 * Extrae fotogramas reales de un video grabado en el teléfono mediante
 * `MediaMetadataRetriever` y los envía incrementalmente al motor nativo en Rust
 * (`RustVideoBridge`) en segundo plano para no bloquear la interfaz ni agotar RAM.
 */
class VideoFrameAnalyzer(
    private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    /**
     * Obtiene un fotograma representativo para que el usuario toque dónde aparece
     * su botón de disparo en el video grabado.
     */
    suspend fun loadPreviewFrame(videoUri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val targetUs = ((durationMs * 0.25).toLong().coerceAtLeast(300L)) * 1000L
            extractScaledFrame(retriever, targetUs, maxWidthPx = 640)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Analiza un tramo de hasta 25 segundos del video enviando fotogramas RGBA8888
     * a Rust respetando la tasa FPS elegida por el jugador (Normal / Alto 60 / 90 / 120).
     */
    suspend fun analyzeVideo(
        videoUri: Uri,
        device: DeviceProfile,
        fpsMode: GameFpsMode,
        roiCenterXNorm: Float,
        roiCenterYNorm: Float,
        roiRadiusNorm: Float,
        onProgress: (Float) -> Unit
    ): VideoAnalysisResult = withContext(Dispatchers.Default) {
        val retriever = MediaMetadataRetriever()
        var nativeHandle = 0L
        var lastWidthPx = 360f

        try {
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(500L) ?: 0L

            if (durationMs <= 0L) {
                return@withContext VideoAnalysisResult(
                    status_message = "No se pudo leer la duración del video seleccionado."
                )
            }

            // Limita el análisis a 25 s para mantener fluidez en equipos de gama baja.
            val maxDurationMs = durationMs.coerceAtMost(25_000L)
            val stepMs = fpsMode.sampleIntervalMs.coerceAtLeast(14L)
            val totalSteps = ((maxDurationMs / stepMs).toInt()).coerceIn(1, 360)
            val effectiveStepMs = (maxDurationMs / totalSteps).coerceAtLeast(stepMs)

            // Determina orientación inicial usando dimensiones + rotación real de metadatos.
            val metaWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val metaHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val metaRotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val rotatedIsLandscape = if (metaWidth > 0 && metaHeight > 0) {
                val (displayW, displayH) = if (metaRotation == 90 || metaRotation == 270) {
                    metaHeight to metaWidth
                } else {
                    metaWidth to metaHeight
                }
                displayW >= displayH
            } else {
                true
            }

            var reusableBuffer: ByteBuffer? = null
            var reusableArray = ByteArray(0)
            var currentMs = 0L
            var stepIndex = 0

            while (currentMs < maxDurationMs) {
                val frame = extractScaledFrame(retriever, currentMs * 1000L, maxWidthPx = 360)
                if (frame != null) {
                    val argb = if (frame.config == Bitmap.Config.ARGB_8888) {
                        frame
                    } else {
                        frame.copy(Bitmap.Config.ARGB_8888, false).also { frame.recycle() }
                    }

                    // Se crea la sesión Rust al ver el primer fotograma real para asegurar que
                    // el ancho de referencia coincide con la orientación efectiva devuelta por Android.
                    if (nativeHandle == 0L) {
                        val frameIsLandscape = if (argb.width != argb.height) {
                            argb.width > argb.height
                        } else {
                            rotatedIsLandscape
                        }
                        val referenceWidthPx = if (frameIsLandscape) {
                            device.longSidePx.toFloat()
                        } else {
                            device.shortSidePx.toFloat()
                        }
                        nativeHandle = RustVideoBridge.nativeCreateSession(
                            roiCenterXNorm = roiCenterXNorm,
                            roiCenterYNorm = roiCenterYNorm,
                            roiRadiusNorm = roiRadiusNorm,
                            gameFpsTarget = fpsMode.targetFps,
                            effectivePpi = device.effectivePpi,
                            originalScreenWidthPx = referenceWidthPx
                        )
                    }

                    lastWidthPx = argb.width.toFloat()
                    val requiredBytes = argb.byteCount
                    if (reusableBuffer == null || reusableBuffer.capacity() < requiredBytes) {
                        reusableBuffer = ByteBuffer.allocateDirect(requiredBytes)
                        reusableArray = ByteArray(requiredBytes)
                    }

                    reusableBuffer.clear()
                    argb.copyPixelsToBuffer(reusableBuffer)
                    reusableBuffer.rewind()
                    reusableBuffer.get(reusableArray, 0, requiredBytes)

                    RustVideoBridge.nativePushFrame(
                        handle = nativeHandle,
                        width = argb.width,
                        height = argb.height,
                        rgbaBytes = reusableArray,
                        timestampMs = currentMs
                    )
                    argb.recycle()
                }

                stepIndex++
                currentMs += effectiveStepMs
                onProgress((stepIndex.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f))
            }

            if (nativeHandle == 0L) {
                return@withContext VideoAnalysisResult(
                    game_fps_target = fpsMode.targetFps,
                    effective_ppi = device.effectivePpi,
                    status_message = "No se pudieron decodificar fotogramas válidos del video."
                )
            }

            val rawJson = RustVideoBridge.nativeFinalizeSession(nativeHandle, lastWidthPx)
            json.decodeFromString<VideoAnalysisResult>(rawJson)
        } finally {
            if (nativeHandle != 0L) {
                RustVideoBridge.nativeDestroySession(nativeHandle)
            }
            runCatching { retriever.release() }
        }
    }

    private fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        maxWidthPx: Int
    ): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST,
                maxWidthPx,
                maxWidthPx
            )
        } else {
            val full = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: return null
            if (full.width <= maxWidthPx) {
                full
            } else {
                val targetHeight = (full.height.toFloat() * maxWidthPx / full.width.toFloat())
                    .toInt()
                    .coerceAtLeast(1)
                Bitmap.createScaledBitmap(full, maxWidthPx, targetHeight, true).also {
                    if (it !== full) full.recycle()
                }
            }
        }
    }
}
