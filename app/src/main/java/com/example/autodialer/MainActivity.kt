package com.example.autodialer

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 100, 50, 50)
        }
        val btnPhonePerm = Button(this).apply {
            text = "1. อนุญาตสิทธิ์การโทรและวางสาย"
            setOnClickListener {
                ActivityCompat.requestPermissions(this@MainActivity, arrayOf(
                    Manifest.permission.CALL_PHONE,
                    Manifest.permission.READ_PHONE_STATE,
                    Manifest.permission.ANSWER_PHONE_CALLS
                ), 101)
            }
        }
        val btnOverlayPerm = Button(this).apply {
            text = "2. เปิดสิทธิ์แสดงทับแอปอื่น (Overlay)"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } else {
                    Toast.makeText(this@MainActivity, "เปิดสิทธิ์หน้าต่างลอยเรียบร้อยแล้ว", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val btnAccessPerm = Button(this).apply {
            text = "3. เปิดสิทธิ์การเข้าถึง (Accessibility)"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val btnStartFloating = Button(this).apply {
            text = "4. เปิดปุ่มควบคุมลอยบนหน้าจอ"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this@MainActivity)) {
                    startService(Intent(this@MainActivity, FloatingControlService::class.java))
                    Toast.makeText(this@MainActivity, "เปิดปุ่มลอยแล้ว สลับไปแอปขนส่งได้เลย", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@MainActivity, "กรุณากดข้อ 2 เพื่อเปิดสิทธิ์หน้าต่างลอยก่อน", Toast.LENGTH_SHORT).show()
                }
            }
        }
        layout.addView(btnPhonePerm); layout.addView(btnOverlayPerm)
        layout.addView(btnAccessPerm); layout.addView(btnStartFloating)
        setContentView(layout)
    }
}
