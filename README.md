# PulsoSensi

Generador nativo de sensibilidades para Android (Kotlin + Jetpack Compose) con un motor nativo en **Rust 1.101.0** que analiza videos grabados con la opción **«Mostrar toques»** de Android para medir la velocidad y la trayectoria real de levantamiento de mira sin usar superposiciones, root, Shizuku ni servicios de accesibilidad.

En la raíz del repositorio se mantiene además una vista web mínima (`Hello World`) únicamente para compatibilidad con el entorno de vista previa web.

## Características principales

- **Lectura real de hardware**: consulta APIs oficiales de Android (`Display.Mode`, `DisplayMetrics`, `WindowMetrics`, `smallestScreenWidthDp`, `ActivityManager`, `SensorManager` y `ViewConfiguration`), sin `persist.sys.*` ni permisos invasivos.
- **Motor de sensibilidad 0–200**: calibrado por curva competitiva con soporte de modos **Con DPI** y **Sin DPI**, compensación de equipos de baja RAM, ajuste por clase de arma y tamaño del botón de disparo expresado estrictamente en **porcentaje (`%`, 40–52%)**.
- **Calibración táctil directa**: pad interactivo dentro de la app para medir la velocidad real del pulgar en `cm/s`.
- **Análisis de video con Rust (`1.101.0`)**:
  - Selección obligatoria del modo de FPS jugado antes de analizar: **Normal (`~30 FPS`)**, **Alto estándar (`~60 FPS`)**, **Alto fluido (`~90 FPS`)** o **Alto máximo (`~120 FPS`)**.
  - Selector seguro de video (`PickVisualMedia`) sin permisos amplios de almacenamiento.
  - Marcación táctil de la zona de interés (ROI) sobre un fotograma real del video.
  - Detección del punto blanco táctil, segmentación de tirones verticales y cálculo de mediana (`cm/s`, distancia, duración, ángulo, curvatura y estilo) ejecutados exclusivamente en Rust (`libpulso_video_analyzer.so`, sin fallback en Kotlin).
- **Arquitecturas compatibles**: soporte universal de 32 bits (`armeabi-v7a`) y 64 bits (`arm64-v8a`, `x86_64`) desde Android 7.0 (`minSdk = 24`) hasta `targetSdk = 37` (`compileSdk = 37.1`).
- **Persistencia local**: perfiles guardados con DataStore Preferences y `kotlinx.serialization`.
- **Distribución**: orientado a publicación de APK en tiendas de terceros (como Uptodown) y compilación directa desde GitHub Actions sin necesidad de PC.

## Stack y versiones

| Capa | Tecnología | Versión | Licencia |
| --- | --- | --- | --- |
| App Android | Kotlin | `2.5.0` | Apache-2.0 |
| UI | Jetpack Compose BOM | `2026.12.00` | Apache-2.0 |
| Build Android | Android Gradle Plugin / Gradle | `9.5.0` / `9.9.4` | Apache-2.0 |
| SDK Android | `minSdk` / `compileSdk` / `targetSdk` | `24` / `37.1` / `37` | Apache-2.0 |
| Motor de video | Rust | `1.101.0` | Apache-2.0 / MIT |
| Puente nativo | `jni` (Rust crate) | `0.21.1` | Apache-2.0 / MIT |
| Empaquetado NDK | `cargo-ndk` | `4.1.2` | Apache-2.0 / MIT |
| Serialización | `serde` / `serde_json` / `kotlinx-serialization-json` | `1.0` / `1.0` / `1.13.0` | Apache-2.0 / MIT |
| Vista web mínima | React + Vite + Tailwind CSS | Ver `package.json` | MIT |

## Compilar y obtener el APK sin PC (GitHub Actions)

1. Sube los cambios a la rama `main` o `master`, o ejecuta manualmente el workflow desde la pestaña **Actions**.
2. El archivo `.github/workflows/build-apk.yml`:
   - Configura JDK 17, Android SDK (`platform-tools`, `build-tools;36.0.0`, `platforms;android-37.1`) y Android NDK.
   - Instala Rust `1.101.0` con los targets `armv7-linux-androideabi`, `aarch64-linux-android` y `x86_64-linux-android`, además de `cargo-ndk` `4.1.2`.
   - Ejecuta en `android-app/rust-analyzer`: `cargo check`, `cargo test`, `cargo ndk` (generando `.so` para `armeabi-v7a`, `arm64-v8a` y `x86_64` en `android-app/app/src/main/jniLibs`) y `cargo clean`.
   - Ejecuta `./gradlew testDebugUnitTest --stacktrace` y `./gradlew assembleDebug --stacktrace`.
3. Al finalizar, descarga el artefacto **`PulsoSensi-Debug-APK`** directamente desde el teléfono e instálalo.

> Actualmente el workflow compila únicamente **APK Debug** universal.

## Cómo usar el análisis de video con «Mostrar toques»

1. En el teléfono, activa **Opciones de desarrollador → Mostrar toques** (solo para grabar el clip).
2. Graba entre 15 y 25 segundos en modo entrenamiento realizando varios levantamientos normales.
3. En PulsoSensi, abre **Analizar video (Rust)** desde la pantalla de inicio.
4. **Paso 1**: elige a cuántos FPS jugabas (`Normal ~30`, `Alto ~60`, `Alto ~90` o `Alto ~120`).
5. **Paso 2**: selecciona el video grabado.
6. **Paso 3**: toca en la vista previa el lugar exacto donde aparece tu botón de disparo y ajusta el radio de búsqueda.
7. **Paso 4**: pulsa **Analizar video** y, si detecta tirones válidos, pulsa **Aplicar esta calibración real** para alimentar el generador de sensibilidad.

## Pruebas locales

En un entorno con Rust y JDK/Android SDK instalados:

```bash
# Pruebas y verificación del motor Rust (sin dejar archivos en target/)
cd android-app/rust-analyzer
cargo check
cargo test
cargo clean

# Pruebas unitarias Kotlin y compilación Debug
cd ..
./gradlew testDebugUnitTest --stacktrace
./gradlew assembleDebug --stacktrace
```

Para la vista web mínima de la raíz:

```bash
npm install
npm run build
npm run lint
```

## Documentación adicional

- `STRUCTURE.md`: árbol completo y función de cada archivo y módulo.
- `ROADMAP.md`: hitos completados y próximos pasos planificados.
- `AI_CONTEXT.md`: contexto técnico consolidado, decisiones y restricciones.
- `AGENTS.md`: reglas de ingeniería y flujo de trabajo para colaboradores e IAs.
- `README_AI.md`: guía rápida de arranque para continuar el desarrollo desde un teléfono.
