package com.example.autodialer

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.Base64
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AdminPanelDialog {
    private const val OWNER = "suttipongsuksamranspk"
    private const val REPO = "AutoCallApp"

    fun show(ctx: Context) {
        val prefs = ctx.getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE)
        val d = ctx.resources.displayMetrics.density

        val scroll = ScrollView(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt())
            setBackgroundColor(Color.parseColor("#18181B"))
        }
        scroll.addView(root)

        fun label(t: String) = TextView(ctx).apply {
            text = t; textSize = 13f; setTextColor(Color.parseColor("#FDE047")); setTypeface(null, Typeface.BOLD)
            setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
        }

        fun input(hintTxt: String, defVal: String = "") = EditText(ctx).apply {
            hint = hintTxt; setText(defVal); textSize = 14f; setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
            background = GradientDrawable().apply { setColor(Color.parseColor("#27272A")); cornerRadius = 8f * d }
        }

        fun actionBtn(txt: String, col: String, onClick: () -> Unit) = Button(ctx).apply {
            text = txt; textSize = 13.5f; isAllCaps = false; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply { setColor(Color.parseColor(col)); cornerRadius = 10f * d }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, (8 * d).toInt(), 0, 0) }
            setOnClickListener { onClick() }
        }

        root.addView(TextView(ctx).apply {
            text = "👑 ระบบผู้ดูแล (Admin Panel)"; textSize = 18f; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD)
        })

        root.addView(label("1. GitHub Token (ghp_...)"))
        val edtToken = input("วาง GitHub Token ของคุณที่นี่", prefs.getString("gh_token", "") ?: "")
        root.addView(edtToken)
        root.addView(actionBtn("💾 บันทึก Token ลงเครื่อง", "#2563EB") {
            prefs.edit().putString("gh_token", edtToken.text.toString().trim()).apply()
            Toast.makeText(ctx, "✅ บันทึก Token เรียบร้อยแล้ว", Toast.LENGTH_SHORT).show()
        })

        root.addView(label("2. แก้ไขป้ายประกาศออนไลน์ (notice.txt)"))
        val edtNotice = input("พิมพ์ข้อความประกาศถึงลูกค้าทุกคน")
        root.addView(edtNotice)
        root.addView(actionBtn("📢 อัปเดตประกาศทันที", "#D97706") {
            val tk = edtToken.text.toString().trim()
            val msg = edtNotice.text.toString().trim()
            if (tk.isEmpty() || msg.isEmpty()) {
                Toast.makeText(ctx, "กรุณากรอก Token และข้อความประกาศ", Toast.LENGTH_SHORT).show(); return@actionBtn
            }
            updateGithubFile(ctx, tk, "notice.txt", msg + "\n", "Admin update notice") {
                Toast.makeText(ctx, "✅ อัปเดตป้ายประกาศออนไลน์สำเร็จ!", Toast.LENGTH_LONG).show()
            }
        })

        root.addView(label("3. สร้าง Key / ต่ออายุลูกค้า (keys.txt)"))
        val edtKey = input("รหัสผ่านลูกค้า (เช่น DRIVER01)")
        val edtDev = input("รหัสเครื่อง 6 หลัก (เช่น 4X2483 - เว้นว่างได้)")
        val edtLim = input("จำนวนสายต่อวัน (เช่น 50 - เว้นว่าง=ไม่จำกัด)")
        val edtExp = input("วันหมดอายุ (เช่น 2027-01-31 - เว้นว่าง=ถาวร)")
        root.addView(edtKey); root.addView(edtDev); root.addView(edtLim); root.addView(edtExp)

        val txtKeyList = TextView(ctx).apply {
            text = "กำลังโหลดรายชื่อ Key..."; textSize = 12.5f; setTextColor(Color.parseColor("#A1A1AA"))
            setPadding(0, (10 * d).toInt(), 0, (6 * d).toInt())
        }

        fun loadCurrentData() {
            Thread {
                try {
                    val n = URL("https", "raw." + "githubusercontent.com", "/$OWNER/$REPO/main/notice.txt").readText().trim()
                    val k = URL("https", "raw." + "githubusercontent.com", "/$OWNER/$REPO/main/keys.txt").readText().trim()
                    (ctx as? android.app.Activity)?.runOnUiThread {
                        edtNotice.setText(n)
                        txtKeyList.text = "📋 รายการ Key ในระบบปัจจุบัน:\n$k"
                    }
                } catch (_: Exception) {}
            }.start()
        }
        loadCurrentData()

        root.addView(actionBtn("➕ บันทึก / ต่ออายุ Key ลูกค้า", "#16A34A") {
            val tk = edtToken.text.toString().trim()
            val kName = edtKey.text.toString().trim()
            if (tk.isEmpty() || kName.isEmpty()) {
                Toast.makeText(ctx, "กรุณากรอก Token และรหัสผ่านลูกค้า", Toast.LENGTH_SHORT).show(); return@actionBtn
            }
            val newLine = listOf(kName, edtDev.text.toString().trim().uppercase(), edtLim.text.toString().trim(), edtExp.text.toString().trim()).dropLastWhile { it.isEmpty() }.joinToString(":")
            modifyKeysFile(ctx, tk, kName, newLine) { loadCurrentData() }
        })

        root.addView(actionBtn("🗑️ ลบสิทธิ์รหัสผ่านนี้", "#DC2626") {
            val tk = edtToken.text.toString().trim()
            val kName = edtKey.text.toString().trim()
            if (tk.isEmpty() || kName.isEmpty()) {
                Toast.makeText(ctx, "กรุณากรอก Token และรหัสผ่านที่ต้องการลบ", Toast.LENGTH_SHORT).show(); return@actionBtn
            }
            modifyKeysFile(ctx, tk, kName, null) { loadCurrentData() }
        })

        root.addView(txtKeyList)

        AlertDialog.Builder(ctx)
            .setView(scroll)
            .setNegativeButton("ปิดหน้าต่าง", null)
            .show()
    }

    private fun modifyKeysFile(ctx: Context, token: String, targetKey: String, replacementLine: String?, onDone: () -> Unit) {
        Thread {
            try {
                val apiUrl = URL("https", "api." + "github.com", "/repos/$OWNER/$REPO/contents/keys.txt")
                val conn = apiUrl.openConnection() as HttpURLConnection
                conn.setRequestProperty("Authorization", "Bearer $token")
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val sha = json.getString("sha")
                val oldContent = String(Base64.decode(json.getString("content").replace("\n", ""), Base64.DEFAULT))

                val lines = oldContent.lines().filter { it.trim().isNotEmpty() && !it.trim().startsWith("$targetKey:") && it.trim() != targetKey }.toMutableList()
                if (replacementLine != null) lines.add(replacementLine)
                val newContent = lines.joinToString("\n") + "\n"

                putGithubFile(apiUrl, token, sha, newContent, "Admin update key $targetKey")
                (ctx as? android.app.Activity)?.runOnUiThread {
                    Toast.makeText(ctx, "✅ อัปเดตข้อมูล Key [$targetKey] สำเร็จ!", Toast.LENGTH_LONG).show()
                    onDone()
                }
            } catch (e: Exception) {
                (ctx as? android.app.Activity)?.runOnUiThread {
                    Toast.makeText(ctx, "❌ ผิดพลาด: ตรวจสอบ Token อีกครั้ง (${e.javaClass.simpleName})", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun updateGithubFile(ctx: Context, token: String, path: String, content: String, msg: String, onDone: () -> Unit) {
        Thread {
            try {
                val apiUrl = URL("https", "api." + "github.com", "/repos/$OWNER/$REPO/contents/$path")
                val conn = apiUrl.openConnection() as HttpURLConnection
                conn.setRequestProperty("Authorization", "Bearer $token")
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val sha = JSONObject(conn.inputStream.bufferedReader().readText()).getString("sha")
                putGithubFile(apiUrl, token, sha, content, msg)
                (ctx as? android.app.Activity)?.runOnUiThread { onDone() }
            } catch (e: Exception) {
                (ctx as? android.app.Activity)?.runOnUiThread {
                    Toast.makeText(ctx, "❌ ผิดพลาด: ตรวจสอบ Token อีกครั้ง", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun putGithubFile(apiUrl: URL, token: String, sha: String, content: String, msg: String) {
        val putConn = apiUrl.openConnection() as HttpURLConnection
        putConn.requestMethod = "PUT"
        putConn.doOutput = true
        putConn.setRequestProperty("Authorization", "Bearer $token")
        putConn.setRequestProperty("Accept", "application/vnd.github+json")
        putConn.setRequestProperty("Content-Type", "application/json")
        val body = JSONObject().apply {
            put("message", msg)
            put("content", Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
            put("sha", sha)
        }
        putConn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        if (putConn.responseCode !in 200..299) throw RuntimeException("HTTP ${putConn.responseCode}")
    }
}
