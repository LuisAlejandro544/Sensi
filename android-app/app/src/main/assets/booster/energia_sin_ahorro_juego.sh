#!/system/bin/sh
# energia_sin_ahorro_juego.sh
# Evita que Android active automáticamente el Ahorro de batería (p. ej. al bajar
# al 20%) mientras Free Fire está abierto y protege al juego de Doze temporalmente.
#
# Guarda el estado previo exacto en /data/local/tmp/pulsosensi_booster/power.state
# para que restaurar_modo_juego.sh lo devuelva al salir, apagar o reiniciar.
#
# Nota de seguridad: NO desactiva protecciones térmicas (thermal throttling) ni
# límites de voltaje del kernel, y NO usa persist.sys.*.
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
POWER_STATE="$STATE_DIR/power.state"
mkdir -p "$STATE_DIR" 2>/dev/null || true
chmod 700 "$STATE_DIR" 2>/dev/null || true

BAT_LEVEL=$(dumpsys battery 2>/dev/null | sed -n 's/^[[:space:]]*level:[[:space:]]*//p' | head -n 1 | tr -d '\r')
[ -z "$BAT_LEVEL" ] && BAT_LEVEL="desconocido"

if [ ! -f "$POWER_STATE" ]; then
    PREV_LOW_POWER=$(settings get global low_power 2>/dev/null | tr -d ' \r\n')
    case "$PREV_LOW_POWER" in
        0|1) ;;
        *) PREV_LOW_POWER="0" ;;
    esac

    PREV_TRIGGER=$(settings get global low_power_trigger_level 2>/dev/null | tr -d ' \r\n')
    case "$PREV_TRIGGER" in
        ""|null) PREV_TRIGGER="null" ;;
        *[!0-9]*) PREV_TRIGGER="null" ;;
    esac

    ADDED_WL="0"
    if dumpsys deviceidle whitelist 2>/dev/null | grep -q ",${PKG},"; then
        ADDED_WL="0"
    else
        if dumpsys deviceidle whitelist +"$PKG" >/dev/null 2>&1; then
            ADDED_WL="1"
        fi
    fi

    {
        printf 'PREV_LOW_POWER=%s\n' "$PREV_LOW_POWER"
        printf 'PREV_TRIGGER=%s\n' "$PREV_TRIGGER"
        printf 'ADDED_WL=%s\n' "$ADDED_WL"
        printf 'WL_PKG=%s\n' "$PKG"
    } > "$POWER_STATE"
else
    PREV_LOW_POWER="previo_guardado"
    PREV_TRIGGER="previo_guardado"
    ADDED_WL="0"
fi

LP_OFF=0
if cmd power set-mode 0 >/dev/null 2>&1; then
    LP_OFF=1
elif settings put global low_power 0 >/dev/null 2>&1; then
    LP_OFF=1
fi

TRIG_OFF=0
if settings put global low_power_trigger_level 0 >/dev/null 2>&1; then
    TRIG_OFF=1
fi

echo "Batería actual: ${BAT_LEVEL}% | Ahorro desactivado=$LP_OFF (previo: $PREV_LOW_POWER) | Umbral auto 20% desactivado=$TRIG_OFF (previo: $PREV_TRIGGER) | Whitelist Doze agregada=$ADDED_WL"
exit 0
