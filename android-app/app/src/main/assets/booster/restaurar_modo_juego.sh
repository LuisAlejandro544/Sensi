#!/system/bin/sh
# restaurar_modo_juego.sh
# Revierte TODOS los cambios temporales aplicados durante la sesión de Free Fire
# para que Android vuelva exactamente a su comportamiento normal al salir del
# juego, apagar o reiniciar el teléfono.
#
# Orden optimizado (los ajustes críticos e instantáneos van PRIMERO para que
# incluso si hay muchas apps guardadas en frozen_apps.state, No Molestar, red,
# batería y GameManager siempre queden restaurados en menos de un segundo):
#   1. Restaura No Molestar (`dnd.state`).
#   2. Restaura ahorro de datos / auto_sync / lista blanca (`net.state`).
#   3. Restaura ahorro de batería / umbral automático / Doze (`power.state`).
#   4. Restaura GameManager (`cmd game reset` + `standard`, Android 12+).
#   5. Desbloquea las apps de fondo restringidas (`frozen_apps.state`).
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
META_STATE="$STATE_DIR/meta_services.state"
DND_STATE="$STATE_DIR/dnd.state"
NET_STATE="$STATE_DIR/net.state"
POWER_STATE="$STATE_DIR/power.state"

# 1. Restaura el modo No Molestar al valor previo (crítico e instantáneo).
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

# 2. Restaura política de red en segundo plano, auto_sync y UIDs temporales.
NET_MSG="sin cambios"
if [ -f "$NET_STATE" ]; then
    PREV_RB=$(sed -n 's/^PREV_RB=//p' "$NET_STATE" | head -n 1 | tr -d ' \r\n')
    PREV_SYNC=$(sed -n 's/^PREV_SYNC=//p' "$NET_STATE" | head -n 1 | tr -d ' \r\n')
    ADDED_UIDS=$(sed -n 's/^ADDED_UIDS=//p' "$NET_STATE" | head -n 1 | tr -d '\r')

    case "$PREV_RB" in
        enabled) cmd netpolicy set restrict-background true >/dev/null 2>&1 || true ;;
        *) cmd netpolicy set restrict-background false >/dev/null 2>&1 || true ;;
    esac

    case "$PREV_SYNC" in
        0|1) settings put global auto_sync "$PREV_SYNC" >/dev/null 2>&1 || true ;;
        null) settings delete global auto_sync >/dev/null 2>&1 || true ;;
    esac

    for RUID in $ADDED_UIDS; do
        case "$RUID" in
            *[!0-9]*|"") continue ;;
            *) cmd netpolicy remove restrict-background-whitelist "$RUID" >/dev/null 2>&1 || true ;;
        esac
    done

    NET_MSG="restrict-background=$PREV_RB,auto_sync=$PREV_SYNC"
    rm -f "$NET_STATE" 2>/dev/null || true
fi

# 3. Restaura ahorro de batería, umbral automático (p. ej. 20%) y whitelist Doze.
POWER_MSG="sin cambios"
if [ -f "$POWER_STATE" ]; then
    PREV_LP=$(sed -n 's/^PREV_LOW_POWER=//p' "$POWER_STATE" | head -n 1 | tr -d ' \r\n')
    PREV_TRIG=$(sed -n 's/^PREV_TRIGGER=//p' "$POWER_STATE" | head -n 1 | tr -d ' \r\n')
    ADDED_WL=$(sed -n 's/^ADDED_WL=//p' "$POWER_STATE" | head -n 1 | tr -d ' \r\n')
    WL_PKG=$(sed -n 's/^WL_PKG=//p' "$POWER_STATE" | head -n 1 | tr -d ' \r\n')

    case "$PREV_TRIG" in
        null|"") settings delete global low_power_trigger_level >/dev/null 2>&1 || true ;;
        *[!0-9]*) ;;
        *) settings put global low_power_trigger_level "$PREV_TRIG" >/dev/null 2>&1 || true ;;
    esac

    if [ "$PREV_LP" = "1" ]; then
        cmd power set-mode 1 >/dev/null 2>&1 || settings put global low_power 1 >/dev/null 2>&1 || true
    fi

    if [ "$ADDED_WL" = "1" ]; then
        if [ "$WL_PKG" = "com.dts.freefireth" ] || [ "$WL_PKG" = "com.dts.freefiremax" ]; then
            dumpsys deviceidle whitelist -"$WL_PKG" >/dev/null 2>&1 || true
        fi
    fi

    POWER_MSG="low_power=$PREV_LP,trigger=$PREV_TRIG"
    rm -f "$POWER_STATE" 2>/dev/null || true
fi

# 4. Restaura GameManager (Android 12+ / API 31+).
SDK=$(getprop ro.build.version.sdk 2>/dev/null || echo 0)
if [ "$SDK" -lt 31 ]; then
    GAME_MSG="Android 11 (sin GameManager)"
else
    OUT_RESET=$(cmd game reset "$PKG" 2>&1)
    RC_RESET=$?
    OUT_STD=$(cmd game mode standard "$PKG" 2>&1)
    GAME_MSG="GameManager ($RC_RESET): $OUT_RESET | $OUT_STD"
fi

# Función auxiliar para restaurar apps de usuario o servicios de Meta guardados.
restaurar_lista_apps() {
    ARCHIVO="$1"
    REST=0
    TOT=0
    if [ -f "$ARCHIVO" ]; then
        while IFS='|' read -r APP PREV_OP PREV_BUCKET; do
            APP=$(printf '%s' "$APP" | tr -d ' \r\n')
            PREV_OP=$(printf '%s' "$PREV_OP" | tr -d ' \r\n')
            PREV_BUCKET=$(printf '%s' "$PREV_BUCKET" | tr -d ' \r\n')
            case "$APP" in
                ""|*[!a-zA-Z0-9._]*) continue ;;
            esac
            TOT=$((TOT + 1))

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
            REST=$((REST + 1))
        done < "$ARCHIVO"
        rm -f "$ARCHIVO" 2>/dev/null || true
    fi
    RESULT_REST="$REST"
    RESULT_TOT="$TOT"
}

# 5. Al final: restaura servicios de Meta opcionales y apps bloqueadas en segundo plano.
restaurar_lista_apps "$META_STATE"
META_RESTAURADOS="$RESULT_REST"
META_TOTALES="$RESULT_TOT"

restaurar_lista_apps "$FROZEN_STATE"
APPS_RESTAURADAS="$RESULT_REST"
APPS_TOTALES="$RESULT_TOT"

rmdir "$STATE_DIR" 2>/dev/null || true

echo "Restaurado -> DND: $DND_MSG | Red: $NET_MSG | Batería: $POWER_MSG | $GAME_MSG | Meta: $META_RESTAURADOS/$META_TOTALES | Apps: $APPS_RESTAURADAS/$APPS_TOTALES"
exit 0
