package com.riskguard.command

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class FloatingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var rootOverlayView: View? = null
    private var panelContainer: LinearLayout? = null
    private var miniWebView: WebView? = null
    private var isExpanded = true

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    private var panelWidthDp = 260
    private var panelHeightDp = 270
    private var startResizeW = 260
    private var startResizeH = 270
    private var resizeTouchX = 0f
    private var resizeTouchY = 0f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
        createFloatingHud()
    }

    private fun startForegroundNotification() {
        val channelId = "riskguard_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "RiskGuard Overlay Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("RiskGuard Command فعال است")
            .setContentText("پنجره شناور قابل تغییر سایز روی صفحه فعال است")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()

        startForeground(2001, notification)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun createFloatingHud() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = dp(130)
        }

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#0F172A"))
                setStroke(dp(2), Color.parseColor("#38BDF8"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(panelWidthDp), dp(panelHeightDp))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(6))
        }

        val titleTv = TextView(this).apply {
            text = "RiskGuard HUD"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val openAppBtn = TextView(this).apply {
            text = "⤢"
            setTextColor(Color.parseColor("#34D399"))
            textSize = 14f
            setPadding(dp(8), dp(2), dp(8), dp(2))
            setOnClickListener {
                val intent = Intent(this@FloatingOverlayService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
            }
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#FB7185"))
            textSize = 14f
            setPadding(dp(8), dp(2), dp(4), dp(2))
            setOnClickListener {
                stopSelf()
            }
        }

        topBar.addView(titleTv)
        topBar.addView(openAppBtn)
        topBar.addView(closeBtn)

        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val wv = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            setBackgroundColor(Color.parseColor("#090D16"))
            webViewClient = WebViewClient()
            loadUrl("file:///android_asset/index.html")
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        miniWebView = wv

        val resizeHandle = TextView(this).apply {
            text = "↘"
            setTextColor(Color.parseColor("#06101D"))
            textSize = 12f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#38BDF8"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(26), dp(26)).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                rightMargin = dp(2)
                bottomMargin = dp(2)
            }
        }

        resizeHandle.setOnTouchListener { _, event ->
            val density = resources.displayMetrics.density
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startResizeW = panelWidthDp
                    startResizeH = panelHeightDp
                    resizeTouchX = event.rawX
                    resizeTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaW = ((event.rawX - resizeTouchX) / density).toInt()
                    val deltaH = ((event.rawY - resizeTouchY) / density).toInt()
                    panelWidthDp = (startResizeW + deltaW).coerceIn(200, 420)
                    panelHeightDp = (startResizeH + deltaH).coerceIn(190, 560)
                    panel.layoutParams = LinearLayout.LayoutParams(dp(panelWidthDp), dp(panelHeightDp))
                    windowManager.updateViewLayout(wrapper, params)
                    true
                }
                else -> true
            }
        }

        contentFrame.addView(wv)
        contentFrame.addView(resizeHandle)

        panel.addView(topBar)
        panel.addView(contentFrame)
        panelContainer = panel

        val tab = TextView(this).apply {
            text = "RG\n◀"
            setTextColor(Color.parseColor("#06101D"))
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(10), dp(6), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#38BDF8"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(56)).apply {
                leftMargin = dp(4)
            }
        }

        tab.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(wrapper, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = Math.abs(event.rawX - initialTouchX) > 10 ||
                        Math.abs(event.rawY - initialTouchY) > 10
                    if (!moved) {
                        isExpanded = !isExpanded
                        panelContainer?.visibility = if (isExpanded) View.VISIBLE else View.GONE
                        (v as TextView).text = if (isExpanded) "RG\n◀" else "RG\n▶"
                    }
                    true
                }
                else -> false
            }
        }

        wrapper.addView(panel)
        wrapper.addView(tab)

        rootOverlayView = wrapper
        windowManager.addView(wrapper, params)
    }

    override fun onDestroy() {
        super.onDestroy()
        miniWebView?.let {
            it.stopLoading()
            it.destroy()
        }
        miniWebView = null
        rootOverlayView?.let { windowManager.removeView(it) }
        rootOverlayView = null
    }
}
