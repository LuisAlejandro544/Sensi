# Reglas ProGuard / R8 para conservar las clases serializables de kotlinx.serialization
# y evitar que la minificación rompa el almacenamiento local de perfiles en DataStore.

-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.pulsosensi.app.domain.model.**$$serializer { *; }
-keepclassmembers class com.pulsosensi.app.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.pulsosensi.app.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Conservar puente JNI nativo hacia Rust (libpulso_video_analyzer.so).
-keep class com.pulsosensi.app.data.video.RustVideoBridge {
    public static native <methods>;
    native <methods>;
    *;
}

# Conservar clases e interfaces Binder de Shizuku, Sui y HiddenApiBypass.
-keep class rikka.shizuku.** { *; }
-keep class rikka.sui.** { *; }
-keep class moe.shizuku.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }
-keep class com.pulsosensi.app.data.shizuku.ShizukuPackageManager { *; }
-keep class com.pulsosensi.app.data.shizuku.BoosterUserService { *; }
-keep class com.pulsosensi.app.data.shizuku.IBoosterUserService** { *; }
