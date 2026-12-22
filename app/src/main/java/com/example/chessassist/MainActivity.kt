package com.example.chessassist

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private val REQUEST_OVERLAY = 1001
    private val REQUEST_CAPTURE = 1002

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 60, 60, 60)
        }
        val info = TextView(this).apply {
            text = "1. Разрешите показ поверх других окон.\n2. Выберите режим и нажмите «Запустить»."
            textSize = 18f
            setPadding(0, 0, 0, 40)
        }
        val trainingSwitch = Switch(this).apply {
            text = "Учебный режим (для локальных партий)"
            isChecked = true
        }
        val btnOverlay = Button(this).apply {
            text = "1. Разрешить поверх окон"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    startActivityForResult(intent, REQUEST_OVERLAY)
                }
            }
        }
        val btnStart = Button(this).apply {
            text = "2. Запустить Assist"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) return@setOnClickListener
                val intent = projectionManager.createScreenCaptureIntent()
                startActivityForResult(intent, REQUEST_CAPTURE)
            }
        }
        layout.addView(info)
        layout.addView(trainingSwitch)
        layout.addView(btnOverlay)
        layout.addView(btnStart)
        setContentView(layout)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CAPTURE && resultCode == RESULT_OK && data != null) {
            val serviceIntent = Intent(this, OverlayService::class.java).apply {
                putExtra("resultCode", resultCode)
                putExtra("data", data)
            }
            startForegroundService(serviceIntent)
            finish()
        }
    }
}