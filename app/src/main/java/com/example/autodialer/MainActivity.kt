package com.example.autodialer

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.net.URL

class MainActivity : AppCompatActivity() {
    private val keyUrl = "https://raw.githubusercontent.com/suttipongsuksamranspk/AutoCallApp/main/keys.txt"

    private fun box(bg: String, r: Float, st: String? = null) = GradientDrawable().apply {
        val d = resources.displayMetrics.density
        setColor(Color.parseColor(bg)); cornerRadius = r * d
        if (st != null) setStroke((1 * d).toInt(), Color.parseColor(st))
    }

    private fun style(b: Button, bg: String, fg: String = "#FFFFFF") {
        val d = resources.displayMetrics.density
        b.background = box(bg, 12f); b.setTextColor(Color.parseColor(fg)); b.isAllCaps = false; b.textSize = 14f
        b.setPadding((16 * d).toInt(), (13 * d).toInt(), (16 * d).toInt(), (13 * d).toInt())
        b.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, (10 * d).toInt()) }
    }

    private fun fetchPhoneCode(): String {
        val raw = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "UNKNOWN"
        return raw.takeLast(6).uppercase()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        val d = resources.displayMetrics.density
        val prefs = getSharedPreferences("AutoCallAuth", Context.MODE_PRIVATE)
        val myId = fetchPhoneCode()

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#121212")); isFillViewport = true }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding((22 * d).toInt(), (36 * d).toInt(), (22 * d).toInt(), (30 * d).toInt()) }

        root.addView(TextView(this).apply { text = "⚡ AUTO CALL ค่ายแดง"; textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#FF5252")); gravity = Gravity.CENTER })
        root.addView(TextView(this).apply { text = "ระบบช่วยโทรอัตโนมัติ (V17 Device Lock)"; textSize = 12f; setTextColor(Color.parseColor("#AAAAAA")); gravity = Gravity.CENTER; setPadding(0, (4 * d).toInt(), 0, (20 * d).toInt()) })

        val loginCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = box("#1E1E1E", 18f, "#333333"); setPadding((20 * d).toInt(), (22 * d).toInt(), (20 * d).toInt(), (22 * d).toInt()); layoutParams = LinearLayout.LayoutParams(-1, -2) }
        val idRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = box("#252525", 10f, "#3A3A3A"); setPadding((12 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt()); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, (14 * d).toInt()) } }
        val idTxt = TextView(this).apply { text = "📱 รหัสเครื่อง: $myId"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#FFD54F")); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        val btnCopy = Button(this).apply {
            text = "คัดลอก ID"; textSize = 11f; isAllCaps = false; background = box("#37474F", 8f); setTextColor(Color.WHITE); minHeight = 0; minimumHeight = 0
            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
            setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ID", myId))
                Toast.makeText(this@MainActivity, "คัดลอกรหัสเครื่อง $myId แล้ว", Toast.LENGTH_SHORT).show()
            }
        }
        idRow.addView(idTxt); idRow.addView(btnCopy)

        val inputKey = EditText(this).apply { hint = "กรอกรหัสผ่านเข้าใช้งาน"; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); background = box("#2A2A2A", 12f, "#444444"); setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt()); setText(prefs.getString("saved_key", "")) }
        val statusTxt = TextView(this).apply { text = ""; textSize = 12f; setTextColor(Color.parseColor("#FF5252")); setPadding(0, (8 * d).toInt(), 0, (14 * d).toInt()) }
        val btnLogin = Button(this).apply { text = "เข้าสู่ระบบ (Verify Key)"; setTypeface(null, Typeface.BOLD) }; style(btnLogin, "#D32F2F")

        loginCard.addView(TextView(this).apply { text = "🔒 ยืนยันสิทธิ์ (1 รหัส / 1 เครื่อง)"; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(0, 0, 0, (12 * d).toInt()) })
        loginCard.addView(idRow); loginCard.addView(inputKey); loginCard.addView(statusTxt); loginCard.addView(btnLogin)

        val mainCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = box("#1E1E1E", 18f, "#333333"); setPadding((20 * d).toInt(), (22 * d).toInt(), (20 * d).toInt(), (22 * d).toInt()); layoutParams = LinearLayout.LayoutParams(-1, -2); visibility = View.GONE }
        mainCard.addView(TextView(this).apply { text = "✅ ยืนยันสิทธิ์สำเร็จ (ID: $myId)"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#66BB6A")); gravity = Gravity.CENTER; setPadding(0, 0, 0, (16 * d).toInt()) })

        val b1 = Button(this).apply { text = "1. อนุญาตสิทธิ์การโทรและลำโพง"; setOnClickListener { ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.MODIFY_AUDIO_SETTINGS), 101) } }; style(b1, "#2C2C2C")
        val b2 = Button(this).apply { text = "2. เปิดสิทธิ์แสดงทับแอปอื่น (Overlay)"; setOnClickListener { if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this@MainActivity)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) else Toast.makeText(this@MainActivity, "เปิดสิทธิ์แล้ว", Toast.LENGTH_SHORT).show() } }; style(b2, "#2C2C2C")
        val b3 = Button(this).apply { text = "3. เปิดสิทธิ์การเข้าถึง (Accessibility)"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }; style(b3, "#2C2C2C")
        val b4 = Button(this).apply { text = "🚀 4. เปิดปุ่มควบคุมลอยบนหน้าจอ"; setTypeface(null, Typeface.BOLD); setOnClickListener { if (Build.VERSION.SDK_INT >= 23 && Settings.canDrawOverlays(this@MainActivity)) { AutoCallState.isAuthorized = true; startService(Intent(this@MainActivity, FloatingControlService::class.java)); Toast.makeText(this@MainActivity, "เปิดปุ่มลอยแล้ว", Toast.LENGTH_SHORT).show() } else Toast.makeText(this@MainActivity, "กรุณาเปิดสิทธิ์ข้อ 2 ก่อน", Toast.LENGTH_SHORT).show() } }; style(b4, "#D32F2F")
        val bOut = Button(this).apply { text = "ออกจากระบบ / เปลี่ยนรหัสผ่าน"; setOnClickListener { prefs.edit().remove("saved_key").apply(); AutoCallState.isAuthorized = false; AutoCallState.isRunning = false; stopService(Intent(this@MainActivity, FloatingControlService::class.java)); mainCard.visibility = View.GONE; loginCard.visibility = View.VISIBLE } }; style(bOut, "#181818", "#999999")

        mainCard.addView(b1); mainCard.addView(b2); mainCard.addView(b3); mainCard.addView(b4); mainCard.addView(bOut)
        root.addView(loginCard); root.addView(mainCard); scroll.addView(root); setContentView(scroll)

        fun verify(k: String) {
            if (k.isEmpty()) { statusTxt.text = "กรุณากรอกรหัสผ่าน"; return }
            statusTxt.setTextColor(Color.parseColor("#FFD54F")); statusTxt.text = "กำลังตรวจสอบสิทธิ์และรหัสเครื่อง..."
            Thread {
                var ok = (k == "SPK258025")
                var wrongDev = false
                if (!ok) {
                    try {
                        val lines = URL(keyUrl + "?t=" + System.currentTimeMillis()).readText().lines().map { it.trim() }.filter { it.isNotEmpty() }
                        for (line in lines) {
                            if (line.contains(":")) {
                                val parts = line.split(":", limit = 2)
                                if (parts[0].trim() == k) {
                                    if (parts[1].trim().uppercase() == myId) { ok = true; break } else { wrongDev = true }
                                }
                            } else if (line == k) { ok = true; break }
                        }
                    } catch (_: Exception) {}
                }
                runOnUiThread {
                    if (ok) { prefs.edit().putString("saved_key", k).apply(); AutoCallState.isAuthorized = true; loginCard.visibility = View.GONE; mainCard.visibility = View.VISIBLE }
                    else { AutoCallState.isAuthorized = false; AutoCallState.isRunning = false; stopService(Intent(this@MainActivity, FloatingControlService::class.java)); statusTxt.setTextColor(Color.parseColor("#FF5252")); statusTxt.text = if (wrongDev) "❌ รหัสนี้ถูกล็อกกับเครื่องอื่นแล้ว (ID คุณ: $myId)" else "❌ รหัสผ่านไม่ถูกต้อง หรือถูกระงับสิทธิ์" }
                }
            }.start()
        }
        btnLogin.setOnClickListener { verify(inputKey.text.toString().trim()) }
        prefs.getString("saved_key", "")?.let { if (it.isNotEmpty()) verify(it) }
    }
}
