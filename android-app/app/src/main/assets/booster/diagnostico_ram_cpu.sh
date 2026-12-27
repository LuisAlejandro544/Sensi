#!/system/bin/sh
# diagnostico_ram_cpu.sh
# Solo lectura: diagnostica memoria RAM disponible, estado térmico del teléfono
# y procesos que más RAM consumen antes de iniciar Free Fire.
# EXCLUSIVO para ejecución mediante Shizuku (ADB UID 2000 o Root UID 0).

UID_ACTUAL=$(id -u 2>/dev/null || echo -1)
if [ "$UID_ACTUAL" != "2000" ] && [ "$UID_ACTUAL" != "0" ]; then
    echo "ERROR: Este script solo puede ejecutarse mediante Shizuku (UID 2000 o 0). UID actual: $UID_ACTUAL"
    exit 126
fi

echo "=== DIAGNÓSTICO RAM / CPU ==="
echo "UID de ejecución: $UID_ACTUAL"

if [ -r /proc/meminfo ]; then
    grep -E '^(MemTotal|MemFree|MemAvailable|SwapTotal|SwapFree):' /proc/meminfo
fi

echo "--- Estado térmico ---"
dumpsys thermalservice 2>/dev/null | grep -E 'Thermal Status:|Temperature\{' | head -n 12 || echo "Sin datos térmicos disponibles"

echo "--- Procesos con mayor uso de RAM ---"
dumpsys meminfo 2>/dev/null | sed -n '/Total PSS by process:/,/Total PSS by OOM adjustment:/p' | head -n 12 || echo "No se pudo leer dumpsys meminfo"

exit 0
