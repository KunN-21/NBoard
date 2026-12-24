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

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StickerCommitTest {
    @Test
    fun `png accepted when editor declares png`() {
        assertTrue(canCommitSticker(arrayOf("image/png"), "image/png"))
    }

    @Test
    fun `png accepted when editor declares image wildcard`() {
        assertTrue(canCommitSticker(arrayOf("image/*"), "image/png"))
    }

    @Test
    fun `png rejected when editor only accepts text`() {
        assertFalse(canCommitSticker(arrayOf("text/plain"), "image/png"))
    }

    @Test
    fun `rejected when editor declares no mime types`() {
        assertFalse(canCommitSticker(emptyArray(), "image/png"))
    }
}
