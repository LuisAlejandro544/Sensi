#!/system/bin/sh
# cerrar_apps_fondo.sh
# Libera RAM real cerrando apps de usuario en segundo plano antes de abrir Free Fire.
# Protege el sistema, launcher, teclado actual, Shizuku, PulsoSensi y Free Fire.
# EXCLUSIVO para ejecución mediante Shizuku (ADB UID 2000 o Root UID 0).

UID_ACTUAL=$(id -u 2>/dev/null || echo -1)
if [ "$UID_ACTUAL" != "2000" ] && [ "$UID_ACTUAL" != "0" ]; then
    echo "ERROR: Este script solo puede ejecutarse mediante Shizuku (UID 2000 o 0). UID actual: $UID_ACTUAL"
    exit 126
fi

PKG="$1"
if [ "$PKG" != "com.dts.freefireth" ] && [ "$PKG" != "com.dts.freefiremax" ]; then
    echo "ERROR: Paquete no permitido: $PKG"
    exit 2
fi

# Libera procesos en caché de forma segura.
am kill-all 2>/dev/null || true

# Detecta teclado y launcher activos para nunca cerrarlos.
IME_RAW=$(settings get secure default_input_method 2>/dev/null || echo "")
IME_PKG="${IME_RAW%%/*}"
LAUNCHER_RAW=$(cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN 2>/dev/null | tail -n 1)
LAUNCHER_PKG="${LAUNCHER_RAW%%/*}"

DETENIDAS=0
for APP in $(pm list packages -3 2>/dev/null | cut -d: -f2); do
    case "$APP" in
        "$PKG"|com.dts.freefireth|com.dts.freefiremax|moe.shizuku.privileged.api|com.pulsosensi.app|com.pulsosensi.app.debug|"$IME_PKG"|"$LAUNCHER_PKG")
            continue
            ;;
        *keyboard*|*inputmethod*|*launcher*)
            continue
            ;;
    esac
    if am force-stop "$APP" 2>/dev/null; then
        DETENIDAS=$((DETENIDAS + 1))
    fi
done

echo "Apps de usuario detenidas en segundo plano: $DETENIDAS"
exit 0
