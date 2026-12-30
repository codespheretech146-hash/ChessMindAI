package com.chessmind.ai.core.vision.classify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.chessmind.ai.core.chess.model.Piece
import com.chessmind.ai.core.chess.model.PieceType
import com.chessmind.ai.core.chess.model.Side
import java.io.File
import java.io.FileOutputStream

/**
 * Provides 64x64 RGBA reference piece bitmaps for template matching.
 * Implementations can supply vector-rasterized built-in pieces as zero-shot defaults.
 */
fun interface PieceTemplateProvider {
    fun provideDefaultTemplates(): Map<Piece, Bitmap>
}

/**
 * Persists user-calibrated 12-piece templates captured directly from Chess.com / Lichess
 * starting-position screenshots for high-accuracy normalized cross-correlation matching.
 */
class TemplateLibrary(
    private val context: Context,
    private val defaultProvider: PieceTemplateProvider,
) {
    private val baseDir: File
        get() = File(context.filesDir, "vision_templates").apply { mkdirs() }

    private val allPieces: List<Piece> = buildList {
        for (side in Side.entries) {
            for (type in PieceType.entries) {
                add(Piece(side, type))
            }
        }
    }

    fun hasCalibratedTheme(themeId: String): Boolean {
        val dir = File(baseDir, themeId)
        if (!dir.isDirectory) return false
        return allPieces.all { File(dir, "${it.shortCode}.png").exists() }
    }

    fun listCalibratedThemes(): List<String> =
        baseDir.listFiles()?.filter { it.isDirectory && hasCalibratedTheme(it.name) }?.map { it.name }.orEmpty()

    fun loadTemplates(themeId: String): Pair<Map<Piece, Bitmap>, Boolean> {
        if (hasCalibratedTheme(themeId)) {
            val dir = File(baseDir, themeId)
            val map = mutableMapOf<Piece, Bitmap>()
            for (piece in allPieces) {
                val bmp = BitmapFactory.decodeFile(File(dir, "${piece.shortCode}.png").absolutePath)
                if (bmp != null) map[piece] = bmp
            }
            if (map.size == 12) return map to true
        }
        return defaultProvider.provideDefaultTemplates() to false
    }

    fun saveCalibratedTemplate(themeId: String, piece: Piece, bitmap: Bitmap) {
        val dir = File(baseDir, themeId).apply { mkdirs() }
        val file = File(dir, "${piece.shortCode}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    fun clearCalibratedTheme(themeId: String) {
        File(baseDir, themeId).deleteRecursively()
    }
}
