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

package dev.patrickgold.florisboard.ime.nboard

/** How far from the centre of [key] the finger landed, in key widths and key heights. */
data class KeyTouch(val key: Char, val dx: Float, val dy: Float)

/** The last few letter touches, for auto-correction. Only kept in memory, and only used on the main thread. */
object KeyTouches {
    private const val MAX = 16
    private val touches = ArrayDeque<KeyTouch>()

    val recent: List<KeyTouch> get() = touches.toList()

    fun add(touch: KeyTouch) {
        if (touches.size == MAX) touches.removeFirst()
        touches.addLast(touch)
    }
}
