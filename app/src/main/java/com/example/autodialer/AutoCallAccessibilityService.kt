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
                if (AutoCallState.isCallingNow && callStartTimeMs > 0L && (System.currentTimeMillis() - callStartTimeMs > 11000L)) {
                    AutoCallState.isCallingNow = false
                    callStartTimeMs = 0L
                    returnToWorkApp()
                }
                if (!AutoCallState.isCallingNow) {
                    val root = rootInActiveWindow
                    if (root != null) {
                        runNext(root)
                        try { root.recycle() } catch (_: Exception) {}
                    }
                }
            }
            handler.postDelayed(this, 950L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.post(heartbeat)
    }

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

            if (AutoCallState.simMode != "ปกติ") {
                if (handleUniversalSimDialog(root, AutoCallState.simMode)) return
            }

            if (!AutoCallState.isCallingNow) {
                runNext(root)
            }
        } finally {
            try { root.recycle() } catch (_: Exception) {}
        }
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
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }

        if (!scanTopToBottom(root)) {
            AutoCallState.isCallingNow = true
            callStartTimeMs = System.currentTimeMillis()
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    AutoCallState.emptyScrollCount++
                    if (AutoCallState.emptyScrollCount >= 7) {
                        AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; AutoCallState.emptyScrollCount = 0
                        playBeep(); AutoCallState.onAutoStop?.invoke("โทรครบทุกรายการแล้ว!")
                    } else {
                        scroll()
                        handler.postDelayed({ AutoCallState.isCallingNow = false }, 1350L)
                    }
                } else {
                    AutoCallState.isCallingNow = false
                }
            }, 450L)
        } else {
            AutoCallState.emptyScrollCount = 0
        }
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun isDialerOrSimActive(): Boolean {
        try {
            val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (tel.callState != TelephonyManager.CALL_STATE_IDLE) return true
        } catch (_: Exception) {}
        val curRoot = rootInActiveWindow ?: return false
        val pkg = curRoot.packageName?.toString() ?: ""
        val active = pkg.contains("dialer", true) || pkg.contains("telecom", true) ||
            pkg.contains("incallui", true) || pkg.contains("phone", true) ||
            hasText(curRoot, "เลือก SIM") || hasText(curRoot, "Select SIM") ||
            hasText(curRoot, "กรุณาเลือกซิม") || hasText(curRoot, "เลือกซิม") || hasText(curRoot, "วางสาย")
        try { curRoot.recycle() } catch (_: Exception) {}
        return active
    }

    private fun scanTopToBottom(root: AccessibilityNodeInfo): Boolean {
        val dm = resources.displayMetrics
        val minTop = (dm.heightPixels * 0.16f).toInt()
        val maxBottom = (dm.heightPixels * 0.91f).toInt()
        val minLeft = (dm.widthPixels * 0.83f).toInt()
        val minRight = (dm.widthPixels * 0.90f).toInt()

        val allNodes = ArrayList<AccessibilityNodeInfo>()
        collect(root, allNodes)

        val candidates = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        for (n in allNodes) {
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.top < minTop || r.bottom > maxBottom) continue
            if (r.left >= minLeft && r.right >= minRight && r.width() in 38..155 && r.height() in 38..155) {
                if (n.isClickable || (n.parent?.isClickable == true) || n.className?.contains("Image") == true) {
                    candidates.add(Pair(n, r))
                }
            }
        }

        candidates.sortBy { it.second.top }

        val phoneIcons = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        for ((n, r) in candidates) {
            val hasMoreRight = candidates.any { (_, or) -> Math.abs(or.centerY() - r.centerY()) < 35 && or.centerX() > r.centerX() + 12 }
            if (!hasMoreRight && phoneIcons.none { (_, pr) -> Math.abs(pr.centerY() - r.centerY()) < 35 }) {
                phoneIcons.add(Pair(n, r))
            }
        }

        for ((n, r) in phoneIcons) {
            val cardTexts = ArrayList<String>()
            var p = n.parent; var dep = 0
            while (p != null && dep < 5) {
                readAll(p, cardTexts)
                if (cardTexts.size >= 4) break
                p = p.parent; dep++
            }
            val info = cardTexts.joinToString("|")
            if (info.isEmpty()) continue

            val key = cardTexts.firstOrNull { (it.startsWith("JT", true) && it.length >= 10) || (it.length in 10..18 && it.all { c -> c.isDigit() }) || it.contains("****") }
                ?: info.filter { it.isLetterOrDigit() }.take(45)

            if (key.isEmpty() || AutoCallState.calledItems.contains(key)) continue

            val isCod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง") || info.contains("฿") || info.contains("บาท")
            if ((AutoCallState.filterMode == "COD" && !isCod) || (AutoCallState.filterMode == "Non-COD" && isCod)) {
                AutoCallState.skippedCount++
                AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
                continue
            }

            AutoCallState.isCallingNow = true
            callStartTimeMs = System.currentTimeMillis()
            val tapX = dm.widthPixels * 0.908f
            val tapY = r.exactCenterY()

            fun tapPhoneIcon() {
                val path = Path(); path.moveTo(tapX, tapY)
                dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 75)).build(), null, null)
            }

            tapPhoneIcon()

            // ตรวจสอบที่ 1.3 วินาทีว่าหน้าปัดโทรศัพท์หรือหน้าเลือกซิมเด้งขึ้นจริงไหม ถ้ายังไม่ขึ้นให้กดซ้ำ 1 ครั้ง
            handler.postDelayed({
                if (!AutoCallState.isRunning) return@postDelayed
                if (!isDialerOrSimActive()) {
                    tapPhoneIcon()
                    handler.postDelayed({
                        if (!AutoCallState.isRunning) return@postDelayed
                        if (isDialerOrSimActive()) {
                            AutoCallState.addHistory(this, key)
                            AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
                            val task = Runnable { hangupAndVerify() }
                            hangupRunnable = task
                            handler.postDelayed(task, AutoCallState.hangupDelayMs + 1400L)
                        } else {
                            // กดซ้ำแล้วยังไม่มีสายออก (เช่น ปุ่มโทรสีเทา) ข้ามใบนี้แบบไม่นับยอดโทรค้าง
                            AutoCallState.addHistory(this, key)
                            AutoCallState.isCallingNow = false
                            callStartTimeMs = 0L
                        }
                    }, 1200L)
                } else {
                    AutoCallState.addHistory(this, key)
                    AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
                    val task = Runnable { hangupAndVerify() }
                    hangupRunnable = task
                    handler.postDelayed(task, AutoCallState.hangupDelayMs + 1400L)
                }
            }, 1300L)
            return true
        }
        return false
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun hangupAndVerify() {
        try {
            val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall()
        } catch (_: Exception) {}

        rootInActiveWindow?.let {
            clickHangup(it)
            try { it.recycle() } catch (_: Exception) {}
        }

        val dm = resources.displayMetrics
        val p = Path(); p.moveTo(dm.widthPixels * 0.50f, dm.heightPixels * 0.835f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 90)).build(), null, null)

        handler.postDelayed({
            returnToWorkApp()
            handler.postDelayed({ AutoCallState.isCallingNow = false; callStartTimeMs = 0L }, AutoCallState.cooldownMs)
        }, 550L)
    }

    private fun handleUniversalSimDialog(root: AccessibilityNodeInfo, targetSim: String): Boolean {
        val isSimDialog = hasText(root, "เลือก SIM") || hasText(root, "Select SIM") ||
            hasText(root, "กรุณาเลือกซิม") || hasText(root, "เลือกซิม") || hasText(root, "Choose SIM")
        if (!isSimDialog) return false
        if (simClickLock) return true

        val clickables = ArrayList<AccessibilityNodeInfo>()
        collectClickables(root, clickables)
        val simButtons = clickables.filter { node ->
            val texts = ArrayList<String>(); readAll(node, texts)
            val joined = texts.joinToString(" ")
            joined.isNotEmpty() && !joined.contains("ยกเลิก") && !joined.contains("Cancel", true) && !joined.contains("กรุณาเลือก") && !joined.contains("เลือก SIM")
        }
        val targetIndex = if (targetSim == "ซิม 1") 0 else 1
        simClickLock = true
        handler.postDelayed({ simClickLock = false }, 1200L)

        if (simButtons.size > targetIndex) {
            val btn = simButtons[targetIndex]
            if (!btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                val r = Rect(); btn.getBoundsInScreen(r)
                val path = Path(); path.moveTo(r.exactCenterX(), r.exactCenterY())
                dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 65)).build(), null, null)
            }
            return true
        }
        return false
    }

    private fun clickHangup(node: AccessibilityNodeInfo): Boolean {
        val t = node.text?.toString() ?: ""; val d = node.contentDescription?.toString() ?: ""
        if (t.contains("วางสาย") || d.contains("วางสาย") || t.contains("สิ้นสุด") || d.contains("End", true) || d.contains("Decline", true)) {
            if (node.isClickable) { node.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = node.parent
            while (p != null) { if (p.isClickable) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until node.childCount) { node.getChild(i)?.let { if (clickHangup(it)) return true } }
        return false
    }

    private fun returnToWorkApp() {
        val cur = rootInActiveWindow?.packageName?.toString() ?: ""
        if (cur != lastWorkAppPackage && !lastWorkAppPackage.isNullOrEmpty()) {
            try {
                packageManager.getLaunchIntentForPackage(lastWorkAppPackage!!)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    startActivity(this)
                }
            } catch (_: Exception) {}
        }
    }

    private fun hasText(n: AccessibilityNodeInfo, q: String): Boolean {
        if ((n.text?.toString() ?: "").contains(q, true)) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (hasText(it, q)) return true } }
        return false
    }

    private fun collect(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collect(it, l) } }
    private fun collectClickables(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { if (n.isClickable) l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collectClickables(it, l) } }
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
                if (AutoCallState.isCallingNow && callStartTimeMs > 0L && (System.currentTimeMillis() - callStartTimeMs > 11000L)) {
                    AutoCallState.isCallingNow = false
                    callStartTimeMs = 0L
                    returnToWorkApp()
                }
                if (!AutoCallState.isCallingNow) {
                    val root = rootInActiveWindow
                    if (root != null) {
                        runNext(root)
                        try { root.recycle() } catch (_: Exception) {}
                    }
                }
            }
            handler.postDelayed(this, 950L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.post(heartbeat)
    }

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

            if (AutoCallState.simMode != "ปกติ") {
                if (handleUniversalSimDialog(root, AutoCallState.simMode)) return
            }

            if (!AutoCallState.isCallingNow) {
                runNext(root)
            }
        } finally {
            try { root.recycle() } catch (_: Exception) {}
        }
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
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }

        if (!scanTopToBottom(root)) {
            AutoCallState.isCallingNow = true
            callStartTimeMs = System.currentTimeMillis()
            handler.postDelayed({
                if (AutoCallState.isRunning) {
                    AutoCallState.emptyScrollCount++
                    if (AutoCallState.emptyScrollCount >= 7) {
                        AutoCallState.isRunning = false; AutoCallState.isCallingNow = false; AutoCallState.emptyScrollCount = 0
                        playBeep(); AutoCallState.onAutoStop?.invoke("โทรครบทุกรายการแล้ว!")
                    } else {
                        scroll()
                        handler.postDelayed({ AutoCallState.isCallingNow = false }, 1350L)
                    }
                } else {
                    AutoCallState.isCallingNow = false
                }
            }, 450L)
        } else {
            AutoCallState.emptyScrollCount = 0
        }
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun isDialerOrSimActive(): Boolean {
        try {
            val tel = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (tel.callState != TelephonyManager.CALL_STATE_IDLE) return true
        } catch (_: Exception) {}
        val curRoot = rootInActiveWindow ?: return false
        val pkg = curRoot.packageName?.toString() ?: ""
        val active = pkg.contains("dialer", true) || pkg.contains("telecom", true) ||
            pkg.contains("incallui", true) || pkg.contains("phone", true) ||
            hasText(curRoot, "เลือก SIM") || hasText(curRoot, "Select SIM") ||
            hasText(curRoot, "กรุณาเลือกซิม") || hasText(curRoot, "เลือกซิม") || hasText(curRoot, "วางสาย")
        try { curRoot.recycle() } catch (_: Exception) {}
        return active
    }

    private fun scanTopToBottom(root: AccessibilityNodeInfo): Boolean {
        val dm = resources.displayMetrics
        val minTop = (dm.heightPixels * 0.16f).toInt()
        val maxBottom = (dm.heightPixels * 0.91f).toInt()
        val minLeft = (dm.widthPixels * 0.83f).toInt()
        val minRight = (dm.widthPixels * 0.90f).toInt()

        val allNodes = ArrayList<AccessibilityNodeInfo>()
        collect(root, allNodes)

        val candidates = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        for (n in allNodes) {
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.top < minTop || r.bottom > maxBottom) continue
            if (r.left >= minLeft && r.right >= minRight && r.width() in 38..155 && r.height() in 38..155) {
                if (n.isClickable || (n.parent?.isClickable == true) || n.className?.contains("Image") == true) {
                    candidates.add(Pair(n, r))
                }
            }
        }

        candidates.sortBy { it.second.top }

        val phoneIcons = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        for ((n, r) in candidates) {
            val hasMoreRight = candidates.any { (_, or) -> Math.abs(or.centerY() - r.centerY()) < 35 && or.centerX() > r.centerX() + 12 }
            if (!hasMoreRight && phoneIcons.none { (_, pr) -> Math.abs(pr.centerY() - r.centerY()) < 35 }) {
                phoneIcons.add(Pair(n, r))
            }
        }

        for ((n, r) in phoneIcons) {
            val cardTexts = ArrayList<String>()
            var p = n.parent; var dep = 0
            while (p != null && dep < 5) {
                readAll(p, cardTexts)
                if (cardTexts.size >= 4) break
                p = p.parent; dep++
            }
            val info = cardTexts.joinToString("|")
            if (info.isEmpty()) continue

            val key = cardTexts.firstOrNull { (it.startsWith("JT", true) && it.length >= 10) || (it.length in 10..18 && it.all { c -> c.isDigit() }) || it.contains("****") }
                ?: info.filter { it.isLetterOrDigit() }.take(45)

            if (key.isEmpty() || AutoCallState.calledItems.contains(key)) continue

            val isCod = info.contains("COD", true) || info.contains("เก็บเงินปลายทาง") || info.contains("฿") || info.contains("บาท")
            if ((AutoCallState.filterMode == "COD" && !isCod) || (AutoCallState.filterMode == "Non-COD" && isCod)) {
                AutoCallState.skippedCount++
                AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
                continue
            }

            AutoCallState.isCallingNow = true
            callStartTimeMs = System.currentTimeMillis()
            val tapX = dm.widthPixels * 0.908f
            val tapY = r.exactCenterY()

            fun tapPhoneIcon() {
                val path = Path(); path.moveTo(tapX, tapY)
                dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 75)).build(), null, null)
            }

            tapPhoneIcon()

            // ตรวจสอบที่ 1.3 วินาทีว่าหน้าปัดโทรศัพท์หรือหน้าเลือกซิมเด้งขึ้นจริงไหม ถ้ายังไม่ขึ้นให้กดซ้ำ 1 ครั้ง
            handler.postDelayed({
                if (!AutoCallState.isRunning) return@postDelayed
                if (!isDialerOrSimActive()) {
                    tapPhoneIcon()
                    handler.postDelayed({
                        if (!AutoCallState.isRunning) return@postDelayed
                        if (isDialerOrSimActive()) {
                            AutoCallState.addHistory(this, key)
                            AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
                            val task = Runnable { hangupAndVerify() }
                            hangupRunnable = task
                            handler.postDelayed(task, AutoCallState.hangupDelayMs + 1400L)
                        } else {
                            // กดซ้ำแล้วยังไม่มีสายออก (เช่น ปุ่มโทรสีเทา) ข้ามใบนี้แบบไม่นับยอดโทรค้าง
                            AutoCallState.addHistory(this, key)
                            AutoCallState.isCallingNow = false
                            callStartTimeMs = 0L
                        }
                    }, 1200L)
                } else {
                    AutoCallState.addHistory(this, key)
                    AutoCallState.onUpdate?.invoke(AutoCallState.calledItems.size)
                    val task = Runnable { hangupAndVerify() }
                    hangupRunnable = task
                    handler.postDelayed(task, AutoCallState.hangupDelayMs + 1400L)
                }
            }, 1300L)
            return true
        }
        return false
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private fun hangupAndVerify() {
        try {
            val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tm.endCall()
        } catch (_: Exception) {}

        rootInActiveWindow?.let {
            clickHangup(it)
            try { it.recycle() } catch (_: Exception) {}
        }

        val dm = resources.displayMetrics
        val p = Path(); p.moveTo(dm.widthPixels * 0.50f, dm.heightPixels * 0.835f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 90)).build(), null, null)

        handler.postDelayed({
            returnToWorkApp()
            handler.postDelayed({ AutoCallState.isCallingNow = false; callStartTimeMs = 0L }, AutoCallState.cooldownMs)
        }, 550L)
    }

    private fun handleUniversalSimDialog(root: AccessibilityNodeInfo, targetSim: String): Boolean {
        val isSimDialog = hasText(root, "เลือก SIM") || hasText(root, "Select SIM") ||
            hasText(root, "กรุณาเลือกซิม") || hasText(root, "เลือกซิม") || hasText(root, "Choose SIM")
        if (!isSimDialog) return false
        if (simClickLock) return true

        val clickables = ArrayList<AccessibilityNodeInfo>()
        collectClickables(root, clickables)
        val simButtons = clickables.filter { node ->
            val texts = ArrayList<String>(); readAll(node, texts)
            val joined = texts.joinToString(" ")
            joined.isNotEmpty() && !joined.contains("ยกเลิก") && !joined.contains("Cancel", true) && !joined.contains("กรุณาเลือก") && !joined.contains("เลือก SIM")
        }
        val targetIndex = if (targetSim == "ซิม 1") 0 else 1
        simClickLock = true
        handler.postDelayed({ simClickLock = false }, 1200L)

        if (simButtons.size > targetIndex) {
            val btn = simButtons[targetIndex]
            if (!btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                val r = Rect(); btn.getBoundsInScreen(r)
                val path = Path(); path.moveTo(r.exactCenterX(), r.exactCenterY())
                dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 65)).build(), null, null)
            }
            return true
        }
        return false
    }

    private fun clickHangup(node: AccessibilityNodeInfo): Boolean {
        val t = node.text?.toString() ?: ""; val d = node.contentDescription?.toString() ?: ""
        if (t.contains("วางสาย") || d.contains("วางสาย") || t.contains("สิ้นสุด") || d.contains("End", true) || d.contains("Decline", true)) {
            if (node.isClickable) { node.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
            var p = node.parent
            while (p != null) { if (p.isClickable) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }; p = p.parent }
        }
        for (i in 0 until node.childCount) { node.getChild(i)?.let { if (clickHangup(it)) return true } }
        return false
    }

    private fun returnToWorkApp() {
        val cur = rootInActiveWindow?.packageName?.toString() ?: ""
        if (cur != lastWorkAppPackage && !lastWorkAppPackage.isNullOrEmpty()) {
            try {
                packageManager.getLaunchIntentForPackage(lastWorkAppPackage!!)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    startActivity(this)
                }
            } catch (_: Exception) {}
        }
    }

    private fun hasText(n: AccessibilityNodeInfo, q: String): Boolean {
        if ((n.text?.toString() ?: "").contains(q, true)) return true
        for (i in 0 until n.childCount) { n.getChild(i)?.let { if (hasText(it, q)) return true } }
        return false
    }

    private fun collect(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collect(it, l) } }
    private fun collectClickables(n: AccessibilityNodeInfo, l: ArrayList<AccessibilityNodeInfo>) { if (n.isClickable) l.add(n); for (i in 0 until n.childCount) n.getChild(i)?.let { collectClickables(it, l) } }
    private fun readAll(n: AccessibilityNodeInfo, l: ArrayList<String>) { n.text?.toString()?.trim()?.let { if (it.isNotEmpty()) l.add(it) }; for (i in 0 until n.childCount) n.getChild(i)?.let { readAll(it, l) } }

    private fun scroll() {
        val dm = resources.displayMetrics
        val p = Path()
        p.moveTo(dm.widthPixels / 2f, dm.heightPixels * 0.65f)
        p.lineTo(dm.widthPixels / 2f, dm.heightPixels * 0.46f)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 320)).build(), null, null)
    }

    @Suppress("DEPRECATION")
    private fun playBeep() {
        try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100).startTone(ToneGenerator.TONE_PROP_BEEP2, 600) } catch (_: Exception) {}
        try { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).vibrate(400L) } catch (_: Exception) {}
    }

    override fun onInterrupt() { AutoCallState.isRunning = false }
}
