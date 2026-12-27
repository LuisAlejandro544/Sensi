#!/system/bin/sh
# limpiar_cache_sistema.sh
# Libera caché temporal regenerable del sistema/apps mediante `pm trim-caches`
# cuando el almacenamiento está muy justo (reduce tirones de lectura/escritura
# y cierres en teléfonos con poco espacio).
# NO borra datos personales, cuentas, partidas ni archivos de Free Fire.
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

ANTES_KB=$(df -k /data 2>/dev/null | awk 'NR==2 {print $4}')
OUT_TRIM=$(pm trim-caches 999999999999 2>&1)
RC_TRIM=$?
DESPUES_KB=$(df -k /data 2>/dev/null | awk 'NR==2 {print $4}')

if [ "$RC_TRIM" -ne 0 ]; then
    echo "No se pudo ejecutar pm trim-caches (código $RC_TRIM): $OUT_TRIM"
    exit "$RC_TRIM"
fi

if [ -n "$ANTES_KB" ] && [ -n "$DESPUES_KB" ]; then
    DIF_KB=$((DESPUES_KB - ANTES_KB))
    if [ "$DIF_KB" -lt 0 ]; then
        DIF_KB=0
    fi
    DIF_MB=$((DIF_KB / 1024))
    echo "Caché temporal liberada: ~${DIF_MB} MB (espacio libre /data: $((DESPUES_KB / 1024)) MB)."
else
    echo "Caché temporal recortada correctamente mediante pm trim-caches."
fi
exit 0
