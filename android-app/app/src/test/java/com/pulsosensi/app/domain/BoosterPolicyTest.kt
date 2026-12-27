package com.pulsosensi.app.domain

import com.pulsosensi.app.domain.model.BoosterPolicy
import com.pulsosensi.app.domain.model.BoosterScriptId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias JVM para validar las reglas puras del Game Booster
 * (lista blanca de paquetes, downscale, parseo de salida AIDL y detección de salida).
 */
class BoosterPolicyTest {

    @Test
    fun allowsOnlyFreeFirePackages() {
        assertTrue(BoosterPolicy.isAllowedPackage("com.dts.freefireth"))
        assertTrue(BoosterPolicy.isAllowedPackage("com.dts.freefiremax"))
        assertFalse(BoosterPolicy.isAllowedPackage("com.android.settings"))
        assertFalse(BoosterPolicy.isAllowedPackage(""))
        assertFalse(BoosterPolicy.isAllowedPackage(null))
    }

    @Test
    fun sanitizesDownscaleValuesSafely() {
        assertEquals("0.75", BoosterPolicy.sanitizeDownscale("0.75"))
        assertEquals("1.0", BoosterPolicy.sanitizeDownscale("1.0"))
        assertEquals("0.85", BoosterPolicy.sanitizeDownscale("0.10"))
        assertEquals("0.85", BoosterPolicy.sanitizeDownscale("rm -rf /"))
        assertEquals("0.85", BoosterPolicy.sanitizeDownscale(null))
    }

    @Test
    fun parsesUserServiceExitCodeAndOutput() {
        val ok = BoosterPolicy.parseServiceResult(
            BoosterScriptId.CERRAR_APPS_FONDO,
            "0|Apps de usuario detenidas en segundo plano: 4"
        )
        assertTrue(ok.succeeded)
        assertEquals(0, ok.exitCode)
        assertEquals("Apps de usuario detenidas en segundo plano: 4", ok.output)

        val blocked = BoosterPolicy.parseServiceResult(
            BoosterScriptId.DIAGNOSTICO_RAM_CPU,
            "126|Bloqueado: solo se permite ejecutar scripts mediante Shizuku."
        )
        assertFalse(blocked.succeeded)
        assertEquals(126, blocked.exitCode)
    }

    @Test
    fun extractsForegroundPackageFromDumpsys() {
        val sample = """
            mFocusedApp=ActivityRecord{123 u0 com.dts.freefireth/.FFMainActivity t42}
            topResumedActivity=ActivityRecord{456 u0 com.dts.freefiremax/.FFMainActivity t43}
        """.trimIndent()
        assertEquals("com.dts.freefiremax", BoosterPolicy.extractForegroundPackage(sample))
        assertNull(BoosterPolicy.extractForegroundPackage("sin actividad"))
    }

    @Test
    fun detectsGameExitOnlyAfterConsecutiveMissedChecks() {
        assertFalse(BoosterPolicy.shouldDeactivateForForeground("com.dts.freefireth", "com.dts.freefireth", 3))
        assertFalse(BoosterPolicy.shouldDeactivateForForeground("com.dts.freefireth", null, 3))
        assertFalse(BoosterPolicy.shouldDeactivateForForeground("com.dts.freefireth", "com.android.launcher", 1))
        assertTrue(BoosterPolicy.shouldDeactivateForForeground("com.dts.freefireth", "com.android.launcher", 2))
    }

    @Test
    fun activationSequenceContainsAllEightScriptsAndExcludesRestore() {
        val sequence = BoosterPolicy.ACTIVATION_SEQUENCE
        assertEquals(8, sequence.size)
        assertTrue(sequence.contains(BoosterScriptId.LIMPIAR_CACHE_SISTEMA))
        assertTrue(sequence.contains(BoosterScriptId.CERRAR_APPS_FONDO))
        assertTrue(sequence.contains(BoosterScriptId.MODO_NO_MOLESTAR_JUEGO))
        assertTrue(sequence.contains(BoosterScriptId.OPTIMIZAR_RED_JUEGO))
        assertTrue(sequence.contains(BoosterScriptId.ENERGIA_SIN_AHORRO_JUEGO))
        assertFalse(sequence.contains(BoosterScriptId.RESTRINGIR_SERVICIOS_META))
        assertFalse(sequence.contains(BoosterScriptId.RESTAURAR_MODO_JUEGO))
        assertFalse(sequence.contains(BoosterScriptId.VERIFICAR_RESTAURACION))
        assertFalse(sequence.contains(BoosterScriptId.DIAGNOSTICO_PING_RED))
        assertTrue(sequence.none { it.isRestoreScript })
        assertTrue(sequence.none { it.isDiagnosticOnly })
        assertTrue(BoosterScriptId.RESTAURAR_MODO_JUEGO.isRestoreScript)
    }

    @Test
    fun buildActivationSequenceIncludesMetaOnlyWhenEnabled() {
        val defaultSeq = BoosterPolicy.buildActivationSequence(restrictMetaServices = false)
        assertEquals(8, defaultSeq.size)
        assertFalse(defaultSeq.contains(BoosterScriptId.RESTRINGIR_SERVICIOS_META))

        val metaSeq = BoosterPolicy.buildActivationSequence(restrictMetaServices = true)
        assertEquals(9, metaSeq.size)
        assertTrue(metaSeq.contains(BoosterScriptId.RESTRINGIR_SERVICIOS_META))
        assertFalse(metaSeq.contains(BoosterScriptId.RESTAURAR_MODO_JUEGO))
        assertTrue(metaSeq.none { it.isDiagnosticOnly })
    }

    @Test
    fun diagnosticScriptsAreFlaggedCorrectly() {
        assertTrue(BoosterScriptId.VERIFICAR_RESTAURACION.isDiagnosticOnly)
        assertTrue(BoosterScriptId.DIAGNOSTICO_PING_RED.isDiagnosticOnly)
        assertFalse(BoosterScriptId.RESTRINGIR_SERVICIOS_META.isDiagnosticOnly)
        assertTrue(BoosterScriptId.RESTRINGIR_SERVICIOS_META.isOptional)
        assertFalse(BoosterScriptId.CERRAR_APPS_FONDO.isDiagnosticOnly)
    }
}
