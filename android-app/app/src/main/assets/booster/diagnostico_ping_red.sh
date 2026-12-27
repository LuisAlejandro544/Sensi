#!/system/bin/sh
# diagnostico_ping_red.sh
# Solo lectura: comprueba el tipo de conexión activa (Wi-Fi o datos móviles),
# intensidad de señal Wi-Fi si aplica, latencia (ping) y pérdida de paquetes
# antes de entrar a Free Fire para distinguir lag de red vs. lag del equipo.
#
# NO modifica configuraciones de red ni usa `persist.sys.*`.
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

echo "=== DIAGNÓSTICO DE PING Y RED ==="

CONN_LINE=$(dumpsys connectivity 2>/dev/null | grep -E 'Active default network:|Transports:' | head -n 4 | tr '\n' ' ')
TIPO_RED="Desconocido"
case "$CONN_LINE" in
    *WIFI*) TIPO_RED="Wi-Fi" ;;
    *CELLULAR*) TIPO_RED="Datos móviles" ;;
    *ETHERNET*) TIPO_RED="Ethernet" ;;
esac
echo "Conexión activa: $TIPO_RED"

if [ "$TIPO_RED" = "Wi-Fi" ]; then
    WIFI_INFO=$(dumpsys wifi 2>/dev/null | grep -E 'mWifiInfo|RSSI:' | head -n 2 | tr -d '\r')
    RSSI=$(printf '%s\n' "$WIFI_INFO" | sed -n 's/.*RSSI:[[:space:]]*\([-0-9][0-9]*\).*/\1/p' | head -n 1)
    LINK_SPD=$(printf '%s\n' "$WIFI_INFO" | sed -n 's/.*Link speed:[[:space:]]*\([0-9][0-9]*\).*/\1/p' | head -n 1)
    if [ -n "$RSSI" ]; then
        echo "Señal Wi-Fi (RSSI): ${RSSI} dBm | Velocidad enlace: ${LINK_SPD:-?} Mbps"
    fi
fi

PING_OUT=""
TARGET_IP=""
for HOST in 8.8.8.8 1.1.1.1; do
    OUT=$(ping -c 4 -W 2 "$HOST" 2>&1)
    RC=$?
    if [ "$RC" -eq 0 ] || printf '%s' "$OUT" | grep -q 'packets transmitted'; then
        PING_OUT="$OUT"
        TARGET_IP="$HOST"
        break
    fi
done

if [ -z "$PING_OUT" ]; then
    echo "No se pudo medir ping (sin conexión o ICMP bloqueado en la red)."
    exit 0
fi

LOSS=$(printf '%s\n' "$PING_OUT" | sed -n 's/.* \([0-9][0-9]*\)% packet loss.*/\1/p' | head -n 1)
RTT_LINE=$(printf '%s\n' "$PING_OUT" | grep -E 'rtt|round-trip' | head -n 1)
AVG_MS=$(printf '%s\n' "$RTT_LINE" | sed -n 's/.*= [0-9.]*\/\([0-9.]*\)\/.*/\1/p')
AVG_INT=$(printf '%s' "$AVG_MS" | cut -d. -f1)

echo "Servidor probado: $TARGET_IP | Pérdida: ${LOSS:-?}% | Ping medio: ${AVG_MS:-?} ms"
if [ -n "$RTT_LINE" ]; then
    echo "$RTT_LINE"
fi

if [ -n "$LOSS" ] && [ "$LOSS" -ge 25 ] 2>/dev/null; then
    echo "Evaluación: RED INESTABLE (alta pérdida de paquetes)."
elif [ -n "$AVG_INT" ]; then
    if [ "$AVG_INT" -le 45 ] 2>/dev/null; then
        echo "Evaluación: EXCELENTE para jugar."
    elif [ "$AVG_INT" -le 85 ] 2>/dev/null; then
        echo "Evaluación: ESTABLE para jugar."
    elif [ "$AVG_INT" -le 130 ] 2>/dev/null; then
        echo "Evaluación: REGULAR (posibles subidas de ping)."
    else
        echo "Evaluación: PING ALTO (conviene revisar señal o red)."
    fi
else
    echo "Evaluación: Sin respuesta RTT válida (verifica tu conexión)."
fi

exit 0
