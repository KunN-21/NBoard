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

import android.content.Context
import dev.patrickgold.florisboard.ime.telex.ToneStyle
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

enum class NBoardSuggestionKind { WORD, EMOJI }

/**
 * @property typedWord The word being typed if [text] completes it, null if [text] follows that word.
 * @property follows The word still being typed that [text] would come after, shown dimmed in front of it.
 */
data class NBoardSuggestion(
    val text: String,
    val kind: NBoardSuggestionKind,
    val typedWord: String? = null,
    val follows: String? = null,
) {
    val isCompletion get() = typedWord != null
}

/**
 * Local next-word model. Learns word bigrams from boundaries the user actually commits and keeps a
 * small unigram list, so suggestions are personal alongside the offline Vietnamese dictionary.
 */
class NBoardSuggestionEngine internal constructor(
    private val store: NBoardSuggestionStore,
    openAsset: (String) -> java.io.BufferedReader,
) {
    interface NBoardSuggestionStore {
        fun readAll(): Map<String, Int>
        /** Stores [value], or forgets [key] if it is 0. */
        fun write(key: String, value: Int)
    }

    // Tệp đã xếp theo tần suất. Chỉ nạp từ luồng gợi ý, không đọc đĩa khi nhấn cách.
    private val dictionary by lazy {
        openAsset("vi.txt").useLines { lines ->
            lines.map { it.split(' ') }.associate { it.first() to it.drop(1) }
        }
    }
    private val emojiNames by lazy { openAsset(NBoardEmojiKeywords.ASSET).useLines(NBoardEmojiKeywords::readNames) }

    /** The dictionary only has "hóa", which may also be typed as "hoá". */
    private fun entry(word: String) = dictionary[word] ?: dictionary[withTone(word, ToneStyle.OLD)]

    /** Spells "hóa" and "hoá" the way the user chose for Telex. */
    private fun withTone(word: String, style: ToneStyle): String {
        val decomposed = Normalizer.normalize(word, Normalizer.Form.NFD)
        val moved = when (style) {
            ToneStyle.OLD -> decomposed.replace(TONE_ON_LAST_VOWEL, "$1$3$2")
            ToneStyle.NEW -> decomposed.replace(TONE_ON_FIRST_VOWEL, "$1$3$2")
        }
        return Normalizer.normalize(moved, Normalizer.Form.NFC)
    }
    private fun frequency(word: String) = entry(word)?.first()?.toInt() ?: 0
    private fun dictionaryFollowers(word: String) = entry(word.lowercase()).orEmpty().drop(1)
    private val prefixes by lazy { dictionary.keys.groupBy { NBoardText.normalize(it).take(2) } }

    private val unmarkedWords by lazy { dictionary.keys.mapTo(HashSet(), NBoardText::normalize) }

    /** Hash and frequency of each English word, sorted by hash: a map of 50,000 strings would take megabytes. */
    private val english by lazy {
        // Every other part is a word, followed by ": 255, ". No Regex.findAll(), as Android copies the whole text.
        val parts = openAsset("data.json").use { it.readText() }.split('"')
        val entries = ArrayList<Long>(parts.size / 2)
        var i = 1
        while (i + 1 < parts.size) {
            val frequency = parts[i + 1].trim(':', ' ', ',').toIntOrNull() ?: 0
            entries += (parts[i].hashCode().toLong() shl 8) or frequency.toLong()
            i += 2
        }
        entries.sort()
        entries.toLongArray()
    }
    /** How common [word] is as English text, or 0 if it is no English word. */
    private fun englishFrequency(word: String): Int {
        val hash = word.hashCode().toLong()
        val entries = english
        var low = 0
        var high = entries.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            val entry = entries[mid]
            val key = entry shr 8
            if (key < hash) low = mid + 1 else if (key > hash) high = mid - 1 else return (entry and 0xff).toInt()
        }
        return 0
    }

    private fun isUsersOwnWord(word: String) =
        word in kept || typedCount(word) >= HABIT_COUNT || word in AbbreviationCache.map

    /**
     * @property spellings The Telex keys of [text], with the tone key last and right after the vowels.
     * @property unmarked The same without its tone key, and without any marks.
     */
    private class Candidate(
        val text: String,
        val logProbability: Double,
        val spellings: List<String>,
        val unmarked: List<String>,
    )

    private val candidates = lazy {
        dictionary.keys.filter { frequency(it) > MISSPELLING_MAX_FREQUENCY }
            // "hoá" and "hóa" are one word.
            .groupBy(::telexKeys)
            .filterKeys { (keys, _) -> keys.all { it in 'a'..'z' } }
            .mapValues { (spelling, words) ->
                val (keys, tone) = spelling
                val vowelsEnd = keys.indexOfLast { it in "aeiouyw" } + 1
                Candidate(
                    text = words.maxBy(::frequency),
                    logProbability = logProbability(words.maxOf(::frequency)),
                    spellings = listOf(keys + tone, keys.substring(0, vowelsEnd) + tone + keys.substring(vowelsEnd))
                        .distinct(),
                    unmarked = (listOf(keys, NBoardText.normalize(words.first())) - (keys + tone)).distinct(),
                )
            }
    }

    /** Fitted to how often the dictionary words occur in everyday sentences. */
    private fun logProbability(frequency: Int) = maxOf(-15.0, -4.6 - (250 - frequency) * 0.048)

    /** The keys and the tone key of [word]: "việc" is "vieec" and "j". */
    private fun telexKeys(word: String): Pair<String, String> {
        var tone = ""
        val keys = StringBuilder()
        for (c in Normalizer.normalize(word, Normalizer.Form.NFD)) {
            when (c) {
                in TONE_KEYS -> tone = TONE_KEYS.getValue(c).toString()
                '\u0302' -> keys.append(keys.last())
                '\u0306', '\u031B' -> keys.append('w')
                'đ' -> keys.append("dd")
                else -> keys.append(c)
            }
        }
        return keys.toString().replace("uwow", "uow") to tone
    }

    /**
     * The words the user may have meant by [word], best first, each with how much likelier (as a logarithm) it is than
     * all other words and [word] itself together. A word is likely if its Telex keys are close to the typed ones, if it
     * is common, if it often follows [previous], and if the user types it often.
     */
    private fun corrections(word: String, previous: String, touches: List<KeyTouch>): List<Pair<String, Double>> {
        val lower = word.lowercase()
        if (lower.length < 3 || word.drop(1) != lower.drop(1) || DRAWN_OUT.containsMatchIn(lower) ||
            // Whoever types "khong" without any marks means it.
            lower in unmarkedWords || lower in ChatWords || isUsersOwnWord(lower)
        ) return emptyList()
        val spelling = telexKeys(lower)
        if (spelling in candidates.value) return emptyList()
        val typed = spelling.first + spelling.second
        if (typed.any { it !in 'a'..'z' }) return emptyList()
        val typedTouches = touches.takeLast(typed.length)
            .takeIf { recent -> recent.map { it.key }.joinToString("") == typed }
        val english = englishFrequency(lower)
        val unchanged = when {
            NBoardText.normalize(lower) in unmarkedWords -> UNMARKED_WORD
            // English competes with Vietnamese by frequency instead of blocking corrections outright.
            english > 0 -> logProbability(english)
            else -> UNKNOWN_WORD
        }
        // Counts as if the user had typed 100 words like everyone else before.
        val typedTotal = unigram.values.sum() + 100.0
        val dictionaryFollowers = dictionaryFollowers(previous)
        val prefix = NBoardText.normalize(previous) + "\u0001"
        val userFollowers = bigram.filterKeys { it.startsWith(prefix) }
        val userFollowersTotal = userFollowers.values.sum() + 1.0
        // Touch positions do not tell an English word from a Telex slip, so English competes without them.
        val candidateTouches = if (english > 0) null else typedTouches
        val scores = candidates.value.values.mapNotNull { candidate ->
            if (abs(candidate.spellings.first().length - typed.length) > 3) return@mapNotNull null
            val rank = dictionaryFollowers.indexOf(candidate.text)
            val expected = maxOf(
                ln(exp(candidate.logProbability) + typedCount(candidate.text) / typedTotal),
                if (rank >= 0) ln(0.3 / (rank + 3)) else UNKNOWN_WORD,
                userFollowers[prefix + candidate.text]?.let { ln(it / userFollowersTotal) } ?: UNKNOWN_WORD,
            )
            // Anything less likely than this does not change the result.
            val budget = expected - unchanged + LEAD
            val mistakes = minOf(
                candidate.spellings.minOf { mistakes(typed, it, candidateTouches, budget) },
                candidate.unmarked.minOfOrNull { mistakes(typed, it, candidateTouches, budget) + LEFT_OUT_MARKS }
                    ?: Double.POSITIVE_INFINITY,
            )
            if (mistakes > budget) null else candidate.text to expected - mistakes
        }
        val total = scores.sumOf { exp(it.second) } + exp(unchanged)
        return scores.sortedByDescending { it.second }.take(3)
            .map { (text, score) -> text to score - ln(maxOf(total - exp(score), Double.MIN_VALUE)) }
    }

    /** How unlikely (as a logarithm) it is to hit [typed] for [keys], or infinite once it exceeds [budget]. */
    private fun mistakes(typed: String, keys: String, touches: List<KeyTouch>?, budget: Double): Double {
        if (abs(typed.length - keys.length) * NEAR_MISTAKE > budget) return Double.POSITIVE_INFINITY
        var beforePrevious = DoubleArray(keys.length + 1)
        var previous = DoubleArray(keys.length + 1) { it * MISTAKE }
        for (i in 1..typed.length) {
            val current = DoubleArray(keys.length + 1)
            val extraKey = if (i > 1 && typed[i - 1] == typed[i - 2]) NEAR_MISTAKE else MISTAKE
            current[0] = previous[0] + extraKey
            for (j in 1..keys.length) {
                current[j] = minOf(
                    previous[j - 1] + wrongKey(typed[i - 1], keys[j - 1], touches?.get(i - 1)),
                    previous[j] + extraKey,
                    current[j - 1] + MISTAKE,
                )
                if (i > 1 && j > 1 && typed[i - 1] == keys[j - 2] && typed[i - 2] == keys[j - 1]) {
                    current[j] = minOf(current[j], beforePrevious[j - 2] + MISTAKE)
                }
            }
            if (current.min() > budget) return Double.POSITIVE_INFINITY
            beforePrevious = previous
            previous = current
        }
        return previous.last()
    }

    /** With the [touch] known, a finger that landed between two keys may well have meant the other one. */
    private fun wrongKey(typed: Char, meant: Char, touch: KeyTouch?): Double {
        if (typed == meant) return 0.0
        val dx = KEY_X[meant - 'a'] - KEY_X[typed - 'a']
        val dy = KEY_Y[meant - 'a'] - KEY_Y[typed - 'a']
        val distance = dx * dx + dy * dy
        return when {
            distance > MAX_NEIGHBOUR_DISTANCE -> FAR_MISTAKE
            touch == null -> NEAR_MISTAKE
            else -> ((distance - 2 * (dx * touch.dx + dy * touch.dy * KEY_HEIGHT)) / (2 * TOUCH_SPREAD * TOUCH_SPREAD))
                .coerceIn(0.0, FAR_MISTAKE)
        }
    }

    /** Common words for a spelling that is no word: hỏi and ngã, s and x, or ch and tr mixed up. */
    private fun spellingFixes(word: String): List<String> {
        val lower = word.lowercase()
        // Without marks it may well be English, and the dictionary itself lists some frequent misspellings.
        if (word.drop(1) != lower.drop(1) || NBoardText.normalize(lower) == lower ||
            frequency(lower) > MISSPELLING_MAX_FREQUENCY || isUsersOwnWord(lower)
        ) return emptyList()
        val otherTone = Normalizer.normalize(lower, Normalizer.Form.NFD)
            .map { if (it == HOOK) TILDE else if (it == TILDE) HOOK else it }.joinToString("")
            .let { Normalizer.normalize(it, Normalizer.Form.NFC) }
        return listOf(lower, otherTone)
            .flatMap { spelling ->
                listOf(spelling) + ConfusedInitials.filter { spelling.startsWith(it.first) }
                    .map { it.second + spelling.removePrefix(it.first) }
            }
            .distinct()
            .filter { it != lower && frequency(it) >= COMMON_FREQUENCY }
    }

    private fun spellingFix(word: String, previous: String): String? {
        val fixes = spellingFixes(word).sortedByDescending(::typedCount)
        return fixes.singleOrNull()
            // Several words fit: only pick one if the user clearly types it far more often than the others.
            ?: fixes.firstOrNull()?.takeIf { typedCount(it) >= maxOf(HABIT_COUNT, HABIT_LEAD * typedCount(fixes[1])) }
            ?: followersOf(previous).firstOrNull { it in fixes }
    }

    /**
     * @param strong Also fix spelling that is no slip of the finger.
     * @param touches The last touches, which count only if they are those of [word].
     */
    internal fun autoCorrection(
        word: String,
        previous: String = "",
        strong: Boolean = false,
        touches: List<KeyTouch> = emptyList(),
        toneStyle: ToneStyle = ToneStyle.OLD,
    ): String? {
        if (!candidates.isInitialized()) return null
        return synchronized(this) {
            val match = (corrections(word, previous, touches).firstOrNull()?.takeIf { it.second > LEAD }?.first
                ?: if (strong) spellingFix(word, previous) else null)?.let { withTone(it, toneStyle) }
            if (match == null || match in dismissed) return null
            if (word.first().isUpperCase()) match.replaceFirstChar { it.uppercase() } else match
        }
    }

    /** Never corrects [word] again, called once the user undid its correction and typed on. */
    @Synchronized
    fun keep(word: String) {
        val key = word.lowercase()
        if (kept.add(key)) store.write(KEPT_PREFIX + key, 1)
    }

    private fun typedCount(word: String) = unigram[word] ?: 0

    private val kept = mutableSetOf<String>()
    private val unigram = mutableMapOf<String, Int>()
    private val bigram = mutableMapOf<String, Int>()
    /** How often the user put an emoji after a word or after two words. */
    private val emojiUses = mutableMapOf<String, Int>()
    private val dismissed = mutableSetOf<String>()
    private var lastLearnedPair: Pair<String, String>? = null

    init {
        for ((key, count) in store.readAll()) {
            when {
                key.startsWith(UNIGRAM_PREFIX) -> unigram[key.removePrefix(UNIGRAM_PREFIX)] = count
                key.startsWith(BIGRAM_PREFIX) -> bigram[key.removePrefix(BIGRAM_PREFIX)] = count
                key.startsWith(EMOJI_PREFIX) -> emojiUses[key.removePrefix(EMOJI_PREFIX)] = count
                key.startsWith(KEPT_PREFIX) -> kept.add(key.removePrefix(KEPT_PREFIX))
                key.startsWith(DISMISSED_PREFIX) -> dismissed.add(key.removePrefix(DISMISSED_PREFIX))
            }
        }
    }

    /** Hides a suggestion the user explicitly removed with its small x. */
    @Synchronized
    fun dismiss(text: String) {
        val key = text.lowercase()
        if (dismissed.add(key)) {
            store.write(DISMISSED_PREFIX + key, 1)
        }
    }

    /** Everything learned from typing, in the form of the store, for a backup. */
    @Synchronized
    fun exportLearned(): Map<String, Int> =
        unigram.mapKeys { UNIGRAM_PREFIX + it.key } + bigram.mapKeys { BIGRAM_PREFIX + it.key } +
            emojiUses.mapKeys { EMOJI_PREFIX + it.key } +
            kept.associate { KEPT_PREFIX + it to 1 } + dismissed.associate { DISMISSED_PREFIX + it to 1 }

    /** Adds [entries] of [exportLearned], keeping the higher count, or puts them in place of what is there. */
    @Synchronized
    fun importLearned(entries: Map<String, Int>, replace: Boolean) {
        if (replace) {
            clearLearned()
            dismissed.forEach { store.write(DISMISSED_PREFIX + it, 0) }
            dismissed.clear()
        }
        fun merge(map: MutableMap<String, Int>, prefix: String, maxSize: Int) {
            val before = map.toMap()
            for ((key, count) in entries) {
                val word = key.removePrefix(prefix)
                if (word == key || word.isEmpty() || count !in 1..MAX_IMPORTED_COUNT) continue
                map[word] = maxOf(count, map[word] ?: 0)
            }
            map.entries.sortedByDescending { it.value }.drop(maxSize).map { it.key }.forEach(map::remove)
            for (word in before.keys + map.keys) {
                if (map[word] != before[word]) store.write(prefix + word, map[word] ?: 0)
            }
        }
        merge(unigram, UNIGRAM_PREFIX, UNIGRAM_MAX)
        merge(bigram, BIGRAM_PREFIX, BIGRAM_MAX)
        merge(emojiUses, EMOJI_PREFIX, EMOJI_MAX)
        for (key in entries.keys) when {
            key.startsWith(KEPT_PREFIX) -> keep(key.removePrefix(KEPT_PREFIX))
            key.startsWith(DISMISSED_PREFIX) -> dismiss(key.removePrefix(DISMISSED_PREFIX))
        }
    }

    /** Forgets the words the user typed and the emojis they put after them. Suggestions they removed stay hidden. */
    @Synchronized
    fun clearLearned() {
        exportLearned().keys.filter { !it.startsWith(DISMISSED_PREFIX) }.forEach { store.write(it, 0) }
        unigram.clear()
        bigram.clear()
        emojiUses.clear()
        kept.clear()
    }

    /** Called with the text before the cursor whenever the editor content changes. */
    @Synchronized
    fun learn(textBeforeCursor: String) {
        if (textBeforeCursor.isEmpty() || NBoardText.isWordChar(textBeforeCursor.last())) return
        val words = NBoardText.extractWords(textBeforeCursor)
        if (words.isEmpty()) return
        val previous = words.getOrNull(words.size - 2)?.lowercase(Locale.ROOT).orEmpty()
        val last = words.last().lowercase(Locale.ROOT)
        val pair = previous to last
        if (pair == lastLearnedPair) return
        lastLearnedPair = pair
        bump(unigram, UNIGRAM_PREFIX, last, UNIGRAM_MAX)
        if (previous.isNotEmpty() && previous != last) {
            bump(unigram, UNIGRAM_PREFIX, previous, UNIGRAM_MAX)
        }
        if (previous.isNotEmpty()) {
            val bigramKey = "${NBoardText.normalize(previous)}\u0001$last"
            bump(bigram, BIGRAM_PREFIX, bigramKey, BIGRAM_MAX)
        }
    }

    /** Called when the user puts [emoji] after [textBeforeCursor]. */
    @Synchronized
    fun learnEmoji(textBeforeCursor: String, emoji: String) {
        val line = textBeforeCursor.substringAfterLast('\n')
        // In a row of emojis only the first one follows the words.
        val afterWord = line.takeLastWhile { !it.isLetter() }
        if (afterWord.any { !it.isWhitespace() && it !in ".,!?…" }) return
        for (words in listOf(1, 2).map { emojiContext(line, it) }.distinct()) {
            if (words.isNotEmpty()) bump(emojiUses, EMOJI_PREFIX, "$words\u0001$emoji", EMOJI_MAX)
        }
    }

    /** The last [count] words, with "hoá" and "hóa" spelled alike. */
    private fun emojiContext(text: String, count: Int) =
        NBoardText.lastWords(text, count).split(' ').joinToString(" ") { withTone(it, ToneStyle.OLD) }

    /** Emojis the user puts after the last words of [textBeforeCursor], most used first. */
    private fun learnedEmojis(textBeforeCursor: String): List<String> {
        val line = textBeforeCursor.substringAfterLast('\n')
        fun usesAfter(words: String) = if (words.isEmpty()) emptyMap() else {
            emojiUses.filterKeys { it.startsWith("$words\u0001") }.mapKeys { it.key.substringAfter('\u0001') }
        }
        val word = emojiContext(line, 1)
        val phrase = emojiContext(line, 2)
        val afterPhrase = if (phrase == word) emptyMap() else usesAfter(phrase)
        // One use says little about a single word, and words such as "rồi" are mostly typed without an emoji.
        val afterWord = usesAfter(word)
            .filterValues { it >= MIN_EMOJI_USES && it * MAX_WORDS_PER_EMOJI >= typedCount(word) }
        return (afterPhrase.keys + afterWord.keys)
            .sortedByDescending { (afterPhrase[it] ?: 0) * PHRASE_WEIGHT + (afterWord[it] ?: 0) }
    }

    /** @param personalWords Words from the user's own dictionaries that contain the word being typed. */
    fun suggest(
        textBeforeCursor: String,
        wordLimit: Int = 15,
        emojiLimit: Int = 2,
        vietnamese: Boolean = true,
        qwerty: Boolean = true,
        personalWords: List<String> = emptyList(),
        toneStyle: ToneStyle = ToneStyle.OLD,
    ): List<NBoardSuggestion> {
        if (vietnamese) {
            prefixes
            emojiNames
            if (qwerty) {
                unmarkedWords
                english
                // Last, as autoCorrection() takes it as the sign that all of them are loaded.
                candidates.value
            }
        }
        return rankedSuggestions(textBeforeCursor, wordLimit, emojiLimit, vietnamese, qwerty, personalWords, toneStyle)
    }

    @Synchronized
    private fun rankedSuggestions(
        textBeforeCursor: String,
        wordLimit: Int,
        emojiLimit: Int,
        vietnamese: Boolean,
        qwerty: Boolean,
        personalWords: List<String>,
        toneStyle: ToneStyle,
    ): List<NBoardSuggestion> {
        val current = NBoardText.trailingWord(textBeforeCursor)
        val previous = NBoardText.wordBefore(textBeforeCursor)
        val currentNorm = NBoardText.normalize(current)
        val currentLower = current.lowercase()

        fun following(word: String): List<String> {
            if (word.isEmpty()) return emptyList()
            val norm = NBoardText.normalize(word)
            val seed = SeedFollowers.entries.firstOrNull { NBoardText.normalize(it.key) == norm }?.value.orEmpty()
            return followersOf(word) + seed + if (vietnamese) dictionaryFollowers(word) else emptyList()
        }

        val followers = following(current.ifEmpty { previous })
            .filter { it != currentLower }
            .map { NBoardSuggestion(it, NBoardSuggestionKind.WORD, follows = current.ifEmpty { null }) }
        val completions = if (current.isEmpty()) emptyList() else {
            val (known, unsure) = unigram.entries.sortedByDescending { it.value }
                .partition { entry(it.key) != null || it.value >= HABIT_COUNT / 2 }
            val dictionaryWords = if (vietnamese) prefixes[currentNorm.take(2)].orEmpty() else emptyList()
            val corrections = if (vietnamese) {
                spellingFixes(current) + if (qwerty) {
                    corrections(current, previous, emptyList()).filter { it.second > -LEAD }.map { it.first }
                } else emptyList()
            } else emptyList()
            val general = if (vietnamese) {
                // Half of the dictionary counts are from news text, so words that are common in chats go first.
                StarterWordsVi.sortedByDescending(::frequency) + dictionaryWords + StarterWordsEn
            } else {
                StarterWordsEn + StarterWordsVi
            }
            // What the user types after the previous word comes first, then what they type most.
            // Words seen once or twice that are in no dictionary are likely typos and come last.
            val matches = (personalWords + following(previous) + known.map { it.key }).filter { matchesPrefix(it, currentNorm) } +
                corrections + (general + unsure.map { it.key }).filter { matchesPrefix(it, currentNorm) }
            // Marks the user already typed are meant: "đ" should offer "đang" before "dài".
            val hasMarks = currentNorm != currentLower
            matches.filter { it != current && it != currentLower }.sortedByDescending { hasMarks && it.startsWith(currentLower) }.map {
                val word = if (current.first().isUpperCase()) it.replaceFirstChar { c -> c.uppercase() } else it
                NBoardSuggestion(word, NBoardSuggestionKind.WORD, typedWord = current)
            }
        }
        // A word with marks is finished, so its next word is likelier; "co" may still become "có" or "con".
        val ranked = if (current.isEmpty() || currentNorm != currentLower) {
            followers + completions
        } else {
            completions.take(COMPLETIONS_FIRST) + followers + completions.drop(COMPLETIONS_FIRST)
        }
        // The user's own dictionary may hold names, so its spelling stays.
        val words = ranked.map { if (it.text in personalWords) it else it.copy(text = withTone(it.text, toneStyle)) }
            .filter { it.text != current && it.text.lowercase() !in dismissed }
            .distinctBy { it.text.lowercase() }
            .take(wordLimit)

        // The last two words as a phrase, then the last word, also after the space that ended it.
        val emojis = (learnedEmojis(textBeforeCursor) + listOf(2, 1).map { emojiContext(textBeforeCursor, it) }
            .flatMap { words ->
                val name = if (vietnamese) emojiNames[words] else null
                NBoardEmojiKeywords.emojisFor(words, emojiLimit) + listOfNotNull(name)
            })
            .distinct()
            .filter { it !in dismissed }
            .take(emojiLimit)
            .map { NBoardSuggestion(it, NBoardSuggestionKind.EMOJI) }
        // The bar shows the first three: two words and the best emoji, if there is one.
        return (words.take(2) + emojis + words.drop(2)).take(wordLimit)
    }

    /** Words the user typed after [word], most frequent first. */
    private fun followersOf(word: String): List<String> {
        val prefix = NBoardText.normalize(word) + "\u0001"
        return bigram.entries.filter { it.key.startsWith(prefix) }
            .sortedByDescending { it.value }
            .map { it.key.removePrefix(prefix) }
    }

    private fun matchesPrefix(word: String, currentNorm: String) = NBoardText.normalize(word).startsWith(currentNorm)

    private fun bump(map: MutableMap<String, Int>, storePrefix: String, key: String, maxSize: Int) {
        val count = (map[key] ?: 0) + 1
        map[key] = count
        store.write(storePrefix + key, count)
        if (map.size > maxSize) {
            // Never the new key itself, or nothing new could be learned once the list is full.
            map.entries.filter { it.key != key }.minByOrNull { it.value }?.let {
                map.remove(it.key)
                store.write(storePrefix + it.key, 0)
            }
        }
    }

    companion object {
        private const val UNIGRAM_PREFIX = "u:"
        private const val BIGRAM_PREFIX = "b:"
        private const val EMOJI_PREFIX = "e:"
        private const val DISMISSED_PREFIX = "x:"
        private const val KEPT_PREFIX = "k:"
        /** [learn] counts a word twice, as last and as previous word, so this is about three uses. */
        private const val HABIT_COUNT = 6
        private const val HABIT_LEAD = 3
        /** Dictionary frequencies go up to 254. Entries up to the first value are often misspellings. */
        private const val MISSPELLING_MAX_FREQUENCY = 60
        private const val COMMON_FREQUENCY = 150
        private const val HOOK = '\u0309'
        private const val TILDE = '\u0303'
        private val TONE_ON_FIRST_VOWEL = Regex("(o(?=.[ae])|(?<!q)u(?=.y))([\u0300\u0301\u0303\u0309\u0323])([aey])$", RegexOption.IGNORE_CASE)
        private val TONE_ON_LAST_VOWEL = Regex("(o(?=[ae])|(?<!q)u(?=y))([aey])([\u0300\u0301\u0303\u0309\u0323])$", RegexOption.IGNORE_CASE)
        private val TONE_KEYS = mapOf('\u0301' to 's', '\u0300' to 'f', HOOK to 'r', TILDE to 'x', '\u0323' to 'j')
        /** Letters repeated for emphasis, such as "alooo" or "điii". */
        private val DRAWN_OUT = Regex("(.)\\1\\1|(.)\\2$")

        /** How much likelier than everything else, as a logarithm, a word has to be to replace the typed one. */
        private const val LEAD = 2.3
        /** How likely, as a logarithm, the user means a word that is in no dictionary. */
        private const val UNKNOWN_WORD = -16.5
        /** The same for a word that only differs from others in its marks, such as "xuông". */
        private const val UNMARKED_WORD = -9.0
        /** How unlikely, as a logarithm, each mistake is. */
        private const val MISTAKE = 5.0
        private const val NEAR_MISTAKE = 4.0
        private const val FAR_MISTAKE = 9.0
        /** Lower, as leaving out all marks is a habit and no slip of the finger. */
        private const val LEFT_OUT_MARKS = 2.0

        /** Key centres in key widths, and how far around the centre fingers land. */
        private const val KEY_HEIGHT = 1.35
        private const val TOUCH_SPREAD = 0.3
        private const val MAX_NEIGHBOUR_DISTANCE = 2.4
        private val QWERTY = listOf("qwertyuiop" to 0.0, "asdfghjkl" to 0.5, "zxcvbnm" to 1.5)
        private val KEY_X = DoubleArray(26)
        private val KEY_Y = DoubleArray(26)

        init {
            for ((y, row) in QWERTY.withIndex()) for ((x, key) in row.first.withIndex()) {
                KEY_X[key - 'a'] = x + row.second
                KEY_Y[key - 'a'] = y * KEY_HEIGHT
            }
        }

        private val ConfusedInitials = listOf("s" to "x", "x" to "s", "ch" to "tr", "tr" to "ch")
        private const val COMPLETIONS_FIRST = 9
        private const val UNIGRAM_MAX = 400
        private const val BIGRAM_MAX = 1200
        private const val EMOJI_MAX = 600
        private const val MIN_EMOJI_USES = 2
        /** [learn] counts a word twice, so an emoji has to follow about one in ten uses of the word. */
        private const val MAX_WORDS_PER_EMOJI = 20
        private const val PHRASE_WEIGHT = 3
        /** Low enough that the sum of all counts still is an Int. */
        private const val MAX_IMPORTED_COUNT = 1_000_000

        /** Starter followers so first-run users still see useful next words. */
        private val SeedFollowers = mapOf(
            "đi" to listOf("chơi", "đến", "về", "đâu", "làm", "học", "ngủ"),
            "ăn" to listOf("cơm", "gì", "ngon", "chưa", "sáng", "tối"),
            "cảm" to listOf("ơn", "thấy", "động", "nhận"),
            "xin" to listOf("chào", "lỗi", "phép", "hỏi"),
            "chào" to listOf("bạn", "anh", "chị", "em", "buổi"),
            "yêu" to listOf("em", "anh", "thích", "quá"),
            "ok" to listOf("bạn", "nhé", "em", "luôn", "thôi"),
            "có" to listOf("không", "thể", "gì", "ai", "phải", "một", "việc"),
            "không" to listOf("có", "biết", "sao", "thể", "cần", "đâu"),
            "là" to listOf("gì", "một", "bạn", "anh", "em", "ai", "được"),
            "làm" to listOf("gì", "việc", "được", "xong", "cho", "nhé"),
            "về" to listOf("nhà", "đi", "rồi", "sớm", "luôn", "chưa"),
            "học" to listOf("bài", "sinh", "tốt", "đi", "xong", "nữa"),
            "ngủ" to listOf("sớm", "ngon", "đi", "thêm", "chưa"),
            "mua" to listOf("gì", "về", "cho", "thêm", "không"),
            "uống" to listOf("nước", "gì", "trà", "thêm"),
            "xem" to listOf("gì", "thử", "lại", "thêm", "nhé"),
            "nói" to listOf("gì", "chuyện", "thật", "đi", "nhé", "xong"),
            "biết" to listOf("gì", "rồi", "chưa", "đâu", "mà"),
            "muốn" to listOf("gì", "đi", "ăn", "uống", "ngủ", "nói", "hỏi", "thử"),
            "cần" to listOf("gì", "giúp", "thêm", "đổi", "mua"),
            "thích" to listOf("gì", "ăn", "uống", "đi", "quá", "lắm"),
            "đang" to listOf("làm", "đi", "học", "ăn", "ngủ", "xem", "nói"),
            "rất" to listOf("tốt", "vui", "đẹp", "ngon", "nhiều", "thích"),
            "bạn" to listOf("ơi", "có", "đi", "hôm", "nay", "nhé"),
            "anh" to listOf("ơi", "có", "đi", "nhé"),
            "em" to listOf("ơi", "có", "đi", "nhé", "muốn", "yêu"),
            "hôm" to listOf("nay", "qua", "mai", "kia", "trước"),
            "nay" to listOf("đi", "ăn", "vui", "làm", "học"),
            "mai" to listOf("đi", "học", "gặp", "làm", "về"),
            "một" to listOf("chút", "lát", "lần", "cái", "người", "việc"),
            "nhà" to listOf("tôi", "em", "mình", "bạn", "anh", "hàng"),
            "tôi" to listOf("muốn", "cần", "sẽ", "đang", "đi", "nghĩ", "thấy"),
            "mình" to listOf("đi", "ăn", "xem", "làm", "học", "về"),
            "vâng" to listOf("ạ", "cảm", "anh", "em"),
            "ơi" to listOf("bạn", "anh", "em"),
            "i" to listOf("think", "want", "need", "have", "will", "can", "am", "like", "love", "know"),
            "you" to listOf("are", "can", "want", "need", "have", "should", "know"),
            "the" to listOf("same", "best", "first", "last", "next", "other"),
            "thank" to listOf("you", "so"),
            "thanks" to listOf("for", "you", "so"),
            "hello" to listOf("there", "how", "everyone", "again"),
            "how" to listOf("are", "do", "much", "many", "long"),
            "what" to listOf("are", "is", "do", "time", "about"),
            "please" to listOf("help", "check", "let", "send", "confirm"),
            "sorry" to listOf("for", "about", "i"),
            "good" to listOf("morning", "afternoon", "night", "luck", "idea", "job"),
            "have" to listOf("a", "to", "fun", "time"),
            "want" to listOf("to", "a", "some"),
            "need" to listOf("to", "a", "help", "some"),
            "go" to listOf("to", "home", "back", "out"),
            "see" to listOf("you", "it", "that"),
            "know" to listOf("that", "what", "how"),
            "let" to listOf("me", "us", "know"),
            "can" to listOf("you", "i", "help", "we"),
            "will" to listOf("be", "do", "see"),
            "yes" to listOf("please", "of", "sure"),
            "no" to listOf("problem", "thanks", "way"),
            "it" to listOf("is", "was", "will", "works"),
            "this" to listOf("is", "one", "way"),
            "is" to listOf("it", "that", "this", "the"),
            "are" to listOf("you", "we", "there"),
            "to" to listOf("be", "do", "go", "see"),
            "for" to listOf("you", "the", "me", "your"),
            "my" to listOf("name", "friend", "family"),
            "your" to listOf("name", "help", "order"),
        )

        /** Chat spellings and names that are meant as typed. */
        private val ChatWords = setOf(
            "bik", "bít", "bok", "chs", "chx", "đag", "đell", "facebook", "fb", "gg", "gòi", "hehe", "hic", "hihi", "hok",
            "hông", "huhu", "hum", "kaka", "kbh", "khum", "klq", "kpop", "lun", "messenger", "mik", "mng", "mún", "ngta",
            "nhg", "nhma", "nhìu", "ntn", "oke", "okela", "okie", "thik", "thui", "tiktok", "trc", "trl", "ukm", "vcl",
            "vkl", "vlog", "zalo", "zậy", "zui", "zới",
        )

        /** Small fallback lexicon so typing any common prefix yields suggestions before the model has learned anything. */
        private val StarterWordsVi = listOf(
            "bạn", "ba", "bài", "bán", "bao", "bà", "bố", "buổi", "buồn",
            "các", "cái", "cảm", "cần", "cậu", "cao", "chắc", "chào", "chị", "chiều", "cho",
            "chơi", "chú", "chuyện", "chưa", "chậm", "còn", "con", "cô", "cơm", "có", "của", "cũ", "cười",
            "dài", "dễ", "đang", "đã", "đâu", "đây", "đắt", "đẹp", "đến", "để", "đi", "điện", "đó", "động",
            "đọc", "đưa", "đừng", "được", "đúng",
            "em", "gần", "gọi", "gì", "gửi", "giúp", "giỏi", "ghét", "gặp",
            "hay", "hơi", "hôm", "học", "hỏi", "hết", "hiểu",
            "ít", "kia", "khá", "khi", "không", "khỏe", "khó", "lại", "làm", "lần", "lát", "lạnh", "lấy", "lên", "lớn", "lỗi", "luôn", "là",
            "mai", "mà", "máy", "mẹ", "mệt", "mình", "mới", "mua", "muốn", "muộn", "một", "mang",
            "nay", "nào", "nên", "nhanh", "nha", "nhà", "nhắn", "nhận", "nhé", "nhiều", "nhớ", "nhỏ", "nói", "nóng", "nước", "nữa", "nghe", "nghĩ", "ngon", "người", "ngủ", "ngày",
            "ok", "ơi", "phải", "phép", "qua", "quá", "ra", "rất", "rồi", "rẻ",
            "sao", "sách", "sáng", "sẽ", "sinh", "sớm", "sợ", "thật", "thấy", "thiếu",
            "thế", "thì", "thôi", "thích", "thương", "thêm", "thử", "tại", "tối", "tốt", "tôi", "trưa", "trà", "trước", "tới",
            "uống", "ừ", "vâng", "vào", "về", "việc", "vì", "vui", "vừa", "với", "xa", "xấu", "xin", "xong", "xem", "xe",
            "yêu", "ạ",
        )

        private val StarterWordsEn = listOf(
            "about", "after", "again", "all", "also", "always", "am", "and", "another", "any", "anything", "are", "around", "ask", "at",
            "back", "bad", "be", "because", "been", "before", "better", "big", "book", "both", "boy", "but", "buy", "by",
            "call", "came", "can", "car", "care", "change", "check", "child", "come", "could",
            "day", "did", "different", "do", "does", "done", "down", "during",
            "each", "early", "easy", "eat", "end", "enough", "even", "ever", "every",
            "family", "far", "feel", "few", "find", "first", "for", "found", "from",
            "get", "girl", "give", "go", "going", "good", "got", "great", "group",
            "hand", "happy", "has", "have", "he", "head", "hello", "help", "her", "here", "high", "him", "his", "home", "house", "how",
            "idea", "if", "important", "in", "into", "is", "it", "its",
            "just", "keep", "kind", "know",
            "large", "last", "later", "learn", "leave", "left", "let", "life", "like", "little", "live", "long", "look", "lot", "love",
            "made", "make", "man", "many", "may", "me", "mean", "men", "might", "more", "most", "move", "much", "must", "my",
            "name", "need", "never", "new", "next", "no", "not", "now", "number",
            "of", "off", "often", "old", "on", "one", "only", "open", "or", "other", "our", "out", "over", "own",
            "part", "people", "place", "please", "point", "put",
            "question", "quick", "quite",
            "read", "really", "right", "run",
            "said", "same", "say", "school", "see", "seem", "set", "she", "should", "show", "side", "small", "so", "some", "something", "soon", "sound", "start", "state", "still", "stop", "story", "study", "such", "sure",
            "take", "talk", "tell", "than", "thank", "thanks", "that", "the", "their", "them", "then", "there", "these", "they", "thing", "think", "this", "those", "though", "thought", "three", "through", "time", "to", "today", "too", "try", "two",
            "under", "until", "up", "us", "use",
            "very", "wait", "want", "was", "watch", "water", "way", "we", "well", "went", "were", "what", "when", "where", "which", "while", "white", "who", "why", "will", "with", "without", "woman", "word", "work", "world", "would", "write",
            "year", "yes", "yet", "you", "young", "your",
        )

        @Volatile
        private var instance: NBoardSuggestionEngine? = null

        internal fun loaded() = instance

        fun get(context: Context): NBoardSuggestionEngine {
            return instance ?: synchronized(this) {
                val app = context.applicationContext
                instance ?: NBoardSuggestionEngine(PrefsStore(app)) { name ->
                    app.assets.open("ime/dict/$name").bufferedReader()
                }.also { instance = it }
            }
        }

        private class PrefsStore(context: Context) : NBoardSuggestionStore {
            private val prefs = context.getSharedPreferences("nboard_suggestions", Context.MODE_PRIVATE)

            override fun readAll(): Map<String, Int> {
                return prefs.all.mapNotNull { (key, value) ->
                    (value as? Int)?.let { key to it }
                }.toMap()
            }

            override fun write(key: String, value: Int) {
                prefs.edit().run { if (value == 0) remove(key) else putInt(key, value) }.apply()
            }
        }
    }
}

/** Lightweight Vietnamese-aware normalization shared by suggestions and emoji search. */
object NBoardText {
    private val combiningMarks = Regex("\\p{M}+")

    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed.replace(combiningMarks, "").replace('đ', 'd')
    }

    fun extractWords(text: String): List<String> {
        return WORD_REGEX.findAll(text).map { it.value }.toList()
    }

    fun trailingWord(text: String): String {
        if (text.isEmpty() || !text.last().isLetter()) return ""
        return extractWords(text).lastOrNull().orEmpty()
    }

    fun wordBefore(text: String): String {
        val words = extractWords(text)
        return if (text.isNotEmpty() && text.last().isLetter()) {
            words.getOrNull(words.size - 2).orEmpty()
        } else {
            words.lastOrNull().orEmpty()
        }
    }

    /** Last [count] words as one lowercase space-joined phrase, used for phrase emoji lookups. */
    fun lastWords(text: String, count: Int): String {
        val words = extractWords(text)
        return words.drop(maxOf(0, words.size - count)).joinToString(" ") { it.lowercase() }
    }

    fun isWordChar(c: Char): Boolean = c.isLetter()

    private val WORD_REGEX = Regex("[\\p{L}]+")
}
