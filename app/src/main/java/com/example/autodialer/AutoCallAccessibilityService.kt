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
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AutoCallAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var simClickLock = false
    private var lastWorkAppPackage: String? = null
    private var hangupRunnable: Runnable? = null

    private val heartbeat = object : Runnable {
        override fun run() {
            if (AutoCallState.isRunning && !AutoCallState.isCallingNow) {
                val root = rootInActiveWindow
                if (root != null) runNext(root)
            }
            handler.postDelayed(this, 1000L)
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

        if (pkg.isNotEmpty() && pkg != packageName && !pkg.contains("dialer", true) &&
            !pkg.contains("telecom", true) && !pkg.contains("incallui", true) &&
            !pkg.contains("contacts", true) && !pkg.contains("launcher", true) &&
            !pkg.contains("systemui", true)) {
            lastWorkAppPackage = pkg
        }

        // ระบบเลือกซิมแบบ V4.1 ที่กดโดน 100%
        if (AutoCallState.isRunning && AutoCallState.simMode != "ปกติ") {
            if (handleSimDialog(root, AutoCallState.simMode)) return
        }

        // หยุดอัตโนมัติเมื่อลูกค้ารับสาย + เปิดลำโพง
        if (AutoCallState.isRunning && AutoCallState.isCallingNow && AutoCallState.hangupDelayMs > 1500L) {
            if (isCallAnswered(root)) {
                hangupRunnable?.let { handler.removeCallbacks(it) }
                AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
                if (AutoCallState.autoSpeaker) turnOnSpeaker()
                AutoCallState.onAutoStop?.invoke("ลูกค้ารับสายแล้ว! หยุดอัตโนมัติ")
                return
            }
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

        if (!scanCallButton(root)) {
            AutoCallState.isCallingNow = true
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    AutoCallState.emptyScrollCount++
                    if (AutoCallState.emptyScrollCount >= 4) {
                        AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; AutoCallState.emptyScrollCount = 0
                        playBeep(); AutoCallState.onAutoStop?.invoke("โทรครบทุกรายการแล้ว!")
                    } else {
                        scroll()
                        handler.postDelayed({ AutoCallState.isCallingNow = false }, 1400L)
                    }
                } else {
                    AutoCallState.isCallingNow = false
                }
            }, 800L)
        } else {
            AutoCallState.emptyScrollCount = 0
        }
    }

    private fun scanCallButton(root: AccessibilityNodeInfo): Boolean {
        val dm = resources.displayMetrics
        val minTop = (dm.heightPixels * 0.16f).toInt()
        val maxBottom = (dm.heightPixels * 0.88f).toInt()
        val minRight = (dm.widthPixels * 0.78f).toInt()

        val nodes = ArrayList<AccessibilityNodeInfo>()
        collect(root, nodes)

        for (n in nodes) {
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.top < minTop || r.bottom > maxBottom) continue

            val t = n.text?.toString() ?: ""
            val d = n.contentDescription?.toString() ?: ""
            val isTextCall = (t.contains("โทร") || d.contains("โทร") || d.contains("Call", true)) && n.isClickable
            // จับปุ่มไอคอนโทรศัพท์ฝั่งขวาสุดของ J&T (ขนาดปุ่มมาตรฐาน 45..160px และอยู่ชิดขวา > 78%)
            val isRightIcon = r.left >= minRight && r.width() in 45..165 && r.height() in 45..165 &&
                (n.isClickable || (n.parent?.isClickable == true) || n.className?.contains("Image") == true)

            if (isTextCall || isRightIcon) {
                val cardTexts = ArrayList<String>()
                var p = n.parent; var dep = 0
                while (p != null && dep < 5) {
                    readAll(p, cardTexts)
                    if (cardTexts.size >= 4) break
                    p = p.parent; dep++
                }
                val info = cardTexts.joinToString("|")
                if (isRightIcon && info.isEmpty()) continue

                val key = cardTexts.firstOrNull { (it.startsWith("JT", true) && it.length >= 10) || (it.length in 10..18 && it.all { c -> c.isDigit() }) || it.contains("****") }
                    ?: info.take(70).ifEmpty { "${r.top}" }

                if (AutoCallState.calledItems.contains(key)) continue
                val isCod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง")
                if ((AutoCallState.filterMode == "COD" && !isCod) || (AutoCallState.filterMode == "Non-COD" && isCod)) continue

                AutoCallState.isCallingNow = true
                AutoCallState.addHistory(this, key)
                AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)

                // กดเข้าที่ปุ่มโดยตรง (ถ้าปุ่มไม่รับคลิก ให้กดที่ parent หรือกึ่งกลางกรอบปุ่มจริง)
                val clicked = n.performAction(AccessibilityNodeInfo.ACTION_CLICK) || (n.parent?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
                if (!clicked) {
                    val path = Path(); path.moveTo(r.exactCenterX(), r.exactCenterY())
                    dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 70)).build(), null, null)
                }

                val task = Runnable {
                    hangupAndVerify()
                }
                hangupRunnable = task
                handler.postDelayed(task, AutoCallState.hangupDelayMs + 2000L)
                return true
            }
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

        // เช็กซ้ำหลังสั่งวางสาย 0.4 วิ หากสายยังค้างอยู่ให้แตะปุ่มแดงตรงกลางล่างจอ
        handler.postDelayed({
            try {
                val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                if (tel.callState != TelephonyManager.CALL_STATE_IDLE) {
                    val dm = resources.displayMetrics
                    val p = Path(); p.moveTo(dm.widthPixels * 0.50f, dm.heightPixels * 0.83f)
                    dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 100)).build(), null, null)
                }
            } catch (_: Exception) {}

            // รออีก 0.6 วิ จนสายตัดสนิทแล้วค่อยเด้งกลับแอปวิ่งงาน
            handler.postDelayed({
                returnToWorkApp()
                handler.postDelayed({ AutoCallState.isCallingNow = false }, AutoCallState.cooldownMs)
            }, 600L)
        }, 400L)
    }

    private fun handleSimDialog(root: AccessibilityNodeInfo, targetSim: String): Boolean {
        if (!hasText(root, "เลือก SIM") && !hasText(root, "Select SIM")) return false
        if (simClickLock) return true
        val clickables = ArrayList<AccessibilityNodeInfo>()
        collectClickables(root, clickables)
        val simButtons = clickables.filter { node ->
            val texts = ArrayList<String>(); readAll(node, texts)
            val joined = texts.joinToString(" ")
            joined.isNotEmpty() && !joined.contains("ยกเลิก") && !joined.contains("Cancel", true)
        }
        val targetIndex = if (targetSim == "ซิม 1") 0 else 1
        simClickLock = true
        handler.postDelayed({ simClickLock = false }, 1500L)
        if (simButtons.size > targetIndex) {
            simButtons[targetIndex].performAction(AccessibilityNodeInfo.ACTION_CLICK)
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
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({
            val cur = rootInActiveWindow?.packageName?.toString() ?: ""
            if (cur != lastWorkAppPackage && !lastWorkAppPackage.isNullOrEmpty()) {
                try {
                    packageManager.getLaunchIntentForPackage(lastWorkAppPackage!!)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        startActivity(this)
                    }
                } catch (_: Exception) {}
            }
        }, 350L)
    }

    @Suppress("DEPRECATION")
    private fun turnOnSpeaker() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_CALL
            am.isSpeakerphoneOn = true
        } catch (_: Exception) {}
    }

    private fun isCallAnswered(n: AccessibilityNodeInfo): Boolean {
        if ((n.text?.toString()?.trim() ?: "").matches(Regex("^0[0-9]:[0-5][0-9]$"))) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (isCallAnswered(it)) return true } }
        return false
    }

    private fun hasText(n: AccessibilityNodeInfo, q: String): Boolean {
        if ((n.text?.toString() ?: "").contains(q, true)) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (hasText(it, q)) return true } }
        return false
    }

    private fun collect(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collect(it, l) } }
    private fun collectClickables(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { if (n.isClickable) l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collectClickables(it, l) } }
    private fun readAll(n: AccessibilityNodeInfo, l: ArrayList<String>) { n.text?.toString()?.trim()?.let { if (it.isNotEmpty()) l.add(it) }; for (i in 0 until n.childCount) n.getChild(i)?.let { readAll(it, l) } }
    private fun scroll() { val dm = resources.displayMetrics; val p = Path(); p.moveTo(dm.widthPixels / 2f, dm.heightPixels * 0.75f); p.lineTo(dm.widthPixels / 2f, dm.heightPixels * 0.30f); dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 400)).build(), null, null) }
    private fun playBeep() { try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100).startTone(ToneGenerator.TONE_PROP_BEEP2, 500) } catch (_: Exception) {} }
    override fun onInterrupt() { AutoCallState.isRunning = false }
}
