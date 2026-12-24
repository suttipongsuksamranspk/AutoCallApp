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

                            private val heartbeat = object : Runnable {
                                        override fun run() {
                                                        if (AutoCallState.isRunning) {
                                                                            if (AutoCallState.isCallingNow && callStartTimeMs > 0L && (System.currentTimeMillis() - callStartTimeMs > 11500L)) {
                                                                                                    AutoCallState.isCallingNow = false; callStartTimeMs = 0L; returnToWorkApp()
                                                                            }
                                                                                            if (!AutoCallState.isCallingNow) {
                                                                                                                    rootInActiveWindow?.let { runNext(it); try { it.recycle() } catch (_: Exception) {} }
                                                                                            }
                                                        }
                                                                    handler.postDelayed(this, 1000L)
                                        }
                            }

                                override fun onServiceConnected() { super.onServiceConnected(); handler.post(heartbeat) }

                                    @SuppressLint("MissingPermission", "DEPRECATION")
                                        override fun onAccessibilityEvent(event: AccessibilityEvent?) {
                                                    if (!AutoCallState.isRunning) return
                                                            val root = rootInActiveWindow ?: return
                                                                    try {
                                                                                    val pkg = root.packageName?.toString() ?: ""
                                                                                                try {
                                                                                                                    val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                                                                                                                                    if (tel.callState == TelephonyManager.CALL_STATE_RINGING) {
                                                                                                                                                            hangupRunnable?.let { handler.removeCallbacks(it) }
                                                                                                                                                                                AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
                                                                                                                                                                                                    AutoCallState.onAutoStop?.invoke("มีสายโทรเข้า! หยุดอัตโนมัติ")
                                                                                                                                                                                                                        return
                                                                                                                                    }
                                                                                                } catch (_: Exception) {}

                                                                                                            if (pkg.isNotEmpty() && pkg != packageName && !pkg.contains("dialer", true) &&
                                                                                                                            !pkg.contains("telecom", true) && !pkg.contains("incallui", true) &&
                                                                                                                                            !pkg.contains("contacts", true) && !pkg.contains("launcher", true) &&
                                                                                                                                                            !pkg.contains("systemui", true) && !pkg.contains("phone", true)) {
                                                                                                                                                                                lastWorkAppPackage = pkg
                                                                                                                                                            }

                                                                                                                                                                        if (AutoCallState.simMode != "ปกติ" && handleUniversalSimDialog(root, AutoCallState.simMode)) return
                                                                                                                                                                                    if (!AutoCallState.isCallingNow) runNext(root)
                                                                    } finally { try { root.recycle() } catch (_: Exception) {} }
                                        }
                                        EOF
                                        
                                                                            }
                                                        }
                                        }
                            }
}