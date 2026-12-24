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

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StickerBackgroundRemoverTest {
    private val side = 96
    private val random = Random(7)

    private fun rgb(r: Int, g: Int, b: Int): Int {
        fun noisy(c: Int) = (c + random.nextInt(-6, 7)).coerceIn(0, 255)
        return (0xFF shl 24) or (noisy(r) shl 16) or (noisy(g) shl 8) or noisy(b)
    }

    /** Vertical grey-blue gradient with noise, far wider than any fixed colour tolerance. */
    private fun background(y: Int) = rgb(120 + y, 140 + y, 160 + y)

    private fun scene(subject: (Int, Int) -> Int?) = IntArray(side * side) { i ->
        subject(i % side, i / side) ?: background(i / side)
    }

    private fun IntArray.alphaAt(x: Int, y: Int) = this[y * side + x] ushr 24

    @Test
    fun `removes a noisy gradient background and keeps the subject`() {
        val pixels = scene { x, y -> if (x in 30..65 && y in 30..65) rgb(200, 40, 30) else null }
        assertTrue(StickerBackgroundRemover.remove(pixels, side, side))
        for ((x, y) in listOf(2 to 2, 93 to 2, 2 to 93, 93 to 93, 48 to 15, 48 to 80)) {
            assertEquals(0, pixels.alphaAt(x, y), "background at $x,$y")
        }
        for ((x, y) in listOf(48 to 48, 34 to 34, 61 to 61)) {
            assertEquals(255, pixels.alphaAt(x, y), "subject at $x,$y")
        }
    }

    @Test
    fun `keeps a subject that touches the bottom edge`() {
        val pixels = scene { x, y -> if (x in 30..65 && y >= 30) rgb(200, 40, 30) else null }
        assertTrue(StickerBackgroundRemover.remove(pixels, side, side))
        assertEquals(255, pixels.alphaAt(48, 94))
        assertEquals(0, pixels.alphaAt(5, 94))
    }

    @Test
    fun `background coloured patch inside the subject stays until it is marked`() {
        fun ring() = scene { x, y ->
            if (x in 20..75 && y in 20..75 && !(x in 40..55 && y in 40..55)) rgb(200, 40, 30) else null
        }
        val kept = ring()
        assertTrue(StickerBackgroundRemover.remove(kept, side, side))
        assertEquals(255, kept.alphaAt(48, 48))

        val erased = ring()
        val marks = ByteArray(side * side)
        marks[48 * side + 48] = StickerBackgroundRemover.MARK_ERASE
        assertTrue(StickerBackgroundRemover.remove(erased, side, side, marks))
        assertEquals(0, erased.alphaAt(48, 48))
        assertEquals(255, erased.alphaAt(30, 48))
    }

    @Test
    fun `keep mark brings back a small separate part`() {
        fun image() = scene { x, y ->
            if ((x in 25..60 && y in 35..70) || (x in 75..80 && y in 15..20)) rgb(200, 40, 30) else null
        }
        val auto = image()
        StickerBackgroundRemover.remove(auto, side, side)
        assertEquals(0, auto.alphaAt(77, 17))

        val marked = image()
        val marks = ByteArray(side * side)
        marks[17 * side + 77] = StickerBackgroundRemover.MARK_KEEP
        StickerBackgroundRemover.remove(marked, side, side, marks)
        assertEquals(255, marked.alphaAt(77, 17))
    }

    @Test
    fun `leaves the image untouched when there is no subject`() {
        val pixels = IntArray(side * side) { 0xFFFFFFFF.toInt() }
        assertFalse(StickerBackgroundRemover.remove(pixels, side, side))
        assertTrue(pixels.all { it == 0xFFFFFFFF.toInt() })
    }
}
