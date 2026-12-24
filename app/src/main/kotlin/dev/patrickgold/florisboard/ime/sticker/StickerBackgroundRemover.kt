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

import kotlin.math.abs
import kotlin.math.exp

/**
 * Background eraser for the sticker editor, without any ML model. A first guess comes from how strong
 * an edge separates each pixel from the image frame. Weighted by that, it learns colour histograms for
 * subject and background, then smooths the per-pixel decision along image edges with a guided filter.
 * Do not feed the result back in: on real photos that made early mistakes spread.
 *
 * shortcut: colour only, so a subject in the same colours as its background needs the brush marks;
 * upgrade to a segmentation model if that is not good enough.
 */
object StickerBackgroundRemover {
    const val MARK_ERASE: Byte = 1
    const val MARK_KEEP: Byte = 2

    private const val BINS = 16
    private const val MIN_SUBJECT_SHARE = 0.005f
    private const val MIN_PART_SHARE = 0.05f

    /**
     * Makes the background of [pixels] (ARGB) transparent in place. [marks] optionally holds one
     * MARK_* hint per pixel. Returns false and leaves [pixels] alone if no subject was found.
     */
    fun remove(pixels: IntArray, width: Int, height: Int, marks: ByteArray? = null): Boolean {
        val count = width * height
        if (count == 0) return false
        val fixed = FloatArray(count) { i ->
            when {
                pixels[i] ushr 24 < 128 || marks?.get(i) == MARK_ERASE -> 0f
                marks?.get(i) == MARK_KEEP -> 1f
                else -> Float.NaN
            }
        }
        val prob = classify(pixels, fixed, marks, width, height)
        val mask = BooleanArray(count) { prob[it] > 0.5f }
        cleanUp(mask, marks, width, height)
        if (mask.count { it } < count * MIN_SUBJECT_SHARE) return false
        feather(pixels, mask, width, height)
        return true
    }

    private fun classify(pixels: IntArray, fixed: FloatArray, marks: ByteArray?, width: Int, height: Int): FloatArray {
        val count = width * height
        val band = maxOf(1, minOf(width, height) / 25)
        val radius = maxOf(2, maxOf(width, height) / 60)
        val prior = frameBarrier(pixels, width, height)
        val subject = FloatArray(count)
        val background = FloatArray(count)
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            if (x < band || y < band || x >= width - band) {
                background[i] = 1f
            } else if (y < height - band) {
                // Portraits usually run out of the bottom edge, so that edge counts as neither.
                val dx = (x + 0.5f) / width - 0.5f
                val dy = (y + 0.5f) / height - 0.5f
                val centre = exp(-(dx * dx + dy * dy) * 5f)
                prior[i] = (prior[i] * (0.7f + 0.3f * centre)).coerceIn(0.3f, 0.7f)
                subject[i] = prior[i] * centre
            }
            if (subject[i] == 0f) prior[i] = (prior[i] * 0.5f).coerceIn(0.3f, 0.7f)
        }
        val subjectHist = histogram(pixels, fixed, subject, marks, MARK_KEEP)
        val backgroundHist = histogram(pixels, fixed, background, marks, MARK_ERASE)
        val raw = FloatArray(count) { i ->
            if (!fixed[i].isNaN()) return@FloatArray fixed[i]
            val bin = binOf(pixels[i])
            val s = (subjectHist[bin] + 1e-5f) * prior[i]
            s / (s + (backgroundHist[bin] + 1e-5f) * (1f - prior[i]))
        }
        val smooth = guidedFilter(guideFor(pixels, subject, background), raw, width, height, radius, 1e-3f)
        return FloatArray(count) { if (fixed[it].isNaN()) smooth[it] else fixed[it] }
    }

    /**
     * Minimum barrier distance to the left, top and right image edge, scaled to 0..1: the smallest colour
     * range that any path from the frame must cross. Even backdrops stay near 0, also with a gradient
     * light, while everything behind a clear outline gets a high value.
     */
    private fun frameBarrier(pixels: IntArray, width: Int, height: Int): FloatArray {
        val total = FloatArray(pixels.size)
        for (c in 0..2) {
            val value = boxMean(FloatArray(pixels.size) { channel(pixels[it], c) }, width, height, 1)
            val high = value.copyOf()
            val low = value.copyOf()
            val cost = FloatArray(pixels.size) { i ->
                val x = i % width
                if (x == 0 || x == width - 1 || i < width) 0f else Float.MAX_VALUE
            }
            fun relax(i: Int, from: Int) {
                if (cost[from] == Float.MAX_VALUE) return
                val h = maxOf(high[from], value[i])
                val l = minOf(low[from], value[i])
                if (h - l < cost[i]) {
                    cost[i] = h - l
                    high[i] = h
                    low[i] = l
                }
            }
            repeat(3) {
                for (i in pixels.indices) {
                    if (i % width > 0) relax(i, i - 1)
                    if (i >= width) relax(i, i - width)
                }
                for (i in pixels.indices.reversed()) {
                    if (i % width < width - 1) relax(i, i + 1)
                    if (i < pixels.size - width) relax(i, i + width)
                }
            }
            for (i in total.indices) total[i] += cost[i]
        }
        val sorted = total.sortedArray()
        val top = sorted[(sorted.size * 95L / 100).toInt()].coerceAtLeast(0.05f)
        for (i in total.indices) total[i] = (total[i] / top).coerceIn(0f, 1f)
        return total
    }

    private fun binOf(color: Int) =
        ((color shr 20 and 0xF) * BINS + (color shr 12 and 0xF)) * BINS + (color shr 4 and 0xF)

    /** Normalized, blurred colour histogram; pixels the user marked count as a quarter of the total. */
    private fun histogram(
        pixels: IntArray, fixed: FloatArray, weights: FloatArray, marks: ByteArray?, mark: Byte,
    ): FloatArray {
        val hist = FloatArray(BINS * BINS * BINS)
        val marked = FloatArray(hist.size)
        for (i in weights.indices) {
            if (marks?.get(i) == mark) {
                marked[binOf(pixels[i])] += 1f
            } else if (fixed[i].isNaN()) {
                hist[binOf(pixels[i])] += weights[i]
            }
        }
        val total = hist.sum()
        val markedTotal = marked.sum()
        for (b in hist.indices) {
            val own = if (total > 0f) hist[b] / total else 0f
            hist[b] = if (markedTotal > 0f) own * 0.75f + marked[b] / markedTotal * 0.25f else own
        }
        val source = FloatArray(hist.size)
        for (stride in intArrayOf(1, BINS, BINS * BINS)) {
            hist.copyInto(source)
            for (b in hist.indices) {
                val pos = b / stride % BINS
                val before = if (pos > 0) source[b - stride] else source[b]
                val after = if (pos < BINS - 1) source[b + stride] else source[b]
                hist[b] = (before + 2f * source[b] + after) / 4f
            }
        }
        return hist
    }

    /** Projects colours on the axis that separates the mean subject from the mean background colour. */
    private fun guideFor(pixels: IntArray, subject: FloatArray, background: FloatArray): FloatArray {
        val axis = FloatArray(3)
        val subjectTotal = subject.sum().coerceAtLeast(1e-3f)
        val backgroundTotal = background.sum().coerceAtLeast(1e-3f)
        for (i in pixels.indices) {
            val weight = subject[i] / subjectTotal - background[i] / backgroundTotal
            for (c in 0..2) axis[c] += channel(pixels[i], c) * weight
        }
        // A little luminance keeps the guide useful when both mean colours are nearly the same.
        for (c in 0..2) axis[c] += if (axis.sum() < 0f) -0.1f else 0.1f
        val norm = axis.sumOf { abs(it).toDouble() }.toFloat().coerceAtLeast(1e-3f)
        return FloatArray(pixels.size) { i ->
            (channel(pixels[i], 0) * axis[0] + channel(pixels[i], 1) * axis[1] + channel(pixels[i], 2) * axis[2]) / norm
        }
    }

    private fun channel(color: Int, index: Int): Float = (color shr (16 - 8 * index) and 0xFF) / 255f

    private fun guidedFilter(
        guide: FloatArray, input: FloatArray, width: Int, height: Int, radius: Int, eps: Float,
    ): FloatArray {
        fun mean(values: FloatArray) = boxMean(values, width, height, radius)
        val meanGuide = mean(guide)
        val meanInput = mean(input)
        val corrGuide = mean(FloatArray(guide.size) { guide[it] * guide[it] })
        val corrBoth = mean(FloatArray(guide.size) { guide[it] * input[it] })
        val a = FloatArray(guide.size) { i ->
            (corrBoth[i] - meanGuide[i] * meanInput[i]) / (corrGuide[i] - meanGuide[i] * meanGuide[i] + eps)
        }
        val b = mean(FloatArray(guide.size) { meanInput[it] - a[it] * meanGuide[it] })
        val meanA = mean(a)
        return FloatArray(guide.size) { meanA[it] * guide[it] + b[it] }
    }

    private fun boxMean(values: FloatArray, width: Int, height: Int, radius: Int): FloatArray {
        val rows = FloatArray(values.size)
        val result = FloatArray(values.size)
        blurLines(values, rows, width, height, 1, width, radius)
        blurLines(rows, result, height, width, width, 1, radius)
        return result
    }

    private fun blurLines(
        input: FloatArray, output: FloatArray, length: Int, lines: Int, step: Int, lineStep: Int, radius: Int,
    ) {
        for (line in 0 until lines) {
            val start = line * lineStep
            var sum = 0.0
            var n = 0
            for (k in 0 until minOf(radius, length)) {
                sum += input[start + k * step]
                n++
            }
            for (k in 0 until length) {
                if (k + radius < length) {
                    sum += input[start + (k + radius) * step]
                    n++
                }
                if (k - radius - 1 >= 0) {
                    sum -= input[start + (k - radius - 1) * step]
                    n--
                }
                output[start + k * step] = (sum / n).toFloat()
            }
        }
    }

    /** Drops specks and fills enclosed holes, except where the user marked them. */
    private fun cleanUp(mask: BooleanArray, marks: ByteArray?, width: Int, height: Int) {
        val label = IntArray(mask.size) { -1 }
        val queue = IntArray(mask.size)
        val sizes = mutableListOf<Int>()
        val touchesFrame = mutableListOf<Boolean>()
        val marked = mutableListOf<Boolean>()
        for (first in mask.indices) {
            if (label[first] >= 0) continue
            val id = sizes.size
            val isSubject = mask[first]
            val ownMark = if (isSubject) MARK_KEEP else MARK_ERASE
            var head = 0
            var tail = 0
            var frame = false
            var hasMark = false
            queue[tail++] = first
            label[first] = id
            while (head < tail) {
                val i = queue[head++]
                val x = i % width
                val y = i / width
                if (x == 0 || y == 0 || x == width - 1 || y == height - 1) frame = true
                if (marks?.get(i) == ownMark) hasMark = true
                fun visit(next: Int) {
                    if (label[next] < 0 && mask[next] == isSubject) {
                        label[next] = id
                        queue[tail++] = next
                    }
                }
                if (x > 0) visit(i - 1)
                if (x < width - 1) visit(i + 1)
                if (y > 0) visit(i - width)
                if (y < height - 1) visit(i + width)
            }
            sizes += tail
            touchesFrame += frame
            marked += hasMark
        }
        val largest = mask.indices.maxOfOrNull { if (mask[it]) sizes[label[it]] else 0 } ?: 0
        for (i in mask.indices) {
            val id = label[i]
            mask[i] = if (mask[i]) {
                marked[id] || sizes[id] >= largest * MIN_PART_SHARE
            } else {
                !marked[id] && !touchesFrame[id]
            }
        }
    }

    /** Writes a soft alpha edge and replaces the background tint in edge pixels by subject colour. */
    private fun feather(pixels: IntArray, mask: BooleanArray, width: Int, height: Int) {
        val solid = FloatArray(mask.size) { if (mask[it]) 1f else 0f }
        val soft = boxMean(solid, width, height, 1)
        // Only fully covered pixels are free of background tint.
        val pure = FloatArray(mask.size) { if (soft[it] > 0.999f) 1f else 0f }
        val pureShare = boxMean(pure, width, height, 3)
        val tint = Array(3) { c ->
            boxMean(FloatArray(mask.size) { pure[it] * channel(pixels[it], c) }, width, height, 3)
        }
        for (i in pixels.indices) {
            // Pulls the edge in by about half a pixel, which is where the halo sits.
            val alpha = ((soft[i] - 0.4f) / 0.6f).coerceIn(0f, 1f)
            val old = pixels[i]
            val rgb = if (alpha < 1f && pureShare[i] > 0.01f) {
                (0..2).fold(0) { acc, c ->
                    (acc shl 8) or (tint[c][i] / pureShare[i] * 255f + 0.5f).toInt().coerceIn(0, 255)
                }
            } else {
                old and 0xFFFFFF
            }
            pixels[i] = (minOf(old ushr 24, (alpha * 255f + 0.5f).toInt()) shl 24) or rgb
        }
    }
}
