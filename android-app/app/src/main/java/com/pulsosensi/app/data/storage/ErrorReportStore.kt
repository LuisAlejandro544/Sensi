package com.pulsosensi.app.data.storage

import android.content.Context
import android.os.Build
import com.pulsosensi.app.BuildConfig
import com.pulsosensi.app.domain.model.ErrorReport
import com.pulsosensi.app.domain.model.ErrorReportBuilder
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Almacén síncrono ligero para guardar el último cierre inesperado (crash) y
 * mostrarlo en un diálogo copiable la próxima vez que el usuario abra la app.
 *
 * Útil especialmente para usuarios que solo disponen de un teléfono (sin PC ni logcat).
 */
class ErrorReportStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savePendingCrash(throwable: Throwable, threadName: String) {
        val stack = stackTraceOf(throwable)
        val detail = ErrorReportBuilder.buildText(
            title = "Cierre inesperado de la aplicación",
            source = "UncaughtException ($threadName)",
            summary = throwable.localizedMessage ?: throwable.javaClass.simpleName,
            timestamp = formatNow(),
            deviceInfo = deviceSummary(),
            appInfo = appSummary(),
            errorClass = throwable.javaClass.name,
            errorMessage = throwable.message,
            stackTrace = stack
        )
        prefs.edit()
            .putString(KEY_TITLE, "Cierre inesperado de la app")
            .putString(KEY_SUMMARY, throwable.localizedMessage ?: throwable.javaClass.simpleName)
            .putString(KEY_DETAIL, detail)
            .putString(KEY_SOURCE, "Crash anterior")
            .commit()
    }

    fun consumePendingCrash(): ErrorReport? {
        val detail = prefs.getString(KEY_DETAIL, null)?.takeIf { it.isNotBlank() } ?: return null
        val title = prefs.getString(KEY_TITLE, "Cierre inesperado") ?: "Cierre inesperado"
        val summary = prefs.getString(KEY_SUMMARY, "Ocurrió un error en la sesión anterior.") ?: ""
        val source = prefs.getString(KEY_SOURCE, "Crash anterior") ?: "Crash anterior"
        prefs.edit().clear().apply()
        return ErrorReport(title = title, summary = summary, detailText = detail, source = source)
    }

    companion object {
        private const val PREFS_NAME = "pulsosensi_error_reports"
        private const val KEY_TITLE = "crash_title"
        private const val KEY_SUMMARY = "crash_summary"
        private const val KEY_DETAIL = "crash_detail"
        private const val KEY_SOURCE = "crash_source"

        fun formatNow(): String =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

        fun deviceSummary(): String {
            val abis = Build.SUPPORTED_ABIS?.joinToString(",") ?: "desconocido"
            return "${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) | ABIs: $abis"
        }

        fun appSummary(): String {
            return "${BuildConfig.APPLICATION_ID} v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | debug=${BuildConfig.DEBUG}"
        }

        fun stackTraceOf(throwable: Throwable): String {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            return sw.toString()
        }

        fun fromThrowable(
            title: String,
            source: String,
            summary: String,
            throwable: Throwable,
            extraDiagnostics: Map<String, String> = emptyMap()
        ): ErrorReport {
            val detail = ErrorReportBuilder.buildText(
                title = title,
                source = source,
                summary = summary,
                timestamp = formatNow(),
                deviceInfo = deviceSummary(),
                appInfo = appSummary(),
                extraDiagnostics = extraDiagnostics,
                errorClass = throwable.javaClass.name,
                errorMessage = throwable.message,
                stackTrace = stackTraceOf(throwable)
            )
            return ErrorReport(
                title = title,
                summary = summary,
                detailText = detail,
                source = source
            )
        }
    }
}
