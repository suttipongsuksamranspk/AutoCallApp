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
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AutoCallAccessibilityService : AccessibilityService() {
        private val handler = Handler(Looper.getMainLooper())

            override fun onAccessibilityEvent(event: AccessibilityEvent?) {
                        if (!AutoCallState.isRunning || AutoCallState.isCallingNow) return
                                val rootNode = rootInActiveWindow ?: return

                                        if (!scanAndClick(rootNode)) {
                                                        AutoCallState.isCallingNow = true
                                                                    handler.postDelayed({
                                                                                        if (AutoCallState.isRunning) scrollDown()
                                                                                                        handler.postDelayed({ AutoCallState.isCallingNow = false }, 1500L)
                                                                    }, 1000L)
                                        }
            }

                private fun scanAndClick(node: AccessibilityNodeInfo): Boolean {
                            val text = node.text?.toString() ?: ""
                                    val desc = node.contentDescription?.toString() ?: ""

                                            if ((text.contains("โทร") || desc.contains("โทร") || desc.contains("Call", true)) && node.isClickable) {
                                                            val texts = ArrayList<String>()
                                                                        var p = node.parent
                                                                                    var d = 0
                                                                                                while (p != null && d < 4) {
                                                                                                                    getTexts(p, texts)
                                                                                                                                    if (texts.size >= 3) break
                                                                                                                                                    p = p.parent
                                                                                                                                                                    d++
                                                                                                }

                                                                                                            val info = texts.joinToString("|")
                                                                                                                        val key = info.take(80).ifEmpty { "${node.hashCode()}" }
                                                                                                                                    if (AutoCallState.calledItems.contains(key)) return false

                                                                                                                                                val isCod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง")
                                                                                                                                                            if (AutoCallState.filterMode == "COD" && !isCod) return false
                                                                                                                                                                        if (AutoCallState.filterMode == "Non-COD" && isCod) return false

                                                                                                                                                                                    AutoCallState.isCallingNow = true
                                                                                                                                                                                                AutoCallState.calledItems.add(key)
                                                                                                                                                                                                            AutoCallState.onCountUpdated?.invoke(AutoCallState.calledItems.size)
                                                                                                                                                                                                                        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)

                                                                                                                                                                                                                                    handler.postDelayed({
                                                                                                                                                                                                                                                        endCall()
                                                                                                                                                                                                                                                                        handler.postDelayed({ AutoCallState.isCallingNow = false }, 2000L)
                                                                                                                                                                                                                                    }, AutoCallState.hangupDelayMs + 1500L)
                                                                                                                                                                                                                                                return true
                                            }

                                                    for (i in 0 until node.childCount) {
                                                                    val child = node.getChild(i) ?: continue
                                                                                if (scanAndClick(child)) return true
                                                    }
                                                            return false
                }

                    private fun getTexts(node: AccessibilityNodeInfo, list: ArrayList<String>) {
                                node.text?.toString()?.trim()?.let { if (it.isNotEmpty() && it != "โทร") list.add(it) }
                                        for (i in 0 until node.childCount) node.getChild(i)?.let { getTexts(it, list) }
                    }

                        private fun scrollDown() {
                                    val dm = resources.displayMetrics
                                            val path = Path()
                                                    path.moveTo(dm.widthPixels / 2f, dm.heightPixels * 0.75f)
                                                            path.lineTo(dm.widthPixels / 2f, dm.heightPixels * 0.30f)
                                                                    val gesture = GestureDescription.Builder()
                                                                                .addStroke(GestureDescription.StrokeDescription(path, 0, 400))
                                                                                            .build()
                                                                                                    dispatchGesture(gesture, null, null)
                        }

                            @SuppressLint("MissingPermission")
                                private fun endCall() {
                                            val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall()
                                }

                                    override fun onInterrupt() { AutoCallState.isRunning = false }
}
EOF
git add . && git commit -m "Clean V2 Service" && git push

                                                                    })
                                        }
            }
}