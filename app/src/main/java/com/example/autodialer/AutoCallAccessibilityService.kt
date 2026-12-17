package com.example.autodialer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Path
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val root = rootInActiveWindow ?: return

        // 1. ระบบช่วยจิ้มเลือกซิมอัตโนมัติหากมีป๊อปอัปถามซิมเด้งขึ้นมา
        if (AutoCallState.isRunning && AutoCallState.simMode != "ปกติ") {
            if (trySelectSim(root, AutoCallState.simMode)) return
        }

        if (!AutoCallState.isRunning || AutoCallState.isCallingNow) return

        // 2. ค้นหาและกดโทรรายการถัดไป
        if (!scan(root)) {
            AutoCallState.isCallingNow = true
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    AutoCallState.emptyScrollCount++
                    if (AutoCallState.emptyScrollCount >= 3) {
                        // ไถจนสุดจอ 3 รอบแล้วไม่เจอคิวใหม่ -> หยุดอัตโนมัติ + ส่งเสียงเตือน
                        AutoCallState.isRunning = false
                        AutoCallState.isCallingNow = false
                        AutoCallState.emptyScrollCount = 0
                        playDoneBeep()
                        AutoCallState.onAutoStop?.invoke()
                        return@postDelayed
                    }
                    scroll()
                }
                handler.postDelayed({ AutoCallState.isCallingNow = false }, 1500L)
            }, 1000L)
        } else {
            AutoCallState.emptyScrollCount = 0
        }
    }

    private fun trySelectSim(node: AccessibilityNodeInfo, targetSim: String): Boolean {
        val t = node.text?.toString() ?: ""
        val d = node.contentDescription?.toString() ?: ""
        val num = if (targetSim == "ซิม 1") "1" else "2"

        if (t.equals(targetSim, true) || t.equals("SIM $num", true) || t.equals("SIM$num", true) ||
            d.contains(targetSim, true) || d.contains("SIM $num", true)) {
            if (node.isClickable) {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                return true
            }
            var p = node.parent
            while (p != null) {
                if (p.isClickable) {
                    p.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    return true
                }
                p = p.parent
            }
        }
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            if (trySelectSim(c, targetSim)) return true
        }
        return false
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

            handler.postDelayed({
                hangup()
                handler.postDelayed({ AutoCallState.isCallingNow = false }, AutoCallState.cooldownMs)
            }, AutoCallState.hangupDelayMs + 1500L)
            return true
        }

        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            if (scan(c)) return true
        }
        return false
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
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 400)).build()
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
        }, 400L)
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

    private fun playDoneBeep() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
        } catch (_: Exception) {}
    }

    override fun onInterrupt() { AutoCallState.isRunning = false }
}
