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
package dev.patrickgold.florisboard.ime.telex

import dev.patrickgold.florisboard.ime.nboard.AbbreviationCache
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TelexComposerAbbreviationTest {
    @AfterTest
    fun clearCache() {
        AbbreviationCache.map = emptyMap()
    }

    @Test
    fun `expands registered shortcut when a terminator is typed`() {
        AbbreviationCache.map = mapOf("nc" to "nice")
        val composer = TelexComposer()
        composer.getActions("", "n")
        composer.getActions("n", "c")
        assertEquals(2 to "nice ", composer.getActions("nc", " "))
    }

    @Test
    fun `expands a shortcut that contains a barred d`() {
        AbbreviationCache.map = mapOf("đc" to "được")
        val composer = TelexComposer()
        composer.getActions("", "d")
        composer.getActions("d", "d")
        composer.getActions("đ", "c")
        assertEquals(2 to "được ", composer.getActions("đc", " "))
    }

    @Test
    fun `expands before enter too`() {
        AbbreviationCache.map = mapOf("nc" to "nice")
        val composer = TelexComposer()
        composer.getActions("", "n")
        composer.getActions("n", "c")
        assertEquals(2 to "nice\n", composer.getActions("nc", "\n"))
    }

    @Test
    fun `keeps the typed word when there is no matching shortcut`() {
        AbbreviationCache.map = mapOf("zz" to "zebra")
        val composer = TelexComposer()
        composer.getActions("", "n")
        composer.getActions("n", "c")
        assertEquals(0 to " ", composer.getActions("nc", " "))
    }

    @Test
    fun `matches shortcut case-insensitively so caps do not leak`() {
        AbbreviationCache.map = mapOf("nc" to "nice")
        val composer = TelexComposer()
        composer.getActions("", "N")
        composer.getActions("N", "C")
        assertEquals(2 to "nice ", composer.getActions("NC", " "))
    }

    @Test
    fun `does not expand a word typed before the shortcut was registered`() {
        AbbreviationCache.map = emptyMap()
        val composer = TelexComposer()
        composer.getActions("", "n")
        composer.getActions("n", "c")
        AbbreviationCache.map = mapOf("nc" to "nice")
        composer.getActions("nc", "x")
        assertEquals(0 to " ", composer.getActions("ncx", " "))
    }
}
