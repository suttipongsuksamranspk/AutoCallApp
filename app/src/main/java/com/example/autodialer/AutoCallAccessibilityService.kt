package com.example.autodialer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AutoCallAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var simClickLock = false
    private var lastWorkAppPackage: String? = null
    private var hangupRunnable: Runnable? = null
    private var callStartTimeMs = 0L
    private var lastSignTimeMs = 0L

    private val heartbeat = object : Runnable {
        override fun run() {
            if (AutoCallState.isRunning) {
                if (AutoCallState.isCallingNow && callStartTimeMs > 0L && (System.currentTimeMillis() - callStartTimeMs > 12000L)) {
                    AutoCallState.isCallingNow = false
                    callStartTimeMs = 0L
                    returnToWorkApp()
                }
                if (!AutoCallState.isCallingNow) {
                    val root = rootInActiveWindow
                    if (root != null) runNext(root)
                }
            }
            handler.postDelayed(this, 950L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.post(heartbeat)
        
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: ""

        if (AutoCallState.isRunning) {
            try {
                val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                if (tel.callState == TelephonyManager.CALL_STATE_RINGING) {
                    hangupRunnable?.let { handler.removeCallbacks(it) }
                    AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
                    AutoCallState.onAutoStop?.invoke("มีสายโทรเข้า! หยุดอัตโนมัติ")
                    return
                }
            } catch (_: Exception) {}
        }

        val isPhoneUi = pkg.contains("dialer", true) || pkg.contains("telecom", true) || pkg.contains("incallui", true) || pkg.contains("contacts", true) || pkg.contains("phone", true) || pkg.contains("call", true) || pkg.contains("miui", true) || hasText(root, "เลือก SIM") || hasText(root, "Select SIM") || hasText(root, "กรุณาเลือกซิม") || hasText(root, "เลือกซิม")
        val isSystemUi = pkg.contains("launcher", true) || pkg.contains("systemui", true) || pkg == packageName

        if (pkg.isNotEmpty() && !isPhoneUi && !isSystemUi) {
            if (lastWorkAppPackage == null && AutoCallState.isRunning) {
                lastWorkAppPackage = pkg
            } else if (lastWorkAppPackage != null && pkg != lastWorkAppPackage && AutoCallState.isRunning) {
                hangupRunnable?.let { handler.removeCallbacks(it) }
                AutoCallState.isRunning = false
                AutoCallState.isCallingNow = false
                AutoCallState.onAutoStop?.invoke("สลับแอปอื่น • หยุดพักอัตโนมัติ")
                return
            }
        }
        if (pkg.contains("launcher", true) && AutoCallState.isRunning && !AutoCallState.isCallingNow) {
            AutoCallState.isRunning = false
            AutoCallState.onAutoStop?.invoke("ออกหน้าโฮม • หยุดพักอัตโนมัติ")
            return
        }

        if (AutoCallState.isRunning && AutoCallState.simMode != "ปกติ") {
            if (handleSimDialog(root, AutoCallState.simMode)) return
        }

        if (AutoCallState.isRunning && !AutoCallState.isCallingNow) {
            runNext(root)
        }
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun runNext(root: AccessibilityNodeInfo) {
        try {
            val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (tel.callState != TelephonyManager.CALL_STATE_IDLE) return
        } catch (_: Exception) {}

        // หากเผลอหลุดเข้าหน้ารายละเอียด ให้กดย้อนกลับทันที
        if (hasText(root, "รายละเอียดพัสดุ") || hasText(root, "ข้อมูลพัสดุ") || hasText(root, "รายละเอียดงาน") || hasText(root, "ข้อมูลผู้รับ") || hasText(root, "ที่อยู่ผู้รับ") || hasText(root, "เซ็นรับ") || hasText(root, "ปัญหาการส่ง")) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }

        if (!scanTopToBottom(root)) {
            AutoCallState.isCallingNow = true
            callStartTimeMs = System.currentTimeMillis()
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    AutoCallState.emptyScrollCount++
                    if (AutoCallState.emptyScrollCount >= 8) {
                        AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; AutoCallState.emptyScrollCount = 0
                        playBeep(); AutoCallState.onAutoStop?.invoke("โทรครบทุกรายการแล้ว!")
                    } else {
                        scroll()
                        handler.postDelayed({ AutoCallState.isCallingNow = false }, 1350L)
                    }
                } else {
                    AutoCallState.isCallingNow = false
                }
            }, 600L)
        } else {
            AutoCallState.emptyScrollCount = 0
        }
    }

    private fun scanTopToBottom(root: AccessibilityNodeInfo): Boolean {
        val dm = resources.displayMetrics
        val minTop = (dm.heightPixels * 0.16f).toInt()
        val maxBottom = (dm.heightPixels * 0.92f).toInt()
        val minRight = (dm.widthPixels * 0.82f).toInt()

        val allNodes = ArrayList<AccessibilityNodeInfo>()
        collect(root, allNodes)

        // 1. รวบรวมไอคอนฝั่งขวาทั้งหมดพร้อมกรอบพิกัด
        val candidates = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        for (n in allNodes) {
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.top < minTop || r.bottom > maxBottom) continue
            if (r.left >= minRight && r.right >= (dm.widthPixels * 0.91f).toInt() && r.width() in 42..155 && r.height() in 42..155 && Math.abs(r.width() - r.height()) < 45) {
                if (n.isClickable || (n.parent?.isClickable == true) || n.className?.contains("Image") == true) {
                    candidates.add(Pair(n, r))
                }
            }
        }

        // 2. เรียงลำดับจากบนลงล่าง (top น้อย -> มาก)
        candidates.sortBy { it.second.top }

        // 3. เลือกเฉพาะไอคอนที่อยู่ "ขวาสุด" ของแต่ละแถว (ตัดปุ่มแผนที่และปุ่มตกใจทิ้ง)
        val phoneIcons = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        for ((n, r) in candidates) {
            val hasMoreRightInSameRow = candidates.any { (_, or) ->
                Math.abs(or.centerY() - r.centerY()) < 35 && or.centerX() > r.centerX() + 15
            }
            if (!hasMoreRightInSameRow) {
                // ป้องกันการเก็บโหนดซ้อนในจุดเดียวกัน
                if (phoneIcons.none { (_, pr) -> Math.abs(pr.centerY() - r.centerY()) < 35 }) {
                    phoneIcons.add(Pair(n, r))
                }
            }
        }

        // 4. ไล่โทรทีละใบจากบนลงล่างตามลำดับเป๊ะๆ
        for ((n, r) in phoneIcons) {
            val cardTexts = ArrayList<String>()
            var p = n.parent; var dep = 0
            while (p != null && dep < 5) {
                readAll(p, cardTexts)
                if (cardTexts.size >= 4) break
                p = p.parent; dep++
            }
            val info = cardTexts.joinToString("|")
            if (info.isEmpty()) continue

            val key = cardTexts.firstOrNull { (it.startsWith("JT", true) && it.length >= 10) || (it.length in 10..18 && it.all { c -> c.isDigit() }) || it.contains("****") }
                ?: info.filter { it.isLetterOrDigit() }.take(45)

            if (key.isEmpty() || AutoCallState.calledItems.contains(key)) continue

            val isCod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง") || info.contains("฿") || info.contains("บาท")
            if ((AutoCallState.filterMode == "COD" && !isCod) || (AutoCallState.filterMode == "Non-COD" && isCod)) {
                AutoCallState.skippedCount++
                AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
                continue
            }

            AutoCallState.isCallingNow = true
            callStartTimeMs = System.currentTimeMillis()
            AutoCallState.addHistory(this, key)
            AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)

            // จิ้มตรงกลางไอคอนโทรศัพท์ใบนั้นโดยตรง (ไม่แตะ parent เพื่อไม่ให้เปิดดูรายละเอียดงาน)
            val path = Path(); path.moveTo(r.exactCenterX(), r.exactCenterY())
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 75)).build(), null, null)

            val task = Runnable { hangupAndVerify() }
            hangupRunnable = task
            handler.postDelayed(task, AutoCallState.hangupDelayMs + 2000L)
            return true
        }
        return false
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun hangupAndVerify() {
        try {
            val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall()
        } catch (_: Exception) {}

        rootInActiveWindow?.let { clickHangup(it) }

        val dm = resources.displayMetrics
        val p = Path(); p.moveTo(dm.widthPixels * 0.50f, dm.heightPixels * 0.828f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 120)).build(), null, null)

        handler.postDelayed({
            returnToWorkApp()
            handler.postDelayed({ AutoCallState.isCallingNow = false; callStartTimeMs = 0L }, AutoCallState.cooldownMs)
        }, 700L)
    }

    private fun handleSimDialog(root: AccessibilityNodeInfo, targetSim: String): Boolean {
        if (!hasText(root, "เลือก SIM") && !hasText(root, "Select SIM") && !hasText(root, "กรุณาเลือกซิม") && !hasText(root, "เลือกซิม")) return false
        if (simClickLock) return true
        val dm = resources.displayMetrics
        val allNodes = ArrayList<AccessibilityNodeInfo>()
        collect(root, allNodes)
        val rows = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        for (n in allNodes) {
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.top > dm.heightPixels * 0.55f && r.bottom < dm.heightPixels * 0.90f && r.width() > dm.widthPixels * 0.5f && r.height() in 60..240) {
                val texts = ArrayList<String>(); readAll(n, texts)
                val joined = texts.joinToString(" ")
                if (joined.isNotEmpty() && !joined.contains("ยกเลิก") && !joined.contains("Cancel", true) && !joined.contains("กรุณาเลือก") && !joined.contains("เลือก SIM")) {
                    if (rows.none { (_, pr) -> Math.abs(pr.centerY() - r.centerY()) < 40 }) {
                        rows.add(Pair(n, r))
                    }
                }
            }
        }
        rows.sortBy { it.second.top }
        val targetIndex = if (targetSim == "ซิม 1") 0 else 1
        simClickLock = true
        handler.postDelayed({ simClickLock = false }, 1500L)
        if (rows.size > targetIndex) {
            val (node, rect) = rows[targetIndex]
            if (!node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                val path = Path(); path.moveTo(rect.exactCenterX(), rect.exactCenterY())
                dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 70)).build(), null, null)
            }
            return true
        }
        return false
    }

    private fun clickHangup(node: AccessibilityNodeInfo): Boolean {
        val t = node.text?.toString() ?: ""; val d = node.contentDescription?.toString() ?: ""
        if (t.contains("วางสาย") || d.contains("วางสาย") || t.contains("สิ้นสุด") || d.contains("สิ้นสุด") || d.contains("End", true)) {
            if (node.isClickable) { node.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = node.parent
            while (p != null) { if (p.isClickable) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until node.childCount) { node.getChild(i)?.let { if (clickHangup(it)) return true } }
        return false
    }

    private fun returnToWorkApp() {
        val cur = rootInActiveWindow?.packageName?.toString() ?: ""
        if (cur != lastWorkAppPackage && !lastWorkAppPackage.isNullOrEmpty()) {
            try {
                packageManager.getLaunchIntentForPackage(lastWorkAppPackage!!)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    startActivity(this)
                }
            } catch (_: Exception) {}
        }
    }

    private fun hasText(n: AccessibilityNodeInfo, q: String): Boolean {
        if ((n.text?.toString() ?: "").contains(q, true)) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (hasText(it, q)) return true } }
        return false
    }

    private fun collect(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collect(it, l) } }
    private fun collectClickables(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { if (n.isClickable) l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collectClickables(it, l) } }
    private fun readAll(n: AccessibilityNodeInfo, l: ArrayList<String>) { n.text?.toString()?.trim()?.let { if (it.isNotEmpty()) l.add(it) }; for (i in 0 until n.childCount) n.getChild(i)?.let { readAll(it, l) } }

    private fun scroll() {
        val dm = resources.displayMetrics
        val p = Path()
        p.moveTo(dm.widthPixels / 2f, dm.heightPixels * 0.65f)
        p.lineTo(dm.widthPixels / 2f, dm.heightPixels * 0.46f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 350)).build(), null, null)
    }

    @Suppress("DEPRECATION")
    private fun playBeep() {
        try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100).startTone(ToneGenerator.TONE_PROP_BEEP2, 600) } catch (_: Exception) {}
        try { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).vibrate(400L) } catch (_: Exception) {}
    }

    override fun onInterrupt() { AutoCallState.isRunning = false }
}
