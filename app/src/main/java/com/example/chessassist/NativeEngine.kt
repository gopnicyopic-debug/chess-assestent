package com.example.chessassist

import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject

/** Запускает Stockfish из jniLibs и связывает его с panel.html (объект NativeEngine в JS). */
class NativeEngine(private val context: Context, private val web: WebView) {
    private var process: Process? = null

    @JavascriptInterface
    @Synchronized
    fun start(): Boolean {
        stop()
        return try {
            val path = context.applicationInfo.nativeLibraryDir + "/libstockfish.so"
            val p = ProcessBuilder(path).redirectErrorStream(true).start()
            process = p
            Thread {
                try {
                    p.inputStream.bufferedReader().forEachLine { line ->
                        val needed = line.contains(" multipv ") || line.startsWith("bestmove") ||
                            line == "uciok" || line == "readyok" || line.startsWith("option name UCI_Elo")
                        if (needed) web.post {
                            if (process === p) web.evaluateJavascript(
                                "window.onNativeLine && onNativeLine(${JSONObject.quote(line)})", null)
                        }
                    }
                } catch (_: Exception) {
                }
            }.start()
            true
        } catch (_: Exception) {
            false
        }
    }

    @JavascriptInterface
    @Synchronized
    fun send(command: String) {
        try {
            process?.outputStream?.apply {
                write((command + "\n").toByteArray())
                flush()
            }
        } catch (_: Exception) {
        }
    }

    @JavascriptInterface
    @Synchronized
    fun stop() {
        process?.destroy()
        process = null
    }
}
