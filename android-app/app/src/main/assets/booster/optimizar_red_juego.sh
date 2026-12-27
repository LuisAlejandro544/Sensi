#!/system/bin/sh
# optimizar_red_juego.sh
# Reduce tirones de ping y consumo de CPU/RAM por red en segundo plano mientras
# Free Fire está abierto: activa Ahorro de datos temporalmente (restrict-background)
# manteniendo en lista blanca a Free Fire, Shizuku y PulsoSensi, y pausa auto_sync.
# Guarda el estado previo exacto en /data/local/tmp/pulsosensi_booster/net.state
# para que restaurar_modo_juego.sh lo devuelva al salir, apagar o reiniciar.
# NO usa persist.sys.* ni modifica archivos internos del juego.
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
NET_STATE="$STATE_DIR/net.state"
mkdir -p "$STATE_DIR" 2>/dev/null || true
chmod 700 "$STATE_DIR" 2>/dev/null || true

obtener_uid() {
    TARGET="$1"
    RAW=$(cmd package list packages -U "$TARGET" 2>/dev/null | grep "package:${TARGET} " | head -n 1)
    UID_VAL=$(printf '%s\n' "$RAW" | sed -n 's/.*uid:\([0-9][0-9]*\).*/\1/p')
    printf '%s' "$UID_VAL"
}

if [ ! -f "$NET_STATE" ]; then
    PREV_RB=$(cmd netpolicy get restrict-background 2>/dev/null | grep -E 'enabled|disabled' | head -n 1 | tr -d ' \r\n' || echo "disabled")
    if [ "$PREV_RB" != "enabled" ] && [ "$PREV_RB" != "disabled" ]; then
        PREV_RB="disabled"
    fi
    RAW_SYNC=$(settings get global auto_sync 2>/dev/null | tr -d ' \r\n')
    case "$RAW_SYNC" in
        0|1) PREV_SYNC="$RAW_SYNC" ;;
        null|"")
            # En varias capas Android/Transsion la clave global auto_sync no existe hasta escribirla.
            MASTER_SYNC=$(dumpsys content 2>/dev/null | grep -iE 'master sync|auto.?sync' | head -n 1 | tr '[:upper:]' '[:lower:]')
            case "$MASTER_SYNC" in
                *true*|*enabled*|*"=1"*) PREV_SYNC="1" ;;
                *false*|*disabled*|*"=0"*) PREV_SYNC="0" ;;
                *) PREV_SYNC="null" ;;
            esac
            ;;
        *) PREV_SYNC="skip" ;;
    esac

    EXISTING_WL=$(cmd netpolicy list restrict-background-whitelist 2>/dev/null || echo "")
    ADDED_UIDS=""

    for WPKG in "$PKG" com.dts.freefireth com.dts.freefiremax moe.shizuku.privileged.api com.pulsosensi.app com.pulsosensi.app.debug; do
        WUID=$(obtener_uid "$WPKG")
        if [ -z "$WUID" ]; then
            continue
        fi
        # Evita duplicar UIDs ya presentes.
        case " $ADDED_UIDS " in
            *" $WUID "*) continue ;;
        esac
        if ! printf '%s\n' "$EXISTING_WL" | grep -qw "$WUID"; then
            if cmd netpolicy add restrict-background-whitelist "$WUID" >/dev/null 2>&1; then
                if [ -z "$ADDED_UIDS" ]; then
                    ADDED_UIDS="$WUID"
                else
                    ADDED_UIDS="$ADDED_UIDS $WUID"
                fi
            fi
        fi
    done

    {
        printf 'PREV_RB=%s\n' "$PREV_RB"
        printf 'PREV_SYNC=%s\n' "$PREV_SYNC"
        printf 'ADDED_UIDS=%s\n' "$ADDED_UIDS"
    } > "$NET_STATE"
else
    PREV_RB=$(sed -n 's/^PREV_RB=//p' "$NET_STATE" | head -n 1 | tr -d ' \r\n')
    PREV_SYNC=$(sed -n 's/^PREV_SYNC=//p' "$NET_STATE" | head -n 1 | tr -d ' \r\n')
    [ -z "$PREV_RB" ] && PREV_RB="previo_guardado"
    [ -z "$PREV_SYNC" ] && PREV_SYNC="skip"
    ADDED_UIDS=""
fi

RB_OK=0
if cmd netpolicy set restrict-background true >/dev/null 2>&1; then
    RB_OK=1
fi

SYNC_OK=0
if [ "$PREV_SYNC" = "1" ] || [ "$PREV_SYNC" = "null" ]; then
    if settings put global auto_sync 0 >/dev/null 2>&1; then
        CHECK_SYNC=$(settings get global auto_sync 2>/dev/null | tr -d ' \r\n')
        if [ "$CHECK_SYNC" = "0" ]; then
            SYNC_OK=1
        fi
    fi
elif [ "$PREV_SYNC" = "0" ]; then
    SYNC_OK=1
fi

echo "Red optimizada | restrict-background=$RB_OK (previo: $PREV_RB) | auto_sync_pausado=$SYNC_OK (previo: $PREV_SYNC) | UIDs protegidos agregados: ${ADDED_UIDS:-ninguno}"
exit 0
