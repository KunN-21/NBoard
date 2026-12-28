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

package dev.patrickgold.florisboard.app.settings.theme

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.ime.nboard.NBoardSkin
import dev.patrickgold.florisboard.ime.nboard.NBoardSkinBackground
import dev.patrickgold.florisboard.ime.nboard.NBoardSkinStore
import dev.patrickgold.florisboard.ime.nboard.SkinBackgroundType
import dev.patrickgold.florisboard.ime.nboard.SkinGradientDirection
import dev.patrickgold.florisboard.ime.nboard.SkinTextTone
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.model.observeAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.florisboard.lib.compose.stringRes
import java.util.UUID
import kotlin.math.max

private val PaletteColors = listOf(
    0xFF0F172A.toInt(),
    0xFF1F2937.toInt(),
    0xFF334155.toInt(),
    0xFF4F46E5.toInt(),
    0xFF2563EB.toInt(),
    0xFF0891B2.toInt(),
    0xFF059669.toInt(),
    0xFF65A30D.toInt(),
    0xFFD97706.toInt(),
    0xFFEA580C.toInt(),
    0xFFDC2626.toInt(),
    0xFFDB2777.toInt(),
    0xFF9333EA.toInt(),
    0xFFFFDEE9.toInt(),
    0xFFB5FFFC.toInt(),
    0xFFF8FAFC.toInt(),
)

private val PreviewKeys = listOf(
    listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"),
    listOf("A", "S", "D", "F", "G", "H", "J", "K", "L"),
    listOf("Z", "X", "C", "V", "B", "N", "M"),
)

@Composable
fun SkinManagerScreen() = FlorisScreen {
    title = stringRes(R.string.settings__skin__title)
    previewFieldVisible = true

    val context = LocalContext.current
    val navController = LocalNavController.current
    val prefs by FlorisPreferenceStore
    val scope = rememberCoroutineScope()
    val store = remember(context) { NBoardSkinStore.get(context) }
    val customSkins by store.skins.collectAsState()
    val activeSkinId by prefs.theme.activeSkinId.observeAsState()

    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            NBoardSkinStore.pendingPickedImageUri = uri
            navController.navigate(Routes.Settings.SkinEditor(skinId = null))
        }
    }

    content {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringRes(R.string.skin__new_from_photo), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { navController.navigate(Routes.Settings.SkinEditor(skinId = null)) },
                ) {
                    Icon(Icons.Default.Gradient, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringRes(R.string.skin__new_gradient), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Default (disable custom skin)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { scope.launch { prefs.theme.activeSkinId.set("") } },
                shape = RoundedCornerShape(14.dp),
                border = if (activeSkinId.isBlank()) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Palette, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringRes(R.string.skin__default), fontWeight = FontWeight.Medium)
                        Text(
                            stringRes(R.string.skin__default_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (activeSkinId.isBlank()) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (customSkins.isNotEmpty()) {
                Text(
                    stringRes(R.string.skin__my_skins),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    customSkins.chunked(2).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { skin ->
                                SkinCard(
                                    skin = skin,
                                    selected = activeSkinId == skin.id,
                                    editable = true,
                                    modifier = Modifier.weight(1f),
                                    onSelect = { scope.launch { prefs.theme.activeSkinId.set(skin.id) } },
                                    onEdit = {
                                        navController.navigate(Routes.Settings.SkinEditor(skinId = skin.id))
                                    },
                                    onDelete = {
                                        scope.launch {
                                            store.delete(skin.id)
                                            if (activeSkinId == skin.id) {
                                                prefs.theme.activeSkinId.set("")
                                            }
                                        }
                                    },
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Text(
                stringRes(R.string.skin__presets),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NBoardSkin.Presets.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { skin ->
                            SkinCard(
                                skin = skin,
                                selected = activeSkinId == skin.id,
                                editable = false,
                                modifier = Modifier.weight(1f),
                                onSelect = { scope.launch { prefs.theme.activeSkinId.set(skin.id) } },
                                onEdit = {},
                                onDelete = {},
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SkinCard(
    skin: NBoardSkin,
    selected: Boolean,
    editable: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(14.dp),
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        tonalElevation = 1.dp,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)),
            ) {
                NBoardSkinBackground(skin = skin, modifier = Modifier.fillMaxSize())
                MiniKeyboardOverlay(skin = skin, modifier = Modifier.fillMaxSize().padding(6.dp))
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    skin.name,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
                if (editable) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniKeyboardOverlay(skin: NBoardSkin, modifier: Modifier = Modifier) {
    val lightText = skin.useLightText()
    val fg = if (lightText) Color.White else Color(0xFF111827)
    val keyBase = if (lightText) Color.White else Color.Black
    val keyBg = keyBase.copy(alpha = skin.keyOpacity.coerceIn(0f, 1f) * if (lightText) 0.45f else 0.25f)
    val borderColor = if (lightText) Color(0x55FFFFFF) else Color(0x33000000)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PreviewKeys.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
            ) {
                row.forEach { ch ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(18.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(keyBg)
                            .then(
                                if (skin.keyBorders) {
                                    Modifier.border(0.5.dp, borderColor, RoundedCornerShape(3.dp))
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(ch, color = fg, fontSize = 8.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun SkinEditorScreen(skinId: String?) = FlorisScreen {
    title = stringRes(R.string.settings__skin_editor__title)
    previewFieldVisible = false

    val context = LocalContext.current
    val navController = LocalNavController.current
    val prefs by FlorisPreferenceStore
    val scope = rememberCoroutineScope()
    val store = remember(context) { NBoardSkinStore.get(context) }

    val initialImageUri = remember { NBoardSkinStore.consumePendingPickedImageUri() }
    val existing = remember(skinId) {
        skinId?.let { id -> store.skins.value.firstOrNull { it.id == id } }
    }
    val newId = remember(existing) { existing?.id ?: UUID.randomUUID().toString() }

    var name by remember { mutableStateOf(existing?.name ?: "Skin mới") }
    var bgType by remember {
        mutableStateOf(
            when {
                initialImageUri != null -> SkinBackgroundType.IMAGE
                existing != null -> existing.backgroundType
                else -> SkinBackgroundType.GRADIENT
            }
        )
    }
    var color1 by remember { mutableStateOf(existing?.color1 ?: 0xFF1F2937.toInt()) }
    var color2 by remember { mutableStateOf(existing?.color2 ?: 0xFF4F46E5.toInt()) }
    var direction by remember { mutableStateOf(existing?.gradientDirection ?: SkinGradientDirection.DIAGONAL) }
    var darkness by remember { mutableFloatStateOf(existing?.darkness ?: if (bgType == SkinBackgroundType.IMAGE) 0.25f else 0f) }
    var blurDp by remember { mutableFloatStateOf(existing?.blurDp ?: 0f) }
    var keyOpacity by remember { mutableFloatStateOf(existing?.keyOpacity ?: 0.35f) }
    var keyBorders by remember { mutableStateOf(existing?.keyBorders ?: true) }
    var textTone by remember { mutableStateOf(existing?.textTone ?: SkinTextTone.AUTO) }

    var pickedUri by remember { mutableStateOf(initialImageUri) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cropScale by remember { mutableFloatStateOf(1f) }
    var cropOffsetX by remember { mutableFloatStateOf(0f) }
    var cropOffsetY by remember { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            pickedUri = uri
            bgType = SkinBackgroundType.IMAGE
            cropScale = 1f
            cropOffsetX = 0f
            cropOffsetY = 0f
        }
    }

    LaunchedEffect(pickedUri) {
        val uri = pickedUri ?: return@LaunchedEffect
        sourceBitmap = withContext(Dispatchers.IO) { NBoardSkinStore.decodeScaled(context, uri) }
    }

    val draftSkin = NBoardSkin(
        id = newId,
        name = name.trim().ifEmpty { "Skin mới" },
        backgroundType = bgType,
        color1 = color1,
        color2 = color2,
        gradientDirection = direction,
        imageFileName = existing?.imageFileName,
        darkness = darkness,
        blurDp = blurDp,
        keyOpacity = keyOpacity,
        keyBorders = keyBorders,
        textTone = textTone,
    )

    content {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Live preview & pan/zoom crop viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .clipToBounds()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(bgType, sourceBitmap) {
                        if (bgType != SkinBackgroundType.IMAGE || sourceBitmap == null) return@pointerInput
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (cropScale * zoom).coerceIn(1f, 4f)
                            val bmp = sourceBitmap ?: return@detectTransformGestures
                            val vw = viewportSize.width.toFloat().coerceAtLeast(1f)
                            val vh = viewportSize.height.toFloat().coerceAtLeast(1f)
                            val baseScale = max(vw / bmp.width, vh / bmp.height)
                            val drawnW = bmp.width * baseScale * newScale
                            val drawnH = bmp.height * baseScale * newScale
                            val maxX = max(0f, (drawnW - vw) / 2f)
                            val maxY = max(0f, (drawnH - vh) / 2f)
                            cropScale = newScale
                            cropOffsetX = (cropOffsetX + pan.x).coerceIn(-maxX, maxX)
                            cropOffsetY = (cropOffsetY + pan.y).coerceIn(-maxY, maxY)
                        }
                    },
            ) {
                val bmp = sourceBitmap
                if (bgType == SkinBackgroundType.IMAGE && bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = cropScale
                                scaleY = cropScale
                                translationX = cropOffsetX
                                translationY = cropOffsetY
                            },
                    )
                    val overlay = if (darkness >= 0f) {
                        Color.Black.copy(alpha = darkness.coerceAtMost(0.85f))
                    } else {
                        Color.White.copy(alpha = (-darkness).coerceAtMost(0.6f))
                    }
                    Box(Modifier.fillMaxSize().background(overlay))
                } else {
                    NBoardSkinBackground(skin = draftSkin, modifier = Modifier.fillMaxSize())
                }
                MiniKeyboardOverlay(skin = draftSkin, modifier = Modifier.fillMaxSize().padding(12.dp))
            }

            if (bgType == SkinBackgroundType.IMAGE && sourceBitmap != null) {
                Text(
                    stringRes(R.string.skin__crop_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringRes(R.string.skin__name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Background type chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = bgType == SkinBackgroundType.GRADIENT,
                    onClick = { bgType = SkinBackgroundType.GRADIENT },
                    label = { Text(stringRes(R.string.skin__type_gradient)) },
                )
                FilterChip(
                    selected = bgType == SkinBackgroundType.IMAGE,
                    onClick = {
                        bgType = SkinBackgroundType.IMAGE
                        if (sourceBitmap == null && existing?.imageFileName == null) {
                            pickImage.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    label = { Text(stringRes(R.string.skin__type_image)) },
                )
                if (bgType == SkinBackgroundType.IMAGE) {
                    OutlinedButton(
                        onClick = {
                            pickImage.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    ) {
                        Text(stringRes(R.string.skin__pick_photo))
                    }
                }
            }

            if (bgType == SkinBackgroundType.GRADIENT) {
                ColorRow(stringRes(R.string.skin__color_1), color1) { color1 = it }
                ColorRow(stringRes(R.string.skin__color_2), color2) { color2 = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        SkinGradientDirection.VERTICAL to R.string.skin__dir_vertical,
                        SkinGradientDirection.HORIZONTAL to R.string.skin__dir_horizontal,
                        SkinGradientDirection.DIAGONAL to R.string.skin__dir_diagonal,
                    ).forEach { (dir, label) ->
                        FilterChip(
                            selected = direction == dir,
                            onClick = { direction = dir },
                            label = { Text(stringRes(label)) },
                        )
                    }
                }
            }

            SliderRow(
                label = stringRes(R.string.skin__darkness),
                valueText = "${(darkness * 100).toInt()}%",
                value = darkness,
                range = -0.5f..0.8f,
                onValueChange = { darkness = it },
            )
            if (bgType == SkinBackgroundType.IMAGE) {
                SliderRow(
                    label = stringRes(R.string.skin__blur),
                    valueText = "${blurDp.toInt()} dp",
                    value = blurDp,
                    range = 0f..20f,
                    onValueChange = { blurDp = it },
                )
            }
            SliderRow(
                label = stringRes(R.string.skin__key_opacity),
                valueText = "${(keyOpacity * 100).toInt()}%",
                value = keyOpacity,
                range = 0f..1f,
                onValueChange = { keyOpacity = it },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringRes(R.string.skin__key_borders), modifier = Modifier.weight(1f))
                Switch(checked = keyBorders, onCheckedChange = { keyBorders = it })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    SkinTextTone.AUTO to R.string.skin__text_auto,
                    SkinTextTone.LIGHT to R.string.skin__text_light,
                    SkinTextTone.DARK to R.string.skin__text_dark,
                ).forEach { (tone, label) ->
                    FilterChip(
                        selected = textTone == tone,
                        onClick = { textTone = tone },
                        label = { Text(stringRes(label)) },
                    )
                }
            }

            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        val oldImage = existing?.imageFileName
                        val savedResult = if (bgType == SkinBackgroundType.IMAGE && sourceBitmap != null) {
                            withContext(Dispatchers.IO) {
                                val bmp = sourceBitmap!!
                                val vw = viewportSize.width.toFloat().coerceAtLeast(160f)
                                val vh = viewportSize.height.toFloat().coerceAtLeast(90f)
                                val cropped = NBoardSkinStore.cropFromTransform(
                                    bmp, vw, vh, cropScale, cropOffsetX, cropOffsetY
                                )
                                val lum = NBoardSkinStore.sampleLuminance(cropped)
                                val fileName = store.saveImage(cropped, newId).also {
                                    if (cropped !== bmp) cropped.recycle()
                                }
                                fileName to lum
                            }
                        } else if (bgType == SkinBackgroundType.IMAGE) {
                            oldImage to existing?.sampledLuminance
                        } else {
                            null to null
                        }
                        val (savedImageName, sampledLum) = savedResult
                        if (bgType == SkinBackgroundType.IMAGE && savedImageName == null) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.skin__need_photo),
                                Toast.LENGTH_SHORT,
                            ).show()
                            return@launch
                        }
                        val finalSkin = draftSkin.copy(
                            imageFileName = savedImageName,
                            sampledLuminance = sampledLum,
                        )
                        store.save(finalSkin)
                        if (oldImage != null && oldImage != savedImageName) {
                            store.deleteImageFile(oldImage)
                        }
                        prefs.theme.activeSkinId.set(finalSkin.id)
                        navController.popBackStack()
                    }
                },
            ) {
                Text(stringRes(R.string.skin__save_apply))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ColorRow(label: String, selected: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PaletteColors.forEach { argb ->
                val isSelected = argb == selected
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                            shape = CircleShape,
                        )
                        .clickable { onSelect(argb) },
                )
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(valueText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
