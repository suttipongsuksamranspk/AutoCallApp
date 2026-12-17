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
    private var scrollAttempts = 0

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!AutoCallState.isRunning || AutoCallState.isCallingNow) return
        val rootNode = rootInActiveWindow ?: return

        val clicked = scanAndClickCallButton(rootNode)
        if (!clicked) {
            // ถ้าหน้าจอปัจจุบันไม่มีคิวให้โทรแล้ว ให้สั่งไถหน้าจอลง (Auto-Scroll)
            AutoCallState.isCallingNow = true
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    performScrollDown()
                }
                handler.postDelayed({
                    AutoCallState.isCallingNow = false
                }, 1500L)
            }, 1000L)
        } else {
            scrollAttempts = 0
        }
    }

    private fun scanAndClickCallButton(node: AccessibilityNodeInfo): Boolean {
        val text = node.text?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""

        if ((text.contains("โทร") || desc.contains("โทร") || desc.contains("Call", ignoreCase = true)) && node.isClickable) {
            // ตรวจสอบข้อมูลของกล่องพัสดุที่ปุ่มโทรนี้อาศัยอยู่
            val cardTexts = mutableListOf<String>()
            var parent = node.parent
            var depth = 0
            while (parent != null && depth < 4) {
                collectTexts(parent, cardTexts)
                if (cardTexts.size >= 3) break
                parent = parent.parent
                depth++
            }

            val combinedInfo = cardTexts.joinToString(" | ")
            val itemKey = combinedInfo.take(80).ifEmpty { "${node.hashCode()}" }

            // 1. เช็กว่าเคยโทรรายการนี้ไปแล้วหรือยัง (ป้องกันการโทรซ้ำ)
            if (AutoCallState.calledItems.contains(itemKey)) {
                return false
            }

            // 2. เช็กเงื่อนไขกรองงาน COD / Non-COD
            val isCodItem = combinedInfo.contains("COD", ignoreCase = true) || combinedInfo.contains("เก็บเงินปลายทาง")
            if (AutoCallState.filterMode == "COD" && !isCodItem) return false
            if (AutoCallState.filterMode == "Non-COD" && isCodItem) return false

            // 3. บันทึกประวัติและสั่งกดโทรออก
            AutoCallState.isCallingNow = true
            AutoCallState.calledItems.add(itemKey)
            AutoCallState.onCountUpdated?.invoke(AutoCallState.calledItems.size)

            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)

            // 4. รอตามเวลาที่ตั้งไว้ (+1.5 วินาทีเผื่อเวลาต่อสาย) แล้ววางสายอัตโนมัติ
            val totalWait = AutoCallState.hangupDelayMs + 1500L
            handler.postDelayed({
            endCurrentCall()
            handler.postDelayed({
                AutoCallState.isCallingNow = false
            }, 2000L)
        }, totalWait)
        return true
    }

    for (i in 0 until node.childCount) {
        val child = node.getChild(i) ?: continue
        if (scanAndClickCallButton(child)) return true
    }
    return false
}

private fun collectTexts(node: AccessibilityNodeInfo, list: MutableList<String>) {
    node.text?.toString()?.trim()?.let { if (it.isNotEmpty() && it != "โทร") list.add(it) }
    for (i in 0 until node.childCount) {
        node.getChild(i)?.let { collectTexts(it, list) }
    }
}

private fun performScrollDown() {
    val displayMetrics = resources.displayMetrics
    val width = displayMetrics.widthPixels
    val height = displayMetrics.heightPixels

    val path = Path().apply {
        moveTo(width / 2f, height * 0.75f)
        lineTo(width / 2f, height * 0.30f)
    }
    val gesture = GestureDescription.Builder()
        .addStroke(GestureDescription.StrokeDescription(path, 0, 400))
        .build()
    dispatchGesture(gesture, null, null)
}

@SuppressLint("MissingPermission")
private fun endCurrentCall() {
    val telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) telecomManager.endCall()
}

override fun onInterrupt() { AutoCallState.isRunning = false }
}
