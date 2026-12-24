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
import android.os.PowerManager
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
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var rootContainer: LinearLayout
    private lateinit var dockPanel: LinearLayout
    private lateinit var miniBubble: TextView
    private var tIdx = 2; private var sIdx = 0; private var cIdx = 2

    private val timers = longArrayOf(1500L, 3000L, 5000L, 8000L)
    private val timerLabels = arrayOf("1.5วิ", "3วิ", "5วิ", "8วิ")
    private val sims = arrayOf("ปกติ", "ซิม 1", "ซิม 2")
    private val cooldowns = longArrayOf(300L, 800L, 1500L, 3000L)
    private val cooldownLabels = arrayOf("0.3วิ", "0.8วิ", "1.5วิ", "3วิ")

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
        val panelWidth = (dm.widthPixels * 0.95f).toInt()

        rootContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        miniBubble = TextView(this).apply {
            text = "📞 ${AutoCallState.calledItems.size}"; textSize = 13f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
            background = box("#991B1B", 24f, "#FCA5A5"); setTextColor(Color.WHITE)
            setPadding((16 * d).toInt(), (11 * d).toInt(), (16 * d).toInt(), (11 * d).toInt())
            visibility = View.GONE
        }

        dockPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#F59A3412"), Color.parseColor("#F5450A0A"))).apply {
                cornerRadius = 18f * d; setStroke((1.5f * d).toInt(), Color.parseColor("#FB923C"))
            }
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (13 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(panelWidth, -2)
        }

        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, (8 * d).toInt()) }
        val dragHandle = TextView(this).apply { text = "⋮ "; textSize = 18f; setTextColor(Color.parseColor("#FCA5A5")); setTypeface(null, Typeface.BOLD) }
        val miniBunny = BunnyMascotView(this).apply { layoutParams = LinearLayout.LayoutParams((42 * d).toInt(), (32 * d).toInt()).apply { setMargins(0, 0, (4 * d).toInt(), 0) } }
        val statusDot = TextView(this).apply { text = "● "; textSize = 13f; setTextColor(Color.parseColor("#FCA5A5")) }
        val statusTxt = TextView(this).apply { text = "พร้อมรันงาน"; textSize = 12f; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        val qInit = if (AutoCallState.dailyLimit > 0) "${AutoCallState.todayCount}/${AutoCallState.dailyLimit}" else "${AutoCallState.calledItems.size}"
        val subTxt = TextView(this).apply { text = "โทร $qInit • ข้าม ${AutoCallState.skippedCount}"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#FBBF24")) }
        topRow.addView(dragHandle); topRow.addView(miniBunny); topRow.addView(statusDot); topRow.addView(statusTxt); topRow.addView(subTxt)

        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, (8 * d).toInt()) } }
        fun chipBtn(label: String, bg: String = "#2B303B"): Button = Button(this).apply {
            text = label; textSize = 10f; isAllCaps = false; setTypeface(null, Typeface.BOLD)
            background = box(bg, 8f, "#475569"); setTextColor(Color.parseColor("#F1F5F9"))
            minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
            setPadding((4 * d).toInt(), (7 * d).toInt(), (4 * d).toInt(), (7 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((2 * d).toInt(), 0, (2 * d).toInt(), 0) }
        }

        val btnSimChip = chipBtn("ซิม: ปกติ").apply { setOnClickListener { sIdx = (sIdx + 1) % 3; AutoCallState.simMode = sims[sIdx]; text = "ซิม: ${sims[sIdx]}"; background = box(if (sIdx > 0) "#1D4ED8" else "#2B303B", 8f, "#475569") } }
        val btnTimeChip = chipBtn("ตัด: 5วิ").apply { setOnClickListener { tIdx = (tIdx + 1) % 4; AutoCallState.hangupDelayMs = timers[tIdx]; text = "ตัด: ${timerLabels[tIdx]}" } }
        val btnCoolChip = chipBtn("พัก: 1.5วิ").apply { setOnClickListener { cIdx = (cIdx + 1) % 4; AutoCallState.cooldownMs = cooldowns[cIdx]; text = "พัก: ${cooldownLabels[cIdx]}" } }
        val btnInChip = chipBtn("สายเข้า: หยุด").apply {
            setOnClickListener {
                AutoCallState.blockIncoming = !AutoCallState.blockIncoming
                text = if (AutoCallState.blockIncoming) "สายเข้า: ตัดทิ้ง" else "สายเข้า: หยุด"
                background = box(if (AutoCallState.blockIncoming) "#B91C1C" else "#2B303B", 8f, "#475569")
            }
        }
        
        val btnClearChip = chipBtn("↺ ล้าง", "#3F2323").apply { setOnClickListener { AutoCallState.clearHistory(this@FloatingControlService); val q = if (AutoCallState.dailyLimit > 0) "${AutoCallState.todayCount}/${AutoCallState.dailyLimit}" else "0"; subTxt.text = "โทร $q • ข้าม 0"; miniBubble.text = "📞 $q"; Toast.makeText(this@FloatingControlService, "ล้างประวัติแล้ว", Toast.LENGTH_SHORT).show() } }
        chipRow.addView(btnSimChip); chipRow.addView(btnTimeChip); chipRow.addView(btnCoolChip); chipRow.addView(btnInChip); chipRow.addView(btnClearChip)

        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, (8 * d).toInt()) } }
        fun makeTab(label: String): Button = Button(this).apply {
            text = label; textSize = 12f; isAllCaps = false; setTypeface(null, Typeface.BOLD)
            minHeight = 0; minimumHeight = 0; setPadding(0, (8 * d).toInt(), 0, (8 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((2 * d).toInt(), 0, (2 * d).toInt(), 0) }
        }
        val btnNonCod = makeTab("non COD"); val btnCod = makeTab("COD"); val btnAll = makeTab("ทั้งหมด")
        fun updateTabs(mode: String) {
            AutoCallState.filterMode = mode
            btnNonCod.background = box(if (mode == "Non-COD") "#2563EB" else "#2B303B", 9f); btnNonCod.setTextColor(if (mode == "Non-COD") Color.WHITE else Color.parseColor("#CBD5E1"))
            btnCod.background = box(if (mode == "COD") "#2563EB" else "#2B303B", 9f); btnCod.setTextColor(if (mode == "COD") Color.WHITE else Color.parseColor("#CBD5E1"))
            btnAll.background = box(if (mode == "ทั้งหมด") "#2563EB" else "#2B303B", 9f); btnAll.setTextColor(if (mode == "ทั้งหมด") Color.WHITE else Color.parseColor("#CBD5E1"))
        }
        updateTabs(AutoCallState.filterMode)
        btnNonCod.setOnClickListener { updateTabs("Non-COD") }; btnCod.setOnClickListener { updateTabs("COD") }; btnAll.setOnClickListener { updateTabs("ทั้งหมด") }
        tabRow.addView(btnNonCod); tabRow.addView(btnCod); tabRow.addView(btnAll)

        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun makeWhiteBtn(label: String): Button = Button(this).apply {
            text = label; textSize = 11f; isAllCaps = false; setTypeface(null, Typeface.BOLD)
            background = box("#F8FAFC", 9f); setTextColor(Color.parseColor("#0F172A"))
            minHeight = 0; minimumHeight = 0; setPadding(0, (10 * d).toInt(), 0, (10 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((2 * d).toInt(), 0, (2 * d).toInt(), 0) }
        }

        val btnStart = makeWhiteBtn("▶ เริ่มโทร"); val btnStop = makeWhiteBtn("⏸ หยุด"); val btnMin = makeWhiteBtn("ย่อหน้าต่าง"); val btnClose = makeWhiteBtn("ปิดถาวร")
        val flag = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(-2, -2, flag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; x = 0; y = (20 * d).toInt() }

        btnStart.setOnClickListener {
            val authKey = getSharedPreferences("AutoCallAuth", Context.MODE_PRIVATE).getString("saved_key", "") ?: ""
            if (!AutoCallState.isAuthorized && authKey.isEmpty()) { Toast.makeText(this, "กรุณาล็อกอินในแอปหลักก่อน", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            AutoCallState.batchCounter = 0
            AutoCallState.isAuthorized = true
            AutoCallState.isRunning = true
            Thread {
                try {
                    if (AutoCallState.isTrialMode) {
                        val prefs = getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE)
                        val expMs = prefs.getLong("trial_expire_ms", 0L)
                        if (System.currentTimeMillis() > expMs) {
                            AutoCallState.isRunning = false; AutoCallState.isAuthorized = false
                            AutoCallState.onAutoStop?.invoke("หมดเวลาทดลองใช้ฟรี 24 ชม. แล้ว")
                        }
                        return@Thread
                    }
                    val k = AutoCallState.activeKey
                    if (k.isNotEmpty() && k != "SPK258025") {
                        val url = java.net.URL("https", "raw." + "githubusercontent.com", "/suttipongsuksamranspk/AutoCallApp/main/keys.txt")
                        val conn = url.openConnection() as java.net.HttpURLConnection
                        conn.useCaches = false; conn.connectTimeout = 5000; conn.readTimeout = 5000
                        val netDate = conn.getHeaderFieldDate("Date", System.currentTimeMillis())
                        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(netDate))
                        val lines = conn.inputStream.bufferedReader().readLines()
                        val matched = lines.map { it.trim() }.firstOrNull { it.startsWith("$k:") || it == k }
                        if (matched == null) {
                            AutoCallState.isRunning = false; AutoCallState.isAuthorized = false
                            AutoCallState.onAutoStop?.invoke("รหัสผ่านถูกยกเลิกหรือไม่พบในระบบ")
                        } else {
                            val parts = matched.split(":")
                            val exp = if (parts.size >= 4) parts[3].trim() else ""
                            if (exp.isNotEmpty() && todayStr > exp) {
                                AutoCallState.isRunning = false; AutoCallState.isAuthorized = false
                                AutoCallState.onAutoStop?.invoke("รหัสผ่านหมดอายุแล้ว ($exp)")
                            }
                        }
                    }
                } catch (_: Exception) {}
            }.start(); AutoCallState.isCallingNow = false
            AutoCallState.emptyScrollCount = 0
            try {
                if (wakeLock == null) wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AutoCall::SmoothLock")
                if (wakeLock?.isHeld == false) wakeLock?.acquire(4 * 60 * 60 * 1000L)
            } catch (_: Exception) {}
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON; wm.updateViewLayout(rootContainer, p)
            statusDot.setTextColor(Color.parseColor("#22C55E")); statusTxt.text = "กำลังรันโทร..."
            btnStart.background = box("#16A34A", 9f); btnStart.setTextColor(Color.WHITE); miniBubble.background = box("#16A34A", 24f, "#FFFFFF")
        }

        btnStop.setOnClickListener {
            AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
            try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
            p.flags = p.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv(); wm.updateViewLayout(rootContainer, p)
            statusDot.setTextColor(Color.parseColor("#FCA5A5")); statusTxt.text = "หยุดพักชั่วคราว"
            btnStart.background = box("#F8FAFC", 9f); btnStart.setTextColor(Color.parseColor("#0F172A")); miniBubble.background = box("#991B1B", 24f, "#FCA5A5")
        }

        btnMin.setOnClickListener { dockPanel.visibility = View.GONE; miniBubble.visibility = View.VISIBLE; p.gravity = Gravity.CENTER_VERTICAL or Gravity.END; p.x = (12 * d).toInt(); p.y = 0; wm.updateViewLayout(rootContainer, p) }
        btnClose.setOnClickListener { AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}; stopSelf() }

        actionRow.addView(btnStart); actionRow.addView(btnStop); actionRow.addView(btnMin); actionRow.addView(btnClose)
        dockPanel.addView(topRow); dockPanel.addView(chipRow); dockPanel.addView(tabRow); dockPanel.addView(actionRow)
        rootContainer.addView(miniBubble); rootContainer.addView(dockPanel)

        topRow.setOnTouchListener(object : View.OnTouchListener {
            var iy = 0; var ty = 0f
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { iy = p.y; ty = e.rawY; return true }
                    MotionEvent.ACTION_MOVE -> { p.y = iy - (e.rawY - ty).toInt(); wm.updateViewLayout(rootContainer, p); return true }
                }
                return false
            }
        })

        miniBubble.setOnTouchListener(object : View.OnTouchListener {
            var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { ix = p.x; iy = p.y; tx = e.rawX; ty = e.rawY; moved = false; return true }
                    MotionEvent.ACTION_MOVE -> { val dx = (tx - e.rawX).toInt(); val dy = (e.rawY - ty).toInt(); if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true; p.x = ix + dx; p.y = iy + dy; wm.updateViewLayout(rootContainer, p); return true }
                    MotionEvent.ACTION_UP -> { if (!moved) { miniBubble.visibility = View.GONE; dockPanel.visibility = View.VISIBLE; p.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; p.x = 0; p.y = (20 * d).toInt(); wm.updateViewLayout(rootContainer, p) }; return true }
                }
                return false
            }
        })

        AutoCallState.onUpdate = { c -> subTxt.post { val q = if (AutoCallState.dailyLimit > 0) "${AutoCallState.todayCount}/${AutoCallState.dailyLimit}" else "$c"; subTxt.text = "โทร $q • ข้าม ${AutoCallState.skippedCount}"; miniBubble.text = "📞 $q" } }
        AutoCallState.onAutoStop = { r -> btnStart.post { statusDot.setTextColor(Color.parseColor("#FCA5A5")); statusTxt.text = r; btnStart.background = box("#F8FAFC", 9f); btnStart.setTextColor(Color.parseColor("#0F172A")); miniBubble.background = box("#991B1B", 24f, "#FCA5A5") } }
        wm.addView(rootContainer, p)
    }

    override fun onDestroy() { super.onDestroy(); try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}; if (::rootContainer.isInitialized) wm.removeView(rootContainer) }
}

object AutoCallState {
    var expireDate = ""
    var activeKey = ""
    var isTrialMode = false
    var isRunning = false; var isCallingNow = false; var isAuthorized = false; var autoSpeaker = true; var blockIncoming = false; var batchCounter = 0
    var filterMode = "ทั้งหมด"; var simMode = "ปกติ"; var hangupDelayMs = 5000L; var cooldownMs = 1500L
    var emptyScrollCount = 0; var skippedCount = 0; var dailyLimit = -1; var todayCount = 0
    val calledItems = java.util.HashSet<String>()
    var onUpdate: ((Int) -> Unit)? = null; var onAutoStop: ((String) -> Unit)? = null

    fun todayKey(): String = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
    fun loadHistory(ctx: Context) {
        val sp = ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE)
        calledItems.clear(); calledItems.addAll(sp.getStringSet("called", emptySet()) ?: emptySet())
        dailyLimit = ctx.getSharedPreferences("AutoCallAuth", Context.MODE_PRIVATE).getInt("daily_limit", -1)
        todayCount = sp.getInt("quota_" + todayKey(), 0)
    }
    fun addHistory(ctx: Context, key: String) {
        calledItems.add(key); todayCount++
        ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().putStringSet("called", java.util.HashSet(calledItems)).putInt("quota_" + todayKey(), todayCount).apply()
    }
    fun clearHistory(ctx: Context) { calledItems.clear(); skippedCount = 0; ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().remove("called").apply() }
}