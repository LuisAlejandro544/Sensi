package android.content.pm;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.RemoteException;

/**
 * Stub de solo compilación (`compileOnly`) de la interfaz oculta de Android
 * `android.content.pm.IPackageManager`.
 *
 * No se empaqueta en el APK final: en tiempo de ejecución el teléfono usa la
 * clase real del framework Android a través de `ShizukuBinderWrapper`.
 */
public interface IPackageManager extends IInterface {

    void grantRuntimePermission(String packageName, String permissionName, int userId) throws RemoteException;

    abstract class Stub extends Binder implements IPackageManager {
        public Stub() {
            super();
        }

        public static IPackageManager asInterface(IBinder obj) {
            throw new UnsupportedOperationException("Stub de solo compilación");
        }

        @Override
        public IBinder asBinder() {
            return this;
        }
    }
}
