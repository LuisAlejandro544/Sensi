#!/system/bin/sh
# restaurar_modo_juego.sh
# Revierte TODOS los cambios temporales aplicados durante la sesión de Free Fire
# para que Android vuelva exactamente a su comportamiento normal al salir del
# juego, apagar o reiniciar el teléfono:
#   1. Desbloquea las apps de fondo restringidas (`frozen_apps.state`).
#   2. Restaura No Molestar (`dnd.state`).
#   3. Restaura ahorro de datos / auto_sync / lista blanca (`net.state`).
#   4. Restaura GameManager (`cmd game reset` + `standard`, Android 12+).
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
FROZEN_STATE="$STATE_DIR/frozen_apps.state"
DND_STATE="$STATE_DIR/dnd.state"
NET_STATE="$STATE_DIR/net.state"

# 1. Restaura apps que fueron bloqueadas para que no se reabrieran en partida.
APPS_RESTAURADAS=0
if [ -f "$FROZEN_STATE" ]; then
    while IFS='|' read -r APP PREV_OP PREV_BUCKET; do
        if [ -z "$APP" ]; then
            continue
        fi
        case "$PREV_OP" in
            allow|ignore|deny|foreground|default) ;;
            *) PREV_OP="default" ;;
        esac
        cmd appops set "$APP" RUN_ANY_IN_BACKGROUND "$PREV_OP" >/dev/null 2>&1 || true

        case "$PREV_BUCKET" in
            active|working_set|frequent|rare|restricted)
                am set-standby-bucket "$APP" "$PREV_BUCKET" >/dev/null 2>&1 || true
                ;;
        esac

        am set-inactive "$APP" false >/dev/null 2>&1 || true
        APPS_RESTAURADAS=$((APPS_RESTAURADAS + 1))
    done < "$FROZEN_STATE"
    rm -f "$FROZEN_STATE" 2>/dev/null || true
fi

# 2. Restaura el modo No Molestar al valor previo.
DND_MSG="sin cambios"
if [ -f "$DND_STATE" ]; then
    PREV_ZEN=$(cat "$DND_STATE" 2>/dev/null | tr -d ' \r\n')
    case "$PREV_ZEN" in
        0) cmd notification set_dnd off >/dev/null 2>&1 || settings put global zen_mode 0 >/dev/null 2>&1 || true ;;
        1) cmd notification set_dnd priority >/dev/null 2>&1 || settings put global zen_mode 1 >/dev/null 2>&1 || true ;;
        2) cmd notification set_dnd none >/dev/null 2>&1 || settings put global zen_mode 2 >/dev/null 2>&1 || true ;;
        3) cmd notification set_dnd alarms >/dev/null 2>&1 || settings put global zen_mode 3 >/dev/null 2>&1 || true ;;
        *) cmd notification set_dnd off >/dev/null 2>&1 || settings put global zen_mode 0 >/dev/null 2>&1 || true ;;
    esac
    DND_MSG="zen_mode=$PREV_ZEN"
    rm -f "$DND_STATE" 2>/dev/null || true
fi

# 3. Restaura política de red en segundo plano, auto_sync y UIDs temporales.
NET_MSG="sin cambios"
if [ -f "$NET_STATE" ]; then
    PREV_RB=$(sed -n 's/^PREV_RB=//p' "$NET_STATE" | head -n 1 | tr -d '\r')
    PREV_SYNC=$(sed -n 's/^PREV_SYNC=//p' "$NET_STATE" | head -n 1 | tr -d '\r')
    ADDED_UIDS=$(sed -n 's/^ADDED_UIDS=//p' "$NET_STATE" | head -n 1 | tr -d '\r')

    case "$PREV_RB" in
        enabled) cmd netpolicy set restrict-background true >/dev/null 2>&1 || true ;;
        *) cmd netpolicy set restrict-background false >/dev/null 2>&1 || true ;;
    esac

    case "$PREV_SYNC" in
        0|1) settings put global auto_sync "$PREV_SYNC" >/dev/null 2>&1 || true ;;
    esac

    for RUID in $ADDED_UIDS; do
        case "$RUID" in
            *[!0-9]*|"") continue ;;
            *) cmd netpolicy remove restrict-background-whitelist "$RUID" >/dev/null 2>&1 || true ;;
        esac
    done

    NET_MSG="restrict-background=$PREV_RB"
    rm -f "$NET_STATE" 2>/dev/null || true
fi

rmdir "$STATE_DIR" 2>/dev/null || true

# 4. Restaura GameManager (Android 12+ / API 31+).
SDK=$(getprop ro.build.version.sdk 2>/dev/null || echo 0)
if [ "$SDK" -lt 31 ]; then
    echo "Restaurado -> Apps: $APPS_RESTAURADAS | DND: $DND_MSG | Red: $NET_MSG | Android 11 (sin GameManager)"
    exit 0
fi

OUT_RESET=$(cmd game reset "$PKG" 2>&1)
RC_RESET=$?
OUT_STD=$(cmd game mode standard "$PKG" 2>&1)
echo "Restaurado -> Apps: $APPS_RESTAURADAS | DND: $DND_MSG | Red: $NET_MSG | GameManager ($RC_RESET): $OUT_RESET | $OUT_STD"
exit 0
