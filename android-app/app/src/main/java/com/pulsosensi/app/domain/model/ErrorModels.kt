package com.pulsosensi.app.domain.model

/**
 * Modelo puro de reporte de error copiable para diagnosticar fallos de Shizuku,
 * scripts `.sh` o excepciones inesperadas de la aplicación desde el teléfono.
 */
data class ErrorReport(
    val title: String,
    val summary: String,
    val detailText: String,
    val source: String
)

/**
 * Formateador puro (sin dependencias Android) para generar reportes de error
 * claros y fáciles de copiar y compartir desde la app.
 */
object ErrorReportBuilder {

    fun buildText(
        title: String,
        source: String,
        summary: String,
        timestamp: String,
        deviceInfo: String,
        appInfo: String,
        extraDiagnostics: Map<String, String> = emptyMap(),
        errorClass: String? = null,
        errorMessage: String? = null,
        stackTrace: String? = null
    ): String {
        val sb = StringBuilder()
        sb.appendLine("=== PulsoSensi · Reporte de error ===")
        sb.appendLine("Fecha: $timestamp")
        sb.appendLine("Origen: $source")
        sb.appendLine("Título: $title")
        sb.appendLine("Resumen: $summary")
        sb.appendLine("App: $appInfo")
        sb.appendLine("Equipo: $deviceInfo")
        if (extraDiagnostics.isNotEmpty()) {
            sb.appendLine("--- Diagnóstico ---")
            extraDiagnostics.forEach { (key, value) ->
                sb.appendLine("$key: $value")
            }
        }
        if (!errorClass.isNullOrBlank() || !errorMessage.isNullOrBlank()) {
            sb.appendLine("--- Detalle técnico ---")
            if (!errorClass.isNullOrBlank()) sb.appendLine("Tipo: $errorClass")
            if (!errorMessage.isNullOrBlank()) sb.appendLine("Mensaje: $errorMessage")
        }
        if (!stackTrace.isNullOrBlank()) {
            sb.appendLine("--- Stack trace ---")
            sb.appendLine(stackTrace.trim().take(MAX_STACK_TRACE_CHARS))
        }
        return sb.toString().trim()
    }

    const val MAX_STACK_TRACE_CHARS = 3_500
}
