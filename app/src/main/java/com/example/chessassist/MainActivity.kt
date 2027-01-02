package com.example.chessassist

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val REQUEST_OVERLAY = 1001
    private val REQUEST_CAPTURE = 1002
    private val REQUEST_MUSIC = 1003

    private fun pickMusic() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }, REQUEST_MUSIC)
    }

    private fun style(b: Button, from: String, to: String) {
        b.isAllCaps = false
        b.textSize = 17f
        b.setTextColor(Color.WHITE)
        b.stateListAnimator = null
        b.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor(from), Color.parseColor(to))).apply { cornerRadius = 48f }
        b.layoutParams = LinearLayout.LayoutParams(-1, (58 * resources.displayMetrics.density).toInt())
            .apply { bottomMargin = (14 * resources.displayMetrics.density).toInt() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.post { Splash.show(this) }
        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 60, 60, 60)
        }
        val info = TextView(this).apply {
            text = "1. Разрешите показ поверх окон.\n2. (Рекомендуется) Включите спец. возможности — тогда не потребуется окно захвата экрана.\n3. Нажмите «Запустить»."
            textSize = 16f
            setPadding(0, 0, 0, 40)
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
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    android.widget.Toast.makeText(this@MainActivity, "Сначала разрешите показ поверх окон (кнопка 1)", android.widget.Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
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
        info.setTextColor(Color.parseColor("#B9C1DC"))
        val title = TextView(this).apply {
            text = "♞ Chess Assist"
            textSize = 34f
            setTextColor(Color.WHITE)
            setPadding(0, 80, 0, 40)
        }
        val btnPick = Button(this).apply { text = "🎵 Выбрать музыку"; setOnClickListener { pickMusic() } }
        val btnStop = Button(this).apply { text = "Выключить музыку"; setOnClickListener { Music.stop() } }
        listOf(btnOverlay, btnA11y).forEach { style(it, "#27304F", "#343E66") }
        style(btnStart, "#3B8FE6", "#7B4FF0")
        style(btnPick, "#27304F", "#343E66")
        style(btnStop, "#4A2338", "#6B2C45")
        layout.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#141A2E"), Color.parseColor("#0A0D18")))
        layout.addView(title)
        layout.addView(info)
        layout.addView(btnOverlay)
        layout.addView(btnA11y)
        layout.addView(btnStart)
        val btnLearn = Button(this).apply {
            text = "♞ Учиться с Цокотом"
            setOnClickListener {
                setContentView(android.webkit.WebView(this@MainActivity).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    loadUrl("file:///android_asset/learn.html")
                })
            }
        }
        style(btnLearn, "#7B4FF0", "#E0529C")
        layout.addView(btnLearn)
        layout.addView(btnPick)
        layout.addView(btnStop)
        val board = android.webkit.WebView(this).apply {
            settings.javaScriptEnabled = true
            setBackgroundColor(Color.TRANSPARENT)
            loadUrl("file:///android_asset/board.html")
            setOnTouchListener { v, _ ->
                v.parent.requestDisallowInterceptTouchEvent(true)
                false
            }
        }
        layout.addView(board, LinearLayout.LayoutParams(-1, (300 * resources.displayMetrics.density).toInt()))
        setContentView(android.widget.ScrollView(this).apply { isFillViewport = true; addView(layout) })
        if (intent.getBooleanExtra("pick", false)) pickMusic()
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
        if (requestCode == REQUEST_MUSIC && resultCode == RESULT_OK && data != null) {
            val clip = data.clipData
            val uris = if (clip != null) (0 until clip.itemCount).map { clip.getItemAt(it).uri } else listOfNotNull(data.data)
            uris.forEach { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            Music.save(this, uris)
            Music.play(this)
            if (intent.getBooleanExtra("pick", false)) finish()
        }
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