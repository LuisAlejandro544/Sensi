#!/system/bin/sh
# restringir_servicios_meta.sh
# Restringe de forma TEMPORAL Y REVERSIBLE únicamente los 3 servicios de sistema
# de Meta (`com.facebook.services`, `com.facebook.system`, `com.facebook.appmanager`)
# que suelen venir preinstalados fuera de `pm list packages -3` y consumen RAM o
# batería en segundo plano en muchos equipos gama baja/media.
#
# Reglas de seguridad:
#   - NO usa `pm disable-user` ni borra datos.
#   - NO usa `persist.sys.*`.
#   - NO toca Google Play Services (`gms`, `gsf`, `vending`) ni WhatsApp.
#   - Guarda el estado previo en `/data/local/tmp/pulsosensi_booster/meta_services.state`
#     para que `restaurar_modo_juego.sh` lo devuelva al salir, apagar o reiniciar.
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
META_STATE="$STATE_DIR/meta_services.state"
mkdir -p "$STATE_DIR" 2>/dev/null || true
chmod 700 "$STATE_DIR" 2>/dev/null || true
touch "$META_STATE" 2>/dev/null || true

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

RESTRINGIDOS=0
DETENIDOS=0
NO_INSTALADOS=0
OMITIDOS=0

for META_PKG in com.facebook.services com.facebook.system com.facebook.appmanager; do
    if ! pm path "$META_PKG" >/dev/null 2>&1; then
        NO_INSTALADOS=$((NO_INSTALADOS + 1))
        continue
    fi

    BUCKET_RAW=$(am get-standby-bucket "$META_PKG" 2>/dev/null | tr -d ' \r')
    BUCKET_NAME=$(map_bucket_name "$BUCKET_RAW")
    if [ "$BUCKET_NAME" = "exempted" ]; then
        OMITIDOS=$((OMITIDOS + 1))
        continue
    fi

    if ! grep -q "^${META_PKG}|" "$META_STATE" 2>/dev/null; then
        PREV_OP=$(get_prev_appops "$META_PKG")
        printf '%s|%s|%s\n' "$META_PKG" "$PREV_OP" "$BUCKET_NAME" >> "$META_STATE"
    fi

    BLOQ_OK=0
    if cmd appops set "$META_PKG" RUN_ANY_IN_BACKGROUND ignore >/dev/null 2>&1; then
        BLOQ_OK=1
    fi
    if am set-standby-bucket "$META_PKG" restricted >/dev/null 2>&1 || \
       am set-standby-bucket "$META_PKG" rare >/dev/null 2>&1; then
        BLOQ_OK=1
    fi
    am set-inactive "$META_PKG" true >/dev/null 2>&1 || true

    if [ "$BLOQ_OK" -eq 1 ]; then
        RESTRINGIDOS=$((RESTRINGIDOS + 1))
    fi

    if am force-stop "$META_PKG" >/dev/null 2>&1; then
        DETENIDOS=$((DETENIDOS + 1))
    fi
done

echo "Servicios de Meta -> Restringidos temporalmente: $RESTRINGIDOS | Detenidos: $DETENIDOS | No instalados: $NO_INSTALADOS | Exentos/omitidos: $OMITIDOS"
exit 0
