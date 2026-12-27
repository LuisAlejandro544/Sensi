#!/system/bin/sh
# restaurar_modo_juego.sh
# Revierte el modo rendimiento y el downscale aplicados a Free Fire para que
# Android vuelva exactamente a su comportamiento normal al salir del juego
# o tras un reinicio/apagado del equipo.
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

SDK=$(getprop ro.build.version.sdk 2>/dev/null || echo 0)
if [ "$SDK" -lt 31 ]; then
    echo "Android 11 (API $SDK): no hay ajustes de GameManager que revertir."
    exit 0
fi

OUT_RESET=$(cmd game reset "$PKG" 2>&1)
RC_RESET=$?
OUT_STD=$(cmd game mode standard "$PKG" 2>&1)
echo "GameManager restaurado ($RC_RESET): $OUT_RESET | $OUT_STD"
exit 0
