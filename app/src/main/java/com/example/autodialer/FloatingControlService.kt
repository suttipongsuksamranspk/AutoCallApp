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
    private lateinit var rootContainer: LinearLayout
    private lateinit var fullPanel: LinearLayout
    private lateinit var miniBubble: TextView
    private var fIdx = 0; private var tIdx = 2; private var sIdx = 0; private var cIdx = 2

    private val jobTypes = arrayOf("ทั้งหมด", "Non-COD", "COD")
    private val timers = longArrayOf(1500L, 3000L, 5000L, 8000L)
    private val timerLabels = arrayOf("⚡1.5วิ", "3 วิ", "5 วิ", "8 วิ")
    private val sims = arrayOf("ปกติ", "ซิม 1", "ซิม 2")
    private val cooldowns = longArrayOf(300L, 800L, 1500L, 3000L)
    private val cooldownLabels = arrayOf("⚡0.3วิ", "0.8วิ", "1.5วิ", "3 วิ")

    private fun pill(bg: String, r: Float = 10f, st: String? = null) = GradientDrawable().apply {
        val d = resources.displayMetrics.density
        setColor(Color.parseColor(bg)); cornerRadius = r * d
        if (st != null) setStroke((1 * d).toInt(), Color.parseColor(st))
    }

    private fun miniBtn(label: String, bg: String = "#2B2B2B", fg: String = "#FFFFFF"): Button {
        val d = resources.displayMetrics.density
        return Button(this).apply {
            text = label; textSize = 10f; isAllCaps = false; background = pill(bg, 8f, "#444444"); setTextColor(Color.parseColor(fg))
            minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
            setPadding((10 * d).toInt(), (7 * d).toInt(), (10 * d).toInt(), (7 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt()) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val d = resources.displayMetrics.density
        AutoCallState.loadHistory(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        rootContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        miniBubble = TextView(this).apply {
            text = "📞"; textSize = 18f; gravity = Gravity.CENTER; background = pill("#E53935", 28f, "#FFFFFF")
            setTextColor(Color.WHITE); setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (12 * d).toInt()); visibility = View.GONE
        }

        fullPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = pill("#EE161616", 16f, "#444444")
            setPadding((10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt())
        }

        val headerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, (4 * d).toInt()) }
        val txt = TextView(this).apply { text = "⠿ V21 โทร:${AutoCallState.calledItems.size} ข้าม:${AutoCallState.skippedCount} "; setTextColor(Color.parseColor("#FFD54F")); setTypeface(null, Typeface.BOLD); textSize = 11f }
        val btnMin = Button(this).apply {
            text = "—"; textSize = 11f; background = pill("#333333", 8f); setTextColor(Color.WHITE); minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
            setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
            setOnClickListener { fullPanel.visibility = View.GONE; miniBubble.visibility = View.VISIBLE; miniBubble.background = pill(if (AutoCallState.isRunning) "#43A047" else "#E53935", 28f, "#FFFFFF") }
        }
        val btnClose = Button(this).apply {
            text = "✕"; textSize = 11f; background = pill("#B71C1C", 8f); setTextColor(Color.WHITE); minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
            setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
            setOnClickListener { AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; stopSelf() }
        }
        headerRow.addView(txt); headerRow.addView(btnMin); headerRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams((4 * d).toInt(), 1) }); headerRow.addView(btnClose)

        val row1 = LinearLayout(this).apply {
            addView(miniBtn("งาน: ทั้งหมด").apply { setOnClickListener { fIdx = (fIdx + 1) % 3; AutoCallState.filterMode = jobTypes[fIdx]; text = "งาน: ${jobTypes[fIdx]}"; background = pill(if (fIdx == 1) "#2E7D32" else if (fIdx == 2) "#EF6C00" else "#2B2B2B", 8f, "#444444") } })
            addView(miniBtn("ซิม: ปกติ").apply { setOnClickListener { sIdx = (sIdx + 1) % 3; AutoCallState.simMode = sims[sIdx]; text = "ซิม: ${sims[sIdx]}" } })
        }
        val row2 = LinearLayout(this).apply {
            addView(miniBtn("ตัด: 5 วิ").apply { setOnClickListener { tIdx = (tIdx + 1) % 4; AutoCallState.hangupDelayMs = timers[tIdx]; text = "ตัด: ${timerLabels[tIdx]}" } })
            addView(miniBtn("พัก: 1.5วิ").apply { setOnClickListener { cIdx = (cIdx + 1) % 4; AutoCallState.cooldownMs = cooldowns[cIdx]; text = "พัก: ${cooldownLabels[cIdx]}" } })
        }
        val row3 = LinearLayout(this).apply {
            addView(miniBtn("🔊 ลำโพง: เปิด").apply { setOnClickListener { AutoCallState.autoSpeaker = !AutoCallState.autoSpeaker; text = if (AutoCallState.autoSpeaker) "🔊 ลำโพง: เปิด" else "🔇 ลำโพง: ปิด" } })
            addView(miniBtn("✍️ เซ็น: ปิด").apply { setOnClickListener { AutoCallState.autoSign = !AutoCallState.autoSign; text = if (AutoCallState.autoSign) "✍️ เซ็น: เปิด" else "✍️ เซ็น: ปิด"; background = pill(if (AutoCallState.autoSign) "#1565C0" else "#2B2B2B", 8f, "#444444") } })
            addView(miniBtn("↺ ล้าง", "#263238", "#80CBC4").apply { setOnClickListener { AutoCallState.clearHistory(this@FloatingControlService); txt.text = "⠿ V21 โทร:0 ข้าม:0 "; Toast.makeText(this@FloatingControlService, "ล้างประวัติแล้ว", Toast.LENGTH_SHORT).show() } })
        }

        val flag = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(-2, -2, flag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; x = 30; y = 180 }

        val btnGo = Button(this).apply {
            text = "▶ เริ่มโทร"; textSize = 12f; isAllCaps = false; setTypeface(null, Typeface.BOLD); background = pill("#E53935", 10f); setTextColor(Color.WHITE)
            minHeight = 0; minimumHeight = 0; setPadding((12 * d).toInt(), (9 * d).toInt(), (12 * d).toInt(), (9 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins((3 * d).toInt(), (5 * d).toInt(), (3 * d).toInt(), (2 * d).toInt()) }
            setOnClickListener {
                val authKey = getSharedPreferences("AutoCallAuth", Context.MODE_PRIVATE).getString("saved_key", "") ?: ""
                if (!AutoCallState.isAuthorized && authKey.isEmpty()) { Toast.makeText(this@FloatingControlService, "กรุณาล็อกอินในแอปหลักก่อน", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                AutoCallState.isAuthorized = true
                AutoCallState.isRunning = !AutoCallState.isRunning; AutoCallState.emptyScrollCount = 0
                if (AutoCallState.isRunning) p.flags = p.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON else p.flags = p.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
                wm.updateViewLayout(rootContainer, p)
                text = if (AutoCallState.isRunning) "⏸ หยุดโทร" else "▶ เริ่มโทร"
                val col = if (AutoCallState.isRunning) "#43A047" else "#E53935"
                background = pill(col, 10f); miniBubble.background = pill(col, 28f, "#FFFFFF")
            }
        }

        fullPanel.addView(headerRow); fullPanel.addView(row1); fullPanel.addView(row2); fullPanel.addView(row3); fullPanel.addView(btnGo)
        rootContainer.addView(miniBubble); rootContainer.addView(fullPanel)

        txt.setOnTouchListener(makeDrag(p, false)); miniBubble.setOnTouchListener(makeDrag(p, true))
        AutoCallState.onUpdate = { c -> txt.post { txt.text = "⠿ V21 โทร:$c ข้าม:${AutoCallState.skippedCount} " } }
        AutoCallState.onAutoStop = { r -> btnGo.post { btnGo.text = "▶ เริ่มโทร"; btnGo.background = pill("#E53935", 10f); miniBubble.background = pill("#E53935", 28f, "#FFFFFF"); Toast.makeText(this, r, Toast.LENGTH_LONG).show() } }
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
    var isRunning = false; var isCallingNow = false; var isAuthorized = false; var autoSpeaker = true; var autoSign = false
    var filterMode = "ทั้งหมด"; var simMode = "ปกติ"; var hangupDelayMs = 5000L; var cooldownMs = 1500L
    var emptyScrollCount = 0; var skippedCount = 0
    val calledItems = java.util.HashSet<String>()
    var onUpdate: ((Int) -> Unit)? = null; var onAutoStop: ((String) -> Unit)? = null
    var onTriggerSign: (() -> Unit)? = null

    fun loadHistory(ctx: Context) { calledItems.clear(); calledItems.addAll(ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).getStringSet("called", emptySet()) ?: emptySet()) }
    fun addHistory(ctx: Context, key: String) { calledItems.add(key); ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().putStringSet("called", java.util.HashSet(calledItems)).apply() }
    fun clearHistory(ctx: Context) { calledItems.clear(); skippedCount = 0; ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().remove("called").apply() }
}
