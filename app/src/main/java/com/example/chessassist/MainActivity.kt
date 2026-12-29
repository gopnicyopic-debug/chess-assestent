package com.example.chessassist

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val REQUEST_OVERLAY = 1001
    private val REQUEST_CAPTURE = 1002
    private val REQUEST_MUSIC = 1003
    private var musicPlayer: MediaPlayer? = null
    private var selectedMusic: Uri? = null

    private val navy = Color.rgb(17, 24, 45)
    private val muted = Color.rgb(190, 197, 216)
    private val purple = Color.rgb(111, 73, 235)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        window.statusBarColor = navy
        window.navigationBarColor = Color.rgb(10, 14, 28)
        window.decorView.setBackgroundColor(navy)

        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(48), dp(22), dp(32))
            setBackground(GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(19, 27, 50), Color.rgb(10, 14, 28))
            ))
        }
        scroll.addView(layout)
        setContentView(scroll)

        val title = TextView(this).apply {
            text = "♞ Chess Assist"
            textSize = 29f
            setTextColor(Color.WHITE)
            setPadding(0, dp(18), 0, dp(24))
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        layout.addView(title)

        val training = styledButton("♞ Шахматы с нуля — 100 уровней", intArrayOf(47, 51, 82)) {
            startActivity(Intent(this, TrainingActivity::class.java))
        }
        layout.addView(training, fullWidth(58).apply { bottomMargin = dp(18) })

        val info = TextView(this).apply {
            text = "Чтобы пользоваться ассистентом:\n1. Разрешите показ поверх окон.\n2. Включите спец. возможности или разрешите захват экрана.\n3. Нажмите «Запустить»."
            textSize = 16f
            setTextColor(muted)
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(4), 0, dp(22))
        }
        layout.addView(info)

        layout.addView(styledButton("1. Разрешить поверх окон", intArrayOf(43, 53, 91)) {
            if (!Settings.canDrawOverlays(this)) {
                startActivityForResult(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                    REQUEST_OVERLAY
                )
            } else Toast.makeText(this, "Разрешение уже включено", Toast.LENGTH_SHORT).show()
        }, fullWidth(58).apply { bottomMargin = dp(12) })

        layout.addView(styledButton("2. Включить спец. возможности", intArrayOf(43, 53, 91)) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, fullWidth(58).apply { bottomMargin = dp(12) })

        layout.addView(styledButton("3. Запустить Assist", intArrayOf(49, 145, 231), intArrayOf(125, 68, 238)) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Сначала разреши показ поверх окон", Toast.LENGTH_LONG).show()
                return@styledButton
            }
            if (Build.VERSION.SDK_INT >= 30 && isA11yEnabled()) {
                startForegroundService(Intent(this, OverlayService::class.java))
                finish()
            } else {
                startActivityForResult(projectionManager.createScreenCaptureIntent(), REQUEST_CAPTURE)
            }
        }, fullWidth(58).apply { bottomMargin = dp(12) })

        layout.addView(styledButton("♫ Выбрать музыку", intArrayOf(43, 53, 91)) {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "audio/*"
            }
            startActivityForResult(pick, REQUEST_MUSIC)
        }, fullWidth(58).apply { bottomMargin = dp(12) })

        layout.addView(styledButton("Выключить музыку", intArrayOf(91, 39, 67)) {
            stopMusic()
            Toast.makeText(this, "Музыка выключена", Toast.LENGTH_SHORT).show()
        }, fullWidth(58))
    }

    private fun styledButton(
        label: String,
        start: IntArray,
        end: IntArray? = null,
        action: () -> Unit
    ) = Button(this).apply {
        text = label
        textSize = 16f
        isAllCaps = false
        setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            if (end == null) intArrayOf(Color.rgb(start[0], start[1], start[2]))
            else intArrayOf(Color.rgb(start[0], start[1], start[2]), Color.rgb(end[0], end[1], end[2]))
        ).apply { cornerRadius = dp(26).toFloat() }
        setPadding(dp(12), 0, dp(12), 0)
        setOnClickListener { action() }
    }

    private fun fullWidth(height: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, dp(height)
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun stopMusic() {
        try {
            musicPlayer?.stop()
            musicPlayer?.release()
        } catch (_: Exception) { }
        musicPlayer = null
    }

    private fun playMusic(uri: Uri) {
        stopMusic()
        try {
            musicPlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)
                isLooping = true
                setOnPreparedListener { it.start() }
                setOnErrorListener { player, _, _ ->
                    player.release()
                    musicPlayer = null
                    Toast.makeText(this@MainActivity, "Не удалось воспроизвести этот файл", Toast.LENGTH_LONG).show()
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось открыть музыку", Toast.LENGTH_LONG).show()
        }
    }

    private fun isA11yEnabled(): Boolean {
        return try {
            val enabled = Settings.Secure.getString(
                contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val component = "$packageName/${ChessAccessibilityService::class.java.name}"
            enabled.split(":").any { it.equals(component, ignoreCase = true) }
        } catch (e: Exception) { false }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_MUSIC && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                selectedMusic = uri
                try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                playMusic(uri)
            }
            return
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

    override fun onDestroy() {
        stopMusic()
        super.onDestroy()
    }
}