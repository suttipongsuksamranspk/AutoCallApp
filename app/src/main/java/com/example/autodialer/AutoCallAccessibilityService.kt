package com.example.autodialer

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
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
        scanAndClickCallButton(rootNode)
    }

    private fun scanAndClickCallButton(node: AccessibilityNodeInfo) {
        val text = node.text?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        if ((text.contains("โทร") || desc.contains("โทร") || desc.contains("Call", ignoreCase = true)) && node.isClickable) {
            AutoCallState.isCallingNow = true
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            handler.postDelayed({
                endCurrentCall()
                handler.postDelayed({ AutoCallState.isCallingNow = false }, 2000L)
            }, 6000L)
            return
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            scanAndClickCallButton(child)
            if (AutoCallState.isCallingNow) break
        }
    }

    @SuppressLint("MissingPermission")
    private fun endCurrentCall() {
        val telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) telecomManager.endCall()
    }

    override fun onInterrupt() { AutoCallState.isRunning = false }
}
