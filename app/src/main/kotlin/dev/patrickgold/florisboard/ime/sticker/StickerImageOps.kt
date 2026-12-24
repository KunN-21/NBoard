/*
 * Copyright (C) 2026 The NBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package dev.patrickgold.florisboard.ime.sticker

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Pure Kotlin image math for the sticker editor, so the logic can be unit tested without Android.
 */
object StickerImageOps {
    const val EDIT_MAX_PX = 1024

    /** Zalo sends PNGs of 800 px or more on a side as photos, so stickers stay well below that. */
    const val STICKER_PX = 512

    /** Scales [width] x [height] proportionally so its longer side is at most [maxSide]. */
    fun fitSize(width: Int, height: Int, maxSide: Int): IntArray {
        val longest = maxOf(width, height)
        if (longest <= maxSide) return intArrayOf(width, height)
        val scale = maxSide.toFloat() / longest
        return intArrayOf(
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1),
        )
    }

    /** Scales [width] x [height] to fill a [side] square canvas: [scaledWidth, scaledHeight, x, y]. */
    fun squareLayout(width: Int, height: Int, side: Int): IntArray {
        val scale = side.toFloat() / maxOf(width, height)
        val dims = intArrayOf(
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1),
        )
        return intArrayOf(dims[0], dims[1], (side - dims[0]) / 2, (side - dims[1]) / 2)
    }

    /** Smallest power-of-two sample factor that keeps both decoded sides at or below [maxPx]. */
    fun sampleSize(width: Int, height: Int, maxPx: Int = EDIT_MAX_PX): Int {
        var sample = 1
        while (width / sample > maxPx || height / sample > maxPx) {
            sample *= 2
        }
        return sample
    }

    /** Maps a normalized crop rect to clamped pixel bounds [left, top, right, bottom], at least 1x1. */
    fun cropBounds(left: Float, top: Float, right: Float, bottom: Float, width: Int, height: Int): IntArray {
        val l = (left.coerceIn(0f, 1f) * width).roundToInt().coerceIn(0, width - 1)
        val t = (top.coerceIn(0f, 1f) * height).roundToInt().coerceIn(0, height - 1)
        val r = (right.coerceIn(0f, 1f) * width).roundToInt().coerceIn(l + 1, width)
        val b = (bottom.coerceIn(0f, 1f) * height).roundToInt().coerceIn(t + 1, height)
        return intArrayOf(l, t, r, b)
    }

    /** Sets [mark] on every pixel within [radius] of the polyline through [points]. */
    fun markStroke(
        marks: ByteArray, width: Int, height: Int, points: List<Pair<Float, Float>>, radius: Float, mark: Byte,
    ) {
        fun stamp(cx: Float, cy: Float) {
            for (y in (cy - radius).toInt().coerceAtLeast(0)..(cy + radius).toInt().coerceAtMost(height - 1)) {
                for (x in (cx - radius).toInt().coerceAtLeast(0)..(cx + radius).toInt().coerceAtMost(width - 1)) {
                    if (hypot(x - cx, y - cy) <= radius) marks[y * width + x] = mark
                }
            }
        }
        var last = points.firstOrNull() ?: return
        for (point in points) {
            val dx = point.first - last.first
            val dy = point.second - last.second
            val steps = ceil(hypot(dx, dy) / (radius / 2f).coerceAtLeast(1f)).toInt().coerceAtLeast(1)
            for (step in 1..steps) {
                stamp(last.first + dx * step / steps, last.second + dy * step / steps)
            }
            last = point
        }
    }

    /** Bounds [left, top, right, bottom] of the pixels that are not fully transparent, or null if none. */
    fun visibleBounds(pixels: IntArray, width: Int, height: Int): IntArray? {
        val bounds = intArrayOf(width, height, 0, 0)
        for (i in 0 until width * height) {
            if (pixels[i] ushr 24 == 0) continue
            val x = i % width
            val y = i / width
            bounds[0] = minOf(bounds[0], x)
            bounds[1] = minOf(bounds[1], y)
            bounds[2] = maxOf(bounds[2], x + 1)
            bounds[3] = maxOf(bounds[3], y + 1)
        }
        return bounds.takeIf { it[2] > it[0] }
    }
}
