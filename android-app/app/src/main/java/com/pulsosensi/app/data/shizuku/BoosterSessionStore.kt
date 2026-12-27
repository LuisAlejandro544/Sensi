package com.pulsosensi.app.data.shizuku

import android.content.Context
import com.pulsosensi.app.domain.model.BoosterDownscaleOption
import com.pulsosensi.app.domain.model.BoosterPolicy

/**
 * Persistencia ligera síncrona para recordar si hay una sesión activa del
 * Game Booster o si quedó una restauración pendiente tras un apagado o reinicio.
 *
 * Se usa SharedPreferences (commit síncrono) para que también sea seguro dentro
 * de `BroadcastReceiver` en eventos de apagado (`ACTION_SHUTDOWN`) o arranque
 * (`ACTION_BOOT_COMPLETED`).
 */
class BoosterSessionStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isSessionActive: Boolean
        get() = prefs.getBoolean(KEY_ACTIVE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ACTIVE, value).apply()
        }

    var activePackage: String?
        get() = prefs.getString(KEY_ACTIVE_PKG, null)?.takeIf { BoosterPolicy.isAllowedPackage(it) }
        set(value) {
            prefs.edit().putString(KEY_ACTIVE_PKG, value).apply()
        }

    var pendingRestoreAfterReboot: Boolean
        get() = prefs.getBoolean(KEY_PENDING_RESTORE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PENDING_RESTORE, value).apply()
        }

    var selectedDownscale: BoosterDownscaleOption
        get() {
            val saved = prefs.getString(KEY_DOWNSCALE, BoosterDownscaleOption.RES_85.value)
            return BoosterDownscaleOption.entries.firstOrNull { it.value == saved }
                ?: BoosterDownscaleOption.RES_85
        }
        set(value) {
            prefs.edit().putString(KEY_DOWNSCALE, value.value).apply()
        }

    var restrictMetaServices: Boolean
        get() = prefs.getBoolean(KEY_RESTRICT_META, false)
        set(value) {
            prefs.edit().putBoolean(KEY_RESTRICT_META, value).apply()
        }

    fun markActive(pkg: String) {
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putString(KEY_ACTIVE_PKG, pkg)
            .putBoolean(KEY_PENDING_RESTORE, false)
            .commit()
    }

    fun markPendingRestore(pkg: String?) {
        prefs.edit()
            .putBoolean(KEY_ACTIVE, false)
            .putString(KEY_ACTIVE_PKG, pkg ?: activePackage)
            .putBoolean(KEY_PENDING_RESTORE, true)
            .commit()
    }

    fun markClean() {
        prefs.edit()
            .putBoolean(KEY_ACTIVE, false)
            .remove(KEY_ACTIVE_PKG)
            .putBoolean(KEY_PENDING_RESTORE, false)
            .commit()
    }

    companion object {
        private const val PREFS_NAME = "pulsosensi_booster_session"
        private const val KEY_ACTIVE = "session_active"
        private const val KEY_ACTIVE_PKG = "active_package"
        private const val KEY_PENDING_RESTORE = "pending_restore_after_reboot"
        private const val KEY_DOWNSCALE = "selected_downscale"
        private const val KEY_RESTRICT_META = "restrict_meta_services"
    }
}
