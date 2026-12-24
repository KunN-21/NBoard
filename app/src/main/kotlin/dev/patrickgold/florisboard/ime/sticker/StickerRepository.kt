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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.flow.Flow

/**
 * Owns sticker metadata (Room) and sticker image files. The keyboard holds no sticker bitmaps here;
 * the palette loads thumbnails on demand.
 */
class StickerRepository(private val context: Context) {
    private val db by lazy { StickerDatabase.get(context) }

    fun all(): Flow<List<StickerEntity>> = db.stickerDao().getAll()

    fun fileFor(sticker: StickerEntity): File =
        StickerFileStorage.fileFor(context, sticker.fileName)

    suspend fun add(source: File, mimeType: String): StickerEntity {
        val target = StickerFileStorage.newFile(context, mimeType)
        source.copyTo(target, overwrite = true)
        return insert(target.name, mimeType)
    }

    suspend fun addFromUri(uri: Uri, mimeType: String): StickerEntity {
        val target = StickerFileStorage.newFile(context, mimeType)
        try {
            context.contentResolver.openInputStream(uri).use { StickerFileStorage.copyLimited(checkNotNull(it), target) }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(target.path, bounds)
            check(bounds.outWidth in 1..MAX_SOURCE_PX && bounds.outHeight in 1..MAX_SOURCE_PX)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        return insert(target.name, mimeType)
    }

    suspend fun addBitmap(bitmap: Bitmap): StickerEntity = insert(writeSticker(bitmap).name, STICKER_MIME)

    /**
     * Chat apps show an image as a sticker only if it is a small PNG with transparent corners.
     * Stickers saved by older versions may not be, so they are converted when first sent.
     */
    suspend fun ensureSendable(sticker: StickerEntity): StickerEntity {
        if (sticker.mimeType == "image/gif") return sticker
        val old = fileFor(sticker)
        val bitmap = decodeSampled(context, Uri.fromFile(old)) ?: return sticker
        val fits = maxOf(bitmap.width, bitmap.height) <= StickerImageOps.STICKER_PX
        if (sticker.mimeType == STICKER_MIME && fits && bitmap.getPixel(0, 0) ushr 24 == 0) return sticker
        val converted = sticker.copy(fileName = writeSticker(bitmap).name, mimeType = STICKER_MIME)
        db.stickerDao().update(converted)
        old.delete()
        return converted
    }

    private fun writeSticker(bitmap: Bitmap): File {
        val side = StickerImageOps.STICKER_PX
        val layout = StickerImageOps.squareLayout(bitmap.width, bitmap.height, side)
        val square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(square).drawBitmap(
            Bitmap.createScaledBitmap(bitmap, layout[0], layout[1], true),
            layout[2].toFloat(), layout[3].toFloat(), null,
        )
        val rounded = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        Canvas(rounded).drawRoundRect(0f, 0f, side.toFloat(), side.toFloat(), CORNER_PX, CORNER_PX, paint)
        val target = StickerFileStorage.newFile(context, STICKER_MIME)
        FileOutputStream(target).use { out ->
            check(rounded.compress(Bitmap.CompressFormat.PNG, 100, out))
        }
        return target
    }

    private companion object {
        const val STICKER_MIME = "image/png"
        const val MAX_SOURCE_PX = 4096

        // Zalo looks at the corner pixels after shrinking the image 8 times; smaller corners vanish.
        const val CORNER_PX = 32f
    }

    suspend fun delete(id: Long) {
        val sticker = db.stickerDao().getById(id) ?: return
        StickerFileStorage.fileFor(context, sticker.fileName).delete()
        db.stickerDao().deleteById(id)
    }

    private suspend fun insert(fileName: String, mimeType: String): StickerEntity {
        val entity = StickerEntity(
            fileName = fileName,
            mimeType = mimeType,
            createdAtMs = System.currentTimeMillis(),
        )
        return entity.copy(id = db.stickerDao().insert(entity))
    }
}
