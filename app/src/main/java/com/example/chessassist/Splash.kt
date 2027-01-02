package com.example.chessassist

import android.app.Activity
import android.view.ViewGroup
import android.webkit.WebView

/** Заставка с Цокотом поверх стартового экрана, один раз за запуск приложения. */
object Splash {
    private var shown = false

    fun show(activity: Activity) {
        if (shown) return
        shown = true
        val view = WebView(activity).apply {
            setBackgroundColor(0xFF0B0D18.toInt())
            elevation = 100f
            loadUrl("file:///android_asset/splash.html")
        }
        val close = { (view.parent as? ViewGroup)?.removeView(view); view.destroy() }
        var closed = false
        val once = { if (!closed) { closed = true; close() } }
        view.setOnTouchListener { _, _ -> view.post { once() }; true }
        activity.addContentView(view, ViewGroup.LayoutParams(-1, -1))
        view.postDelayed({ once() }, 3400)
    }
}
