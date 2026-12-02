package com.fanix.connect

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.fanix.connect.services.FanixService
import com.fanix.connect.ui.FanixRoot
import com.fanix.connect.ui.FanixTheme
import com.fanix.connect.ui.PinSetup

class MainActivity : ComponentActivity() {

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as FanixApp
        handleIntent(intent)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val dark by app.prefs.darkMode.collectAsState()
            val lang by app.prefs.language.collectAsState()
            val pin by app.prefs.pin.collectAsState()
            FanixTheme(dark, lang) {
                if (pin.isBlank()) {
                    PinSetup(onDone = { app.prefs.setPin(it) })
                } else {
                    LaunchedEffect(pin) { startFanix() }
                    FanixRoot(app)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        val conv = i?.getStringExtra("conv")
        if (conv != null) (application as FanixApp).openRequest.value = conv
    }

    override fun onStart() {
        super.onStart()
        (application as FanixApp).uiVisible = true
    }

    override fun onStop() {
        (application as FanixApp).uiVisible = false
        super.onStop()
    }

    private fun startFanix() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, FanixService::class.java))
        } catch (e: Exception) {
            (application as FanixApp).manager.start()
        }
    }
}
