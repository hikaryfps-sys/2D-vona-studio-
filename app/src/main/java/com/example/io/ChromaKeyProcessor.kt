package com.example.io

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/**
 * Chroma-key processor for #00FF00 green-screen PNGs and AI-decomposed puppet parts.
 * Always preserves the exact image dimensions (width x height) without cropping.
 */
object ChromaKeyProcessor {

    /**
     * Checks whether the bitmap has a green-screen background (#00FF00) at its borders/corners.
     * If it already uses alpha transparency without green screen, returns an ARGB_8888 copy untouched.
     */
    fun removeGreenScreenIfPresent(source: Bitmap): Bitmap {
        val argb = ensureArgb8888(source)
        val w = argb.width
        val h = argb.height
        if (w <= 0 || h <= 0) return argb

        val samplePoints = listOf(
            0 to 0,
            (w - 1) to 0,
            0 to (h - 1),
            (w - 1) to (h - 1),
            (w / 2) to 0,
            (w / 2) to (h - 1),
            0 to (h / 2),
            (w - 1) to (h / 2)
        )
        var greenCornerHits = 0
        for ((sx, sy) in samplePoints) {
            val px = argb.getPixel(sx, sy)
            val a = (px ushr 24) and 0xFF
            if (a < 20) continue
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            if (g >= 140 && (g - max(r, b)) >= 45) {
                greenCornerHits++
            }
        }
        return if (greenCornerHits >= 2) removeGreenScreen(argb) else argb
    }

    /**
     * Removes #00FF00 green screen with smooth edge feathering and green spill suppression,
     * keeping the exact original width & height (no cropping).
     */
    fun removeGreenScreen(source: Bitmap): Bitmap {
        val argb = ensureArgb8888(source)
        val w = argb.width
        val h = argb.height
        if (w <= 0 || h <= 0) return argb

        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)

        for (i in pixels.indices) {
            val px = pixels[i]
            val origAlpha = (px ushr 24) and 0xFF
            if (origAlpha == 0) continue

            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF

            val maxRB = max(r, b)
            val greenDominance = g - maxRB

            // Strong #00FF00 chroma green -> fully transparent
            if (g >= 110 && greenDominance >= 62) {
                pixels[i] = 0x00000000
            } else if (g >= 80 && greenDominance >= 24) {
                // Smooth edge transition + despill to eliminate green fringe
                val t = ((62 - greenDominance) / 38f).coerceIn(0f, 1f)
                val newAlpha = min(origAlpha, (t * 255f).toInt().coerceIn(0, 255))
                val despilledG = min(g, maxRB + 6).coerceIn(0, 255)
                pixels[i] = (newAlpha shl 24) or (r shl 16) or (despilledG shl 8) or b
            }
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun ensureArgb8888(source: Bitmap): Bitmap {
        return if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
    }
}
