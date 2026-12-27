package com.pulsosensi.app.data.video

/**
 * Puente JNI directo hacia la librería nativa compilada en Rust (`libpulso_video_analyzer.so`).
 *
 * No existe fallback en Kotlin: toda la detección de píxeles, segmentación de gestos
 * y cálculo de estadísticas se ejecuta exclusivamente en Rust.
 */
object RustVideoBridge {
    init {
        System.loadLibrary("pulso_video_analyzer")
    }

    external fun nativeCreateSession(
        roiCenterXNorm: Float,
        roiCenterYNorm: Float,
        roiRadiusNorm: Float,
        gameFpsTarget: Int,
        effectivePpi: Float,
        originalScreenWidthPx: Float
    ): Long

    external fun nativePushFrame(
        handle: Long,
        width: Int,
        height: Int,
        rgbaBytes: ByteArray,
        timestampMs: Long
    ): Int

    external fun nativeFinalizeSession(
        handle: Long,
        lastFrameWidthPx: Float
    ): String

    external fun nativeDestroySession(handle: Long)
}
