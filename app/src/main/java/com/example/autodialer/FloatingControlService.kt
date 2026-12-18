package com.example.autodialer

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
    private lateinit var rootPanel: LinearLayout
    private var tIdx = 2; private var sIdx = 0

    private val timers = longArrayOf(1500L, 3000L, 5000L, 8000L)
    private val timerLabels = arrayOf("1.5วิ", "3วิ", "5วิ", "8วิ")
    private val sims = arrayOf("ปกติ", "ซิม 1", "ซิม 2")

    private fun box(bg: String, r: Float, st: String? = null) = GradientDrawable().apply {
        val d = resources.displayMetrics.density
        setColor(Color.parseColor(bg)); cornerRadius = r * d
        if (st != null) setStroke((1 * d).toInt(), Color.parseColor(st))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val d = resources.displayMetrics.density
        AutoCallState.loadHistory(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        val dm = resources.displayMetrics
        val panelWidth = (dm.widthPixels * 0.92f).toInt()

        rootPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = box("#F222262E", 16f, "#3A404D")
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())
        }

        // แถวที่ 1: จุดลาก + สถานะ + ยอดนับ
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val dragHandle = TextView(this).apply { text = "⋮  "; textSize = 18f; setTextColor(Color.parseColor("#8A93A2")); setTypeface(null, Typeface.BOLD) }
        val statusDot = TextView(this).apply { text = "● "; textSize = 14f; setTextColor(Color.parseColor("#8A93A2")) }
        val statusTxt = TextView(this).apply { text = "พร้อมทำงาน • ซิม:${AutoCallState.simMode} • ตัด:5วิ"; textSize = 12f; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD); maxLines = 1 }
        topRow.addView(dragHandle); topRow.addView(statusDot); topRow.addView(statusTxt)

        val subTxt = TextView(this).apply {
            text = "โทรแล้ว ${AutoCallState.calledItems.size} รายการ • ข้าม ${AutoCallState.skippedCount}"
            textSize = 11f; setTextColor(Color.parseColor("#A0A8B8"))
            setPadding((18 * d).toInt(), (2 * d).toInt(), 0, (10 * d).toInt())
        }

        // แถวที่ 2: ปุ่มเลือกประเภทงาน 3 ปุ่ม (non COD / COD / ทั้งหมด)
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, (10 * d).toInt()) } }
        fun makeTab(label: String): Button = Button(this).apply {
            text = label; textSize = 12f; isAllCaps = false; setTypeface(null, Typeface.BOLD)
            minHeight = 0; minimumHeight = 0; setPadding(0, (9 * d).toInt(), 0, (9 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((3 * d).toInt(), 0, (3 * d).toInt(), 0) }
        }
        val btnNonCod = makeTab("non COD")
        val btnCod = makeTab("COD")
        val btnAll = makeTab("ทั้งหมด")

        fun updateTabs(mode: String) {
            AutoCallState.filterMode = mode
            btnNonCod.background = box(if (mode == "Non-COD") "#2563EB" else "#323741", 10f)
            btnNonCod.setTextColor(if (mode == "Non-COD") Color.WHITE else Color.parseColor("#CBD5E1"))
            btnCod.background = box(if (mode == "COD") "#2563EB" else "#323741", 10f)
            btnCod.setTextColor(if (mode == "COD") Color.WHITE else Color.parseColor("#CBD5E1"))
            btnAll.background = box(if (mode == "ทั้งหมด") "#2563EB" else "#323741", 10f)
            btnAll.setTextColor(if (mode == "ทั้งหมด") Color.WHITE else Color.parseColor("#CBD5E1"))
        }
        updateTabs(AutoCallState.filterMode)
        btnNonCod.setOnClickListener { updateTabs("Non-COD") }
        btnCod.setOnClickListener { updateTabs("COD") }
        btnAll.setOnClickListener { updateTabs("ทั้งหมด") }
        tabRow.addView(btnNonCod); tabRow.addView(btnCod); tabRow.addView(btnAll)

        // แถวที่ 3: ปุ่มคำสั่งหลัก 4 ปุ่มสีขาวขอบมนตามตัวอย่าง
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun makeWhiteBtn(label: String): Button = Button(this).apply {
            text = label; textSize = 12f; isAllCaps = false; setTypeface(null, Typeface.BOLD)
            background = box("#F8FAFC", 10f); setTextColor(Color.parseColor("#1E293B"))
            minHeight = 0; minimumHeight = 0; setPadding(0, (11 * d).toInt(), 0, (11 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((3 * d).toInt(), 0, (3 * d).toInt(), 0) }
        }

        val btnStart = makeWhiteBtn("เริ่มโทร")
        val btnOpt = makeWhiteBtn("ซิม/เวลา")
        val btnStop = makeWhiteBtn("หยุด")
        val btnClose = makeWhiteBtn("ปิดหน้าต่าง")

        val flag = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(panelWidth, -2, flag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; x = 0; y = (24 * d).toInt()
        }

        btnStart.setOnClickListener {
            val authKey = getSharedPreferences("AutoCallAuth", Context.MODE_PRIVATE).getString("saved_key", "") ?: ""
            if (!AutoCallState.isAuthorized && authKey.isEmpty()) { Toast.makeText(this, "กรุณาล็อกอินในแอปหลักก่อน", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            AutoCallState.isAuthorized = true; AutoCallState.isRunning = true; AutoCallState.emptyScrollCount = 0
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON; wm.updateViewLayout(rootPanel, p)
            statusDot.setTextColor(Color.parseColor("#22C55E"))
            statusTxt.text = "กำลังรันโทร • ซิม:${AutoCallState.simMode} • ตัด:${timerLabels[tIdx]}"
            btnStart.background = box("#22C55E", 10f); btnStart.setTextColor(Color.WHITE)
        }

        btnOpt.setOnClickListener {
            sIdx = (sIdx + 1) % 3
            if (sIdx == 0) tIdx = (tIdx + 1) % 4
            AutoCallState.simMode = sims[sIdx]; AutoCallState.hangupDelayMs = timers[tIdx]
            statusTxt.text = "${if (AutoCallState.isRunning) "กำลังรันโทร" else "พร้อมทำงาน"} • ซิม:${sims[sIdx]} • ตัด:${timerLabels[tIdx]}"
        }

        btnStop.setOnClickListener {
            AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
            p.flags = p.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv(); wm.updateViewLayout(rootPanel, p)
            statusDot.setTextColor(Color.parseColor("#8A93A2"))
            statusTxt.text = "หยุดพักชั่วคราว • ซิม:${AutoCallState.simMode} • ตัด:${timerLabels[tIdx]}"
            btnStart.background = box("#F8FAFC", 10f); btnStart.setTextColor(Color.parseColor("#1E293B"))
        }

        btnClose.setOnClickListener { AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; stopSelf() }

        actionRow.addView(btnStart); actionRow.addView(btnOpt); actionRow.addView(btnStop); actionRow.addView(btnClose)
        rootPanel.addView(topRow); rootPanel.addView(subTxt); rootPanel.addView(tabRow); rootPanel.addView(actionRow)

        topRow.setOnTouchListener(object : View.OnTouchListener {
            var iy = 0; var ty = 0f
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { iy = p.y; ty = e.rawY; return true }
                    MotionEvent.ACTION_MOVE -> { p.y = iy - (e.rawY - ty).toInt(); wm.updateViewLayout(rootPanel, p); return true }
                }
                return false
            }
        })

        AutoCallState.onUpdate = { c -> subTxt.post { subTxt.text = "โทรแล้ว $c รายการ • ข้าม ${AutoCallState.skippedCount}" } }
        AutoCallState.onAutoStop = { r ->
            btnStart.post {
                statusDot.setTextColor(Color.parseColor("#8A93A2")); statusTxt.text = r
                btnStart.background = box("#F8FAFC", 10f); btnStart.setTextColor(Color.parseColor("#1E293B"))
            }
        }
        wm.addView(rootPanel, p)
    }

    override fun onDestroy() { super.onDestroy(); if (::rootPanel.isInitialized) wm.removeView(rootPanel) }
}

object AutoCallState {
    var isRunning = false; var isCallingNow = false; var isAuthorized = false; var autoSpeaker = true
    var filterMode = "ทั้งหมด"; var simMode = "ปกติ"; var hangupDelayMs = 5000L; var cooldownMs = 1500L
    var emptyScrollCount = 0; var skippedCount = 0
    val calledItems = java.util.HashSet<String>()
    var onUpdate: ((Int) -> Unit)? = null; var onAutoStop: ((String) -> Unit)? = null

    fun loadHistory(ctx: Context) { calledItems.clear(); calledItems.addAll(ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).getStringSet("called", emptySet()) ?: emptySet()) }
    fun addHistory(ctx: Context, key: String) { calledItems.add(key); ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().putStringSet("called", java.util.HashSet(calledItems)).apply() }
    fun clearHistory(ctx: Context) { calledItems.clear(); skippedCount = 0; ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().remove("called").apply() }
}
