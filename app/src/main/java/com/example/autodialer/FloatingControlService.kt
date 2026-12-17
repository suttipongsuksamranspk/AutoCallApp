package com.example.autodialer

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout

class FloatingControlService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var floatingLayout: LinearLayout
    private lateinit var btnToggle: Button

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        floatingLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#CC000000"))
            setPadding(20, 15, 20, 15)
        }
        btnToggle = Button(this).apply {
            text = "▶ เริ่มโทร"
            setBackgroundColor(Color.parseColor("#E53935"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                AutoCallState.isRunning = !AutoCallState.isRunning
                text = if (AutoCallState.isRunning) "⏸ หยุดโทร" else "▶ เริ่มโทร"
                setBackgroundColor(
                    if (AutoCallState.isRunning) Color.parseColor("#43A047")
                    else Color.parseColor("#E53935")
                )
            }
        }
        floatingLayout.addView(btnToggle)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 50
            y = 300
        }

        btnToggle.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x; initialY = params.y
                        initialTouchX = event.rawX; initialTouchY = event.rawY
                        return false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - initialTouchX).toInt()
                        params.y = initialY + (event.rawY - initialTouchY).toInt()
                        windowManager.updateViewLayout(floatingLayout, params)
                        return true
                    }
                }
                return false
            }
        })
        windowManager.addView(floatingLayout, params)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::floatingLayout.isInitialized) windowManager.removeView(floatingLayout)
    }
}

object AutoCallState {
    var isRunning = false
    var isCallingNow = false
}
