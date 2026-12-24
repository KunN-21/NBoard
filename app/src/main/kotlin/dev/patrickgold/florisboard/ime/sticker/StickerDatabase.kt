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
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.patrickgold.florisboard.ime.nboard.AbbreviationDao
import dev.patrickgold.florisboard.ime.nboard.AbbreviationEntity
import dev.patrickgold.florisboard.ime.nboard.NoteDao
import dev.patrickgold.florisboard.ime.nboard.NoteEntity

@Database(
    entities = [StickerEntity::class, NoteEntity::class, AbbreviationEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class StickerDatabase : RoomDatabase() {
    abstract fun stickerDao(): StickerDao
    abstract fun noteDao(): NoteDao
    abstract fun abbreviationDao(): AbbreviationDao

    companion object {
        private const val DB_NAME = "sticker-database"

        @Volatile private var instance: StickerDatabase? = null

        fun get(context: Context): StickerDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(context.applicationContext, StickerDatabase::class.java, DB_NAME)
                    .addMigrations(NBoardEntitiesMigration)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

private val NBoardEntitiesMigration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`text` TEXT NOT NULL, `created_at_ms` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `abbreviations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`shortcut` TEXT NOT NULL, `expansion` TEXT NOT NULL, `created_at_ms` INTEGER NOT NULL)",
        )
    }
}
