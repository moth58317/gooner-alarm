package com.gooner.alarm.qr

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gooner.alarm.ui.theme.AlarmTheme
import com.gooner.alarm.ui.theme.ThemeStore

/**
 * Full-screen QR scanner opened from the ringing screen. Returns RESULT_OK with
 * [EXTRA_QR_PAYLOAD] only when the code is accepted for the alarm that is ringing;
 * otherwise it stays open and the alarm keeps ringing.
 */
class QrScannerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The scanner is opened while the ringing screen sits over the lock screen,
        // so it must also be allowed to show over keyguard.
        showOverLockScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        ThemeStore.load(applicationContext)

        setContent {
            AlarmTheme(forceDark = true) {
                QrScannerScreen(
                    onAccepted = { payload ->
                        setResult(RESULT_OK, Intent().putExtra(EXTRA_QR_PAYLOAD, payload))
                        finish()
                    },
                    onClose = { finish() }
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    companion object {
        const val EXTRA_QR_PAYLOAD = "qr_payload"
    }
}
