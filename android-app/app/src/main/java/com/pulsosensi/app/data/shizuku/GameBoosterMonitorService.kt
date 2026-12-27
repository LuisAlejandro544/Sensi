package com.pulsosensi.app.data.shizuku

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.pulsosensi.app.MainActivity
import com.pulsosensi.app.PulsoSensiApp
import com.pulsosensi.app.R
import com.pulsosensi.app.domain.model.BoosterPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano ligero que solo vive mientras Free Fire está abierto
 * con el Game Booster activo.
 *
 * Consulta el paquete en primer plano mediante Shizuku UserService (sin usar
 * AccessibilityService ni superposiciones). Cuando detecta que el usuario salió
 * de Free Fire (o pulsa «Desactivar y restaurar» en la notificación), restaura
 * GameManager automáticamente y se detiene.
 */
class GameBoosterMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val boosterManager = (application as PulsoSensiApp).boosterScriptManager

        when (intent?.action) {
            ACTION_STOP_AND_RESTORE -> {
                monitorJob?.cancel()
                scope.launch {
                    boosterManager.deactivateAndRestore("Game Booster desactivado desde la notificación.")
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP_MONITOR -> {
                monitorJob?.cancel()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val targetPackage = intent?.getStringExtra(EXTRA_TARGET_PACKAGE)
            ?: boosterManager.store.activePackage
        if (!BoosterPolicy.isAllowedPackage(targetPackage)) {
            stopSelf()
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        val notification = buildNotification(BoosterScriptManager.displayGameName(targetPackage))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startMonitoring(targetPackage!!, boosterManager)
        return START_NOT_STICKY
    }

    private fun startMonitoring(targetPackage: String, boosterManager: BoosterScriptManager) {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            // Espera inicial para dar tiempo a que Free Fire termine de abrirse.
            delay(INITIAL_LAUNCH_GRACE_MS)
            var missedChecks = 0

            while (isActive && boosterManager.store.isSessionActive) {
                val fg = boosterManager.queryForegroundPackage()
                if (fg != null && fg != targetPackage) {
                    missedChecks++
                    if (BoosterPolicy.shouldDeactivateForForeground(targetPackage, fg, missedChecks)) {
                        boosterManager.deactivateAndRestore(
                            "Saliste de ${BoosterScriptManager.displayGameName(targetPackage)}: Game Booster restaurado."
                        )
                        break
                    }
                } else if (fg == targetPackage) {
                    missedChecks = 0
                }
                delay(POLL_INTERVAL_MS)
            }
            stopSelf()
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Monitor de Game Booster",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Detecta cuándo sales de Free Fire para restaurar Android automáticamente."
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(gameName: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, GameBoosterMonitorService::class.java).apply {
                action = ACTION_STOP_AND_RESTORE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Game Booster activo · $gameName")
            .setContentText("Se desactivará y restaurará automáticamente al salir del juego.")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Desactivar y restaurar", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START_MONITOR = "com.pulsosensi.app.action.START_BOOSTER_MONITOR"
        const val ACTION_STOP_MONITOR = "com.pulsosensi.app.action.STOP_BOOSTER_MONITOR"
        const val ACTION_STOP_AND_RESTORE = "com.pulsosensi.app.action.STOP_AND_RESTORE_BOOSTER"
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"

        private const val CHANNEL_ID = "booster_monitor_channel"
        private const val NOTIFICATION_ID = 4110
        private const val INITIAL_LAUNCH_GRACE_MS = 6_000L
        private const val POLL_INTERVAL_MS = 3_000L
    }
}
