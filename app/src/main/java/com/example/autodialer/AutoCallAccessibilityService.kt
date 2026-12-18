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
    private var hangupScheduled = false
    private var hangupRunnable: Runnable? = null

    private val heartbeat = object : Runnable {
        override fun run() {
            if (AutoCallState.isRunning) processScreen()
            handler.postDelayed(this, 850L)
        }
    }

    override fun onServiceConnected() { super.onServiceConnected(); handler.post(heartbeat) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) { if (AutoCallState.isRunning) processScreen() }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun processScreen() {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: ""

        val isInCall = hasTxt(root, "เพิ่มการโทร") || hasTxt(root, "ปิดเสียง") || hasTxt(root, "พักสาย") || hasTxt(root, "วางสาย") || hasTxt(root, "บันทึก")
        var callState = TelephonyManager.CALL_STATE_IDLE
        try {
            val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            callState = tel.callState
            if (callState == TelephonyManager.CALL_STATE_RINGING) {
                cancelHangup(); AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
                AutoCallState.onAutoStop?.invoke("มีสายโทรเข้า! หยุดอัตโนมัติ"); return
            }
        } catch (_: Exception) {}

        if (!isInCall && pkg.isNotEmpty() && pkg != packageName && !pkg.contains("dialer", true) &&
            !pkg.contains("telecom", true) && !pkg.contains("incallui", true) && !pkg.contains("contacts", true) &&
            !pkg.contains("launcher", true) && !pkg.contains("systemui", true)) {
            lastWorkAppPackage = pkg
        }

        if (AutoCallState.simMode != "ปกติ" && handleSim(root, AutoCallState.simMode)) return

        // หากอยู่หน้าปัดโทรศัพท์ (ไม่ว่าจะกดเองหรือแอปกด) ให้จับเวลาวางสายและเด้งกลับอัตโนมัติ
        if (isInCall || callState != TelephonyManager.CALL_STATE_IDLE) {
            if (AutoCallState.hangupDelayMs > 1500L && isAnswered(root)) {
                cancelHangup(); AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
                if (AutoCallState.autoSpeaker) turnOnSpeaker(root)
                AutoCallState.onAutoStop?.invoke("ลูกค้ารับสายแล้ว! หยุดอัตโนมัติ"); return
            }
            if (!hangupScheduled) {
                hangupScheduled = true
                val task = Runnable {
                    hangup()
                    handler.postDelayed({
                        returnApp()
                        handler.postDelayed({ AutoCallState.isCallingNow = false; hangupScheduled = false }, AutoCallState.cooldownMs)
                    }, 450L)
                }
                hangupRunnable = task
                handler.postDelayed(task, AutoCallState.hangupDelayMs + 1500L)
            }
            return
        }

        if (AutoCallState.isCallingNow) return

        if (!scanJtCard(root)) {
            AutoCallState.isCallingNow = true
            AutoCallState.emptyScrollCount++
            if (AutoCallState.emptyScrollCount >= 4) {
                AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; AutoCallState.emptyScrollCount = 0
                beep(); AutoCallState.onAutoStop?.invoke("โทรครบทุกรายการแล้ว!"); return
            }
            scroll()
            handler.postDelayed({ AutoCallState.isCallingNow = false }, 1200L)
        } else {
            AutoCallState.emptyScrollCount = 0
        }
    }

    private fun cancelHangup() { hangupRunnable?.let { handler.removeCallbacks(it) }; hangupScheduled = false }

    private fun nodeStr(n: AccessibilityNodeInfo): String {
        val t = n.text?.toString()?.trim() ?: ""
        val d = n.contentDescription?.toString()?.trim() ?: ""
        return if (t.isNotEmpty()) t else d
    }

    private fun scanJtCard(root: AccessibilityNodeInfo): Boolean {
        val dm = resources.displayMetrics
        val minTopY = (dm.heightPixels * 0.15f).toInt()
        val maxBottomY = (dm.heightPixels * 0.88f).toInt()

        val all = ArrayList<AccessibilityNodeInfo>()
        collect(root, all)

        val textItems = ArrayList<Pair<String, Rect>>()
        for (n in all) {
            val s = nodeStr(n)
            if (s.isNotEmpty()) {
                val r = Rect(); n.getBoundsInScreen(r)
                textItems.add(Pair(s, r))
            }
        }

        val timerRegex = Regex(".*[0-9]{1,3}:[0-9]{2}:[0-9]{2}.*")
        val dateRegex = Regex(".*202[0-9]-[0-9]{2}-[0-9]{2}.*")

        for ((t, r) in textItems) {
            if (r.top < minTopY || r.bottom > maxBottomY) continue
            val isTimer = t.matches(timerRegex) && !t.matches(dateRegex)
            val isDate = t.matches(dateRegex)

            if (isTimer || isDate) {
                if (isDate && textItems.any { (ot, or) -> ot.matches(timerRegex) && !ot.matches(dateRegex) && (or.centerY() - r.centerY()) in 10..90 }) continue

                val cardTexts = textItems.filter { (_, tr) -> tr.centerY() in (r.centerY() - 380)..(r.centerY() + 90) }.map { it.first }
                val info = cardTexts.joinToString("|")
                val waybill = cardTexts.firstOrNull { (it.startsWith("JT", true) && it.length >= 10) || (it.length in 10..18 && it.all { c -> c.isDigit() }) || it.contains("****") }
                val key = waybill ?: info.filter { it.isLetterOrDigit() }.take(40)
                if (key.isEmpty() || AutoCallState.calledItems.contains(key)) continue

                val cod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง")
                if ((AutoCallState.filterMode == "COD" && !cod) || (AutoCallState.filterMode == "Non-COD" && cod)) continue

                AutoCallState.isCallingNow = true
                AutoCallState.addHistory(this, key)
                AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)

                val tapX = dm.widthPixels * 0.908f
                val tapY = if (isTimer) (r.exactCenterY() + dm.heightPixels * 0.035f) else (r.exactCenterY() + dm.heightPixels * 0.068f)
                val path = Path(); path.moveTo(tapX, tapY)
                dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 80)).build(), null, null)

                handler.postDelayed({
                    if (!hangupScheduled) AutoCallState.isCallingNow = false
                }, 3500L)
                return true
            }
        }
        return false
    }

    private fun collect(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collect(it, l) } }

    @Suppress("DEPRECATION")
    private fun turnOnSpeaker(root: AccessibilityNodeInfo) {
        try { val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager; am.mode = AudioManager.MODE_IN_CALL; am.isSpeakerphoneOn = true } catch (_: Exception) {}
        clickSpk(root)
    }

    private fun clickSpk(n: AccessibilityNodeInfo): Boolean {
        val s = nodeStr(n)
        if (s.contains("ลำโพง") || s.contains("Speaker", true)) {
            if (n.isClickable && !n.isSelected) { n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = n.parent; while (p != null) { if (p.isClickable && !p.isSelected) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (clickSpk(it)) return true } }; return false
    }

    private fun isAnswered(n: AccessibilityNodeInfo): Boolean {
        if (nodeStr(n).matches(Regex("^0[0-9]:[0-5][0-9]$"))) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (isAnswered(it)) return true } }; return false
    }

    private fun handleSim(root: AccessibilityNodeInfo, sim: String): Boolean {
        if (!hasTxt(root, "เลือก SIM") && !hasTxt(root, "Select SIM")) return false
        if (simClickLock) return true
        val list = ArrayList<AccessibilityNodeInfo>(); getClicks(root, list)
        val btns = list.filter { n -> val ts = ArrayList<String>(); readAll(n, ts); val j = ts.joinToString(" "); j.isNotEmpty() && !j.contains("ยกเลิก") && !j.contains("Cancel", true) }
        val idx = if (sim == "ซิม 1") 0 else 1; simClickLock = true; handler.postDelayed({ simClickLock = false }, 1200L)
        if (btns.size > idx) { btns[idx].performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
        val dm = resources.displayMetrics; val p = Path(); p.moveTo(dm.widthPixels * 0.45f, dm.heightPixels * (if (sim == "ซิม 1") 0.72f else 0.81f))
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 80)).build(), null, null); return true
    }

    private fun hasTxt(n: AccessibilityNodeInfo, q: String): Boolean { if (nodeStr(n).contains(q, true)) return true; for (i in 0 until n.childCount) { n.getChild(i)?.let { if (hasTxt(it, q)) return true } }; return false }
    private fun getClicks(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { if (n.isClickable) l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { getClicks(it, l) } }
    private fun readAll(n: AccessibilityNodeInfo, l: ArrayList<String>) { nodeStr(n).let { if (it.isNotEmpty()) l.add(it) }; for (i in 0 until n.childCount) n.getChild(i)?.let { readAll(it, l) } }

    private fun returnApp() {
        val root = rootInActiveWindow
        if (root != null && (hasTxt(root, "เพิ่มการโทร") || hasTxt(root, "ปิดเสียง") || hasTxt(root, "วางสาย"))) performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({
            val after = rootInActiveWindow?.packageName?.toString() ?: ""
            if (after != lastWorkAppPackage && !lastWorkAppPackage.isNullOrEmpty()) {
                try { packageManager.getLaunchIntentForPackage(lastWorkAppPackage!!)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT); startActivity(this) } } catch (_: Exception) {}
            }
        }, 350L)
    }

    private fun scroll() {
        val dm = resources.displayMetrics; val p = Path()
        p.moveTo(dm.widthPixels / 2f, dm.heightPixels * 0.78f); p.lineTo(dm.widthPixels / 2f, dm.heightPixels * 0.25f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 420)).build(), null, null)
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun hangup() {
        try { val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager; if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall() } catch (_: Exception) {}
        rootInActiveWindow?.let { clickEnd(it) }
        val dm = resources.displayMetrics; val p = Path(); p.moveTo(dm.widthPixels * 0.50f, dm.heightPixels * 0.828f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 120)).build(), null, null)
    }

    private fun clickEnd(n: AccessibilityNodeInfo): Boolean {
        val s = nodeStr(n)
        if (s.contains("วางสาย") || s.contains("สิ้นสุด") || s.contains("End", true)) {
            if (n.isClickable) { n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = n.parent; while (p != null) { if (p.isClickable) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (clickEnd(it)) return true } }; return false
    }

    private fun beep() { try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100).startTone(ToneGenerator.TONE_PROP_BEEP2, 500) } catch (_: Exception) {} }
    override fun onInterrupt() { AutoCallState.isRunning = false }
}
