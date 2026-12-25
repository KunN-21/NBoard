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

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Long-lived note shown in the notes tab of the clipboard panel. */
@kotlinx.serialization.Serializable
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "text")
    val text: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
)

/** Text expansion rule: typing [shortcut] and a space/enter commits [expansion] instead. */
@kotlinx.serialization.Serializable
@Entity(tableName = "abbreviations")
data class AbbreviationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "shortcut")
    val shortcut: String,
    @ColumnInfo(name = "expansion")
    val expansion: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
)
