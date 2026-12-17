package com.example.autodialer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.media.AudioDeviceInfo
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

    @SuppressLint("MissingPermission", "DEPRECATION")
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString()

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

        if (!pkg.isNullOrEmpty() && pkg != packageName && !pkg.contains("dialer", true) &&
            !pkg.contains("telecom", true) && !pkg.contains("incallui", true) &&
            !pkg.contains("launcher", true) && !pkg.contains("systemui", true)) {
            lastWorkAppPackage = pkg
        }

        if (AutoCallState.isRunning && AutoCallState.isCallingNow && AutoCallState.hangupDelayMs > 1500L) {
            if (isAnswered(root)) {
                hangupRunnable?.let { handler.removeCallbacks(it) }
                AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
                if (AutoCallState.autoSpeaker) turnOnSpeaker(root)
                AutoCallState.onAutoStop?.invoke("ลูกค้ารับสายแล้ว! หยุดอัตโนมัติ")
                return
            }
        }

        if (AutoCallState.isRunning && AutoCallState.simMode != "ปกติ") {
            if (handleSim(root, AutoCallState.simMode)) return
        }

        if (!AutoCallState.isRunning || AutoCallState.isCallingNow) return

        if (!scan(root)) {
            AutoCallState.isCallingNow = true
            val w = if (AutoCallState.hangupDelayMs <= 1500L) 500L else 1000L
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    AutoCallState.emptyScrollCount++
                    if (AutoCallState.emptyScrollCount >= 3) {
                        AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; AutoCallState.emptyScrollCount = 0
                        beep(); AutoCallState.onAutoStop?.invoke("โทรครบทุกรายการแล้ว!")
                    } else {
                        scroll()
                        handler.postDelayed({ AutoCallState.isCallingNow = false }, if (AutoCallState.hangupDelayMs <= 1500L) 800L else 1500L)
                    }
                } else AutoCallState.isCallingNow = false
            }, w)
        } else AutoCallState.emptyScrollCount = 0
    }

    @Suppress("DEPRECATION")
    private fun turnOnSpeaker(root: AccessibilityNodeInfo) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_CALL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { am.setCommunicationDevice(it) }
            } else am.isSpeakerphoneOn = true
        } catch (_: Exception) {}
        clickSpk(root)
    }

    private fun clickSpk(n: AccessibilityNodeInfo): Boolean {
        val t = n.text?.toString() ?: ""; val d = n.contentDescription?.toString() ?: ""
        if (t.contains("ลำโพง") || d.contains("ลำโพง") || d.contains("Speaker", true)) {
            if (n.isClickable && !n.isSelected) { n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = n.parent
            while (p != null) { if (p.isClickable && !p.isSelected) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (clickSpk(it)) return true } }
        return false
    }

    private fun isAnswered(n: AccessibilityNodeInfo): Boolean {
        val t = n.text?.toString()?.trim() ?: ""
        if (t.matches(Regex("^0\\d:[0-5]\\d$"))) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (isAnswered(it)) return true } }
        return false
    }

    private fun handleSim(root: AccessibilityNodeInfo, sim: String): Boolean {
        if (!hasTxt(root, "เลือก SIM") && !hasTxt(root, "Select SIM")) return false
        if (simClickLock) return true
        val list = ArrayList<AccessibilityNodeInfo>(); getClicks(root, list)
        val btns = list.filter { n -> val ts = ArrayList<String>(); readAll(n, ts); val j = ts.joinToString(" "); j.isNotEmpty() && !j.contains("ยกเลิก") && !j.contains("Cancel", true) }
        val idx = if (sim == "ซิม 1") 0 else 1
        simClickLock = true; handler.postDelayed({ simClickLock = false }, 1200L)
        if (btns.size > idx) { btns[idx].performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
        val dm = resources.displayMetrics; val p = Path()
        p.moveTo(dm.widthPixels * 0.45f, dm.heightPixels * (if (sim == "ซิม 1") 0.72f else 0.81f))
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 80)).build(), null, null)
        return true
    }

    private fun hasTxt(n: AccessibilityNodeInfo, q: String): Boolean {
        if ((n.text?.toString() ?: "").contains(q, true)) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (hasTxt(it, q)) return true } }
        return false
    }

    private fun getClicks(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) {
        if (n.isClickable) l.add(n)
        for (i in 0 until n.childCount) n.getChild(i)?.let { getClicks(it, l) }
    }

    private fun readAll(n: AccessibilityNodeInfo, l: ArrayList<String>) {
        n.text?.toString()?.trim()?.let { if (it.isNotEmpty()) l.add(it) }
        for (i in 0 until n.childCount) n.getChild(i)?.let { readAll(it, l) }
    }

    private fun scan(n: AccessibilityNodeInfo): Boolean {
        val t = n.text?.toString() ?: ""; val d = n.contentDescription?.toString() ?: ""
        if ((t.contains("โทร") || d.contains("โทร") || d.contains("Call", true)) && n.isClickable) {
            val l = ArrayList<String>(); var p = n.parent; var dep = 0
            while (p != null && dep < 4) { read(p, l); if (l.size >= 3) break; p = p.parent; dep++ }
            val info = l.joinToString("|"); val key = info.take(80).ifEmpty { "${n.hashCode()}" }
            if (AutoCallState.calledItems.contains(key)) return false
            val cod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง")
            if ((AutoCallState.filterMode == "COD" && !cod) || (AutoCallState.filterMode == "Non-COD" && cod)) return false

            AutoCallState.isCallingNow = true; AutoCallState.addHistory(this, key); AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
            n.performAction(AccessibilityNodeInfo.ACTION_CLICK)

            val task = Runnable {
                if (AutoCallState.isRunning) {
                    hangup()
                    handler.postDelayed({ returnApp(); handler.postDelayed({ AutoCallState.isCallingNow = false }, AutoCallState.cooldownMs) }, if (AutoCallState.hangupDelayMs <= 1500L) 200L else 350L)
                }
            }
            hangupRunnable = task; handler.postDelayed(task, AutoCallState.hangupDelayMs + 1600L)
            return true
        }
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (scan(it)) return true } }
        return false
    }

    private fun returnApp() {
        lastWorkAppPackage?.let { pkg ->
            try { packageManager.getLaunchIntentForPackage(pkg)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT); startActivity(this); return } } catch (_: Exception) {}
        }
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun read(n: AccessibilityNodeInfo, l: ArrayList<String>) {
        n.text?.toString()?.trim()?.let { if (it.isNotEmpty() && it != "โทร") l.add(it) }
        for (i in 0 until n.childCount) n.getChild(i)?.let { read(it, l) }
    }

    private fun scroll() {
        val dm = resources.displayMetrics; val p = Path()
        p.moveTo(dm.widthPixels / 2f, dm.heightPixels * 0.75f); p.lineTo(dm.widthPixels / 2f, dm.heightPixels * 0.30f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 350)).build(), null, null)
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun hangup() {
        try { val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager; if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall() } catch (_: Exception) {}
        rootInActiveWindow?.let { clickEnd(it) }
        handler.postDelayed({
            try {
                val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
cat << 'EOF' > app/src/main/java/com/example/autodialer/AutoCallAccessibilityService.kt
package com.example.autodialer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.media.AudioDeviceInfo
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

    @SuppressLint("MissingPermission", "DEPRECATION")
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString()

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

        if (!pkg.isNullOrEmpty() && pkg != packageName && !pkg.contains("dialer", true) &&
            !pkg.contains("telecom", true) && !pkg.contains("incallui", true) &&
            !pkg.contains("launcher", true) && !pkg.contains("systemui", true)) {
            lastWorkAppPackage = pkg
        }

        if (AutoCallState.isRunning && AutoCallState.isCallingNow && AutoCallState.hangupDelayMs > 1500L) {
            if (isAnswered(root)) {
                hangupRunnable?.let { handler.removeCallbacks(it) }
                AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
                if (AutoCallState.autoSpeaker) turnOnSpeaker(root)
                AutoCallState.onAutoStop?.invoke("ลูกค้ารับสายแล้ว! หยุดอัตโนมัติ")
                return
            }
        }

        if (AutoCallState.isRunning && AutoCallState.simMode != "ปกติ") {
            if (handleSim(root, AutoCallState.simMode)) return
        }

        if (!AutoCallState.isRunning || AutoCallState.isCallingNow) return

        if (!scan(root)) {
            AutoCallState.isCallingNow = true
            val w = if (AutoCallState.hangupDelayMs <= 1500L) 500L else 1000L
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    AutoCallState.emptyScrollCount++
                    if (AutoCallState.emptyScrollCount >= 3) {
                        AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; AutoCallState.emptyScrollCount = 0
                        beep(); AutoCallState.onAutoStop?.invoke("โทรครบทุกรายการแล้ว!")
                    } else {
                        scroll()
                        handler.postDelayed({ AutoCallState.isCallingNow = false }, if (AutoCallState.hangupDelayMs <= 1500L) 800L else 1500L)
                    }
                } else AutoCallState.isCallingNow = false
            }, w)
        } else AutoCallState.emptyScrollCount = 0
    }

    @Suppress("DEPRECATION")
    private fun turnOnSpeaker(root: AccessibilityNodeInfo) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_CALL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { am.setCommunicationDevice(it) }
            } else am.isSpeakerphoneOn = true
        } catch (_: Exception) {}
        clickSpk(root)
    }

    private fun clickSpk(n: AccessibilityNodeInfo): Boolean {
        val t = n.text?.toString() ?: ""; val d = n.contentDescription?.toString() ?: ""
        if (t.contains("ลำโพง") || d.contains("ลำโพง") || d.contains("Speaker", true)) {
            if (n.isClickable && !n.isSelected) { n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = n.parent
            while (p != null) { if (p.isClickable && !p.isSelected) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (clickSpk(it)) return true } }
        return false
    }

    private fun isAnswered(n: AccessibilityNodeInfo): Boolean {
        val t = n.text?.toString()?.trim() ?: ""
        if (t.matches(Regex("^0\\d:[0-5]\\d$"))) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (isAnswered(it)) return true } }
        return false
    }

    private fun handleSim(root: AccessibilityNodeInfo, sim: String): Boolean {
        if (!hasTxt(root, "เลือก SIM") && !hasTxt(root, "Select SIM")) return false
        if (simClickLock) return true
        val list = ArrayList<AccessibilityNodeInfo>(); getClicks(root, list)
        val btns = list.filter { n -> val ts = ArrayList<String>(); readAll(n, ts); val j = ts.joinToString(" "); j.isNotEmpty() && !j.contains("ยกเลิก") && !j.contains("Cancel", true) }
        val idx = if (sim == "ซิม 1") 0 else 1
        simClickLock = true; handler.postDelayed({ simClickLock = false }, 1200L)
        if (btns.size > idx) { btns[idx].performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
        val dm = resources.displayMetrics; val p = Path()
        p.moveTo(dm.widthPixels * 0.45f, dm.heightPixels * (if (sim == "ซิม 1") 0.72f else 0.81f))
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 80)).build(), null, null)
        return true
    }

    private fun hasTxt(n: AccessibilityNodeInfo, q: String): Boolean {
        if ((n.text?.toString() ?: "").contains(q, true)) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (hasTxt(it, q)) return true } }
        return false
    }

    private fun getClicks(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) {
        if (n.isClickable) l.add(n)
        for (i in 0 until n.childCount) n.getChild(i)?.let { getClicks(it, l) }
    }

    private fun readAll(n: AccessibilityNodeInfo, l: ArrayList<String>) {
        n.text?.toString()?.trim()?.let { if (it.isNotEmpty()) l.add(it) }
        for (i in 0 until n.childCount) n.getChild(i)?.let { readAll(it, l) }
    }

    private fun scan(n: AccessibilityNodeInfo): Boolean {
        val t = n.text?.toString() ?: ""; val d = n.contentDescription?.toString() ?: ""
        if ((t.contains("โทร") || d.contains("โทร") || d.contains("Call", true)) && n.isClickable) {
            val l = ArrayList<String>(); var p = n.parent; var dep = 0
            while (p != null && dep < 4) { read(p, l); if (l.size >= 3) break; p = p.parent; dep++ }
            val info = l.joinToString("|"); val key = info.take(80).ifEmpty { "${n.hashCode()}" }
            if (AutoCallState.calledItems.contains(key)) return false
            val cod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง")
            if ((AutoCallState.filterMode == "COD" && !cod) || (AutoCallState.filterMode == "Non-COD" && cod)) return false

            AutoCallState.isCallingNow = true; AutoCallState.addHistory(this, key); AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
            n.performAction(AccessibilityNodeInfo.ACTION_CLICK)

            val task = Runnable {
                if (AutoCallState.isRunning) {
                    hangup()
                    handler.postDelayed({ returnApp(); handler.postDelayed({ AutoCallState.isCallingNow = false }, AutoCallState.cooldownMs) }, if (AutoCallState.hangupDelayMs <= 1500L) 200L else 350L)
                }
            }
            hangupRunnable = task; handler.postDelayed(task, AutoCallState.hangupDelayMs + 1600L)
            return true
        }
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (scan(it)) return true } }
        return false
    }

    private fun returnApp() {
        lastWorkAppPackage?.let { pkg ->
            try { packageManager.getLaunchIntentForPackage(pkg)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT); startActivity(this); return } } catch (_: Exception) {}
        }
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun read(n: AccessibilityNodeInfo, l: ArrayList<String>) {
        n.text?.toString()?.trim()?.let { if (it.isNotEmpty() && it != "โทร") l.add(it) }
        for (i in 0 until n.childCount) n.getChild(i)?.let { read(it, l) }
    }

    private fun scroll() {
        val dm = resources.displayMetrics; val p = Path()
        p.moveTo(dm.widthPixels / 2f, dm.heightPixels * 0.75f); p.lineTo(dm.widthPixels / 2f, dm.heightPixels * 0.30f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 350)).build(), null, null)
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun hangup() {
        try { val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager; if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall() } catch (_: Exception) {}
        rootInActiveWindow?.let { clickEnd(it) }
        handler.postDelayed({
            try {
                val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                if (tel.callState == TelephonyManager.CALL_STATE_OFFHOOK) {
                    val dm = resources.displayMetrics; val p = Path(); p.moveTo(dm.widthPixels * 0.5f, dm.heightPixels * 0.86f)
                    dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 100)).build(), null, null)
                }
            } catch (_: Exception) {}
        }, 350L)
    }

    private fun clickEnd(n: AccessibilityNodeInfo): Boolean {
        val t = n.text?.toString() ?: ""; val d = n.contentDescription?.toString() ?: ""
        if (t.contains("วางสาย") || d.contains("วางสาย") || t.contains("สิ้นสุด") || d.contains("สิ้นสุด") || d.contains("End", true)) {
            if (n.isClickable) { n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = n.parent
            while (p != null) { if (p.isClickable) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (clickEnd(it)) return true } }
        return false
    }

    private fun beep() { try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100).startTone(ToneGenerator.TONE_PROP_BEEP2, 500) } catch (_: Exception) {} }
    override fun onInterrupt() { AutoCallState.isRunning = false }
}
