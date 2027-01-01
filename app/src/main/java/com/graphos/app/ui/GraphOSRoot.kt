package com.graphos.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.graphos.app.ui.desktop.DesktopShell
import com.graphos.app.ui.onboarding.OnboardingScreen

@Composable
fun GraphOSRoot(vm: AppViewModel) {
    val showOnboarding by vm.showOnboarding.collectAsState()
    when (showOnboarding) {
        null -> {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        true -> OnboardingScreen(vm)
        false -> DesktopShell(vm)
    }
}
