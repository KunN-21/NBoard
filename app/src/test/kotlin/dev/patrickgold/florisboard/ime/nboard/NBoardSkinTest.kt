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

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.florisboard.lib.snygg.SnyggElementRule
import org.florisboard.lib.snygg.SnyggSinglePropertySet
import org.florisboard.lib.snygg.SnyggStylesheet
import org.florisboard.lib.snygg.value.SnyggRoundedCornerDpShapeValue
import org.florisboard.lib.snygg.value.SnyggSpSizeValue
import org.florisboard.lib.snygg.value.SnyggStaticColorValue
import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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

    @Test
    fun applyToPreservesBaseFontSizesAndShapes() {
        val base = SnyggStylesheet.v2 {
            FlorisImeUi.Key.elementName {
                background = SnyggStaticColorValue(Color.White)
                foreground = SnyggStaticColorValue(Color.Black)
                fontSize = fontSize(22.sp)
                shape = roundedCorner(8.dp, 8.dp, 8.dp, 8.dp)
                shadowElevation = size(2.dp)
            }
            FlorisImeUi.Key.elementName(FlorisImeUi.Attr.Code to listOf(KeyCode.SPACE)) {
                background = SnyggStaticColorValue(Color.White)
                foreground = SnyggStaticColorValue(Color.Gray)
                fontSize = fontSize(12.sp)
            }
            FlorisImeUi.Smartbar.elementName {
                fontSize = fontSize(18.sp)
            }
            FlorisImeUi.SmartbarCandidateWord.elementName {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(Color.Black)
                fontSize = fontSize(14.sp)
            }
            FlorisImeUi.KeyHint.elementName {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(Color.Gray)
                fontSize = fontSize(12.sp)
            }
        }
        val skin = NBoardSkin.Presets.first()
        val styled = skin.applyTo(base)

        val keyRule = SnyggElementRule(elementName = FlorisImeUi.Key.elementName)
        val keyProps = styled.rules[keyRule] as? SnyggSinglePropertySet
        assertNotNull(keyProps)
        assertEquals(SnyggSpSizeValue(22.sp), keyProps.fontSize)
        assertEquals(SnyggRoundedCornerDpShapeValue(8.dp, 8.dp, 8.dp, 8.dp), keyProps.shape)
        assertEquals(0.dp, (keyProps.shadowElevation as? org.florisboard.lib.snygg.value.SnyggDpSizeValue)?.dp)

        val spaceProps = styled.rules.entries.firstOrNull { (rule, _) ->
            rule is SnyggElementRule &&
                rule.elementName == FlorisImeUi.Key.elementName &&
                rule.attributes.toString().contains("32")
        }?.value as? SnyggSinglePropertySet
        assertNotNull(spaceProps)
        assertEquals(SnyggSpSizeValue(12.sp), spaceProps.fontSize)

        val smartbarRule = SnyggElementRule(elementName = FlorisImeUi.Smartbar.elementName)
        val smartbarProps = styled.rules[smartbarRule] as? SnyggSinglePropertySet
        assertNotNull(smartbarProps)
        assertEquals(SnyggSpSizeValue(18.sp), smartbarProps.fontSize)

        val candidateRule = SnyggElementRule(elementName = FlorisImeUi.SmartbarCandidateWord.elementName)
        val candidateProps = styled.rules[candidateRule] as? SnyggSinglePropertySet
        assertNotNull(candidateProps)
        assertEquals(SnyggSpSizeValue(14.sp), candidateProps.fontSize)

        val hintRule = SnyggElementRule(elementName = FlorisImeUi.KeyHint.elementName)
        val hintProps = styled.rules[hintRule] as? SnyggSinglePropertySet
        assertNotNull(hintProps)
        assertEquals(SnyggSpSizeValue(12.sp), hintProps.fontSize)
    }
}
