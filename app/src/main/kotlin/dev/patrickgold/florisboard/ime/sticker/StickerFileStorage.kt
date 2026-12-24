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
import java.io.IOException
import java.io.InputStream
import org.florisboard.lib.kotlin.io.FsFile
import org.florisboard.lib.kotlin.io.subFile

/**
 * Stores sticker image files, one file per sticker id. Kept separate from the clipboard store so
 * clipboard cleanup can never delete a sticker.
 */
object StickerFileStorage {
    const val STICKER_FILES_PATH = "sticker_files"
    private const val MAX_BYTES = 10L * 1024 * 1024

    // Under filesDir (not noBackupFilesDir) so the shared FileProvider can serve stickers.
    private val Context.stickerFilesDir: FsFile
        get() = FsFile(this.filesDir, STICKER_FILES_PATH).also { it.mkdirs() }

    fun fileFor(context: Context, fileName: String): FsFile = context.stickerFilesDir.subFile(fileName)

    fun newFile(context: Context, mimeType: String): FsFile =
        fileFor(context, fileNameFor(System.nanoTime(), mimeType))

    /** Copies [source], which may come from any app, but fails once it is larger than [maxBytes]. */
    fun copyLimited(source: InputStream, target: FsFile, maxBytes: Long = MAX_BYTES) {
        target.outputStream().use { out ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val count = source.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) throw IOException("Sticker is larger than $maxBytes bytes")
                out.write(buffer, 0, count)
            }
        }
    }

    fun fileNameFor(id: Long, mimeType: String): String = "$id.${extensionFor(mimeType)}"

    fun extensionFor(mimeType: String): String = when (mimeType) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        else -> "jpg"
    }
}
