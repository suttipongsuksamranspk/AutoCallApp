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
import android.widget.TextView
import android.widget.Toast

class FloatingControlService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var floatingLayout: LinearLayout
    private lateinit var btnToggle: Button
    private lateinit var btnFilter: Button
    private lateinit var btnTimer: Button
    private lateinit var txtCount: TextView

    private val filters = listOf("ทั้งหมด", "Non-COD", "COD")
    private var filterIndex = 0

    private val timers = listOf(3000L, 5000L, 8000L)
    private var timerIndex = 1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        floatingLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#E61A1A1A"))
            setPadding(24, 20, 24, 20)
        }

        // แถบหัวข้อ (ใช้จับลากย้ายตำแหน่ง)
        txtCount = TextView(this).apply {
            text = "⠿ Auto Call (โทรแล้ว: 0)"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(0, 0, 0, 12)
        }

        // แถวปุ่มตั้งค่า: กรองงาน + เวลาตัดสาย
        val configRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        btnFilter = Button(this).apply {
            text = "งาน: ทั้งหมด"
            textSize = 11f
            setBackgroundColor(Color.parseColor("#37474F"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                filterIndex = (filterIndex + 1) % filters.size
                AutoCallState.filterMode = filters[filterIndex]
                text = "งาน: ${AutoCallState.filterMode}"
            }
        }

        btnTimer = Button(this).apply {
            text = "ตัด: 5 วิ"
            textSize = 11f
            setBackgroundColor(Color.parseColor("#37474F"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                timerIndex = (timerIndex + 1) % timers.size
                AutoCallState.hangupDelayMs = timers[timerIndex]
                text = "ตัด: ${timers[timerIndex] / 1000} วิ"
            }
        }

        configRow.addView(btnFilter)
        configRow.addView(btnTimer)

        // แถวปุ่มควบคุมหลัก: เริ่ม/หยุด + ล้างประวัติ
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 0)
        }

        btnToggle = Button(this).apply {
            text = "▶ เริ่มโทร"
            textSize = 12f
            setBackgroundColor(Color.parseColor("#E53935"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                AutoCallState.isRunning = !AutoCallState.isRunning
                text = if (AutoCallState.isRunning) "⏸ หยุดโทร" else "▶ เริ่มโทร"
                setBackgroundColor(
                    if (AutoCallState.isRunning) Color.parseColor("#43A047")
                    else Color.parseColor("#E53935")
                )
                txtCount.text = "⠿ Auto Call (โทรแล้ว: ${AutoCallState.calledItems.size})"
            }
        }

        val btnReset = Button(this).apply {
            text = "↺ ล้างประวัติ"
            textSize = 11f
            setBackgroundColor(Color.parseColor("#546E7A"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                AutoCallState.calledItems.clear()
                txtCount.text = "⠿ Auto Call (โทรแล้ว: 0)"
                Toast.makeText(this@FloatingControlService, "ล้างประวัติการโทรแล้ว", Toast.LENGTH_SHORT).show()
            }
        }

        actionRow.addView(btnToggle)
        actionRow.addView(btnReset)

        floatingLayout.addView(txtCount)
        floatingLayout.addView(configRow)
        floatingLayout.addView(actionRow)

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
            x = 40
            y = 250
        }

        // จับลากย้ายตำแหน่งตรงแถบข้อความด้านบน
        txtCount.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x; initialY = params.y
                        initialTouchX = event.rawX; initialTouchY = event.rawY
                        return true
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

        AutoCallState.onCountUpdated = { count ->
            txtCount.post { txtCount.text = "⠿ Auto Call (โทรแล้ว: $count)" }
        }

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
    var filterMode = "ทั้งหมด" // "ทั้งหมด", "Non-COD", "COD"
    var hangupDelayMs = 5000L
    val calledItems = mutableSetOf<String>()
    var onCountUpdated: ((Int) -> Unit)? = null
}
