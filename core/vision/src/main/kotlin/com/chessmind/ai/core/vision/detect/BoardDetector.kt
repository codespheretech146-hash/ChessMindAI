package com.chessmind.ai.core.vision.detect

import android.graphics.Bitmap
import com.chessmind.ai.core.vision.model.BoardBounds
import com.chessmind.ai.core.vision.model.NormalizedCorner
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

data class DetectedBoard(
    val warpedBitmap: Bitmap,
    val bounds: BoardBounds,
)

/**
 * Detects a chessboard region inside a screenshot or MediaProjection frame using OpenCV:
 * 1) Contour quadrilateral detection with checkerboard parity verification.
 * 2) Borderless digital-board grid gradient fallback (tuned for Chess.com & Lichess mobile apps).
 */
class BoardDetector {
    companion object {
        const val WARPED_BOARD_SIZE = 512
    }

    fun detectAndWarp(source: Bitmap): DetectedBoard? {
        val safeSource = if (source.config != Bitmap.Config.ARGB_8888) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            source
        }
        val rgba = Mat()
        val gray = Mat()
        try {
            Utils.bitmapToMat(safeSource, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)

            val quadCandidate = findBestQuadByContours(rgba, gray)
            val fallbackCandidate = if (quadCandidate == null || quadCandidate.checkerScore < 0.45f) {
                findDigitalSquareRegion(rgba, gray)
            } else {
                null
            }

            val chosen = listOfNotNull(quadCandidate, fallbackCandidate)
                .maxByOrNull { it.checkerScore }
                ?: return null

            val corners = chosen.points
            val srcPts = MatOfPoint2f(corners[0], corners[1], corners[2], corners[3])
            val dstPts = MatOfPoint2f(
                Point(0.0, 0.0),
                Point(WARPED_BOARD_SIZE.toDouble(), 0.0),
                Point(WARPED_BOARD_SIZE.toDouble(), WARPED_BOARD_SIZE.toDouble()),
                Point(0.0, WARPED_BOARD_SIZE.toDouble()),
            )
            val transform = Imgproc.getPerspectiveTransform(srcPts, dstPts)
            val warpedMat = Mat()
            try {
                Imgproc.warpPerspective(
                    rgba,
                    warpedMat,
                    transform,
                    Size(WARPED_BOARD_SIZE.toDouble(), WARPED_BOARD_SIZE.toDouble()),
                )
                val warpedBmp = Bitmap.createBitmap(WARPED_BOARD_SIZE, WARPED_BOARD_SIZE, Bitmap.Config.ARGB_8888)
                Utils.matToBitmap(warpedMat, warpedBmp)

                val w = source.width.toFloat().coerceAtLeast(1f)
                val h = source.height.toFloat().coerceAtLeast(1f)
                val bounds = BoardBounds(
                    topLeft = NormalizedCorner((corners[0].x / w).toFloat(), (corners[0].y / h).toFloat()),
                    topRight = NormalizedCorner((corners[1].x / w).toFloat(), (corners[1].y / h).toFloat()),
                    bottomRight = NormalizedCorner((corners[2].x / w).toFloat(), (corners[2].y / h).toFloat()),
                    bottomLeft = NormalizedCorner((corners[3].x / w).toFloat(), (corners[3].y / h).toFloat()),
                    detectionMethod = chosen.method,
                    checkerScore = chosen.checkerScore,
                )
                return DetectedBoard(warpedBmp, bounds)
            } finally {
                srcPts.release()
                dstPts.release()
                transform.release()
                warpedMat.release()
            }
        } finally {
            rgba.release()
            gray.release()
            if (safeSource !== source) safeSource.recycle()
        }
    }

    private data class CandidateQuad(
        val points: Array<Point>, // TL, TR, BR, BL
        val checkerScore: Float,
        val method: String,
    )

    private fun findBestQuadByContours(rgba: Mat, gray: Mat): CandidateQuad? {
        val blurred = Mat()
        val edges = Mat()
        val dilated = Mat()
        val hierarchy = Mat()
        val contours = ArrayList<MatOfPoint>()
        try {
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            Imgproc.Canny(blurred, edges, 30.0, 120.0)
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
            Imgproc.dilate(edges, dilated, kernel)
            kernel.release()

            Imgproc.findContours(dilated, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)

            val imageArea = rgba.rows().toDouble() * rgba.cols().toDouble()
            val minArea = imageArea * 0.14
            var best: CandidateQuad? = null

            for (contour in contours.sortedByDescending { Imgproc.contourArea(it) }.take(24)) {
                val area = Imgproc.contourArea(contour)
                if (area < minArea) continue

                val contour2f = MatOfPoint2f(*contour.toArray())
                val approx2f = MatOfPoint2f()
                try {
                    val peri = Imgproc.arcLength(contour2f, true)
                    Imgproc.approxPolyDP(contour2f, approx2f, 0.025 * peri, true)
                    val pts = approx2f.toArray()
                    if (pts.size != 4) continue

                    val ordered = orderCorners(pts)
                    val topW = dist(ordered[0], ordered[1])
                    val botW = dist(ordered[3], ordered[2])
                    val leftH = dist(ordered[0], ordered[3])
                    val rightH = dist(ordered[1], ordered[2])
                    val avgW = (topW + botW) * 0.5
                    val avgH = (leftH + rightH) * 0.5
                    if (avgW < 120 || avgH < 120) continue
                    val aspect = avgW / avgH
                    if (aspect !in 0.80..1.25) continue

                    val score = scoreCheckerboardParity(gray, ordered)
                    if (best == null || score > best.checkerScore) {
                        best = CandidateQuad(ordered, score, "OpenCV Contour Quad")
                    }
                } finally {
                    contour2f.release()
                    approx2f.release()
                }
            }
            return best
        } finally {
            blurred.release()
            edges.release()
            dilated.release()
            hierarchy.release()
            contours.forEach { it.release() }
        }
    }

    /**
     * Scans vertical bands for the strongest 8x8 checkerboard alternating luminance block.
     * Handles borderless mobile chess screenshots where Canny cannot isolate an outer box.
     */
    private fun findDigitalSquareRegion(rgba: Mat, gray: Mat): CandidateQuad? {
        val w = rgba.cols()
        val h = rgba.rows()
        if (w < 160 || h < 160) return null

        // Try square sizes anchored near the screen width (portrait) or height (landscape)
        var best: CandidateQuad? = null
        val candidateSizes = if (h >= w) {
            listOf(w, (w * 0.96f).toInt(), (w * 0.92f).toInt(), (w * 0.86f).toInt())
        } else {
            listOf(h, (h * 0.94f).toInt(), (h * 0.86f).toInt(), (h * 0.78f).toInt())
        }

        for (size in candidateSizes) {
            val left = (w - size) / 2
            val maxTop = (h - size).coerceAtLeast(0)
            val stride = max(4, maxTop / 36)
            var top = 0
            while (top <= maxTop) {
                val pts = arrayOf(
                    Point(left.toDouble(), top.toDouble()),
                    Point((left + size).toDouble(), top.toDouble()),
                    Point((left + size).toDouble(), (top + size).toDouble()),
                    Point(left.toDouble(), (top + size).toDouble()),
                )
                val score = scoreCheckerboardParity(gray, pts)
                if (best == null || score > best.checkerScore) {
                    best = CandidateQuad(pts, score, "Checkerboard Grid Scan")
                }
                top += stride
            }
        }
        return best
    }

    /**
     * Warps candidate quad to a small 128x128 preview and measures how strongly the
     * 64 square corner margins separate into two alternating parity groups (light vs dark).
     */
    private fun scoreCheckerboardParity(gray: Mat, corners: Array<Point>): Float {
        val sampleSize = 128
        val src = MatOfPoint2f(corners[0], corners[1], corners[2], corners[3])
        val dst = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(sampleSize.toDouble(), 0.0),
            Point(sampleSize.toDouble(), sampleSize.toDouble()),
            Point(0.0, sampleSize.toDouble()),
        )
        val m = Imgproc.getPerspectiveTransform(src, dst)
        val warped = Mat()
        try {
            Imgproc.warpPerspective(gray, warped, m, Size(sampleSize.toDouble(), sampleSize.toDouble()))
            val cell = sampleSize / 8
            val evenLums = mutableListOf<Double>()
            val oddLums = mutableListOf<Double>()
            for (r in 0..7) {
                for (c in 0..7) {
                    // Sample top-left clean patch of each square (less occluded by centered pieces)
                    val patch = warped.submat(Rect(c * cell + 2, r * cell + 2, 4, 4))
                    val mean = Core.mean(patch).`val`[0]
                    patch.release()
                    if (((r + c) and 1) == 0) evenLums.add(mean) else oddLums.add(mean)
                }
            }
            val evenMean = evenLums.average()
            val oddMean = oddLums.average()
            val diff = abs(evenMean - oddMean)
            val evenVar = evenLums.map { (it - evenMean) * (it - evenMean) }.average()
            val oddVar = oddLums.map { (it - oddMean) * (it - oddMean) }.average()
            val stdPool = kotlin.math.sqrt((evenVar + oddVar) * 0.5).coerceAtLeast(1.0)
            // Fisher-style parity separability ratio clamped into [0, 1]
            val separability = (diff / (stdPool + 12.0)).toFloat()
            val contrastBoost = (diff / 55.0).toFloat().coerceIn(0f, 1f)
            return ((separability * 0.65f + contrastBoost * 0.35f) / 1.4f).coerceIn(0f, 1f)
        } finally {
            src.release()
            dst.release()
            m.release()
            warped.release()
        }
    }

    private fun orderCorners(pts: Array<Point>): Array<Point> {
        val sortedBySum = pts.sortedBy { it.x + it.y }
        val tl = sortedBySum.first()
        val br = sortedBySum.last()
        val remaining = pts.filter { it !== tl && it !== br }
        val tr = remaining.maxByOrNull { it.x - it.y } ?: remaining.first()
        val bl = remaining.minByOrNull { it.x - it.y } ?: remaining.last()
        return arrayOf(tl, tr, br, bl)
    }

    private fun dist(a: Point, b: Point): Double = hypot(a.x - b.x, a.y - b.y)
}
