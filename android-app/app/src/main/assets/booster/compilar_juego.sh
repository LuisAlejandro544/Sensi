#!/system/bin/sh
# compilar_juego.sh
# Precompila Free Fire con ART (speed-profile) para reducir tirones de CPU
# durante la partida y después de actualizaciones.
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

if ! pm path "$PKG" >/dev/null 2>&1; then
    echo "ERROR: El juego no está instalado: $PKG"
    exit 3
fi

OUT=$(cmd package compile -m speed-profile -f "$PKG" 2>&1)
RC=$?
echo "Compilación ART ($PKG): $OUT"
exit "$RC"
