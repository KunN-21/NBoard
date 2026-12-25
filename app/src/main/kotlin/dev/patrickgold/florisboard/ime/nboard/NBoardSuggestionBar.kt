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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.ImeUiMode
import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.dictionary.DictionaryManager
import dev.patrickgold.florisboard.ime.editor.InputAttributes
import dev.patrickgold.florisboard.ime.input.LocalInputFeedbackController
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.media.emoji.Emoji
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.keyboardManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery

/**
 * Replaces the feature toolbar while the editor has text: personal next-word suggestions plus
 * Vietnamese emoji suggestions for the word being typed.
 */
internal val AddressVariations = setOf(
    InputAttributes.Variation.EMAIL_ADDRESS,
    InputAttributes.Variation.WEB_EMAIL_ADDRESS,
    InputAttributes.Variation.URI,
)

@Composable
fun NBoardSuggestionBar(
    textBeforeCursor: String,
    subtype: Subtype,
    isPrivate: Boolean = false,
    showWords: Boolean = true,
    showEmojis: Boolean = true,
    onOpenToolbar: () -> Unit = {},
    showAll: Boolean = false,
    onShowAllChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val keyboardManager by context.keyboardManager()
    val editorInstance by context.editorInstance()
    val prefs by FlorisPreferenceStore
    val inputFeedbackController = LocalInputFeedbackController.current
    val engine = remember { NBoardSuggestionEngine.get(context) }
    var dismissedVersion by remember { mutableIntStateOf(0) }
    var suggestions by remember { mutableStateOf(emptyList<NBoardSuggestion>()) }
    val style = rememberSnyggThemeQuery(FlorisImeUi.SmartbarCandidateWord.elementName)
    val popupStyle = rememberSnyggThemeQuery(FlorisImeUi.MediaEmojiKeyPopupBox.elementName)
    val currentOnShowAllChange by rememberUpdatedState(onShowAllChange)
    LaunchedEffect(textBeforeCursor) { currentOnShowAllChange(false) }
    DisposableEffect(Unit) { onDispose { currentOnShowAllChange(false) } }

    // Off the main thread, so looking up words never holds back the next key press.
    LaunchedEffect(textBeforeCursor, isPrivate, dismissedVersion, subtype, showWords, showEmojis) {
        suggestions = if (isPrivate) emptyList() else withContext(Dispatchers.Default) {
            // Addresses are no words, and private.
            if (editorInstance.activeInfo.inputAttributes.variation !in AddressVariations) engine.learn(textBeforeCursor)
            val typed = NBoardText.trailingWord(textBeforeCursor)
            val dictionaries = DictionaryManager.default()
            if (typed.isNotEmpty()) dictionaries.loadUserDictionariesIfNecessary()
            engine.suggest(
                textBeforeCursor,
                personalWords = if (typed.isEmpty()) emptyList() else {
                    dictionaries.queryUserDictionary(typed, subtype.primaryLocale).map { it.text.toString() }
                },
                vietnamese = subtype.primaryLocale.language == "vi",
                qwerty = subtype.layoutMap.characters == Subtype.DEFAULT.layoutMap.characters,
                toneStyle = prefs.keyboard.telexToneStyle.get(),
            ).filter { if (it.kind == NBoardSuggestionKind.EMOJI) showEmojis else showWords }
        }
    }

    fun commit(suggestion: NBoardSuggestion) {
        inputFeedbackController.keyPress()
        if (suggestion.kind == NBoardSuggestionKind.EMOJI) {
            keyboardManager.inputEventDispatcher.sendDownUp(Emoji(suggestion.text, "", emptyList()))
            return
        }
        val before = editorInstance.activeContent.textBeforeSelection
        if (suggestion.isCompletion) {
            val typed = NBoardText.trailingWord(before)
            // The list can lag one key press behind; never insert a completion of an older word.
            if (typed.isNotEmpty() && before == textBeforeCursor && typed == suggestion.typedWord) {
                editorInstance.commitSuggestion(typed.length, suggestion.text)
            }
            return
        }
        // Suggestions follow the typed text, so add the separating space the user would otherwise
        // have to type (and that kept "đi" and "chơi" glued together before).
        val prefix = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        editorInstance.commitSuggestion(0, prefix + suggestion.text)
    }

    fun dismiss(suggestion: NBoardSuggestion) {
        engine.dismiss(suggestion.text)
        dismissedVersion++
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FlorisImeSizing.smartbarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NBoardMenuButton(onOpenToolbar)
        val shown = suggestions.take(BAR_COUNT)
        shown.forEachIndexed { index, suggestion ->
            val isMiddle = index == shown.size / 2
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .combinedClickable(
                        onClick = {
                            onShowAllChange(false)
                            commit(suggestion)
                        },
                        onLongClickLabel = if (isMiddle) stringRes(R.string.nboard__more_suggestions) else null,
                        onLongClick = if (isMiddle) ({ onShowAllChange(true) }) else null,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                SuggestionLabel(suggestion, style.foreground(), onDelete = { dismiss(suggestion) }.takeIf { showAll })
                // In landscape the bar is too low for the dots, which would cover the word.
                if (isMiddle && FlorisImeSizing.smartbarHeight >= 36.dp) {
                    Row(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        repeat(3) { Box(Modifier.size(4.dp).background(style.foreground(), CircleShape)) }
                    }
                }
            }
        }
        if (shown.isEmpty()) Spacer(Modifier.weight(1f))
        Icon(
            imageVector = Icons.Outlined.SentimentSatisfied,
            contentDescription = null,
            tint = style.foreground(),
            modifier = Modifier
                .fillMaxHeight()
                .width(44.dp)
                .clickable {
                    inputFeedbackController.keyPress()
                    keyboardManager.activeState.imeUiMode = ImeUiMode.MEDIA
                }
                .padding(horizontal = 10.dp),
        )
    }

    val more = suggestions.drop(BAR_COUNT)
    if (showAll && more.isNotEmpty()) {
        var isDeleting by remember { mutableStateOf(false) }
        // Touches outside must reach the delete buttons in the bar, so the dimmed keyboard closes this instead.
        Popup(
            popupPositionProvider = AboveAnchor,
            properties = PopupProperties(dismissOnClickOutside = false, clippingEnabled = false),
        ) {
            SnyggBox(
                elementName = FlorisImeUi.MediaEmojiKeyPopupBox.elementName,
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(0.88f),
            ) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    for (row in more.chunked(BAR_COUNT)) {
                        Row(Modifier.fillMaxWidth()) {
                            for (suggestion in row) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .combinedClickable(
                                            onClick = {
                                                onShowAllChange(false)
                                                commit(suggestion)
                                            },
                                            onLongClickLabel = stringRes(R.string.nboard__delete),
                                            onLongClick = { isDeleting = true },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SuggestionLabel(
                                        suggestion,
                                        popupStyle.foreground(),
                                        onDelete = { dismiss(suggestion) }.takeIf { isDeleting },
                                    )
                                }
                            }
                            repeat(BAR_COUNT - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

private const val BAR_COUNT = 3

/** Opens the feature toolbar in place of what the bar shows now. */
@Composable
fun NBoardMenuButton(onClick: () -> Unit) {
    val inputFeedbackController = LocalInputFeedbackController.current
    Icon(
        imageVector = Icons.Filled.Menu,
        contentDescription = stringRes(R.string.nboard__more),
        tint = rememberSnyggThemeQuery(FlorisImeUi.SmartbarCandidateWord.elementName).foreground(),
        modifier = Modifier
            .fillMaxHeight()
            .width(44.dp)
            .clickable {
                inputFeedbackController.keyPress()
                onClick()
            }
            .padding(horizontal = 10.dp),
    )
}

/** Centers a popup right above the suggestion bar, over the app the user is typing in. */
private object AboveAnchor : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ) = IntOffset(
        x = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2,
        y = (anchorBounds.top - popupContentSize.height).coerceAtLeast(0),
    )
}

@Composable
private fun SuggestionLabel(suggestion: NBoardSuggestion, color: Color, onDelete: (() -> Unit)?) {
    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (suggestion.follows != null) {
            // Gives way first when space is tight: the suggested word matters more.
            Text(
                text = suggestion.follows,
                color = color.copy(alpha = 0.55f),
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(end = 4.dp),
            )
        }
        Text(
            text = suggestion.text,
            color = color,
            fontSize = if (suggestion.kind == NBoardSuggestionKind.EMOJI) 22.sp else 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (suggestion.follows == null) Modifier.weight(1f, fill = false) else Modifier,
        )
        if (onDelete != null) {
            Box(
                modifier = Modifier.size(width = 24.dp, height = 40.dp).clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringRes(R.string.nboard__delete) + " " + suggestion.text,
                    tint = color,
                    modifier = Modifier.size(16.dp).background(color.copy(alpha = 0.25f), CircleShape).padding(3.dp),
                )
            }
        }
    }
}
