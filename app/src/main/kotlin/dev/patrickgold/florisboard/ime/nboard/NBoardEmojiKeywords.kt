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

/**
 * Vietnamese keywords for emoji suggestions and the emoji search: a small set of everyday words, and the
 * names and keywords of Unicode CLDR in emoji_vi.txt.
 */
object NBoardEmojiKeywords {
    private val keywords: Map<String, List<String>> = mapOf(
        "cười" to listOf("😂", "😄", "🤣", "😁", "😆"),
        "vui" to listOf("😄", "😊", "🥳", "😁"),
        "buồn" to listOf("😢", "😔", "🥺", "😞"),
        "khóc" to listOf("😭", "😢", "🥲"),
        "giận" to listOf("😡", "😠", "🤬"),
        "tức" to listOf("😤", "😡", "🤬"),
        "yêu" to listOf("❤️", "😍", "🥰", "😘"),
        "tim" to listOf("❤️", "🧡", "💛", "💚", "💙", "💜"),
        "thích" to listOf("👍", "❤️", "😍"),
        "chào" to listOf("👋", "😊", "🙋"),
        "vẫy" to listOf("👋", "🙋", "🤚"),
        "cảm ơn" to listOf("🙏", "🙌", "❤️"),
        "ok" to listOf("👌", "👍", "✅"),
        "đồng ý" to listOf("👍", "✅", "👌"),
        "không" to listOf("❌", "🙅", "🚫"),
        "mệt" to listOf("😩", "😫", "🥱"),
        "ngủ" to listOf("😴", "🥱", "💤"),
        "ăn" to listOf("🍚", "🍜", "😋", "🍽️"),
        "uống" to listOf("🥤", "🍺", "☕"),
        "cà phê" to listOf("☕", "🥤"),
        "bia" to listOf("🍺", "🍻"),
        "tiền" to listOf("💰", "💵", "🤑"),
        "quà" to listOf("🎁", "🎉"),
        "sinh nhật" to listOf("🎂", "🎉", "🎁"),
        "chúc mừng" to listOf("🎉", "🥳", "🎊"),
        "lửa" to listOf("🔥", "❤️‍🔥"),
        "sao" to listOf("⭐", "🌟", "✨"),
        "nắng" to listOf("☀️", "🌞", "😎"),
        "mưa" to listOf("🌧️", "☔", "🌧"),
        "mèo" to listOf("🐱", "🐈", "😺"),
        "chó" to listOf("🐶", "🐕", "🐶"),
        "hoa" to listOf("🌸", "🌹", "💐"),
        "xe" to listOf("🚗", "🏍️", "🚲"),
        "nhà" to listOf("🏠", "🏡"),
        "điện thoại" to listOf("📱", "☎️"),
        "đẹp" to listOf("😍", "✨", "👍"),
        "dễ thương" to listOf("🥰", "😊", "❤️"),
        // Two-word phrases resolved from the last two words typed, e.g. "việt nam" -> 🇻🇳.
        "việt nam" to listOf("🇻🇳"),
        "nhật bản" to listOf("🇯🇵"),
        "hàn quốc" to listOf("🇰🇷"),
        "trung quốc" to listOf("🇨🇳"),
        "thái lan" to listOf("🇹🇭"),
        "anh quốc" to listOf("🇬🇧"),
        "ấn độ" to listOf("🇮🇳"),
        "singapore" to listOf("🇸🇬"),
        "malaysia" to listOf("🇲🇾"),
        "indonesia" to listOf("🇮🇩"),
        "lào" to listOf("🇱🇦"),
        "campuchia" to listOf("🇰🇭"),
        "mỹ" to listOf("🇺🇸"),
        "pháp" to listOf("🇫🇷"),
        "đức" to listOf("🇩🇪"),
        "nga" to listOf("🇷🇺"),
        "úc" to listOf("🇦🇺"),
        "canada" to listOf("🇨🇦"),
    )

    /** Everyday emojis for [query], which may be typed without marks: "cuoi" and "cười" find 😂, "cưới" does not. */
    fun emojisFor(query: String, limit: Int = 3): List<String> {
        val typed = query.lowercase()
        val normalized = NBoardText.normalize(query)
        if (normalized.length < 2) return emptyList()
        return keywords.entries
            .filter { (key, _) ->
                val plainKey = NBoardText.normalize(key)
                when {
                    typed != normalized && !key.startsWith(typed) -> false
                    plainKey == normalized -> true
                    normalized.length < 3 -> false
                    // A phrase key only matches once the query is itself a phrase, so typing "trung"
                    // does not pop the China flag while writing "trung bình".
                    ' ' in key -> ' ' in normalized && plainKey.startsWith(normalized)
                    else -> plainKey.startsWith(normalized)
                }
            }
            .flatMap { it.value }
            .distinct()
            .take(limit)
    }

    /** Emoji by its exact name of one or two words, for suggestions. */
    fun readNames(lines: Sequence<String>): Map<String, String> = lines
        .filter { it.startsWith(NAME_MARK) }
        .associate { it.substring(1).substringBefore('\t') to it.substringAfter('\t').substringBefore(' ') }

    /** All keywords with their emojis, for the search. */
    fun readAll(lines: Sequence<String>): List<Pair<String, List<String>>> = lines
        .map { it.removePrefix(NAME_MARK).substringBefore('\t') to it.substringAfter('\t').split(' ') }
        .toList()

    /** Emojis in [all] with a word that starts with [query], best match first. */
    fun search(query: String, all: List<Pair<String, List<String>>>): List<String> {
        val typed = query.trim().lowercase()
        if (typed.isEmpty()) return emptyList()
        val normalized = NBoardText.normalize(typed)
        fun matches(keyword: String, start: String) = keyword.startsWith(start) || " $start" in keyword
        val withMarks = if (typed == normalized) emptyList() else all.filter { matches(it.first, typed) }
        val found = withMarks.ifEmpty { all.filter { matches(NBoardText.normalize(it.first), normalized) } }
            .sortedWith(compareBy(
                { NBoardText.normalize(it.first) != normalized },
                { !NBoardText.normalize(it.first).startsWith(normalized) },
                { !it.first.startsWith(typed) },
                { it.first.length },
            ))
        return (emojisFor(typed, Int.MAX_VALUE) + found.flatMap { it.second }).distinct()
    }

    const val ASSET = "emoji_vi.txt"
    private const val NAME_MARK = "="
}
