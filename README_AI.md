# README_AI — Guía rápida de relevo para asistentes de IA

Este documento resume cómo retomar **PulsoSensi** en menos de 1 minuto sin perder contexto ni romper el flujo del usuario.

## 1. Qué leer primero (en orden)

1. `AI_CONTEXT.md` — versiones exactas, decisiones, bugs resueltos y restricciones.
2. `AGENTS.md` — reglas obligatorias de código, Rust, Android, licencias y UI.
3. `STRUCTURE.md` — mapa real del repositorio para abrir solo los archivos necesarios.
4. `ROADMAP.md` — qué ya está hecho y qué sigue pendiente.

## 2. Perfil de trabajo del usuario

- **Trabaja desde un teléfono (sin PC)**: toda compilación Android + Rust ocurre en GitHub Actions (`.github/workflows/build-apk.yml`) y entrega un único artefacto **`PulsoSensi-Debug-APK`**.
- **Objetivo de distribución**: APK para tiendas de terceros (Uptodown, etc.).
- **Estilo de respuesta**: directo, en español claro y honesto sobre qué se verificó localmente y qué requiere ejecutarse en GitHub Actions.

## 3. Estado actual al cierre de esta documentación

- La vista web raíz (`src/App.tsx`) es un `Hello World` mínimo validado.
- La app Android (`android-app/`) compila con Kotlin `2.5.0`, Gradle `9.9.4`, AGP `9.5.0`, Compose BOM `2026.12.00` y `compileSdk 37.1` (`minSdk 24`).
- El generador de sensibilidad trabaja en escala `0–200`, con botón de disparo en **porcentaje (`%`)**, modos **Con DPI / Sin DPI**, compensación de equipos modestos y calibración táctil directa.
- El módulo nativo **Rust `1.101.0`** (`android-app/rust-analyzer/`) está conectado por JNI (`RustVideoBridge` → `libpulso_video_analyzer.so`) a `VideoAnalysisScreen`, con selección obligatoria de FPS jugados (`Normal ~30`, `Alto ~60`, `Alto ~90`, `Alto ~120`), detección de rotación/orientación real del video (`VideoFrameAnalyzer`), aceptación de tirones muy inclinados desde `12°` y compensación de ángulo/curvatura integrada en `SensitivityEngine`.
- El apartado **Shizuku y Game Booster (Android 11+)** usa `ShizukuProvider` (`13.1.5`), `ShizukuPackageManager.java` (stub `compileOnly`), `BoosterUserService` AIDL (`destroy() = 16777114`, `debuggable(false)`, espera `20s`, timeout `120s` general / `240s` restauración; se corrigió un `isRestoreScript` duplicado), 12 scripts `.sh` en `assets/booster/` exclusivos de Shizuku (8 de activación base + `restringir_servicios_meta.sh` opcional/opt-in sin `pm disable-user` + `restaurar_modo_juego.sh` + 2 diagnósticos de solo lectura: `verificar_restauracion.sh` y `diagnostico_ping_red.sh`), barra de progreso en vivo (reiniciada al restaurar), reporte copiable de errores (`ErrorDetailDialog` + `ErrorReportStore`), botón **«Abrir Free Fire»** y restauración automática prioritaria (1° No Molestar, red, batería y GameManager; luego servicios de Meta y apps bloqueadas) al salir (`GameBoosterMonitorService`), apagar o reiniciar (`BoosterLifecycleReceiver`).
- El workflow de GitHub Actions incluye `cargo check`, `cargo test`, `cargo ndk` (32 y 64 bits) y `cargo clean` antes de ejecutar `./gradlew testDebugUnitTest` y `./gradlew assembleDebug`.

## 4. Prompt sugerido para iniciar una nueva sesión de IA

```text
Trabajas en PulsoSensi (app Android Kotlin + Compose + motor nativo Rust 1.101.0 compilada en GitHub Actions, sin PC).
Antes de cambiar nada, lee AI_CONTEXT.md, AGENTS.md y STRUCTURE.md.
Respeta: solo APK Debug en CI, sin fallback Kotlin para Rust, soporte 32/64 bits (armeabi-v7a, arm64-v8a, x86_64), sin persist.sys.*, sin marcas registradas en archivos, sin dependencias copyleft y sin cambiar el diseño ni la lógica que no te pida.
Tarea: [escribe aquí lo que quieres agregar o corregir].
```

## 5. Checklist antes de terminar cualquier cambio

- [ ] No se tocó `src/App.tsx` (sigue siendo `Hello World`).
- [ ] Todos los imports y firmas entre Kotlin, JNI y Rust coinciden.
- [ ] Si se tocó Rust, el workflow sigue ejecutando `cargo check`, `cargo test`, `cargo ndk` (3 ABIs) y `cargo clean`.
- [ ] Si se cambió estructura o hitos, se actualizaron `STRUCTURE.md` / `ROADMAP.md` según corresponda.
- [ ] Se ejecutaron `compile_applet` y `lint_applet` para la parte web antes de responder.
