/*
 * Copyright (C) 2025-2026 The NBoard Contributors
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

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.exifinterface.media.ExifInterface
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.lib.util.withSettingsLanguage
import dev.patrickgold.florisboard.stickerRepository
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CROP_MIN = 0.05f
private const val FULL_TOLERANCE = 0.001f

/**
 * Photo picker host, or target of an image shared from another app, followed by a small crop / background eraser screen. The picked image is
 * downsampled to at most StickerImageOps.EDIT_MAX_PX while editing; saved stickers go to the
 * sticker database so the keyboard palette picks them up through its Flow.
 */
class StickerPickerActivity : ComponentActivity() {
    companion object {
        private const val RETURN_WINDOW_MS = 3000L
        private var savedAt = -RETURN_WINDOW_MS

        /**
         * True right after a sticker was saved, so the keyboard reopens on the sticker tab. Time based because the app
         * below may restart its input more than once, or not show the keyboard again at all.
         */
        fun hasJustSaved() = SystemClock.elapsedRealtime() - savedAt < RETURN_WINDOW_MS

        private fun markSaved() {
            savedAt = SystemClock.elapsedRealtime()
        }
    }

    private var pickedUri by mutableStateOf<Uri?>(null)
    private var pickedMime by mutableStateOf("image/jpeg")

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withSettingsLanguage())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isShared = intent.action == Intent.ACTION_SEND
        val launcher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) {
                finish()
            } else {
                edit(uri)
            }
        }
        if (isShared) {
            // Any app can call this, so only accept content URIs: a file URI could point into our own storage.
            val shared = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }
            if (shared == null) {
                Toast.makeText(this, R.string.sticker__load_failed, Toast.LENGTH_SHORT).show()
                finish()
                return
            }
            edit(shared)
        }
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val uri = pickedUri
                    if (uri == null) {
                        Box(Modifier.fillMaxSize())
                    } else {
                        StickerEditor(
                            uri = uri,
                            mimeType = pickedMime,
                            onSaved = {
                                if (isShared) {
                                    Toast.makeText(this, R.string.sticker__saved_toast, Toast.LENGTH_SHORT).show()
                                } else {
                                    markSaved()
                                }
                                finish()
                            },
                            onCancel = { finish() },
                        )
                    }
                }
            }
        }
        if (savedInstanceState == null && !isShared) {
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    private fun edit(uri: Uri) {
        pickedMime = runCatching { contentResolver.getType(uri) }.getOrNull() ?: "image/jpeg"
        pickedUri = uri
    }
}

@Composable
private fun StickerEditor(
    uri: Uri,
    mimeType: String,
    onSaved: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri) { mutableStateOf(false) }
    val cropState = remember(uri) { mutableStateOf(Rect(0f, 0f, 1f, 1f)) }
    var removeBg by remember(uri) { mutableStateOf(false) }
    var saving by remember(uri) { mutableStateOf(false) }
    // The cropped image at sticker size, and what is left of it after background removal.
    var cropped by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var cutout by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var working by remember(uri) { mutableStateOf(false) }
    var brush by remember(uri) { mutableStateOf(StickerBackgroundRemover.MARK_ERASE) }
    var markHistory by remember(uri) { mutableStateOf(listOf<ByteArray>()) }

    LaunchedEffect(uri) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { decodeSampled(context, uri) }.getOrNull()
        }
        if (loaded == null) loadFailed = true else bitmap = loaded
    }

    LaunchedEffect(removeBg, cropped, markHistory) {
        val source = cropped
        if (!removeBg || source == null) return@LaunchedEffect
        working = true
        val result = withContext(Dispatchers.Default) { cutOut(source, markHistory.lastOrNull()) }
        cutout = result
        working = false
        if (result == null) {
            Toast.makeText(context, R.string.sticker__no_subject, Toast.LENGTH_LONG).show()
        }
    }

    fun save() {
        val source = bitmap ?: return
        if (saving) return
        saving = true
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val repo = context.stickerRepository().value
                    val crop = cropState.value
                    val untouched = crop.left < FULL_TOLERANCE && crop.top < FULL_TOLERANCE &&
                        crop.right > 1f - FULL_TOLERANCE && crop.bottom > 1f - FULL_TOLERANCE
                    val removed = cutout
                    when {
                        removeBg && removed != null -> repo.addBitmap(trimTransparent(removed))
                        // Re-encoding would drop the animation.
                        untouched && mimeType == "image/gif" -> repo.addFromUri(uri, mimeType)
                        else -> repo.addBitmap(trimTransparent(cropBitmap(source, crop)))
                    }
                }.getOrNull()
            }
            saving = false
            if (saved != null) {
                onSaved()
            } else {
                Toast.makeText(context, R.string.sticker__save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.sticker__create_title), style = MaterialTheme.typography.titleLarge)
        val bmp = bitmap
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null && removeBg) {
                val shown = cutout ?: cropped
                if (shown != null) {
                    CutoutEditor(
                        bmp = shown,
                        brush = brush,
                        enabled = !working && !saving,
                        onStroke = { points ->
                            markHistory = markHistory + addStroke(markHistory.lastOrNull(), shown, points, brush)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (working || shown == null) CircularProgressIndicator()
            } else if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                CropOverlay(
                    bmp = bmp,
                    cropState = cropState,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (loadFailed) {
                Text(stringResource(R.string.sticker__load_failed))
            } else {
                CircularProgressIndicator()
            }
        }
        Text(
            stringResource(if (removeBg) R.string.sticker__brush_hint else R.string.sticker__crop_hint),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = removeBg,
                    enabled = !saving && bmp != null,
                    role = Role.Switch,
                    onValueChange = { checked ->
                        markHistory = emptyList()
                        cutout = null
                        cropped = if (checked && bmp != null) stickerSized(cropBitmap(bmp, cropState.value)) else null
                        removeBg = checked
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.sticker__remove_background), modifier = Modifier.weight(1f))
            Switch(checked = removeBg, onCheckedChange = null, enabled = !saving && bmp != null)
        }
        if (removeBg) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = brush == StickerBackgroundRemover.MARK_ERASE,
                    onClick = { brush = StickerBackgroundRemover.MARK_ERASE },
                    label = { Text(stringResource(R.string.sticker__brush_erase)) },
                )
                FilterChip(
                    selected = brush == StickerBackgroundRemover.MARK_KEEP,
                    onClick = { brush = StickerBackgroundRemover.MARK_KEEP },
                    label = { Text(stringResource(R.string.sticker__brush_keep)) },
                )
                TextButton(
                    onClick = { markHistory = markHistory.dropLast(1) },
                    enabled = markHistory.isNotEmpty() && !working && !saving,
                ) {
                    Text(stringResource(R.string.quick_action__undo))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel, enabled = !saving) {
                Text(stringResource(R.string.sticker__cancel))
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { save() }, enabled = bmp != null && !saving && !working) {
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.nboard__save))
                }
            }
        }
    }
}

@Composable
private fun CropOverlay(
    bmp: Bitmap,
    cropState: MutableState<Rect>,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier.pointerInput(bmp) {
            var active = -1
            detectDragGestures(
                onDragStart = { offset ->
                    val image = imageRect(size.width.toFloat(), size.height.toFloat(), bmp)
                    val crop = cropState.value
                    val corners = arrayOf(
                        Offset(image.left + crop.left * image.width, image.top + crop.top * image.height),
                        Offset(image.left + crop.right * image.width, image.top + crop.top * image.height),
                        Offset(image.left + crop.left * image.width, image.top + crop.bottom * image.height),
                        Offset(image.left + crop.right * image.width, image.top + crop.bottom * image.height),
                    )
                    active = corners.indices.minByOrNull { (corners[it] - offset).getDistance() } ?: -1
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    if (active < 0) return@detectDragGestures
                    val image = imageRect(size.width.toFloat(), size.height.toFloat(), bmp)
                    if (image.width <= 0f || image.height <= 0f) return@detectDragGestures
                    val dx = dragAmount.x / image.width
                    val dy = dragAmount.y / image.height
                    val c = cropState.value
                    cropState.value = when (active) {
                        0 -> Rect(
                            (c.left + dx).coerceIn(0f, c.right - CROP_MIN),
                            (c.top + dy).coerceIn(0f, c.bottom - CROP_MIN),
                            c.right, c.bottom,
                        )
                        1 -> Rect(
                            c.left,
                            (c.top + dy).coerceIn(0f, c.bottom - CROP_MIN),
                            (c.right + dx).coerceIn(c.left + CROP_MIN, 1f),
                            c.bottom,
                        )
                        2 -> Rect(
                            (c.left + dx).coerceIn(0f, c.right - CROP_MIN),
                            c.top,
                            c.right,
                            (c.bottom + dy).coerceIn(c.top + CROP_MIN, 1f),
                        )
                        else -> Rect(
                            c.left,
                            c.top,
                            (c.right + dx).coerceIn(c.left + CROP_MIN, 1f),
                            (c.bottom + dy).coerceIn(c.top + CROP_MIN, 1f),
                        )
                    }
                },
            )
        },
    ) {
        val image = imageRect(size.width, size.height, bmp)
        if (image.width <= 0f || image.height <= 0f) return@Canvas
        val crop = cropState.value
        val cropRect = Rect(
            image.left + crop.left * image.width,
            image.top + crop.top * image.height,
            image.left + crop.right * image.width,
            image.top + crop.bottom * image.height,
        )
        val dim = Color.Black.copy(alpha = 0.45f)
        drawRect(dim, topLeft = Offset(image.left, image.top), size = Size(image.width, cropRect.top - image.top))
        drawRect(dim, topLeft = Offset(image.left, cropRect.bottom), size = Size(image.width, image.bottom - cropRect.bottom))
        drawRect(dim, topLeft = Offset(image.left, cropRect.top), size = Size(cropRect.left - image.left, cropRect.height))
        drawRect(dim, topLeft = Offset(cropRect.right, cropRect.top), size = Size(image.right - cropRect.right, cropRect.height))
        drawRect(Color.White, topLeft = cropRect.topLeft, size = cropRect.size, style = Stroke(width = 2.dp.toPx()))
        val handleRadius = 8.dp.toPx()
        for (corner in listOf(cropRect.topLeft, cropRect.topRight, cropRect.bottomLeft, cropRect.bottomRight)) {
            drawCircle(Color.White, radius = handleRadius, center = corner)
            drawCircle(Color.Black, radius = handleRadius, center = corner, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

/** Shows the cut-out on a checkerboard and reports finger strokes in bitmap pixels. */
@Composable
private fun CutoutEditor(
    bmp: Bitmap,
    brush: Byte,
    enabled: Boolean,
    onStroke: (List<Offset>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val image = remember(bmp) { bmp.asImageBitmap() }
    val stroke = remember { mutableStateListOf<Offset>() }
    val currentOnStroke by rememberUpdatedState(onStroke)
    Canvas(
        modifier = modifier.pointerInput(bmp, enabled) {
            if (!enabled) return@pointerInput
            fun toPixels(offset: Offset): Offset {
                val rect = imageRect(size.width.toFloat(), size.height.toFloat(), bmp)
                return (offset - rect.topLeft) * (bmp.width / rect.width)
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                stroke.clear()
                stroke += toPixels(down.position)
                drag(down.id) { change ->
                    change.consume()
                    stroke += toPixels(change.position)
                }
                currentOnStroke(stroke.toList())
                stroke.clear()
            }
        },
    ) {
        val rect = imageRect(size.width, size.height, bmp)
        if (rect.width <= 0f || rect.height <= 0f) return@Canvas
        clipRect(rect.left, rect.top, rect.right, rect.bottom) {
            val cell = 12.dp.toPx()
            drawRect(Color.White, rect.topLeft, rect.size)
            for (row in 0..(rect.height / cell).toInt()) for (col in 0..(rect.width / cell).toInt()) {
                if ((row + col) % 2 == 0) continue
                drawRect(Color(0xFFD0D0D0), rect.topLeft + Offset(col * cell, row * cell), Size(cell, cell))
            }
            drawImage(
                image = image,
                dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt()),
            )
            val scale = rect.width / bmp.width
            val color = if (brush == StickerBackgroundRemover.MARK_ERASE) Color.Red else Color(0xFF00A040)
            for (point in stroke) {
                drawCircle(color.copy(alpha = 0.5f), brushRadius(bmp) * scale, rect.topLeft + point * scale)
            }
        }
    }
}

private fun brushRadius(bmp: Bitmap): Float = maxOf(bmp.width, bmp.height) * 0.02f

private fun addStroke(previous: ByteArray?, bmp: Bitmap, points: List<Offset>, mark: Byte): ByteArray {
    val marks = previous?.copyOf() ?: ByteArray(bmp.width * bmp.height)
    StickerImageOps.markStroke(marks, bmp.width, bmp.height, points.map { it.x to it.y }, brushRadius(bmp), mark)
    return marks
}

private fun cropBitmap(source: Bitmap, crop: Rect): Bitmap {
    val b = StickerImageOps.cropBounds(crop.left, crop.top, crop.right, crop.bottom, source.width, source.height)
    return Bitmap.createBitmap(source, b[0], b[1], b[2] - b[0], b[3] - b[1])
}

internal fun stickerSized(source: Bitmap): Bitmap {
    val dims = StickerImageOps.fitSize(source.width, source.height, StickerImageOps.STICKER_PX)
    return Bitmap.createScaledBitmap(source, dims[0], dims[1], true)
}

/** Returns [source] without its background, or null if no subject was found. */
private fun cutOut(source: Bitmap, marks: ByteArray?): Bitmap? {
    val w = source.width
    val h = source.height
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)
    if (!StickerBackgroundRemover.remove(pixels, w, h, marks)) return null
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}

internal fun trimTransparent(source: Bitmap): Bitmap {
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    val b = StickerImageOps.visibleBounds(pixels, source.width, source.height) ?: return source
    return Bitmap.createBitmap(source, b[0], b[1], b[2] - b[0], b[3] - b[1])
}

private fun imageRect(canvasWidth: Float, canvasHeight: Float, bmp: Bitmap): Rect {
    if (canvasWidth <= 0f || canvasHeight <= 0f || bmp.width <= 0 || bmp.height <= 0) return Rect.Zero
    val scale = minOf(canvasWidth / bmp.width, canvasHeight / bmp.height)
    val width = bmp.width * scale
    val height = bmp.height * scale
    val left = (canvasWidth - width) / 2f
    val top = (canvasHeight - height) / 2f
    return Rect(left, top, left + width, top + height)
}

internal fun decodeSampled(context: Context, uri: Uri, maxPx: Int = StickerImageOps.EDIT_MAX_PX): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = StickerImageOps.sampleSize(bounds.outWidth, bounds.outHeight, maxPx)
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    } ?: return null
    val orientation = runCatching {
        resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
    return orient(decoded, orientation)
}

private fun orient(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return bitmap
    }
    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (rotated !== bitmap) bitmap.recycle()
    return rotated
}
