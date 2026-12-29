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
import android.view.KeyEvent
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
                    if (AutoCallState.blockIncoming) {
                        try { val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager; if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall() } catch (_: Exception) {}
                        return
                    } else {
                        hangupRunnable?.let { handler.removeCallbacks(it) }
                        AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
                        AutoCallState.onAutoStop?.invoke("มีสายโทรเข้า! หยุดอัตโนมัติ")
                        return
                    }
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

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun runNext(root: AccessibilityNodeInfo) {
        try {
            val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (tel.callState != TelephonyManager.CALL_STATE_IDLE) return
        } catch (_: Exception) {}

        if (AutoCallState.dailyLimit > 0 && AutoCallState.todayCount >= AutoCallState.dailyLimit) {
            AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
            playBeep(); AutoCallState.onAutoStop?.invoke("ครบโควตา ${AutoCallState.dailyLimit} สาย/วัน แล้ว")
            return
        }

        if (hasText(root, "รายละเอียดAWB") || hasText(root, "รายละเอียดพัสดุ") || hasText(root, "ประเภทการเซ็นรับ") || hasText(root, "ข้อมูลผู้รับ") || hasText(root, "ที่อยู่ผู้รับ")) {
            performGlobalAction(GLOBAL_ACTION_BACK); return
        }

        if (!scanTopToBottom(root)) {
            AutoCallState.isCallingNow = true; callStartTimeMs = System.currentTimeMillis()
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    AutoCallState.emptyScrollCount++
                    if (AutoCallState.emptyScrollCount >= 7) {
                        AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; AutoCallState.emptyScrollCount = 0
                        playBeep(); AutoCallState.onAutoStop?.invoke("โทรครบทุกรายการแล้ว!")
                    } else { scroll(); handler.postDelayed({ AutoCallState.isCallingNow = false }, 1950L) }
                } else { AutoCallState.isCallingNow = false }
            }, 500L)
        } else { AutoCallState.emptyScrollCount = 0 }
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun isDialerOrSimActive(): Boolean {
        try {
            val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (tel.callState != TelephonyManager.CALL_STATE_IDLE) return true
        } catch (_: Exception) {}
        val curRoot = rootInActiveWindow ?: return false
        val pkg = curRoot.packageName?.toString() ?: ""
        val active = pkg.contains("dialer", true) || pkg.contains("telecom", true) || pkg.contains("incallui", true) || pkg.contains("phone", true) ||
            hasText(curRoot, "เลือก SIM") || hasText(curRoot, "Select SIM") || hasText(curRoot, "กรุณาเลือกซิม") || hasText(curRoot, "เลือกซิม") || hasText(curRoot, "วางสาย")
        try { curRoot.recycle() } catch (_: Exception) {}
        return active
    }

    private fun scanTopToBottom(root: AccessibilityNodeInfo): Boolean {
        val dm = resources.displayMetrics
        val minTop = (dm.heightPixels * 0.16f).toInt(); val maxBottom = (dm.heightPixels * 0.91f).toInt()
        val minLeft = (dm.widthPixels * 0.76f).toInt(); val minRight = (dm.widthPixels * 0.85f).toInt()
        val allNodes = ArrayList<AccessibilityNodeInfo>(); collect(root, allNodes)

        val candidates = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        for (n in allNodes) {
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.top < minTop || r.bottom > maxBottom) continue
            if (r.left >= minLeft && r.right >= minRight && r.width() in 28..240 && r.height() in 28..240) {
                if (n.isClickable || (n.parent?.isClickable == true) || n.className?.contains("Image") == true) candidates.add(Pair(n, r))
            }
        }
        candidates.sortBy { it.second.top }

        val phoneIcons = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        for ((n, r) in candidates) {
            val hasMoreRight = candidates.any { (_, or) -> Math.abs(or.centerY() - r.centerY()) < 35 && or.centerX() > r.centerX() + 12 }
            if (!hasMoreRight && phoneIcons.none { (_, pr) -> Math.abs(pr.centerY() - r.centerY()) < 35 }) phoneIcons.add(Pair(n, r))
        }

        for ((n, r) in phoneIcons) {
            val cardTexts = ArrayList<String>(); var p = n.parent; var dep = 0
            while (p != null && dep < 5) { readAll(p, cardTexts); if (cardTexts.size >= 4) break; p = p.parent; dep++ }
            val info = cardTexts.joinToString("|"); if (info.isEmpty()) continue

            val key = cardTexts.firstOrNull { (it.startsWith("JT", true) && it.length >= 10) || (it.length in 10..18 && it.all { c -> c.isDigit() }) || it.contains("****") }
                ?: info.filter { it.isLetterOrDigit() }.take(45)
            if (key.isEmpty() || AutoCallState.calledItems.contains(key)) continue

            val isCod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง") || info.contains("฿") || info.contains("บาท")
            if ((AutoCallState.filterMode == "COD" && !isCod) || (AutoCallState.filterMode == "Non-COD" && isCod)) {
                AutoCallState.skippedCount++; AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size); continue
            }

            AutoCallState.isCallingNow = true; callStartTimeMs = System.currentTimeMillis()
            val exactBtn = p?.let { findCallButtonInRow(it) } ?: n
            val er = Rect(); exactBtn.getBoundsInScreen(er)
            val tapX = if (er.width() in 24..220) er.exactCenterX() else (if (r.width() <= 135) r.exactCenterX() else dm.widthPixels * 0.908f)
            val tapY = if (er.height() in 24..220) er.exactCenterY() else r.exactCenterY()

            val mode = getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).getInt("click_mode", 0)
            if (mode == 2) {
                val path = Path(); path.moveTo(tapX, tapY)
                dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 140)).build(), null, null)
            } else {
                val ok = performClickUpwards(exactBtn) || performClickUpwards(n)
                if (!ok) adaptiveClickCall(tapX, tapY)
                handler.postDelayed({
                    if (AutoCallState.isRunning && AutoCallState.isCallingNow && !isDialerOrSimActive()) {
                        val pRetry = Path(); pRetry.moveTo(tapX, tapY)
                        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(pRetry, 0, 145)).build(), null, null)
                    }
                }, 480L)
            }

            handler.postDelayed({
                if (!AutoCallState.isRunning) return@postDelayed
                if (!isDialerOrSimActive()) {
                    adaptiveClickCall(dm.widthPixels * 0.908f, tapY)
                    handler.postDelayed({
                        if (!AutoCallState.isRunning) return@postDelayed
                        AutoCallState.addHistory(this, key)
                        if (isDialerOrSimActive()) {
                            AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
                            val task = Runnable { hangupAndVerify() }; hangupRunnable = task; handler.postDelayed(task, AutoCallState.hangupDelayMs + 1400L)
                        } else { AutoCallState.isCallingNow = false; callStartTimeMs = 0L }
                    }, 1250L)
                } else {
                    AutoCallState.addHistory(this, key); AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
                    val task = Runnable { hangupAndVerify() }; hangupRunnable = task; handler.postDelayed(task, AutoCallState.hangupDelayMs + 1400L)
                }
            }, 1300L)
            return true
        }
        return false
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun hangupAndVerify() {
        val dm = resources.displayMetrics
        val tapHangup = {
            try { val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager; if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall() } catch (_: Exception) {}
            rootInActiveWindow?.let { clickHangup(it); try { it.recycle() } catch (_: Exception) {} }
            val p1 = Path(); p1.moveTo(dm.widthPixels * 0.50f, dm.heightPixels * 0.835f)
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p1, 0, 90)).build(), null, null)
            val p2 = Path(); p2.moveTo(dm.widthPixels * 0.50f, dm.heightPixels * 0.865f)
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p2, 120, 90)).build(), null, null)
        }
        tapHangup()
        handler.postDelayed({ tapHangup() }, 420L)
        handler.postDelayed({
            returnToWorkApp(); AutoCallState.batchCounter++
            val extraRest = if (AutoCallState.batchCounter % 20 == 0) 12000L else 0L
            if (extraRest > 0L) AutoCallState.onAutoStop?.invoke("พักเบรกกันซิมบล็อก 12 วิ (ครบ 20 สาย)...")
            handler.postDelayed({ AutoCallState.isCallingNow = false; callStartTimeMs = 0L }, AutoCallState.cooldownMs + extraRest)
        }, 900L)
    }

    private fun handleUniversalSimDialog(root: AccessibilityNodeInfo, targetSim: String): Boolean {
        val pkg = root.packageName?.toString() ?: ""
        val isSystemCallDialog = pkg.contains("telecom", true) || pkg.contains("dialer", true) || pkg.contains("incallui", true) || pkg.contains("android.server.telecom", true) || pkg.contains("samsung.android.incallui", true)
        val isSimDialog = hasText(root, "เลือก SIM") || hasText(root, "Select SIM") || hasText(root, "กรุณาเลือกซิม") || hasText(root, "เลือกซิม") || hasText(root, "Choose SIM") || hasText(root, "โทรด้วย") || hasText(root, "Call with") || (isSystemCallDialog && (hasText(root, "SIM 1") || hasText(root, "ซิม 1")))
        if (!isSimDialog) return false
        if (simClickLock) return true

        val targetNum = if (targetSim == "ซิม 1") "1" else "2"
        val allNodes = ArrayList<AccessibilityNodeInfo>(); collect(root, allNodes)
        var targetNode: AccessibilityNodeInfo? = null

        for (n in allNodes) {
            val txt = (n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")
            if (txt.contains("SIM $targetNum", true) || txt.contains("SIM$targetNum", true) || txt.contains("ซิม $targetNum", true) || txt.contains("ซิม$targetNum", true)) {
                targetNode = n
                break
            }
        }

        if (targetNode == null) {
            val clickables = ArrayList<AccessibilityNodeInfo>(); collectClickables(root, clickables)
            val simButtons = clickables.filter { node ->
                val texts = ArrayList<String>(); readAll(node, texts); val joined = texts.joinToString(" ")
                joined.isNotEmpty() && !joined.contains("ยกเลิก") && !joined.contains("Cancel", true) && !joined.contains("กรุณาเลือก") && !joined.contains("เลือก SIM") && !joined.contains("โทรด้วย")
            }
            val targetIndex = if (targetSim == "ซิม 1") 0 else 1
            if (simButtons.size > targetIndex) targetNode = simButtons[targetIndex]
        }

        if (targetNode != null) {
            simClickLock = true; handler.postDelayed({ simClickLock = false }, 1200L)
            var clickable: AccessibilityNodeInfo? = targetNode
            while (clickable != null && !clickable.isClickable) clickable = clickable.parent
            if (clickable == null || !clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                val r = Rect(); targetNode.getBoundsInScreen(r)
                val path = Path(); path.moveTo(r.exactCenterX(), r.exactCenterY())
                dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 80)).build(), null, null)
            }
            return true
        }
        return false
    }

    private fun clickHangup(node: AccessibilityNodeInfo): Boolean {
        val t = node.text?.toString() ?: ""; val d = node.contentDescription?.toString() ?: ""
        if (t.contains("วางสาย") || d.contains("วางสาย") || t.contains("สิ้นสุด") || d.contains("End", true) || d.contains("Decline", true)) {
            if (node.isClickable) { node.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = node.parent; while (p != null) { if (p.isClickable) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until node.childCount) { node.getChild(i)?.let { if (clickHangup(it)) return true } }
        return false
    }

    private fun returnToWorkApp() {
        val cur = rootInActiveWindow?.packageName?.toString() ?: ""
        if (cur != lastWorkAppPackage && !lastWorkAppPackage.isNullOrEmpty()) {
            try { packageManager.getLaunchIntentForPackage(lastWorkAppPackage!!)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT); startActivity(this) } } catch (_: Exception) {}
        }
    }

    private fun hasText(n: AccessibilityNodeInfo, q: String): Boolean { if ((n.text?.toString() ?: "").contains(q, true)) return true; for (i in 0 until n.childCount) { n.getChild(i)?.let { if (hasText(it, q)) return true } }; return false }
    private fun collect(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collect(it, l) } }
    private fun collectClickables(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { if (n.isClickable) l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collectClickables(it, l) } }
    private fun readAll(n: AccessibilityNodeInfo, l: ArrayList<String>) { n.text?.toString()?.trim()?.let { if (it.isNotEmpty()) l.add(it) }; for (i in 0 until n.childCount) n.getChild(i)?.let { readAll(it, l) } }

    private fun scroll() {
        val dm = resources.displayMetrics; val p = Path()
        p.moveTo(dm.widthPixels / 2f, dm.heightPixels * 0.68f); p.lineTo(dm.widthPixels / 2f, dm.heightPixels * 0.47f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 360)).build(), null, null)
    }

    @Suppress("DEPRECATION")
    private fun playBeep() {
        try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100).startTone(ToneGenerator.TONE_PROP_BEEP2, 600) } catch (_: Exception) {}
        try { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).vibrate(400L) } catch (_: Exception) {}
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (AutoCallState.isRunning && event?.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && event.action == KeyEvent.ACTION_DOWN) {
            hangupRunnable?.let { handler.removeCallbacks(it) }
            AutoCallState.isRunning = false; AutoCallState.isCallingNow = false
            AutoCallState.onAutoStop?.invoke("กดปุ่มลดเสียง • หยุดฉุกเฉิน")
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onInterrupt() { AutoCallState.isRunning = false }

    private fun adaptiveClickCall(x: Float, y: Float) {
        val mode = getSharedPreferences("AutoCallPrefs", Context.MODE_PRIVATE).getInt("click_mode", 0)
        val dm = resources.displayMetrics
        var clickedNode = false
        if (mode == 0 || mode == 1) {
            val root = rootInActiveWindow
            if (root != null) {
                val q = java.util.ArrayDeque<AccessibilityNodeInfo>()
                q.add(root)
                val r = Rect()
                var best: AccessibilityNodeInfo? = null
                while (q.isNotEmpty()) {
                    val n = q.removeFirst()
                    n.getBoundsInScreen(r)
                    if (Math.abs(r.centerY() - y.toInt()) <= (45 * dm.density).toInt() && r.centerX() >= (dm.widthPixels * 0.75f).toInt()) {
                        if (n.isClickable) best = n
                        else if (n.parent?.isClickable == true) best = n.parent
                        else if (n.parent?.parent?.isClickable == true) best = n.parent.parent
                    }
                    for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
                }
                if (best != null) clickedNode = best.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
        }
        if (mode == 2 || (mode == 0 && !clickedNode)) {
            val p = Path(); p.moveTo(x, y)
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 135)).build(), null, null)
        }
    }

    private fun findCallButtonInRow(rowNode: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val dm = resources.displayMetrics
        val q = java.util.ArrayDeque<AccessibilityNodeInfo>()
        q.add(rowNode)
        var bestBtn: AccessibilityNodeInfo? = null
        var bestScore = -1
        val r = Rect()
        while (q.isNotEmpty()) {
            val n = q.removeFirst()
            n.getBoundsInScreen(r)
            if (r.width() < 20 || r.height() < 20 || r.width() > 280 || r.height() > 280) {
                for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
                continue
            }
            val idName = n.viewIdResourceName ?: ""
            val desc = n.contentDescription?.toString() ?: ""
            val cls = n.className?.toString() ?: ""
            var score = 0
            if (idName.contains("call", true) || idName.contains("phone", true) || idName.contains("tel", true)) score += 100
            if (desc.contains("โทร", true) || desc.contains("call", true) || desc.contains("phone", true)) score += 100
            if (r.centerX() >= (dm.widthPixels * 0.72f).toInt()) score += 40
            if (cls.contains("Image", true) || cls.contains("Button", true)) score += 20
            if (n.isClickable) score += 15
            if (score > bestScore && r.centerX() >= (dm.widthPixels * 0.68f).toInt()) {
                bestScore = score
                bestBtn = n
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
        }
        return bestBtn
    }


    private fun performClickUpwards(node: AccessibilityNodeInfo?): Boolean {
        var cur = node
        var depth = 0
        while (cur != null && depth < 4) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            cur = cur.parent
            depth++
        }
        return false
    }

}