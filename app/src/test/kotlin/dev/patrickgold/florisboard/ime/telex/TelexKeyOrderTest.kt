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

import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals

/** Types every syllable of the language with its mark and tone keys in every possible place. */
class TelexKeyOrderTest {
    private val engine = TelexEngine(ToneStyle.OLD)

    private val openRimes = ("a ai ao au ay âu ây e eo ê êu i ia iu iêu o oa oai oao oay oe oeo oi ô ôi ơ ơi u ua ui uy uya uyu " +
        "uê uơ uây uôi ư ưa ưi ưu ươi ươu y yêu").split(' ')
    private val closedRimes = ("am an ang anh ăm ăn ăng âm ân âng em en eng êm ên ênh im in inh iêm iên iêng om on ong ôm ôn ông ơm ơn " +
        "oam oan oang oanh oăm oăn oăng oen um un ung uân uâng uênh uôm uôn uông uyn uynh uyên ưm ưn ưng ươm ươn ương").split(' ')
    private val stopRimes = ("ac ach ap at ăc ăp ăt âc âp ât ec ep et êch êp êt ich ip it iêc iêp iêt oc op ot ôc ôp ôt ơp ơt " +
        "oac oach oat oăc oăt oet uc up ut uât uêch uôc uôt uych uyt uyêt ưc ưt ươc ươp ươt").split(' ')

    private val marks = mapOf('ă' to "aw", 'â' to "aa", 'ê' to "ee", 'ô' to "oo", 'ơ' to "ow", 'ư' to "uw", 'đ' to "dd")
    private val tones = mapOf('s' to '\u0301', 'f' to '\u0300', 'r' to '\u0309', 'x' to '\u0303', 'j' to '\u0323')

    /** All ways to type [word], where a key may come anywhere after the letter it changes. */
    private fun keysFor(word: String, tone: Char?): Set<String> {
        val letters = word.map { marks[it]?.first() ?: it }.joinToString("")
        val keys = word.mapIndexedNotNull { i, c ->
            // One w is enough for "ươ".
            if (c == 'ơ' && word.getOrNull(i - 1) == 'ư') null else marks[c]?.let { it[1] to i + 1 }
        } + listOfNotNull(tone?.let { it to letters.indexOfFirst { c -> c in "aeiouy" } + 1 })
        var typed = setOf(letters.map { it to true })
        for ((key, from) in keys) {
            typed = typed.flatMapTo(mutableSetOf()) { line ->
                (0..line.size).filter { at -> line.take(at).count { it.second } >= from }
                    .map { at -> line.take(at) + (key to false) + line.drop(at) }
            }
        }
        return typed.mapTo(mutableSetOf()) { line -> line.map { it.first }.joinToString("") }
    }

    @Test
    fun marksAndTonesMayBeTypedAnywhereAfterTheirVowel() {
        val failures = mutableListOf<String>()
        for (onset in ONSETS) for ((rimes, allowed) in listOf(openRimes + closedRimes to listOf(null, 's', 'f', 'r', 'x', 'j'), stopRimes to listOf('s', 'j'))) {
            for (rime in rimes) for (tone in allowed) {
                val word = onset + rime
                for (keys in keysFor(word, tone)) {
                    if (keys == "does" || keys == "goes" || keys == "more") {
                        assertEquals(keys, engine.transform(keys))
                        continue
                    }
                    val out = Normalizer.normalize(engine.transform(keys), Normalizer.Form.NFD)
                    val found = tones.entries.firstOrNull { it.value in out }?.key
                    val bare = Normalizer.normalize(out.filter { it !in tones.values }, Normalizer.Form.NFC)
                    if (bare != word || found != tone) failures += "$keys -> ${engine.transform(keys)} ($word $tone)"
                }
            }
        }
        assertEquals(emptyList(), failures)
    }

    private companion object {
        val ONSETS = listOf("", "b", "c", "ch", "d", "đ", "g", "gi", "h", "k", "kh", "l", "m", "n", "ng", "nh", "p", "ph", "r", "s", "t", "th", "tr", "v", "x")
    }
}
