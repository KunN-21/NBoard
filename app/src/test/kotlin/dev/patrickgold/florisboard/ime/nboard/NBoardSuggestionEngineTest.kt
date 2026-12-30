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

import dev.patrickgold.florisboard.ime.telex.TelexEngine
import dev.patrickgold.florisboard.ime.telex.ToneStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NBoardSuggestionEngineTest {
    private class FakeStore : NBoardSuggestionEngine.NBoardSuggestionStore {
        val values = mutableMapOf<String, Int>()
        override fun readAll() = values.toMap()
        override fun write(key: String, value: Int) {
            if (value == 0) values.remove(key) else values[key] = value
        }
    }

    private fun engine(store: FakeStore = FakeStore()) = NBoardSuggestionEngine(store) { name ->
        java.io.File("src/main/assets/ime/dict/$name").bufferedReader()
    }

    @Test
    fun autoCorrectionRequiresOneClearlyLikelierWord() {
        val engine = engine()
        engine.suggest("khonh")
        assertEquals("Không", engine.autoCorrection("Khonh"))
        for (word in listOf("bgay", "khong", "không", "KHONH", "shop", "seo")) {
            assertEquals(null, engine.autoCorrection(word), word)
        }
    }

    @Test
    fun correctsTelexKeysWithSeveralMistakes() {
        val engine = engine()
        engine.suggest("voeeic")
        for ((typed, word) in mapOf(
            "voeeic" to "việc", "Vieeic" to "Việc", "khoonmg" to "không", "tieeengs" to "tiếng",
        )) {
            // As it stands on screen when space is pressed.
            assertEquals(word, engine.autoCorrection(TelexEngine().transform(typed)), typed)
        }
        for (typed in listOf("alooo", "okeee", "heeee", "xoong")) {
            assertEquals(null, engine.autoCorrection(typed), typed)
        }
        engine.keep("voeeic")
        assertEquals(null, engine.autoCorrection("voeeic"))
    }

    @Test
    fun englishWordsCompeteWithVietnameseInsteadOfBeingBlocked() {
        val engine = engine()
        engine.suggest("a")
        for (word in listOf(
            "the", "and", "hello", "world", "shop", "phone", "photo", "text", "more", "use", "life",
            "queen", "sorry", "google", "seo",
        )) {
            assertEquals(null, engine.autoCorrection(word), word)
        }
        // "quad" is rare English, one key from the Telex spelling of "quá". After the user has committed
        // "xa quá" once, the keyboard learns the phrase and fixes the same slip.
        engine.learn("xa quá ")
        assertEquals("quá", engine.autoCorrection("quad", previous = "xa"))
        assertEquals(null, engine.autoCorrection("quad", previous = "tôi"))
        engine.keep("quad")
        assertEquals(null, engine.autoCorrection("quad", previous = "xa"))
    }

    @Test
    fun commonEnglishWordsAreKept() {
        val engine = engine()
        engine.suggest("a")
        val data = java.io.File("src/main/assets/ime/dict/data.json").readText()
        val top = Regex("\"([a-z]+)\": (\\d+)").findAll(data)
            .map { it.groupValues[1] to it.groupValues[2].toInt() }
            .sortedByDescending { it.second }.take(1000).map { it.first }.toList()
        val changed = top.filter { engine.autoCorrection(it) != null }.map { it to engine.autoCorrection(it) }
        assertTrue(changed.isEmpty(), changed.toString())
    }
    @Test
    fun aMistakeTypedOnceIsStillCorrectedUntilTheUserUndoesIt() {
        val store = FakeStore()
        val engine = engine(store)
        engine.suggest("khonh")
        engine.learn("khonh ")
        engine.learn("khonh có ")
        assertEquals("không", engine.autoCorrection("khonh"))
        engine.keep("Khonh")
        assertEquals(null, engine.autoCorrection("khonh"))
        assertEquals(null, engine(store).also { it.suggest("khonh") }.autoCorrection("khonh"))
    }

    @Test
    fun chatSpellingsAndUnmarkedWordsAreKept() {
        val engine = engine()
        engine.suggest("a")
        for (word in listOf("ko", "dc", "đc", "nhma", "trc", "oke", "zalo", "nguoi", "truong", "hoá", "hóa")) {
            assertEquals(null, engine.autoCorrection(word, previous = "tôi"), word)
        }
    }

    @Test
    fun aTouchBetweenTwoKeysDecidesWhichWordWasMeant() {
        val engine = engine()
        engine.suggest("a")
        // The b of "bhaf" was hit at its edge towards n ("nhà"), or right in the middle (maybe "bà").
        fun touches(dx: Float) = "bhaf".map { KeyTouch(it, if (it == 'b') dx else 0f, 0f) }
        assertEquals("nhà", engine.autoCorrection("bhaf", touches = touches(0.48f)))
        assertEquals(null, engine.autoCorrection("bhaf", touches = touches(0f)))
        // Touches of another word are not used.
        assertEquals(null, engine.autoCorrection("bhaf", touches = touches(0.48f).drop(1)))
    }

    @Test
    fun ambiguousMistakeFollowsTheWordTheUserTypesMost() {
        val engine = engine()
        engine.suggest("bgay")
        assertEquals(null, engine.autoCorrection("bgay"))
        for (next in List(5) { listOf("mai", "kia", "xưa") }.flatten()) {
            engine.learn("ngày ")
            engine.learn("ngày $next ")
        }
        assertEquals("ngày", engine.autoCorrection("bgay"))
        for (next in List(5) { listOf("bây", "lập", "cả") }.flatten()) {
            engine.learn("ngay ")
            engine.learn("ngay $next ")
        }
        assertEquals(null, engine.autoCorrection("bgay"))
    }

    @Test
    fun dictionaryCompletesAndPredictsWithoutOverridingPersonalWords() {
        val engine = engine()
        assertTrue(engine.suggest("điện ").any { it.text == "thoại" && !it.isCompletion })
        assertTrue(engine.suggest("Khuye").any { it.text == "Khuyến" && it.isCompletion })
        // Both ways to place the tone are the same word.
        for (word in listOf("hóa ", "hoá ")) assertTrue(engine.suggest(word).any { it.text == "đơn" }, word)
        engine.learn("điện lạnh ")
        assertEquals("lạnh", engine.suggest("điện ").first().text)
        engine.dismiss("thoại")
        assertFalse(engine.suggest("điện ").any { it.text == "thoại" })
    }

    @Test
    fun suggestsNeighbourReplacement() {
        val engine = engine()
        assertTrue(engine.suggest("Khonh").any { it.text == "Không" && it.isCompletion })
        engine.dismiss("không")
        assertFalse(engine.suggest("khonh").any { it.text == "không" })
    }

    @Test
    fun learnsNextWordFromCommittedBoundaries() {
        val store = FakeStore()
        val engine = engine(store)
        engine.learn("hôm nay đi chơi ")
        val suggestions = engine.suggest("đi ", wordLimit = 5)
        assertEquals("chơi", suggestions.first().text)
        assertTrue(engine(store).suggest("đi").any { it.text == "chơi" })
    }

    @Test
    fun suggestsWordsWithSamePrefixIgnoringAccents() {
        val engine = engine()
        engine.learn("chào bạn ")
        val texts = engine.suggest("cha").map { it.text }
        assertTrue(texts.contains("chào"))
    }

    @Test
    fun suggestsEmojiForVietnameseKeyword() {
        val engine = engine()
        val emoji = engine.suggest("cười").filter { it.kind == NBoardSuggestionKind.EMOJI }
        assertTrue(emoji.any { it.text == "😂" })
    }

    @Test
    fun suggestsFlagEmojiForTwoWordPlaceName() {
        val emoji = engine().suggest("việt nam ").filter { it.kind == NBoardSuggestionKind.EMOJI }
        assertTrue(emoji.any { it.text == "🇻🇳" })
    }

    @Test
    fun suggestsFlagEmojiWhileSecondWordIsStillBeingTyped() {
        val emoji = engine().suggest("việt na").filter { it.kind == NBoardSuggestionKind.EMOJI }
        assertTrue(emoji.any { it.text == "🇻🇳" })
    }

    @Test
    fun suggestsEmojiByItsVietnameseName() {
        fun emoji(text: String) = engine().suggest(text).filter { it.kind == NBoardSuggestionKind.EMOJI }.map { it.text }
        for (text in listOf("hóa rắn", "Rắn", "hóa rắn ")) assertEquals("🐍", emoji(text).first(), text)
        assertEquals("🌈", emoji("cầu vồng").first())
        assertEquals(emoji("hòa bình"), emoji("hoà bình"))
        for (text in listOf("hóa", "hoá", "bằng", "cưới")) assertEquals(emptyList(), emoji(text), text)
    }

    @Test
    fun emojiSearchPrefersMarksButDoesNotNeedThem() {
        val all = java.io.File("src/main/assets/ime/dict/${NBoardEmojiKeywords.ASSET}").useLines { NBoardEmojiKeywords.readAll(it) }
        for ((query, emoji) in mapOf("rắn" to "🐍", "ran" to "🐍", "cười" to "😂", "chó" to "🐶", "áo thun" to "👕")) {
            assertTrue(emoji in NBoardEmojiKeywords.search(query, all).take(8), query)
        }
        assertFalse("🐶" in NBoardEmojiKeywords.search("chợ", all))
        assertEquals(emptyList(), NBoardEmojiKeywords.search(" ", all))
    }

    @Test
    fun doesNotSuggestEmojiForShortUnrelatedWord() {
        val engine = engine()
        val emoji = engine.suggest("đi").filter { it.kind == NBoardSuggestionKind.EMOJI }
        assertTrue(emoji.isEmpty())
    }

    @Test
    fun seedFollowersAppearOnFirstRun() {
        val engine = engine()
        val texts = engine.suggest("đi").map { it.text }
        assertTrue(texts.contains("chơi"))
        assertTrue(texts.contains("đến"))
    }

    @Test
    fun dismissedSuggestionIsHiddenAndPersisted() {
        val store = FakeStore()
        val engine = engine(store)
        assertTrue(engine.suggest("đi").any { it.text == "chơi" })
        engine.dismiss("chơi")
        assertFalse(engine.suggest("đi").any { it.text == "chơi" })
        assertFalse(engine(store).suggest("đi").any { it.text == "chơi" })
    }

    @Test
    fun learnedWordsMergeWithTheHigherCount() {
        val store = FakeStore()
        val engine = engine(store)
        engine.learn("hôm nay ")
        engine.importLearned(mapOf("u:nay" to 7, "u:hôm" to 0, "u:" to 3, "b:nay\u0001đi" to 2, "x:chơi" to 1, "?:a" to 1), replace = false)
        val merged = mapOf("u:hôm" to 1, "u:nay" to 7, "b:hom\u0001nay" to 1, "b:nay\u0001đi" to 2, "x:chơi" to 1)
        assertEquals(merged, engine.exportLearned())
        assertEquals(merged, store.values)
        engine.importLearned(mapOf("u:nay" to 2), replace = false)
        assertEquals(merged, store.values)
        engine.importLearned(mapOf("u:mới" to 2), replace = true)
        assertEquals(mapOf("u:mới" to 2), engine.exportLearned())
        assertEquals(mapOf("u:mới" to 2), store.values.toMap())
        engine.importLearned((1..500).associate { "u:w$it" to it }, replace = false)
        assertEquals((101..500).associate { "u:w$it" to it }, store.values.toMap())
    }

    @Test
    fun learnsWhichEmojiFollowsWhichWords() {
        val store = FakeStore()
        val engine = engine(store)
        fun emoji(text: String, from: NBoardSuggestionEngine = engine) =
            from.suggest(text).filter { it.kind == NBoardSuggestionKind.EMOJI }.map { it.text }
        engine.learnEmoji("mình trượt rồi ", "😢")
        assertEquals("😢", emoji("Trượt rồi").first())
        assertEquals(emptyList(), emoji("xong rồi"), "one use says little about a single word")
        engine.learnEmoji("đi rồi!", "😢")
        assertEquals("😢", emoji("xong rồi").first())
        engine.learnEmoji("hóa rắn", "🪨")
        assertEquals(listOf("🪨", "🐍"), emoji("hoá rắn"))
        // Only the first of several emojis follows the words.
        val before = store.values.toMap()
        engine.learnEmoji("trượt rồi 😢", "🎉")
        engine.learnEmoji("", "🎉")
        assertEquals(before, store.values.toMap())

        assertEquals("😢", emoji("trượt rồi", engine(store)).first(), "after a restart")
        val restored = engine().apply { importLearned(engine.exportLearned(), replace = false) }
        assertEquals("😢", emoji("trượt rồi", restored).first())
        repeat(60) { engine.learn("việc$it rồi "); engine.learn("a ") }
        assertEquals(emptyList(), emoji("xong rồi"), "mostly typed without an emoji")
        engine.dismiss("😢")
        assertEquals(emptyList(), emoji("trượt rồi"))
        engine.clearLearned()
        assertEquals(mapOf("x:😢" to 1), store.values.toMap())
    }

    @Test
    fun clearingForgetsTypedWordsOnly() {
        val store = FakeStore()
        val engine = engine(store)
        engine.learn("hôm nay ")
        engine.keep("khonh")
        engine.dismiss("chơi")
        engine.clearLearned()
        assertEquals(mapOf("x:chơi" to 1), store.values.toMap())
        assertEquals(mapOf("x:chơi" to 1), engine.exportLearned())
    }

    @Test
    fun dismissedSeedsDoNotConsumeSuggestionSlots() {
        val engine = engine()
        for (word in listOf("chơi", "đến", "về", "đâu", "làm")) engine.dismiss(word)
        val texts = engine.suggest("đi", wordLimit = 5).map { it.text }
        assertTrue(texts.contains("học"), "expected later seed follower to fill the limit, got $texts")
    }

    @Test
    fun suggestsCommonPrefixBeforeAnyLearning() {
        val texts = engine().suggest("cha", wordLimit = 5).map { it.text }
        assertTrue(texts.contains("chào"), "expected starter word for prefix, got $texts")
    }

    @Test
    fun learnsEnglishWordsFromUserBoundaries() {
        val engine = engine()
        engine.learn("hello world ")
        assertTrue(engine.suggest("hel").any { it.text == "hello" })
        assertTrue(engine().suggest("hel").any { it.text == "hello" }, "starter lexicon has hello")
    }

    @Test
    fun suggestsEnglishNextWordSeeds() {
        val texts = engine().suggest("thank").map { it.text }
        assertTrue(texts.contains("you"), "got $texts")
    }

    @Test
    fun normalizationStripsVietnameseMarks() {
        assertEquals("dien thoai", NBoardText.normalize("điện thoại"))
        assertFalse(NBoardText.normalize("cười").contains("ư"))
    }

    @Test
    fun marksOnlyPrefixMatchesAsCompletionsAndKeepsCapital() {
        val completion = engine().suggest("Cha").first { it.text == "Chào" }
        assertTrue(completion.isCompletion)
        assertFalse(engine().suggest("đi").first { it.text == "chơi" }.isCompletion)
    }

    private fun words(engine: NBoardSuggestionEngine, text: String) =
        engine.suggest(text).filter { it.kind == NBoardSuggestionKind.WORD }.map { it.text }

    @Test
    fun firstThreeAreTheUsersMostFrequentNextWords() {
        val engine = engine()
        for ((word, times) in listOf("cỡ" to 1, "cười" to 4, "mệt" to 3, "gì" to 2)) {
            repeat(times) {
                engine.learn("mắc ")
                engine.learn("mắc $word ")
            }
        }
        assertEquals(listOf("cười", "mệt", "gì", "cỡ"), words(engine, "mắc ").take(4))
        assertEquals(listOf("cười", "mệt", "gì", "cỡ"), words(engine, "Mắc").take(4))
        assertEquals("Mắc", engine.suggest("Mắc").first().follows)
        assertEquals(null, engine.suggest("mắc ").first().follows)
    }

    @Test
    fun wordsThatOnlyDifferInMarksAreSeparateSuggestions() {
        val engine = engine()
        assertTrue(words(engine, "co").containsAll(listOf("có", "cô")))
        engine.dismiss("có")
        assertFalse("có" in words(engine, "co"))
        assertTrue("cô" in words(engine, "co"))
    }

    @Test
    fun previousWordDecidesTheCompletion() {
        val engine = engine()
        engine.learn("bị khùng ")
        assertEquals("khùng", words(engine, "bị kh").first())
        assertEquals("không", words(engine, "kh").first { it != "khùng" })
    }

    @Test
    fun marksAlreadyTypedAreRespected() {
        assertTrue(words(engine(), "đ").all { it.startsWith("đ") })
    }

    @Test
    fun oneEmojiTakesTheThirdPlace() {
        val list = engine().suggest("mắc cười")
        assertEquals(NBoardSuggestionKind.EMOJI, list[2].kind)
        assertTrue(list.take(2).all { it.kind == NBoardSuggestionKind.WORD })
    }

    @Test
    fun strongCorrectionFixesSpellingAndPicksByContext() {
        val engine = engine()
        engine.suggest("a")
        for ((typed, expected) in listOf("giử" to "giữ", "Nhửng" to "Những", "chuyễn" to "chuyển")) {
            assertEquals(null, engine.autoCorrection(typed), typed)
            assertEquals(expected, engine.autoCorrection(typed, strong = true), typed)
        }
        for (word in listOf("sửa", "sữa", "nghỉ", "nghĩ", "shop", "seo", "GIỬ")) {
            assertEquals(null, engine.autoCorrection(word, strong = true), word)
        }
        engine.learn("ăn ngay ")
        assertEquals("ngay", engine.autoCorrection("bgay", previous = "ăn", strong = true))
        engine.keep("giử")
        assertEquals(null, engine.autoCorrection("giử", strong = true))
    }

    @Test
    fun learningANewWordWhenTheListIsFullKeepsIt() {
        val engine = engine()
        val letters = 'a'..'z'
        val all = letters.flatMap { a -> letters.map { b -> "q$a$b" } }.take(400)
        repeat(2) { for (word in all) engine.learn("$word ") }
        engine.learn("zqmoi ")
        assertTrue("zqmoi" in words(engine, "zqm"))
    }

    @Test
    fun aCommonWordFillsThePanelBeforeAnythingIsLearned() {
        val words = engine().suggest("mắc ").filter { it.kind == NBoardSuggestionKind.WORD }.map { it.text }
        assertTrue(words.size >= 9, words.toString())
        assertTrue("kẹt" in words && "lỗi" in words, words.toString())
    }

    @Test
    fun wordsFollowTheChosenToneStyle() {
        fun words(text: String, style: ToneStyle) =
            engine().suggest(text, toneStyle = style).filter { it.kind == NBoardSuggestionKind.WORD }.map { it.text }
        assertTrue("khỏe" in words("khoe", ToneStyle.OLD))
        val new = words("khoe", ToneStyle.NEW)
        assertTrue("khoẻ" in new && "khỏe" !in new, new.toString())
        // The word itself is no suggestion, only because the dictionary spells it the other way.
        assertTrue("khoẻ" !in words("khoẻ", ToneStyle.NEW))
        assertTrue("Khoẻ" in words("Khoe", ToneStyle.NEW))
        // Names in the user's own dictionary keep their spelling.
        assertEquals("Hoà", engine().suggest("Ho", personalWords = listOf("Hoà")).first().text)
        val engine = engine().apply { suggest("") }
        assertEquals("khỏe", engine.autoCorrection("khpẻ"))
        assertEquals("khoẻ", engine.autoCorrection("khpẻ", toneStyle = ToneStyle.NEW))
    }

    @Test
    fun wordsFromThePersonalDictionaryComeFirst() {
        val words = engine().suggest("Khu", personalWords = listOf("Khuê Văn", "Nakhu")).map { it.text }
        assertEquals("Khuê Văn", words.first())
        assertFalse("Nakhu" in words)
    }
}
