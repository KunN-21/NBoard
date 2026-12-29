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

class TelexEngineTest {
    private val english = setOf("coffee", "google", "user", "popeye", "thanks")
    private val old = TelexEngine(ToneStyle.OLD, english)
    private val new = TelexEngine(ToneStyle.NEW, english)

    @Test
    fun baseLetters() {
        assertEquals("tiếng", old.transform("tieengs"))
    }

    @Test
    fun capsLockKeepsUppercase() {
        assertEquals("TIẾNG", old.transform("TIEENGS"))
        assertEquals("Đ", old.transform("DD"))
    }

    @Test
    fun titlecaseKeepsFirstLetterUppercase() {
        assertEquals("Tiếng", old.transform("Tieengs"))
    }

    @Test
    fun oldToneStyle() {
        assertEquals("hòa", old.transform("hoaf"))
        assertEquals("thúy", old.transform("thuys"))
    }

    @Test
    fun newToneStyle() {
        assertEquals("hoà", new.transform("hoaf"))
        assertEquals("thuý", new.transform("thuys"))
    }

    @Test
    fun toneMovesWhenFinalConsonantArrives() {
        assertEquals("hoàn", old.transform("hoafn"))
    }

    @Test
    fun wAtWordStartStays() {
        assertEquals("web", old.transform("web"))
        assertEquals("wifi", old.transform("wifi"))
    }

    @Test
    fun englishWordsStay() {
        listOf("coffee", "google", "user", "popeye", "thanks").forEach {
            assertEquals(it, old.transform(it))
        }
    }

    @Test
    fun telexEscapes() {
        assertEquals("đ", old.transform("dd"))
        assertEquals("ấ", old.transform("aas"))
        assertEquals("ướng", old.transform("uowngs"))
    }

    @Test
    fun abbreviationsKeepTheirBarredD() {
        mapOf(
            "ddc" to "đc", "Ddc" to "Đc", "ddt" to "đt", "ddk" to "đk", "ddb" to "đb", "dds" to "đs", "ddz" to "đz",
            "sddt" to "sđt", "vdd" to "vđ", "vddv" to "vđv", "gdd" to "gđ", "HDDQT" to "HĐQT", "ddkys" to "đký",
        ).forEach { (keys, expected) -> assertEquals(expected, old.transform(keys), keys) }
    }

    @Test
    fun mixedAbbreviationsAndEscapes() {
        mapOf("vddeef" to "vđề", "bdds" to "bđs", "hdd" to "hđ", "hddd" to "hdd", "ddd" to "dd").forEach { (keys, expected) ->
            assertEquals(expected, old.transform(keys), keys)
        }
    }

    @Test
    fun quAndGiDoNotCarryTheTone() {
        mapOf(
            "quas" to "quá", "quar" to "quả", "quys" to "quý", "giaf" to "già", "gias" to "giá", "gif" to "gì",
            "quays" to "quáy", "giaos" to "giáo", "quyeenr" to "quyển", "muaf" to "mùa", "cuar" to "của",
        ).forEach { (keys, expected) -> assertEquals(expected, old.transform(keys), keys) }
    }

    @Test
    fun laterToneReplacesTheEarlierOne() {
        mapOf(
            "chaanfs" to "chấn", "chaansfrxj" to "chận", "chaanfz" to "chân",
            // The word was already in the text, so its tone is part of the letters.
            "chầns" to "chấn", "chấnf" to "chần", "Chấnz" to "Chân", "CHẤNF" to "CHẦN", "ngườis" to "ngưới",
            "hòan" to "hoàn", "chấk" to "chấk",
        ).forEach { (keys, expected) -> assertEquals(expected, old.transform(keys), keys) }
    }

    @Test
    fun wordsWithoutBarredDAreLeftAlone() {
        listOf("add", "odd", "ko", "kB", "pdf", "ntn", "zalo", "zoo").forEach { assertEquals(it, old.transform(it)) }
        assertEquals("DDR", old.transform("DDDR"))
    }

    @Test
    fun removeToneWithZ() {
        assertEquals("hoa", old.transform("hoafz"))
    }

    @Test
    fun toneKeyBeforeFirstVowelStaysConsonant() {
        assertEquals("seo", old.transform("seo"))
        assertEquals("xe", old.transform("xe"))
        assertEquals("séo", old.transform("seos"))
    }

    private fun check(vararg cases: Pair<String, String>) =
        cases.forEach { (keys, expected) -> assertEquals(expected, old.transform(keys), keys) }

    @Test
    fun marksMayBeTypedAtTheEndOfTheWord() = check(
        "nguoiwf" to "người", "cuoiwf" to "cười", "giuongwf" to "giường", "dduocwj" to "được", "duocwdj" to "được",
        "guiwr" to "gửi", "muaw" to "mưa", "luuw" to "lưu", "huouw" to "hươu", "chana" to "chân", "vietej" to "việt",
        "toio" to "tôi", "totos" to "tốt", "dads" to "đá", "deudef" to "đều", "tiengse" to "tiếng", "dod" to "đo", "Dangd" to "Đang",
    )

    @Test
    fun hornsSpreadOverUo() = check(
        "cuwoif" to "cười", "thuowr" to "thuở", "thuowngf" to "thường", "dduwowcj" to "được", "hoawcj" to "hoặc",
        "quawng" to "quăng", "quow" to "quơ",
    )

    @Test
    fun wAfterConsonantsTypesU() = check("nhw" to "như", "tw" to "tư", "twf" to "từ", "tww" to "tw")

    @Test
    fun repeatedKeyUndoesTheMark() = check(
        "tesst" to "test", "chaanss" to "châns", "boxx" to "box", "xooong" to "xoong", "uww" to "uw", "aaa" to "aa",
        "quasaaa" to "quáaa",
    )

    @Test
    fun repeatedLettersStretchTheWord() = check(
        "ddejppp" to "đẹppp", "owiii" to "ơiii", "chaofooo" to "chàoooo", "roofiii" to "rồiii",
    )

    @Test
    fun repeatedToneStaysCancelledWhenTypingMore() = check(
        "sorry" to "sory", "password" to "pasword", "office" to "ofice", "lesson" to "leson",
        "tests" to "tets", "lists" to "lits", "Orrs" to "Ors",
    )

    @Test
    fun toneSurvivesStopCoda() = check(
        "text" to "tẽt", "next" to "nẽt", "left" to "lèt", "soft" to "sòt", "port" to "pỏt",
    )

    @Test
    fun repeatedDCanRestoreBarredD() = check("dddd" to "đd", "ddidd" to "đid", "DDDD" to "ĐD")

    @Test
    fun secondHornCompletesTheVowelPair() = check("uow" to "uơ", "uoww" to "ươ", "uowng" to "ương")

    @Test
    fun literalZKeepsVowelMarks() = check("aaz" to "âz", "aasz" to "â", "az" to "az")

    @Test
    fun oeKeepsTelexMarksWithoutWordBlocks() = check(
        "more" to "mỏe", "morre" to "more", "does" to "dóe", "goes" to "góe", "moes" to "móe", "moer" to "mỏe",
    )
    @Test
    fun wordsThatAreNoSyllableStay() = listOf(
        "teams", "easy", "apps", "news",
        "dead", "canada", "two", "eye", "life", "use",
        "size", "lazy", "pizza", "referee", "dude", "sweet",
    ).forEach { assertEquals(it, old.transform(it)) }

    @Test
    fun abbreviatedFinalGKeepsMarksInEitherOrder() = check(
        "ddarg" to "đảg", "ddagr" to "đảg", "Ddarg" to "Đảg", "DDAGR" to "ĐẢG",
        "ddawgj" to "đặg", "dduogwf" to "đườg", "ddangr" to "đảng",
        "dagr" to "dảg", "khogw" to "khơg", "tieegs" to "tiếg", "ddahr" to "đahr",
        "thanhks" to "thanhks",
    )

    @Test
    fun dakLak() = check("ddawks" to "đắk", "lawks" to "lắk", "dakwsd" to "đắk", "lakws" to "lắk", "yaks" to "yaks")

    /** As in Gboard: the Vietnamese word comes first, and repeating the key gives the English one. */
    @Test
    fun repeatedKeyGivesTheEnglishWord() = check(
        "did" to "đi", "didd" to "did", "đid" to "did", "Didd" to "Did", "ddid" to "did", "dad" to "đa", "dadd" to "dad",
        "data" to "dât", "dataa" to "data", "photo" to "phôt", "piece" to "piêc", "piecee" to "piece",
        "theme" to "thêm", "themee" to "theme", "photos" to "phốt", "photoos" to "photos", "mama" to "mâm", "mamaa" to "mama",
        "logoo" to "logo", "dogss" to "dogs", "ddojcd" to "dọcd",
    )

    @Test
    fun lettersMayFollowALateMark() = check(
        "dodots" to "đốt", "dodost" to "đốt", "dudoiws" to "đưới", "khonog" to "không", "dudocwj" to "được",
        "thuonwgf" to "thường", "awkward" to "awkward",
    )
}
