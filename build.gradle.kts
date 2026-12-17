plugins {
    id("com.android.application") version "8.2.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
}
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
            private lateinit var layout: LinearLayout
                private var fIdx = 0
                    private var tIdx = 1
                        private var sIdx = 0
                            private var cIdx = 1

                                private val filters = arrayOf("ทั้งหมด", "Non-COD", "COD")
                                    private val timers = longArrayOf(3000L, 5000L, 8000L)
                                        private val sims = arrayOf("ปกติ", "ซิม 1", "ซิม 2")
                                            private val cooldowns = longArrayOf(1000L, 2000L, 4000L)

                                                override fun onBind(intent: Intent?): IBinder? = null

                                                    override fun onCreate() {
                                                                super.onCreate()
                                                                        AutoCallState.loadHistory(this)
                                                                                wm = getSystemService(WINDOW_SERVICE) as WindowManager

                                                                                        layout = LinearLayout(this)
                                                                                                layout.orientation = LinearLayout.VERTICAL
                                                                                                        layout.setBackgroundColor(Color.parseColor("#EB181818"))
                                                                                                                layout.setPadding(18, 14, 18, 14)

                                                                                                                        val txt = TextView(this)
                                                                                                                                txt.text = "⠿ Auto Call V4 (${AutoCallState.calledItems.size})"
                                                                                                                                        txt.setTextColor(Color.WHITE)
                                                                                                                                                txt.textSize = 13f

                                                                                                                                                        // แถวที่ 1: กรองงาน + เลือกซิม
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

                                                                                                                                                                                                                                                        // แถวที่ 2: เวลาตัดสาย + เวลาพักระหว่างสาย
                                                                                                                                                                                                                                                                val row2 = LinearLayout(this)
                                                                                                                                                                                                                                                                        val btnT = Button(this)
                                                                                                                                                                                                                                                                                btnT.text = "ตัด: 5 วิ"
                                                                                                                                                                                                                                                                                        btnT.textSize = 10f
                                                                                                                                                                                                                                                                                                btnT.setOnClickListener {
                                                                                                                                                                                                                                                                                                                tIdx = (tIdx + 1) % 3
                                                                                                                                                                                                                                                                                                                            AutoCallState.hangupDelayMs = timers[tIdx]
                                                                                                                                                                                                                                                                                                                                        btnT.text = "ตัด: ${timers[tIdx] / 1000} วิ"
                                                                                                                                                                                                                                                                                                }

                                                                                                                                                                                                                                                                                                        val btnC = Button(this)
                                                                                                                                                                                                                                                                                                                btnC.text = "พัก: 2 วิ"
                                                                                                                                                                                                                                                                                                                        btnC.textSize = 10f
                                                                                                                                                                                                                                                                                                                                btnC.setOnClickListener {
                                                                                                                                                                                                                                                                                                                                                cIdx = (cIdx + 1) % 3
                                                                                                                                                                                                                                                                                                                                                            AutoCallState.cooldownMs = cooldowns[cIdx]
                                                                                                                                                                                                                                                                                                                                                                        btnC.text = "พัก: ${cooldowns[cIdx] / 1000} วิ"
                                                                                                                                                                                                                                                                                                                                }
                                                                                                                                                                                                                                                                                                                                        row2.addView(btnT)
                                                                                                                                                                                                                                                                                                                                                row2.addView(btnC)

                                                                                                                                                                                                                                                                                                                                                        // แถวที่ 3: เริ่ม/หยุด + ล้างประวัติ
                                                                                                                                                                                                                                                                                                                                                                val row3 = LinearLayout(this)
                                                                                                                                                                                                                                                                                                                                                                        val btnGo = Button(this)
                                                                                                                                                                                                                                                                                                                                                                                btnGo.text = "▶ เริ่มโทร"
                                                                                                                                                                                                                                                                                                                                                                                        btnGo.textSize = 11f
                                                                                                                                                                                                                                                                                                                                                                                                btnGo.setBackgroundColor(Color.parseColor("#E53935"))
                                                                                                                                                                                                                                                                                                                                                                                                        btnGo.setTextColor(Color.WHITE)
                                                                                                                                                                                                                                                                                                                                                                                                                btnGo.setOnClickListener {
                                                                                                                                                                                                                                                                                                                                                                                                                                AutoCallState.isRunning = !AutoCallState.isRunning
                                                                                                                                                                                                                                                                                                                                                                                                                                            AutoCallState.emptyScrollCount = 0
                                                                                                                                                                                                                                                                                                                                                                                                                                                        btnGo.text = if (AutoCallState.isRunning) "⏸ หยุดโทร" else "▶ เริ่มโทร"
                                                                                                                                                                                                                                                                                                                                                                                                                                                                    btnGo.setBackgroundColor(if (AutoCallState.isRunning) Color.parseColor("#43A047") else Color.parseColor("#E53935"))
                                                                                                                                                                                                                                                                                                                                                                                                                }

                                                                                                                                                                                                                                                                                                                                                                                                                        val btnClr = Button(this)
                                                                                                                                                                                                                                                                                                                                                                                                                                btnClr.text = "↺ ล้าง"
                                                                                                                                                                                                                                                                                                                                                                                                                                        btnClr.textSize = 10f
                                                                                                                                                                                                                                                                                                                                                                                                                                                btnClr.setOnClickListener {
                                                                                                                                                                                                                                                                                                                                                                                                                                                                AutoCallState.clearHistory(this)
                                                                                                                                                                                                                                                                                                                                                                                                                                                                            txt.text = "⠿ Auto Call V4 (0)"
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        Toast.makeText(this, "ล้างประวัติถาวรแล้ว", Toast.LENGTH_SHORT).show()
                                                                                                                                                                                                                                                                                                                                                                                                                                                }
                                                                                                                                                                                                                                                                                                                                                                                                                                                        row3.addView(btnGo)
                                                                                                                                                                                                                                                                                                                                                                                                                                                                row3.addView(btnClr)

                                                                                                                                                                                                                                                                                                                                                                                                                                                                        layout.addView(txt)
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                layout.addView(row1)
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        layout.addView(row2)
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                layout.addView(row3)

                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        val flag = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                val p = WindowManager.LayoutParams(-2, -2, flag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        p.gravity = Gravity.TOP or Gravity.START
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                p.x = 30
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        p.y = 220

                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                txt.setOnTouchListener(object : View.OnTouchListener {
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                var ix = 0; var iy = 0; var tx = 0f; var ty = 0f
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            override fun onTouch(v: View, e: MotionEvent): Boolean {
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                if (e.action == MotionEvent.ACTION_DOWN) { ix = p.x; iy = p.y; tx = e.rawX; ty = e.rawY; return true }
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                if (e.action == MotionEvent.ACTION_MOVE) { p.x = ix + (e.rawX - tx).toInt(); p.y = iy + (e.rawY - ty).toInt(); wm.updateViewLayout(layout, p); return true }
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                return false
                                                    }
                                                    })

                                                            AutoCallState.onUpdate = { c -> txt.post { txt.text = "⠿ Auto Call V4 ($c)" } }
                                                                    AutoCallState.onAutoStop = {
                                                                                    btnGo.post {
                                                                                                        btnGo.text = "▶ เริ่มโทร"
                                                                                                                        btnGo.setBackgroundColor(Color.parseColor("#E53935"))
                                                                                                                                        Toast.makeText(this, "โทรครบทุกรายการแล้ว!", Toast.LENGTH_LONG).show()
                                                                                    }
                                                                    }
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
                    var simMode = "ปกติ"
                        var hangupDelayMs = 5000L
                            var cooldownMs = 2000L
                                var emptyScrollCount = 0
                                    val calledItems = HashSet<String>()
                                        var onUpdate: ((Int) -> Unit)? = null
                                            var onAutoStop: (() -> Unit)? = null

                                                fun loadHistory(ctx: Context) {
                                                            val prefs = ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE)
                                                                    val saved = prefs.getStringSet("called", emptySet()) ?: emptySet()
                                                                            calledItems.clear()
                                                                                    calledItems.addAll(saved)
                                                }

                                                    fun addHistory(ctx: Context, key: String) {
                                                                calledItems.add(key)
                                                                        val prefs = ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE)
                                                                                prefs.edit().putStringSet("called", HashSet(calledItems)).apply()
                                                    }

                                                        fun clearHistory(ctx: Context) {
                                                                    calledItems.clear()
                                                                            val prefs = ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE)
                                                                                    prefs.edit().remove("called").apply()
                                                        }
}
EOF

                                                                                    }
                                                                                                                                                                                                }
                                                    }
}