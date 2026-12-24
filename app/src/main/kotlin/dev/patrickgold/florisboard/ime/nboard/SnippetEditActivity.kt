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
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.apptheme.FlorisAppTheme
import dev.patrickgold.florisboard.lib.util.withSettingsLanguage
import dev.patrickgold.florisboard.snippetRepository
import dev.patrickgold.jetpref.datastore.model.observeAsState
import kotlinx.coroutines.launch

/**
 * Sheet for a new note or text shortcut, sitting right above the keyboard. It is a normal activity because an input
 * method cannot host a text field for itself; it is translucent so the app the user was typing in stays visible.
 */
class SnippetEditActivity : ComponentActivity() {
    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_NOTE = "note"
        const val MODE_SHORTCUT = "shortcut"
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withSettingsLanguage())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val isShortcut = intent.getStringExtra(EXTRA_MODE) == MODE_SHORTCUT
        setContent {
            val prefs by FlorisPreferenceStore
            val theme by prefs.other.settingsTheme.observeAsState()
            FlorisAppTheme(theme) {
                SnippetSheet(isShortcut, onCancel = { finish() }, onSave = ::save)
            }
        }
    }

    /** Saves a note, or a text shortcut if [shortcut] is given. */
    private fun save(shortcut: String?, text: String) {
        lifecycleScope.launch {
            val repo = snippetRepository().value
            if (shortcut != null) repo.addAbbreviation(shortcut, text) else repo.addNote(text)
            finish()
        }
    }
}

@Composable
private fun SnippetSheet(isShortcut: Boolean, onCancel: () -> Unit, onSave: (String?, String) -> Unit) {
    var shortcut by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val key = shortcut.trim()
    // The composer only looks up whole words made of letters, anything else would never expand.
    val error = when {
        key.any { !it.isLetter() } -> R.string.nboard__shortcut_invalid
        !saving && key.lowercase() in AbbreviationCache.map -> R.string.nboard__shortcut_exists
        else -> null
    }
    val canSave = !saving && text.isNotBlank() && (!isShortcut || key.isNotEmpty() && error == null)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            // A stray tap outside must not throw away typed text.
            .pointerInput(Unit) { detectTapGestures { if (shortcut.isBlank() && text.isBlank()) onCancel() } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .padding(8.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures { /* Do nothing */ } },
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 12.dp),
            ) {
                Text(
                    text = stringResource(if (isShortcut) R.string.nboard__add_shortcut else R.string.nboard__add_note),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                if (isShortcut) {
                    OutlinedTextField(
                        value = shortcut,
                        onValueChange = { shortcut = it },
                        label = { Text(stringResource(R.string.nboard__shortcut_label)) },
                        placeholder = { Text(stringResource(R.string.nboard__shortcut_placeholder)) },
                        supportingText = { Text(stringResource(error ?: R.string.nboard__shortcut_help)) },
                        isError = error != null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .focusRequester(focusRequester),
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = {
                        Text(stringResource(if (isShortcut) R.string.nboard__expansion_label else R.string.nboard__note_label))
                    },
                    placeholder = {
                        Text(
                            stringResource(
                                if (isShortcut) R.string.nboard__expansion_placeholder else R.string.nboard__note_placeholder,
                            ),
                        )
                    },
                    minLines = if (isShortcut) 2 else 4,
                    maxLines = 6,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isShortcut) Modifier else Modifier.focusRequester(focusRequester)),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.action__cancel)) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            saving = true
                            onSave(key.takeIf { isShortcut }, text)
                        },
                        enabled = canSave,
                    ) { Text(stringResource(R.string.nboard__save)) }
                }
            }
        }
    }
}
