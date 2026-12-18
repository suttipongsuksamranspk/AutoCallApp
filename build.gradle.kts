plugins {
    id("com.android.application") version "8.2.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
}
cat << 'EOF' > app/src/main/java/com/example/autodialer/AutoCallAccessibilityService.kt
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
                                                EOF
                                                
                                                                                                                    }
                                                    }
                                    }
                        }
}