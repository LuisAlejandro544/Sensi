package com.pulsosensi.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Categorías de armas soportadas por el motor de calibración.
 * Cada clase define multiplicadores propios basados en su distancia de combate
 * y la velocidad de arrastre (flick vs rastreo sostenido) requerida.
 */
@Serializable
enum class WeaponClass(
    val displayName: String,
    val shortLabel: String,
    val rangeTag: String,
    val description: String,
    val generalMultiplier: Float,
    val redDotMultiplier: Float,
    val scope2xMultiplier: Float,
    val scope4xMultiplier: Float,
    val sniperMultiplier: Float,
    val freeLookMultiplier: Float,
    val fireButtonScaleOffset: Float
) {
    SHOTGUN(
        displayName = "Escopetas",
        shortLabel = "Escopeta",
        rangeTag = "Corta distancia",
        description = "Giro rápido (flick) y levantamiento explosivo para duelos cuerpo a cuerpo.",
        generalMultiplier = 1.07f,
        redDotMultiplier = 1.04f,
        scope2xMultiplier = 0.96f,
        scope4xMultiplier = 0.91f,
        sniperMultiplier = 0.88f,
        freeLookMultiplier = 1.05f,
        fireButtonScaleOffset = -0.05f
    ),
    SMG(
        displayName = "Subfusiles (SMG)",
        shortLabel = "SMG",
        rangeTag = "Corta - Media",
        description = "Rastreo ágil y continuo sobre objetivos en movimiento lateral rápido.",
        generalMultiplier = 1.04f,
        redDotMultiplier = 1.03f,
        scope2xMultiplier = 1.00f,
        scope4xMultiplier = 0.95f,
        sniperMultiplier = 0.90f,
        freeLookMultiplier = 1.02f,
        fireButtonScaleOffset = -0.02f
    ),
    ASSAULT_RIFLE(
        displayName = "Rifles de Asalto (AR)",
        shortLabel = "AR",
        rangeTag = "Media distancia",
        description = "Equilibrio entre control de retroceso vertical y estabilidad en mira.",
        generalMultiplier = 1.00f,
        redDotMultiplier = 1.00f,
        scope2xMultiplier = 1.02f,
        scope4xMultiplier = 1.00f,
        sniperMultiplier = 0.96f,
        freeLookMultiplier = 1.00f,
        fireButtonScaleOffset = 0.00f
    ),
    MARKSMAN(
        displayName = "Tirador (DMR)",
        shortLabel = "DMR",
        rangeTag = "Media - Larga",
        description = "Menor vibración para tiros consecutivos precisos con mira x2 y x4.",
        generalMultiplier = 0.95f,
        redDotMultiplier = 0.95f,
        scope2xMultiplier = 0.98f,
        scope4xMultiplier = 0.99f,
        sniperMultiplier = 1.02f,
        freeLookMultiplier = 0.96f,
        fireButtonScaleOffset = -0.02f
    ),
    SNIPER(
        displayName = "Francotirador (Sniper)",
        shortLabel = "Sniper",
        rangeTag = "Larga distancia",
        description = "Micro-ajuste fino en mira telescópica sin pasarse del objetivo.",
        generalMultiplier = 0.91f,
        redDotMultiplier = 0.91f,
        scope2xMultiplier = 0.93f,
        scope4xMultiplier = 0.95f,
        sniperMultiplier = 1.05f,
        freeLookMultiplier = 0.93f,
        fireButtonScaleOffset = 0.03f
    ),
    PISTOL(
        displayName = "Pistolas",
        shortLabel = "Pistola",
        rangeTag = "Secundaria",
        description = "Respuesta ligera para cambios de arma rápidos y combates cercanos.",
        generalMultiplier = 1.03f,
        redDotMultiplier = 1.01f,
        scope2xMultiplier = 0.97f,
        scope4xMultiplier = 0.92f,
        sniperMultiplier = 0.90f,
        freeLookMultiplier = 1.01f,
        fireButtonScaleOffset = 0.01f
    )
}
