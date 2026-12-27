package com.pulsosensi.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pulsosensi.app.data.hardware.DeviceTelemetryReader
import com.pulsosensi.app.data.shizuku.BoosterDiagnosticException
import com.pulsosensi.app.data.shizuku.BoosterScriptManager
import com.pulsosensi.app.data.shizuku.ShizukuManager
import com.pulsosensi.app.data.storage.AppSettings
import com.pulsosensi.app.data.storage.ErrorReportStore
import com.pulsosensi.app.data.storage.ProfilePreferencesRepository
import com.pulsosensi.app.domain.engine.SensitivityEngine
import com.pulsosensi.app.domain.model.BoosterDownscaleOption
import com.pulsosensi.app.domain.model.BoosterScriptId
import com.pulsosensi.app.domain.model.BoosterSessionState
import com.pulsosensi.app.domain.model.DeviceProfile
import com.pulsosensi.app.domain.model.DpiMode
import com.pulsosensi.app.domain.model.ErrorReport
import com.pulsosensi.app.domain.model.ErrorReportBuilder
import com.pulsosensi.app.domain.model.GripStyle
import com.pulsosensi.app.domain.model.SensitivityPreference
import com.pulsosensi.app.domain.model.SensitivityProfile
import com.pulsosensi.app.domain.model.SensitivityRequest
import com.pulsosensi.app.domain.model.SensitivityScale
import com.pulsosensi.app.domain.model.ShizukuStatus
import com.pulsosensi.app.domain.model.TouchCalibrationSample
import com.pulsosensi.app.domain.model.WeaponClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Estado unificado inmutable de toda la interfaz de PulsoSensi.
 */
data class PulsoSensiUiState(
    val isLoadingHardware: Boolean = true,
    val isGenerating: Boolean = false,
    val deviceProfile: DeviceProfile? = null,
    val draftRequest: SensitivityRequest = SensitivityRequest(),
    val wizardStep: Int = 0,
    val currentResult: SensitivityProfile? = null,
    val savedProfiles: List<SensitivityProfile> = emptyList(),
    val lastCalibration: TouchCalibrationSample? = null,
    val shizukuStatus: ShizukuStatus = ShizukuStatus(),
    val boosterState: BoosterSessionState = BoosterSessionState(),
    val settings: AppSettings = AppSettings(),
    val userMessage: String? = null,
    val errorMessage: String? = null,
    val errorReport: ErrorReport? = null
)

/**
 * ViewModel central que coordina las corrutinas entre lectura de hardware real,
 * cálculos matemáticos de SensitivityEngine (Dispatchers.Default) y almacenamiento
 * persistente DataStore (Dispatchers.IO).
 */
class PulsoSensiViewModel(
    private val telemetryReader: DeviceTelemetryReader,
    private val repository: ProfilePreferencesRepository,
    private val engine: SensitivityEngine,
    private val shizukuManager: ShizukuManager,
    private val boosterScriptManager: BoosterScriptManager,
    private val errorReportStore: ErrorReportStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(PulsoSensiUiState())
    val uiState: StateFlow<PulsoSensiUiState> = _uiState.asStateFlow()

    init {
        checkPendingCrashReport()
        observeLocalStorage()
        observeShizuku()
        refreshHardware()
    }

    private fun checkPendingCrashReport() {
        val pendingCrash = runCatching { errorReportStore.consumePendingCrash() }.getOrNull()
        if (pendingCrash != null) {
            _uiState.update { it.copy(errorReport = pendingCrash) }
        }
    }

    private fun observeShizuku() {
        viewModelScope.launch {
            shizukuManager.statusFlow.collect { status ->
                _uiState.update { it.copy(shizukuStatus = status) }
            }
        }
        viewModelScope.launch {
            boosterScriptManager.stateFlow.collect { booster ->
                _uiState.update { it.copy(boosterState = booster) }
            }
        }
    }

    private fun observeLocalStorage() {
        viewModelScope.launch {
            repository.savedProfilesFlow.collect { profiles ->
                _uiState.update { it.copy(savedProfiles = profiles) }
            }
        }
        viewModelScope.launch {
            repository.lastCalibrationFlow.collect { sample ->
                _uiState.update { state ->
                    state.copy(
                        lastCalibration = sample,
                        draftRequest = state.draftRequest.copy(calibrationSample = sample)
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.settingsFlow.collect { settings ->
                _uiState.update { state ->
                    val updatedRequest = if (state.currentResult == null) {
                        state.draftRequest.copy(scale = settings.defaultScale)
                    } else {
                        state.draftRequest
                    }
                    state.copy(settings = settings, draftRequest = updatedRequest)
                }
            }
        }
    }

    /** Vuelve a leer los valores reales de hardware de Android en segundo plano. */
    fun refreshHardware() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHardware = true, errorMessage = null) }
            runCatching { telemetryReader.readDeviceProfile() }
                .onSuccess { profile ->
                    _uiState.update { state ->
                        val allowGyro = if (profile.hasGyroscope) state.draftRequest.useGyroscope else false
                        state.copy(
                            isLoadingHardware = false,
                            deviceProfile = profile,
                            draftRequest = state.draftRequest.copy(useGyroscope = allowGyro)
                        )
                    }
                }
                .onFailure { error ->
                    val summary = "No se pudo leer la configuración del dispositivo: ${error.localizedMessage ?: "error desconocido"}"
                    _uiState.update {
                        it.copy(
                            isLoadingHardware = false,
                            errorMessage = summary,
                            errorReport = ErrorReportStore.fromThrowable(
                                title = "Error leyendo el dispositivo",
                                source = "DeviceTelemetryReader",
                                summary = summary,
                                throwable = error
                            )
                        )
                    }
                }
        }
    }

    fun startNewWizard() {
        _uiState.update { state ->
            state.copy(
                wizardStep = 0,
                draftRequest = SensitivityRequest(
                    scale = state.settings.defaultScale,
                    calibrationSample = state.lastCalibration
                )
            )
        }
    }

    fun setWizardStep(step: Int) {
        _uiState.update { it.copy(wizardStep = step.coerceIn(0, 3)) }
    }

    fun updatePreference(preference: SensitivityPreference) {
        _uiState.update { it.copy(draftRequest = it.draftRequest.copy(preference = preference)) }
    }

    fun updateDpiMode(dpiMode: DpiMode) {
        _uiState.update { it.copy(draftRequest = it.draftRequest.copy(dpiMode = dpiMode)) }
    }

    fun toggleWeapon(weapon: WeaponClass) {
        _uiState.update { state ->
            val current = state.draftRequest.selectedWeapons.toMutableList()
            if (current.contains(weapon)) {
                if (current.size > 1) current.remove(weapon)
            } else {
                current.add(weapon)
            }
            state.copy(draftRequest = state.draftRequest.copy(selectedWeapons = current))
        }
    }

    fun updateGripStyle(gripStyle: GripStyle) {
        _uiState.update { it.copy(draftRequest = it.draftRequest.copy(gripStyle = gripStyle)) }
    }

    fun updateScale(scale: SensitivityScale) {
        _uiState.update { it.copy(draftRequest = it.draftRequest.copy(scale = scale)) }
    }

    fun updateUseGyroscope(enabled: Boolean) {
        val hasGyro = _uiState.value.deviceProfile?.hasGyroscope == true
        _uiState.update {
            it.copy(draftRequest = it.draftRequest.copy(useGyroscope = enabled && hasGyro))
        }
    }

    fun updateFineTune(percent: Int) {
        _uiState.update {
            it.copy(draftRequest = it.draftRequest.copy(fineTunePercent = percent.coerceIn(-10, 10)))
        }
    }

    fun updateProfileName(name: String) {
        _uiState.update { it.copy(draftRequest = it.draftRequest.copy(profileName = name.take(40))) }
    }

    /**
     * Ejecuta el cálculo matemático real en Dispatchers.Default y avisa mediante
     * callback cuando el resultado está listo para navegar a la pantalla Resultados.
     */
    fun generateSensitivity(onGenerated: () -> Unit) {
        val device = _uiState.value.deviceProfile
        if (device == null) {
            _uiState.update { it.copy(errorMessage = "Primero espera a que se lea tu dispositivo.") }
            return
        }

        val requestSnapshot = _uiState.value.draftRequest
        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, errorMessage = null) }
            val result = withContext(Dispatchers.Default) {
                engine.generate(device = device, request = requestSnapshot)
            }
            _uiState.update {
                it.copy(
                    isGenerating = false,
                    currentResult = result
                )
            }
            onGenerated()
        }
    }

    /** Abre un perfil previamente guardado dentro de la pantalla de resultados. */
    fun openSavedProfile(profile: SensitivityProfile) {
        _uiState.update { it.copy(currentResult = profile) }
    }

    /** Guarda el resultado actual en DataStore en segundo plano. */
    fun saveCurrentProfile(customName: String? = null) {
        val current = _uiState.value.currentResult ?: return
        val toSave = if (!customName.isNullOrBlank()) current.copy(name = customName.trim()) else current
        viewModelScope.launch {
            repository.saveProfile(toSave)
            _uiState.update {
                it.copy(
                    currentResult = toSave,
                    userMessage = "Perfil \"${toSave.name}\" guardado en tu teléfono."
                )
            }
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            repository.deleteProfile(profileId)
            _uiState.update { state ->
                state.copy(userMessage = "Perfil eliminado.")
            }
        }
    }

    fun clearAllProfiles() {
        viewModelScope.launch {
            repository.clearAllProfiles()
            _uiState.update { it.copy(userMessage = "Historial de perfiles vaciado.") }
        }
    }

    /** Persiste la calibración táctil real obtenida del panel interactivo de deslizamiento. */
    fun saveTouchCalibration(sample: TouchCalibrationSample) {
        viewModelScope.launch {
            repository.saveCalibrationSample(sample)
            val angleSuffix = sample.averageLiftAngleDeg
                ?.takeIf { it in 1f..90f }
                ?.let { " · ángulo ${String.format(java.util.Locale.US, "%.0f°", it)}" }
                .orEmpty()
            _uiState.update {
                it.copy(
                    lastCalibration = sample,
                    draftRequest = it.draftRequest.copy(calibrationSample = sample),
                    userMessage = "Calibración guardada: ${String.format(java.util.Locale.US, "%.1f", sample.averageSpeedCmPerSec)} cm/s$angleSuffix."
                )
            }
        }
    }

    fun clearTouchCalibration() {
        viewModelScope.launch {
            repository.saveCalibrationSample(null)
            _uiState.update { it.copy(userMessage = "Calibración táctil reiniciada.") }
        }
    }

    fun updateSettings(settings: AppSettings) {
        viewModelScope.launch {
            repository.updateSettings(settings)
            _uiState.update { it.copy(userMessage = "Ajustes guardados.") }
        }
    }

    fun refreshShizukuStatus() {
        shizukuManager.refreshStatus()
        _uiState.update { it.copy(userMessage = "Estado de Shizuku actualizado.") }
    }

    fun requestShizukuPermission() {
        val message = shizukuManager.requestPermission()
        if (!message.isNullOrBlank()) {
            _uiState.update { it.copy(userMessage = message) }
        }
    }

    fun updateBoosterDownscale(option: BoosterDownscaleOption) {
        boosterScriptManager.updateDownscale(option)
    }

    fun updateRestrictMetaServices(enabled: Boolean) {
        boosterScriptManager.updateRestrictMetaServices(enabled)
    }

    fun runBoosterDiagnostic(scriptId: BoosterScriptId) {
        val targetPackage = when {
            _uiState.value.shizukuStatus.isFreeFireInstalled ->
                com.pulsosensi.app.domain.model.BoosterPolicy.FREE_FIRE_PACKAGE
            _uiState.value.shizukuStatus.isFreeFireMaxInstalled ->
                com.pulsosensi.app.domain.model.BoosterPolicy.FREE_FIRE_MAX_PACKAGE
            else -> com.pulsosensi.app.domain.model.BoosterPolicy.FREE_FIRE_PACKAGE
        }
        viewModelScope.launch {
            boosterScriptManager.runDiagnosticScript(scriptId, targetPackage)
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(userMessage = "${scriptId.displayName} completado.")
                    }
                }
                .onFailure { error ->
                    val report = (error as? BoosterDiagnosticException)?.report
                        ?: ErrorReportStore.fromThrowable(
                            title = "Error en ${scriptId.displayName}",
                            source = scriptId.fileName,
                            summary = error.localizedMessage ?: "No se pudo ejecutar ${scriptId.fileName}.",
                            throwable = error
                        )
                    _uiState.update {
                        it.copy(
                            errorMessage = report.summary,
                            errorReport = report
                        )
                    }
                }
        }
    }

    fun launchFreeFireWithBooster(targetPackage: String) {
        viewModelScope.launch {
            boosterScriptManager.activateAndLaunch(targetPackage)
                .onFailure { error ->
                    val report = (error as? BoosterDiagnosticException)?.report
                        ?: ErrorReportStore.fromThrowable(
                            title = "Error de Shizuku / Game Booster",
                            source = "Game Booster",
                            summary = error.localizedMessage ?: "No se pudo iniciar Free Fire con Game Booster.",
                            throwable = error
                        )
                    _uiState.update {
                        it.copy(
                            errorMessage = error.localizedMessage ?: "No se pudo iniciar Free Fire con Game Booster.",
                            errorReport = report
                        )
                    }
                }
        }
    }

    fun deactivateBoosterAndRestore() {
        viewModelScope.launch {
            boosterScriptManager.deactivateAndRestore("Game Booster desactivado manualmente y Android restaurado.")
                .onSuccess {
                    _uiState.update { it.copy(userMessage = "Scripts restaurados.") }
                }
                .onFailure { error ->
                    val report = (error as? BoosterDiagnosticException)?.report
                        ?: ErrorReportStore.fromThrowable(
                            title = "Error al restaurar Game Booster",
                            source = "restaurar_modo_juego.sh",
                            summary = error.localizedMessage ?: "No se pudo restaurar completamente.",
                            throwable = error
                        )
                    _uiState.update {
                        it.copy(
                            errorMessage = report.summary,
                            errorReport = report
                        )
                    }
                }
        }
    }

    fun showShizukuErrorReport(message: String) {
        val status = _uiState.value.shizukuStatus
        val detail = ErrorReportBuilder.buildText(
            title = "Error de Shizuku",
            source = "ShizukuManager",
            summary = message,
            timestamp = ErrorReportStore.formatNow(),
            deviceInfo = ErrorReportStore.deviceSummary(),
            appInfo = ErrorReportStore.appSummary(),
            extraDiagnostics = linkedMapOf(
                "Estado" to status.connectionState.label,
                "Android 11+" to status.isAndroid11OrAbove.toString(),
                "Shizuku instalado" to status.isShizukuAppInstalled.toString(),
                "Sui detectado" to status.isSuiDetected.toString(),
                "Binder activo" to status.isBinderAlive.toString(),
                "Permiso" to status.hasPermission.toString(),
                "API version" to status.version.toString(),
                "UID" to status.uid.toString()
            ),
            errorMessage = message
        )
        _uiState.update {
            it.copy(
                errorReport = ErrorReport(
                    title = "Error de Shizuku",
                    summary = message,
                    detailText = detail,
                    source = "ShizukuManager"
                )
            )
        }
    }

    fun dismissErrorReport() {
        _uiState.update { it.copy(errorReport = null) }
    }

    fun consumeUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    fun consumeErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    /** Convierte un perfil a texto plano estructurado para copiar o compartir. */
    fun formatProfileAsText(profile: SensitivityProfile): String {
        val sb = StringBuilder()
        sb.appendLine("=== PulsoSensi · ${profile.name} ===")
        sb.appendLine("Equipo: ${profile.deviceSummary}")
        sb.appendLine("Escala: 0 - ${profile.request.scale.maxValue}")
        sb.appendLine("Modo: ${profile.request.dpiMode.displayName}")
        sb.appendLine("DPI actual: ${profile.currentDpi} dp | DPI recomendado: ${profile.recommendedDpi} dp")
        sb.appendLine("Velocidad de puntero Android sugerida: ${profile.suggestedPointerSpeed}/7")
        sb.appendLine("Botón de disparo sugerido (en el juego): ${profile.fireButtonPercent}%")
        sb.appendLine()
        sb.appendLine("Ajuste Unificado:")
        sb.appendLine("• General: ${profile.unifiedValues.general}")
        sb.appendLine("• Punto Rojo: ${profile.unifiedValues.redDot}")
        sb.appendLine("• Mira x2: ${profile.unifiedValues.scope2x}")
        sb.appendLine("• Mira x4: ${profile.unifiedValues.scope4x}")
        sb.appendLine("• Francotirador: ${profile.unifiedValues.sniperScope}")
        sb.appendLine("• Cámara libre: ${profile.unifiedValues.freeLook}")
        if (profile.gyroscopeValues != null) {
            sb.appendLine()
            sb.appendLine("Giroscopio:")
            sb.appendLine("• General: ${profile.gyroscopeValues.general}")
            sb.appendLine("• Punto Rojo: ${profile.gyroscopeValues.redDot}")
            sb.appendLine("• Mira x2: ${profile.gyroscopeValues.scope2x}")
            sb.appendLine("• Mira x4: ${profile.gyroscopeValues.scope4x}")
            sb.appendLine("• Francotirador: ${profile.gyroscopeValues.sniperScope}")
        }
        return sb.toString().trim()
    }

    class Factory(
        private val telemetryReader: DeviceTelemetryReader,
        private val repository: ProfilePreferencesRepository,
        private val engine: SensitivityEngine,
        private val shizukuManager: ShizukuManager,
        private val boosterScriptManager: BoosterScriptManager,
        private val errorReportStore: ErrorReportStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PulsoSensiViewModel(
                telemetryReader = telemetryReader,
                repository = repository,
                engine = engine,
                shizukuManager = shizukuManager,
                boosterScriptManager = boosterScriptManager,
                errorReportStore = errorReportStore
            ) as T
        }
    }
}
