package com.example.autodialer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

class SunriseBgView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 1. ท้องฟ้ายามเช้าไล่เฉดสีแดงเข้ม -> ส้มแดง -> ทอง
        paint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.45f,
            intArrayOf(Color.parseColor("#991B1B"), Color.parseColor("#EA580C"), Color.parseColor("#F59E0B")),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // 2. ดวงอาทิตย์ยามเช้าเรืองแสงด้านหลัง
        paint.color = Color.parseColor("#33FEF08A")
        canvas.drawCircle(w * 0.5f, h * 0.16f, w * 0.28f, paint)
        paint.color = Color.parseColor("#66FDE047")
        canvas.drawCircle(w * 0.5f, h * 0.16f, w * 0.17f, paint)

        // 3. เงาตึกเมืองสูงต่ำเรียงรายตามเส้นขอบฟ้า
        val horizon = h * 0.23f
        paint.color = Color.parseColor("#7C2D12")
        val bldgs = arrayOf(
            floatArrayOf(0.00f, 0.09f, 0.08f), floatArrayOf(0.08f, 0.17f, 0.13f),
            floatArrayOf(0.16f, 0.26f, 0.09f), floatArrayOf(0.25f, 0.34f, 0.15f),
            floatArrayOf(0.66f, 0.75f, 0.14f), floatArrayOf(0.74f, 0.84f, 0.10f),
            floatArrayOf(0.83f, 0.92f, 0.13f), floatArrayOf(0.91f, 1.00f, 0.08f)
        )
        for (b in bldgs) {
            canvas.drawRect(RectF(w * b[0], horizon - h * b[2], w * b[1], horizon + 8f), paint)
        }

        // 4. พื้นถนนไฮเวย์ด้านล่าง + เส้นขอบถนน + เส้นประกลางถนน
        paint.color = Color.parseColor("#1E293B")
        canvas.drawRect(0f, horizon, w, horizon + h * 0.055f, paint)

        paint.color = Color.parseColor("#F97316")
        canvas.drawRect(0f, horizon, w, horizon + 4f, paint)

        paint.color = Color.parseColor("#FDE047")
        val dashY = horizon + h * 0.025f
        var x = w * 0.04f
        while (x < w) {
            canvas.drawRoundRect(RectF(x, dashY, x + w * 0.08f, dashY + 5f), 3f, 3f, paint)
            x += w * 0.14f
        }

        // 5. พื้นหลังส่วนล่างสีแดงเข้มไล่เฉดรองรับการ์ดเมนู
        paint.shader = LinearGradient(
            0f, horizon + h * 0.055f, 0f, h,
            intArrayOf(Color.parseColor("#7F1D1D"), Color.parseColor("#450A0A")),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, horizon + h * 0.055f, w, h, paint)
        paint.shader = null
    }
}
