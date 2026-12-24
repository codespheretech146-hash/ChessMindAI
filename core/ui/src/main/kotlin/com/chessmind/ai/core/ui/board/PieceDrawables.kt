package com.chessmind.ai.core.ui.board

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.chessmind.ai.core.chess.model.Piece
import com.chessmind.ai.core.chess.model.PieceType
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.ui.R

object PieceDrawables {
    @DrawableRes
    fun resFor(piece: Piece): Int = when (piece.side) {
        Side.WHITE -> when (piece.type) {
            PieceType.KING -> R.drawable.ic_piece_wk
            PieceType.QUEEN -> R.drawable.ic_piece_wq
            PieceType.ROOK -> R.drawable.ic_piece_wr
            PieceType.BISHOP -> R.drawable.ic_piece_wb
            PieceType.KNIGHT -> R.drawable.ic_piece_wn
            PieceType.PAWN -> R.drawable.ic_piece_wp
        }
        Side.BLACK -> when (piece.type) {
            PieceType.KING -> R.drawable.ic_piece_bk
            PieceType.QUEEN -> R.drawable.ic_piece_bq
            PieceType.ROOK -> R.drawable.ic_piece_br
            PieceType.BISHOP -> R.drawable.ic_piece_bb
            PieceType.KNIGHT -> R.drawable.ic_piece_bn
            PieceType.PAWN -> R.drawable.ic_piece_bp
        }
    }

    /**
     * Rasterizes the 12 built-in vector chess pieces into 64x64 RGBA bitmaps so
     * :core:vision has crisp zero-shot silhouettes for template matching prior to calibration.
     */
    fun rasterizeDefaultTemplates(context: Context, sizePx: Int = 64): Map<Piece, Bitmap> {
        val out = mutableMapOf<Piece, Bitmap>()
        for (side in Side.entries) {
            for (type in PieceType.entries) {
                val piece = Piece(side, type)
                val drawable = ContextCompat.getDrawable(context, resFor(piece)) ?: continue
                val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawColor(0xFF708088.toInt())
                drawable.setBounds(4, 4, sizePx - 4, sizePx - 4)
                drawable.draw(canvas)
                out[piece] = bmp
            }
        }
        return out
    }
}
