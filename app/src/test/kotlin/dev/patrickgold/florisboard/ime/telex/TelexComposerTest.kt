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

import kotlin.test.Test
import kotlin.test.assertEquals

class TelexComposerTest {
    private fun type(composer: TelexComposer, word: String): String {
        var text = ""
        word.forEach { ch ->
            val (rm, out) = composer.getActions(text, ch.toString())
            text = text.dropLast(rm) + out
        }
        return text
    }

    @Test
    fun lateMarkCanBeCancelledBeforeTypingMore() {
        assertEquals("Hâp", type(TelexComposer(), "Hapa"))
        assertEquals("Hapa", type(TelexComposer(), "Hapaa"))
        assertEquals("Hapas", type(TelexComposer(), "Hapaas"))
        assertEquals("Hấp", type(TelexComposer(), "Hapas"))
        assertEquals("Dât", type(TelexComposer(), "Data"))
        assertEquals("Data", type(TelexComposer(), "Dataa"))
    }

    @Test
    fun cancelToneOnExistingText() {
        assertEquals(1 to "Or", TelexComposer().getActions("Ỏ", "r"))
    }

    @Test
    fun repeatedToneTypesOneLiteralKey() {
        assertEquals("Ỏ", type(TelexComposer(), "Or"))
        assertEquals("Or", type(TelexComposer(), "Orr"))
        assertEquals("Ors", type(TelexComposer(), "Orrs"))
    }

    @Test
    fun moreAcceptsMarksAndRepeatedKeyUndoesThem() {
        assertEquals("mỏe", type(TelexComposer(), "more"))
        assertEquals("more", type(TelexComposer(), "morre"))
    }
    @Test
    fun moeAcceptsToneBeforeOrAfterE() {
        assertEquals("Mọe", type(TelexComposer(), "Moej"))
        assertEquals("Mọe", type(TelexComposer(), "Moje"))
        assertEquals("Moej", type(TelexComposer(), "Moejj"))
    }

    @Test
    fun initialZDoesNotClearTone() {
        assertEquals("zị", type(TelexComposer(), "zij"))
        assertEquals("Zì", type(TelexComposer(), "Zif"))
        assertEquals("zi", type(TelexComposer(), "zijz"))
        assertEquals("zij", type(TelexComposer(), "zijj"))
    }

    @Test
    fun typingBuildsWord() {
        assertEquals("tiếng", type(TelexComposer(), "tieengs"))
    }

    @Test
    fun toneMovesWithCoda() {
        assertEquals("hoàn", type(TelexComposer(), "hoafn"))
    }

    @Test
    fun spaceResetsState() {
        val composer = TelexComposer()
        assertEquals("hòa", type(composer, "hoaf"))
        assertEquals(" ", composer.getActions("hòa", " ").second)
        assertEquals("tiếng", type(composer, "tieengs"))
    }
}
