# PulsoSensi (App Android nativa en Kotlin)

Generador real de sensibilidades móviles construido en **Kotlin 2.5.0**, **Jetpack Compose (BOM 2026.12.00)**, **Material 3**, **AGP 9.5.0** y **Gradle Wrapper 9.9.4**.

No usa números aleatorios ni valores inventados: lee la configuración real del teléfono mediante las APIs públicas de Android (`DisplayMetrics`, `Configuration.smallestScreenWidthDp`, `WindowManager` / `Display.Mode`, `ActivityManager.MemoryInfo`, `ViewConfiguration` y `SensorManager`).

## Estructura del proyecto

- `gradle/libs.versions.toml`: catálogo centralizado con dependencias permisivas (Apache-2.0 en tiempo de ejecución).
- `gradle/wrapper/gradle-wrapper.properties`: Gradle **9.9.4**.
- `app/src/main/java/com/pulsosensi/app/domain/`: modelos puros y motor matemático `SensitivityEngine` sin dependencias Android (escala 0–200, botón en `%`, velocidad/ángulo/curvatura).
- `app/src/main/java/com/pulsosensi/app/data/hardware/`: lector real de configuración del equipo (`DeviceTelemetryReader`), compatible desde Android 7.0 (API 24) hasta `compileSdk 37.1` (`targetSdk = 37`).
- `app/src/main/java/com/pulsosensi/app/data/storage/`: persistencia local con Jetpack DataStore y KotlinX Serialization, más captura de reportes de error (`ErrorReportStore`).
- `app/src/main/java/com/pulsosensi/app/data/shizuku/`: integración oficial Shizuku/Sui (`BoosterUserService` con timeout `120s`/`240s`, 12 scripts `.sh` en `assets/booster/` incluyendo `restringir_servicios_meta.sh` opcional, `verificar_restauracion.sh` y `diagnostico_ping_red.sh`, restauración prioritaria de No Molestar/red/batería/GameManager antes de servicios de Meta y apps bloqueadas, y `auto_sync` con respaldo `dumpsys content`).
- `app/src/main/java/com/pulsosensi/app/data/video/`: puente JNI (`RustVideoBridge`) y extractor de fotogramas con detección real de rotación/orientación (`VideoFrameAnalyzer`).
- `app/src/main/java/com/pulsosensi/app/ui/`: tema Material 3, navegación multipantalla, componentes reutilizables, popups y 8 pantallas (`Inicio`, `Asistente`, `Resultado`, `Dispositivo`, `Perfiles`, `Analizar video`, `Shizuku y Game Booster`, `Ajustes`).
- `app/src/test/java/com/pulsosensi/app/domain/`: pruebas unitarias JVM (`SensitivityEngineTest`, `BoosterPolicyTest`, `ShizukuStateResolverTest`, `ErrorReportBuilderTest`).

## Cómo compilar el APK sin PC (usando GitHub Actions desde el teléfono)

1. Sube este repositorio a GitHub.
2. Abre la pestaña **Actions** en GitHub desde tu navegador móvil.
3. Selecciona **Compilar APK PulsoSensi** y pulsa **Run workflow** (o haz push a `main`).
4. Al terminar, descarga `PulsoSensi-Debug-APK` (único artefacto habilitado actualmente en CI).

## Cómo compilar localmente (si dispones de JDK 17+)

```bash
cd android-app
gradle wrapper --gradle-version 9.9.4
./gradlew testDebugUnitTest assembleDebug
```

## Compatibilidad de arquitecturas

Configurado para soportar **32 bits** (`armeabi-v7a`) y **64 bits** (`arm64-v8a`, `x86_64`) en un único APK universal ideal para distribución directa y tiendas de APK de terceros.
