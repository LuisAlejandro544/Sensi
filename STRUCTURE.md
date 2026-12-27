# Estructura del repositorio (`STRUCTURE.md`)

Descripción fiel de la organización actual de archivos y carpetas del proyecto **PulsoSensi**.

```text
.
├── .github/
│   └── workflows/
│       └── build-apk.yml              # CI de GitHub Actions: Rust 1.101.0 + NDK + Gradle 9.9.4 (solo Debug APK)
├── android-app/
│   ├── README.md                      # Notas técnicas específicas del subproyecto Android
│   ├── build.gradle.kts               # Configuración raíz Gradle con alias de plugins
│   ├── settings.gradle.kts            # Repositorios y declaración del módulo :app
│   ├── gradle.properties              # Flags globales de JVM, AndroidX y Compose
│   ├── gradlew / gradlew.bat          # Scripts wrapper de Gradle
│   ├── gradle/
│   │   ├── libs.versions.toml         # Catálogo central de versiones (AGP, Kotlin, Compose, etc.)
│   │   └── wrapper/
│   │       └── gradle-wrapper.properties # Fija Gradle 9.9.4
│   ├── rust-analyzer/                 # Crate nativo Rust 1.101.0 (sin fallback Kotlin)
│   │   ├── rust-toolchain.toml        # Fija Rust 1.101.0 y los 3 targets Android
│   │   ├── Cargo.toml                 # Dependencias: jni 0.21.1, serde 1.0, serde_json 1.0
│   │   └── src/
│   │       ├── lib.rs                 # Exportaciones JNI para RustVideoBridge
│   │       └── tracker.rs             # Núcleo puro en Rust: detección de punto blanco, segmentación y tests
│   └── app/
│       ├── build.gradle.kts           # Configuración :app (compileSdk 37.1, minSdk 24, ABIs, jniLibs)
│       ├── proguard-rules.pro         # Reglas keep para kotlinx.serialization, RustVideoBridge y Shizuku
│       ├── hidden-api-stub/           # Stub compileOnly de android.content.pm.IPackageManager (no entra al APK)
│       │   └── android/content/pm/
│       │       └── IPackageManager.java
│       └── src/
│           ├── main/
│           │   ├── AndroidManifest.xml # ShizukuProvider, monitor FGS, receiver boot/shutdown y queries Free Fire
│           │   ├── aidl/com/pulsosensi/app/data/shizuku/
│           │   │   └── IBoosterUserService.aidl # Interfaz AIDL para Shizuku UserService (destroy = 16777114)
│           │   ├── assets/booster/     # Scripts .sh empaquetados (solo Shizuku UID 2000/0)
│           │   │   ├── diagnostico_ram_cpu.sh
│           │   │   ├── limpiar_cache_sistema.sh
│           │   │   ├── cerrar_apps_fondo.sh     # Cierra y bloquea reapertura temporal
│           │   │   ├── restringir_servicios_meta.sh # Opcional: restringe servicios de sistema de Meta
│           │   │   ├── modo_no_molestar_juego.sh
│           │   │   ├── optimizar_red_juego.sh     # Restrict-background + auto_sync (fallback dumpsys)
│           │   │   ├── energia_sin_ahorro_juego.sh # Ignora ahorro de batería 20% y Doze temporalmente
│           │   │   ├── compilar_juego.sh
│           │   │   ├── modo_juego_rendimiento.sh
│           │   │   ├── restaurar_modo_juego.sh  # Revierte 1° DND, red, batería, GameManager; luego Meta/apps
│           │   │   ├── verificar_restauracion.sh # Solo lectura: comprueba .state pendientes y valores reales
│           │   │   └── diagnostico_ping_red.sh  # Solo lectura: red activa, señal Wi-Fi, ping y pérdida
│           │   ├── java/com/pulsosensi/app/
│           │   │   ├── PulsoSensiApp.kt          # Application: inicialización de contenedor/preferencias
│           │   │   ├── MainActivity.kt           # Entry point Compose con edge-to-edge
│           │   │   ├── data/
│           │   │   │   ├── hardware/
│           │   │   │   │   └── DeviceTelemetryReader.kt # Lectura real de pantalla, RAM, sensores y ABIs
│           │   │   │   ├── storage/
│           │   │   │   │   ├── ErrorReportStore.kt # Guarda último crash y genera reportes copiables
│           │   │   │   │   └── ProfilePreferencesRepository.kt # Persistencia local DataStore + JSON
│           │   │   │   ├── shizuku/
│           │   │   │   │   ├── BoosterLifecycleReceiver.kt # Restauración / marca pendiente en apagado y reinicio
│           │   │   │   │   ├── BoosterScriptManager.kt # Lee assets .sh, enlaza UserService, abre Free Fire y restaura
│           │   │   │   │   ├── BoosterSessionStore.kt # Persistencia síncrona de sesión activa y restauración pendiente
│           │   │   │   │   ├── BoosterUserService.java # Proceso Shizuku (timeout 120s / 240s restaurar) y primer plano
│           │   │   │   │   ├── GameBoosterMonitorService.kt # FGS temporal que detecta salida de Free Fire y restaura
│           │   │   │   │   ├── ShizukuManager.kt # Ciclo de vida del binder, Android 11+, permisos, Sui y Free Fire
│           │   │   │   │   └── ShizukuPackageManager.java # IPackageManager + ShizukuBinderWrapper + grantRuntimePermission exacto
│           │   │   │   └── video/
│           │   │   │       ├── RustVideoBridge.kt # Declaración JNI de libpulso_video_analyzer.so
│           │   │   │       └── VideoFrameAnalyzer.kt # Extracción de frames, rotación real y streaming hacia Rust
│           │   │   ├── domain/
│           │   │   │   ├── engine/
│           │   │   │   │   └── SensitivityEngine.kt # Motor matemático (0–200, botón % y ángulo/curvatura)
│           │   │   │   └── model/
│           │   │   │       ├── BoosterModels.kt  # Catálogo .sh, progreso y reglas puras BoosterPolicy
│           │   │   │       ├── DeviceProfile.kt  # Modelo físico del dispositivo y métricas derivadas
│           │   │   │       ├── ErrorModels.kt    # Modelo ErrorReport y formateador ErrorReportBuilder
│           │   │   │       ├── GameFpsMode.kt    # Enum de FPS (Normal/60/90/120) y VideoAnalysisResult
│           │   │   │       ├── SensitivityModels.kt # Modelos de perfil, calibración (vel/ángulo/curvatura) y resultados
│           │   │   │       ├── ShizukuModels.kt  # Modelos puros y ShizukuStateResolver
│           │   │   │       └── WeaponClass.kt    # Categorías de arma y offsets de sensibilidad/botón
│           │   │   └── ui/
│           │   │       ├── components/
│           │   │       │   ├── CommonComponents.kt   # Tarjetas, headers, métricas y opciones reutilizables
│           │   │       │   ├── DialogsAndSheets.kt   # Diálogo de calibración táctil y hojas auxiliares
│           │   │       │   └── SwipeCalibrationPad.kt # Área interactiva para medir arrastre real en cm/s
│           │   │       ├── navigation/
│           │   │       │   └── AppNavigation.kt  # Rutas multipantalla, TopAppBar, NavigationBar y Snackbar
│           │   │       ├── screens/
│           │   │       │   ├── HomeScreen.kt         # Resumen de hardware, CTA principal y accesos rápidos
│           │   │       │   ├── QuestionnaireScreen.kt # Asistente paso a paso para generar sensibilidad
│           │   │       │   ├── ResultScreen.kt       # Muestra resultados 0–200, botón en % y acciones copiar/guardar
│           │   │       │   ├── DeviceAuditScreen.kt  # Auditoría completa de hardware y calibración táctil
│           │   │       │   ├── ProfilesScreen.kt     # Lista, apertura, copia y borrado de perfiles guardados
│           │   │       │   ├── VideoAnalysisScreen.kt # Selector FPS, video, ROI táctil y salida de Rust
│           │   │       │   ├── ShizukuScreen.kt      # Estado, permiso, diagnóstico y guía de Shizuku/Sui
│           │   │       │   └── SettingsScreen.kt     # Preferencias de app y limpieza de historial
│           │   │       ├── state/
│           │   │       │   └── PulsoSensiViewModel.kt # Estado reactivo UI y formateo de texto exportable
│           │   │       └── theme/
│           │   │           ├── Color.kt          # Paleta oscura Obsidian / Slate / Signal
│           │   │           ├── Theme.kt          # Tema Material 3 personalizado
│           │   │           └── Type.kt           # Tipografía de la app
│           │   └── res/
│           │       ├── drawable/                 # Vectores base del ícono adaptativo
│           │       ├── mipmap-anydpi-v26/        # Ícono adaptativo normal y redondo
│           │       └── values/                   # colors.xml, strings.xml y themes.xml
│           └── test/
│               └── java/com/pulsosensi/app/domain/
│                   ├── BoosterPolicyTest.kt # Pruebas unitarias JUnit 4 de reglas puras del Game Booster
│                   ├── ErrorReportBuilderTest.kt # Pruebas unitarias JUnit 4 de reportes copiables
│                   ├── SensitivityEngineTest.kt  # Pruebas unitarias JUnit 4 del motor de sensibilidad
│                   └── ShizukuStateResolverTest.kt # Pruebas unitarias JUnit 4 del estado Shizuku/Sui
├── src/                                          # Vista web mínima ("Hello World") para entorno web
│   ├── App.tsx
│   ├── index.css
│   └── main.tsx
├── index.html                                    # HTML raíz de la vista web mínima
├── metadata.json                                 # Metadatos del entorno web
├── package.json                                  # Dependencias y scripts de la vista web mínima
├── tsconfig.json                                 # Configuración TypeScript web
├── vite.config.ts                                # Configuración Vite web
├── README.md                                     # Presentación y guía de compilación/uso
├── ROADMAP.md                                    # Hitos completados y evolución futura
├── STRUCTURE.md                                  # Este archivo
├── AI_CONTEXT.md                                 # Contexto técnico compacto para IAs
├── AGENTS.md                                     # Reglas obligatorias de desarrollo y CI
└── README_AI.md                                  # Guía rápida de relevo para asistentes de IA
```

## Notas clave de arquitectura

- **Separación estricta**: la vista web (`src/`) no implementa lógica Android; todo el producto real vive en `android-app/`.
- **Binarios nativos generados en CI**: `android-app/app/src/main/jniLibs/<abi>/libpulso_video_analyzer.so` se genera durante el workflow con `cargo-ndk` para `armeabi-v7a`, `arm64-v8a` y `x86_64`, y Gradle lo empaqueta gracias a `sourceSets.main.jniLibs.srcDirs("src/main/jniLibs")`.
- **Sin fallback en Kotlin**: `RustVideoBridge` carga la librería nativa directamente; el análisis de fotogramas y estadísticas residen únicamente en `android-app/rust-analyzer/src/`.
