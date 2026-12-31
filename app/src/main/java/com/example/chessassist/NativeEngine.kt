package com.example.chessassist

import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit

/** Runs the packaged Stockfish binary and forwards UCI output to panel.html. */
class NativeEngine(private val context: Context, private val web: WebView) {
    private val lock = Any()

    @Volatile
    private var process: Process? = null

    private var writer: BufferedWriter? = null
    private var readerThread: Thread? = null
    @Volatile
    private var generation = 0

    @JavascriptInterface
    fun start(): Boolean = synchronized(lock) {
        stopLocked()
        val binary = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
        if (!binary.isFile) return@synchronized false
        if (!binary.canExecute()) binary.setExecutable(true, false)

        try {
            val token = ++generation
            val child = ProcessBuilder(binary.absolutePath)
                .directory(context.filesDir)
                .redirectErrorStream(true)
                .start()

            process = child
            writer = BufferedWriter(OutputStreamWriter(child.outputStream, Charsets.UTF_8))
            readerThread = Thread({
                try {
                    BufferedReader(InputStreamReader(child.inputStream, Charsets.UTF_8)).use { input ->
                        while (true) {
                            val line = input.readLine() ?: break
                            val relevant = line.startsWith("info ") ||
                                line.startsWith("bestmove") ||
                                line == "uciok" ||
                                line == "readyok" ||
                                line.startsWith("option name UCI_Elo")
                            if (relevant) {
                                web.post {
                                    val stillCurrent = synchronized(lock) {
                                        process === child && generation == token
                                    }
                                    if (stillCurrent) {
                                        web.evaluateJavascript(
                                            "window.onNativeLine && window.onNativeLine(${JSONObject.quote(line)})",
                                            null
                                        )
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    // The process may be closed while the reader is waiting.
                }
            }, "Stockfish-UCI-reader").apply {
                isDaemon = true
                start()
            }
            true
        } catch (_: Exception) {
            process = null
            writer = null
            false
        }
    }

    @JavascriptInterface
    fun send(command: String) = synchronized(lock) {
        val child = process
        val output = writer
        if (child == null || output == null || !child.isAlive) return@synchronized
        try {
            output.write(command)
            output.newLine()
            output.flush()
        } catch (_: Exception) {
            stopLocked()
        }
    }

    @JavascriptInterface
    fun stop() = synchronized(lock) {
        stopLocked()
    }

    private fun stopLocked() {
        generation++
        val oldProcess = process
        val oldWriter = writer
        process = null
        writer = null

        try {
            oldWriter?.close()
        } catch (_: Exception) {
        }

        if (oldProcess != null) {
            try {
                oldProcess.destroy()
                if (!oldProcess.waitFor(300, TimeUnit.MILLISECONDS)) {
                    oldProcess.destroyForcibly()
                }
            } catch (_: Exception) {
                try {
                    oldProcess.destroyForcibly()
                } catch (_: Exception) {
                }
            }
        }

        readerThread?.interrupt()
        readerThread = null
    }
}
