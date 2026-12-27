package com.pulsosensi.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.domain.model.ShizukuConnectionState
import com.pulsosensi.app.domain.model.ShizukuStatus
import com.pulsosensi.app.ui.components.InfoKeyValueRow
import com.pulsosensi.app.ui.components.MetricTile
import com.pulsosensi.app.ui.components.SectionCard
import com.pulsosensi.app.ui.components.SectionHeader
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalEmerald
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateSurface
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary

/**
 * Pantalla dedicada para integrar y verificar la conexión con Shizuku/Sui
 * (exclusiva para **Android 11 o superior / API 30+**) antes de añadir las
 * opciones del Game Booster exclusivo para Free Fire.
 */
@Composable
fun ShizukuScreen(
    status: ShizukuStatus,
    onRefreshStatus: () -> Unit,
    onRequestPermission: () -> Unit,
    onCreateOpenShizukuIntent: () -> Intent?,
    onCreateDownloadShizukuIntent: () -> Intent,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current

    val stateAccent = when (status.connectionState) {
        ShizukuConnectionState.READY -> SignalEmerald
        ShizukuConnectionState.PERMISSION_REQUIRED -> SignalOrange
        ShizukuConnectionState.NOT_RUNNING -> SignalCyan
        ShizukuConnectionState.UNSUPPORTED_ANDROID_VERSION,
        ShizukuConnectionState.UNSUPPORTED_PRE_V11,
        ShizukuConnectionState.PERMISSION_DENIED_PERMANENTLY,
        ShizukuConnectionState.NOT_INSTALLED -> SignalOrange
    }

    val stateIcon = when (status.connectionState) {
        ShizukuConnectionState.READY -> Icons.Rounded.CheckCircle
        ShizukuConnectionState.PERMISSION_REQUIRED,
        ShizukuConnectionState.NOT_RUNNING -> Icons.Rounded.AdminPanelSettings
        else -> Icons.Rounded.ErrorOutline
    }

    val stateDescription = when (status.connectionState) {
        ShizukuConnectionState.UNSUPPORTED_ANDROID_VERSION ->
            "El Game Booster con Shizuku solo funciona en Android 11 o superior (donde Shizuku se activa sin PC por depuración inalámbrica). El generador de sensibilidad, la calibración táctil y el análisis de video siguen funcionando en tu teléfono."
        ShizukuConnectionState.READY ->
            "El servicio está activo y autorizado. PulsoSensi ya puede usar ShizukuPackageManager (IPackageManager) y preparar el Game Booster de Free Fire."
        ShizukuConnectionState.PERMISSION_REQUIRED ->
            "Shizuku está encendido. Pulsa «Autorizar Shizuku» para conceder acceso a PulsoSensi."
        ShizukuConnectionState.PERMISSION_DENIED_PERMANENTLY ->
            "El permiso fue denegado permanentemente. Abre la app Shizuku y activa el permiso para PulsoSensi."
        ShizukuConnectionState.NOT_RUNNING ->
            "Shizuku está instalado, pero el servicio no está iniciado. Ábrelo e inícialo mediante depuración inalámbrica."
        ShizukuConnectionState.UNSUPPORTED_PRE_V11 ->
            "Tu versión de Shizuku es anterior a v11 y no es compatible. Actualízala desde la página oficial."
        ShizukuConnectionState.NOT_INSTALLED ->
            "Instala Shizuku (o Sui si usas Magisk) para habilitar funciones privilegiadas sin root obligatorio."
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Estado general de la conexión
        item {
            SectionCard(
                containerColor = SlateSurface,
                borderColor = stateAccent.copy(alpha = 0.55f)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = status.connectionState.label,
                        subtitle = stateDescription,
                        icon = stateIcon,
                        accent = stateAccent
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "Privilegio",
                            value = status.privilegeMode.uidLabel,
                            accent = if (status.isReadyForBooster) SignalEmerald else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Versión API",
                            value = if (status.version >= 0) "v${status.version}" else "—",
                            accent = if (status.isBinderAlive) SignalCyan else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Acciones principales según estado real
                    when (status.connectionState) {
                        ShizukuConnectionState.PERMISSION_REQUIRED -> {
                            Button(
                                onClick = onRequestPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Autorizar Shizuku",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                        ShizukuConnectionState.NOT_RUNNING,
                        ShizukuConnectionState.PERMISSION_DENIED_PERMANENTLY,
                        ShizukuConnectionState.UNSUPPORTED_PRE_V11 -> {
                            Button(
                                onClick = {
                                    val intent = onCreateOpenShizukuIntent()
                                    if (intent != null) {
                                        runCatching { context.startActivity(intent) }
                                            .onFailure { onNotify("No se pudo abrir la app Shizuku.") }
                                    } else {
                                        runCatching { context.startActivity(onCreateDownloadShizukuIntent()) }
                                            .onFailure { onNotify("No se pudo abrir el enlace oficial de Shizuku.") }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SignalCyan),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Abrir Shizuku",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                        ShizukuConnectionState.NOT_INSTALLED -> {
                            Button(
                                onClick = {
                                    runCatching { context.startActivity(onCreateDownloadShizukuIntent()) }
                                        .onFailure { onNotify("No se pudo abrir el enlace oficial de descarga.") }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Descargar Shizuku oficial",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                        ShizukuConnectionState.UNSUPPORTED_ANDROID_VERSION,
                        ShizukuConnectionState.READY -> Unit
                    }

                    OutlinedButton(
                        onClick = onRefreshStatus,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Comprobar conexión nuevamente")
                    }

                    if (!status.lastError.isNullOrBlank()) {
                        Text(
                            text = status.lastError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SignalOrange
                        )
                    }
                }
            }
        }

        // Diagnóstico detallado del entorno Android / Shizuku / Sui / Free Fire
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "Diagnóstico de integración",
                        subtitle = "Información leída directamente desde ShizukuProvider y Android",
                        icon = Icons.Rounded.SportsEsports,
                        accent = SignalCyan
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    InfoKeyValueRow(
                        label = "Requisito Game Booster",
                        value = if (status.isAndroid11OrAbove) "Android 11+ compatible" else "Requiere Android 11+",
                        valueColor = if (status.isAndroid11OrAbove) SignalEmerald else SignalOrange
                    )
                    InfoKeyValueRow(
                        label = "App Shizuku instalada",
                        value = if (status.isShizukuAppInstalled) "Sí" else "No",
                        valueColor = if (status.isShizukuAppInstalled) SignalEmerald else TextSecondary
                    )
                    InfoKeyValueRow(
                        label = "Módulo Sui (Magisk)",
                        value = if (status.isSuiDetected) "Detectado" else "No activo",
                        valueColor = if (status.isSuiDetected) SignalEmerald else TextSecondary
                    )
                    InfoKeyValueRow(
                        label = "Binder activo",
                        value = if (status.isBinderAlive) "En línea" else "Detenido",
                        valueColor = if (status.isBinderAlive) SignalEmerald else SignalOrange
                    )
                    InfoKeyValueRow(
                        label = "Permiso concedido",
                        value = if (status.hasPermission) "Sí" else "No",
                        valueColor = if (status.hasPermission) SignalEmerald else TextSecondary
                    )
                    InfoKeyValueRow(
                        label = "Modo de privilegio",
                        value = status.privilegeMode.label,
                        valueColor = if (status.isReadyForBooster) SignalCyan else TextSecondary
                    )
                    InfoKeyValueRow(
                        label = "Juego detectado",
                        value = status.installedGameSummary,
                        valueColor = if (status.isFreeFireInstalled || status.isFreeFireMaxInstalled) SignalEmerald else TextSecondary
                    )
                }
            }
        }

        // Estado de la siguiente fase (Game Booster para Free Fire)
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "Game Booster para Free Fire (Android 11+)",
                        subtitle = "Integración base de Shizuku lista para la siguiente fase",
                        icon = Icons.Rounded.RocketLaunch,
                        accent = SignalOrange
                    )
                    Text(
                        text = "Ya quedó integrado ShizukuProvider, el ciclo de vida del binder, la verificación de Android 11+ y la clase Java exacta ShizukuPackageManager (`IPackageManager.Stub.asInterface(new ShizukuBinderWrapper(SystemServiceHelper.getSystemService(\"package\")))` + `grantRuntimePermission`). En el siguiente paso añadiremos las opciones del Game Booster exclusivo para Free Fire.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        // Guía rápida sin PC (Android 11+)
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "Cómo activar Shizuku sin PC (Android 11+)",
                        subtitle = "Basado en la guía oficial de Shizuku-API",
                        icon = Icons.Rounded.Info,
                        accent = SignalCyan
                    )
                    Text(
                        text = "1. Instala la app oficial Shizuku desde shizuku.rikka.app/download/.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "2. En Android 11 o superior, abre Opciones de desarrollador → Depuración inalámbrica y vincula Shizuku directamente desde el teléfono.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = "3. Tras cada reinicio del teléfono, vuelve a iniciar Shizuku desde la misma app (en Android 11+ no necesitas PC).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = "4. Si tienes root con Magisk, puedes usar el módulo Sui: ShizukuProvider lo detecta automáticamente.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
