package com.flytunes.app.overlay

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.flytunes.app.player.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * A small draggable mini-player that floats above other apps.
 * Drag it by the ⠿ handle; the buttons control playback.
 */
class FloatingWindowService : Service() {

    companion object {
        /** True while the floating window is on screen. */
        var isRunning = false
            private set
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var wm: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private var root: LinearLayout? = null
    private val dp by lazy { resources.displayMetrics.density }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (root == null) showWindow()
        return START_STICKY
    }

    private fun showWindow() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        val handle = TextView(this).apply {
            text = "⠿"
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(px(4), 0, px(8), 0)
        }
        val title = TextView(this).apply {
            text = "FlyTunes"
            setTextColor(Color.WHITE)
            textSize = 13f
            maxWidth = px(170)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val playButton = button("▶") { PlayerController.toggle() }

        val view = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(8), px(6), px(8), px(6))
            background = GradientDrawable().apply {
                setColor(0xE6202030.toInt())
                cornerRadius = px(24).toFloat()
            }
            addView(handle)
            addView(title)
            addView(button("⏮") { PlayerController.previous() })
            addView(playButton)
            addView(button("⏭") { PlayerController.next() })
            addView(button("⚙") { openApp() })
            addView(button("Exit") { stopSelf() })
        }
        root = view

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = px(16)
            y = px(120)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = e.rawX
                    touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (e.rawX - touchX).toInt()
                    params.y = startY + (e.rawY - touchY).toInt()
                    wm.updateViewLayout(view, params)
                }
            }
            true
        }

        wm.addView(view, params)
        isRunning = true

        scope.launch {
            PlayerController.state.collect { s ->
                title.text = s.track?.title ?: "Nothing playing"
                playButton.text = if (s.isPlaying) "⏸" else "▶"
            }
        }
    }

    private fun button(label: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(px(8), px(4), px(8), px(4))
            setOnClickListener { onClick() }
        }

    private fun px(value: Int): Int = (value * dp).toInt()

    private fun openApp() {
        startActivity(
            Intent(this, com.flytunes.app.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }

    override fun onDestroy() {
        scope.cancel()
        root?.let { view ->
            try {
                wm.removeView(view)
            } catch (e: Exception) {
                // View already detached.
            }
        }
        root = null
        isRunning = false
        super.onDestroy()
    }
}
