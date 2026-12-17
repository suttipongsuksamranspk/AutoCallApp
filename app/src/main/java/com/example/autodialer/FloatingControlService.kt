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

    private var fIdx = 0
    private var tIdx = 2
    private var sIdx = 0
    private var cIdx = 2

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

        rootContainer = LinearLayout(this)
        rootContainer.orientation = LinearLayout.VERTICAL

        miniBubble = TextView(this)
        miniBubble.text = "📞"
        miniBubble.textSize = 20f
        miniBubble.gravity = Gravity.CENTER
        miniBubble.setBackgroundColor(Color.parseColor("#E53935"))
        miniBubble.setTextColor(Color.WHITE)
        miniBubble.setPadding(28, 22, 28, 22)
        miniBubble.visibility = View.GONE

        fullPanel = LinearLayout(this)
        fullPanel.orientation = LinearLayout.VERTICAL
        fullPanel.setBackgroundColor(Color.parseColor("#EB181818"))
        fullPanel.setPadding(16, 12, 16, 12)

        val headerRow = LinearLayout(this)
        headerRow.orientation = LinearLayout.HORIZONTAL
        val txt = TextView(this)
        txt.text = "⠿ Auto Call V8 (${AutoCallState.calledItems.size})  "
        txt.setTextColor(Color.WHITE)
        txt.textSize = 12f

        val btnMin = Button(this)
        btnMin.text = "—"
        btnMin.textSize = 11f
        btnMin.setOnClickListener {
            fullPanel.visibility = View.GONE
            miniBubble.visibility = View.VISIBLE
            miniBubble.setBackgroundColor(if (AutoCallState.isRunning) Color.parseColor("#43A047") else Color.parseColor("#E53935"))
        }

        val btnClose = Button(this)
        btnClose.text = "✕"
        btnClose.textSize = 11f
        btnClose.setBackgroundColor(Color.parseColor("#B71C1C"))
        btnClose.setTextColor(Color.WHITE)
        btnClose.setOnClickListener {
            AutoCallState.isRunning = false
            AutoCallState.isCallingNow = false
            Toast.makeText(this, "ปิดปุ่มลอย Auto Call แล้ว", Toast.LENGTH_SHORT).show()
            stopSelf()
        }

        headerRow.addView(txt)
        headerRow.addView(btnMin)
        headerRow.addView(btnClose)

        val row1 = LinearLayout(this)
        val btnF = Button(this)
        btnF.text = "งาน: ทั้งหมด"
        btnF.textSize = 10f
        btnF.setOnClickListener {
            fIdx = (fIdx + 1) % 3
            AutoCallState.filterMode = filters[fIdx]
            btnF.text = "งาน: ${filters[fIdx]}"
        }

        val btnS = Button(this)
        btnS.text = "ซิม: ปกติ"
        btnS.textSize = 10f
        btnS.setOnClickListener {
            sIdx = (sIdx + 1) % 3
            AutoCallState.simMode = sims[sIdx]
            btnS.text = "ซิม: ${sims[sIdx]}"
        }
        row1.addView(btnF)
        row1.addView(btnS)

        val row2 = LinearLayout(this)
        val btnT = Button(this)
        btnT.text = "ตัด: 5 วิ"
        btnT.textSize = 10f
        btnT.setOnClickListener {
            tIdx = (tIdx + 1) % 4
            AutoCallState.hangupDelayMs = timers[tIdx]
            btnT.text = "ตัด: ${timerLabels[tIdx]}"
        }

        val btnC = Button(this)
        btnC.text = "พัก: 1.5วิ"
        btnC.textSize = 10f
        btnC.setOnClickListener {
            cIdx = (cIdx + 1) % 4
            AutoCallState.cooldownMs = cooldowns[cIdx]
            btnC.text = "พัก: ${cooldownLabels[cIdx]}"
        }
        row2.addView(btnT)
        row2.addView(btnC)

        val row3 = LinearLayout(this)
        val btnSpk = Button(this)
        btnSpk.text = "🔊 ลำโพง: เปิด"
        btnSpk.textSize = 10f
        btnSpk.setOnClickListener {
            AutoCallState.autoSpeaker = !AutoCallState.autoSpeaker
            btnSpk.text = if (AutoCallState.autoSpeaker) "🔊 ลำโพง: เปิด" else "🔇 ลำโพง: ปิด"
        }

        val btnClr = Button(this)
        btnClr.text = "↺ ล้าง"
        btnClr.textSize = 10f
        btnClr.setOnClickListener {
            AutoCallState.clearHistory(this)
            txt.text = "⠿ Auto Call V8 (0)  "
            Toast.makeText(this, "ล้างประวัติถาวรแล้ว", Toast.LENGTH_SHORT).show()
        }
        row3.addView(btnSpk)
        row3.addView(btnClr)

        val btnGo = Button(this)
        btnGo.text = "▶ เริ่มโทร"
        btnGo.textSize = 12f
        btnGo.setBackgroundColor(Color.parseColor("#E53935"))
        btnGo.setTextColor(Color.WHITE)
        btnGo.setOnClickListener {
            AutoCallState.isRunning = !AutoCallState.isRunning
            AutoCallState.emptyScrollCount = 0
            btnGo.text = if (AutoCallState.isRunning) "⏸ หยุดโทร" else "▶ เริ่มโทร"
            val col = if (AutoCallState.isRunning) Color.parseColor("#43A047") else Color.parseColor("#E53935")
            btnGo.setBackgroundColor(col)
            miniBubble.setBackgroundColor(col)
        }

        fullPanel.addView(headerRow)
        fullPanel.addView(row1)
        fullPanel.addView(row2)
        fullPanel.addView(row3)
        fullPanel.addView(btnGo)

        rootContainer.addView(miniBubble)
        rootContainer.addView(fullPanel)

        val flag = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(-2, -2, flag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        p.gravity = Gravity.TOP or Gravity.START
        p.x = 30
        p.y = 200

        txt.setOnTouchListener(makeDragListener(p, false))
        miniBubble.setOnTouchListener(makeDragListener(p, true))

        AutoCallState.onUpdate = { c -> txt.post { txt.text = "⠿ Auto Call V8 ($c)  " } }
        AutoCallState.onAutoStop = { reason ->
            btnGo.post {
                btnGo.text = "▶ เริ่มโทร"
                btnGo.setBackgroundColor(Color.parseColor("#E53935"))
                miniBubble.setBackgroundColor(Color.parseColor("#E53935"))
                Toast.makeText(this, reason, Toast.LENGTH_LONG).show()
            }
        }
        wm.addView(rootContainer, p)
    }

    private fun makeDragListener(p: WindowManager.LayoutParams, isBubble: Boolean): View.OnTouchListener {
        return object : View.OnTouchListener {
            var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { ix = p.x; iy = p.y; tx = e.rawX; ty = e.rawY; moved = false; return true }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true
                        p.x = ix + dx; p.y = iy + dy
                        wm.updateViewLayout(rootContainer, p)
                        return true
python3 -c '
ns = "".join([chr(c) for c in [104,116,116,112,58,47,47,115,99,104,101,109,97,115,46,97,110,100,114,111,105,100,46,99,111,109,47,97,112,107,47,114,101,115,47,97,110,100,114,111,105,100]])
with open("app/src/main/AndroidManifest.xml", "w") as f:
    f.write(f"""<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="{ns}">
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
    <uses-permission android:name="android.permission.CALL_PHONE" />
    <uses-permission android:name="android.permission.READ_PHONE_STATE" />
    <uses-permission android:name="android.permission.ANSWER_PHONE_CALLS" />
    <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />
    <application
        android:allowBackup="true"
        android:icon="@drawable/ic_launcher_custom"
        android:roundIcon="@drawable/ic_launcher_custom"
        android:label="Auto Call ค่ายแดง"
        android:theme="@style/Theme.MaterialComponents.DayNight.DarkActionBar">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <service android:name=".FloatingControlService" android:enabled="true" android:exported="false" />
        <service
            android:name=".AutoCallAccessibilityService"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
            android:exported="true">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data android:name="android.accessibilityservice" android:resource="@xml/accessibility_service_config" />
        </service>
    </application>
</manifest>""")
'
cat << 'EOF' > app/src/main/java/com/example/autodialer/FloatingControlService.kt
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

    private var fIdx = 0
    private var tIdx = 2
    private var sIdx = 0
    private var cIdx = 2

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

        rootContainer = LinearLayout(this)
        rootContainer.orientation = LinearLayout.VERTICAL

        miniBubble = TextView(this)
        miniBubble.text = "📞"
        miniBubble.textSize = 20f
        miniBubble.gravity = Gravity.CENTER
        miniBubble.setBackgroundColor(Color.parseColor("#E53935"))
        miniBubble.setTextColor(Color.WHITE)
        miniBubble.setPadding(28, 22, 28, 22)
        miniBubble.visibility = View.GONE

        fullPanel = LinearLayout(this)
        fullPanel.orientation = LinearLayout.VERTICAL
        fullPanel.setBackgroundColor(Color.parseColor("#EB181818"))
        fullPanel.setPadding(16, 12, 16, 12)

        val headerRow = LinearLayout(this)
        headerRow.orientation = LinearLayout.HORIZONTAL
        val txt = TextView(this)
        txt.text = "⠿ Auto Call V8 (${AutoCallState.calledItems.size})  "
        txt.setTextColor(Color.WHITE)
        txt.textSize = 12f

        val btnMin = Button(this)
        btnMin.text = "—"
        btnMin.textSize = 11f
        btnMin.setOnClickListener {
            fullPanel.visibility = View.GONE
            miniBubble.visibility = View.VISIBLE
            miniBubble.setBackgroundColor(if (AutoCallState.isRunning) Color.parseColor("#43A047") else Color.parseColor("#E53935"))
        }

        val btnClose = Button(this)
        btnClose.text = "✕"
        btnClose.textSize = 11f
        btnClose.setBackgroundColor(Color.parseColor("#B71C1C"))
        btnClose.setTextColor(Color.WHITE)
        btnClose.setOnClickListener {
            AutoCallState.isRunning = false
            AutoCallState.isCallingNow = false
            Toast.makeText(this, "ปิดปุ่มลอย Auto Call แล้ว", Toast.LENGTH_SHORT).show()
            stopSelf()
        }

        headerRow.addView(txt)
        headerRow.addView(btnMin)
        headerRow.addView(btnClose)

        val row1 = LinearLayout(this)
        val btnF = Button(this)
        btnF.text = "งาน: ทั้งหมด"
        btnF.textSize = 10f
        btnF.setOnClickListener {
            fIdx = (fIdx + 1) % 3
            AutoCallState.filterMode = filters[fIdx]
            btnF.text = "งาน: ${filters[fIdx]}"
        }

        val btnS = Button(this)
        btnS.text = "ซิม: ปกติ"
        btnS.textSize = 10f
        btnS.setOnClickListener {
            sIdx = (sIdx + 1) % 3
            AutoCallState.simMode = sims[sIdx]
            btnS.text = "ซิม: ${sims[sIdx]}"
        }
        row1.addView(btnF)
        row1.addView(btnS)

        val row2 = LinearLayout(this)
        val btnT = Button(this)
        btnT.text = "ตัด: 5 วิ"
        btnT.textSize = 10f
        btnT.setOnClickListener {
            tIdx = (tIdx + 1) % 4
            AutoCallState.hangupDelayMs = timers[tIdx]
            btnT.text = "ตัด: ${timerLabels[tIdx]}"
        }

        val btnC = Button(this)
        btnC.text = "พัก: 1.5วิ"
        btnC.textSize = 10f
        btnC.setOnClickListener {
            cIdx = (cIdx + 1) % 4
            AutoCallState.cooldownMs = cooldowns[cIdx]
            btnC.text = "พัก: ${cooldownLabels[cIdx]}"
        }
        row2.addView(btnT)
        row2.addView(btnC)

        val row3 = LinearLayout(this)
        val btnSpk = Button(this)
        btnSpk.text = "🔊 ลำโพง: เปิด"
        btnSpk.textSize = 10f
        btnSpk.setOnClickListener {
            AutoCallState.autoSpeaker = !AutoCallState.autoSpeaker
            btnSpk.text = if (AutoCallState.autoSpeaker) "🔊 ลำโพง: เปิด" else "🔇 ลำโพง: ปิด"
        }

        val btnClr = Button(this)
        btnClr.text = "↺ ล้าง"
        btnClr.textSize = 10f
        btnClr.setOnClickListener {
            AutoCallState.clearHistory(this)
            txt.text = "⠿ Auto Call V8 (0)  "
            Toast.makeText(this, "ล้างประวัติถาวรแล้ว", Toast.LENGTH_SHORT).show()
        }
        row3.addView(btnSpk)
        row3.addView(btnClr)

        val btnGo = Button(this)
        btnGo.text = "▶ เริ่มโทร"
        btnGo.textSize = 12f
        btnGo.setBackgroundColor(Color.parseColor("#E53935"))
        btnGo.setTextColor(Color.WHITE)
        btnGo.setOnClickListener {
            AutoCallState.isRunning = !AutoCallState.isRunning
            AutoCallState.emptyScrollCount = 0
            btnGo.text = if (AutoCallState.isRunning) "⏸ หยุดโทร" else "▶ เริ่มโทร"
            val col = if (AutoCallState.isRunning) Color.parseColor("#43A047") else Color.parseColor("#E53935")
            btnGo.setBackgroundColor(col)
            miniBubble.setBackgroundColor(col)
        }

        fullPanel.addView(headerRow)
        fullPanel.addView(row1)
        fullPanel.addView(row2)
        fullPanel.addView(row3)
        fullPanel.addView(btnGo)

        rootContainer.addView(miniBubble)
        rootContainer.addView(fullPanel)

        val flag = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(-2, -2, flag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        p.gravity = Gravity.TOP or Gravity.START
        p.x = 30
        p.y = 200

        txt.setOnTouchListener(makeDragListener(p, false))
        miniBubble.setOnTouchListener(makeDragListener(p, true))

        AutoCallState.onUpdate = { c -> txt.post { txt.text = "⠿ Auto Call V8 ($c)  " } }
        AutoCallState.onAutoStop = { reason ->
            btnGo.post {
                btnGo.text = "▶ เริ่มโทร"
                btnGo.setBackgroundColor(Color.parseColor("#E53935"))
                miniBubble.setBackgroundColor(Color.parseColor("#E53935"))
                Toast.makeText(this, reason, Toast.LENGTH_LONG).show()
            }
        }
        wm.addView(rootContainer, p)
    }

    private fun makeDragListener(p: WindowManager.LayoutParams, isBubble: Boolean): View.OnTouchListener {
        return object : View.OnTouchListener {
            var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { ix = p.x; iy = p.y; tx = e.rawX; ty = e.rawY; moved = false; return true }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true
                        p.x = ix + dx; p.y = iy + dy
                        wm.updateViewLayout(rootContainer, p)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (isBubble && !moved) {
                            miniBubble.visibility = View.GONE
                            fullPanel.visibility = View.VISIBLE
                        }
                        return true
                    }
                }
                return false
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::rootContainer.isInitialized) wm.removeView(rootContainer)
    }
}

object AutoCallState {
    var isRunning = false
    var isCallingNow = false
    var autoSpeaker = true
    var filterMode = "ทั้งหมด"
    var simMode = "ปกติ"
    var hangupDelayMs = 5000L
    var cooldownMs = 1500L
    var emptyScrollCount = 0
    val calledItems = HashSet<String>()
    var onUpdate: ((Int) -> Unit)? = null
    var onAutoStop: ((String) -> Unit)? = null

    fun loadHistory(ctx: Context) {
        val prefs = ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE)
        val saved = prefs.getStringSet("called", emptySet()) ?: emptySet()
        calledItems.clear()
        calledItems.addAll(saved)
    }

    fun addHistory(ctx: Context, key: String) {
        calledItems.add(key)
        ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().putStringSet("called", HashSet(calledItems)).apply()
    }

    fun clearHistory(ctx: Context) {
        calledItems.clear()
        ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).edit().remove("called").apply()
    }
}
