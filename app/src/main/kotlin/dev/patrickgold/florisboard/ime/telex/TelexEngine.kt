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

enum class ToneStyle { OLD, NEW }

/**
 * Turns a raw Telex key sequence for one word into Vietnamese text.
 * Pure Kotlin, no Android dependency, so it is cheap to unit test.
 *
 * Shortcut: English detection is dictionary based via [englishWords]. Words that happen to
 * form a valid Vietnamese syllable without being in that set still get tone marks.
 */
class TelexEngine(
    private val toneStyle: ToneStyle = ToneStyle.OLD,
    private val englishWords: Set<String> = emptySet(),
) {
    private companion object {
        const val TONE_KEYS = "sfrxj"
        const val VOWELS = "aăâeêioôơuưy"
        const val MARKED_VOWELS = "âăêôơư"
        val PLAIN_VOWELS = mapOf('ă' to 'a', 'â' to 'a', 'ê' to 'e', 'ô' to 'o', 'ơ' to 'o', 'ư' to 'u')

        const val ONSET = "(?:ngh|ng|nh|ch|gh|gi|kh|ph|th|tr|qu|[bcdđghklmnpqrstvx])?"

        // Includes the unmarked spellings a word passes through while it is typed, such as "tieng".
        const val NUCLEUS = "(?:uy[eê]|i[eê]|y[eê]|o[aăeo]|u[aâeêoôơy]|ư[oơ]|[aăâeêioôơuưy])"
        const val OPEN_NUCLEUS = "(?:i[eê]u|y[eê]u|oa[ioy]|oeo|u[aâ]y|uêu|u[oô]i|ươi|uou|ươu|uy[au]|" +
            "a[iouy]|â[uy]|eo|[eê]u|i[au]|[oôơ]i|ui|uu|ư[aiu])"
        // Cho phép viết tắt ng thành g mà không tự thêm n (đảg, tiếg).
        const val CODA = "(?:ch|ng|nh|[cgmnpt])"

        // k only ends place names such as "Đắk Lắk".
        val SYLLABLE = Regex("$ONSET(?:$NUCLEUS$CODA?|$OPEN_NUCLEUS|ăk)")
        val CODA_ONLY = Regex("$CODA?")
        val STOP_CODA = Regex(".*[cptk]|.*ch")

        /** Vowels that carry no tone as they are, so "life", "use" and "more" are no Vietnamese words. */
        val TONELESS = Regex(".*(?:ie|ye|ue|uo|eu|ieu|yeu|uye|uoi|uou|uu)")
        val TONELESS_OE = Regex("(?:th|[bcdđgkmnprsv])oe")

        /** What each mark key turns the vowels of a word into, wherever in the word the key is typed. */
        val MARKS: Map<Char, Map<String, String>> = mapOf(
            'w' to mapOf(
                "a" to "ă", "o" to "ơ", "u" to "ư", "oa" to "oă", "ua" to "ưa", "ui" to "ưi", "oi" to "ơi",
                "uo" to "ươ", "uoi" to "ươi", "uou" to "ươu", "uu" to "ưu",
            ),
            'a' to mapOf("a" to "â", "au" to "âu", "ay" to "ây", "ua" to "uâ", "uay" to "uây"),
            'e' to mapOf(
                "e" to "ê", "eu" to "êu", "ie" to "iê", "ye" to "yê", "ue" to "uê", "ieu" to "iêu", "yeu" to "yêu",
                "uye" to "uyê",
            ),
            'o' to mapOf("o" to "ô", "oi" to "ôi", "uo" to "uô", "uoi" to "uôi"),
        )

        /**
         * Common words that would otherwise turn into a syllable, because a key later in the word is also a mark or
         * an undo ("theme" into "thêm", "borrow" into "borow").
         */
        val ENGLISH = setOf(
            "args", "bags", "blogs", "bugs", "dogs", "figs", "logo", "logs", "tags",
            "ana", "bingo", "bongo", "borrow", "coco", "como", "congo", "dad", "deed", "defend", "dense", "did", "died",
            "dodo", "donor", "dwarf", "gene", "genre", "ghana", "hawk", "hawks", "honor", "karma", "lama", "mama", "manga",
            "maya", "meme", "metres", "meters", "momo", "mono", "moscow", "motor", "motors", "nana", "omo", "papa",
            "pasta", "photo", "photos", "sense", "sorrow", "sweet", "sweep", "swift", "swiss", "sworn", "tense", "theme",
            "tomorrow", "tweet", "two",
        )

        val TONES: Map<Char, Map<Char, Char>> = mapOf(
            'a' to mapOf('s' to 'á', 'f' to 'à', 'r' to 'ả', 'x' to 'ã', 'j' to 'ạ'),
            'ă' to mapOf('s' to 'ắ', 'f' to 'ằ', 'r' to 'ẳ', 'x' to 'ẵ', 'j' to 'ặ'),
            'â' to mapOf('s' to 'ấ', 'f' to 'ầ', 'r' to 'ẩ', 'x' to 'ẫ', 'j' to 'ậ'),
            'e' to mapOf('s' to 'é', 'f' to 'è', 'r' to 'ẻ', 'x' to 'ẽ', 'j' to 'ẹ'),
            'ê' to mapOf('s' to 'ế', 'f' to 'ề', 'r' to 'ể', 'x' to 'ễ', 'j' to 'ệ'),
            'i' to mapOf('s' to 'í', 'f' to 'ì', 'r' to 'ỉ', 'x' to 'ĩ', 'j' to 'ị'),
            'o' to mapOf('s' to 'ó', 'f' to 'ò', 'r' to 'ỏ', 'x' to 'õ', 'j' to 'ọ'),
            'ô' to mapOf('s' to 'ố', 'f' to 'ồ', 'r' to 'ổ', 'x' to 'ỗ', 'j' to 'ộ'),
            'ơ' to mapOf('s' to 'ớ', 'f' to 'ờ', 'r' to 'ở', 'x' to 'ỡ', 'j' to 'ợ'),
            'u' to mapOf('s' to 'ú', 'f' to 'ù', 'r' to 'ủ', 'x' to 'ũ', 'j' to 'ụ'),
            'ư' to mapOf('s' to 'ứ', 'f' to 'ừ', 'r' to 'ử', 'x' to 'ữ', 'j' to 'ự'),
            'y' to mapOf('s' to 'ý', 'f' to 'ỳ', 'r' to 'ỷ', 'x' to 'ỹ', 'j' to 'ỵ'),
        )

        /** Each toned vowel with its plain vowel and tone key, for words that are edited after they were typed. */
        val TONED_VOWELS = TONES.flatMap { (vowel, tones) ->
            tones.map { (key, toned) -> toned to (vowel to key) }
        }.toMap()
    }

    fun transform(raw: String): String {
        if (raw.isEmpty()) return raw
        val lower = raw.lowercase()
        if (lower.first() == 'w' || lower in ENGLISH || lower in englishWords) return raw

        val base = StringBuilder()
        var tone: Char? = null
        var hasLateMark = false
        for ((i, c) in lower.withIndex()) {
            val toned = TONED_VOWELS[c]
            // s/f/r/x/j is a tone only after a vowel ("seo" keeps its s); as the first letter it is a consonant.
            // Same for z: it only clears a tone once there is a vowel ("đz", "zalo" keep it).
            val isToneKey = (c in TONE_KEYS || (c == 'z' && tone != null)) && base.any { it in VOWELS } && isValidVietnamese(base.toString())
            when {
                toned != null -> {
                    base.append(toned.first)
                    tone = toned.second
                }
                isToneKey && c == tone -> return undone(raw, i, base.toString(), null)
                isToneKey -> tone = c.takeIf { it != 'z' }
                !c.isLetter() -> base.append(c)
                else -> {
                    val length = base.length
                    if (!applyLetter(base, c)) {
                        // The w of "tw" stands for a whole letter, so there are no vowels to go back to.
                        if (c == 'w' && 'u' !in lower.take(i)) return raw.removeRange(i, i + 1)
                        return undone(raw, i, base.toString(), tone)
                    }
                    if (base.length == length) {
                        hasLateMark = hasLateMark || base.last() !in VOWELS || (c == 'd' && length > 1)
                    } else if (hasLateMark) {
                        // A mark after the final consonant ends the word, so more letters mean it was none ("dude").
                        return transformAbbreviation(raw)
                    }
                }
            }
        }
        if (base.isEmpty() || base.toString() == "đ") return if (base.isEmpty()) raw else matchCase(raw, base.toString())
        // Letters repeated for emphasis ("đẹppp", "ơiii") follow the finished word.
        var end = base.length
        while (!isValidVietnamese(base.substring(0, end)) && end > 1 && base[end - 1] == base[end - 2]) end--
        val word = base.substring(0, end)
        if (!isValidVietnamese(word) || (tone != null && !canCarry(word, tone)) ||
            // "piece": such a word needs a tone, which may still follow ("vietej").
            (hasLateMark && tone == null && STOP_CODA.matches(word))
        ) return transformAbbreviation(raw)
        return matchCase(raw, placeTone(word, tone) + base.substring(end))
    }

    /** Before c, p and t there is only sắc and nặng, so "text" and "left" are no Vietnamese words. */
    private fun canCarry(word: String, tone: Char): Boolean {
        if (tone in "frx" && STOP_CODA.matches(word)) return false
        val start = vowelsOf(word)?.first ?: return false
        return !TONELESS.matches(word.substring(start)) && !TONELESS_OE.matches(word)
    }

    /**
     * The key at [at] repeats a mark or tone, which takes it back and types the key itself ("tesst" gives "test"). A
     * word that needs no such trick was meant as typed, like "password".
     */
    private fun undone(raw: String, at: Int, base: String, tone: Char?): String {
        val plain = raw.removeRange(at, at + 1)
        val isAdjacent = raw[at - 1].equals(raw[at], ignoreCase = true)
        // "tests", "referee": the same letter further on is no request to undo anything.
        if (!isAdjacent && raw.take(at).contains(raw[at], ignoreCase = true) || transform(plain) == plain) return raw
        return matchCase(raw, placeTone(base, tone) + raw.substring(at).lowercase())
    }

    /**
     * Abbreviations such as "đc", "sđt" or "vđề" are no syllables, but their dd still means đ. A dd after a vowel is
     * left alone, as that is an English word ("add"), and a third d types a plain dd ("hddd" gives "hdd").
     */
    private fun transformAbbreviation(raw: String): String {
        val at = raw.indexOf("dd", ignoreCase = true)
        if (at < 0 || raw.take(at).any { it.lowercaseChar() in VOWELS }) return raw
        val rest = raw.substring(at + 2)
        if (rest.startsWith('d', ignoreCase = true)) return raw.removeRange(at, at + 1)
        return raw.take(at) + (if (raw[at].isUpperCase()) 'Đ' else 'đ') + transform(rest)
    }

    private fun matchCase(raw: String, out: String): String {
        val letters = raw.filter { it.isLetter() }
        if (letters.isEmpty() || letters.none { it.isUpperCase() }) return out
        if (letters.all { it.isUpperCase() }) return out.uppercase()
        return if (raw.first().isUpperCase()) out.replaceFirstChar { it.uppercase() } else out
    }

    fun isValidVietnamese(word: String): Boolean {
        return SYLLABLE.matches(word)
    }

    /** Returns false if [c] repeats a mark that is already there, after taking that mark off [base]. */
    private fun applyLetter(base: StringBuilder, c: Char): Boolean {
        val vowels = vowelsOf(base)
        if (c == 'd' && base.endsWith("d")) {
            base.setCharAt(base.length - 1, 'đ')
            return true
        }
        if (c == 'd' && base.startsWith("d") && vowels != null && isValidVietnamese(base.toString())) {
            base.setCharAt(0, 'đ')
            return true
        }
        if (c == 'w' && vowels == null && isValidVietnamese(base.toString() + 'ư')) {
            base.append('ư')
            return true
        }
        val marks = MARKS[c]
        if (marks != null && vowels != null) {
            val old = base.substring(vowels)
            val plain = old.map { PLAIN_VOWELS[it] ?: it }.joinToString("")
            val marked = marks[plain]?.takeIf { c == 'w' || 'ư' !in old || c == 'o' }
            if (marked != null && CODA_ONLY.matches(base.substring(vowels.last + 1))) {
                // "thuở" has no horn on its u; any letter after it brings the horn, see below.
                val new = if (old == "uo" && c == 'w' && vowels.last == base.lastIndex) "uơ" else marked
                val isUndo = old == marked || old == new || (old == "uơ" && c == 'w')
                base.setRange(vowels.first, vowels.last + 1, if (isUndo) plain else new)
                return !isUndo
            }
        }
        base.append(c)
        for (half in listOf("uơ", "ưo")) {
            val at = base.indexOf(half)
            if (at >= 0 && at + 2 < base.length && !(at > 0 && base[at - 1] == 'q')) base.setRange(at, at + 2, "ươ")
        }
        return true
    }

    /** The vowels of the syllable, without the u of "qu" and the i of "gi" when another vowel follows them. */
    private fun vowelsOf(base: CharSequence): IntRange? {
        var first = base.indexOfFirst { it in VOWELS }
        if (first < 0) return null
        var last = first
        while (last < base.lastIndex && base[last + 1] in VOWELS) last++
        if (last > first && (base.startsWith("qu") || base.startsWith("gi"))) first++
        return first..last
    }

    private fun placeTone(base: String, tone: Char?): String {
        if (tone == null) return base
        val vowels = vowelsOf(base)?.toList() ?: return base
        val hasCoda = vowels.last() < base.lastIndex
        val index = chooseToneVowel(base, vowels, hasCoda)
        val marked = TONES[base[index]]?.get(tone) ?: return base
        return base.replaceRange(index, index + 1, marked.toString())
    }

    private fun chooseToneVowel(base: String, vowels: List<Int>, hasCoda: Boolean): Int {
        vowels.lastOrNull { base[it] in MARKED_VOWELS }?.let { return it }
        if (hasCoda) return vowels.last()
        if (vowels.size == 1) return vowels.single()
        val cluster = vowels.map { base[it] }.joinToString("")
        if (cluster == "oa" || cluster == "oe" || cluster == "uy") {
            return if (toneStyle == ToneStyle.OLD) vowels.first() else vowels.last()
        }
        if (vowels.size == 3) return vowels[1]
        return vowels.first()
    }
}
