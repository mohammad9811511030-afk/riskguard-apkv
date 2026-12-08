package com.riskguard.command

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val OVERLAY_PERMISSION_REQUEST = 1001
    private var pendingStateJson: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = WebViewClient()
            addJavascriptInterface(NativeBridge(), "RiskGuardNative")
            loadUrl("file:///android_asset/index.html")
        }
        setContentView(webView)
    }

    private fun ensureOverlayPermissionAndStart(stateJson: String? = null) {
        if (stateJson != null) {
            pendingStateJson = stateJson
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "لطفا مجوز نمایش روی سایر برنامه‌ها را فعال کنید",
                Toast.LENGTH_LONG
            ).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivityForResult(intent, OVERLAY_PERMISSION_REQUEST)
        } else {
            startOverlayService(pendingStateJson)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == OVERLAY_PERMISSION_REQUEST) {
            if (Settings.canDrawOverlays(this)) {
                startOverlayService(pendingStateJson)
            } else {
                Toast.makeText(
                    this,
                    "بدون مجوز Overlay پنجره شناور نمایش داده نمی‌شود",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun startOverlayService(stateJson: String? = null) {
        val intent = Intent(this, FloatingOverlayService::class.java).apply {
            if (stateJson != null) putExtra("state_json", stateJson)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopOverlayService() {
        stopService(Intent(this, FloatingOverlayService::class.java))
    }

    inner class NativeBridge {
        @JavascriptInterface
        fun startOverlay() {
            runOnUiThread { ensureOverlayPermissionAndStart(pendingStateJson) }
        }

        @JavascriptInterface
        fun stopOverlay() {
            runOnUiThread { stopOverlayService() }
        }

        @JavascriptInterface
        fun updateOverlayState(stateJson: String) {
            pendingStateJson = stateJson
            runOnUiThread {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    startOverlayService(stateJson)
                }
            }
        }

        @JavascriptInterface
        fun openMainApp() {
            runOnUiThread {
                val intent = Intent(this@MainActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
            }
        }
    }
}
