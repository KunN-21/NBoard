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

package dev.patrickgold.florisboard.ime.text

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.nboard.NBoardMenuButton
import dev.patrickgold.florisboard.ime.nboard.NBoardSuggestionEngine
import dev.patrickgold.florisboard.ime.nlp.ClipboardSuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.NlpInlineAutofill
import dev.patrickgold.florisboard.ime.smartbar.CandidatesRow
import dev.patrickgold.florisboard.ime.smartbar.InlineSuggestionsStyleCache
import dev.patrickgold.florisboard.ime.smartbar.InlineSuggestionsUi
import dev.patrickgold.florisboard.ime.smartbar.quickaction.QuickActionsOverflowPanel
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyboardLayout
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.nlpManager
import dev.patrickgold.jetpref.datastore.model.observeAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.florisboard.lib.android.AndroidVersion
import org.florisboard.lib.snygg.ui.SnyggIcon

@Composable
fun TextInputLayout(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val keyboardManager by context.keyboardManager()

    val prefs by FlorisPreferenceStore

    val state by keyboardManager.activeState.collectAsState()
    val evaluator by keyboardManager.activeEvaluator.collectAsState()

    InlineSuggestionsStyleCache()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .wrapContentHeight(),
        ) {
            val editorInstance by context.editorInstance()
            val content by editorInstance.activeContentFlow.collectAsState()
            val editorInfo by editorInstance.activeInfoFlow.collectAsState()
            val textBeforeCursor = content.textBeforeSelection
            // Never learn from or surface personal suggestions for passwords, fields that opt out of
            // personalized learning, or incognito sessions.
            val isPrivate = editorInfo.inputAttributes.isPassword ||
                editorInfo.inputAttributes.flagTextNoSuggestions ||
                editorInfo.imeOptions.flagNoPersonalizedLearning ||
                state.isIncognitoMode
            val showWords by prefs.suggestion.enabled.observeAsState()
            val showEmojis by prefs.emoji.suggestionEnabled.observeAsState()
            val hasSuggestions = !isPrivate && editorInfo.inputAttributes.acceptsWords &&
                textBeforeCursor.length > 1 && (showWords || showEmojis)
            if (!showWords && !showEmojis) {
                // Correcting words needs the dictionary too, which is otherwise loaded with the first suggestions.
                LaunchedEffect(Unit) {
                    withContext(Dispatchers.Default) { NBoardSuggestionEngine.get(context).suggest("") }
                }
            }
            val nlpManager by context.nlpManager()
            val candidates by nlpManager.activeCandidatesFlow.collectAsState()
            val autofill by NlpInlineAutofill.suggestions.collectAsState()
            val hasAutofill = AndroidVersion.ATLEAST_API30_R && autofill.isNotEmpty()
            // The clip that was just copied, offered while the field is still empty.
            val hasClip = !hasSuggestions && candidates.any { it is ClipboardSuggestionCandidate }
            var showToolbar by remember { mutableStateOf(false) }
            LaunchedEffect(textBeforeCursor) {
                if (!hasSuggestions) showToolbar = false
            }
            var showAllSuggestions by remember { mutableStateOf(false) }
            when {
                (hasAutofill || hasClip) && !showToolbar -> Row(Modifier.height(FlorisImeSizing.smartbarHeight)) {
                    NBoardMenuButton(onClick = { showToolbar = true })
                    Box(Modifier.weight(1f)) {
                        if (hasAutofill) InlineSuggestionsUi(autofill) else CandidatesRow()
                    }
                }
                hasSuggestions && !showToolbar -> dev.patrickgold.florisboard.ime.nboard.NBoardSuggestionBar(
                    textBeforeCursor = textBeforeCursor,
                    isPrivate = isPrivate,
                    subtype = evaluator.subtype,
                    showWords = showWords,
                    showEmojis = showEmojis,
                    onOpenToolbar = { showToolbar = true },
                    showAll = showAllSuggestions,
                    onShowAllChange = { showAllSuggestions = it },
                )
                else -> dev.patrickgold.florisboard.ime.nboard.NBoardToolbar(
                    showSuggestions = hasSuggestions || hasAutofill || hasClip,
                    onShowSuggestions = { showToolbar = false },
                )
            }
            if (state.isActionsOverflowVisible) {
                QuickActionsOverflowPanel()
            } else {
                Box {
                    if (evaluator.state.isIncognitoMode) {
                        SnyggIcon(
                            FlorisImeUi.IncognitoModeIndicator.elementName,
                            modifier = Modifier
                                .matchParentSize()
                                .align(Alignment.Center),
                            painter = painterResource(R.drawable.ic_incognito),
                        )
                    }
                    TextKeyboardLayout(evaluator = evaluator)
                    if (showAllSuggestions) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(Color.Black.copy(alpha = 0.4f))
                                .pointerInput(Unit) { detectTapGestures { showAllSuggestions = false } },
                        )
                    }
                }
            }
        }
    }
}
