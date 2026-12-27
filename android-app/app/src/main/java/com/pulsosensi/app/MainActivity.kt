package com.pulsosensi.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsosensi.app.ui.navigation.AppNavigation
import com.pulsosensi.app.ui.state.PulsoSensiViewModel
import com.pulsosensi.app.ui.theme.PulsoSensiTheme

/**
 * Actividad principal única de la app nativa Jetpack Compose.
 * Activa pantalla edge-to-edge y enlaza el ViewModel modular con el sistema de
 * navegación multipantalla (Inicio, Asistente, Resultados, Dispositivo, Perfiles y Ajustes).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as PulsoSensiApp

        setContent {
            val viewModel: PulsoSensiViewModel = viewModel(
                factory = PulsoSensiViewModel.Factory(
                    telemetryReader = app.telemetryReader,
                    repository = app.repository,
                    engine = app.sensitivityEngine
                )
            )
            PulsoSensiTheme {
                AppNavigation(viewModel = viewModel)
            }
        }
    }
}
