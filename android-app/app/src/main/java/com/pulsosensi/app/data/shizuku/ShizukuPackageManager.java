package com.pulsosensi.app.data.shizuku;

import android.content.pm.IPackageManager;
import android.os.RemoteException;

import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/**
 * Puente oficial hacia `IPackageManager` usando Shizuku (`ShizukuBinderWrapper`
 * + `SystemServiceHelper`).
 *
 * Permite conceder permisos en tiempo de ejecución (`grantRuntimePermission`)
 * usando la identidad de Shizuku o Sui (ADB UID 2000 o Root UID 0).
 *
 * IMPORTANTE: Solo debe invocarse en Android 11+ (API 30+) cuando el binder de
 * Shizuku esté activo y autorizado (`ShizukuManager.grantRuntimePermission` ya
 * realiza estas comprobaciones antes de inicializar esta clase).
 */
public final class ShizukuPackageManager {

    private static final IPackageManager PACKAGE_MANAGER = IPackageManager.Stub.asInterface(
        new ShizukuBinderWrapper(SystemServiceHelper.getSystemService("package")));

    private ShizukuPackageManager() {
    }

    public static void grantRuntimePermission(String packageName, String permissionName, int userId) {
        try {
            PACKAGE_MANAGER.grantRuntimePermission(packageName, permissionName, userId);
        } catch (RemoteException tr) {
            throw new RuntimeException(tr.getMessage(), tr);
        }
    }
}
