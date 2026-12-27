// Archivo Gradle raíz: declara los plugins compartidos con apply false
// para que el módulo :app los active de forma limpia usando AGP 9.5.0 + Kotlin 2.5.0.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
