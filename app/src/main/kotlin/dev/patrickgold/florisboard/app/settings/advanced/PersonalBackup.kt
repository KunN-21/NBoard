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
package dev.patrickgold.florisboard.app.settings.advanced

import android.content.Context
import android.graphics.BitmapFactory
import androidx.room.withTransaction
import dev.patrickgold.florisboard.ime.dictionary.DictionaryManager
import dev.patrickgold.florisboard.ime.dictionary.FREQUENCY_MAX
import dev.patrickgold.florisboard.ime.dictionary.FREQUENCY_MIN
import dev.patrickgold.florisboard.ime.dictionary.UserDictionaryEntry
import dev.patrickgold.florisboard.ime.nboard.AbbreviationEntity
import dev.patrickgold.florisboard.ime.nboard.NBoardSuggestionEngine
import dev.patrickgold.florisboard.ime.nboard.NoteEntity
import dev.patrickgold.florisboard.ime.sticker.StickerDatabase
import dev.patrickgold.florisboard.ime.sticker.StickerEntity
import dev.patrickgold.florisboard.ime.sticker.StickerFileStorage
import java.io.File
import kotlinx.coroutines.flow.first
import org.florisboard.lib.kotlin.io.readJson
import org.florisboard.lib.kotlin.io.writeJson

internal suspend fun Backup.FilesSelector.exportPersonal(context: Context, dir: File) {
    val db by lazy { StickerDatabase.get(context) }
    if (notes) dir.resolve(Backup.Part.notes.path).writeJson(db.noteDao().getAll().first())
    if (shortcuts) dir.resolve(Backup.Part.shortcuts.path).writeJson(db.abbreviationDao().getAll().first())
    if (learnedWords) {
        dir.resolve(Backup.Part.learnedWords.path).writeJson(NBoardSuggestionEngine.get(context).exportLearned())
    }
    if (userDictionary) {
        val dao = DictionaryManager.default().openFlorisUserDictionary(context).userDictionaryDao()
        dir.resolve(Backup.Part.userDictionary.path).writeJson(dao.queryAll())
    }
    if (stickers) {
        val rows = db.stickerDao().getAll().first()
        rows.forEachIndexed { index, row ->
            StickerFileStorage.fileFor(context, row.fileName).copyTo(dir.resolve("stickers/$index"))
        }
        dir.resolve(Backup.Part.stickers.path).writeJson(rows.map { it.copy(fileName = "") })
    }
}

internal suspend fun Backup.FilesSelector.restorePersonal(context: Context, dir: File, replace: Boolean) {
    // Read everything first, so a damaged file changes nothing.
    val learned = if (!learnedWords) null else dir.resolve(Backup.Part.learnedWords.path).readJson<Map<String, Int>>()
    val entries = if (!userDictionary) null else {
        dir.resolve(Backup.Part.userDictionary.path).readJson<List<UserDictionaryEntry>>()
            .onEach { require(it.word.isNotBlank() && it.freq in FREQUENCY_MIN..FREQUENCY_MAX) }
    }
    restoreStickerDatabase(context, dir, replace)
    if (entries != null) {
        val db = DictionaryManager.default().openFlorisUserDictionary(context)
        val dao = db.userDictionaryDao()
        db.withTransaction {
            if (replace) dao.deleteAll()
            for (entry in entries) {
                val same = dao.queryExact(entry.word).find { it.locale == entry.locale && it.shortcut == entry.shortcut }
                if (same == null) dao.insert(entry.copy(id = 0))
                else if (entry.freq > same.freq) dao.update(same.copy(freq = entry.freq))
            }
        }
    }
    if (learned != null) NBoardSuggestionEngine.get(context).importLearned(learned, replace)
}

private suspend fun Backup.FilesSelector.restoreStickerDatabase(context: Context, dir: File, replace: Boolean) {
    if (!stickers && !notes && !shortcuts) return
    val db = StickerDatabase.get(context)
    val newFiles = mutableListOf<File>()
    val obsolete = mutableListOf<File>()
    try {
        // Không dùng đường dẫn hoặc khóa chính từ tệp sao lưu.
        val images = if (!stickers) emptyList() else dir.resolve(Backup.Part.stickers.path).readJson<List<StickerEntity>>()
        val existing = if (stickers && !replace) db.stickerDao().getAll().first().groupBy { it.createdAtMs } else emptyMap()
        val incoming = images.mapIndexedNotNull { index, row ->
            val source = dir.resolve("stickers/$index")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.path, bounds)
            require(bounds.outWidth in 1..4096 && bounds.outHeight in 1..4096 &&
                bounds.outMimeType in setOf("image/png", "image/jpeg", "image/webp", "image/gif"))
            val mime = bounds.outMimeType!!
            val target = StickerFileStorage.newFile(context, mime)
            check(target.createNewFile())
            newFiles.add(target)
            source.inputStream().use { StickerFileStorage.copyLimited(it, target) }
            if (existing[row.createdAtMs].orEmpty().any {
                    val file = StickerFileStorage.fileFor(context, it.fileName)
                    file.isFile && file.length() == target.length() && file.sameBytes(target)
                }) {
                target.delete()
                null
            } else row.copy(id = 0, mimeType = mime, fileName = target.name)
        }
        db.withTransaction {
            if (stickers) {
                val dao = db.stickerDao()
                if (replace) dao.getAll().first().forEach {
                    obsolete.add(StickerFileStorage.fileFor(context, it.fileName))
                    dao.deleteById(it.id)
                }
                incoming.forEach { dao.insert(it) }
            }
            if (notes) {
                val dao = db.noteDao()
                val current = dao.getAll().first()
                if (replace) current.forEach { dao.deleteById(it.id) }
                val seen = current.map { it.copy(id = 0) }.toSet()
                for (row in dir.resolve(Backup.Part.notes.path).readJson<List<NoteEntity>>()) {
                    val note = row.copy(id = 0)
                    if (replace || note !in seen) dao.insert(note)
                }
            }
            if (shortcuts) {
                val dao = db.abbreviationDao()
                val current = dao.getAll().first()
                if (replace) current.forEach { dao.deleteById(it.id) }
                val seen = current.map { it.shortcut.lowercase() }.toSet()
                for (row in dir.resolve(Backup.Part.shortcuts.path).readJson<List<AbbreviationEntity>>()) {
                    if (replace || row.shortcut.lowercase() !in seen) dao.insert(row.copy(id = 0))
                }
            }
        }
    } catch (error: Throwable) {
        newFiles.forEach { it.delete() }
        throw error
    }
    obsolete.forEach { it.delete() }
}

private fun File.sameBytes(other: File): Boolean = inputStream().buffered().use { left ->
    other.inputStream().buffered().use { right ->
        val a = ByteArray(DEFAULT_BUFFER_SIZE)
        val b = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = left.read(a)
            if (count != right.read(b) || !a.contentEquals(b)) return false
            if (count < 0) break
        }
        true
    }
}
