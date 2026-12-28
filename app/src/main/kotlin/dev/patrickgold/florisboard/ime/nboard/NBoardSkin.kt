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

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.florisboard.lib.snygg.SnyggSelector
import org.florisboard.lib.snygg.SnyggStylesheet
import org.florisboard.lib.snygg.SnyggStylesheetEditor
import org.florisboard.lib.snygg.value.SnyggStaticColorValue
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "NBoardSkin"
private const val SKIN_DIR = "skins"
private const val SKINS_FILE = "skins.json"
// Keyboard height is typically ~260–340dp; 960x540 keeps RAM tiny (~2MB ARGB_8888) while staying sharp.
const val SKIN_IMAGE_WIDTH = 960
const val SKIN_IMAGE_HEIGHT = 540

@Serializable
enum class SkinBackgroundType { GRADIENT, IMAGE }

@Serializable
enum class SkinGradientDirection { VERTICAL, HORIZONTAL, DIAGONAL }

@Serializable
enum class SkinTextTone { AUTO, LIGHT, DARK }

/**
 * Custom keyboard skin saved locally under `filesDir/skins/`.
 * [color1] and [color2] are ARGB ints used for gradient backgrounds (and as a fallback for images).
 * [darkness] overlays black (positive) or white (negative) in -0.5..0.8 to keep key labels readable.
 */
@Serializable
data class NBoardSkin(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val backgroundType: SkinBackgroundType = SkinBackgroundType.GRADIENT,
    val color1: Int = 0xFF1F2937.toInt(),
    val color2: Int = 0xFF4F46E5.toInt(),
    val gradientDirection: SkinGradientDirection = SkinGradientDirection.DIAGONAL,
    val imageFileName: String? = null,
    val darkness: Float = 0.2f,
    val blurDp: Float = 0f,
    val keyOpacity: Float = 0.35f,
    val keyBorders: Boolean = true,
    val textTone: SkinTextTone = SkinTextTone.AUTO,
    // Mean luminance (0..1) sampled from the cropped image when saved, used for AUTO text contrast.
    val sampledLuminance: Float? = null,
) {
    /** Whether key labels should be white (`true`) or dark (`false`). */
    fun useLightText(): Boolean = when (textTone) {
        SkinTextTone.LIGHT -> true
        SkinTextTone.DARK -> false
        SkinTextTone.AUTO -> {
            val baseLum = if (backgroundType == SkinBackgroundType.IMAGE) {
                sampledLuminance ?: 0.35f
            } else {
                (Color(color1).luminance() + Color(color2).luminance()) / 2f
            }
            val effective = if (darkness >= 0f) {
                baseLum * (1f - darkness)
            } else {
                baseLum + (1f - baseLum) * (-darkness)
            }
            effective < 0.52f
        }
    }

    /**
     * Returns a copy of [base] with adaptive translucent surfaces and legible colors across keys,
     * smartbar, quick settings, selection/snippet panels, clipboard, emoji/sticker, and popups.
     * Merges into existing rules so base font sizes, shapes, paddings, and text options are preserved.
     */
    fun applyTo(base: SnyggStylesheet): SnyggStylesheet {
        val lightText = useLightText()
        val fg = if (lightText) Color.White else Color(0xFF111827)
        val fgMuted = if (lightText) Color(0xCCFFFFFF) else Color(0xB3111827)
        val fgDisabled = if (lightText) Color(0x66FFFFFF) else Color(0x55111827)
        val keyAlpha = keyOpacity.coerceIn(0f, 1f)
        val keyBg = Color.White.copy(alpha = keyAlpha * if (lightText) 0.45f else 0.78f)
        val keyBgPressed = if (lightText) {
            Color.White.copy(alpha = (keyAlpha * 0.45f + 0.22f).coerceAtMost(0.75f))
        } else {
            Color.Black.copy(alpha = 0.14f)
        }
        val modBg = if (lightText) {
            Color.White.copy(alpha = (keyAlpha * 0.30f).coerceAtMost(0.55f))
        } else {
            Color.Black.copy(alpha = (keyAlpha * 0.16f).coerceAtMost(0.22f))
        }
        val modBgPressed = if (lightText) {
            Color.White.copy(alpha = (keyAlpha * 0.30f + 0.25f).coerceAtMost(0.75f))
        } else {
            Color.Black.copy(alpha = 0.24f)
        }
        val borderCol = if (lightText) Color(0x55FFFFFF) else Color(0x28000000)
        // Adaptive surfaces shared by quick settings, selection/snippet panels, clipboard, emoji/sticker.
        val tileBg = if (lightText) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.09f)
        val surfaceBg = if (lightText) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.80f)
        val popupBg = if (lightText) Color(0xEE1F2937) else Color(0xF2FFFFFF)
        val popupFocusBg = if (lightText) Color(0x44FFFFFF) else Color(0x22000000)
        val accentBg = if (lightText) Color.White.copy(alpha = 0.90f) else Color(0xFF1F2937)
        val accentFg = if (lightText) Color(0xFF111827) else Color.White
        val spacerCol = if (lightText) Color(0x44FFFFFF) else Color(0x33000000)

        fun SnyggStylesheetEditor.styleKey(
            vararg attrs: Pair<String, List<Any>>,
            selector: SnyggSelector = SnyggSelector.NONE,
            bg: Color,
            labelColor: Color = fg,
        ) {
            merge(FlorisImeUi.Key.elementName, *attrs, selector = selector) {
                background = SnyggStaticColorValue(bg)
                foreground = SnyggStaticColorValue(labelColor)
                shadowElevation = size(0.dp)
                if (keyBorders) {
                    borderWidth = size(0.75.dp)
                    borderColor = SnyggStaticColorValue(borderCol)
                } else {
                    borderWidth = size(0.dp)
                }
            }
        }

        val modifierCodes = listOf(
            KeyCode.SHIFT,
            KeyCode.DELETE,
            KeyCode.VIEW_CHARACTERS,
            KeyCode.VIEW_SYMBOLS,
            KeyCode.VIEW_SYMBOLS2,
            KeyCode.VIEW_NUMERIC_ADVANCED,
            ','.code,
            '.'.code,
        )

        return base.edit().apply {
            // Window & Smartbar
            merge(FlorisImeUi.Window.elementName) {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.Smartbar.elementName) {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SmartbarSharedActionsToggle.elementName) {
                background = SnyggStaticColorValue(tileBg)
                foreground = SnyggStaticColorValue(fg)
                shadowElevation = size(0.dp)
            }
            merge(FlorisImeUi.SmartbarExtendedActionsToggle.elementName) {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(fgMuted)
            }
            merge(FlorisImeUi.SmartbarActionKey.elementName) {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SmartbarActionKey.elementName, selector = SnyggSelector.DISABLED) {
                foreground = SnyggStaticColorValue(fgDisabled)
            }
            merge(FlorisImeUi.SmartbarActionTile.elementName) {
                background = SnyggStaticColorValue(tileBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SmartbarActionTile.elementName, selector = SnyggSelector.DISABLED) {
                foreground = SnyggStaticColorValue(fgDisabled)
            }
            merge(FlorisImeUi.SmartbarActionsOverflowCustomizeButton.elementName) {
                background = SnyggStaticColorValue(accentBg)
                foreground = SnyggStaticColorValue(accentFg)
            }
            merge(FlorisImeUi.SmartbarActionsEditor.elementName) {
                background = SnyggStaticColorValue(popupBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SmartbarActionsEditorHeader.elementName) {
                background = SnyggStaticColorValue(tileBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SmartbarActionsEditorSubheader.elementName) {
                foreground = SnyggStaticColorValue(fgMuted)
            }
            merge(FlorisImeUi.SmartbarCandidateWord.elementName) {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SmartbarCandidateWord.elementName, selector = SnyggSelector.PRESSED) {
                background = SnyggStaticColorValue(keyBgPressed)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SmartbarCandidateClip.elementName) {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SmartbarCandidateClip.elementName, selector = SnyggSelector.PRESSED) {
                background = SnyggStaticColorValue(keyBgPressed)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SmartbarCandidateSpacer.elementName) {
                foreground = SnyggStaticColorValue(spacerCol)
            }

            // Keys & popups
            merge(FlorisImeUi.KeyHint.elementName) {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(fgMuted)
            }
            merge(FlorisImeUi.KeyPopupBox.elementName) {
                background = SnyggStaticColorValue(popupBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.KeyPopupElement.elementName, selector = SnyggSelector.FOCUS) {
                background = SnyggStaticColorValue(popupFocusBg)
            }
            styleKey(bg = keyBg)
            styleKey(selector = SnyggSelector.PRESSED, bg = keyBgPressed)
            styleKey(FlorisImeUi.Attr.Code to listOf(KeyCode.SPACE), bg = keyBg, labelColor = fgMuted)
            styleKey(FlorisImeUi.Attr.Code to modifierCodes, bg = modBg)
            styleKey(FlorisImeUi.Attr.Code to modifierCodes, selector = SnyggSelector.PRESSED, bg = modBgPressed)
            styleKey(
                FlorisImeUi.Attr.Code to listOf(KeyCode.ENTER),
                bg = if (lightText) Color.White.copy(alpha = (keyAlpha * 0.55f + 0.12f).coerceAtMost(0.55f))
                else Color.Black.copy(alpha = (keyAlpha * 0.25f + 0.08f).coerceAtMost(0.32f)),
                labelColor = fg,
            )
            styleKey(
                FlorisImeUi.Attr.Code to listOf(KeyCode.ENTER),
                selector = SnyggSelector.PRESSED,
                bg = keyBgPressed,
                labelColor = fg,
            )

            // Clipboard
            merge(FlorisImeUi.ClipboardHeader.elementName) {
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.ClipboardHeaderButton.elementName, selector = SnyggSelector.DISABLED) {
                foreground = SnyggStaticColorValue(fgDisabled)
            }
            merge(FlorisImeUi.ClipboardSubheader.elementName) {
                foreground = SnyggStaticColorValue(fgMuted)
            }
            merge(FlorisImeUi.ClipboardFilterRow.elementName) {
                background = SnyggStaticColorValue(tileBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.ClipboardFilterChip.elementName) {
                background = SnyggStaticColorValue(surfaceBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.ClipboardFilterChip.elementName, "state" to listOf("active")) {
                background = SnyggStaticColorValue(accentBg)
                foreground = SnyggStaticColorValue(accentFg)
            }
            merge(FlorisImeUi.ClipboardItem.elementName) {
                background = SnyggStaticColorValue(surfaceBg)
                foreground = SnyggStaticColorValue(fg)
                shadowElevation = size(0.dp)
            }
            merge(FlorisImeUi.ClipboardItemPopup.elementName) {
                background = SnyggStaticColorValue(popupBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.ClipboardItemActions.elementName) {
                background = SnyggStaticColorValue(popupBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.ClipboardClearAllDialog.elementName) {
                background = SnyggStaticColorValue(popupBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.ClipboardClearAllDialogButton.elementName) {
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.ClipboardHistoryDisabledButton.elementName) {
                background = SnyggStaticColorValue(accentBg)
                foreground = SnyggStaticColorValue(accentFg)
            }

            // Emoji & Sticker (Media)
            merge(FlorisImeUi.MediaEmojiSubheader.elementName) {
                foreground = SnyggStaticColorValue(fgMuted)
            }
            merge(FlorisImeUi.MediaEmojiKey.elementName) {
                background = SnyggStaticColorValue(Color.Transparent)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.MediaEmojiKey.elementName, selector = SnyggSelector.PRESSED) {
                background = SnyggStaticColorValue(keyBgPressed)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.MediaEmojiKeyPopupBox.elementName) {
                background = SnyggStaticColorValue(popupBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.MediaEmojiKeyPopupElement.elementName, selector = SnyggSelector.FOCUS) {
                background = SnyggStaticColorValue(popupFocusBg)
            }
            merge(FlorisImeUi.MediaEmojiTab.elementName) {
                foreground = SnyggStaticColorValue(fgMuted)
            }
            merge(FlorisImeUi.MediaEmojiTab.elementName, selector = SnyggSelector.FOCUS) {
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.MediaBottomRowButton.elementName) {
                foreground = SnyggStaticColorValue(fg)
            }

            // Misc panels
            merge(FlorisImeUi.IncognitoModeIndicator.elementName) {
                foreground = SnyggStaticColorValue(if (lightText) Color(0x22FFFFFF) else Color(0x14000000))
            }
            merge(FlorisImeUi.OneHandedPanel.elementName) {
                background = SnyggStaticColorValue(tileBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SubtypePanel.elementName) {
                background = SnyggStaticColorValue(popupBg)
                foreground = SnyggStaticColorValue(fg)
            }
            merge(FlorisImeUi.SubtypePanelHeader.elementName) {
                background = SnyggStaticColorValue(tileBg)
                foreground = SnyggStaticColorValue(fg)
            }
        }.build()
    }

    companion object {
        val Presets: List<NBoardSkin> = listOf(
            NBoardSkin(
                id = "preset_ocean",
                name = "Đại dương",
                color1 = 0xFF0F2027.toInt(),
                color2 = 0xFF2C5364.toInt(),
                gradientDirection = SkinGradientDirection.DIAGONAL,
                darkness = 0.0f,
                keyOpacity = 0.35f,
            ),
            NBoardSkin(
                id = "preset_sunset",
                name = "Hoàng hôn",
                color1 = 0xFFFF6B6B.toInt(),
                color2 = 0xFF556270.toInt(),
                gradientDirection = SkinGradientDirection.DIAGONAL,
                darkness = 0.1f,
                keyOpacity = 0.35f,
            ),
            NBoardSkin(
                id = "preset_aurora",
                name = "Cực quang",
                color1 = 0xFF11998E.toInt(),
                color2 = 0xFF38EF7D.toInt(),
                gradientDirection = SkinGradientDirection.HORIZONTAL,
                darkness = 0.25f,
                keyOpacity = 0.35f,
            ),
            NBoardSkin(
                id = "preset_purple",
                name = "Tím đêm",
                color1 = 0xFF2E0249.toInt(),
                color2 = 0xFFA91079.toInt(),
                gradientDirection = SkinGradientDirection.DIAGONAL,
                darkness = 0.0f,
                keyOpacity = 0.32f,
            ),
            NBoardSkin(
                id = "preset_pastel",
                name = "Hồng phấn",
                color1 = 0xFFFFDEE9.toInt(),
                color2 = 0xFFB5FFFC.toInt(),
                gradientDirection = SkinGradientDirection.DIAGONAL,
                darkness = 0.0f,
                keyOpacity = 0.55f,
                textTone = SkinTextTone.DARK,
            ),
            NBoardSkin(
                id = "preset_carbon",
                name = "Đen nhám",
                color1 = 0xFF141414.toInt(),
                color2 = 0xFF2A2A2A.toInt(),
                gradientDirection = SkinGradientDirection.VERTICAL,
                darkness = 0.0f,
                keyOpacity = 0.45f,
                keyBorders = false,
            ),
        )
    }
}

/** Manages saved skins and downscaled background images on disk. */
class NBoardSkinStore(private val context: Context) {
    private val dir = File(context.filesDir, SKIN_DIR)
    private val file = File(dir, SKINS_FILE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _skins = MutableStateFlow(load())
    val skins: StateFlow<List<NBoardSkin>> = _skins.asStateFlow()

    // Bounded 4 MB cache of decoded ARGB_8888 skin bitmaps (~2 MB each at 960x540, up to 2 entries).
    // Never recycle cached entries manually because Compose frames may still draw them.
    private val bitmapCache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = max(1, value.byteCount / 1024)
    }

    init {
        context.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    bitmapCache.evictAll()
                }
            }
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onLowMemory() {
                bitmapCache.evictAll()
            }
        })
    }

    private fun evictImageFromCache(fileName: String) {
        synchronized(bitmapCache) {
            bitmapCache.snapshot().keys.filter { it.startsWith("$fileName|") }.forEach {
                bitmapCache.remove(it)
            }
        }
    }

    /** Returns a cached ARGB_8888 skin bitmap, decoding (and software-blurring on API < 31) only on a miss. */
    fun loadSkinBitmap(fileName: String?, blurDp: Float): Bitmap? {
        if (fileName.isNullOrBlank()) return null
        val blurKey = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && blurDp > 0.5f) {
            blurDp.roundToInt()
        } else {
            0
        }
        val cacheKey = "$fileName|$blurKey"
        bitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return it }
        val file = imageFile(fileName) ?: return null
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val result = if (blurKey > 0) {
            softBlur(raw, (blurKey / 24f).coerceIn(0f, 1f)).also { blurred ->
                if (blurred !== raw) raw.recycle()
            }
        } else {
            raw
        }
        bitmapCache.put(cacheKey, result)
        return result
    }

    private fun load(): List<NBoardSkin> = runCatching {
        if (!file.exists()) return emptyList()
        json.decodeFromString<List<NBoardSkin>>(file.readText())
    }.getOrElse {
        Log.w(TAG, "Failed to read skins: ${it::class.simpleName}")
        emptyList()
    }

    private fun persist(list: List<NBoardSkin>) {
        dir.mkdirs()
        val tmp = File(dir, "$SKINS_FILE.tmp")
        tmp.writeText(json.encodeToString(list))
        if (!tmp.renameTo(file)) {
            file.writeText(json.encodeToString(list))
            tmp.delete()
        }
        _skins.value = list
    }

    fun allWithPresets(): List<NBoardSkin> = _skins.value + NBoardSkin.Presets

    fun findById(id: String): NBoardSkin? {
        if (id.isBlank()) return null
        return _skins.value.firstOrNull { it.id == id }
            ?: NBoardSkin.Presets.firstOrNull { it.id == id }
    }

    fun imageFile(fileName: String?): File? = fileName?.takeIf { it.isNotBlank() }?.let { File(dir, it) }

    fun save(skin: NBoardSkin) {
        val safeSkin = if (NBoardSkin.Presets.any { it.id == skin.id }) {
            skin.copy(id = UUID.randomUUID().toString())
        } else {
            skin
        }
        val current = _skins.value.toMutableList()
        val idx = current.indexOfFirst { it.id == safeSkin.id }
        if (idx >= 0) current[idx] = safeSkin else current.add(0, safeSkin)
        persist(current)
    }

    fun delete(id: String) {
        val current = _skins.value
        val removed = current.firstOrNull { it.id == id } ?: return
        persist(current.filterNot { it.id == id })
        removed.imageFileName?.let {
            evictImageFromCache(it)
            File(dir, it).delete()
        }
    }

    /** Writes a pre-cropped bitmap as a small JPEG under `filesDir/skins/` and returns its file name. */
    fun saveImage(bitmap: Bitmap, skinId: String): String {
        dir.mkdirs()
        val fileName = "skin_${skinId}_${System.currentTimeMillis()}.jpg"
        val out = File(dir, fileName)
        FileOutputStream(out).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
        }
        return fileName
    }

    /** Removes an unreferenced skin image after replacing or cancelling an edit. */
    fun deleteImageFile(fileName: String?) {
        if (fileName.isNullOrBlank()) return
        if (_skins.value.any { it.imageFileName == fileName }) return
        evictImageFromCache(fileName)
        File(dir, fileName).delete()
    }

    companion object {
        private const val MAX_PICKED_IMAGE_BYTES = 20L * 1024 * 1024
        private const val MAX_CACHE_KB = 4 * 1024

        @Volatile
        private var instance: NBoardSkinStore? = null

        @Volatile
        var pendingPickedImageUri: Uri? = null

        fun consumePendingPickedImageUri(): Uri? = pendingPickedImageUri.also { pendingPickedImageUri = null }

        fun get(context: Context): NBoardSkinStore =
            instance ?: synchronized(this) {
                instance ?: NBoardSkinStore(context.applicationContext).also { instance = it }
            }

        /** Decodes a picked image URI from a size-limited temp snapshot, with EXIF rotation applied. */
        fun decodeScaled(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? {
            val tmp = File(context.cacheDir, "skin_pick_${UUID.randomUUID()}.tmp")
            return try {
                val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_PICKED_IMAGE_BYTES) return null
                            output.write(buffer, 0, read)
                        }
                        total
                    }
                } ?: return null
                if (copied <= 0L) return null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tmp.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                var sample = 1
                while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val raw = BitmapFactory.decodeFile(tmp.absolutePath, opts) ?: return null
                val rotation = runCatching {
                    when (ExifInterface(tmp.absolutePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                }.getOrDefault(0f)
                if (rotation == 0f) raw else {
                    val matrix = Matrix().apply { postRotate(rotation) }
                    Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                        if (it !== raw) raw.recycle()
                    }
                }
            } catch (_: Exception) {
                null
            } finally {
                tmp.delete()
            }
        }

        /**
         * Renders the visible slice of [source] inside a viewport of size [viewportW] × [viewportH]
         * using the user's [scale] and [offsetX]/[offsetY] (in viewport pixels), scaled to
         * [SKIN_IMAGE_WIDTH] × [SKIN_IMAGE_HEIGHT].
         */
        fun cropFromTransform(
            source: Bitmap,
            viewportW: Float,
            viewportH: Float,
            scale: Float,
            offsetX: Float,
            offsetY: Float,
        ): Bitmap {
            val out = Bitmap.createBitmap(SKIN_IMAGE_WIDTH, SKIN_IMAGE_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val baseScale = max(viewportW / source.width, viewportH / source.height)
            val totalScale = baseScale * scale
            val drawnW = source.width * totalScale
            val drawnH = source.height * totalScale
            val left = (viewportW - drawnW) / 2f + offsetX
            val top = (viewportH - drawnH) / 2f + offsetY
            val sx = SKIN_IMAGE_WIDTH / viewportW
            val sy = SKIN_IMAGE_HEIGHT / viewportH
            val dst = RectF(left * sx, top * sy, (left + drawnW) * sx, (top + drawnH) * sy)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(source, null, dst, paint)
            return out
        }

        /** Computes average luminance (0..1) over a sparse grid so AUTO text adapts to bright/dark photos. */
        fun sampleLuminance(bitmap: Bitmap): Float {
            val stepX = max(1, bitmap.width / 32)
            val stepY = max(1, bitmap.height / 18)
            var sum = 0f
            var count = 0
            var y = 0
            while (y < bitmap.height) {
                var x = 0
                while (x < bitmap.width) {
                    sum += Color(bitmap.getPixel(x, y)).luminance()
                    count++
                    x += stepX
                }
                y += stepY
            }
            return if (count == 0) 0.35f else sum / count
        }

        /** Cheap downscale-and-upscale blur for API < 31 where Modifier.blur is a no-op. */
        fun softBlur(source: Bitmap, radiusFraction: Float): Bitmap {
            val clamped = radiusFraction.coerceIn(0f, 1f)
            if (clamped <= 0.02f) return source
            val factor = 1f + clamped * 14f
            val w = max(1, (source.width / factor).roundToInt())
            val h = max(1, (source.height / factor).roundToInt())
            val small = Bitmap.createScaledBitmap(source, w, h, true)
            return Bitmap.createScaledBitmap(small, source.width, source.height, true).also {
                if (small !== source && small !== it) small.recycle()
            }
        }
    }
}

/** Draws a skin's background (image or gradient) plus brightness/darkness overlay and optional blur. */
@Composable
fun NBoardSkinBackground(
    skin: NBoardSkin,
    modifier: Modifier = Modifier,
    previewBitmap: Bitmap? = null,
) {
    val context = LocalContext.current
    val store = remember(context) { NBoardSkinStore.get(context) }
    var loadedBitmap by remember(skin.imageFileName, skin.blurDp) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(skin.imageFileName, skin.blurDp, previewBitmap) {
        if (previewBitmap != null) {
            loadedBitmap = null
            return@LaunchedEffect
        }
        if (skin.backgroundType == SkinBackgroundType.IMAGE) {
            loadedBitmap = withContext(Dispatchers.IO) {
                store.loadSkinBitmap(skin.imageFileName, skin.blurDp)
            }
        } else {
            loadedBitmap = null
        }
    }

    Box(modifier = modifier) {
        val activeBitmap = previewBitmap ?: loadedBitmap
        if (skin.backgroundType == SkinBackgroundType.IMAGE && activeBitmap != null) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && skin.blurDp > 0.5f) {
                Modifier.blur(skin.blurDp.dp)
            } else {
                Modifier
            }
            Image(
                bitmap = activeBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(blurModifier),
            )
        } else {
            val c1 = Color(skin.color1)
            val c2 = Color(skin.color2)
            ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                val (start, end) = when (skin.gradientDirection) {
                    SkinGradientDirection.VERTICAL -> Offset(size.width / 2f, 0f) to Offset(size.width / 2f, size.height)
                    SkinGradientDirection.HORIZONTAL -> Offset(0f, size.height / 2f) to Offset(size.width, size.height / 2f)
                    SkinGradientDirection.DIAGONAL -> Offset.Zero to Offset(size.width, size.height)
                }
                drawRect(brush = Brush.linearGradient(listOf(c1, c2), start = start, end = end))
            }
        }
        val overlay = if (skin.darkness >= 0f) {
            Color.Black.copy(alpha = min(0.85f, skin.darkness))
        } else {
            Color.White.copy(alpha = min(0.6f, -skin.darkness))
        }
        Box(modifier = Modifier.fillMaxSize().background(overlay))
    }
}
