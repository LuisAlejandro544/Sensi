//! Puente JNI entre Kotlin (`RustVideoBridge`) y el motor nativo de análisis en Rust.
//! Expone creación de sesión, procesamiento incremental de fotogramas RGBA y cierre
//! con resumen estadístico en JSON.

mod tracker;

use jni::objects::{JByteArray, JClass};
use jni::sys::{jfloat, jint, jlong, jstring};
use jni::JNIEnv;
use tracker::AnalyzerSession;

/// Crea una nueva sesión de análisis en memoria nativa y devuelve su puntero opaco.
#[no_mangle]
pub extern "system" fn Java_com_pulsosensi_app_data_video_RustVideoBridge_nativeCreateSession(
    _env: JNIEnv,
    _class: JClass,
    roi_center_x_norm: jfloat,
    roi_center_y_norm: jfloat,
    roi_radius_norm: jfloat,
    game_fps_target: jint,
    effective_ppi: jfloat,
    original_screen_width_px: jfloat,
) -> jlong {
    let session = Box::new(AnalyzerSession::new(
        roi_center_x_norm,
        roi_center_y_norm,
        roi_radius_norm,
        game_fps_target.max(24) as u32,
        effective_ppi,
        original_screen_width_px,
    ));
    Box::into_raw(session) as jlong
}

/// Envía un fotograma RGBA8888 desde Kotlin hacia Rust para detectar el punto táctil.
#[no_mangle]
pub extern "system" fn Java_com_pulsosensi_app_data_video_RustVideoBridge_nativePushFrame(
    #[allow(unused_mut)] mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    width: jint,
    height: jint,
    rgba_bytes: JByteArray,
    timestamp_ms: jlong,
) -> jint {
    if handle == 0 || width <= 0 || height <= 0 {
        return 0;
    }

    let bytes = match env.convert_byte_array(rgba_bytes) {
        Ok(data) => data,
        Err(_) => return 0,
    };

    // SAFETY: el handle proviene de nativeCreateSession y solo se libera en nativeDestroySession.
    let session = unsafe { &mut *(handle as *mut AnalyzerSession) };
    let detected = session.push_frame_rgba(width as usize, height as usize, &bytes, timestamp_ms);
    if detected { 1 } else { 0 }
}

/// Finaliza el análisis y devuelve el resumen en JSON serializado con serde_json.
#[no_mangle]
pub extern "system" fn Java_com_pulsosensi_app_data_video_RustVideoBridge_nativeFinalizeSession(
    #[allow(unused_mut)] mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    last_frame_width_px: jfloat,
) -> jstring {
    let fallback_json = r#"{"processed_frames":0,"dot_detections":0,"flick_count":0,"game_fps_target":60,"effective_ppi":320.0,"median_speed_cm_per_sec":0.0,"median_distance_cm":0.0,"median_duration_ms":0.0,"median_lift_angle_deg":0.0,"median_curvature_ratio":1.0,"flick_style":"Sin datos","confidence":"Baja","status_message":"Sesión nativa inválida."}"#;

    let payload = if handle == 0 {
        fallback_json.to_string()
    } else {
        // SAFETY: handle válido hasta llamar a nativeDestroySession.
        let session = unsafe { &*(handle as *const AnalyzerSession) };
        let summary = session.finalize(last_frame_width_px);
        serde_json::to_string(&summary).unwrap_or_else(|_| fallback_json.to_string())
    };

    env.new_string(payload)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Libera de forma segura la memoria nativa asociada a la sesión.
#[no_mangle]
pub extern "system" fn Java_com_pulsosensi_app_data_video_RustVideoBridge_nativeDestroySession(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        // SAFETY: se transfiere la propiedad de vuelta a Box para liberar exactamente una vez.
        unsafe {
            drop(Box::from_raw(handle as *mut AnalyzerSession));
        }
    }
}
