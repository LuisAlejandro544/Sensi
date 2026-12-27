package com.pulsosensi.app.domain

import com.pulsosensi.app.domain.model.ShizukuConnectionState
import com.pulsosensi.app.domain.model.ShizukuPrivilegeMode
import com.pulsosensi.app.domain.model.ShizukuStateResolver
import com.pulsosensi.app.domain.model.ShizukuStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias JVM para la lógica pura de resolución de estado de Shizuku/Sui.
 * Verifica la restricción de Android 11+ (API 30+), transiciones de conexión,
 * permisos y detección de UID (ADB vs Root).
 */
class ShizukuStateResolverTest {

    @Test
    fun returnsUnsupportedAndroidVersionBelowAndroid11() {
        val state = ShizukuStateResolver.resolveConnectionState(
            isAndroid11OrAbove = false,
            isShizukuAppInstalled = true,
            isSuiDetected = true,
            isBinderAlive = true,
            isPreV11 = false,
            hasPermission = true,
            shouldShowRationale = false
        )
        assertEquals(ShizukuConnectionState.UNSUPPORTED_ANDROID_VERSION, state)
        assertEquals(
            ShizukuPrivilegeMode.UNKNOWN,
            ShizukuStateResolver.resolvePrivilegeMode(
                isAndroid11OrAbove = false,
                isBinderAlive = true,
                hasPermission = true,
                uid = ShizukuStateResolver.UID_SHELL
            )
        )
    }

    @Test
    fun returnsNotInstalledWhenBinderDeadAndNothingDetected() {
        val state = ShizukuStateResolver.resolveConnectionState(
            isAndroid11OrAbove = true,
            isShizukuAppInstalled = false,
            isSuiDetected = false,
            isBinderAlive = false,
            isPreV11 = false,
            hasPermission = false,
            shouldShowRationale = false
        )
        assertEquals(ShizukuConnectionState.NOT_INSTALLED, state)
    }

    @Test
    fun returnsNotRunningWhenShizukuInstalledButBinderDead() {
        val state = ShizukuStateResolver.resolveConnectionState(
            isAndroid11OrAbove = true,
            isShizukuAppInstalled = true,
            isSuiDetected = false,
            isBinderAlive = false,
            isPreV11 = false,
            hasPermission = false,
            shouldShowRationale = false
        )
        assertEquals(ShizukuConnectionState.NOT_RUNNING, state)
    }

    @Test
    fun returnsUnsupportedPreV11WhenBinderAliveAndOldVersion() {
        val state = ShizukuStateResolver.resolveConnectionState(
            isAndroid11OrAbove = true,
            isShizukuAppInstalled = true,
            isSuiDetected = false,
            isBinderAlive = true,
            isPreV11 = true,
            hasPermission = true,
            shouldShowRationale = false
        )
        assertEquals(ShizukuConnectionState.UNSUPPORTED_PRE_V11, state)
    }

    @Test
    fun returnsPermissionRequiredAndDeniedPermanentlyCorrectly() {
        val required = ShizukuStateResolver.resolveConnectionState(
            isAndroid11OrAbove = true,
            isShizukuAppInstalled = true,
            isSuiDetected = false,
            isBinderAlive = true,
            isPreV11 = false,
            hasPermission = false,
            shouldShowRationale = false
        )
        val denied = ShizukuStateResolver.resolveConnectionState(
            isAndroid11OrAbove = true,
            isShizukuAppInstalled = true,
            isSuiDetected = false,
            isBinderAlive = true,
            isPreV11 = false,
            hasPermission = false,
            shouldShowRationale = true
        )
        assertEquals(ShizukuConnectionState.PERMISSION_REQUIRED, required)
        assertEquals(ShizukuConnectionState.PERMISSION_DENIED_PERMANENTLY, denied)
    }

    @Test
    fun returnsReadyAndMapsPrivilegeModesFromUid() {
        val state = ShizukuStateResolver.resolveConnectionState(
            isAndroid11OrAbove = true,
            isShizukuAppInstalled = true,
            isSuiDetected = true,
            isBinderAlive = true,
            isPreV11 = false,
            hasPermission = true,
            shouldShowRationale = false
        )
        assertEquals(ShizukuConnectionState.READY, state)
        assertEquals(
            ShizukuPrivilegeMode.ROOT,
            ShizukuStateResolver.resolvePrivilegeMode(true, true, true, ShizukuStateResolver.UID_ROOT)
        )
        assertEquals(
            ShizukuPrivilegeMode.ADB_SHELL,
            ShizukuStateResolver.resolvePrivilegeMode(true, true, true, ShizukuStateResolver.UID_SHELL)
        )
        assertEquals(
            ShizukuPrivilegeMode.UNKNOWN,
            ShizukuStateResolver.resolvePrivilegeMode(true, true, false, ShizukuStateResolver.UID_SHELL)
        )
    }

    @Test
    fun statusSummaryReflectsAndroid11RequirementAndReadiness() {
        val android10 = ShizukuStatus(
            isAndroid11OrAbove = false,
            connectionState = ShizukuConnectionState.READY,
            isFreeFireInstalled = true,
            isFreeFireMaxInstalled = true
        )
        val ready = android10.copy(isAndroid11OrAbove = true)

        assertFalse(android10.isReadyForBooster)
        assertTrue(ready.isReadyForBooster)
        assertEquals("Free Fire y Free Fire MAX", ready.installedGameSummary)
    }
}
