package com.example.autodialer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

class BunnyMascotView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h * 0.58f
        val s = Math.min(w, h) / 220f

        // วงกลมแสงพื้นหลัง 2 ชั้น
        paint.color = Color.parseColor("#18FFFFFF")
        canvas.drawCircle(cx, cy - 8f * s, 98f * s, paint)
        paint.color = Color.parseColor("#25FFFFFF")
        canvas.drawCircle(cx, cy - 8f * s, 74f * s, paint)

        // เส้นความเร็วด้านหลัง
        paint.color = Color.parseColor("#AAFFFFFF")
        paint.strokeWidth = 4f * s
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx - 105f * s, cy - 22f * s, cx - 78f * s, cy - 22f * s, paint)
        canvas.drawLine(cx - 112f * s, cy - 2f * s, cx - 82f * s, cy - 2f * s, paint)
        canvas.drawLine(cx - 102f * s, cy + 18f * s, cx - 75f * s, cy + 18f * s, paint)

        // ตะแกรงเหล็กท้ายรถ
        paint.color = Color.parseColor("#334155")
        canvas.drawRect(RectF(cx - 76f * s, cy + 10f * s, cx - 22f * s, cy + 16f * s), paint)

        // กระเป๋าพัสดุสีแดงใบใหญ่ท้ายรถ + แถบสะท้อนแสง
        paint.color = Color.parseColor("#991B1B")
        canvas.drawRoundRect(RectF(cx - 75f * s, cy - 30f * s, cx - 24f * s, cy + 11f * s), 8f * s, 8f * s, paint)
        paint.color = Color.parseColor("#EF4444")
        canvas.drawRoundRect(RectF(cx - 75f * s, cy - 30f * s, cx - 24f * s, cy - 19f * s), 6f * s, 6f * s, paint)
        paint.color = Color.parseColor("#FDE047")
        canvas.drawRect(RectF(cx - 72f * s, cy - 8f * s, cx - 27f * s, cy - 3f * s), paint)

        // กล่องลังพัสดุสีน้ำตาลวางซ้อนด้านบนกระเป๋า
        paint.color = Color.parseColor("#D97706")
        canvas.drawRoundRect(RectF(cx - 66f * s, cy - 52f * s, cx - 32f * s, cy - 30f * s), 5f * s, 5f * s, paint)
        paint.color = Color.parseColor("#FEF3C7")
        canvas.drawRect(RectF(cx - 52f * s, cy - 52f * s, cx - 46f * s, cy - 38f * s), paint)

        // ล้อรถมอเตอร์ไซค์ (หน้า-หลัง)
        paint.color = Color.parseColor("#0F172A")
        canvas.drawCircle(cx - 44f * s, cy + 45f * s, 22f * s, paint)
        canvas.drawCircle(cx + 48f * s, cy + 45f * s, 22f * s, paint)
        paint.color = Color.parseColor("#E2E8F0")
        canvas.drawCircle(cx - 44f * s, cy + 45f * s, 10f * s, paint)
        canvas.drawCircle(cx + 48f * s, cy + 45f * s, 10f * s, paint)

        // ตัวรถมอเตอร์ไซค์สีขาว-แดง
        paint.color = Color.WHITE
        canvas.drawRoundRect(RectF(cx - 56f * s, cy + 12f * s, cx + 54f * s, cy + 38f * s), 16f * s, 16f * s, paint)
        paint.color = Color.parseColor("#DC2626")
        canvas.drawRoundRect(RectF(cx + 24f * s, cy - 12f * s, cx + 58f * s, cy + 28f * s), 14f * s, 14f * s, paint)

        // ไฟหน้ารถสีเหลืองสว่าง
        paint.color = Color.parseColor("#FACC15")
        canvas.drawCircle(cx + 58f * s, cy + 2f * s, 7f * s, paint)

        // หูกระต่ายปลิวไปด้านหลัง
        paint.color = Color.WHITE
        canvas.save()
        canvas.rotate(-26f, cx - 4f * s, cy - 52f * s)
        canvas.drawOval(RectF(cx - 36f * s, cy - 75f * s, cx + 6f * s, cy - 55f * s), paint)
        paint.color = Color.parseColor("#FDA4AF")
        canvas.drawOval(RectF(cx - 30f * s, cy - 70f * s, cx, cy - 60f * s), paint)
        canvas.restore()

        // ลำตัวเสื้อแจ็คเก็ตสีแดง J&T
        paint.color = Color.parseColor("#B91C1C")
        canvas.drawRoundRect(RectF(cx - 16f * s, cy - 26f * s, cx + 18f * s, cy + 16f * s), 12f * s, 12f * s, paint)

        // หัวกระต่าย + หมวกกันน็อกสีแดง
        paint.color = Color.WHITE
        canvas.drawCircle(cx + 6f * s, cy - 42f * s, 21f * s, paint)
        paint.color = Color.parseColor("#DC2626")
        canvas.drawArc(RectF(cx - 16f * s, cy - 64f * s, cx + 28f * s, cy - 20f * s), 175f, 195f, true, paint)

        // ตากระต่าย
        paint.color = Color.parseColor("#0F172A")
        canvas.drawCircle(cx + 17f * s, cy - 42f * s, 3.2f * s, paint)
    }
}
