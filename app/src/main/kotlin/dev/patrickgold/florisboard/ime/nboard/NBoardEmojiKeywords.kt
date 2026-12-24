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
 * Small Vietnamese keyword set for emoji suggestions and the emoji search. The bundled emoji data
 * only carries English names, which are useless when the user types Vietnamese.
 */
object NBoardEmojiKeywords {
    private val keywords: Map<String, List<String>> = mapOf(
        "cuoi" to listOf("😂", "😄", "🤣", "😁", "😆"),
        "vui" to listOf("😄", "😊", "🥳", "😁"),
        "buon" to listOf("😢", "😔", "🥺", "😞"),
        "khoc" to listOf("😭", "😢", "🥲"),
        "gian" to listOf("😡", "😠", "🤬"),
        "tuc" to listOf("😤", "😡", "🤬"),
        "yeu" to listOf("❤️", "😍", "🥰", "😘"),
        "tim" to listOf("❤️", "🧡", "💛", "💚", "💙", "💜"),
        "thich" to listOf("👍", "❤️", "😍"),
        "chao" to listOf("👋", "😊", "🙋"),
        "vay" to listOf("👋", "🙋", "🤚"),
        "cam on" to listOf("🙏", "🙌", "❤️"),
        "ok" to listOf("👌", "👍", "✅"),
        "dong y" to listOf("👍", "✅", "👌"),
        "khong" to listOf("❌", "🙅", "🚫"),
        "met" to listOf("😩", "😫", "🥱"),
        "ngu" to listOf("😴", "🥱", "💤"),
        "an" to listOf("🍚", "🍜", "😋", "🍽️"),
        "uong" to listOf("🥤", "🍺", "☕"),
        "ca phe" to listOf("☕", "🥤"),
        "bia" to listOf("🍺", "🍻"),
        "tien" to listOf("💰", "💵", "🤑"),
        "qua" to listOf("🎁", "🎉"),
        "sinh nhat" to listOf("🎂", "🎉", "🎁"),
        "chuc mung" to listOf("🎉", "🥳", "🎊"),
        "lua" to listOf("🔥", "❤️‍🔥"),
        "sao" to listOf("⭐", "🌟", "✨"),
        "nang" to listOf("☀️", "🌞", "😎"),
        "mua" to listOf("🌧️", "☔", "🌧"),
        "meo" to listOf("🐱", "🐈", "😺"),
        "cho" to listOf("🐶", "🐕", "🐶"),
        "hoa" to listOf("🌸", "🌹", "💐"),
        "xe" to listOf("🚗", "🏍️", "🚲"),
        "nha" to listOf("🏠", "🏡"),
        "dien thoai" to listOf("📱", "☎️"),
        "dep" to listOf("😍", "✨", "👍"),
        "de thuong" to listOf("🥰", "😊", "❤️"),
        // Two-word phrases resolved from the last two words typed, e.g. "việt nam" -> 🇻🇳.
        "viet nam" to listOf("🇻🇳"),
        "nhat ban" to listOf("🇯🇵"),
        "han quoc" to listOf("🇰🇷"),
        "trung quoc" to listOf("🇨🇳"),
        "thai lan" to listOf("🇹🇭"),
        "anh quoc" to listOf("🇬🇧"),
        "an do" to listOf("🇮🇳"),
        "singapore" to listOf("🇸🇬"),
        "malaysia" to listOf("🇲🇾"),
        "indonesia" to listOf("🇮🇩"),
        "lao" to listOf("🇱🇦"),
        "campuchia" to listOf("🇰🇭"),
        "my" to listOf("🇺🇸"),
        "phap" to listOf("🇫🇷"),
        "duc" to listOf("🇩🇪"),
        "nga" to listOf("🇷🇺"),
        "uc" to listOf("🇦🇺"),
        "canada" to listOf("🇨🇦"),
    )

    fun emojisFor(query: String, limit: Int = 3): List<String> {
        val normalized = NBoardText.normalize(query)
        if (normalized.length < 2) return emptyList()
        return keywords.entries
            .filter { (key, _) ->
                when {
                    key == normalized -> true
                    normalized.length < 3 -> false
                    // A phrase key only matches once the query is itself a phrase, so typing "trung"
                    // does not pop the China flag while writing "trung bình".
                    ' ' in key -> ' ' in normalized && key.startsWith(normalized)
                    else -> key.startsWith(normalized)
                }
            }
            .flatMap { it.value }
            .distinct()
            .take(limit)
    }
}
