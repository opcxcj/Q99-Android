package com.q99.tunnel

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.q99.tunnel.models.ConnectionState
import com.q99.tunnel.ui.MainScreen
import com.q99.tunnel.ui.TunnelViewModel
import com.q99.tunnel.ui.theme.Q99AppTheme
import com.q99.tunnel.services.vpn.TunnelRuntime

class MainActivity : ComponentActivity() {
    private var pendingVm: TunnelViewModel? = null
    private var pendingAutoConnect = false

    private val vpnConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            pendingVm?.onVpnPermissionGranted()
        }
    }

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingAutoConnect = intent?.getBooleanExtra(EXTRA_AUTO_CONNECT, false) == true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val vm: TunnelViewModel = viewModel()
            pendingVm = vm
            val settings by vm.settings.collectAsState()

            LaunchedEffect(vm) {
                vm.vpnConsentRequest.collect { consentIntent ->
                    vpnConsentLauncher.launch(consentIntent)
                }
            }

            LaunchedEffect(pendingAutoConnect) {
                if (pendingAutoConnect) {
                    pendingAutoConnect = false
                    if (vm.connectionState.value == ConnectionState.Disconnected) {
                        vm.toggleConnection()
                    }
                }
            }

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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_AUTO_CONNECT, false)) {
            pendingVm?.let { vm ->
                if (vm.connectionState.value == ConnectionState.Disconnected) {
                    vm.toggleConnection()
                }
            }
        }
    }

    companion object {
        const val EXTRA_AUTO_CONNECT = "com.q99.tunnel.EXTRA_AUTO_CONNECT"
    }

    override fun onStart() {
        super.onStart()
        TunnelRuntime.ensureInit(this)
        TunnelRuntime.statsMonitor.setUiVisible(true)
    }

    override fun onStop() {
        super.onStop()
        TunnelRuntime.ensureInit(this)
        TunnelRuntime.statsMonitor.setUiVisible(false)
    }
}
