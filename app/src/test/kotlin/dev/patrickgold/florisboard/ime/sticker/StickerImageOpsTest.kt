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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StickerImageOpsTest {
    @Test
    fun `sample size downsamples large images to the editing limit`() {
        assertEquals(1, StickerImageOps.sampleSize(1024, 768))
        assertEquals(2, StickerImageOps.sampleSize(1025, 600))
        assertEquals(2, StickerImageOps.sampleSize(2048, 1536))
        assertEquals(4, StickerImageOps.sampleSize(4096, 3000))
    }

    @Test
    fun `fit size shrinks the longer side to the sticker limit`() {
        assertTrue(StickerImageOps.fitSize(2048, 1024, 512).contentEquals(intArrayOf(512, 256)))
        assertTrue(StickerImageOps.fitSize(300, 1024, 512).contentEquals(intArrayOf(150, 512)))
        assertTrue(StickerImageOps.fitSize(300, 400, 512).contentEquals(intArrayOf(300, 400)))
    }

    @Test
    fun `square layout fits the sticker and centres it on the square canvas`() {
        assertTrue(StickerImageOps.squareLayout(2048, 1024, 512).contentEquals(intArrayOf(512, 256, 0, 128)))
        assertTrue(StickerImageOps.squareLayout(300, 400, 512).contentEquals(intArrayOf(384, 512, 64, 0)))
    }

    @Test
    fun `crop bounds map normalized rect and clamp to the image`() {
        assertTrue(StickerImageOps.cropBounds(0f, 0f, 1f, 1f, 200, 100).contentEquals(intArrayOf(0, 0, 200, 100)))
        assertTrue(StickerImageOps.cropBounds(0.25f, 0.5f, 0.75f, 1f, 200, 100).contentEquals(intArrayOf(50, 50, 150, 100)))
        assertTrue(StickerImageOps.cropBounds(-1f, -1f, 2f, 2f, 200, 100).contentEquals(intArrayOf(0, 0, 200, 100)))
    }

    @Test
    fun `stroke marks a connected line and ignores points outside the image`() {
        val marks = ByteArray(40 * 20)
        StickerImageOps.markStroke(marks, 40, 20, listOf(5f to 10f, 60f to 10f), 2f, 1)
        assertTrue((5 until 40).all { marks[10 * 40 + it] == 1.toByte() })
        assertEquals(0, marks[10 * 40])
        assertEquals(0, marks[14 * 40 + 20])
    }

    @Test
    fun `visible bounds cover only non transparent pixels`() {
        val pixels = IntArray(10 * 10)
        assertEquals(null, StickerImageOps.visibleBounds(pixels, 10, 10))
        pixels[3 * 10 + 2] = 0x01000000
        pixels[6 * 10 + 7] = -1
        assertTrue(StickerImageOps.visibleBounds(pixels, 10, 10).contentEquals(intArrayOf(2, 3, 8, 7)))
    }
}
