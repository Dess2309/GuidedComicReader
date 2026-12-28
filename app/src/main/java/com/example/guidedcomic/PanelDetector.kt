package com.example.guidedcomic

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File
import kotlin.math.abs

object PanelDetector {

    fun detectPanels(imageFile: File): List<ComicPanel> {
        val options = BitmapFactory.Options().apply {
            inSampleSize = 4
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath, options)
            ?: return listOf(ComicPanel(0f, 0f, 1f, 1f))

        return try {
            val width = bitmap.width
            val height = bitmap.height
            val bgColor = estimateBackgroundColor(bitmap)

            val rawRects = mutableListOf<RectInt>()
            splitRegion(bitmap, RectInt(0, 0, width, height), bgColor, rawRects, depth = 0)

            val validRects = rawRects.filter { r ->
                r.width > width * 0.14f && r.height > height * 0.10f
            }

            if (validRects.isEmpty()) {
                listOf(ComicPanel(0f, 0f, 1f, 1f))
            } else {
                validRects.sortedWith(
                    compareBy<RectInt> { (it.top / (height * 0.15f)).toInt() }
                        .thenBy { it.left }
                ).map { r ->
                    val padX = (r.width * 0.02f) / width
                    val padY = (r.height * 0.02f) / height
                    val nx = (r.left.toFloat() / width - padX).coerceAtLeast(0f)
                    val ny = (r.top.toFloat() / height - padY).coerceAtLeast(0f)
                    val nw = (r.width.toFloat() / width + padX * 2).coerceAtMost(1f - nx)
                    val nh = (r.height.toFloat() / height + padY * 2).coerceAtMost(1f - ny)
                    ComicPanel(nx, ny, nw, nh)
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private data class RectInt(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left
        val height get() = bottom - top
    }

    private fun splitRegion(
        bitmap: Bitmap,
        region: RectInt,
        bgColor: Int,
        out: MutableList<RectInt>,
        depth: Int
    ) {
        val trimmed = trimWhitespace(bitmap, region, bgColor)
        if (trimmed.width < bitmap.width * 0.12f || trimmed.height < bitmap.height * 0.08f) {
            return
        }
        if (depth >= 4) {
            out.add(trimmed)
            return
        }

        val hSplit = findHorizontalGutter(bitmap, trimmed, bgColor)
        if (hSplit != null) {
            splitRegion(bitmap, RectInt(trimmed.left, trimmed.top, trimmed.right, hSplit.first), bgColor, out, depth + 1)
            splitRegion(bitmap, RectInt(trimmed.left, hSplit.second, trimmed.right, trimmed.bottom), bgColor, out, depth + 1)
            return
        }

        val vSplit = findVerticalGutter(bitmap, trimmed, bgColor)
        if (vSplit != null) {
            splitRegion(bitmap, RectInt(trimmed.left, trimmed.top, vSplit.first, trimmed.bottom), bgColor, out, depth + 1)
            splitRegion(bitmap, RectInt(vSplit.second, trimmed.top, trimmed.right, trimmed.bottom), bgColor, out, depth + 1)
            return
        }

        out.add(trimmed)
    }

    private fun trimWhitespace(bitmap: Bitmap, r: RectInt, bg: Int): RectInt {
        var top = r.top
        var bottom = r.bottom
        var left = r.left
        var right = r.right

        while (top < bottom - 1 && isRowEmpty(bitmap, top, left, right, bg)) top++
        while (bottom > top + 1 && isRowEmpty(bitmap, bottom - 1, left, right, bg)) bottom--
        while (left < right - 1 && isColEmpty(bitmap, left, top, bottom, bg)) left++
        while (right > left + 1 && isColEmpty(bitmap, right - 1, top, bottom, bg)) right--

        return RectInt(left, top, right, bottom)
    }

    private fun findHorizontalGutter(bitmap: Bitmap, r: RectInt, bg: Int): Pair<Int, Int>? {
        val minGutter = 4
        var y = r.top + (r.height * 0.12f).toInt()
        val endY = r.bottom - (r.height * 0.12f).toInt()
        while (y < endY) {
            if (isRowEmpty(bitmap, y, r.left, r.right, bg)) {
                val start = y
                while (y < endY && isRowEmpty(bitmap, y, r.left, r.right, bg)) y++
                if (y - start >= minGutter) return Pair(start, y)
            }
            y++
        }
        return null
    }

    private fun findVerticalGutter(bitmap: Bitmap, r: RectInt, bg: Int): Pair<Int, Int>? {
        val minGutter = 4
        var x = r.left + (r.width * 0.12f).toInt()
        val endX = r.right - (r.width * 0.12f).toInt()
        while (x < endX) {
            if (isColEmpty(bitmap, x, r.top, r.bottom, bg)) {
                val start = x
                while (x < endX && isColEmpty(bitmap, x, r.top, r.bottom, bg)) x++
                if (x - start >= minGutter) return Pair(start, x)
            }
            x++
        }
        return null
    }

    private fun isRowEmpty(bitmap: Bitmap, y: Int, left: Int, right: Int, bg: Int): Boolean {
        var nonBgCount = 0
        val width = right - left
        val maxAllowed = (width * 0.03f).toInt().coerceAtLeast(1)
        for (x in left until right step 2) {
            if (!isSimilar(bitmap.getPixel(x, y), bg)) {
                nonBgCount++
                if (nonBgCount > maxAllowed) return false
            }
        }
        return true
    }

    private fun isColEmpty(bitmap: Bitmap, x: Int, top: Int, bottom: Int, bg: Int): Boolean {
        var nonBgCount = 0
        val height = bottom - top
        val maxAllowed = (height * 0.03f).toInt().coerceAtLeast(1)
        for (y in top until bottom step 2) {
            if (!isSimilar(bitmap.getPixel(x, y), bg)) {
                nonBgCount++
                if (nonBgCount > maxAllowed) return false
            }
        }
        return true
    }

    private fun estimateBackgroundColor(bitmap: Bitmap): Int {
        val corners = listOf(
            bitmap.getPixel(2, 2),
            bitmap.getPixel(bitmap.width - 3, 2),
            bitmap.getPixel(2, bitmap.height - 3),
            bitmap.getPixel(bitmap.width - 3, bitmap.height - 3)
        )
        val avgLum = corners.map {
            0.299 * Color.red(it) + 0.587 * Color.green(it) + 0.114 * Color.blue(it)
        }.average()
        return if (avgLum > 128) Color.WHITE else Color.BLACK
    }

    private fun isSimilar(pixel: Int, target: Int, threshold: Int = 35): Boolean {
        return abs(Color.red(pixel) - Color.red(target)) < threshold &&
                abs(Color.green(pixel) - Color.green(target)) < threshold &&
                abs(Color.blue(pixel) - Color.blue(target)) < threshold
    }
}
