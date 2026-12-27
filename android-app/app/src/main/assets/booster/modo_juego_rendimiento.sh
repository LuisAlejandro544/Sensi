#!/system/bin/sh
# modo_juego_rendimiento.sh
# Activa el modo rendimiento de Android GameManager (Android 12+ / API 31+)
# y aplica escalado interno opcional (downscale) para estabilizar FPS.
# NO usa persist.sys.* ni toca archivos internos del juego.
# EXCLUSIVO para ejecución mediante Shizuku (ADB UID 2000 o Root UID 0).

UID_ACTUAL=$(id -u 2>/dev/null || echo -1)
if [ "$UID_ACTUAL" != "2000" ] && [ "$UID_ACTUAL" != "0" ]; then
    echo "ERROR: Este script solo puede ejecutarse mediante Shizuku (UID 2000 o 0). UID actual: $UID_ACTUAL"
    exit 126
fi

PKG="$1"
DOWNSCALE="${2:-0.85}"

if [ "$PKG" != "com.dts.freefireth" ] && [ "$PKG" != "com.dts.freefiremax" ]; then
    echo "ERROR: Paquete no permitido: $PKG"
    exit 2
fi

case "$DOWNSCALE" in
    0.75|0.80|0.85|0.90|1.0)
        ;;
    *)
        DOWNSCALE="0.85"
        ;;
esac

SDK=$(getprop ro.build.version.sdk 2>/dev/null || echo 0)
if [ "$SDK" -lt 31 ]; then
    echo "AVISO: Tu equipo es Android 11 (API $SDK). GameManager (cmd game) requiere Android 12+ (API 31+); este paso se omitió de forma segura."
    exit 0
fi

OUT_SET=$(cmd game set --mode 2 --downscale "$DOWNSCALE" "$PKG" 2>&1)
RC_SET=$?
OUT_MODE=$(cmd game mode performance "$PKG" 2>&1)
RC_MODE=$?

echo "GameManager downscale=$DOWNSCALE ($RC_SET): $OUT_SET"
echo "GameManager mode=performance ($RC_MODE): $OUT_MODE"

if [ "$RC_MODE" -ne 0 ] && [ "$RC_SET" -ne 0 ]; then
    exit "$RC_MODE"
fi
exit 0
