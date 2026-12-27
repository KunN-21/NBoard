/*
 * Copyright (C) 2021-2025 The FlorisBoard Contributors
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

import dev.patrickgold.florisboard.ime.keyboard.Key
import dev.patrickgold.florisboard.ime.keyboard.Keyboard
import dev.patrickgold.florisboard.ime.keyboard.KeyboardMode
import dev.patrickgold.florisboard.ime.popup.PopupMapping
import kotlin.math.abs

class TextKeyboard(
    val arrangement: Array<Array<TextKey>>,
    override val mode: KeyboardMode,
    val extendedPopupMapping: PopupMapping?,
    val extendedPopupMappingDefault: PopupMapping?,
) : Keyboard() {
    val rowCount: Int
        get() = arrangement.size

    val keyCount: Int
        get() = arrangement.sumOf { it.size }

    internal var gapStart = 0f
        private set
    internal var gapEnd = 0f
        private set

    // Keep one logical Space for long presses and swipes, even when drawn in two halves.
    internal fun adaptRows(width: Float, gap: Float, sideScale: Float) {
        gapStart = (width - gap) / 2f
        gapEnd = gapStart + gap
        growSpaceRow()
        for (row in arrangement) {
            val space = row.singleOrNull { it.flayGrow > 0f }
            if (space == null && gap == 0f) continue
            // Slightly right of the middle, so a key in the center (g, v) goes to the left hand.
            val seam = if (space != null) width / 2f else row.asSequence()
                .filter { it.flayWidthFactor > 0f && it.touchBounds.right < width }
                .minByOrNull { abs(it.touchBounds.right - width * 0.51f) }?.touchBounds?.right ?: continue
            fun project(x: Float): Float = when {
                space != null && x < seam -> x * sideScale
                space != null -> width - (width - x) * sideScale
                x <= seam -> x * gapStart / seam
                else -> width - (width - x) * gapStart / (width - seam)
            }
            for (key in row) {
                if (key.flayWidthFactor <= 0f) continue
                val touch = key.touchBounds
                val visible = key.visibleBounds
                val leftInset = visible.left - touch.left
                val rightInset = touch.right - visible.right
                touch.left = if (space == null && touch.left == seam) gapEnd else project(touch.left)
                touch.right = project(touch.right)
                visible.left = touch.left + leftInset * sideScale
                visible.right = touch.right - rightInset * sideScale
            }
        }
    }

    /** The row with Space gets taller and the rows above give up the height, so the keyboard keeps its size. */
    private fun growSpaceRow() {
        val spaceRow = arrangement.lastOrNull()?.takeIf { row -> row.any { it.flayGrow > 0f } } ?: return
        val space = spaceRow.first { it.flayGrow > 0f }
        val oldTop = space.touchBounds.top
        if (oldTop <= 0f) return
        val rowHeight = arrangement.first().first { it.flayWidthFactor > 0f }.touchBounds.height
        val newTop = oldTop - rowHeight * 0.15f
        val scale = newTop / oldTop
        for (key in keys()) {
            if (key.flayWidthFactor <= 0f) continue
            for (bounds in listOf(key.touchBounds, key.visibleBounds)) {
                if (key in spaceRow) {
                    bounds.top += newTop - oldTop
                } else {
                    bounds.top *= scale
                    bounds.bottom *= scale
                }
            }
        }
    }

    override fun getKeyForPos(pointerX: Float, pointerY: Float): TextKey? {
        if (pointerX > gapStart && pointerX < gapEnd) return null
        for (key in keys()) {
            if (key.touchBounds.contains(pointerX, pointerY)) {
                return key
            }
        }
        if (pointerY < 0.0f) return null
        // Rows do not always fill the whole height (e.g. symbols), so a tap in a gap goes to the nearest key.
        return keys().asSequence().filter { it.touchBounds.isNotEmpty() }.minByOrNull { key ->
            val dx = pointerX - pointerX.coerceIn(key.touchBounds.left, key.touchBounds.right)
            val dy = pointerY - pointerY.coerceIn(key.touchBounds.top, key.touchBounds.bottom)
            dx * dx + dy * dy
        }
    }

    override fun layout(
        keyboardWidth: Float,
        keyboardHeight: Float,
        desiredKey: Key,
        extendTouchBoundariesDownwards: Boolean,
    ) {
        gapStart = 0f
        gapEnd = 0f
        if (arrangement.isEmpty()) return

        val desiredTouchBounds = desiredKey.touchBounds
        val desiredVisibleBounds = desiredKey.visibleBounds
        if (desiredTouchBounds.isEmpty() || desiredVisibleBounds.isEmpty()) return
        if (keyboardWidth.isNaN() || keyboardHeight.isNaN()) return
        val rowMarginH = abs(desiredTouchBounds.width - desiredVisibleBounds.width)
        val rowMarginV = (keyboardHeight - desiredTouchBounds.height * rowCount.toFloat()) / (rowCount - 1).coerceAtLeast(1).toFloat()

        for ((r, row) in rows().withIndex()) {
            val posY = (desiredTouchBounds.height + rowMarginV) * r
            val availableWidth = (keyboardWidth - rowMarginH) / desiredTouchBounds.width
            var requestedWidth = 0.0f
            var shrinkSum = 0.0f
            var growSum = 0.0f
            for (key in row) {
                requestedWidth += key.flayWidthFactor
                shrinkSum += key.flayShrink
                growSum += key.flayGrow
            }
            if (requestedWidth <= availableWidth) {
                // Requested with is smaller or equal to the available with, so we can grow
                val additionalWidth = availableWidth - requestedWidth
                var posX = rowMarginH / 2.0f
                for ((k, key) in row.withIndex()) {
                    val keyWidth = desiredTouchBounds.width * when (growSum) {
                        0.0f -> when (k) {
                            0, row.size - 1 -> key.flayWidthFactor + additionalWidth / 2.0f
                            else -> key.flayWidthFactor
                        }
                        else -> key.flayWidthFactor + additionalWidth * (key.flayGrow / growSum)
                    }
                    key.touchBounds.apply {
                        left = posX
                        top = posY
                        right = posX + keyWidth
                        bottom = posY + desiredTouchBounds.height
                    }
                    key.visibleBounds.apply {
                        left = key.touchBounds.left + abs(desiredTouchBounds.left - desiredVisibleBounds.left) + when {
                            growSum == 0.0f && k == 0 -> ((additionalWidth / 2.0f) * desiredTouchBounds.width)
                            else -> 0.0f
                        }
                        top = key.touchBounds.top + abs(desiredTouchBounds.top - desiredVisibleBounds.top)
                        right = key.touchBounds.right - abs(desiredTouchBounds.right - desiredVisibleBounds.right) - when {
                            growSum == 0.0f && k == row.size - 1 -> ((additionalWidth / 2.0f) * desiredTouchBounds.width)
                            else -> 0.0f
                        }
                        bottom = key.touchBounds.bottom - abs(desiredTouchBounds.bottom - desiredVisibleBounds.bottom)
                    }
                    posX += keyWidth
                    // After-adjust touch bounds for the row margin
                    key.touchBounds.apply {
                        if (k == 0) {
                            left = 0.0f
                        } else if (k == row.size - 1) {
                            right = keyboardWidth
                        }
                        if (extendTouchBoundariesDownwards && r + 1 == arrangement.size) {
                            bottom += height
                        }
                    }
                }
            } else {
                // Requested size too big, must shrink.
                val clippingWidth = requestedWidth - availableWidth
                var posX = rowMarginH / 2.0f
                for ((k, key) in row.withIndex()) {
                    val keyWidth = desiredTouchBounds.width * if (key.flayShrink == 0.0f) {
                        key.flayWidthFactor
                    } else {
                        key.flayWidthFactor - clippingWidth * (key.flayShrink / shrinkSum)
                    }
                    key.touchBounds.apply {
                        left = posX
                        top = posY
                        right = posX + keyWidth
                        bottom = posY + desiredTouchBounds.height
                    }
                    key.visibleBounds.apply {
                        left = key.touchBounds.left + abs(desiredTouchBounds.left - desiredVisibleBounds.left)
                        top = key.touchBounds.top + abs(desiredTouchBounds.top - desiredVisibleBounds.top)
                        right = key.touchBounds.right - abs(desiredTouchBounds.right - desiredVisibleBounds.right)
                        bottom = key.touchBounds.bottom - abs(desiredTouchBounds.bottom - desiredVisibleBounds.bottom)
                    }
                    posX += keyWidth
                    // After-adjust touch bounds for the row margin
                    key.touchBounds.apply {
                        if (k == 0) {
                            left = 0.0f
                        } else if (k == row.size - 1) {
                            right = keyboardWidth
                        }
                        if (extendTouchBoundariesDownwards && r + 1 == arrangement.size) {
                            bottom += height
                        }
                    }
                }
            }
        }
    }

    override fun keys(): Iterator<TextKey> {
        return TextKeyboardIterator(arrangement)
    }

    fun rows(): Iterator<Array<TextKey>> {
        return arrangement.iterator()
    }

    class TextKeyboardIterator internal constructor(
        private val arrangement: Array<Array<TextKey>>
    ) : Iterator<TextKey> {
        private var rowIndex: Int = 0
        private var keyIndex: Int = 0

        override fun hasNext(): Boolean {
            return rowIndex < arrangement.size && keyIndex < arrangement[rowIndex].size
        }

        override fun next(): TextKey {
            val next = arrangement[rowIndex][keyIndex]
            if (keyIndex + 1 == arrangement[rowIndex].size) {
                rowIndex++
                keyIndex = 0
            } else {
                keyIndex++
            }
            return next
        }
    }
}
