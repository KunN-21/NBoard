/*
 * Copyright (C) 2021-2025 The FlorisBoard Contributors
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

import android.content.ContentUris
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.ShareCompat
import androidx.core.content.FileProvider
import dev.patrickgold.florisboard.BuildConfig
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.cacheManager
import dev.patrickgold.florisboard.clipboardManager
import dev.patrickgold.florisboard.ime.clipboard.provider.ClipboardFileStorage
import dev.patrickgold.florisboard.ime.clipboard.provider.ItemType
import dev.patrickgold.florisboard.lib.cache.CacheManager
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.devtools.flogError
import dev.patrickgold.florisboard.lib.ext.ExtensionManager
import dev.patrickgold.florisboard.lib.io.FileRegistry
import dev.patrickgold.florisboard.lib.io.ZipUtils
import dev.patrickgold.jetpref.datastore.runtime.AndroidAppDataStorage
import dev.patrickgold.jetpref.datastore.runtime.FileBasedStorage
import dev.patrickgold.jetpref.material.ui.JetPrefListItem
import dev.patrickgold.jetpref.material.ui.JetPrefTextField
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.florisboard.lib.android.showLongToast
import org.florisboard.lib.android.writeFromFile
import org.florisboard.lib.compose.FlorisButtonBar
import org.florisboard.lib.compose.FlorisOutlinedBox
import org.florisboard.lib.compose.defaultFlorisOutlinedBox
import org.florisboard.lib.compose.rippleClickable
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.kotlin.io.subDir
import org.florisboard.lib.kotlin.io.subFile
import org.florisboard.lib.kotlin.io.writeJson

object Backup {
    const val FILE_PROVIDER_AUTHORITY = "${BuildConfig.APPLICATION_ID}.provider.file"
    const val METADATA_JSON_NAME = "backup_metadata.json"
    const val CLIPBOARD_TEXT_ITEMS_JSON_NAME = "clipboard_text_items.json"
    const val CLIPBOARD_IMAGES_JSON_NAME = "clipboard_images.json"
    const val CLIPBOARD_VIDEO_JSON_NAME = "clipboard_video.json"

    fun defaultFileName(metadata: Metadata): String {
        return "backup_${metadata.packageName}_${metadata.versionCode}_${metadata.timestamp}.zip"
    }

    enum class Destination {
        FILE_SYS,
        SHARE_INTENT;
    }

    enum class Part(val label: Int, val path: String) {
        jetprefDatastore(R.string.backup_and_restore__back_up__files_jetpref_datastore, "${AndroidAppDataStorage.JETPREF_DIR_NAME}/${FlorisPreferenceModel.NAME}.${AndroidAppDataStorage.JETPREF_FILE_EXT}"),
        stickers(R.string.backup_and_restore__back_up__files_stickers, "stickers.json"),
        notes(R.string.backup_and_restore__back_up__files_notes, "notes.json"),
        shortcuts(R.string.backup_and_restore__back_up__files_shortcuts, "shortcuts.json"),
        learnedWords(R.string.backup_and_restore__back_up__files_learned_words, "learned_words.json"),
        userDictionary(R.string.backup_and_restore__back_up__files_user_dictionary, "user_dictionary.json"),
        imeKeyboard(R.string.backup_and_restore__back_up__files_ime_keyboard, "files/${ExtensionManager.IME_KEYBOARD_PATH}"),
        imeTheme(R.string.backup_and_restore__back_up__files_ime_theme, "files/${ExtensionManager.IME_THEME_PATH}"),
        clipboardTextItems(R.string.backup_and_restore__back_up__files_clipboard_history__clipboard_text_items, "clipboard/$CLIPBOARD_TEXT_ITEMS_JSON_NAME"),
        clipboardImageItems(R.string.backup_and_restore__back_up__files_clipboard_history__clipboard_image_items, "clipboard/$CLIPBOARD_IMAGES_JSON_NAME"),
        clipboardVideoItems(R.string.backup_and_restore__back_up__files_clipboard_history__clipboard_video_items, "clipboard/$CLIPBOARD_VIDEO_JSON_NAME"),
    }

    class FilesSelector(dir: File? = null) {
        val available = Part.entries.filter { part ->
            if (dir == null) true else {
                val file = dir.resolve(part.path)
                if (part == Part.imeKeyboard || part == Part.imeTheme) file.isDirectory else file.isFile
            }
        }
        val clipboard = available.filter { it in listOf(Part.clipboardTextItems, Part.clipboardImageItems, Part.clipboardVideoItems) }
        var selected by mutableStateOf(available.filter { dir != null || it in listOf(Part.jetprefDatastore, Part.imeKeyboard, Part.imeTheme) }.toSet())

        fun provideClipboardItems() = clipboard.any { it in selected }
        fun atLeastOneSelected() = selected.isNotEmpty()
        val jetprefDatastore get() = Part.jetprefDatastore in selected
        val stickers get() = Part.stickers in selected
        val notes get() = Part.notes in selected
        val shortcuts get() = Part.shortcuts in selected
        val learnedWords get() = Part.learnedWords in selected
        val userDictionary get() = Part.userDictionary in selected
        val imeKeyboard get() = Part.imeKeyboard in selected
        val imeTheme get() = Part.imeTheme in selected
        val clipboardTextItems get() = Part.clipboardTextItems in selected
        val clipboardImageItems get() = Part.clipboardImageItems in selected
        val clipboardVideoItems get() = Part.clipboardVideoItems in selected
    }

    @Serializable
    data class Metadata(
        @SerialName("package")
        val packageName: String,
        val versionCode: Int,
        val versionName: String,
        val timestamp: Long,
    )
}

@Composable
fun BackupScreen() = FlorisScreen {
    title = stringRes(R.string.backup_and_restore__back_up__title)
    previewFieldVisible = false

    val navController = LocalNavController.current
    val context = LocalContext.current
    val cacheManager by context.cacheManager()
    val scope = rememberCoroutineScope()

    var backupDestination by remember { mutableStateOf(Backup.Destination.FILE_SYS) }
    val backupFilesSelector = remember { Backup.FilesSelector() }
    var backupWorkspace by remember { mutableStateOf<CacheManager.BackupAndRestoreWorkspace?>(null) }
    var busy by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var repeatedPassword by remember { mutableStateOf("") }
    val mediaType = if (password.isEmpty()) FileRegistry.BackupArchive.mediaType else "application/octet-stream"

    val backUpToFileSystemLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(mediaType),
        onResult = { uri ->
            if (uri == null) {
                // User can modify checkboxes between cancellation and second
                // trigger, so we make sure to clear out the previous workspace
                backupWorkspace?.close()
                backupWorkspace = null
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                busy = true
                try {
                    withContext(Dispatchers.IO) {
                        val workspace = checkNotNull(backupWorkspace)
                        context.contentResolver.writeFromFile(uri, workspace.zipFile)
                    }
                    context.showLongToast(R.string.backup_and_restore__back_up__success)
                    navController.popBackStack()
                } catch (error: Exception) {
                    context.showLongToast(R.string.backup_and_restore__back_up__failure, "error_message" to error.message)
                } finally {
                    backupWorkspace?.close()
                    backupWorkspace = null
                    busy = false
                }
            }
        },
    )

    suspend fun prepareBackupWorkspace() {
        val workspace = cacheManager.backupAndRestore.new()
        backupWorkspace = workspace
        backupFilesSelector.exportPersonal(context, workspace.inputDir)
        if (backupFilesSelector.jetprefDatastore) {
            val fileBasedStorage = workspace.inputDir
                .subDir(AndroidAppDataStorage.JETPREF_DIR_NAME)
                .subFile("${FlorisPreferenceModel.NAME}.${AndroidAppDataStorage.JETPREF_FILE_EXT}")
                .let { FileBasedStorage(it.path) }
            FlorisPreferenceStore.export(fileBasedStorage).getOrThrow()
        }
        val workspaceFilesDir = workspace.inputDir.subDir("files")
        if (backupFilesSelector.imeKeyboard) {
            context.filesDir.subDir(ExtensionManager.IME_KEYBOARD_PATH).let { dir ->
                if (dir.exists()) dir.copyRecursively(workspaceFilesDir.subDir(ExtensionManager.IME_KEYBOARD_PATH))
            }
        }
        if (backupFilesSelector.imeTheme) {
            context.filesDir.subDir(ExtensionManager.IME_THEME_PATH).let { dir ->
                if (dir.exists()) dir.copyRecursively(workspaceFilesDir.subDir(ExtensionManager.IME_THEME_PATH))
            }
        }

        if (backupFilesSelector.provideClipboardItems()) {
            val clipboardManager by context.clipboardManager()
            val clipboardHistory = clipboardManager.currentHistory.all
            val clipboardFilesDir = workspace.inputDir.subDir("clipboard")
            clipboardFilesDir.mkdir()
            if (backupFilesSelector.clipboardTextItems) {
                clipboardFilesDir.subFile(Backup.CLIPBOARD_TEXT_ITEMS_JSON_NAME)
                    .writeJson(clipboardHistory.filter { it.type == ItemType.TEXT })
            }
            if (backupFilesSelector.clipboardImageItems) {
                clipboardFilesDir.subFile(Backup.CLIPBOARD_IMAGES_JSON_NAME)
                    .writeJson(clipboardHistory.filter { it.type == ItemType.IMAGE })
                for (item in clipboardHistory.filter { it.type == ItemType.IMAGE }) {
                    val id = ContentUris.parseId(item.uri!!)
                    ClipboardFileStorage.getFileForId(context, id).copyTo(
                        clipboardFilesDir.subFile("${ClipboardFileStorage.CLIPBOARD_FILES_PATH}/$id")
                    )
                }
            }
            if (backupFilesSelector.clipboardVideoItems) {
                clipboardFilesDir.subFile(Backup.CLIPBOARD_VIDEO_JSON_NAME)
                    .writeJson(clipboardHistory.filter { it.type == ItemType.VIDEO })
                for (item in clipboardHistory.filter { it.type == ItemType.VIDEO }) {
                    val id = ContentUris.parseId(item.uri!!)
                    ClipboardFileStorage.getFileForId(context, id).copyTo(
                        clipboardFilesDir.subFile("${ClipboardFileStorage.CLIPBOARD_FILES_PATH}/$id")
                    )
                }
            }
        }
        workspace.metadata = Backup.Metadata(
            packageName = BuildConfig.APPLICATION_ID,
            versionCode = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME,
            timestamp = System.currentTimeMillis(),
        )
        workspace.inputDir.subFile(Backup.METADATA_JSON_NAME).writeJson(workspace.metadata)
        workspace.zipFile = workspace.outputDir.subFile(Backup.defaultFileName(workspace.metadata))
        ZipUtils.zip(workspace.inputDir, workspace.zipFile)
        if (password.isNotEmpty()) {
            val plainFile = workspace.zipFile
            workspace.zipFile = workspace.outputDir.subFile("${plainFile.nameWithoutExtension}.nboard")
            BackupCrypto.encrypt(plainFile, workspace.zipFile, password)
            plainFile.delete()
            workspace.inputDir.deleteRecursively()
        }
    }

    suspend fun prepareAndPerformBackup() {
        runCatching {
            withContext(Dispatchers.IO) { prepareBackupWorkspace() }
            when (backupDestination) {
                Backup.Destination.FILE_SYS -> {
                    backUpToFileSystemLauncher.launch(backupWorkspace!!.zipFile.name)
                }

                Backup.Destination.SHARE_INTENT -> {
                    val uri =
                        FileProvider.getUriForFile(context, Backup.FILE_PROVIDER_AUTHORITY, backupWorkspace!!.zipFile)
                    val shareIntent = ShareCompat.IntentBuilder(context)
                        .setStream(uri)
                        .setType(mediaType)
                        .createChooserIntent()
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(shareIntent)
                    backupWorkspace = null
                }
            }
        }.onFailure { error ->
            flogError { error.stackTraceToString() }
            context.showLongToast(R.string.backup_and_restore__back_up__failure, "error_message" to error.message)
            backupWorkspace?.close()
            backupWorkspace = null
        }
    }

    bottomBar {
        FlorisButtonBar {
            ButtonBarSpacer()
            ButtonBarTextButton(
                enabled = !busy,
                onClick = {
                    backupWorkspace?.close()
                    navController.popBackStack()
                },
                text = stringRes(R.string.action__cancel),
            )
            ButtonBarButton(
                onClick = {
                    scope.launch {
                        busy = true
                        try { prepareAndPerformBackup() } finally { busy = false }
                    }
                },
                text = stringRes(R.string.action__back_up),
                enabled = !busy && backupFilesSelector.atLeastOneSelected() && password == repeatedPassword &&
                    (password.isNotEmpty() || !backupFilesSelector.learnedWords),
            )
        }
    }

    content {
        if (busy) {
            Text(stringRes(R.string.devtools__debuglog__loading))
            return@content
        }
        FlorisOutlinedBox(
            modifier = Modifier.defaultFlorisOutlinedBox(),
            title = stringRes(R.string.backup_and_restore__back_up__destination),
        ) {
            RadioListItem(
                onClick = {
                    backupDestination = Backup.Destination.FILE_SYS
                },
                selected = backupDestination == Backup.Destination.FILE_SYS,
                text = stringRes(R.string.backup_and_restore__back_up__destination_file_sys),
            )
            RadioListItem(
                onClick = {
                    backupDestination = Backup.Destination.SHARE_INTENT
                },
                selected = backupDestination == Backup.Destination.SHARE_INTENT,
                text = stringRes(R.string.backup_and_restore__back_up__destination_share_intent),
            )
        }
        BackupFilesSelector(
            filesSelector = backupFilesSelector,
            title = stringRes(R.string.backup_and_restore__back_up__files),
        )
        FlorisOutlinedBox(
            modifier = Modifier.defaultFlorisOutlinedBox(),
            title = stringRes(R.string.backup_and_restore__password__optional),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PasswordField(password, R.string.backup_and_restore__password) {
                    password = it
                    if (it.isEmpty()) repeatedPassword = ""
                }
                if (password.isNotEmpty()) {
                    PasswordField(repeatedPassword, R.string.backup_and_restore__password__repeat) { repeatedPassword = it }
                }
                Text(
                    text = stringRes(when {
                        password.isEmpty() && backupFilesSelector.learnedWords -> R.string.backup_and_restore__password__required
                        password.isEmpty() -> R.string.backup_and_restore__password__none
                        password != repeatedPassword -> R.string.backup_and_restore__password__mismatch
                        else -> R.string.backup_and_restore__password__warning
                    }),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
internal fun PasswordField(value: String, label: Int, onValueChange: (String) -> Unit) {
    JetPrefTextField(
        modifier = Modifier.fillMaxWidth(),
        labelText = stringRes(label),
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

@Composable
internal fun BackupFilesSelector(
    modifier: Modifier = Modifier,
    filesSelector: Backup.FilesSelector,
    title: String,
) {
    FlorisOutlinedBox(
        modifier = modifier.defaultFlorisOutlinedBox(),
        title = title,
    ) {
        val clipboard = filesSelector.clipboard
        val selected = filesSelector.selected
        for (part in filesSelector.available) {
            if (part == clipboard.firstOrNull()) {
                val all = selected.containsAll(clipboard)
                TriStateCheckboxListItem(
                    onClick = { filesSelector.selected = if (all) selected - clipboard else selected + clipboard },
                    state = when {
                        all -> ToggleableState.On
                        filesSelector.provideClipboardItems() -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    },
                    text = stringRes(R.string.backup_and_restore__back_up__files_clipboard_history),
                )
            }
            CheckboxListItem(
                onClick = { filesSelector.selected = if (part in selected) selected - part else selected + part },
                checked = part in selected,
                text = stringRes(part.label),
                isSecondaryListItem = part in clipboard,
            )
        }
    }
}

@Composable
internal fun CheckboxListItem(
    onClick: () -> Unit,
    checked: Boolean,
    text: String,
    isSecondaryListItem: Boolean = false
) {
    JetPrefListItem(
        modifier = Modifier.rippleClickable(onClick = onClick),
        icon = {
            Row {
                if (isSecondaryListItem) {
                    Spacer(modifier = Modifier.width(40.dp))
                }
                Checkbox(
                    checked = checked,
                    onCheckedChange = null,
                )
            }
        },
        text = text,
    )
}

@Composable
internal fun TriStateCheckboxListItem(
    onClick: () -> Unit,
    state: ToggleableState,
    text: String,
    isSecondaryListItem: Boolean = false,
) {
    JetPrefListItem(
        modifier = Modifier.rippleClickable(onClick = onClick),
        icon = {
            Row {
                if (isSecondaryListItem) {
                    Spacer(modifier = Modifier.width(40.dp))
                }
                TriStateCheckbox(
                    state = state,
                    onClick = null,
                )
            }
        },
        text = text,
    )
}

@Composable
internal fun RadioListItem(
    onClick: () -> Unit,
    selected: Boolean,
    text: String,
    secondaryText: String? = null,
) {
    JetPrefListItem(
        modifier = Modifier.rippleClickable(onClick = onClick),
        icon = {
            RadioButton(
                selected = selected,
                onClick = null,
            )
        },
        text = text,
        secondaryText = secondaryText,
    )
}
