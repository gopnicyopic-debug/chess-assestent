package com.example.chessassist

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.webkit.JavascriptInterface
import android.widget.Toast

/** Фоновая музыка: играет выбранные треки по кругу, пока работает служба. */
object Music {
    private var player: MediaPlayer? = null
    private var index = 0

    fun tracks(c: Context): List<String> =
        c.getSharedPreferences("music", 0).getString("uris", "")!!.split("\n").filter { it.isNotEmpty() }

    fun save(c: Context, uris: List<Uri>) {
        c.getSharedPreferences("music", 0).edit().putString("uris", uris.joinToString("\n")).apply()
    }

    fun play(c: Context, failed: Int = 0) {
        val list = tracks(c)
        stop()
        if (list.isEmpty() || failed >= list.size) {
            Toast.makeText(c, "Выберите музыку", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            player = MediaPlayer().apply {
                setDataSource(c, Uri.parse(list[index % list.size]))
                setOnCompletionListener { index++; play(c) }
                prepare()
                start()
            }
        } catch (e: Exception) {
            index++
            play(c, failed + 1)
        }
    }

    fun stop() {
        player?.release()
        player = null
    }

    class Bridge(private val c: Context) {
        private val main = android.os.Handler(android.os.Looper.getMainLooper())

        @JavascriptInterface fun play() { main.post { Music.play(c) } }
        @JavascriptInterface fun stop() { main.post { Music.stop() } }
        @JavascriptInterface fun pick() {
            main.post {
                c.startActivity(Intent(c, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("pick", true))
            }
        }
    }
}
