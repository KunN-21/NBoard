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

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.ImeUiMode
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.snippetRepository
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.stringRes

enum class ClipboardPanelTab { NOTES, CLIPBOARD, ABBREVIATIONS }

/** Keeps the last card clear of the floating add button. */
private val SnippetListPadding = PaddingValues(top = 4.dp, bottom = 80.dp)

/** Header: back arrow plus the three panel tabs. */
@Composable
fun NBoardClipboardHeader(
    current: ClipboardPanelTab,
    onSelect: (ClipboardPanelTab) -> Unit,
) {
    val colors = nboardPanelColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FlorisImeSizing.smartbarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PanelBackButton()
        ClipboardPanelTab.entries.forEach { tab ->
            val label = when (tab) {
                ClipboardPanelTab.NOTES -> R.string.nboard__tab_notes
                ClipboardPanelTab.CLIPBOARD -> R.string.clipboard__header_title
                ClipboardPanelTab.ABBREVIATIONS -> R.string.nboard__tab_shortcuts
            }
            val active = tab == current
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringRes(label),
                    color = if (active) colors.accent else colors.muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (active) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .size(width = 32.dp, height = 3.dp)
                            .background(colors.accent, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun SnippetCard(onClick: () -> Unit, onDelete: () -> Unit, content: @Composable () -> Unit) {
    val colors = nboardPanelColors()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(PanelShape)
            .background(colors.tile)
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(12.dp)) { content() }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = stringRes(R.string.nboard__delete), tint = colors.muted)
            }
        }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    val colors = nboardPanelColors()
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.BottomEnd) {
        FloatingActionButton(onClick = onClick, containerColor = colors.accent, contentColor = colors.onAccent) {
            Icon(Icons.Default.Add, contentDescription = stringRes(R.string.nboard__add))
        }
    }
}

private fun openSnippetEditor(context: android.content.Context, mode: String) {
    context.startActivity(
        Intent(context, SnippetEditActivity::class.java)
            // Extras do not tell intents apart, so an unfinished note would be reused for a shortcut.
            .setAction(mode)
            .putExtra(SnippetEditActivity.EXTRA_MODE, mode)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

@Composable
fun NotesPanel() {
    val context = LocalContext.current
    val editorInstance by context.editorInstance()
    val keyboardManager by context.keyboardManager()
    val repository by context.snippetRepository()
    val notes by repository.notes().collectAsState(initial = emptyList())
    var pendingDelete by remember { mutableStateOf<NoteEntity?>(null) }
    val scope = rememberCoroutineScope()
    val colors = nboardPanelColors()
    Box(Modifier.fillMaxSize()) {
        if (notes.isEmpty()) {
            NBoardPanelEmpty(Icons.AutoMirrored.Outlined.StickyNote2, stringRes(R.string.nboard__notes_empty))
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = SnippetListPadding) {
                items(notes, key = { it.id }) { note ->
                    SnippetCard(
                        onClick = {
                            editorInstance.commitText(note.text)
                            keyboardManager.activeState.imeUiMode = ImeUiMode.TEXT
                        },
                        onDelete = { pendingDelete = note },
                    ) {
                        Text(note.text, color = colors.foreground, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        AddButton { openSnippetEditor(context, SnippetEditActivity.MODE_NOTE) }
        pendingDelete?.let { item ->
            NBoardDeleteDialog(
                message = stringRes(R.string.action__delete_confirm_message, "name" to item.text.take(40)),
                onDismiss = { pendingDelete = null },
                onConfirm = {
                    pendingDelete = null
                    scope.launch { repository.deleteNote(item.id) }
                },
            )
        }
    }
}

@Composable
fun AbbreviationsPanel() {
    val context = LocalContext.current
    val editorInstance by context.editorInstance()
    val keyboardManager by context.keyboardManager()
    val repository by context.snippetRepository()
    val items by repository.abbreviations().collectAsState(initial = emptyList())
    var pendingDelete by remember { mutableStateOf<AbbreviationEntity?>(null) }
    val scope = rememberCoroutineScope()
    val colors = nboardPanelColors()
    Box(Modifier.fillMaxSize()) {
        if (items.isEmpty()) {
            NBoardPanelEmpty(Icons.Outlined.ShortText, stringRes(R.string.nboard__shortcuts_empty))
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = SnippetListPadding) {
                items(items, key = { it.id }) { item ->
                    SnippetCard(
                        onClick = {
                            editorInstance.commitText(item.expansion)
                            keyboardManager.activeState.imeUiMode = ImeUiMode.TEXT
                        },
                        onDelete = { pendingDelete = item },
                    ) {
                        Text(item.shortcut, color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Text(item.expansion, color = colors.foreground, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        AddButton { openSnippetEditor(context, SnippetEditActivity.MODE_SHORTCUT) }
        pendingDelete?.let { item ->
            NBoardDeleteDialog(
                message = stringRes(R.string.action__delete_confirm_message, "name" to item.shortcut.take(40)),
                onDismiss = { pendingDelete = null },
                onConfirm = {
                    pendingDelete = null
                    scope.launch { repository.deleteAbbreviation(item.id) }
                },
            )
        }
    }
}
