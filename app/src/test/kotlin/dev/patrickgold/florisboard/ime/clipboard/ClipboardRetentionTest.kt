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

package dev.patrickgold.florisboard.ime.clipboard

import android.text.InputType
import dev.patrickgold.florisboard.ime.clipboard.provider.ClipboardItem
import dev.patrickgold.florisboard.ime.clipboard.provider.ItemType
import dev.patrickgold.florisboard.ime.editor.InputAttributes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClipboardRetentionTest {
    private fun item(ts: Long, pinned: Boolean = false) = ClipboardItem(
        type = ItemType.TEXT,
        text = "clip $ts",
        uri = null,
        creationTimestampMs = ts,
        isPinned = pinned,
        mimeTypes = listOf("text/plain"),
    )

    /** History as ClipboardManager builds it: newest first. */
    private fun history(items: List<ClipboardItem>) =
        ClipboardHistory(items.sortedByDescending { it.creationTimestampMs })

    @Test
    fun `keeps newest 500 unpinned`() {
        val items = (1L..501L).map { item(it) }
        val overdue = history(items).itemsOverLimit()

        assertEquals(1, overdue.size)
        assertEquals(1L, overdue.single().creationTimestampMs)
    }

    @Test
    fun `pinned never removed`() {
        val unpinned = (1L..600L).map { item(it) }
        val pinned = item(0L, pinned = true)
        val h = history(unpinned + pinned)
        val overdue = h.itemsOverLimit()

        assertEquals(100, overdue.size)
        assertFalse(overdue.any { it.isPinned })
        assertFalse(overdue.contains(pinned))
        assertEquals(listOf(pinned), h.pinned)
    }

    @Test
    fun `returns oldest first`() {
        val overdue = history((1L..503L).map { item(it) }).itemsOverLimit()
        assertEquals(listOf(1L, 2L, 3L), overdue.map { it.creationTimestampMs })
    }

    @Test
    fun `password editors block capture`() {
        assertTrue(InputAttributes.wrap(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD).isPassword)
        assertTrue(InputAttributes.wrap(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD).isPassword)
        assertTrue(InputAttributes.wrap(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD).isPassword)
        assertTrue(InputAttributes.wrap(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD).isPassword)
        assertFalse(InputAttributes.wrap(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL).isPassword)
    }
}
