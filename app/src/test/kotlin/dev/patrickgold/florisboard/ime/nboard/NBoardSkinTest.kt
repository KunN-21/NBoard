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

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NBoardSkinTest {
    @Test
    fun autoTextToneFollowsBackgroundBrightness() {
        val dark = NBoardSkin(name = "dark", color1 = 0xFF111827.toInt(), color2 = 0xFF1F2937.toInt())
        val light = NBoardSkin(name = "light", color1 = 0xFFFFFFFF.toInt(), color2 = 0xFFE5E7EB.toInt(), darkness = 0f)
        val darkenedLight = light.copy(darkness = 0.7f)
        assertTrue(dark.useLightText())
        assertFalse(light.useLightText())
        assertTrue(darkenedLight.useLightText())
        assertTrue(light.copy(textTone = SkinTextTone.LIGHT).useLightText())
        assertFalse(dark.copy(textTone = SkinTextTone.DARK).useLightText())
    }

    @Test
    fun skinRoundTripsThroughJson() {
        val original = NBoardSkin(
            id = "test-1",
            name = "Biển xanh",
            backgroundType = SkinBackgroundType.IMAGE,
            imageFileName = "skin_test.jpg",
            darkness = 0.35f,
            blurDp = 8f,
            keyOpacity = 0.4f,
            keyBorders = false,
            textTone = SkinTextTone.LIGHT,
        )
        val decoded = Json.decodeFromString<NBoardSkin>(Json.encodeToString(original))
        assertEquals(original, decoded)
    }
}
