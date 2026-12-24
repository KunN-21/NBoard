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

import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.nboard.AbbreviationCache
import dev.patrickgold.florisboard.ime.text.composing.Composer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
@SerialName("nboard-telex")
class TelexComposer : Composer {
    override val id = "nboard-telex"
    override val label = "Telex NBoard"
    override val toRead = 64

    @Transient private var engine = TelexEngine(ToneStyle.OLD)
    @Transient private var engineTone = ToneStyle.OLD
    @Transient private val raw = StringBuilder()
    @Transient private var lastOutput = ""

    override fun getActions(precedingText: String, toInsert: String): Pair<Int, String> {
        if (toInsert.length != 1 || !toInsert[0].isLetter()) {
            // The word just finished: expand a matching shortcut, keeping the terminator that ended it.
            val word = raw.toString()
            val committed = lastOutput
            val rm = committed.length
            reset()
            val expansion = AbbreviationCache.map.let { it[word.lowercase()] ?: it[committed.lowercase()] }
            return if (expansion != null && rm > 0 && precedingText.endsWith(committed)) {
                rm to (expansion + toInsert)
            } else {
                0 to toInsert
            }
        }
        if (lastOutput.isEmpty()) {
            val word = precedingText.takeLastWhile { it.isLetter() }
            raw.append(word)
            lastOutput = word
        } else if (!precedingText.endsWith(lastOutput)) {
            val word = precedingText.takeLastWhile { it.isLetter() }
            raw.clear()
            raw.append(word)
            lastOutput = word
        }
        raw.append(toInsert)
        val tone = currentToneStyle()
        if (tone != engineTone) {
            engine = TelexEngine(tone)
            engineTone = tone
        }
        val output = engine.transform(raw.toString())
        val rm = lastOutput.length
        lastOutput = output
        return rm to output
    }

    private fun currentToneStyle(): ToneStyle = runCatching {
        val prefs by FlorisPreferenceStore
        prefs.keyboard.telexToneStyle.get()
    }.getOrDefault(ToneStyle.OLD)

    private fun reset() {
        raw.clear()
        lastOutput = ""
    }
}
