package com.yemg.lector.scan

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

enum class PageFilter(val label: String) {
    ORIGINAL("Original"),
    ENHANCED("Mejorado (gris)"),
    BW("Blanco y negro")
}

object DocumentProcessor {

    @Volatile
    private var ready = false

    @Synchronized
    fun ensureInit(): Boolean {
        if (!ready) ready = OpenCVLoader.initLocal()
        return ready
    }

    fun limit(src: Bitmap, maxSide: Int): Bitmap {
        val largest = max(src.width, src.height)
        if (largest <= maxSide) return src

        val scale = maxSide.toFloat() / largest
        return Bitmap.createScaledBitmap(
            src,
            (src.width * scale).roundToInt().coerceAtLeast(1),
            (src.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
    }

    fun rotate(src: Bitmap, degrees: Int): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return src

        val matrix = Matrix().apply {
            postRotate(normalized.toFloat())
        }

        return Bitmap.createBitmap(
            src, 0, 0, src.width, src.height, matrix, true
        )
    }

    fun order(points: List<PointF>): List<PointF> {
        require(points.size == 4) { "Se necesitan cuatro esquinas" }

        return listOf(
            points.minBy { it.x + it.y },
            points.minBy { it.y - it.x },
            points.maxBy { it.x + it.y },
            points.maxBy { it.y - it.x }
        )
    }

    private fun fallback(width: Int, height: Int): List<PointF> {
        val marginX = width * 0.05f
        val marginY = height * 0.05f

        return listOf(
            PointF(marginX, marginY),
            PointF(width - marginX, marginY),
            PointF(width - marginX, height - marginY),
            PointF(marginX, height - marginY)
        )
    }

    fun detectCorners(src: Bitmap): List<PointF> {
        if (!ensureInit()) return fallback(src.width, src.height)

        val scale = minOf(
            1.0,
            800.0 / max(src.width, src.height)
        )

        val small = if (scale < 1.0) {
            Bitmap.createScaledBitmap(
                src,
                (src.width * scale).roundToInt().coerceAtLeast(1),
                (src.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            src
        }

        val rgba = Mat()
        val gray = Mat()
        val edges = Mat()
        val hierarchy = Mat()
        val kernel = Imgproc.getStructuringElement(
            Imgproc.MORPH_RECT,
            Size(3.0, 3.0)
        )
        val contours = ArrayList<MatOfPoint>()

        try {
            Utils.bitmapToMat(small, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
            Imgproc.Canny(gray, edges, 50.0, 150.0)
            Imgproc.dilate(edges, edges, kernel)

            Imgproc.findContours(
                edges,
                contours,
                hierarchy,
                Imgproc.RETR_LIST,
                Imgproc.CHAIN_APPROX_SIMPLE
            )

            var best: Array<Point>? = null
            var bestArea = small.width.toDouble() * small.height * 0.15

            for (contour in contours) {
                val curve = MatOfPoint2f(*contour.toArray())
                val approximation = MatOfPoint2f()

                try {
                    Imgproc.approxPolyDP(
                        curve,
                        approximation,
                        0.02 * Imgproc.arcLength(curve, true),
                        true
                    )

                    if (approximation.total() == 4L) {
                        val points = approximation.toArray()
                        val polygon = MatOfPoint(*points)

                        try {
                            val area = abs(Imgproc.contourArea(approximation))

                            if (
                                area > bestArea &&
                                Imgproc.isContourConvex(polygon)
                            ) {
                                bestArea = area
                                best = points
                            }
                        } finally {
                            polygon.release()
                        }
                    }
                } finally {
                    curve.release()
                    approximation.release()
                }
            }

            val result = best ?: return fallback(src.width, src.height)

            return order(
                result.map {
                    PointF(
                        (it.x / scale).toFloat(),
                        (it.y / scale).toFloat()
                    )
                }
            )
        } finally {
            contours.forEach { it.release() }
            rgba.release()
            gray.release()
            edges.release()
            hierarchy.release()
            kernel.release()

            if (small !== src && !small.isRecycled) {
                small.recycle()
            }
        }
    }

    fun warp(src: Bitmap, corners: List<PointF>): Bitmap {
        if (!ensureInit()) return src

        val ordered = order(corners)

        fun distance(a: PointF, b: PointF): Double =
            hypot(
                (a.x - b.x).toDouble(),
                (a.y - b.y).toDouble()
            )

        var width = max(
            distance(ordered[0], ordered[1]),
            distance(ordered[3], ordered[2])
        )

        var height = max(
            distance(ordered[0], ordered[3]),
            distance(ordered[1], ordered[2])
        )

        val largest = max(width, height)

        if (largest > 3000.0) {
            val scale = 3000.0 / largest
            width *= scale
            height *= scale
        }

        val outputWidth = width.roundToInt().coerceIn(2, 3000)
        val outputHeight = height.roundToInt().coerceIn(2, 3000)

        val from = MatOfPoint2f(
            *ordered.map {
                Point(it.x.toDouble(), it.y.toDouble())
            }.toTypedArray()
        )

        val to = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(outputWidth - 1.0, 0.0),
            Point(outputWidth - 1.0, outputHeight - 1.0),
            Point(0.0, outputHeight - 1.0)
        )

        var transform = Mat()
        val input = Mat()
        val output = Mat()

        try {
            transform.release()
            transform = Imgproc.getPerspectiveTransform(from, to)
            Utils.bitmapToMat(src, input)

            Imgproc.warpPerspective(
                input,
                output,
                transform,
                Size(outputWidth.toDouble(), outputHeight.toDouble()),
                Imgproc.INTER_LINEAR
            )

            val bitmap = Bitmap.createBitmap(
                outputWidth,
                outputHeight,
                Bitmap.Config.ARGB_8888
            )

            Utils.matToBitmap(output, bitmap)
            return bitmap
        } finally {
            input.release()
            output.release()
            transform.release()
            from.release()
            to.release()
        }
    }

    fun enhance(src: Bitmap, filter: PageFilter): Bitmap {
        if (filter == PageFilter.ORIGINAL || !ensureInit()) return src

        val rgba = Mat()
        val gray = Mat()
        val output = Mat()
        val result = Mat()
        var clahe: org.opencv.imgproc.CLAHE? = null

        try {
            Utils.bitmapToMat(src, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)

            if (filter == PageFilter.ENHANCED) {
                clahe = Imgproc.createCLAHE(2.0, Size(8.0, 8.0))
                clahe.apply(gray, output)
            } else {
                Imgproc.adaptiveThreshold(
                    gray,
                    output,
                    255.0,
                    Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                    Imgproc.THRESH_BINARY,
                    31,
                    15.0
                )
            }

            Imgproc.cvtColor(output, result, Imgproc.COLOR_GRAY2RGBA)

            val bitmap = Bitmap.createBitmap(
                src.width,
                src.height,
                Bitmap.Config.ARGB_8888
            )

            Utils.matToBitmap(result, bitmap)
            return bitmap
        } finally {
            clahe?.clear()
            rgba.release()
            gray.release()
            output.release()
            result.release()
        }
    }
}
