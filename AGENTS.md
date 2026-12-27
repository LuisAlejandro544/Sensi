# Guía para agentes y colaboradores (`AGENTS.md`)

Reglas obligatorias que deben seguir cualquier desarrollador o asistente de IA que modifique este repositorio.

## 1. Principios de cambio mínimo y modularidad

- Lee únicamente los archivos necesarios para la tarea solicitada.
- Mantén desarrollo modular: separa `domain/`, `data/` y `ui/` en Kotlin, y lógica pura (`tracker.rs`) de puente JNI (`lib.rs`) en Rust.
- **No cambies** el diseño, colores, iconos ni la lógica existente si el usuario no lo pide.
- **No amontones** funciones en una sola pantalla: crea una pantalla dedicada con su botón de navegación en `AppNavigation.kt` o un diálogo cuando sea realmente auxiliar.
- **Documenta en español** el propósito y la lógica principal en la cabecera de cada archivo de código.

## 2. Reglas específicas de Android / Kotlin

- Respeta `minSdk = 24` y soporta siempre arquitecturas de **32 bits (`armeabi-v7a`)** y **64 bits (`arm64-v8a`, `x86_64`)**. Antes de subir `minSdk`, evalúa si el beneficio lo justifica y consúltalo.
- Usa corrutinas de forma responsable: I/O y lectura de video en `Dispatchers.IO` o `Dispatchers.Default`, nunca trabajo pesado en el hilo principal.
- Mantén `compileSdk = release(37) { minorApiLevel = 1 }` y `org.junit.Test` en pruebas unitarias JVM.
- No apliques `org.jetbrains.kotlin.android` (AGP `9.5.0` ya incluye Kotlin integrado).
- No uses `persist.sys.*`, permisos root obligatorios, accesibilidad ni superposiciones (overlays). **Shizuku/Sui sí está autorizado** para el apartado de Game Booster exclusivo de Free Fire en **Android 11+ (API 30+)** (ver `data/shizuku/`).
- Los scripts `.sh` en `android-app/app/src/main/assets/booster/` deben ejecutarse **únicamente vía Shizuku `UserService`** (sin fallback fuera de Shizuku, validando `UID` 2000/0 y lista blanca de paquetes Free Fire), guardar cualquier estado previo bajo `/data/local/tmp/pulsosensi_booster/` y restaurar apps bloqueadas, DND, red, batería/Doze y GameManager automáticamente al salir del juego, apagar o reiniciar.
- Usa licencias permisivas (Apache-2.0 / MIT). Prohibidas dependencias copyleft que obliguen a abrir el código o dar créditos.
- Al añadir `Modifier.padding`, `Icons.*`, `Slider` u otros APIs de Compose, verifica explícitamente todos los imports para evitar errores de compilación en CI.

## 3. Reglas específicas de Rust

- Mantén el toolchain fijado en `android-app/rust-analyzer/rust-toolchain.toml` (`1.101.0` con los 3 targets Android).
- **Nunca** agregues un fallback en Kotlin para sustituir la lógica asignada a Rust.
- Asegúrate de que Gradle (`sourceSets.main.jniLibs`) y `.github/workflows/build-apk.yml` compilen e incluyan `libpulso_video_analyzer.so` para `armeabi-v7a`, `arm64-v8a` y `x86_64`.
- En CI y en pruebas unitarias locales usa `cargo check`, `cargo test` y `cargo clean` (no conservar artefactos en `target/`).
- En `lib.rs` mantén la compatibilidad con `jni = "0.21.1"` (`#[allow(unused_mut)] mut env: JNIEnv` en las funciones que invocan métodos sobre `env`).
- Si modificas métodos `external fun` en `RustVideoBridge.kt`, actualiza el nombre JNI exacto y `proguard-rules.pro` en el mismo cambio.

## 4. Reglas del entorno web, GitHub Actions y commit

- Mantén `src/App.tsx` como un `Hello World` mínimo y asegúrate de que el build y lint web sigan pasando.
- Mantén `.github/workflows/build-apk.yml` compilando únicamente **APK Debug** (`PulsoSensi-Debug-APK`), a menos que el usuario pida volver a habilitar Release.
- No uses `android-actions/setup-android@v3` (paquete `tools` obsoleto).
- Si llegara a existir `commit_message.txt`, mantenlo en español y no lo modifiques salvo petición expresa.

## 5. Verificación y honestidad

- Verifica siempre qué herramientas están realmente disponibles en el entorno antes de afirmar que algo compiló o pasó tests.
- En entornos sin JDK/NDK/Cargo, revisa sintaxis, firmas JNI, imports Kotlin, nombres de recursos y rutas del workflow de forma estática, e indica claramente que la compilación/pruebas Android y Rust deben ejecutarse en GitHub Actions.
