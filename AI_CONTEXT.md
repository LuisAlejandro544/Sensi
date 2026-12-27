# Contexto técnico para IA (`AI_CONTEXT.md`)

Resumen denso del estado técnico, decisiones y restricciones reales de **PulsoSensi** para mantener continuidad entre sesiones sin reexplorar todo el código.

## Propósito y arquitectura

- **Raíz web (`src/App.tsx`)**: solo muestra `<h1>Hello World</h1>` centrado para que el entorno web compile y pase lint. No agregar lógica de negocio allí.
- **App real (`android-app/`)**: aplicación Android nativa en **Kotlin + Jetpack Compose** con motor nativo en **Rust** integrado por JNI (análisis de video con «Mostrar toques») y soporte oficial de **Shizuku / Sui** (`13.1.5`) con **`BoosterUserService` AIDL** para ejecutar los scripts `.sh` del Game Booster exclusivo de Free Fire (Android 11+).
- **Flujo de usuario**: multipantalla (Inicio, Asistente, Resultado, Auditoría de equipo, Perfiles, Analizar video, Shizuku y Game Booster, Ajustes). Nunca concentrar todo en una sola pantalla.

## Versiones verificadas (diciembre 2026)

- **Android / Kotlin**: AGP `9.5.0` (Kotlin integrado — **no** aplicar `org.jetbrains.kotlin.android`), Gradle `9.9.4`, Kotlin `2.5.0`, Compose BOM `2026.12.00`, `material-icons-extended:1.7.8`, `core-ktx:1.20.0`, `lifecycle:2.11.1`, `activity-compose:1.13.1`, `navigation-compose:2.10.2`, `kotlinx-coroutines-android:1.11.0`, `datastore-preferences:1.3.0`, `kotlinx-serialization-json:1.13.0`, `dev.rikka.shizuku:api/provider:13.1.5` (MIT), `org.lsposed.hiddenapibypass:hiddenapibypass:4.3` (Apache-2.0), `junit:4.13.2`.
- **SDK**: `minSdk = 24`, `compileSdk = release(37) { minorApiLevel = 1 }`, `targetSdk = 37`, JDK `17`.
- **Rust**: `1.101.0` (`rust-toolchain.toml`), targets `armv7-linux-androideabi`, `aarch64-linux-android`, `x86_64-linux-android`.
- **Crates Rust**: `jni = "0.21.1"` (API clásica estable; `#[allow(unused_mut)] mut env: JNIEnv` en funciones JNI), `serde = "1.0"` (`derive`), `serde_json = "1.0"`.
- **CI NDK**: `cargo-ndk = 4.1.2`, Android NDK autodetectado en `$ANDROID_HOME/ndk` (o instala `ndk;28.2.13676358` como respaldo).

## Restricciones no negociables del proyecto

1. **Sin PC**: el usuario compila exclusivamente mediante GitHub Actions y descarga el APK desde su teléfono.
2. **Solo APK Debug en CI** por ahora (`PulsoSensi-Debug-APK`); no añadir build Release hasta que el usuario lo pida.
3. **Distribución en tiendas de terceros** (Uptodown, APK externo), no Google Play.
4. **Enfoque exclusivo**: la app y su Game Booster vía Shizuku están enfocados en **Free Fire** (`com.dts.freefireth` / `com.dts.freefiremax`). El **Game Booster con Shizuku requiere Android 11+ (API 30+)**, manteniendo `minSdk = 24` para el resto de la app.
5. **Seguridad y legitimidad**: sin `persist.sys.*`, sin root obligatorio, sin `AccessibilityService` y sin superposiciones (overlays). **Shizuku/Sui sí está integrado** (`ShizukuProvider` + `ShizukuManager` + `ShizukuPackageManager.java` compilado con stub `compileOnly` en `android-app/app/hidden-api-stub/`).
6. **Sin dependencias copyleft** ni librerías que obliguen a publicar el código o dar créditos; mantener Apache-2.0 / MIT.
7. **Sin fallback en Kotlin para funciones asignadas a Rust**: `RustVideoBridge` debe cargar `libpulso_video_analyzer.so` directamente para 32 y 64 bits.
8. **Rust en CI/pruebas**: ejecutar `cargo check`, `cargo test` y `cargo clean` para no conservar `target/`.
9. **Respeto al diseño y lógica existentes**: no cambiar iconos, estilos ni fórmulas que no hayan sido solicitadas.
10. **Comentarios en español**: cada archivo debe explicar brevemente qué hace la lógica que contiene.

## Decisiones técnicas e historial de errores ya resueltos

- **Setup Android en GitHub Actions**: se reemplazó `android-actions/setup-android@v3` porque Google eliminó el paquete obsoleto `tools`; se usa `sdkmanager` directo con `platform-tools`, `build-tools;36.0.0` y `platforms;android-37.1`.
- **Errores AAR metadata**: se actualizó a `compileSdk 37.1` y `targetSdk 37` para satisfacer Compose `1.13.1` y AndroidX 2026.
- **Imports y tests Kotlin**: se corrigió `padding` faltante en `DialogsAndSheets.kt` y se usa `org.junit.Test` en `SensitivityEngineTest.kt`.
- **Curva de sensibilidad y equipo real de referencia**: probado en `TECNO KL5` (`720×1600`, `60 Hz`, `swDp = 360 dp`). La curva inicial era demasiado baja (se quedaba en el pecho), por lo que se recalibró a escala competitiva `0–200` con refuerzo para gama baja/RAM limitada y modo `Sin DPI`, además de transición más suave en `Con DPI`.
- **Botón de disparo**: el usuario confundió `dp` con `%`. Ahora la interfaz, los resultados y el texto copiado muestran el tamaño del botón **en porcentaje (`%`, 40–52%)** calculado por tipo de arma.
- **Análisis de video (Rust)**:
  - Antes de analizar, el usuario selecciona obligatoriamente la opción de FPS jugados (`Normal ~30`, `Alto estándar ~60`, `Alto fluido ~90`, `Alto máximo ~120`).
  - `VideoFrameAnalyzer` reescala fotogramas a máx. `360 px` de ancho (hasta 25 s) en `Dispatchers.Default`, lee `METADATA_KEY_VIDEO_WIDTH/HEIGHT/ROTATION` y confirma la orientación real en el primer fotograma decodificado (`longSidePx` en horizontal vs `shortSidePx` en vertical) antes de abrir la sesión Rust.
  - Se corrigió la sintaxis Kotlin-ismo `count in 6..=420` a `(6..=420).contains(&count)` en `tracker.rs`.
  - `tracker.rs` acepta tirones inclinados/chuecos desde **`12°`** (`dy_px > 12`, distancia `0.35–14 cm`) y distingue `Arrastre en J / curvo` (`>= 1.15`), `Tirón vertical recto` (`>= 70°`), `Arrastre diagonal` (`>= 35°`) y `Arrastre muy inclinado (chueco)` (`< 35°`).
  - `TouchCalibrationSample` incluye `averageLiftAngleDeg` y `averageCurvatureRatio` (opcionales, compatibles con JSON previos) y `SensitivityEngine` los compensa de forma controlada (`angleFactor 1.00–1.08`, `curvatureFactor 1.00–1.04`) junto con la velocidad (`calibrationFactor 0.91–1.16`).
- **Game Booster con Shizuku (`assets/booster/*.sh`)**:
  - Se ejecuta **exclusivamente** mediante `BoosterUserService` (`IBoosterUserService.aidl` con `destroy() = 16777114`, `aidl = true`, `debuggable(false)`, espera de enlace `20s`, timeout **`120s`** normal y **`240s`** para `restaurar_modo_juego.sh`), enviando el contenido del `.sh` por `stdin` a `/system/bin/sh -s -- <pkg> <downscale>` (sin copiar scripts a `/sdcard` y validando `UID` 2000/0 dentro del propio script y en Java).
  - Scripts (12 en total: 8 de activación base + 1 opcional + 1 de restauración + 2 de diagnóstico de solo lectura): `diagnostico_ram_cpu.sh`, `limpiar_cache_sistema.sh` (`pm trim-caches`), `cerrar_apps_fondo.sh` (detiene apps `-3` y **bloquea su reapertura** con `RUN_ANY_IN_BACKGROUND ignore` + standby bucket `restricted`/`rare` + `am set-inactive true`, guardando valores previos), `restringir_servicios_meta.sh` (opcional/opt-in, desactivado por defecto; restringe temporalmente solo `com.facebook.services`, `com.facebook.system` y `com.facebook.appmanager` con `appops`/`standby-bucket`/`force-stop`, sin `pm disable-user` ni tocar Google Play Services o WhatsApp), `modo_no_molestar_juego.sh` (`zen_mode`/DND `alarms`), `optimizar_red_juego.sh` (`cmd netpolicy restrict-background` + `auto_sync` con respaldo de lectura vía `dumpsys content` si `settings get` devuelve `null` + lista blanca para Free Fire/Shizuku/PulsoSensi), `energia_sin_ahorro_juego.sh` (`low_power`, `low_power_trigger_level` 20% → `0`, whitelist Doze), `compilar_juego.sh`, `modo_juego_rendimiento.sh`, `restaurar_modo_juego.sh`, `verificar_restauracion.sh` (solo lectura: revisa `.state` pendientes y valores actuales) y `diagnostico_ping_red.sh` (solo lectura: tipo de red, señal Wi-Fi, ping y pérdida de paquetes).
  - **`restaurar_modo_juego.sh` restaura primero lo crítico e instantáneo**: (1) No Molestar, (2) red/`auto_sync`, (3) batería/Doze, (4) `GameManager` y (5) al final servicios de Meta opcionales (`meta_services.state`) y apps bloqueadas (`frozen_apps.state`) mediante la función auxiliar `restaurar_lista_apps`. Además `BoosterScriptManager.deactivateInternal()` reinicia `currentStepIndex`/`totalSteps`/`progressFraction` para que la UI no quede pegada en `Ejecutando 8/8` al `100%`.
  - Se eliminó un método duplicado accidental `isRestoreScript` en `BoosterUserService.java` que habría roto la compilación `javac` en CI.
  - Estado reversible guardado bajo `/data/local/tmp/pulsosensi_booster/` (`frozen_apps.state`, `meta_services.state`, `dnd.state`, `net.state`, `power.state`), accesible solo a `UID 2000`/`0` y persistente ante reinicios.
  - Incluye barra de progreso en vivo por script, interruptor opcional para servicios de Meta (`BoosterSessionStore.restrictMetaServices`, apagado por defecto), botones bajo demanda para `verificar_restauracion.sh` y `diagnostico_ping_red.sh` (`runDiagnosticScript`), y reporte de error global copiable (`ErrorDetailDialog`, `ErrorModels.kt`, `ErrorReportStore.kt` con captura de crashes no controlados).
  - Se activan solo al pulsar **«Abrir Free Fire»**; se desactivan y restauran automáticamente al salir de Free Fire (`GameBoosterMonitorService`, `FOREGROUND_SERVICE_SPECIAL_USE`), al apagar (`ACTION_SHUTDOWN`) o al reconectar Shizuku tras un reinicio (`BoosterLifecycleReceiver` + `pendingRestoreAfterReboot` en `BoosterSessionStore`).
- **Entorno local del agente**: el contenedor donde se edita código **no** tiene `java`, `gradle`, `kotlinc`, `cargo`, `rustc` ni Android NDK instalados; la verificación real de Android y Rust ocurre en GitHub Actions.
