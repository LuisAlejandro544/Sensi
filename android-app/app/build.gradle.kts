// Configuración del módulo principal :app para PulsoSensi.
// Usa AGP 9.5.0 con soporte nativo de Kotlin 2.5.0, Jetpack Compose BOM 2026.12.00
// y empaquetado universal compatible con arquitecturas de 32 bits (armeabi-v7a)
// y 64 bits (arm64-v8a, x86_64) listo para distribuir en tiendas de APK de terceros.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.pulsosensi.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.pulsosensi.app"
        // minSdk 24 (Android 7.0) mantiene compatibilidad con teléfonos antiguos y de gama baja
        // sin perder acceso a Display.Mode, DisplayMetrics, smallestScreenWidthDp, SensorManager
        // ni ViewConfiguration. Las APIs de Android 11+ (WindowMetrics) se protegen con checks SDK.
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"

        // Soporte explícito para procesadores de 32 bits (armeabi-v7a) y 64 bits (arm64-v8a, x86_64).
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64")
        }

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDirs("src/main/jniLibs")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // Base AndroidX y Compose
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material.icons.extended)

    // Navegación multipantalla
    implementation(libs.androidx.navigation.compose)

    // Concurrencia y persistencia local
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)

    // Herramientas de depuración y vistas previas
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Pruebas unitarias locales (JVM, no se incluyen en el APK final)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
