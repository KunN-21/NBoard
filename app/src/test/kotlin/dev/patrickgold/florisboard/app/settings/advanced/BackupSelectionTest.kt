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

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupSelectionTest {
    @Test
    fun personalDataRequiresOptIn() {
        val selection = Backup.FilesSelector()
        assertTrue(selection.jetprefDatastore)
        assertFalse(selection.notes || selection.shortcuts || selection.stickers || selection.provideClipboardItems())
    }

    @Test
    fun stickerOnlyArchiveDoesNotSelectOtherData() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        try {
            File(dir, "stickers.json").writeText("[]")
            val selection = Backup.FilesSelector(dir)
            assertTrue(selection.stickers)
            assertFalse(selection.notes || selection.shortcuts || selection.provideClipboardItems())
            assertFalse(selection.jetprefDatastore || selection.imeKeyboard || selection.imeTheme)
            selection.selected = emptySet()
            assertFalse(selection.atLeastOneSelected())
        } finally {
            dir.deleteRecursively()
        }
    }
}
