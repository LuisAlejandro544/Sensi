#!/system/bin/sh
# verificar_restauracion.sh
# Solo lectura: comprueba si quedó algún archivo `.state` pendiente dentro de
# `/data/local/tmp/pulsosensi_booster/` y lee el estado real actual de No Molestar,
# ahorro de datos, auto_sync, ahorro de batería y lista blanca Doze.
#
# NO modifica ningún ajuste del teléfono ni borra archivos.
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

STATE_DIR="/data/local/tmp/pulsosensi_booster"
PENDIENTES=""
CONTADOR_PENDIENTES=0

echo "=== VERIFICACIÓN DE RESTAURACIÓN ==="

for ARCHIVO in dnd.state net.state power.state frozen_apps.state meta_services.state; do
    RUTA="$STATE_DIR/$ARCHIVO"
    if [ -f "$RUTA" ]; then
        LINEAS=$(wc -l < "$RUTA" 2>/dev/null | tr -d ' \r\n')
        [ -z "$LINEAS" ] && LINEAS="0"
        PENDIENTES="$PENDIENTES $ARCHIVO(${LINEAS})"
        CONTADOR_PENDIENTES=$((CONTADOR_PENDIENTES + 1))
    fi
done

if [ "$CONTADOR_PENDIENTES" -eq 0 ]; then
    echo "Estado de archivos .state: LIMPIO (no hay restauraciones pendientes)"
else
    echo "Estado de archivos .state: PENDIENTE ($CONTADOR_PENDIENTES):$PENDIENTES"
fi

ZEN_ACTUAL=$(settings get global zen_mode 2>/dev/null | tr -d ' \r\n')
[ -z "$ZEN_ACTUAL" ] && ZEN_ACTUAL="desconocido"

RB_ACTUAL=$(cmd netpolicy get restrict-background 2>/dev/null | grep -E 'enabled|disabled' | head -n 1 | tr -d ' \r\n')
[ -z "$RB_ACTUAL" ] && RB_ACTUAL="desconocido"

SYNC_ACTUAL=$(settings get global auto_sync 2>/dev/null | tr -d ' \r\n')
[ -z "$SYNC_ACTUAL" ] && SYNC_ACTUAL="null"

LP_ACTUAL=$(settings get global low_power 2>/dev/null | tr -d ' \r\n')
[ -z "$LP_ACTUAL" ] && LP_ACTUAL="desconocido"

TRIG_ACTUAL=$(settings get global low_power_trigger_level 2>/dev/null | tr -d ' \r\n')
[ -z "$TRIG_ACTUAL" ] && TRIG_ACTUAL="null"

if dumpsys deviceidle whitelist 2>/dev/null | grep -q ",${PKG},"; then
    DOZE_PKG="en whitelist"
else
    DOZE_PKG="normal (no listado)"
fi

echo "--- Valores actuales en Android ---"
echo "No Molestar (zen_mode): $ZEN_ACTUAL"
echo "Ahorro de datos (restrict-background): $RB_ACTUAL"
echo "Sincronización (auto_sync): $SYNC_ACTUAL"
echo "Ahorro de batería (low_power): $LP_ACTUAL | Umbral auto: $TRIG_ACTUAL"
echo "Doze ($PKG): $DOZE_PKG"

if [ -d "$STATE_DIR" ] && [ "$CONTADOR_PENDIENTES" -eq 0 ]; then
    echo "Nota: la carpeta temporal existe vacía y no tiene estados pendientes."
fi

exit 0
