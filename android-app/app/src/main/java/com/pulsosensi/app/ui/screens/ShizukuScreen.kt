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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsosensi.app.domain.model.BoosterDownscaleOption
import com.pulsosensi.app.domain.model.BoosterPolicy
import com.pulsosensi.app.domain.model.BoosterScriptId
import com.pulsosensi.app.domain.model.BoosterSessionState
import com.pulsosensi.app.domain.model.BoosterStepStatus
import com.pulsosensi.app.domain.model.ShizukuConnectionState
import com.pulsosensi.app.domain.model.ShizukuStatus
import com.pulsosensi.app.ui.components.InfoKeyValueRow
import com.pulsosensi.app.ui.components.MetricTile
import com.pulsosensi.app.ui.components.SectionCard
import com.pulsosensi.app.ui.components.SectionHeader
import com.pulsosensi.app.ui.components.SelectableOptionCard
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalCyan
import com.pulsosensi.app.ui.theme.SignalEmerald
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateSurface
import com.pulsosensi.app.ui.theme.SlateSurfaceElevated
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary

/**
 * Pantalla dedicada para Shizuku/Sui y el Game Booster exclusivo de Free Fire
 * (**Android 11 o superior / API 30+**).
 *
 * Los scripts `.sh` empaquetados en `assets/booster/` se ejecutan exclusivamente
 * mediante Shizuku UserService al pulsar «Abrir Free Fire» y se desactivan/restauran
 * automáticamente al salir del juego, apagar o reiniciar el teléfono.
 */
@Composable
fun ShizukuScreen(
    status: ShizukuStatus,
    boosterState: BoosterSessionState,
    onRefreshStatus: () -> Unit,
    onRequestPermission: () -> Unit,
    onSelectDownscale: (BoosterDownscaleOption) -> Unit,
    onToggleRestrictMetaServices: (Boolean) -> Unit,
    onRunDiagnosticScript: (BoosterScriptId) -> Unit,
    onLaunchFreeFire: (String) -> Unit,
    onDeactivateBooster: () -> Unit,
    onCreateOpenShizukuIntent: () -> Intent?,
    onCreateDownloadShizukuIntent: () -> Intent,
    onShowErrorReport: (String) -> Unit,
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
            "El servicio está activo y autorizado. Ya puedes pulsar «Abrir Free Fire» para ejecutar los scripts .sh exclusivamente con Shizuku."
        ShizukuConnectionState.PERMISSION_REQUIRED ->
            "Shizuku está encendido. Pulsa «Autorizar Shizuku» para conceder acceso a PulsoSensi."
        ShizukuConnectionState.PERMISSION_DENIED_PERMANENTLY ->
            "El permiso fue denegado permanentemente. Abre la app Shizuku y activa el permiso para PulsoSensi."
        ShizukuConnectionState.NOT_RUNNING ->
            "Shizuku está instalado, pero el servicio no está iniciado. Ábrelo e inícialo mediante depuración inalámbrica."
        ShizukuConnectionState.UNSUPPORTED_PRE_V11 ->
            "Tu versión de Shizuku es anterior a v11 y no es compatible. Actualízala desde la página oficial."
        ShizukuConnectionState.NOT_INSTALLED ->
            "Instala Shizuku (o Sui si usas Magisk) para ejecutar los scripts .sh del Game Booster sin root obligatorio."
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Estado general de Shizuku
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

                    val lastError = status.lastError
                    if (!lastError.isNullOrBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = lastError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SignalOrange
                            )
                            TextButton(onClick = { onShowErrorReport(lastError) }) {
                                Text("Ver y copiar detalle del error", color = SignalCyan)
                            }
                        }
                    }
                }
            }
        }

        // Panel principal del Game Booster exclusivo para Free Fire
        item {
            val canLaunch = status.isReadyForBooster && !boosterState.isRunning
            val hasNormal = status.isFreeFireInstalled
            val hasMax = status.isFreeFireMaxInstalled

            SectionCard(
                containerColor = SlateSurface,
                borderColor = if (boosterState.isActive) SignalEmerald.copy(alpha = 0.6f) else SignalOrange.copy(alpha = 0.4f)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Game Booster · Free Fire (Shizuku)",
                        subtitle = boosterState.statusMessage,
                        icon = Icons.Rounded.RocketLaunch,
                        accent = if (boosterState.isActive) SignalEmerald else SignalOrange
                    )

                    Text(
                        text = "Escalado interno de resolución (Android 12+ · cmd game):",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )

                    BoosterDownscaleOption.entries.forEach { option ->
                        SelectableOptionCard(
                            title = option.label,
                            subtitle = if (option == BoosterDownscaleOption.RES_85) {
                                "Equilibrio ideal entre nitidez y FPS en equipos que se traban."
                            } else {
                                "Factor downscale: ${option.value}"
                            },
                            selected = boosterState.selectedDownscale == option,
                            onClick = { onSelectDownscale(option) },
                            accent = SignalCyan
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SlateSurfaceElevated, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Restringir servicios de Meta (opcional)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Limita temporalmente com.facebook.services, system y appmanager (reversible, sin deshabilitarlos ni tocar Google Play Services o WhatsApp).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = boosterState.restrictMetaServices,
                            onCheckedChange = onToggleRestrictMetaServices,
                            enabled = !boosterState.isRunning
                        )
                    }

                    if (hasNormal) {
                        Button(
                            onClick = { onLaunchFreeFire(BoosterPolicy.FREE_FIRE_PACKAGE) },
                            enabled = canLaunch,
                            colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            if (boosterState.isRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ObsidianBg
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (boosterState.isRunning) {
                                    if (boosterState.currentStepIndex > 0 && boosterState.totalSteps > 0) {
                                        "Ejecutando ${boosterState.currentStepIndex}/${boosterState.totalSteps}..."
                                    } else {
                                        "Conectando con Shizuku..."
                                    }
                                } else {
                                    "Abrir Free Fire"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    if (hasMax) {
                        Button(
                            onClick = { onLaunchFreeFire(BoosterPolicy.FREE_FIRE_MAX_PACKAGE) },
                            enabled = canLaunch,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (hasNormal) SignalCyan else SignalEmerald
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (hasNormal) "Abrir Free Fire MAX" else "Abrir Free Fire",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    if (!hasNormal && !hasMax) {
                        Button(
                            onClick = { onNotify("Instala Free Fire o Free Fire MAX para usar este botón.") },
                            enabled = false,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text("Abrir Free Fire (no detectado)")
                        }
                    }

                    if (boosterState.isActive || boosterState.pendingRestoreAfterReboot) {
                        OutlinedButton(
                            onClick = onDeactivateBooster,
                            enabled = !boosterState.isRunning,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = null,
                                tint = SignalOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Desactivar y restaurar ahora")
                        }
                    }

                    if (boosterState.isRunning || boosterState.stepStatuses.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SlateSurfaceElevated, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val percent = (boosterState.progressFraction * 100f).toInt().coerceIn(0, 100)
                            val progressTitle = when {
                                boosterState.currentScript != null && boosterState.totalSteps > 0 ->
                                    "Paso ${boosterState.currentStepIndex} de ${boosterState.totalSteps} · $percent%"
                                boosterState.isRunning ->
                                    "Conectando con Shizuku UserService..."
                                else ->
                                    "Última secuencia ejecutada"
                            }
                            InfoKeyValueRow(
                                label = progressTitle,
                                value = boosterState.currentScript?.fileName ?: if (boosterState.isRunning) "Iniciando..." else "Listo",
                                valueColor = if (boosterState.isRunning) SignalCyan else SignalEmerald
                            )
                            if (boosterState.isRunning && boosterState.currentStepIndex == 0) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = SignalCyan,
                                    trackColor = ObsidianBg
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { boosterState.progressFraction.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = if (boosterState.isRunning) SignalCyan else SignalEmerald,
                                    trackColor = ObsidianBg
                                )
                            }
                            boosterState.stepStatuses.forEach { (scriptId, stepStatus) ->
                                val statusColor = when (stepStatus) {
                                    BoosterStepStatus.PENDING -> TextSecondary
                                    BoosterStepStatus.RUNNING -> SignalCyan
                                    BoosterStepStatus.SUCCESS -> SignalEmerald
                                    BoosterStepStatus.ERROR -> SignalOrange
                                }
                                InfoKeyValueRow(
                                    label = scriptId.fileName,
                                    value = stepStatus.label,
                                    valueColor = statusColor
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { onRunDiagnosticScript(BoosterScriptId.VERIFICAR_RESTAURACION) },
                        enabled = status.isReadyForBooster && !boosterState.isRunning,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = SignalEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verificar restauración")
                    }

                    OutlinedButton(
                        onClick = { onRunDiagnosticScript(BoosterScriptId.DIAGNOSTICO_PING_RED) },
                        enabled = status.isReadyForBooster && !boosterState.isRunning,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NetworkCheck,
                            contentDescription = null,
                            tint = SignalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Diagnóstico de ping y red")
                    }

                    Text(
                        text = "Scripts incluidos en assets/booster/ (solo vía Shizuku UserService): diagnostico_ram_cpu.sh, limpiar_cache_sistema.sh, cerrar_apps_fondo.sh (cierra y bloquea reapertura en partida), restringir_servicios_meta.sh (opcional), modo_no_molestar_juego.sh, optimizar_red_juego.sh, energia_sin_ahorro_juego.sh, compilar_juego.sh, modo_juego_rendimiento.sh, restaurar_modo_juego.sh, verificar_restauracion.sh y diagnostico_ping_red.sh.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        // Resultados reales de la última ejecución de scripts .sh
        if (boosterState.lastResults.isNotEmpty()) {
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = "Salida real de los scripts .sh",
                            subtitle = "Resultado devuelto por Shizuku UserService",
                            icon = Icons.Rounded.Terminal,
                            accent = SignalCyan
                        )

                        boosterState.lastResults.forEach { result ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SlateSurfaceElevated, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                InfoKeyValueRow(
                                    label = result.scriptId.fileName,
                                    value = if (result.succeeded) "OK (0)" else "Código ${result.exitCode}",
                                    valueColor = if (result.succeeded) SignalEmerald else SignalOrange
                                )
                                if (result.output.isNotBlank()) {
                                    Text(
                                        text = result.output,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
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
                        text = "3. Tras reiniciar el teléfono, vuelve a iniciar Shizuku: si quedó una sesión pendiente, PulsoSensi ejecutará restaurar_modo_juego.sh automáticamente.",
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
