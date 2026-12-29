package com.example.chessassist

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.*
import android.os.*
import android.provider.Settings
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.*
import androidx.core.app.NotificationCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var arrows: WebView
    private lateinit var panel: WebView
    private lateinit var aParams: WindowManager.LayoutParams
    private lateinit var pParams: WindowManager.LayoutParams
    private lateinit var assetLoader: WebViewAssetLoader
    private var mp: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private var ir: ImageReader? = null
    private var minimized = false
    private var savedScript: String? = null
    private var lastFrame: Bitmap? = null
    private var streaming = false
    private var lastPush = 0L
    private var forceFrame = false
    private var waitingClean = false
    private var cleanForce = false
    private var hideAt = 0L
    private var firstPanelLoad = true
    private var mpCallback: MediaProjection.Callback? = null
    private var destroyed = false
    private var useA11y = false
    private val h = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val rc = intent?.getIntExtra("resultCode", 0) ?: 0
        val data = intent?.getParcelableExtra<Intent>("data")

        if (Build.VERSION.SDK_INT >= 34) {
            if (data != null) {
                startForeground(1, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(1, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }
        } else {
            startForeground(1, notif())
        }

        if (data != null) {
            val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mp = mgr.getMediaProjection(rc, data)
            val cb = object : MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
            }
            mpCallback = cb
            mp?.registerCallback(cb, null)
        }

        makeArrows()
        makePanel()
        startCapture()
        return START_STICKY
    }

    private fun type(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            WindowManager.LayoutParams.TYPE_PHONE

    private fun notif(): Notification {
        val ch = "chess_assist"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(
                    NotificationChannel(ch, "Chess Assist", NotificationManager.IMPORTANCE_LOW)
                )
        }
        return NotificationCompat.Builder(this, ch)
            .setContentTitle("Chess Assist")
            .setContentText("Ассистент активен")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()
    }

    private fun makeArrows() {
        aParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }

        arrows = WebView(this).apply {
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest): WebResourceResponse? {
                    return assetLoader.shouldInterceptRequest(request.url)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
                    return request.url.host != "appassets.androidplatform.net"
                }

                override fun onPageFinished(v: WebView?, u: String?) {
                    savedScript?.let { v?.evaluateJavascript(it, null) }
                }
            }
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.safeBrowsingEnabled = true
            setBackgroundColor(0)
            addJavascriptInterface(Bridge(), "Android")
            loadUrl("https://appassets.androidplatform.net/assets/arrows.html")
        }
        wm.addView(arrows, aParams)
    }

    private fun makePanel() {
        val d = resources.displayMetrics.density
        val sw = resources.displayMetrics.widthPixels
        pParams = WindowManager.LayoutParams(
            minOf((320 * d).toInt(), sw - (24 * d).toInt()),
            (620 * d).toInt(),
            type(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (12 * d).toInt()
            y = (70 * d).toInt()
        }

        panel = WebView(this).apply {
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest): WebResourceResponse? {
                    return assetLoader.shouldInterceptRequest(request.url)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
                    return request.url.host != "appassets.androidplatform.net"
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (firstPanelLoad) {
                        firstPanelLoad = false
                        h.postDelayed({
                            if (!minimized) minimize()
                            streaming = true
                            forceFrame = true
                        }, 250)
                    }
                }
            }
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.safeBrowsingEnabled = true
            setBackgroundColor(0)
            addJavascriptInterface(Bridge(), "Android")
            loadUrl("https://appassets.androidplatform.net/assets/panel.html")
        }
        wm.addView(panel, pParams)
    }

    private fun startCapture() {
        if (mp == null) {
            useA11y = true
            scheduleA11yShot()
        } else {
            useA11y = Build.VERSION.SDK_INT >= 30 && ChessAccessibilityService.instance != null
            if (useA11y) scheduleA11yShot() else startMediaProjectionCapture()
        }
    }

    private fun startMediaProjectionCapture() {
        val m = resources.displayMetrics
        val w = maxOf(1, m.widthPixels / 2)
        val hh = maxOf(1, m.heightPixels / 2)
        ir = ImageReader.newInstance(w, hh, PixelFormat.RGBA_8888, 2)
        vd = mp?.createVirtualDisplay(
            "ScreenCapture", w, hh, m.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            ir?.surface, null, null
        )

        ir?.setOnImageAvailableListener({ r ->
            val image = try { r.acquireLatestImage() } catch (_: Exception) { null }
            if (image == null) return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (streaming && minimized) {
                    if (!waitingClean && (now - lastPush > 400 || forceFrame)) {
                        val f = forceFrame
                        forceFrame = false
                        requestCleanFrame(f)
                    }
                    if (waitingClean && now - hideAt > 50) {
                        waitingClean = false
                        lastPush = now
                        val f = cleanForce
                        cleanForce = false
                        val planes = image.planes
                        val buffer = planes[0].buffer
                        val ps = planes[0].pixelStride
                        val rs = planes[0].rowStride
                        val pad = rs - ps * w
                        var bmp = Bitmap.createBitmap(w + pad / ps, hh, Bitmap.Config.ARGB_8888)
                        bmp.copyPixelsFromBuffer(buffer)
                        if (pad > 0) bmp = Bitmap.createBitmap(bmp, 0, 0, w, hh)
                        lastFrame?.recycle()
                        lastFrame = bmp
                        pushFrame(bmp, f)
                        h.post { if (::arrows.isInitialized) arrows.visibility = View.VISIBLE }
                    }
                }
            } catch (_: Exception) {
            } finally {
                image.close()
            }
        }, null)
    }

    private fun scheduleA11yShot() {
        if (destroyed) return
        val delay = if (forceFrame) 30L else 400L
        h.postDelayed({
            if (destroyed) return@postDelayed
            if (!streaming || !minimized) {
                scheduleA11yShot()
                return@postDelayed
            }
            val svc = ChessAccessibilityService.instance
            if (svc == null) {
                scheduleA11yShot()
                return@postDelayed
            }
            val f = forceFrame
            forceFrame = false
            h.post { if (::arrows.isInitialized) arrows.visibility = View.INVISIBLE }
            h.postDelayed({
                svc.takeScreenshot { bmp ->
                    if (bmp != null && !destroyed) {
                        pushFrame(bmp, f)
                        bmp.recycle()
                    }
                    h.post {
                        if (::arrows.isInitialized) arrows.visibility = View.VISIBLE
                        scheduleA11yShot()
                    }
                }
            }, 50)
        }, delay)
    }

    private fun requestCleanFrame(force: Boolean) {
        if (waitingClean) {
            cleanForce = cleanForce || force
            return
        }
        waitingClean = true
        cleanForce = force
        hideAt = System.currentTimeMillis()
        h.post { if (::arrows.isInitialized) arrows.visibility = View.INVISIBLE }
        h.postDelayed({
            if (waitingClean) {
                waitingClean = false
                cleanForce = false
                h.post { if (::arrows.isInitialized) arrows.visibility = View.VISIBLE }
            }
        }, 300)
    }

    private fun pushFrame(bmp: Bitmap, force: Boolean) {
        if (!::panel.isInitialized) return
        try {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 50, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            panel.post {
                if (::panel.isInitialized) {
                    panel.evaluateJavascript("onAutoFrame('$b64', $force)", null)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun minimize() {
        if (!::panel.isInitialized) return
        if (minimized) return
        minimized = true
        val d = resources.displayMetrics.density
        pParams.width = (64 * d).toInt()
        pParams.height = (64 * d).toInt()
        wm.updateViewLayout(panel, pParams)
        panel.post {
            if (::panel.isInitialized) {
                panel.evaluateJavascript("setMinimized(true)", null)
            }
        }
    }

    private fun expand() {
        if (!::panel.isInitialized) return
        if (!minimized) return
        minimized = false
        val d = resources.displayMetrics.density
        val sw = resources.displayMetrics.widthPixels
        pParams.width = minOf((320 * d).toInt(), sw - (24 * d).toInt())
        pParams.height = (620 * d).toInt()
        wm.updateViewLayout(panel, pParams)
        panel.post {
            if (::panel.isInitialized) {
                panel.evaluateJavascript("setMinimized(false)", null)
            }
        }
    }

    private fun startCal() {
        minimize()
        streaming = false
        aParams.flags = aParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        wm.updateViewLayout(arrows, aParams)
        arrows.evaluateJavascript("startCalibration()", null)
    }

    private fun finishCal(x: Int, y: Int, w: Int, hh: Int, vw: Int, vh: Int) {
        if (w <= 50 || hh <= 50 || vw <= 0 || vh <= 0 || x < 0 || y < 0 ||
            x + w > vw || y + hh > vh || vw > resources.displayMetrics.widthPixels + 2 ||
            vh > resources.displayMetrics.heightPixels + 2) return
        aParams.flags = aParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        wm.updateViewLayout(arrows, aParams)
        val nx = x.toFloat() / vw
        val ny = y.toFloat() / vh
        val nw = w.toFloat() / vw
        val nh = hh.toFloat() / vh
        val script = String.format(Locale.US, "setBoardRect(%.5f,%.5f,%.5f,%.5f)", nx, ny, nw, nh)
        savedScript = script
        arrows.evaluateJavascript(script, null)
        panel.evaluateJavascript(
            String.format(Locale.US, "setPanelBoardRect(%.5f,%.5f,%.5f,%.5f)", nx, ny, nw, nh),
            null
        )
        panel.evaluateJavascript("onCalibrated && onCalibrated()", null)
        streaming = true
        forceFrame = true
    }

    inner class Bridge {
        @JavascriptInterface
        fun closeOverlay() { h.post { stopSelf() } }

        @JavascriptInterface
        fun movePanel(dx: Int, dy: Int) {
            h.post {
                val sw = resources.displayMetrics.widthPixels
                val sh = resources.displayMetrics.heightPixels
                pParams.x = (pParams.x + dx.coerceIn(-sw, sw)).coerceIn(0, maxOf(0, sw - pParams.width))
                pParams.y = (pParams.y + dy.coerceIn(-sh, sh)).coerceIn(0, maxOf(0, sh - pParams.height))
                wm.updateViewLayout(panel, pParams)
            }
        }

        @JavascriptInterface
        fun minimizePanel() {
            h.post {
                minimize()
                streaming = true
                forceFrame = true
            }
        }

        @JavascriptInterface
        fun expandPanel() {
            h.post {
                expand()
                streaming = false
            }
        }

        @JavascriptInterface
        fun startCalibration() { h.post { startCal() } }

        @JavascriptInterface
        fun finishCalibration(x: Int, y: Int, w: Int, hh: Int, vw: Int, vh: Int) {
            h.post { finishCal(x, y, w, hh, vw, vh) }
        }

        @JavascriptInterface
        fun sendArrows(json: String, flip: Boolean) {
            h.post {
                if (!::arrows.isInitialized) return@post
                if (json.length > 4096) return@post
                val parsed = try { JSONArray(json) } catch (_: Exception) { return@post }
                val safeMoves = JSONArray()
                val movePattern = Regex("^[a-h][1-8][a-h][1-8][qrbn]?$")
                for (i in 0 until minOf(parsed.length(), 3)) {
                    val move = parsed.optString(i)
                    if (movePattern.matches(move)) safeMoves.put(move)
                }
                val encoded = JSONObject.quote(safeMoves.toString())
                arrows.evaluateJavascript("setArrows($encoded, $flip)", null)
            }
        }

        @JavascriptInterface
        fun clearArrows() {
            h.post {
                if (::arrows.isInitialized) {
                    arrows.evaluateJavascript("clearArrows()", null)
                }
            }
        }

        @JavascriptInterface
        fun setFlip(flip: Boolean) {
            h.post {
                if (::arrows.isInitialized) {
                    arrows.evaluateJavascript("setFlip($flip)", null)
                }
            }
        }

        @JavascriptInterface
        fun showToast(msg: String) {
            h.post {
                if (!::arrows.isInitialized) return@post
                val safeMessage = msg.take(120)
                arrows.evaluateJavascript("showToast(${JSONObject.quote(safeMessage)})", null)
            }
        }

        @JavascriptInterface
        fun startVision() {
            h.post {
                streaming = true
                forceFrame = true
            }
        }

        @JavascriptInterface
        fun stopVision() { h.post { streaming = false } }

        @JavascriptInterface
        fun autoCalibrate() {
            h.post {
                minimize()
                streaming = true
                forceFrame = true
            }
        }

        @JavascriptInterface
        fun applyBoardRect(x: Float, y: Float, w: Float, hh: Float, flip: Boolean) {
            h.post {
                if (!::arrows.isInitialized) return@post
                if (!x.isFinite() || !y.isFinite() || !w.isFinite() || !hh.isFinite() ||
                    x < 0f || y < 0f || w <= 0f || hh <= 0f || w > 1f || hh > 1f ||
                    x + w > 1f || y + hh > 1f) return@post
                val script = String.format(
                    Locale.US,
                    "setBoardRect(%.5f,%.5f,%.5f,%.5f,%s)",
                    x, y, w, hh, if (flip) "true" else "false"
                )
                savedScript = script
                arrows.evaluateJavascript(script, null)
            }
        }

        @JavascriptInterface
        fun openA11ySettings() {
            h.post {
                try {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun isA11yEnabled(): Boolean {
            return ChessAccessibilityService.instance != null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        destroyed = true
        h.removeCallbacksAndMessages(null)
        val cb = mpCallback
        if (cb != null) {
            try { mp?.unregisterCallback(cb) } catch (_: Exception) {}
        }
        mp?.stop()
        vd?.release()
        ir?.close()
        lastFrame?.recycle()
        if (::arrows.isInitialized) wm.removeView(arrows)
        if (::panel.isInitialized) wm.removeView(panel)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}