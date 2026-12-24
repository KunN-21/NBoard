/*
 * Copyright (C) 2025 The NBoard Contributors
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

import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class StickerFileStorageTest {
    @Test
    fun `mime type maps to file extension`() {
        assertEquals("png", StickerFileStorage.extensionFor("image/png"))
        assertEquals("webp", StickerFileStorage.extensionFor("image/webp"))
        assertEquals("gif", StickerFileStorage.extensionFor("image/gif"))
        assertEquals("jpg", StickerFileStorage.extensionFor("image/jpeg"))
        assertEquals("jpg", StickerFileStorage.extensionFor("image/unknown"))
    }

    @Test
    fun `copy stops at the size limit`() {
        val target = File.createTempFile("sticker", null)
        try {
            val data = ByteArray(20_000) { it.toByte() }
            StickerFileStorage.copyLimited(data.inputStream(), target, maxBytes = 20_000)
            assertEquals(data.toList(), target.readBytes().toList())
            assertFailsWith<IOException> {
                StickerFileStorage.copyLimited(data.inputStream(), target, maxBytes = 19_999)
            }
        } finally {
            target.delete()
        }
    }

    @Test
    fun `file name starts with id`() {
        assertEquals("42.png", StickerFileStorage.fileNameFor(42, "image/png"))
        assertEquals("7.gif", StickerFileStorage.fileNameFor(7, "image/gif"))
    }
}
