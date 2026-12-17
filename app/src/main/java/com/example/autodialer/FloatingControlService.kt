package com.example.autodialer

import android.app.Service
import android.content.Context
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
    private lateinit var rootContainer: LinearLayout
    private lateinit var fullPanel: LinearLayout
    private lateinit var miniBubble: TextView
    private var fIdx = 0; private var tIdx = 2; private var sIdx = 0; private var cIdx = 2

    private val filters = arrayOf("ทั้งหมด", "Non-COD", "COD")
    private val timers = longArrayOf(1500L, 3000L, 5000L, 8000L)
    private val timerLabels = arrayOf("⚡1.5วิ", "3 วิ", "5 วิ", "8 วิ")
    private val sims = arrayOf("ปกติ", "ซิม 1", "ซิม 2")
    private val cooldowns = longArrayOf(300L, 800L, 1500L, 3000L)
    private val cooldownLabels = arrayOf("⚡0.3วิ", "0.8วิ", "1.5วิ", "3 วิ")

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AutoCallState.loadHistory(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        rootContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        miniBubble = TextView(this).apply {
            text = "📞"; textSize = 20f; gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#E53935")); setTextColor(Color.WHITE)
            setPadding(28, 22, 28, 22); visibility = View.GONE
        }

        fullPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#EB181818")); setPadding(16, 12, 16, 12)
        }

        val headerRow = LinearLayout(this)
        val txt = TextView(this).apply { text = "⠿ Auto Call V8 (${AutoCallState.calledItems.size})  "; setTextColor(Color.WHITE); textSize = 12f }
        val btnMin = Button(this).apply {
            text = "—"; textSize = 11f
            setOnClickListener {
                fullPanel.visibility = View.GONE; miniBubble.visibility = View.VISIBLE
                miniBubble.setBackgroundColor(if (AutoCallState.isRunning) Color.parseColor("#43A047") else Color.parseColor("#E53935"))
            }
        }
        val btnClose = Button(this).apply {
            text = "✕"; textSize = 11f; setBackgroundColor(Color.parseColor("#B71C1C")); setTextColor(Color.WHITE)
            setOnClickListener { AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; stopSelf() }
        }
        headerRow.addView(txt); headerRow.addView(btnMin); headerRow.addView(btnClose)

        val row1 = LinearLayout(this)
        val btnF = Button(this).apply { text = "งาน: ทั้งหมด"; textSize = 10f; setOnClickListener { fIdx = (fIdx + 1) % 3; AutoCallState.filterMode = filters[fIdx]; text = "งาน: ${filters[fIdx]}" } }
        val btnS = Button(this).apply { text = "ซิม: ปกติ"; textSize = 10f; setOnClickListener { sIdx = (sIdx + 1) % 3; AutoCallState.simMode = sims[sIdx]; text = "ซิม: ${sims[sIdx]}" } }
        row1.addView(btnF); row1.addView(btnS)

        val row2 = LinearLayout(this)
        val btnT = Button(this).apply { text = "ตัด: 5 วิ"; textSize = 10f; setOnClickListener { tIdx = (tIdx + 1) % 4; AutoCallState.hangupDelayMs = timers[tIdx]; text = "ตัด: ${timerLabels[tIdx]}" } }
        val btnC = Button(this).apply { text = "พัก: 1.5วิ"; textSize = 10f; setOnClickListener { cIdx = (cIdx + 1) % 4; AutoCallState.cooldownMs = cooldowns[cIdx]; text = "พัก: ${cooldownLabels[cIdx]}" } }
        row2.addView(btnT); row2.addView(btnC)

        val row3 = LinearLayout(this)
        val btnSpk = Button(this).apply { text = "🔊 ลำโพง: เปิด"; textSize = 10f; setOnClickListener { AutoCallState.autoSpeaker = !AutoCallState.autoSpeaker; text = if (AutoCallState.autoSpeaker) "🔊 ลำโพง: เปิด" else "🔇 ลำโพง: ปิด" } }
        val btnSpk = Button(this)
        btnSpk.text = "🔊 ลำโพง"
        btnSpk.textSize = 10f
        btnSpk.setOnClickListener {
            AutoCallState.autoSpeaker = !AutoCallState.autoSpeaker
            btnSpk.text = if (AutoCallState.autoSpeaker) "🔊 ลำโพง" else "🔇 ปิดลำโพง"
        }
        row3.addView(btnSpk)
        val btnClr = Button(this).apply { text = "↺ ล้าง"; textSize = 10f; setOnClickListener { AutoCallState.clearHistory(this@FloatingControlService); txt.text = "⠿ Auto Call V8 (0)  "; Toast.makeText(this@FloatingControlService, "ล้างประวัติแล้ว", Toast.LENGTH_SHORT).show() } }
        row3.addView(btnSpk); row3.addView(btnClr)

        val btnGo = Button(this).apply {
            text = "▶ เริ่มโทร"; textSize = 12f; setBackgroundColor(Color.parseColor("#E53935")); setTextColor(Color.WHITE)
            setOnClickListener {
                AutoCallState.isRunning = !AutoCallState.isRunning; AutoCallState.emptyScrollCount = 0
                text = if (AutoCallState.isRunning) "⏸ หยุดโทร" else "▶ เริ่มโทร"
                val col = if (AutoCallState.isRunning) Color.parseColor("#43A047") else Color.parseColor("#E53935")
                setBackgroundColor(col); miniBubble.setBackgroundColor(col)
            }
        }

        fullPanel.addView(headerRow); fullPanel.addView(row1); fullPanel.addView(row2); fullPanel.addView(row3); fullPanel.addView(btnGo)
        rootContainer.addView(miniBubble); rootContainer.addView(fullPanel)

        val flag = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(-2, -2, flag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; x = 30; y = 200 }

        txt.setOnTouchListener(makeDrag(p, false)); miniBubble.setOnTouchListener(makeDrag(p, true))
        AutoCallState.onUpdate = { c -> txt.post { txt.text = "⠿ Auto Call V8 ($c)  " } }
        AutoCallState.onAutoStop = { r -> btnGo.post { btnGo.text = "▶ เริ่มโทร"; btnGo.setBackgroundColor(Color.parseColor("#E53935")); miniBubble.setBackgroundColor(Color.parseColor("#E53935")); Toast.makeText(this, r, Toast.LENGTH_LONG).show() } }
        wm.addView(rootContainer, p)
    }

    private fun makeDrag(p: WindowManager.LayoutParams, isBubble: Boolean) = object : View.OnTouchListener {
        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var moved = false
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { ix = p.x; iy = p.y; tx = e.rawX; ty = e.rawY; moved = false; return true }
                MotionEvent.ACTION_MOVE -> { val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt(); if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true; p.x = ix + dx; p.y = iy + dy; wm.updateViewLayout(rootContainer, p); return true }
                MotionEvent.ACTION_UP -> { if (isBubble && !moved) { miniBubble.visibility = View.GONE; fullPanel.visibility = View.VISIBLE }; return true }
            }
            return false
        }
    }

    override fun onDestroy() { super.onDestroy(); if (::rootContainer.isInitialized) wm.removeView(rootContainer) }
}

object AutoCallState {
    var isRunning = false; var isCallingNow = false
    var autoSpeaker = true; var autoSpeaker = true
    var filterMode = "ทั้งหมด"; var simMode = "ปกติ"; var hangupDelayMs = 5000L; var cooldownMs = 1500L; var emptyScrollCount = 0
    val calledItems = mutableSetOf<String>()
    var onUpdate: ((Int) -> Unit)? = null; var onAutoStop: ((String) -> Unit)? = null

    fun loadHistory(ctx: Context) { calledItems.clear(); calledItems.addAll(ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).getStringSet("called", emptySet()) ?: emptySet()) }
    fun addHistory(ctx: Context, key: String) { calledItems.add(key); ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().putStringSet("called", calledItems.toSet()).apply() }
    fun clearHistory(ctx: Context) { calledItems.clear(); ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().remove("called").apply() }
}
