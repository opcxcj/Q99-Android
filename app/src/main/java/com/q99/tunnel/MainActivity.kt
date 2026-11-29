package com.q99.tunnel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.q99.tunnel.ui.MainScreen
import com.q99.tunnel.ui.TunnelViewModel
import com.q99.tunnel.ui.theme.Q99AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: TunnelViewModel = viewModel()
            val settings by vm.settings.collectAsState()

            LaunchedEffect(settings.isDarkMode) {
                enableEdgeToEdge(
                    statusBarStyle = if (settings.isDarkMode) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (settings.isDarkMode) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            Q99AppTheme(
                isDark = settings.isDarkMode,
                lightTheme = settings.colorTheme,
                darkTheme = settings.darkColorTheme
            ) {
                MainScreen(vm)
            }
        }
    }
}
