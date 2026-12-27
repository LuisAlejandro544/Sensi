# Roadmap de PulsoSensi

Plan evolutivo por fases para PulsoSensi (app Android Kotlin + motor nativo Rust `1.101.0`), priorizando mediciones reales en el dispositivo, compatibilidad con 32/64 bits y flujo de compilación desde GitHub Actions.

## Completado

- [x] **Base multipantalla nativa en Android**: Inicio, Asistente de configuración, Resultado, Auditoría de equipo, Perfiles guardados y Ajustes (sin amontonar todo en una sola pantalla).
- [x] **Lectura real de hardware**: resolución, `smallestWidthDp`, `xdpi/ydpi`, `refreshRateHz`, RAM total/baja, `touchSlop`, velocidades de *fling*, giroscopio y arquitecturas ABI usando únicamente APIs oficiales de Android.
- [x] **Motor de sensibilidad `SensitivityEngine` recalibrado (escala 0–200)**:
  - Curva competitiva actualizada con soporte de **Con DPI** y **Sin DPI**.
  - Compensación de equipos con RAM baja y transición suave para cambios de DPI.
  - Cálculo de botón de disparo expresado en **porcentaje (`%`)** real dentro del juego (incluyendo ajuste por tipo de arma).
- [x] **Calibración táctil directa**: pad interactivo en diálogo dedicado que mide velocidad mediana en `cm/s`.
- [x] **Persistencia local**: DataStore Preferences + `kotlinx.serialization` para perfiles y ajustes.
- [x] **Integración de análisis de video real en Rust (`1.101.0`)**:
  - Crate `pulso_video_analyzer` con `jni 0.21.1`, `serde` y `serde_json` (sin fallback en Kotlin).
  - Selector obligatorio de FPS jugados antes de analizar (`Normal ~30`, `Alto ~60`, `Alto ~90`, `Alto ~120`).
  - Detección del círculo de «Mostrar toques» dentro de una región de interés (ROI) marcada por el usuario sobre un fotograma real.
  - Segmentación de levantamientos verticales y métricas medianas (velocidad, distancia, duración, ángulo, curvatura y estilo).
  - Pruebas unitarias en Rust (`cargo test`) y verificación en CI (`cargo check`, `cargo ndk` para 32 y 64 bits, `cargo clean`).
- [x] **CI en GitHub Actions (solo APK Debug)**: compilación automatizada sin PC con `sdkmanager` directo (`platforms;android-37.1`), NDK, Rust `1.101.0`, `cargo-ndk 4.1.2` y Gradle `9.9.4`.
- [x] **Integración oficial de Shizuku / Sui (Android 11+) y Game Booster exclusivo para Free Fire**:
  - `ShizukuProvider`, `ShizukuManager`, `ShizukuPackageManager.java` (exacto con stub `compileOnly` en `hidden-api-stub/`).
  - `BoosterUserService` (AIDL con `destroy() = 16777114`, timeout `120s` general y `240s` para restauración) ejecutando scripts `.sh` exclusivos de Shizuku leídos desde `assets/booster/` sin escribir en almacenamiento externo.
  - Scripts incluidos (12 en total): `diagnostico_ram_cpu.sh`, `limpiar_cache_sistema.sh`, `cerrar_apps_fondo.sh` (con bloqueo temporal contra reapertura), `restringir_servicios_meta.sh` (opcional/opt-in reversible para servicios de sistema de Meta, sin `pm disable-user` ni tocar GMS/WhatsApp), `modo_no_molestar_juego.sh`, `optimizar_red_juego.sh` (con respaldo `dumpsys content` para `auto_sync`), `energia_sin_ahorro_juego.sh`, `compilar_juego.sh`, `modo_juego_rendimiento.sh`, `restaurar_modo_juego.sh` (restaura **primero** No Molestar, red, batería y GameManager, y al final servicios de Meta y apps bloqueadas), `verificar_restauracion.sh` (solo lectura) y `diagnostico_ping_red.sh` (solo lectura).
  - Progreso paso a paso en vivo (con reinicio visual al restaurar), diálogo global copiable de errores (`ErrorDetailDialog` + captura de crash en `ErrorReportStore`), botón **«Abrir Free Fire»**, monitor temporal de salida (`GameBoosterMonitorService`), receptor de apagado/reinicio (`BoosterLifecycleReceiver`) y pruebas unitarias (`ShizukuStateResolverTest`, `BoosterPolicyTest`, `ErrorReportBuilderTest`).
- [x] **Correcciones del analizador Rust y calibración real**:
  - Manejo explícito de rotación/orientación real (`METADATA_KEY_VIDEO_ROTATION` + dimensiones del primer fotograma decodificado en `VideoFrameAnalyzer`).
  - Aceptación de tirones inclinados/chuecos desde `12°` en `tracker.rs` (con etiqueta `Arrastre muy inclinado (chueco)` y tests unitarios de inclinación y curva en J).
  - Integración de `averageLiftAngleDeg` y `averageCurvatureRatio` en `TouchCalibrationSample` y `SensitivityEngine` (con test unitario comparativo).
- [x] **Documentación raíz completa**: `README.md`, `ROADMAP.md`, `STRUCTURE.md`, `AI_CONTEXT.md`, `AGENTS.md` y `README_AI.md`.

## En validación / siguiente iteración

- [ ] **Validación real en GitHub Actions y dispositivo de los nuevos ajustes**: confirmar compilación Debug con la corrección de `isRestoreScript` duplicado en `BoosterUserService.java`, `energia_sin_ahorro_juego.sh`, `restringir_servicios_meta.sh`, `verificar_restauracion.sh`, `diagnostico_ping_red.sh`, orden rápido de `restaurar_modo_juego.sh` (`240s` timeout), pausa/restauración de `auto_sync` y compensación de ángulo/curvatura en Rust.
- [ ] **Ajuste fino del detector de «Mostrar toques» en Rust**: calibrar umbrales de luminancia, saturación y contraste local a partir de grabaciones reales en pantallas con distintos brillos, compresores H.264 y HUDs claros/oscuros.
- [ ] **Permiso `POST_NOTIFICATIONS` en runtime (Android 13+)**: solicitarlo de forma amigable para reforzar la estabilidad de `GameBoosterMonitorService` en capas agresivas (como HiOS).

## Próximas mejoras de producto

- [ ] **Bucle cerrado de retroalimentación (se quedó en el pecho / se pasó de la cabeza)**: botón rápido en `ResultScreen` para recalibrar en pasos controlados y guardar la variante en el historial.
- [ ] **Prueba de reflejo horizontal (giro de cámara)**: complemento a la medición vertical para afinar General y Cámara libre con datos reales del jugador.
- [ ] **Vista visual previa del botón de disparo (%)**: dibujo a escala proporcional al tamaño real de la pantalla para verificar visualmente dónde y qué tan grande queda el porcentaje sugerido.
- [ ] **Comparador lado a lado de perfiles**: mostrar diferencias entre perfiles guardados (valores 0–200, DPI y `%` de botón).
- [ ] **Exportación e importación de perfiles en JSON**: respaldo sencillo desde el teléfono sin depender de servidores externos.
- [ ] **Compilación Release firmada para tiendas de terceros**: añadir firma con keystore almacenado en GitHub Secrets cuando el usuario decida publicar en Uptodown u otras tiendas.
