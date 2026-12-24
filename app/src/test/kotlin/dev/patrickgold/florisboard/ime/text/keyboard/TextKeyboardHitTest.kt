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

package dev.patrickgold.florisboard.ime.text.keyboard

import dev.patrickgold.florisboard.ime.keyboard.KeyboardMode
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class TextKeyboardHitTest {
    private fun key(left: Float, top: Float) = TextKey(TextKeyData.UNSPECIFIED).also {
        it.touchBounds.left = left
        it.touchBounds.top = top
        it.touchBounds.right = left + 100f
        it.touchBounds.bottom = top + 100f
    }

    @Test
    fun tapInGapGoesToNearestKey() {
        val upper = key(0f, 0f)
        val lower = key(0f, 140f)
        val hidden = TextKey(TextKeyData.UNSPECIFIED)
        val keyboard = TextKeyboard(arrayOf(arrayOf(upper), arrayOf(lower, hidden)), KeyboardMode.SYMBOLS, null, null)
        assertSame(upper, keyboard.getKeyForPos(50f, 50f))
        assertSame(upper, keyboard.getKeyForPos(50f, 110f))
        assertSame(lower, keyboard.getKeyForPos(50f, 130f))
        assertNull(keyboard.getKeyForPos(50f, -5f))
    }
}
