package com.example.chessassist

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Base64
import android.view.Gravity
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream

class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var webView: WebView
    private lateinit var fab: TextView
    private lateinit var webParams: WindowManager.LayoutParams
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var lastFrameTime = 0L
    private var menuOpen = false

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, buildNotification())
        val resultCode = intent?.getIntExtra("resultCode", 0) ?: 0
        val data = intent?.getParcelableExtra<Intent>("data")
        if (data != null) {
            val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = mgr.getMediaProjection(resultCode, data)
            mediaProjection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
            }, null)
        }
        createOverlay()
        createFab()
        startScreenCapture()
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val channelId = "chess_assist"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Chess Assist", NotificationManager.IMPORTANCE_LOW)
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Chess Assist")
            .setContentText("Учебный режим активен")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()
    }

    private fun createOverlay() {
        webParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }

        webView = WebView(this).apply {
            webViewClient = WebViewClient()
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            setBackgroundColor(0)
            addJavascriptInterface(WebAppInterface(), "Android")
            loadUrl("file:///android_asset/index.html")
        }
        windowManager.addView(webView, webParams)
    }

    private fun createFab() {
        val density = resources.displayMetrics.density
        val size = (56 * density).toInt()

        val fabParams = WindowManager.LayoutParams(
            size, size,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = (20 * density).toInt()
            y = (120 * density).toInt()
        }

        fab = TextView(this).apply {
            text = "♞"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#4A00E0"))
                setStroke((2 * density).toInt(), Color.WHITE)
            }
            background = bg
            setOnClickListener { toggleMenu() }
        }
        windowManager.addView(fab, fabParams)
    }

    private fun toggleMenu() {
        menuOpen = !menuOpen
        if (menuOpen) {
            webParams.flags = webParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            webView.evaluateJavascript("window.openMenu && window.openMenu()", null)
        } else {
            webParams.flags = webParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            webView.evaluateJavascript("window.closeMenu && window.closeMenu()", null)
        }
        windowManager.updateViewLayout(webView, webParams)
    }

    private fun startScreenCapture() {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels / 2
        val h = metrics.heightPixels / 2
        val dpi = metrics.densityDpi

        imageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "ScreenCapture", w, h, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface, null, null
        )

        imageReader?.setOnImageAvailableListener({ reader ->
            val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            val now = System.currentTimeMillis()
            if (now - lastFrameTime > 400) {
                lastFrameTime = now
                try {
                    val planes = image.planes
                    val buffer = planes[0].buffer
                    val pixelStride = planes[0].pixelStride
                    val rowStride = planes[0].rowStride
                    val rowPadding = rowStride - pixelStride * w
                    var bitmap = Bitmap.createBitmap(w + rowPadding / pixelStride, h, Bitmap.Config.ARGB_8888)
                    bitmap.copyPixelsFromBuffer(buffer)
                    bitmap = Bitmap.createBitmap(bitmap, 0, 0, w, h)
                    val baos = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 30, baos)
                    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    webView.post {
                        webView.evaluateJavascript("receiveFrame('$b64')", null)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    image.close()
                }
            } else {
                image.close()
            }
        }, null)
    }

    inner class WebAppInterface {
        @JavascriptInterface
        fun closeOverlay() { stopSelf() }

        @JavascriptInterface
        fun closeMenu() { if (menuOpen) toggleMenu() }

        // Контракт с платформой: FEN текущей позиции + контекст
        @JavascriptInterface
        fun postFen(fen: String, context: String) {
            webView.post {
                webView.evaluateJavascript(
                    "window.setFen && window.setFen('$fen', '$context')", null
                )
            }
        }

        // Тренер включает/выключает режим: true / false / null (снять override)
        @JavascriptInterface
        fun postTrainingOverride(value: String) {
            webView.post {
                webView.evaluateJavascript(
                    "window.setTrainingOverride && window.setTrainingOverride($value)", null
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaProjection?.stop()
        virtualDisplay?.release()
        imageReader?.close()
        if (::webView.isInitialized) windowManager.removeView(webView)
        if (::fab.isInitialized) windowManager.removeView(fab)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}