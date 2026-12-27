//! Núcleo puro en Rust para detectar el punto blanco circular de la opción
//! "Mostrar toques" de Android dentro de una región de interés (ROI) de un
//! fotograma RGBA, segmentar levantamientos reales hacia arriba y devolver
//! métricas estadísticas robustas (mediana en cm/s, distancia, duración, ángulo).
//!
//! No contiene dependencias de Android/JNI para poder probarse con `cargo test`
//! y validarse con `cargo check`.

use serde::Serialize;

/// Muestra de centroide detectada en un fotograma concreto.
#[derive(Debug, Clone, Copy)]
pub struct TouchPoint {
    pub x: f32,
    pub y: f32,
    pub timestamp_ms: i64,
}

/// Métricas físicas de un único levantamiento detectado.
#[derive(Debug, Clone, Serialize)]
pub struct FlickMetrics {
    pub start_x: f32,
    pub start_y: f32,
    pub end_x: f32,
    pub end_y: f32,
    pub distance_cm: f32,
    pub duration_ms: f32,
    pub speed_cm_per_sec: f32,
    pub lift_angle_deg: f32,
    pub curvature_ratio: f32,
}

/// Resumen devuelto hacia Kotlin en JSON tras cerrar la sesión de análisis.
#[derive(Debug, Clone, Serialize)]
pub struct AnalysisSummary {
    pub processed_frames: usize,
    pub dot_detections: usize,
    pub flick_count: usize,
    pub game_fps_target: u32,
    pub effective_ppi: f32,
    pub median_speed_cm_per_sec: f32,
    pub median_distance_cm: f32,
    pub median_duration_ms: f32,
    pub median_lift_angle_deg: f32,
    pub median_curvature_ratio: f32,
    pub flick_style: String,
    pub confidence: String,
    pub status_message: String,
}

/// Estado incremental de análisis para procesar un video fotograma a fotograma
/// sin cargar todo el clip en memoria RAM.
pub struct AnalyzerSession {
    pub roi_center_x_norm: f32,
    pub roi_center_y_norm: f32,
    pub roi_radius_norm: f32,
    pub game_fps_target: u32,
    pub effective_ppi: f32,
    pub original_screen_width_px: f32,
    pub processed_frames: usize,
    pub dot_detections: usize,
    points: Vec<TouchPoint>,
}

impl AnalyzerSession {
    pub fn new(
        roi_center_x_norm: f32,
        roi_center_y_norm: f32,
        roi_radius_norm: f32,
        game_fps_target: u32,
        effective_ppi: f32,
        original_screen_width_px: f32,
    ) -> Self {
        Self {
            roi_center_x_norm: roi_center_x_norm.clamp(0.05, 0.95),
            roi_center_y_norm: roi_center_y_norm.clamp(0.05, 0.95),
            roi_radius_norm: roi_radius_norm.clamp(0.06, 0.45),
            game_fps_target: game_fps_target.clamp(24, 144),
            effective_ppi: effective_ppi.clamp(120.0, 720.0),
            original_screen_width_px: original_screen_width_px.max(320.0),
            processed_frames: 0,
            dot_detections: 0,
            points: Vec::with_capacity(256),
        }
    }

    /// Analiza un fotograma RGBA8888 y registra el centroide si se detecta un
    /// círculo blanco translúcido compatible con "Mostrar toques" en la ROI.
    pub fn push_frame_rgba(&mut self, width: usize, height: usize, rgba: &[u8], timestamp_ms: i64) -> bool {
        if width < 16 || height < 16 || rgba.len() < width * height * 4 {
            return false;
        }
        self.processed_frames += 1;

        if let Some((cx, cy)) = detect_touch_dot_in_roi(
            width,
            height,
            rgba,
            self.roi_center_x_norm,
            self.roi_center_y_norm,
            self.roi_radius_norm,
        ) {
            self.dot_detections += 1;
            self.points.push(TouchPoint {
                x: cx,
                y: cy,
                timestamp_ms,
            });
            true
        } else {
            false
        }
    }

    /// Agrega directamente un punto de toque detectado (útil en pruebas unitarias).
    #[cfg(test)]
    pub fn push_test_point(&mut self, x: f32, y: f32, timestamp_ms: i64) {
        self.processed_frames += 1;
        self.dot_detections += 1;
        self.points.push(TouchPoint { x, y, timestamp_ms });
    }

    /// Segmenta los puntos consecutivos en levantamientos verticales reales y
    /// devuelve estadísticas robustas basadas en la mediana.
    pub fn finalize(&self, last_frame_width_px: f32) -> AnalysisSummary {
        let scale_to_device = if last_frame_width_px > 1.0 {
            self.original_screen_width_px / last_frame_width_px
        } else {
            1.0
        };

        // Intervalo máximo tolerable entre muestras del mismo levantamiento según FPS del juego.
        let max_gap_ms: i64 = match self.game_fps_target {
            0..=35 => 140,
            36..=70 => 95,
            _ => 75,
        };

        let mut segments: Vec<Vec<TouchPoint>> = Vec::new();
        let mut current: Vec<TouchPoint> = Vec::new();

        for p in &self.points {
            if let Some(prev) = current.last() {
                let dt = p.timestamp_ms - prev.timestamp_ms;
                if dt < 0 || dt > max_gap_ms {
                    if current.len() >= 2 {
                        segments.push(std::mem::take(&mut current));
                    } else {
                        current.clear();
                    }
                }
            }
            current.push(*p);
        }
        if current.len() >= 2 {
            segments.push(current);
        }

        let mut flicks: Vec<FlickMetrics> = Vec::new();

        for seg in segments {
            let first = seg.first().copied().unwrap();
            let last = seg.last().copied().unwrap();
            let duration_ms = (last.timestamp_ms - first.timestamp_ms) as f32;
            if !(30.0..=900.0).contains(&duration_ms) {
                continue;
            }

            // En coordenadas de pantalla, levantar mira hacia arriba significa dy < 0.
            let dx_px = (last.x - first.x) * scale_to_device;
            let dy_px = (first.y - last.y) * scale_to_device;
            if dy_px <= 12.0 {
                continue;
            }

            let mut total_path_px = 0.0f32;
            for pair in seg.windows(2) {
                let step_dx = (pair[1].x - pair[0].x) * scale_to_device;
                let step_dy = (pair[1].y - pair[0].y) * scale_to_device;
                total_path_px += (step_dx * step_dx + step_dy * step_dy).sqrt();
            }
            let straight_px = (dx_px * dx_px + dy_px * dy_px).sqrt().max(1.0);
            let distance_cm = (total_path_px / self.effective_ppi) * 2.54;
            if !(0.35..=14.0).contains(&distance_cm) {
                continue;
            }

            let speed_cm_per_sec = (distance_cm / (duration_ms / 1000.0)).clamp(4.0, 65.0);
            let lift_angle_deg = dy_px.atan2(dx_px.abs().max(0.01)).to_degrees();
            let curvature_ratio = (total_path_px / straight_px).clamp(1.0, 2.5);

            // Descarta deslizamientos casi horizontales (< 12°), pero conserva tirones
            // muy inclinados ("chuecos") y arrastres en J con tramo lateral pronunciado.
            if lift_angle_deg < 12.0 {
                continue;
            }

            flicks.push(FlickMetrics {
                start_x: first.x,
                start_y: first.y,
                end_x: last.x,
                end_y: last.y,
                distance_cm,
                duration_ms,
                speed_cm_per_sec,
                lift_angle_deg,
                curvature_ratio,
            });
        }

        if flicks.is_empty() {
            return AnalysisSummary {
                processed_frames: self.processed_frames,
                dot_detections: self.dot_detections,
                flick_count: 0,
                game_fps_target: self.game_fps_target,
                effective_ppi: self.effective_ppi,
                median_speed_cm_per_sec: 0.0,
                median_distance_cm: 0.0,
                median_duration_ms: 0.0,
                median_lift_angle_deg: 0.0,
                median_curvature_ratio: 1.0,
                flick_style: "Sin datos".to_string(),
                confidence: "Baja".to_string(),
                status_message: "No se detectaron levantamientos claros. Verifica que \"Mostrar toques\" estuviera activo y que el círculo cubra tu botón de disparo.".to_string(),
            };
        }

        let med_speed = median(&flicks.iter().map(|f| f.speed_cm_per_sec).collect::<Vec<_>>());
        let med_dist = median(&flicks.iter().map(|f| f.distance_cm).collect::<Vec<_>>());
        let med_dur = median(&flicks.iter().map(|f| f.duration_ms).collect::<Vec<_>>());
        let med_angle = median(&flicks.iter().map(|f| f.lift_angle_deg).collect::<Vec<_>>());
        let med_curve = median(&flicks.iter().map(|f| f.curvature_ratio).collect::<Vec<_>>());

        let flick_style = if med_curve >= 1.15 {
            "Arrastre en J / curvo"
        } else if med_angle >= 70.0 {
            "Tirón vertical recto"
        } else if med_angle >= 35.0 {
            "Arrastre diagonal"
        } else {
            "Arrastre muy inclinado (chueco)"
        }
        .to_string();

        let confidence = match flicks.len() {
            0..=1 => "Baja",
            2..=4 => "Media",
            _ => "Alta",
        }
        .to_string();

        let status_message = if med_angle < 35.0 || med_curve >= 1.15 {
            format!(
                "Se analizaron {} levantamiento(s) reales a ~{} FPS ({}). Al aplicar se compensará tu ángulo/curvatura.",
                flicks.len(),
                self.game_fps_target,
                flick_style
            )
        } else {
            format!(
                "Se analizaron {} levantamiento(s) reales a ~{} FPS ({}).",
                flicks.len(),
                self.game_fps_target,
                flick_style
            )
        };

        AnalysisSummary {
            processed_frames: self.processed_frames,
            dot_detections: self.dot_detections,
            flick_count: flicks.len(),
            game_fps_target: self.game_fps_target,
            effective_ppi: self.effective_ppi,
            median_speed_cm_per_sec: med_speed,
            median_distance_cm: med_dist,
            median_duration_ms: med_dur,
            median_lift_angle_deg: med_angle,
            median_curvature_ratio: med_curve,
            flick_style,
            confidence,
            status_message,
        }
    }
}

/// Busca el centroide del círculo blanco de baja saturación típico de
/// "Mostrar toques" de Android dentro de la ROI elegida por el usuario.
fn detect_touch_dot_in_roi(
    width: usize,
    height: usize,
    rgba: &[u8],
    cx_norm: f32,
    cy_norm: f32,
    radius_norm: f32,
) -> Option<(f32, f32)> {
    let min_dim = width.min(height) as f32;
    let cx = cx_norm * width as f32;
    let cy = cy_norm * height as f32;
    let radius = (radius_norm * min_dim).max(16.0);
    let radius_sq = radius * radius;

    let x0 = (cx - radius).floor().max(1.0) as usize;
    let x1 = (cx + radius).ceil().min((width - 2) as f32) as usize;
    let y0 = (cy - radius).floor().max(1.0) as usize;
    let y1 = (cy + radius).ceil().min((height - 2) as f32) as usize;

    // Agrupa píxeles blancos neutros (alta luminancia, baja saturación cromática)
    // y exige contraste respecto al anillo exterior para reducir falsos positivos.
    let mut sum_x = 0.0f64;
    let mut sum_y = 0.0f64;
    let mut sum_w = 0.0f64;
    let mut count = 0usize;

    for y in y0..=y1 {
        let dy = y as f32 - cy;
        for x in x0..=x1 {
            let dx = x as f32 - cx;
            if dx * dx + dy * dy > radius_sq {
                continue;
            }
            let idx = (y * width + x) * 4;
            let r = rgba[idx] as f32;
            let g = rgba[idx + 1] as f32;
            let b = rgba[idx + 2] as f32;

            let max_c = r.max(g).max(b);
            let min_c = r.min(g).min(b);
            let chroma = max_c - min_c;
            let luma = 0.299 * r + 0.587 * g + 0.114 * b;

            if luma >= 212.0 && chroma <= 34.0 {
                // Comprueba contraste local en una cruz de 4 px para descartar fondos blancos planos.
                let ring_luma = sample_local_ring_luma(width, height, rgba, x, y, 6);
                if luma - ring_luma >= 26.0 {
                    let weight = (luma - ring_luma) as f64;
                    sum_x += x as f64 * weight;
                    sum_y += y as f64 * weight;
                    sum_w += weight;
                    count += 1;
                }
            }
        }
    }

    // Tamaño razonable del punto en fotograma reescalado (~360px ancho).
    if (6..=420).contains(&count) && sum_w > 0.0 {
        Some(((sum_x / sum_w) as f32, (sum_y / sum_w) as f32))
    } else {
        None
    }
}

fn sample_local_ring_luma(width: usize, height: usize, rgba: &[u8], x: usize, y: usize, dist: usize) -> f32 {
    let offsets = [
        (x.saturating_sub(dist), y),
        ((x + dist).min(width - 1), y),
        (x, y.saturating_sub(dist)),
        (x, (y + dist).min(height - 1)),
    ];
    let mut total = 0.0f32;
    for (ox, oy) in offsets {
        let idx = (oy * width + ox) * 4;
        total += 0.299 * rgba[idx] as f32 + 0.587 * rgba[idx + 1] as f32 + 0.114 * rgba[idx + 2] as f32;
    }
    total / 4.0
}

fn median(values: &[f32]) -> f32 {
    if values.is_empty() {
        return 0.0;
    }
    let mut sorted = values.to_vec();
    sorted.sort_by(|a, b| a.partial_cmp(b).unwrap_or(std::cmp::Ordering::Equal));
    let mid = sorted.len() / 2;
    if sorted.len() % 2 == 0 {
        (sorted[mid - 1] + sorted[mid]) / 2.0
    } else {
        sorted[mid]
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn paint_dot(buf: &mut [u8], width: usize, height: usize, cx: usize, cy: usize, r: usize) {
        for y in cy.saturating_sub(r)..=(cy + r).min(height - 1) {
            for x in cx.saturating_sub(r)..=(cx + r).min(width - 1) {
                let dx = x as i32 - cx as i32;
                let dy = y as i32 - cy as i32;
                if dx * dx + dy * dy <= (r * r) as i32 {
                    let idx = (y * width + x) * 4;
                    buf[idx] = 248;
                    buf[idx + 1] = 248;
                    buf[idx + 2] = 248;
                    buf[idx + 3] = 255;
                }
            }
        }
    }

    #[test]
    fn detects_white_dot_on_dark_background() {
        let w = 160usize;
        let h = 90usize;
        let mut frame = vec![35u8; w * h * 4];
        paint_dot(&mut frame, w, h, 125, 62, 4);

        let mut session = AnalyzerSession::new(0.78, 0.68, 0.35, 60, 395.0, 1600.0);
        let found = session.push_frame_rgba(w, h, &frame, 16);
        assert!(found);
        assert_eq!(session.dot_detections, 1);
    }

    #[test]
    fn ignores_flat_white_background() {
        let w = 160usize;
        let h = 90usize;
        let frame = vec![245u8; w * h * 4];

        let mut session = AnalyzerSession::new(0.78, 0.68, 0.35, 60, 395.0, 1600.0);
        assert!(!session.push_frame_rgba(w, h, &frame, 16));
    }

    #[test]
    fn segments_upward_flick_and_computes_median_speed() {
        let mut session = AnalyzerSession::new(0.8, 0.7, 0.3, 60, 320.0, 1600.0);
        // Tirón vertical realista de y=220 hacia y=120 en 160 ms
        session.push_test_point(250.0, 220.0, 0);
        session.push_test_point(251.0, 195.0, 40);
        session.push_test_point(253.0, 170.0, 80);
        session.push_test_point(254.0, 145.0, 120);
        session.push_test_point(255.0, 120.0, 160);

        let summary = session.finalize(360.0);
        assert_eq!(summary.flick_count, 1);
        assert!(summary.median_speed_cm_per_sec > 5.0);
        assert!(summary.median_lift_angle_deg > 70.0);
    }

    #[test]
    fn accepts_steep_diagonal_flick_instead_of_discarding_it() {
        let mut session = AnalyzerSession::new(0.8, 0.7, 0.35, 60, 320.0, 1600.0);
        // Arrastre muy inclinado (~20°): avanza más en X que en Y, pero sí levanta mira.
        session.push_test_point(180.0, 200.0, 0);
        session.push_test_point(210.0, 189.0, 40);
        session.push_test_point(240.0, 178.0, 80);
        session.push_test_point(270.0, 167.0, 120);

        let summary = session.finalize(360.0);
        assert_eq!(summary.flick_count, 1);
        assert!(summary.median_lift_angle_deg >= 12.0 && summary.median_lift_angle_deg < 35.0);
        assert_eq!(summary.flick_style, "Arrastre muy inclinado (chueco)");
    }

    #[test]
    fn detects_j_curve_flick_style() {
        let mut session = AnalyzerSession::new(0.8, 0.7, 0.35, 60, 320.0, 1600.0);
        // Trayectoria en J: primero baja/curva lateral y luego sube recto.
        session.push_test_point(200.0, 210.0, 0);
        session.push_test_point(235.0, 218.0, 35);
        session.push_test_point(255.0, 185.0, 70);
        session.push_test_point(258.0, 145.0, 110);
        session.push_test_point(256.0, 110.0, 150);

        let summary = session.finalize(360.0);
        assert_eq!(summary.flick_count, 1);
        assert!(summary.median_curvature_ratio >= 1.15);
        assert_eq!(summary.flick_style, "Arrastre en J / curvo");
    }
}
