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
    ORIGINAL("Original"), ENHANCED("Mejorado (gris)"), BW("Blanco y negro")
}

object DocumentProcessor {
    private var ready = false
    @Synchronized fun ensureInit(): Boolean { if (!ready) ready = OpenCVLoader.initLocal(); return ready }

    fun limit(src: Bitmap, maxSide: Int): Bitmap {
        val m = max(src.width, src.height)
        if (m <= maxSide) return src
        val k = maxSide.toFloat() / m
        return Bitmap.createScaledBitmap(src, (src.width * k).roundToInt(), (src.height * k).roundToInt(), true)
    }

    fun rotate(src: Bitmap, deg: Int): Bitmap {
        if (deg % 360 == 0) return src
        val m = Matrix().apply { postRotate(deg.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /** Ordena como: arriba-izq, arriba-der, abajo-der, abajo-izq. */
    fun order(p: List<PointF>): List<PointF> = listOf(
        p.minBy { it.x + it.y }, p.minBy { it.y - it.x }, p.maxBy { it.x + it.y }, p.maxBy { it.y - it.x }
    )

    private fun fallback(w: Int, h: Int): List<PointF> {
        val mx = w * 0.05f; val my = h * 0.05f
        return listOf(PointF(mx, my), PointF(w - mx, my), PointF(w - mx, h - my), PointF(mx, h - my))
    }

    /** Detecta el contorno de 4 lados más grande; si no hay, devuelve un recuadro ajustable. */
    fun detectCorners(src: Bitmap): List<PointF> {
        if (!ensureInit()) return fallback(src.width, src.height)
        val k = minOf(1.0, 800.0 / max(src.width, src.height))
        val small = if (k < 1.0) Bitmap.createScaledBitmap(src, (src.width * k).roundToInt(), (src.height * k).roundToInt(), true) else src
        val rgba = Mat(); Utils.bitmapToMat(small, rgba)
        val gray = Mat(); Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
        val edges = Mat(); Imgproc.Canny(gray, edges, 50.0, 150.0)
        Imgproc.dilate(edges, edges, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0)))
        val contours = ArrayList<MatOfPoint>()
        Imgproc.findContours(edges, contours, Mat(), Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
        var best: Array<Point>? = null
        var bestArea = small.width.toDouble() * small.height * 0.15
        for (c in contours) {
            val c2 = MatOfPoint2f(*c.toArray())
            val approx = MatOfPoint2f()
            Imgproc.approxPolyDP(c2, approx, 0.02 * Imgproc.arcLength(c2, true), true)
            if (approx.total() == 4L) {
                val pts = approx.toArray()
                val area = abs(Imgproc.contourArea(approx))
                if (area > bestArea && Imgproc.isContourConvex(MatOfPoint(*pts))) { bestArea = area; best = pts }
            }
            c2.release(); approx.release(); c.release()
        }
        rgba.release(); gray.release(); edges.release()
        val b = best ?: return fallback(src.width, src.height)
        return order(b.map { PointF((it.x / k).toFloat(), (it.y / k).toFloat()) })
    }

    /** Corrección de perspectiva: recorta el cuadrilátero y lo endereza. */
    fun warp(src: Bitmap, corners: List<PointF>): Bitmap {
        if (!ensureInit()) return src
        val o = order(corners)
        fun d(a: PointF, b: PointF) = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
        var w = max(d(o[0], o[1]), d(o[3], o[2]))
        var h = max(d(o[0], o[3]), d(o[1], o[2]))
        val m = max(w, h)
        if (m > 3000) { w *= 3000 / m; h *= 3000 / m }   // memoria limitada
        val wi = max(2, w.roundToInt()); val hi = max(2, h.roundToInt())
        val from = MatOfPoint2f(*o.map { Point(it.x.toDouble(), it.y.toDouble()) }.toTypedArray())
        val to = MatOfPoint2f(Point(0.0, 0.0), Point(wi - 1.0, 0.0), Point(wi - 1.0, hi - 1.0), Point(0.0, hi - 1.0))
        val tr = Imgproc.getPerspectiveTransform(from, to)
        val input = Mat(); Utils.bitmapToMat(src, input)
        val out = Mat()
        Imgproc.warpPerspective(input, out, tr, Size(wi.toDouble(), hi.toDouble()), Imgproc.INTER_LINEAR)
        val bmp = Bitmap.createBitmap(wi, hi, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(out, bmp)
        input.release(); out.release(); tr.release(); from.release(); to.release()
        return bmp
    }

    fun enhance(src: Bitmap, f: PageFilter): Bitmap {
        if (f == PageFilter.ORIGINAL || !ensureInit()) return src
        val rgba = Mat(); Utils.bitmapToMat(src, rgba)
        val gray = Mat(); Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        val out = Mat()
        if (f == PageFilter.ENHANCED) {
            Imgproc.createCLAHE(2.0, Size(8.0, 8.0)).apply(gray, out)
        } else {
            Imgproc.adaptiveThreshold(gray, out, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, 31, 15.0)
        }
        val res = Mat(); Imgproc.cvtColor(out, res, Imgproc.COLOR_GRAY2RGBA)
        val bmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(res, bmp)
        rgba.release(); gray.release(); out.release(); res.release()
        return bmp
    }
}
