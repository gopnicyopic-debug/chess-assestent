package com.example.chessassist

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/**
 * Lightweight practice board for the Chess from Zero course.
 * Supports piece movement geometry, blocked sliding paths, captures,
 * alternating turns and automatic queen promotion. It intentionally
 * does not claim to validate check, checkmate, castling or en passant.
 */
class ChessBoardView(context: Context) : View(context) {
    var onMove: ((String) -> Unit)? = null

    private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF0D9B5.toInt() }
    private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB58863.toInt() }
    private val whitePiece = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
        setShadowLayer(2f, 1f, 1f, 0xFF333333.toInt())
    }
    private val blackPiece = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF202020.toInt()
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
    }
    private val selection = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF36A852.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x9936A852.toInt() }

    // Uppercase pieces are White; lowercase pieces are Black.
    private val board = Array(8) { CharArray(8) { ' ' } }.apply {
        val back = "rnbqkbnr"
        for (c in 0..7) {
            this[0][c] = back[c]
            this[1][c] = 'p'
            this[6][c] = 'P'
            this[7][c] = back[c].uppercaseChar()
        }
    }
    private var selectedRow = -1
    private var selectedCol = -1
    private var whiteToMove = true
    private val pieceGlyph = mapOf(
        'K' to "♔", 'Q' to "♕", 'R' to "♖", 'B' to "♗", 'N' to "♘", 'P' to "♙",
        'k' to "♚", 'q' to "♛", 'r' to "♜", 'b' to "♝", 'n' to "♞", 'p' to "♟"
    )

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width.toFloat(), height.toFloat())
        val left = (width - size) / 2f
        val top = (height - size) / 2f
        val cell = size / 8f
        val textSize = cell * 0.78f
        whitePiece.textSize = textSize
        blackPiece.textSize = textSize

        for (r in 0..7) for (c in 0..7) {
            val x = left + c * cell
            val y = top + r * cell
            canvas.drawRect(x, y, x + cell, y + cell, if ((r + c) % 2 == 0) light else dark)
            if (r == selectedRow && c == selectedCol) {
                canvas.drawRect(x + 2, y + 2, x + cell - 2, y + cell - 2, selection)
            }
            val piece = board[r][c]
            if (piece != ' ') {
                val paint = if (piece.isUpperCase()) whitePiece else blackPiece
                val baseline = y + cell * 0.79f
                canvas.drawText(pieceGlyph[piece] ?: piece.toString(), x + cell / 2f, baseline, paint)
            }
        }
        // Small coordinate labels help beginners orient the board.
        val labels = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF49392D.toInt()
            this.textSize = cell * 0.17f
        }
        for (c in 0..7) canvas.drawText(('a' + c).toString(), left + c * cell + cell * 0.05f, top + size - cell * 0.03f, labels)
        for (r in 0..7) canvas.drawText((8 - r).toString(), left + cell * 0.03f, top + r * cell + cell * 0.18f, labels)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return true
        val size = min(width.toFloat(), height.toFloat())
        val left = (width - size) / 2f
        val top = (height - size) / 2f
        val cell = size / 8f
        val col = ((event.x - left) / cell).toInt()
        val row = ((event.y - top) / cell).toInt()
        if (row !in 0..7 || col !in 0..7) return true

        val tapped = board[row][col]
        if (selectedRow == -1) {
            if (tapped != ' ' && tapped.isUpperCase() == whiteToMove) {
                selectedRow = row
                selectedCol = col
                invalidate()
            }
            return true
        }

        if (row == selectedRow && col == selectedCol) {
            selectedRow = -1
            selectedCol = -1
            invalidate()
            return true
        }

        val moving = board[selectedRow][selectedCol]
        if (tapped != ' ' && tapped.isUpperCase() == moving.isUpperCase()) {
            selectedRow = row
            selectedCol = col
            invalidate()
            return true
        }

        if (isLegalGeometry(selectedRow, selectedCol, row, col, moving)) {
            val from = "${('a' + selectedCol)}${8 - selectedRow}"
            val to = "${('a' + col)}${8 - row}"
            board[row][col] = moving
            board[selectedRow][selectedCol] = ' '
            if (board[row][col] == 'P' && row == 0) board[row][col] = 'Q'
            if (board[row][col] == 'p' && row == 7) board[row][col] = 'q'
            whiteToMove = !whiteToMove
            onMove?.invoke("Ход $from–$to принят. Теперь ход ${if (whiteToMove) "белых" else "чёрных"}.")
        } else {
            onMove?.invoke("Так фигура не ходит. Попробуй ещё раз.")
        }
        selectedRow = -1
        selectedCol = -1
        invalidate()
        return true
    }

    private fun isLegalGeometry(fr: Int, fc: Int, tr: Int, tc: Int, piece: Char): Boolean {
        val dr = tr - fr
        val dc = tc - fc
        if (dr == 0 && dc == 0) return false
        val target = board[tr][tc]
        if (target != ' ' && target.isUpperCase() == piece.isUpperCase()) return false

        val clearPath = run {
            val sr = dr.compareTo(0)
            val sc = dc.compareTo(0)
            var r = fr + sr
            var c = fc + sc
            while (r != tr || c != tc) {
                if (board[r][c] != ' ') return@run false
                r += sr
                c += sc
            }
            true
        }
        return when (piece.lowercaseChar()) {
            'p' -> {
                val direction = if (piece.isUpperCase()) -1 else 1
                val startRow = if (piece.isUpperCase()) 6 else 1
                if (dc == 0 && target == ' ') {
                    dr == direction || (fr == startRow && dr == 2 * direction && board[fr + direction][fc] == ' ')
                } else {
                    kotlin.math.abs(dc) == 1 && dr == direction && target != ' '
                }
            }
            'n' -> (kotlin.math.abs(dr) == 2 && kotlin.math.abs(dc) == 1) ||
                (kotlin.math.abs(dr) == 1 && kotlin.math.abs(dc) == 2)
            'k' -> kotlin.math.abs(dr) <= 1 && kotlin.math.abs(dc) <= 1
            'r' -> (dr == 0 || dc == 0) && clearPath
            'b' -> kotlin.math.abs(dr) == kotlin.math.abs(dc) && clearPath
            'q' -> ((dr == 0 || dc == 0) || kotlin.math.abs(dr) == kotlin.math.abs(dc)) && clearPath
            else -> false
        }
    }
}