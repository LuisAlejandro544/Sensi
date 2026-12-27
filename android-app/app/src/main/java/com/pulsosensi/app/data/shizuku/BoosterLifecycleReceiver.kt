package com.pulsosensi.app.data.shizuku

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pulsosensi.app.PulsoSensiApp

/**
 * Receptor de eventos de apagado y reinicio del teléfono.
 *
 * Garantiza que el Game Booster no quede activo de forma indefinida si el
 * teléfono se apaga o reinicia mientras Free Fire estaba abierto:
 * - En `ACTION_SHUTDOWN` / `ACTION_QUICKBOOT_POWEROFF`: intenta restaurar si Shizuku
 *   sigue en línea y deja marcada la bandera de seguridad.
 * - En `ACTION_BOOT_COMPLETED`: marca `pendingRestoreAfterReboot = true` para que
 *   en cuanto Shizuku vuelva a iniciarse se ejecute `restaurar_modo_juego.sh`.
 */
class BoosterLifecycleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? PulsoSensiApp ?: return

        when (action) {
            Intent.ACTION_SHUTDOWN,
            ACTION_QUICKBOOT_POWEROFF -> app.boosterScriptManager.handleDeviceShutdownOrBoot(isBoot = false)

            Intent.ACTION_BOOT_COMPLETED -> app.boosterScriptManager.handleDeviceShutdownOrBoot(isBoot = true)
        }
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWEROFF = "android.intent.action.QUICKBOOT_POWEROFF"
    }
}
