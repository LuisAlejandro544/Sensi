#!/system/bin/sh
# cerrar_apps_fondo.sh
# Libera RAM real cerrando apps de usuario en segundo plano Y evita que vuelvan
# a reabrirse mientras Free Fire está abierto (para eliminar tirones y cierres
# por falta de RAM).
#
# Barreras reversibles oficiales de Android (sin root, sin persist.sys.*):
#   1. Guarda el modo previo de `RUN_ANY_IN_BACKGROUND` y el `standby-bucket`.
#   2. Aplica `cmd appops set <app> RUN_ANY_IN_BACKGROUND ignore`.
#   3. Mueve la app a bucket `restricted` (o `rare` si Android 11 no soporta restricted).
#   4. Marca `am set-inactive <app> true` y ejecuta `am force-stop <app>`.
#
# Protege sistema, launcher, teclado, app SMS/marcador, Shizuku, PulsoSensi y Free Fire.
# Todo se revierte en `restaurar_modo_juego.sh` al salir, apagar o reiniciar.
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
mkdir -p "$STATE_DIR" 2>/dev/null || true
chmod 700 "$STATE_DIR" 2>/dev/null || true
touch "$FROZEN_STATE" 2>/dev/null || true

# Libera procesos en caché de forma segura.
am kill-all 2>/dev/null || true

# Detecta apps críticas del usuario para nunca detenerlas ni bloquearlas.
IME_RAW=$(settings get secure default_input_method 2>/dev/null || echo "")
IME_PKG="${IME_RAW%%/*}"
LAUNCHER_RAW=$(cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN 2>/dev/null | tail -n 1)
LAUNCHER_PKG="${LAUNCHER_RAW%%/*}"
SMS_RAW=$(settings get secure sms_default_application 2>/dev/null || echo "")
SMS_PKG="${SMS_RAW%%/*}"
DIALER_PKG=$(cmd role get-role-holders android.app.role.DIALER 2>/dev/null | head -n 1 | tr -d ' \r')

map_bucket_name() {
    case "$1" in
        5) echo "exempted" ;;
        10|active) echo "active" ;;
        20|working_set) echo "working_set" ;;
        30|frequent) echo "frequent" ;;
        40|rare) echo "rare" ;;
        45|restricted) echo "restricted" ;;
        *) echo "skip" ;;
    esac
}

get_prev_appops() {
    RAW_OP=$(cmd appops get "$1" RUN_ANY_IN_BACKGROUND 2>/dev/null | head -n 1)
    case "$RAW_OP" in
        *ignore*) echo "ignore" ;;
        *deny*) echo "deny" ;;
        *foreground*) echo "foreground" ;;
        *allow*) echo "allow" ;;
        *) echo "default" ;;
    esac
}

DETENIDAS=0
BLOQUEADAS=0
OMITIDAS=0

for APP in $(pm list packages -3 2>/dev/null | cut -d: -f2 | tr -d '\r'); do
    case "$APP" in
        ""|"$PKG"|com.dts.freefireth|com.dts.freefiremax|moe.shizuku.privileged.api|com.pulsosensi.app|com.pulsosensi.app.debug|"$IME_PKG"|"$LAUNCHER_PKG"|"$SMS_PKG"|"$DIALER_PKG")
            OMITIDAS=$((OMITIDAS + 1))
            continue
            ;;
        *keyboard*|*inputmethod*|*launcher*|*dialer*)
            OMITIDAS=$((OMITIDAS + 1))
            continue
            ;;
    esac

    # Respeta apps exentas por el sistema (bucket 5) y no sobrescribe estado si ya estaba guardado.
    BUCKET_RAW=$(am get-standby-bucket "$APP" 2>/dev/null | tr -d ' \r')
    BUCKET_NAME=$(map_bucket_name "$BUCKET_RAW")
    if [ "$BUCKET_NAME" = "exempted" ]; then
        OMITIDAS=$((OMITIDAS + 1))
        continue
    fi

    if ! grep -q "^${APP}|" "$FROZEN_STATE" 2>/dev/null; then
        PREV_OP=$(get_prev_appops "$APP")
        printf '%s|%s|%s\n' "$APP" "$PREV_OP" "$BUCKET_NAME" >> "$FROZEN_STATE"
    fi

    # Impide reapertura en segundo plano mientras Free Fire está abierto.
    BLOQ_OK=0
    if cmd appops set "$APP" RUN_ANY_IN_BACKGROUND ignore >/dev/null 2>&1; then
        BLOQ_OK=1
    fi
    if am set-standby-bucket "$APP" restricted >/dev/null 2>&1 || \
       am set-standby-bucket "$APP" rare >/dev/null 2>&1; then
        BLOQ_OK=1
    fi
    am set-inactive "$APP" true >/dev/null 2>&1 || true

    if [ "$BLOQ_OK" -eq 1 ]; then
        BLOQUEADAS=$((BLOQUEADAS + 1))
    fi

    if am force-stop "$APP" >/dev/null 2>&1; then
        DETENIDAS=$((DETENIDAS + 1))
    fi
done

echo "Apps cerradas: $DETENIDAS | Bloqueadas contra reapertura durante la partida: $BLOQUEADAS | Protegidas/omitidas: $OMITIDAS"
exit 0
