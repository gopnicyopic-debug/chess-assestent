package com.example.chessassist

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val REQUEST_OVERLAY = 1001
    private val REQUEST_CAPTURE = 1002

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        val title = TextView(this).apply {
            text = "♟ Chess Assist"
            textSize = 26f
            setPadding(0, 0, 0, 18)
        }
        val training = Button(this).apply {
            text = "♞ Шахматы с нуля — 100 уровней"
            textSize = 16f
            setOnClickListener {
                startActivity(Intent(this@MainActivity, TrainingActivity::class.java))
            }
        }
        val info = TextView(this).apply {
            text = "Чтобы пользоваться ассистентом:\n1. Разрешите показ поверх окон.\n2. Включите спец. возможности или разрешите захват экрана.\n3. Нажмите «Запустить»."
            textSize = 16f
            setPadding(0, 24, 0, 30)
        }
        val btnOverlay = Button(this).apply {
            text = "1. Разрешить поверх окон"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivityForResult(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                        REQUEST_OVERLAY
                    )
                }
            }
        }
        val btnA11y = Button(this).apply {
            text = "2. Включить спец. возможности"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        val btnStart = Button(this).apply {
            text = "3. Запустить Assist"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) return@setOnClickListener
                if (Build.VERSION.SDK_INT >= 30 && isA11yEnabled()) {
                    val serviceIntent = Intent(this@MainActivity, OverlayService::class.java)
                    startForegroundService(serviceIntent)
                    finish()
                } else {
                    val intent = projectionManager.createScreenCaptureIntent()
                    startActivityForResult(intent, REQUEST_CAPTURE)
                }
            }
        }
        layout.addView(title)
        layout.addView(training, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        layout.addView(info)
        layout.addView(btnOverlay)
        layout.addView(btnA11y)
        layout.addView(btnStart)
        setContentView(layout)
    }

    private fun isA11yEnabled(): Boolean {
        return try {
            val enabled = Settings.Secure.getString(
                contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val component = "$packageName/${ChessAccessibilityService::class.java.name}"
            enabled.split(":").any { it.equals(component, ignoreCase = true) }
        } catch (e: Exception) {
            false
        }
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