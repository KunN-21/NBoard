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

package dev.patrickgold.florisboard.ime

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.*

class NBoardLayoutTest {
    @Test fun panelsSurviveStateRoundTrip() {
        assertEquals("SELECTION", ImeUiMode.fromInt(3).name)
        assertEquals("QUICK_SETTINGS", ImeUiMode.fromInt(4).name)
    }

    @Test fun vietnameseSymbolPagesKeepSharedRowAndDistinctPunctuation() {
        val assets = File("src/main/assets/ime/keyboard")
        val presets = Json.parseToJsonElement(assets.resolve("org.florisboard.localization/extension.json").readText())
            .jsonObject.getValue("subtypePresets").jsonArray
        val vi = presets.single { it.jsonObject["languageTag"]?.jsonPrimitive?.content == "vi-VN" }
            .jsonObject.getValue("preferred").jsonObject
        fun rows(page: String): List<String> {
            val id = vi[page]?.jsonPrimitive?.content?.substringAfter(':') ?: "western"
            val file = assets.resolve("org.florisboard.layouts/layouts/$page/$id.json")
            return Json.parseToJsonElement(file.readText()).jsonArray.map { row ->
                row.jsonArray.joinToString("") { it.jsonObject.getValue("code").jsonPrimitive.int.toChar().toString() }
            }
        }
        assertEquals(listOf("~`|•√π÷×¶∆", "@#\$%&-+()/", "*\"':;!?"), rows("symbols"))
        assertEquals(listOf("~`|•√π÷×¶∆", "£¢€¥^°={}…", "\\©®™℅[]"), rows("symbols2"))
    }
}
