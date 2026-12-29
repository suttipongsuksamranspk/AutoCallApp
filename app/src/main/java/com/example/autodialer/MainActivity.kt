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
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.net.URL

class MainActivity : AppCompatActivity() {
    private val keyUrl = "https://raw.githubusercontent.com/suttipongsuksamranspk/AutoCallApp/main/keys.txt"

    private fun gradBox(c1: String, c2: String, r: Float, st: String? = null) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(c1), Color.parseColor(c2))
    ).apply {
        val d = resources.displayMetrics.density
        cornerRadius = r * d
        if (st != null) setStroke((1.5f * d).toInt(), Color.parseColor(st))
    }

    private fun style(b: Button, c1: String, c2: String, fg: String = "#FFFFFF", st: String? = null) {
        val d = resources.displayMetrics.density
        b.background = gradBox(c1, c2, 14f, st); b.setTextColor(Color.parseColor(fg)); b.isAllCaps = false; b.textSize = 14f
        b.setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        b.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, (10 * d).toInt()) }
    }

    private fun fetchPhoneCode(): String {
        val raw = "${Build.BRAND}_${Build.MODEL}_${Build.DEVICE}_${Build.BOARD}_${Build.HARDWARE}_${resources.displayMetrics.widthPixels}x${resources.displayMetrics.heightPixels}" ?: "UNKNOWN"
        return raw.takeLast(6).uppercase()
    }

    private fun checkOnlineUpdate(manual: Boolean = false) {
        Thread {
            try {
                val host = "raw." + "githubusercontent.com"
                val path = "/suttipongsuksamranspk/AutoCallApp/main/version.txt"
                val url = java.net.URL("https", host, path)
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.useCaches = false
                conn.setRequestProperty("Cache-Control", "no-cache")
                conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val latestVer = conn.inputStream.bufferedReader().readText().trim()
                val curVer = "V57"
                runOnUiThread {
                    if (latestVer.isNotEmpty() && latestVer != curVer) {
                        android.app.AlertDialog.Builder(this)
                            .setTitle("พบเวอร์ชันใหม่ ($latestVer)")
                            .setMessage("ต้องการดาวน์โหลดและติดตั้งอัปเดตทับทันทีหรือไม่?")
                            .setPositiveButton("อัปเดตทันที") { _, _ -> downloadAndInstallApk() }
                            .setNegativeButton("ภายหลัง", null)
                            .show()
                    } else if (manual) {
                        Toast.makeText(this, "คุณใช้งานเวอร์ชันล่าสุด ($curVer) แล้ว", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                if (manual) runOnUiThread { Toast.makeText(this, "เชื่อมต่อไม่สำเร็จ: ${e.javaClass.simpleName}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun downloadAndInstallApk() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, "กรุณาเปิดอนุญาตติดตั้งแอปที่ไม่รู้จักก่อน แล้วกดอัปเดตอีกครั้ง", Toast.LENGTH_LONG).show()
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:$packageName")))
            return
        }
        Toast.makeText(this, "กำลังดาวน์โหลดอัปเดต กรุณารอสักครู่...", Toast.LENGTH_LONG).show()
        Thread {
            try {
                val dHost = "github" + ".com"
                val url = java.net.URL("https", dHost, "/suttipongsuksamranspk/AutoCallApp/releases/download/latest/app-debug.apk")
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                val file = java.io.File(cacheDir, "update.apk")
                conn.inputStream.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
                val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runOnUiThread { startActivity(intent) }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "ดาวน์โหลดไม่สำเร็จ: ${e.javaClass.simpleName}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checkOnlineUpdate(false)
        supportActionBar?.hide()
        val d = resources.displayMetrics.density
        val prefs = getSharedPreferences("AutoCallAuth", Context.MODE_PRIVATE)
        val myId = fetchPhoneCode()

        val frame = FrameLayout(this)
        frame.addView(SunriseBgView(this), FrameLayout.LayoutParams(-1, -1))
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.TRANSPARENT); isFillViewport = true }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding((22 * d).toInt(), (28 * d).toInt(), (22 * d).toInt(), (30 * d).toInt()) }

        val mascot = BunnyMascotView(this).apply { layoutParams = LinearLayout.LayoutParams((200 * d).toInt(), (155 * d).toInt()).apply { setMargins(0, 0, 0, (4 * d).toInt()) } }
        root.addView(mascot)

        val badge = TextView(this).apply { text = "  J&T RED EDITION • PRO RIDER V57  "; textSize = 10f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); background = gradBox("#991B1B", "#450A0A", 20f, "#FCA5A5"); setPadding((12 * d).toInt(), (4 * d).toInt(), (12 * d).toInt(), (4 * d).toInt()) }
        root.addView(badge)
        root.addView(TextView(this).apply { text = "⚡ AUTO CALL ค่ายแดง"; textSize = 23f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, (8 * d).toInt(), 0, (16 * d).toInt()) })

        val loginCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = gradBox("#EB181818", "#F50F0F0F", 20f, "#FCA5A5"); setPadding((20 * d).toInt(), (22 * d).toInt(), (20 * d).toInt(), (22 * d).toInt()); layoutParams = LinearLayout.LayoutParams(-1, -2) }
        val idRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = gradBox("#2B1111", "#1C0B0B", 12f, "#EF4444"); setPadding((14 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt()); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, (14 * d).toInt()) } }
        val idTxt = TextView(this).apply { text = "📱 รหัสเครื่อง: $myId"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#FFD54F")); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        val btnCopy = Button(this).apply {
            text = "คัดลอก ID"; textSize = 11f; isAllCaps = false; background = gradBox("#DC2626", "#991B1B", 8f); setTextColor(Color.WHITE); minHeight = 0; minimumHeight = 0
            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
            setOnClickListener { (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ID", myId)); Toast.makeText(this@MainActivity, "คัดลอกรหัสเครื่อง $myId แล้ว", Toast.LENGTH_SHORT).show() }
        }
        idRow.addView(idTxt); idRow.addView(btnCopy)

        val inputKey = EditText(this).apply { hint = "กรอกรหัสผ่านเข้าใช้งาน"; if (AutoCallState.isAuthorized) visibility = View.GONE; setHintTextColor(Color.parseColor("#9CA3AF")); setTextColor(Color.WHITE); background = gradBox("#262626", "#1C1C1C", 12f, "#525252"); setPadding((14 * d).toInt(), (13 * d).toInt(), (14 * d).toInt(), (13 * d).toInt()); setText(prefs.getString("saved_key", "")) }
        val statusTxt = TextView(this).apply { text = ""; textSize = 12f; setTextColor(Color.parseColor("#FCA5A5")); setPadding(0, (8 * d).toInt(), 0, (14 * d).toInt()) }
        val btnLogin = Button(this).apply { text = "เข้าสู่ระบบ (Verify Key)"; if (AutoCallState.isAuthorized) visibility = View.GONE; setTypeface(null, Typeface.BOLD) }; style(btnLogin, "#DC2626", "#991B1B", "#FFFFFF", "#FCA5A5")
        loginCard.addView(TextView(this).apply { text = if (AutoCallState.isAuthorized) "✅ ปลดล็อกสิทธิ์พร้อมใช้งานแล้ว" else "🔒 ยืนยันสิทธิ์ (1 รหัส / 1 เครื่อง)"; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(0, 0, 0, (12 * d).toInt()) })
        loginCard.addView(idRow); loginCard.addView(inputKey); loginCard.addView(statusTxt); loginCard.addView(btnLogin)

        val mainCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = gradBox("#EB181818", "#F50F0F0F", 20f, "#FCA5A5"); setPadding((20 * d).toInt(), (20 * d).toInt(), (20 * d).toInt(), (20 * d).toInt()); layoutParams = LinearLayout.LayoutParams(-1, -2); visibility = View.GONE }
        mainCard.addView(TextView(this).apply { text = "✅ ยืนยันสิทธิ์สำเร็จ (ID: $myId)"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#69F0AE")); gravity = Gravity.CENTER; setPadding(0, 0, 0, (14 * d).toInt()) })

        val b1 = Button(this).apply { text = "📞  1. อนุญาตสิทธิ์การโทรและลำโพง"; setOnClickListener { ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG, Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG, Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.MODIFY_AUDIO_SETTINGS), 101) } }; style(b1, "#2A2A2A", "#1F1F1F", "#FFFFFF", "#4B5563")
        val b2 = Button(this).apply { text = "🪟  2. เปิดสิทธิ์แสดงทับแอปอื่น (Overlay)"; setOnClickListener { if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this@MainActivity)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) else Toast.makeText(this@MainActivity, "เปิดสิทธิ์แล้ว", Toast.LENGTH_SHORT).show() } }; style(b2, "#2A2A2A", "#1F1F1F", "#FFFFFF", "#4B5563")
        val b3 = Button(this).apply { text = "⚙️  3. เปิดสิทธิ์การเข้าถึง (Accessibility)"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }; style(b3, "#2A2A2A", "#1F1F1F", "#FFFFFF", "#4B5563")
        val b4 = Button(this).apply { text = "🚀  4. เปิดแถบควบคุมลอยบนหน้าจอ"; setTypeface(null, Typeface.BOLD); setOnClickListener { if (Build.VERSION.SDK_INT >= 23 && Settings.canDrawOverlays(this@MainActivity)) { AutoCallState.isAuthorized = true; startService(Intent(this@MainActivity, FloatingControlService::class.java)); Toast.makeText(this@MainActivity, "เปิดแถบควบคุมแล้ว", Toast.LENGTH_SHORT).show() } else Toast.makeText(this@MainActivity, "กรุณาเปิดสิทธิ์ข้อ 2 ก่อน", Toast.LENGTH_SHORT).show() } }; style(b4, "#DC2626", "#991B1B", "#FFFFFF", "#FCA5A5")
        val btnAdminFinal = Button(this).apply { text = "👑 โหมดผู้ดูแลระบบ (Admin Panel)"; textSize = 14f; isAllCaps = false; setTextColor(Color.BLACK); setTypeface(null, Typeface.BOLD); background = GradientDrawable().apply { setColor(Color.parseColor("#FACC15")); cornerRadius = 12f * d }; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, (10 * d).toInt(), 0, 0) }; val curK = getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).getString("saved_key", "") ?: ""; visibility = View.VISIBLE; visibility = View.VISIBLE; visibility = if (android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ANDROID_ID).hashCode().toString(36).uppercase().takeLast(6).padStart(6, 'X') == "4X2483" || AutoCallState.activeKey.equals("toeyspk", true)) View.VISIBLE else View.GONE; setOnClickListener { AdminPanelDialog.show(this@MainActivity) } }
            root.addView(btnAdminFinal)
            val bOut = Button(this).apply { text = "ออกจากระบบ / เปลี่ยนรหัสผ่าน"; post { val vg = parent as? android.view.ViewGroup; if (vg != null && vg.findViewWithTag<android.view.View>("adm523") == null) { val b = Button(context).apply { tag = "adm523"; val aid = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: ""; val devCode = aid.hashCode().toString(36).uppercase().takeLast(6).padStart(6, 'X'); val savedK = context.getSharedPreferences("AutoCallPrefs", android.content.Context.MODE_PRIVATE).getString("saved_key", "") ?: ""; visibility = if (vg.toString().contains("4X2483") || (0 until vg.childCount).any { (vg.getChildAt(it) as? TextView)?.text?.contains("4X2483") == true } || AutoCallState.activeKey.equals("toeyspk", true)) View.VISIBLE else View.GONE; text = "👑 โหมดผู้ดูแลระบบ (Admin Panel)"; textSize = 14f; isAllCaps = false; setTextColor(Color.BLACK); setTypeface(null, Typeface.BOLD); background = GradientDrawable().apply { setColor(Color.parseColor("#FACC15")); cornerRadius = 12f * context.resources.displayMetrics.density }; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, (10 * context.resources.displayMetrics.density).toInt()) }; setOnClickListener { AdminPanelDialog.show(context) } }; vg.addView(b, vg.indexOfChild(this)) } }; setOnClickListener { prefs.edit().remove("saved_key").apply(); AutoCallState.isAuthorized = false; AutoCallState.isRunning = false; stopService(Intent(this@MainActivity, FloatingControlService::class.java)); mainCard.visibility = View.GONE; loginCard.visibility = View.VISIBLE } }; style(bOut, "#181818", "#121212", "#9CA3AF", "#374151")

        mainCard.addView(b1)
        val noticeTxt = TextView(this).apply {
            text = "📢 กำลังโหลดประกาศล่าสุด..."
            textSize = 12.5f
            setTextColor(Color.parseColor("#FDE047"))
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
            background = GradientDrawable().apply { setColor(Color.parseColor("#450A0A")); cornerRadius = 10f * d }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, (10 * d).toInt(), 0, 0) }
        }
        root.addView(noticeTxt)
        Thread {
            try {
                val u = java.net.URL("https", "raw." + "githubusercontent.com", "/suttipongsuksamranspk/AutoCallApp/main/notice.txt")
                val c = u.openConnection() as java.net.HttpURLConnection; c.useCaches = false
                val msg = c.inputStream.bufferedReader().readText().trim()
                if (msg.isNotEmpty()) runOnUiThread { noticeTxt.text = msg }
            } catch (_: Exception) { runOnUiThread { noticeTxt.visibility = View.GONE } }
        }.start()

        val btnTrial = Button(this).apply {
            if (AutoCallState.isAuthorized) visibility = View.GONE
            text = "🎁 ทดลองใช้ฟรี 24 ชั่วโมง (15 สาย)"; visibility = View.GONE
            textSize = 13.5f; isAllCaps = false; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply { setColor(Color.parseColor("#0D9488")); cornerRadius = 12f * d }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, (8 * d).toInt(), 0, 0) }
            setOnClickListener {
                val prefs = getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE)
                val usedKey = "trial_used_device"
                if (prefs.getBoolean(usedKey, false)) {
                    Toast.makeText(this@MainActivity, "❌ เครื่องนี้เคยรับสิทธิ์ทดลองใช้ฟรีไปแล้ว", Toast.LENGTH_LONG).show()
                } else {
                    val expMs = System.currentTimeMillis() + 86400000L
                    prefs.edit().putBoolean(usedKey, true).putLong("trial_expire_ms", expMs).putString("saved_key", "TRIAL_24H").putString("saved_exp", "ทดลองใช้ 24 ชม.").apply()
                    AutoCallState.isAuthorized = true; AutoCallState.isTrialMode = true; AutoCallState.dailyLimit = 15
                    AutoCallState.expireDate = "ทดลองใช้ 24 ชม."
                    Toast.makeText(this@MainActivity, "✅ เปิดสิทธิ์ทดลองใช้ฟรี 24 ชม. (15 สาย) สำเร็จ!", Toast.LENGTH_LONG).show()
                    recreate()
                }
            }
        }
        root.addView(btnTrial)

        val btnContact = Button(this).apply {
            text = "💬 ติดต่อแอดมิน / ซื้อรหัสผ่าน (ก๊อปปี้ ID อัตโนมัติ)"
            textSize = 13.5f; isAllCaps = false; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply { setColor(Color.parseColor("#16A34A")); cornerRadius = 12f * d }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, (8 * d).toInt(), 0, 0) }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                val idTxt = getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).getString("hw_id", "DEVICE") ?: "DEVICE"
                cm.setPrimaryClip(android.content.ClipData.newPlainText("DeviceID", idTxt))
                Toast.makeText(this@MainActivity, "คัดลอกรหัสเครื่อง [$idTxt] แล้ว! นำไปวางส่งให้แอดมินได้เลย", Toast.LENGTH_LONG).show()
            }
        }
        root.addView(btnContact)
        val btnUpdate = Button(this).apply {
            text = "🔄 เช็กอัปเดตออนไลน์"
            textSize = 14f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply { setColor(Color.parseColor("#0369A1")); cornerRadius = 12f * d }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, (10 * d).toInt(), 0, 0) }
            setOnClickListener { checkOnlineUpdate(true) }
        }
        root.addView(btnUpdate)

        val btnClickMode = Button(this).apply {
            val prefsMode = getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE)
            val brand = android.os.Build.MANUFACTURER.uppercase()
            if (!prefsMode.contains("click_mode")) {
                val autoMode = if (brand.contains("OPPO") || brand.contains("REALME") || brand.contains("VIVO")) 1 else 0
                prefsMode.edit().putInt("click_mode", autoMode).apply()
            }
            fun updateModeText() {
                val m = prefsMode.getInt("click_mode", 0)
                val label = when (m) {
                    1 -> "🎯 โหมดเจาะปุ่มตรง (OPPO/Vivo)"
                    2 -> "👆 โหมดแตะพิกัดหน้าจอ"
                    else -> "⚡ โหมดผสมอัตโนมัติ ($brand)"
                }
                text = "โหมดกดโทร: $label"
            }
            updateModeText()
            textSize = 13f; isAllCaps = false; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply { setColor(Color.parseColor("#1E3A8A")); cornerRadius = 10f * d }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, (8 * d).toInt(), 0, 0) }
            setOnClickListener {
                val next = (prefsMode.getInt("click_mode", 0) + 1) % 3
                prefsMode.edit().putInt("click_mode", next).apply()
                updateModeText()
            }
        }
        root.addView(btnClickMode)
        val btnAdminV503 = Button(this).apply { text = "👑 โหมดผู้ดูแลระบบ (Admin Panel)"; textSize = 14f; isAllCaps = false; setTextColor(Color.BLACK); setTypeface(null, Typeface.BOLD); background = GradientDrawable().apply { setColor(Color.parseColor("#FACC15")); cornerRadius = 12f * d }; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, (8 * d).toInt(), 0, 0) }; val curK = getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).getString("saved_key", "") ?: ""; visibility = View.VISIBLE; visibility = View.VISIBLE; visibility = if (android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ANDROID_ID).hashCode().toString(36).uppercase().takeLast(6).padStart(6, 'X') == "4X2483" || AutoCallState.activeKey.equals("toeyspk", true)) View.VISIBLE else View.GONE; setOnClickListener { AdminPanelDialog.show(this@MainActivity) } }
        root.addView(btnAdminV503)
        val btnAdmin = Button(this).apply { text = "👑 โหมดผู้ดูแลระบบ (Admin Panel)"; textSize = 14f; isAllCaps = false; setTextColor(Color.BLACK); setTypeface(null, Typeface.BOLD); background = GradientDrawable().apply { setColor(Color.parseColor("#FACC15")); cornerRadius = 12f * d }; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, (8 * d).toInt(), 0, 0) }; visibility = if (AutoCallState.isAuthorized && (AutoCallState.activeKey == "toeyspk" || getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).getString("saved_key", "") == "toeyspk")) View.VISIBLE else View.GONE; visibility = View.VISIBLE; visibility = if (android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ANDROID_ID).hashCode().toString(36).uppercase().takeLast(6).padStart(6, 'X') == "4X2483" || AutoCallState.activeKey.equals("toeyspk", true)) View.VISIBLE else View.GONE; setOnClickListener { AdminPanelDialog.show(this@MainActivity) } }
        root.addView(btnAdmin); mainCard.addView(b2); mainCard.addView(b3); mainCard.addView(b4); mainCard.addView(bOut)
        root.addView(loginCard); root.addView(mainCard); scroll.addView(root); frame.addView(scroll); setContentView(frame)

        fun verify(k: String) {
            if (k.isEmpty()) { statusTxt.text = "กรุณากรอกรหัสผ่าน"; return }
            statusTxt.setTextColor(Color.parseColor("#FFD54F")); statusTxt.text = "กำลังตรวจสอบสิทธิ์และรหัสเครื่อง..."
            Thread {
                var ok = (k == "toeyspk"); var wrongDev = false
                if (!ok) {
                    try {
                        for (line in URL(keyUrl + "?t=" + System.currentTimeMillis()).readText().lines()) {
                            val t = line.trim(); if (t.isEmpty()) continue
                            if (t.contains(":")) {
                                val parts = t.split(":", limit = 2)
                                if (parts[0].trim() == k) { if (parts[1].trim().uppercase() == myId) { ok = true; break } else wrongDev = true }
                            } else if (t == k) { ok = true; break }
                        }
                    } catch (_: Exception) {}
                }
                runOnUiThread {
                    if (ok) { prefs.edit().putString("saved_key", k).apply(); AutoCallState.isAuthorized = true; loginCard.visibility = View.GONE; mainCard.visibility = View.VISIBLE }
                    else { AutoCallState.isAuthorized = false; AutoCallState.isRunning = false; stopService(Intent(this@MainActivity, FloatingControlService::class.java)); statusTxt.setTextColor(Color.parseColor("#FCA5A5")); statusTxt.text = if (wrongDev) "❌ รหัสนี้ถูกล็อกกับเครื่องอื่นแล้ว (ID คุณ: $myId)" else "❌ รหัสผ่านไม่ถูกต้อง หรือถูกระงับสิทธิ์" }
                }
            }.start()
        }
        btnLogin.setOnClickListener { verify(inputKey.text.toString().trim()) }
        prefs.getString("saved_key", "")?.let { if (it.isNotEmpty()) verify(it) }
    }
}