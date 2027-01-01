package com.graphos.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.graphos.app.ui.GraphOSRoot
import com.graphos.app.ui.theme.GraphOSTheme
import com.graphos.app.ui.AppViewModel
import com.graphos.app.ui.AppViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as GraphOSApp
        setContent {
            val vm: AppViewModel = viewModel(factory = AppViewModelFactory(app.container))
            val settings by vm.settings.collectAsState()
            LaunchedEffect(Unit) { vm.refreshRuntimeState() }
            GraphOSTheme(darkTheme = settings.darkTheme, accent = settings.accentColor, customAccentHex = settings.customAccentHex) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    GraphOSRoot(vm)
                }
            }
        }
    }
}
