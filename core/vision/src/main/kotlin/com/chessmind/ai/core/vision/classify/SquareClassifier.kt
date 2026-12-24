package com.chessmind.ai.core.vision.classify

import android.graphics.Bitmap
import com.chessmind.ai.core.chess.model.Piece
import com.chessmind.ai.core.chess.model.PieceType
import com.chessmind.ai.core.chess.model.Side
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.sqrt

data class SquarePrediction(
    val piece: Piece?,
    val confidence: Float,
)

/**
 * Classifies each 64x64 warped chessboard cell using OpenCV:
 * 1) Estimates empty light/dark square base colors dynamically from cell corner margins.
 * 2) Detects occupancy via foreground color distance + Laplacian edge energy.
 * 3) Identifies piece color via luminance/highlight distribution of foreground pixels.
 * 4) Matches piece type via Sobel-edge + grayscale NCC template matching + radial width profile.
 */
class SquareClassifier {
    companion object {
        private const val CELL_SIZE = 64
        private const val NORM_SIZE = 48
    }

    private data class PreparedTemplate(
        val piece: Piece,
        val grayCrop: Mat,
        val edgeCrop: Mat,
        val widthProfile: FloatArray,
        val symmetry: Float,
    )

    fun classifyBoard(
        warpedBoard: Bitmap,
        templates: Map<Piece, Bitmap>,
        isCalibrated: Boolean,
    ): List<SquarePrediction> {
        val boardMat = Mat()
        Utils.bitmapToMat(warpedBoard, boardMat)
        val cell = warpedBoard.width / 8
        val preparedTemplates = prepareTemplates(templates)

        try {
            // Estimate median light & dark background RGB from border corners across all 64 cells
            val lightBg = estimateParityColor(boardMat, cell, isEven = true)
            val darkBg = estimateParityColor(boardMat, cell, isEven = false)

            val predictions = ArrayList<SquarePrediction>(64)
            for (imgRow in 0..7) {
                for (imgCol in 0..7) {
                    val isEven = ((imgRow + imgCol) and 1) == 0
                    val bgRgb = if (isEven) lightBg else darkBg
                    val rect = Rect(imgCol * cell, imgRow * cell, cell, cell)
                    val cellMat = boardMat.submat(rect)
                    val resized = Mat()
                    try {
                        Imgproc.resize(cellMat, resized, Size(CELL_SIZE.toDouble(), CELL_SIZE.toDouble()))
                        val pred = classifySingleCell(resized, bgRgb, preparedTemplates, isCalibrated)
                        predictions.add(pred)
                    } finally {
                        cellMat.release()
                        resized.release()
                    }
                }
            }
            return predictions
        } finally {
            boardMat.release()
            preparedTemplates.forEach {
                it.grayCrop.release()
                it.edgeCrop.release()
            }
        }
    }

    private fun estimateParityColor(boardMat: Mat, cell: Int, isEven: Boolean): DoubleArray {
        val rs = mutableListOf<Double>()
        val gs = mutableListOf<Double>()
        val bs = mutableListOf<Double>()
        for (r in 0..7) {
            for (c in 0..7) {
                if ((((r + c) and 1) == 0) != isEven) continue
                val patch = boardMat.submat(Rect(c * cell + 2, r * cell + 2, (cell / 8).coerceAtLeast(3), (cell / 8).coerceAtLeast(3)))
                val mean = Core.mean(patch).`val`
                patch.release()
                rs.add(mean[0]); gs.add(mean[1]); bs.add(mean[2])
            }
        }
        return doubleArrayOf(median(rs), median(gs), median(bs))
    }

    private fun classifySingleCell(
        cellRgba: Mat,
        bgRgb: DoubleArray,
        templates: List<PreparedTemplate>,
        isCalibrated: Boolean,
    ): SquarePrediction {
        val center = cellRgba.submat(Rect(10, 10, 44, 44))
        val gray = Mat()
        val lap = Mat()
        val meanMat = MatOfDouble()
        val stdMat = MatOfDouble()
        try {
            Imgproc.cvtColor(center, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.Laplacian(gray, lap, CvType.CV_64F)
            Core.meanStdDev(lap, meanMat, stdMat)
            val edgeStd = stdMat.toArray().firstOrNull() ?: 0.0

            // Measure fraction of interior pixels significantly deviating from background RGB
            val rgbaData = ByteArray(center.rows() * center.cols() * 4)
            center.get(0, 0, rgbaData)
            var fgCount = 0
            val total = center.rows() * center.cols()
            var lumSum = 0.0
            var brightCount = 0
            var darkCount = 0
            for (i in 0 until total) {
                val r = rgbaData[i * 4].toInt() and 0xFF
                val g = rgbaData[i * 4 + 1].toInt() and 0xFF
                val b = rgbaData[i * 4 + 2].toInt() and 0xFF
                val dr = r - bgRgb[0]
                val dg = g - bgRgb[1]
                val db = b - bgRgb[2]
                val dist = sqrt(dr * dr + dg * dg + db * db)
                if (dist > 34.0) {
                    fgCount++
                    val lum = 0.299 * r + 0.587 * g + 0.114 * b
                    lumSum += lum
                    if (lum > 185.0) brightCount++
                    if (lum < 85.0) darkCount++
                }
            }
            val fgRatio = fgCount.toFloat() / total.toFloat()

            // Empty square test
            if (fgRatio < 0.075f && edgeStd < 16.0) {
                val emptyConf = (1f - fgRatio * 6f).coerceIn(0.65f, 0.99f)
                return SquarePrediction(piece = null, confidence = emptyConf)
            }

            val avgFgLum = if (fgCount > 0) lumSum / fgCount else 128.0
            val predictedSide = when {
                brightCount > darkCount * 1.15 -> Side.WHITE
                darkCount > brightCount * 1.15 -> Side.BLACK
                avgFgLum >= 132.0 -> Side.WHITE
                else -> Side.BLACK
            }

            val normGray = Mat()
            val normEdge = Mat()
            try {
                Imgproc.resize(gray, normGray, Size(NORM_SIZE.toDouble(), NORM_SIZE.toDouble()))
                computeEdgeMagnitude(normGray, normEdge)
                val cellProfile = computeWidthProfile(normEdge)
                val cellSym = computeSymmetry(normEdge)

                val sameSideTemplates = templates.filter { it.piece.side == predictedSide }
                    .ifEmpty { templates }

                val scored = sameSideTemplates.map { tpl ->
                    val edgeCorr = matchScore(normEdge, tpl.edgeCrop)
                    val grayCorr = matchScore(normGray, tpl.grayCrop)
                    val profileScore = cosineSimilarity(cellProfile, tpl.widthProfile)
                    val symDiff = abs(cellSym - tpl.symmetry)
                    val symScore = (1f - symDiff).coerceIn(0f, 1f)
                    val combined = if (isCalibrated) {
                        edgeCorr * 0.55f + grayCorr * 0.30f + profileScore * 0.10f + symScore * 0.05f
                    } else {
                        edgeCorr * 0.45f + profileScore * 0.30f + symScore * 0.15f + grayCorr * 0.10f
                    }
                    tpl.piece to combined
                }.sortedByDescending { it.second }

                val best = scored.firstOrNull() ?: return SquarePrediction(null, 0.2f)
                val runnerUp = scored.getOrNull(1)?.second ?: 0f
                val margin = (best.second - runnerUp).coerceIn(0f, 0.5f)
                val confidence = ((best.second.coerceIn(0f, 1f) * 0.65f) + (margin * 0.7f)).coerceIn(0.25f, 0.99f)
                return SquarePrediction(piece = best.first, confidence = confidence)
            } finally {
                normGray.release()
                normEdge.release()
            }
        } finally {
            center.release()
            gray.release()
            lap.release()
            meanMat.release()
            stdMat.release()
        }
    }

    private fun prepareTemplates(templates: Map<Piece, Bitmap>): List<PreparedTemplate> =
        templates.map { (piece, bmp) ->
            val rgba = Mat()
            val gray = Mat()
            val cropGray = Mat()
            val edge = Mat()
            try {
                Utils.bitmapToMat(bmp, rgba)
                Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
                Imgproc.resize(gray, cropGray, Size(NORM_SIZE.toDouble(), NORM_SIZE.toDouble()))
                computeEdgeMagnitude(cropGray, edge)
                PreparedTemplate(
                    piece = piece,
                    grayCrop = cropGray.clone(),
                    edgeCrop = edge.clone(),
                    widthProfile = computeWidthProfile(edge),
                    symmetry = computeSymmetry(edge),
                )
            } finally {
                rgba.release()
                gray.release()
                cropGray.release()
                edge.release()
            }
        }

    private fun computeEdgeMagnitude(gray: Mat, dst: Mat) {
        val sx = Mat()
        val sy = Mat()
        val absX = Mat()
        val absY = Mat()
        try {
            Imgproc.Sobel(gray, sx, CvType.CV_16S, 1, 0, 3)
            Imgproc.Sobel(gray, sy, CvType.CV_16S, 0, 1, 3)
            Core.convertScaleAbs(sx, absX)
            Core.convertScaleAbs(sy, absY)
            Core.addWeighted(absX, 0.5, absY, 0.5, 0.0, dst)
        } finally {
            sx.release()
            sy.release()
            absX.release()
            absY.release()
        }
    }

    private fun matchScore(src: Mat, tpl: Mat): Float {
        if (src.rows() != tpl.rows() || src.cols() != tpl.cols()) return 0f
        val result = Mat()
        return try {
            Imgproc.matchTemplate(src, tpl, result, Imgproc.TM_CCOEFF_NORMED)
            val mm = Core.minMaxLoc(result)
            ((mm.maxVal.toFloat() + 1f) * 0.5f).coerceIn(0f, 1f)
        } catch (_: Throwable) {
            0f
        } finally {
            result.release()
        }
    }

    private fun computeWidthProfile(edge: Mat): FloatArray {
        val bins = 8
        val profile = FloatArray(bins)
        val rowsPerBin = edge.rows() / bins
        val rowData = ByteArray(edge.cols())
        for (b in 0 until bins) {
            var sum = 0f
            for (r in (b * rowsPerBin) until ((b + 1) * rowsPerBin)) {
                edge.get(r, 0, rowData)
                for (c in rowData.indices) {
                    sum += (rowData[c].toInt() and 0xFF)
                }
            }
            profile[b] = sum
        }
        val norm = sqrt(profile.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1f)
        for (i in profile.indices) profile[i] /= norm
        return profile
    }

    private fun computeSymmetry(edge: Mat): Float {
        val rows = edge.rows()
        val cols = edge.cols()
        val rowData = ByteArray(cols)
        var diffSum = 0.0
        var totalSum = 0.0
        for (r in 0 until rows) {
            edge.get(r, 0, rowData)
            for (c in 0 until cols / 2) {
                val left = rowData[c].toInt() and 0xFF
                val right = rowData[cols - 1 - c].toInt() and 0xFF
                diffSum += abs(left - right)
                totalSum += left + right + 1
            }
        }
        return (1.0 - (diffSum / totalSum.coerceAtLeast(1.0))).toFloat().coerceIn(0f, 1f)
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var na = 0f
        var nb = 0f
        val n = minOf(a.size, b.size)
        for (i in 0 until n) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = (sqrt(na) * sqrt(nb)).coerceAtLeast(1e-5f)
        return (dot / denom).coerceIn(0f, 1f)
    }

    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 128.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) * 0.5 else sorted[mid]
    }
}
