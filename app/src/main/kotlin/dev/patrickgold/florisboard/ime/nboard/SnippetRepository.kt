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

import android.content.Context
import dev.patrickgold.florisboard.ime.sticker.StickerDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Owns the user's notes and text shortcuts, and keeps [AbbreviationCache] in sync for the composer. */
class SnippetRepository(private val context: Context) {
    private val db by lazy { StickerDatabase.get(context) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            db.abbreviationDao().getAll().collect { list ->
                AbbreviationCache.map = list.associate { it.shortcut.lowercase() to it.expansion }
            }
        }
    }

    fun notes(): Flow<List<NoteEntity>> = db.noteDao().getAll()

    suspend fun addNote(text: String) {
        db.noteDao().insert(NoteEntity(text = text, createdAtMs = System.currentTimeMillis()))
    }

    suspend fun updateNote(id: Long, text: String) = db.noteDao().updateText(id, text)

    suspend fun deleteNote(id: Long) = db.noteDao().deleteById(id)

    fun abbreviations(): Flow<List<AbbreviationEntity>> = db.abbreviationDao().getAll()

    suspend fun addAbbreviation(shortcut: String, expansion: String) {
        db.abbreviationDao().insert(
            AbbreviationEntity(
                shortcut = shortcut.trim(),
                expansion = expansion,
                createdAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteAbbreviation(id: Long) = db.abbreviationDao().deleteById(id)
}
