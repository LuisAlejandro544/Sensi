#!/system/bin/sh
# modo_no_molestar_juego.sh
# Activa el modo No Molestar (solo alarmas) mientras Free Fire está abierto
# para evitar notificaciones emergentes que causan caídas de FPS o sacan la mira.
# Guarda el estado previo exacto en /data/local/tmp/pulsosensi_booster/dnd.state
# para que restaurar_modo_juego.sh lo devuelva al salir, apagar o reiniciar.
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
DND_STATE="$STATE_DIR/dnd.state"
mkdir -p "$STATE_DIR" 2>/dev/null || true
chmod 700 "$STATE_DIR" 2>/dev/null || true

PREV_ZEN=$(settings get global zen_mode 2>/dev/null || echo "0")
case "$PREV_ZEN" in
    0|1|2|3) ;;
    *) PREV_ZEN="0" ;;
esac

# Solo guarda el estado original si no existe una sesión previa sin restaurar.
if [ ! -f "$DND_STATE" ]; then
    printf '%s\n' "$PREV_ZEN" > "$DND_STATE"
fi

# alarms (3) silencia burbujas/notificaciones y conserva alarmas del reloj.
if cmd notification set_dnd alarms >/dev/null 2>&1; then
    NUEVO_ZEN=$(settings get global zen_mode 2>/dev/null || echo "3")
    echo "No Molestar activado (solo alarmas). Previo: zen_mode=$PREV_ZEN | Actual: zen_mode=$NUEVO_ZEN"
    exit 0
fi

# Respaldo oficial del ajuste global si la capa del fabricante no soporta cmd notification.
if settings put global zen_mode 3 >/dev/null 2>&1; then
    echo "No Molestar activado vía zen_mode=3 (previo: $PREV_ZEN)."
    exit 0
fi

echo "Aviso: este dispositivo no permitió activar No Molestar vía Shizuku."
exit 0
