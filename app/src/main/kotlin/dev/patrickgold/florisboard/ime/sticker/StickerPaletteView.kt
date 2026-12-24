/*
 * Copyright (C) 2025 The NBoard Contributors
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

package dev.patrickgold.florisboard.ime.sticker

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.clipboardManager
import dev.patrickgold.florisboard.ime.clipboard.provider.ItemType
import dev.patrickgold.florisboard.ime.nboard.NBoardDeleteDialog
import dev.patrickgold.florisboard.ime.nboard.NBoardPanelEmpty
import dev.patrickgold.florisboard.ime.nboard.PanelShape
import dev.patrickgold.florisboard.ime.nboard.nboardPanelColors
import dev.patrickgold.florisboard.stickerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.florisboard.lib.android.AndroidKeyguardManager
import org.florisboard.lib.android.systemService
import org.florisboard.lib.compose.stringRes

private const val THUMBNAIL_PX = 256

/**
 * Grid of saved stickers. Thumbnails are decoded small (sampled) and only for items near the
 * viewport, so opening the tab does not load full-size images into RAM.
 */
@Composable
fun StickerPaletteView(
    onCreate: () -> Unit,
    onPick: (StickerEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val androidKeyguardManager = remember { context.systemService(AndroidKeyguardManager::class) }
    if (androidKeyguardManager.let { it.isDeviceLocked || it.isKeyguardLocked }) {
        NBoardPanelEmpty(
            icon = Icons.Outlined.Lock,
            title = stringRes(R.string.sticker__locked_title),
            modifier = modifier,
        )
        return
    }
    val repository = context.stickerRepository().value
    val scope = rememberCoroutineScope()
    val stored by repository.all().collectAsState(initial = null)
    val stickers = stored ?: return
    val colors = nboardPanelColors()
    var pendingDelete by remember { mutableStateOf<StickerEntity?>(null) }

    // Lets a cut-out copied in the gallery app become a sticker with one tap.
    val clip by context.clipboardManager().value.primaryClipFlow.collectAsState()
    val copiedUri = clip?.takeIf { it.type == ItemType.IMAGE && !it.isSensitive }?.uri
    val copied by produceState<Bitmap?>(null, copiedUri) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching { copiedUri?.let { decodeSampled(context, it) }?.let { stickerSized(trimTransparent(it)) } }
                .getOrNull()
        }
    }
    var addedUri by remember { mutableStateOf<Uri?>(null) }

    if (stickers.isEmpty() && (copied == null || copiedUri == addedUri)) {
        NBoardPanelEmpty(
            icon = Icons.Outlined.AddPhotoAlternate,
            title = stringRes(R.string.sticker__empty_title),
            message = stringRes(R.string.sticker__empty_message),
            modifier = modifier,
        ) {
            Button(
                onClick = onCreate,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
            ) {
                Text(stringRes(R.string.sticker__create_title))
            }
        }
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            modifier = Modifier.fillMaxSize(),
            columns = GridCells.Adaptive(84.dp),
            contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "add") {
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(PanelShape)
                        .background(colors.tile)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(),
                            onClick = onCreate,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringRes(R.string.sticker__create_title),
                        tint = colors.accent,
                    )
                }
            }
            copied?.takeIf { copiedUri != addedUri }?.let { bitmap ->
                item(key = "copied") {
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(PanelShape)
                            .background(colors.tile)
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(),
                                onClick = {
                                    addedUri = copiedUri
                                    scope.launch {
                                        val added = withContext(Dispatchers.IO) {
                                            runCatching { repository.addBitmap(bitmap) }.isSuccess
                                        }
                                        if (!added) addedUri = null
                                        val message = if (added) R.string.sticker__saved_toast else R.string.sticker__save_failed
                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            ),
                    ) {
                        Image(
                            modifier = Modifier.fillMaxSize().padding(start = 6.dp, top = 6.dp, end = 6.dp, bottom = 24.dp),
                            bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                        )
                        Text(
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
                            text = stringRes(R.string.sticker__add_copied),
                            color = colors.accent,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            items(stickers, key = { it.id }) { sticker ->
                val thumbnail = remember(sticker.id, sticker.fileName) {
                    runCatching {
                        decodeSampled(context, Uri.fromFile(repository.fileFor(sticker)), THUMBNAIL_PX)?.asImageBitmap()
                    }.getOrNull()
                }
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(PanelShape)
                        .background(colors.tile)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(),
                            onClick = { onPick(sticker) },
                            onLongClick = { pendingDelete = sticker },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (thumbnail != null) {
                        Image(
                            modifier = Modifier.fillMaxSize().padding(6.dp),
                            bitmap = thumbnail,
                            contentDescription = stringRes(R.string.sticker__item_description),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
            }
        }
        pendingDelete?.let { sticker ->
            NBoardDeleteDialog(
                message = stringRes(R.string.sticker__delete_confirm),
                onDismiss = { pendingDelete = null },
                onConfirm = {
                    pendingDelete = null
                    scope.launch { repository.delete(sticker.id) }
                },
            )
        }
    }
}
