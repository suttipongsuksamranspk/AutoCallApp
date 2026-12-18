package com.example.autodialer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AutoCallAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var slotIndex = 0
    private var lastWorkApp: String? = null
    private var hangupTask: Runnable? = null

    private val loopRunnable = object : Runnable {
        override fun run() {
            if (AutoCallState.isRunning && !AutoCallState.isCallingNow) {
                executeNextStep()
            }
            handler.postDelayed(this, 800L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.post(loopRunnable)
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!AutoCallState.isRunning) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: ""

        if (pkg.isNotEmpty() && pkg != packageName && !pkg.contains("dialer", true) &&
            !pkg.contains("telecom", true) && !pkg.contains("incallui", true) &&
            !pkg.contains("contacts", true) && !pkg.contains("launcher", true) &&
            !pkg.contains("systemui", true)) {
            lastWorkApp = pkg
        }

        if (AutoCallState.simMode != "ปกติ") {
            if (clickSim(root, AutoCallState.simMode)) return
        }

        if (AutoCallState.isCallingNow && AutoCallState.hangupDelayMs > 1500L) {
            if (checkAnswered(root)) {
                hangupTask?.let { handler.removeCallbacks(it) }
                AutoCallState.isRunning = false
                AutoCallState.isCallingNow = false
                if (AutoCallState.autoSpeaker) {
                    try {
                        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        am.mode = AudioManager.MODE_IN_CALL
                        am.isSpeakerphoneOn = true
                    } catch (_: Exception) {}
                }
                AutoCallState.onAutoStop?.invoke("ลูกค้ารับสายแล้ว! หยุดอัตโนมัติ")
            }
        }
    }

    private fun executeNextStep() {
        AutoCallState.isCallingNow = true
        val dm = resources.displayMetrics

        // สลับแตะการ์ดใบที่ 1 (Y = 43.5%) และ ใบที่ 2 (Y = 67.2%) แล้วไถเลื่อนขึ้น
        if (slotIndex < 2) {
            val tapX = dm.widthPixels * 0.908f
            val tapY = if (slotIndex == 0) (dm.heightPixels * 0.435f) else (dm.heightPixels * 0.672f)
            slotIndex++

            val count = AutoCallState.calledItems.size + 1
            AutoCallState.addHistory(this, "call_$count")
            AutoCallState.onUpdate?.invoke(count)

            tapScreen(tapX, tapY)

            val task = Runnable {
                forceHangup()
                handler.postDelayed({
                    backToWorkApp()
                    handler.postDelayed({ AutoCallState.isCallingNow = false }, AutoCallState.cooldownMs)
                }, 500L)
            }
            hangupTask = task
            handler.postDelayed(task, AutoCallState.hangupDelayMs + 1800L)
        } else {
            // ครบ 2 ใบแล้ว ไถหน้าจอเลื่อนขึ้นมา 2 ใบเต็มๆ แล้วเริ่มแตะใหม่
            slotIndex = 0
            val p = Path()
            p.moveTo(dm.widthPixels * 0.5f, dm.heightPixels * 0.76f)
            p.lineTo(dm.widthPixels * 0.5f, dm.heightPixels * 0.28f)
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 450)).build(), null, null)
            handler.postDelayed({ AutoCallState.isCallingNow = false }, 1200L)
        }
    }

    private fun tapScreen(x: Float, y: Float) {
        val p = Path()
        p.moveTo(x, y)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 80)).build(), null, null)
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun forceHangup() {
        try {
            val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall()
        } catch (_: Exception) {}
        val dm = resources.displayMetrics
        tapScreen(dm.widthPixels * 0.50f, dm.heightPixels * 0.828f)
    }

    private fun backToWorkApp() {
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({
            val cur = rootInActiveWindow?.packageName?.toString() ?: ""
            if (cur != lastWorkApp && !lastWorkApp.isNullOrEmpty()) {
                try {
                    packageManager.getLaunchIntentForPackage(lastWorkApp!!)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        startActivity(this)
                    }
                } catch (_: Exception) {}
            }
        }, 400L)
    }

    private fun clickSim(n: AccessibilityNodeInfo, sim: String): Boolean {
        val t = n.text?.toString() ?: ""
        val num = if (sim == "ซิม 1") "1" else "2"
        if (t.equals(sim, true) || t.equals("SIM $num", true) || t.equals("SIM$num", true)) {
            if (n.isClickable) { n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = n.parent
            while (p != null) { if (p.isClickable) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            if (clickSim(c, sim)) return true
        }
        return false
    }

    private fun checkAnswered(n: AccessibilityNodeInfo): Boolean {
        val t = n.text?.toString()?.trim() ?: ""
        if (t.matches(Regex("^0[0-9]:[0-5][0-9]$"))) return true
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            if (checkAnswered(c)) return true
        }
        return false
    }

    override fun onInterrupt() {
        AutoCallState.isRunning = false
        AutoCallState.isCallingNow = false
    }
}
