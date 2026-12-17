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
    private lateinit var wm: WindowManager
    private lateinit var layout: LinearLayout
    private var fIdx = 0
    private var tIdx = 1
    private val filters = arrayOf("ทั้งหมด", "Non-COD", "COD")
    private val timers = longArrayOf(3000L, 5000L, 8000L)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setBackgroundColor(Color.parseColor("#E61A1A1A"))
        layout.setPadding(20, 16, 20, 16)

        val txt = TextView(this)
        txt.text = "⠿ Auto Call (0)"
        txt.setTextColor(Color.WHITE)
        txt.textSize = 13f

        val row1 = LinearLayout(this)
        val btnF = Button(this)
        btnF.text = "งาน: ทั้งหมด"
        btnF.textSize = 11f
        btnF.setOnClickListener {
            fIdx = (fIdx + 1) % 3
            AutoCallState.filterMode = filters[fIdx]
            btnF.text = "งาน: ${filters[fIdx]}"
        }

        val btnT = Button(this)
        btnT.text = "ตัด: 5 วิ"
        btnT.textSize = 11f
        btnT.setOnClickListener {
            tIdx = (tIdx + 1) % 3
            AutoCallState.hangupDelayMs = timers[tIdx]
            btnT.text = "ตัด: ${timers[tIdx] / 1000} วิ"
        }
        row1.addView(btnF)
        row1.addView(btnT)

        val row2 = LinearLayout(this)
        val btnGo = Button(this)
        btnGo.text = "▶ เริ่มโทร"
        btnGo.textSize = 12f
        btnGo.setBackgroundColor(Color.parseColor("#E53935"))
        btnGo.setTextColor(Color.WHITE)
        btnGo.setOnClickListener {
            AutoCallState.isRunning = !AutoCallState.isRunning
            btnGo.text = if (AutoCallState.isRunning) "⏸ หยุดโทร" else "▶ เริ่มโทร"
            btnGo.setBackgroundColor(if (AutoCallState.isRunning) Color.parseColor("#43A047") else Color.parseColor("#E53935"))
        }

        val btnClr = Button(this)
        btnClr.text = "↺ ล้าง"
        btnClr.textSize = 11f
        btnClr.setOnClickListener {
            AutoCallState.calledItems.clear()
            txt.text = "⠿ Auto Call (0)"
            Toast.makeText(this, "ล้างประวัติแล้ว", Toast.LENGTH_SHORT).show()
        }
        row2.addView(btnGo)
        row2.addView(btnClr)

        layout.addView(txt)
        layout.addView(row1)
        layout.addView(row2)

        val flag = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(-2, -2, flag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        p.gravity = Gravity.TOP or Gravity.START
        p.x = 40
        p.y = 250

        txt.setOnTouchListener(object : View.OnTouchListener {
            var ix = 0; var iy = 0; var tx = 0f; var ty = 0f
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                if (e.action == MotionEvent.ACTION_DOWN) { ix = p.x; iy = p.y; tx = e.rawX; ty = e.rawY; return true }
                if (e.action == MotionEvent.ACTION_MOVE) { p.x = ix + (e.rawX - tx).toInt(); p.y = iy + (e.rawY - ty).toInt(); wm.updateViewLayout(layout, p); return true }
                return false
            }
        })

        AutoCallState.onUpdate = { c -> txt.post { txt.text = "⠿ Auto Call ($c)" } }
        wm.addView(layout, p)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::layout.isInitialized) wm.removeView(layout)
    }
}

object AutoCallState {
    var isRunning = false
    var isCallingNow = false
    var filterMode = "ทั้งหมด"
    var hangupDelayMs = 5000L
    val calledItems = HashSet<String>()
    var onUpdate: ((Int) -> Unit)? = null
}
