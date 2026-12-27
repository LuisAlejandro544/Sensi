package com.pulsosensi.app.domain

import com.pulsosensi.app.domain.model.ErrorReportBuilder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias JVM para verificar el formateo de reportes copiables de error.
 */
class ErrorReportBuilderTest {

    @Test
    fun buildsStructuredReportWithDiagnosticsAndStackTrace() {
        val report = ErrorReportBuilder.buildText(
            title = "Error al iniciar Shizuku UserService",
            source = "BoosterScriptManager",
            summary = "Timeout esperando conexión.",
            timestamp = "2026-12-27 16:55:58",
            deviceInfo = "TECNO KL5 | Android 14 (SDK 34)",
            appInfo = "com.pulsosensi.app.debug v1.0.0",
            extraDiagnostics = mapOf("Shizuku API version" to "13", "Shizuku UID" to "2000"),
            errorClass = "java.lang.IllegalStateException",
            errorMessage = "UserService timeout",
            stackTrace = "java.lang.IllegalStateException: UserService timeout\n  at Test.kt:10"
        )

        assertTrue(report.contains("PulsoSensi · Reporte de error"))
        assertTrue(report.contains("Shizuku API version: 13"))
        assertTrue(report.contains("Shizuku UID: 2000"))
        assertTrue(report.contains("Tipo: java.lang.IllegalStateException"))
        assertTrue(report.contains("Stack trace"))
    }

    @Test
    fun truncatesVeryLongStackTracesSafely() {
        val hugeTrace = "A".repeat(ErrorReportBuilder.MAX_STACK_TRACE_CHARS + 500)
        val report = ErrorReportBuilder.buildText(
            title = "Crash",
            source = "App",
            summary = "Fallo",
            timestamp = "2026-12-27 17:00:00",
            deviceInfo = "Device",
            appInfo = "App",
            stackTrace = hugeTrace
        )

        assertFalse(report.contains("A".repeat(ErrorReportBuilder.MAX_STACK_TRACE_CHARS + 100)))
    }
}
