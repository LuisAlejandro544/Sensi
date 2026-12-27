# PulsoSensi (App Android nativa en Kotlin)

Generador real de sensibilidades móviles construido en **Kotlin 2.5.0**, **Jetpack Compose (BOM 2026.12.00)**, **Material 3**, **AGP 9.5.0** y **Gradle Wrapper 9.9.4**.

No usa números aleatorios ni valores inventados: lee la configuración real del teléfono mediante las APIs públicas de Android (`DisplayMetrics`, `Configuration.smallestScreenWidthDp`, `WindowManager` / `Display.Mode`, `ActivityManager.MemoryInfo`, `ViewConfiguration` y `SensorManager`).

## Estructura del proyecto

- `gradle/libs.versions.toml`: catálogo centralizado con dependencias permisivas (Apache-2.0 en tiempo de ejecución).
- `gradle/wrapper/gradle-wrapper.properties`: Gradle **9.9.4**.
- `app/src/main/java/com/pulsosensi/app/domain/`: modelos puros y motor matemático `SensitivityEngine` sin dependencias Android.
- `app/src/main/java/com/pulsosensi/app/data/hardware/`: lector real de configuración del equipo (`DeviceTelemetryReader`), compatible desde Android 7.0 (API 24) hasta API 36.
- `app/src/main/java/com/pulsosensi/app/data/storage/`: persistencia local con Jetpack DataStore y KotlinX Serialization.
- `app/src/main/java/com/pulsosensi/app/ui/`: tema Material 3, navegación multipantalla, componentes reutilizables, popups y 6 pantallas (`Inicio`, `Asistente`, `Resultado`, `Dispositivo`, `Perfiles`, `Ajustes`).
- `app/src/test/java/com/pulsosensi/app/domain/SensitivityEngineTest.kt`: pruebas unitarias JVM del motor.

## Cómo compilar el APK sin PC (usando GitHub Actions desde el teléfono)

1. Sube este repositorio a GitHub.
2. Abre la pestaña **Actions** en GitHub desde tu navegador móvil.
3. Selecciona **Compilar APK PulsoSensi** y pulsa **Run workflow** (o haz push a `main`).
4. Al terminar, descarga `PulsoSensi-Debug-APK` para probarlo o `PulsoSensi-Release-Unsigned-APK` para firmarlo y subirlo a Uptodown o plataformas de APK de terceros.

## Cómo compilar localmente (si dispones de JDK 17+)

```bash
cd android-app
gradle wrapper --gradle-version 9.9.4
./gradlew testDebugUnitTest assembleDebug
```

## Compatibilidad de arquitecturas

Configurado para soportar **32 bits** (`armeabi-v7a`) y **64 bits** (`arm64-v8a`, `x86_64`) en un único APK universal ideal para distribución directa y tiendas de APK de terceros.
