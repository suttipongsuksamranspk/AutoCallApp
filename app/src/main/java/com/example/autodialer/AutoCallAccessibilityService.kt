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
        val currentPkg = root.packageName?.toString()

        if (AutoCallState.isRunning) {
            try {
                val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                if (tel.callState == TelephonyManager.CALL_STATE_RINGING) {
                    hangupRunnable?.let { handler.removeCallbacks(it) }
                    AutoCallState.isRunning = false
                    AutoCallState.isCallingNow = false
                    AutoCallState.onAutoStop?.invoke("มีสายโทรเข้า! หยุดอัตโนมัติ")
                    return
                }
            } catch (_: Exception) {}
        }

        if (!currentPkg.isNullOrEmpty() &&
            currentPkg != packageName &&
            !currentPkg.contains("dialer", true) &&
            !currentPkg.contains("telecom", true) &&
            !currentPkg.contains("incallui", true) &&
            !currentPkg.contains("launcher", true) &&
            !currentPkg.contains("systemui", true)
        ) {
            lastWorkAppPackage = currentPkg
        }

        if (AutoCallState.isRunning && AutoCallState.isCallingNow && AutoCallState.hangupDelayMs > 1500L) {
            if (isCallAnswered(root)) {
                hangupRunnable?.let { handler.removeCallbacks(it) }
                AutoCallState.isRunning = false
                AutoCallState.isCallingNow = false
                if (AutoCallState.autoSpeaker) turnOnSpeaker(root)
                AutoCallState.onAutoStop?.invoke("ลูกค้ารับสายแล้ว! หยุดอัตโนมัติ")
                return
            }
        }

        if (AutoCallState.isRunning && AutoCallState.simMode != "ปกติ") {
            if (handleSimDialog(root, AutoCallState.simMode)) return
        }

        if (!AutoCallState.isRunning || AutoCallState.isCallingNow) return

        if (!scan(root)) {
            AutoCallState.isCallingNow = true
            val scrollWait = if (AutoCallState.hangupDelayMs <= 1500L) 500L else 1000L
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    AutoCallState.emptyScrollCount++
                    if (AutoCallState.emptyScrollCount >= 3) {
                        AutoCallState.isRunning = false
                        AutoCallState.isCallingNow = false
                        AutoCallState.emptyScrollCount = 0
                        playBeep()
                        AutoCallState.onAutoStop?.invoke("โทรครบทุกรายการแล้ว!")
                    } else {
                        scroll()
                        val afterScroll = if (AutoCallState.hangupDelayMs <= 1500L) 800L else 1500L
                        handler.postDelayed({ AutoCallState.isCallingNow = false }, afterScroll)
                    }
                } else {
                    AutoCallState.isCallingNow = false
                }
            }, scrollWait)
        } else {
            AutoCallState.emptyScrollCount = 0
        }
    }

    @Suppress("DEPRECATION")
    private fun turnOnSpeaker(root: AccessibilityNodeInfo) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_CALL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speaker = am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                if (speaker != null) am.setCommunicationDevice(speaker)
            } else {
                am.isSpeakerphoneOn = true
            }
        } catch (_: Exception) {}
        clickSpeakerButton(root)
    }

    private fun clickSpeakerButton(node: AccessibilityNodeInfo): Boolean {
        val t = node.text?.toString() ?: ""
        val d = node.contentDescription?.toString() ?: ""
        if (t.contains("ลำโพง") || d.contains("ลำโพง") || d.contains("Speaker", true)) {
            if (node.isClickable && !node.isSelected) { node.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = node.parent
            while (p != null) { if (p.isClickable && !p.isSelected) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            if (clickSpeakerButton(c)) return true
        }
        return false
    }

    private fun isCallAnswered(node: AccessibilityNodeInfo): Boolean {
        val t = node.text?.toString()?.trim() ?: ""
        if (t.matches(Regex("^0\\d:[0-5]\\d$"))) return true
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            if (isCallAnswered(c)) return true
        }
        return false
    }

    private fun handleSimDialog(root: AccessibilityNodeInfo, targetSim: String): Boolean {
        if (!hasText(root, "เลือก SIM") && !hasText(root, "Select SIM")) return false
        if (simClickLock) return true

        val clickables = ArrayList<AccessibilityNodeInfo>()
        collectClickables(root, clickables)

        val simButtons = clickables.filter { node ->
            val texts = ArrayList<String>()
            readAll(node, texts)
            val joined = texts.joinToString(" ")
            joined.isNotEmpty() && !joined.contains("ยกเลิก") && !joined.contains("Cancel", true)
        }

        val targetIndex = if (targetSim == "ซิม 1") 0 else 1
        simClickLock = true
        handler.postDelayed({ simClickLock = false }, 1200L)

        if (simButtons.size > targetIndex) {
            simButtons[targetIndex].performAction(AccessibilityNodeInfo.ACTION_CLICK)
            return true
        }

        val dm = resources.displayMetrics
        val yRatio = if (targetSim == "ซิม 1") 0.72f else 0.81f
        val p = Path()
        p.moveTo(dm.widthPixels * 0.45f, dm.heightPixels * yRatio)
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 80)).build()
        dispatchGesture(g, null, null)
        return true
    }

    private fun hasText(node: AccessibilityNodeInfo, query: String): Boolean {
        val t = node.text?.toString() ?: ""
        if (t.contains(query, true)) return true
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            if (hasText(c, query)) return true
        }
        return false
    }

    private fun collectClickables(node: AccessibilityNodeInfo, list: ArrayList<AccessibilityNodeInfo>) {
        if (node.isClickable) list.add(node)
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectClickables(it, list) }
        }
    }

    private fun readAll(node: AccessibilityNodeInfo, list: ArrayList<String>) {
        node.text?.toString()?.trim()?.let { if (it.isNotEmpty()) list.add(it) }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { readAll(it, list) }
        }
    }

    private fun scan(node: AccessibilityNodeInfo): Boolean {
        val t = node.text?.toString() ?: ""
        val d = node.contentDescription?.toString() ?: ""

        if ((t.contains("โทร") || d.contains("โทร") || d.contains("Call", true)) && node.isClickable) {
            val list = ArrayList<String>()
            var p = node.parent
            var depth = 0
            while (p != null && depth < 4) {
                read(p, list)
                if (list.size >= 3) break
                p = p.parent
                depth++
            }

            val info = list.joinToString("|")
            val key = info.take(80).ifEmpty { "${node.hashCode()}" }
            if (AutoCallState.calledItems.contains(key)) return false

            val isCod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง")
            if (AutoCallState.filterMode == "COD" && !isCod) return false
            if (AutoCallState.filterMode == "Non-COD" && isCod) return false

            AutoCallState.isCallingNow = true
            AutoCallState.addHistory(this, key)
            AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)

            val waitReturn = if (AutoCallState.hangupDelayMs <= 1500L) 200L else 350L

            val task = Runnable {
                if (AutoCallState.isRunning) {
                    hangup()
                    handler.postDelayed({
                        returnToWorkApp()
                        handler.postDelayed({ AutoCallState.isCallingNow = false }, AutoCallState.cooldownMs)
                    }, waitReturn)
                }
            }
            hangupRunnable = task
            handler.postDelayed(task, AutoCallState.hangupDelayMs + 1600L)
            return true
        }

        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            if (scan(c)) return true
        }
        return false
    }

    private fun returnToWorkApp() {
        val targetPkg = lastWorkAppPackage
        if (!targetPkg.isNullOrEmpty()) {
            try {
                val launchIntent = packageManager.getLaunchIntentForPackage(targetPkg)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    startActivity(launchIntent)
                    return
                }
            } catch (_: Exception) {}
        }
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun read(n: AccessibilityNodeInfo, l: ArrayList<String>) {
        n.text?.toString()?.trim()?.let { if (it.isNotEmpty() && it != "โทร") l.add(it) }
        for (i in 0 until n.childCount) n.getChild(i)?.let { read(it, l) }
    }

    private fun scroll() {
        val dm = resources.displayMetrics
        val path = Path()
        path.moveTo(dm.widthPixels / 2f, dm.heightPixels * 0.75f)
        path.lineTo(dm.widthPixels / 2f, dm.heightPixels * 0.30f)
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 350)).build()
        dispatchGesture(g, null, null)
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun hangup() {
        try {
            val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall()
        } catch (_: Exception) {}

        rootInActiveWindow?.let { clickHangup(it) }

        handler.postDelayed({
            try {
                val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                if (tel.callState == TelephonyManager.CALL_STATE_OFFHOOK) {
                    val dm = resources.displayMetrics
                    val p = Path()
                    p.moveTo(dm.widthPixels * 0.5f, dm.heightPixels * 0.86f)
                    val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 100)).build()
                    dispatchGesture(g, null, null)
                }
            } catch (_: Exception) {}
        }, 350L)
    }

    private fun clickHangup(node: AccessibilityNodeInfo): Boolean {
        val t = node.text?.toString() ?: ""
        val d = node.contentDescription?.toString() ?: ""
        if (t.contains("วางสาย") || d.contains("วางสาย") || t.contains("สิ้นสุด") || d.contains("สิ้นสุด") || d.contains("End", true)) {
            if (node.isClickable) { node.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = node.parent
            while (p != null) { if (p.isClickable) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            if (clickHangup(c)) return true
        }
        return false
    }

    private fun playBeep() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
        } catch (_: Exception) {}
    }

    override fun onInterrupt() { AutoCallState.isRunning = false }
}
