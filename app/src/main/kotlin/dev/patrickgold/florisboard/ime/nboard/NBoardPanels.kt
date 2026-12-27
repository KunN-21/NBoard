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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.FlorisImeService
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.ImeUiMode
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.keyboard.KeyData
import dev.patrickgold.florisboard.ime.media.KeyboardLikeButton
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.jetpref.datastore.model.observeAsState
import kotlinx.coroutines.launch
import org.florisboard.lib.android.isOrientationLandscape
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.ui.SnyggButton
import org.florisboard.lib.snygg.ui.SnyggColumn
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery

internal val PanelShape = RoundedCornerShape(12.dp)

/** Panel colors taken from the active keyboard theme, so panels never clash with the keys. */
internal class NBoardPanelColors(
    val foreground: Color,
    val muted: Color,
    val tile: Color,
    val accent: Color,
    val onAccent: Color,
)

@Composable
internal fun nboardPanelColors(): NBoardPanelColors {
    val window = rememberSnyggThemeQuery(FlorisImeUi.Window.elementName)
    val tile = rememberSnyggThemeQuery(FlorisImeUi.SmartbarActionTile.elementName)
    // The only element every bundled theme paints with its primary color.
    val accent = rememberSnyggThemeQuery(FlorisImeUi.SmartbarActionsOverflowCustomizeButton.elementName)
    val foreground = window.foreground()
    return NBoardPanelColors(
        foreground = foreground,
        muted = foreground.copy(alpha = 0.7f),
        tile = tile.background(),
        accent = accent.background(),
        onAccent = accent.foreground(),
    )
}

/** Centered icon, title and optional hint for a panel that has nothing to show yet. */
@Composable
internal fun NBoardPanelEmpty(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    action: @Composable () -> Unit = {},
) {
    val colors = nboardPanelColors()
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(36.dp), tint = colors.muted)
        Text(title, color = colors.foreground, fontSize = 16.sp, textAlign = TextAlign.Center)
        if (message != null) {
            Text(message, color = colors.muted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
        }
        action()
    }
}

/** Toolbar shown above the letter keyboard. */
@Composable
fun NBoardToolbar() {
    val keyboardManager by LocalContext.current.keyboardManager()
    val dispatcher = keyboardManager.inputEventDispatcher
    val colors = nboardPanelColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FlorisImeSizing.smartbarHeight),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable
        fun Tool(icon: ImageVector, label: Int, onClick: () -> Unit) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClickLabel = stringRes(label), onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = stringRes(label), tint = colors.foreground)
            }
        }
        Tool(Icons.Outlined.Mic, R.string.nboard__voice) { dispatcher.sendDownUp(TextKeyData.VOICE_INPUT) }
        Tool(Icons.Outlined.Checkroom, R.string.nboard__theme) { openSettings("settings/theme") }
        Tool(Icons.Outlined.Settings, R.string.nboard__settings) {
            keyboardManager.activeState.imeUiMode = ImeUiMode.QUICK_SETTINGS
        }
        Tool(Icons.AutoMirrored.Outlined.StickyNote2, R.string.clipboard__header_title) {
            keyboardManager.activeState.imeUiMode = ImeUiMode.CLIPBOARD
        }
        Tool(Icons.Outlined.TextFields, R.string.nboard__select_text) {
            keyboardManager.activeState.imeUiMode = ImeUiMode.SELECTION
        }
        Tool(Icons.Outlined.SentimentSatisfied, R.string.nboard__emoji) {
            keyboardManager.activeState.imeUiMode = ImeUiMode.MEDIA
        }
    }
}

private fun openSettings(path: String) = FlorisImeService.launchSettings(path)

@Composable
internal fun PanelBackButton() {
    val keyboardManager by LocalContext.current.keyboardManager()
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(48.dp)
            .clickable { keyboardManager.activeState.imeUiMode = ImeUiMode.TEXT },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringRes(R.string.nboard__back),
            tint = nboardPanelColors().foreground,
        )
    }
}

@Composable
private fun PanelHeader(title: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FlorisImeSizing.smartbarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PanelBackButton()
        Text(
            stringRes(title),
            color = nboardPanelColors().foreground,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Text selection panel. */
@Composable
fun SelectionPanel() {
    val keyboardManager by LocalContext.current.keyboardManager()
    val state by keyboardManager.activeState.collectAsState()
    val dispatcher = keyboardManager.inputEventDispatcher
    val colors = nboardPanelColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(FlorisImeSizing.imeUiHeight()),
    ) {
        PanelHeader(R.string.nboard__select_text)
        Row(modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
            @Composable
            fun RowScope.Arrow(data: KeyData, icon: ImageVector, label: Int) {
                KeyboardLikeButton(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    inputEventDispatcher = dispatcher,
                    keyData = data,
                    elementName = FlorisImeUi.SmartbarActionKey.elementName,
                ) {
                    Icon(icon, stringRes(label), Modifier.size(32.dp), tint = colors.foreground)
                }
            }
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.weight(1f)) {
                    Spacer(Modifier.weight(1f))
                    Arrow(TextKeyData.ARROW_UP, Icons.Default.KeyboardArrowUp, R.string.quick_action__arrow_up)
                    Spacer(Modifier.weight(1f))
                }
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Arrow(TextKeyData.ARROW_LEFT, Icons.AutoMirrored.Filled.KeyboardArrowLeft, R.string.quick_action__arrow_left)
                    PanelButton(
                        text = stringRes(R.string.nboard__select),
                        data = TextKeyData.CLIPBOARD_SELECT,
                        highlighted = state.isManualSelectionMode || state.isSelectionMode,
                    )
                    Arrow(TextKeyData.ARROW_RIGHT, Icons.AutoMirrored.Filled.KeyboardArrowRight, R.string.quick_action__arrow_right)
                }
                Row(Modifier.weight(1f)) {
                    Arrow(TextKeyData.MOVE_START_OF_LINE, Icons.Default.FirstPage, R.string.nboard__line_start)
                    Arrow(TextKeyData.ARROW_DOWN, Icons.Default.KeyboardArrowDown, R.string.quick_action__arrow_down)
                    Arrow(TextKeyData.MOVE_END_OF_LINE, Icons.Default.LastPage, R.string.nboard__line_end)
                }
            }
            Spacer(Modifier.size(16.dp))
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PanelButton(stringRes(R.string.nboard__select_all), TextKeyData.CLIPBOARD_SELECT_ALL)
                    PanelButton(stringRes(R.string.nboard__delete), TextKeyData.DELETE, Icons.AutoMirrored.Outlined.Backspace)
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PanelButton(stringRes(R.string.nboard__copy), TextKeyData.CLIPBOARD_COPY)
                    PanelButton(stringRes(R.string.nboard__cut), TextKeyData.CLIPBOARD_CUT)
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PanelButton(stringRes(R.string.nboard__paste), TextKeyData.CLIPBOARD_PASTE)
                    PanelButton(
                        stringRes(R.string.nboard__enter),
                        TextKeyData(code = dev.patrickgold.florisboard.ime.text.key.KeyCode.ENTER),
                        Icons.AutoMirrored.Filled.KeyboardReturn,
                        highlighted = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.PanelButton(
    text: String,
    data: KeyData,
    icon: ImageVector? = null,
    highlighted: Boolean = false,
) {
    val keyboardManager by LocalContext.current.keyboardManager()
    val evaluator by keyboardManager.activeEvaluator.collectAsState()
    val enabled = evaluator.evaluateEnabled(data)
    val colors = nboardPanelColors()
    val color = if (highlighted) colors.onAccent else colors.foreground
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(PanelShape)
            .background(if (highlighted) colors.accent else colors.tile),
    ) {
        if (enabled) {
            KeyboardLikeButton(
                modifier = Modifier.fillMaxSize(),
                inputEventDispatcher = keyboardManager.inputEventDispatcher,
                keyData = data,
                elementName = FlorisImeUi.SmartbarActionKey.elementName,
            ) {
                PanelButtonContent(text, icon, color)
            }
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PanelButtonContent(text, icon, color.copy(alpha = 0.38f))
            }
        }
    }
}

@Composable
private fun PanelButtonContent(text: String, icon: ImageVector?, color: Color) {
    if (icon != null) {
        Icon(icon, contentDescription = text, tint = color)
    } else {
        Text(text, color = color, fontSize = 15.sp, maxLines = 1, softWrap = false)
    }
}

/** Quick settings grid. */
@Composable
fun QuickSettingsPanel() {
    val prefs by FlorisPreferenceStore
    val keyboardManager by LocalContext.current.keyboardManager()
    val state by keyboardManager.activeState.collectAsState()
    val scope = rememberCoroutineScope()
    val audio by prefs.inputFeedback.audioEnabled.observeAsState()
    val haptic by prefs.inputFeedback.hapticEnabled.observeAsState()
    val numberRow by prefs.keyboard.numberRow.observeAsState()
    val evaluator by keyboardManager.activeEvaluator.collectAsState()
    val split by prefs.keyboard.splitLandscape.observeAsState()
    val oneHanded by prefs.keyboard.oneHandedModeEnabled.observeAsState()
    val colors = nboardPanelColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(FlorisImeSizing.imeUiHeight()),
    ) {
        Row(Modifier.fillMaxWidth().height(FlorisImeSizing.smartbarHeight), verticalAlignment = Alignment.CenterVertically) {
            Text(stringRes(R.string.nboard__settings), Modifier.padding(start = 12.dp), color = colors.foreground, fontSize = 17.sp)
            Text(
                stringRes(R.string.nboard__hold_for_app_settings),
                Modifier.weight(1f).padding(horizontal = 12.dp),
                color = colors.muted, fontSize = 12.sp, textAlign = TextAlign.End,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.width(48.dp).fillMaxHeight().clickable { keyboardManager.activeState.imeUiMode = ImeUiMode.TEXT },
                contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Keyboard, stringRes(R.string.clip__back_to_text_input), tint = colors.foreground)
            }
        }
        /**
         * [active] is the state of a toggle; null marks a tile that only opens another screen. Holding a tile opens
         * [settings], the page in the app that has the same setting.
         */
        @Composable
        fun RowScope.Tile(
            icon: ImageVector,
            label: Int,
            settings: String?,
            active: Boolean? = null,
            onClick: () -> Unit = { FlorisImeService.launchSettings(settings) },
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(PanelShape)
                    .combinedClickable(
                        role = if (active != null) Role.Switch else Role.Button,
                        onLongClickLabel = stringRes(R.string.nboard__settings),
                        onLongClick = { FlorisImeService.launchSettings(settings) },
                        onClick = onClick,
                    )
                    .semantics { if (active != null) toggleableState = ToggleableState(active) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(PanelShape)
                        .background(if (active == true) colors.accent else colors.tile),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = if (active == true) colors.onAccent else colors.foreground)
                }
                Text(
                    stringRes(label),
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = colors.foreground,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val landscape = LocalConfiguration.current.isOrientationLandscape()
        val tiles = buildList<@Composable RowScope.() -> Unit> {
            add {
                Tile(Icons.AutoMirrored.Outlined.VolumeUp, R.string.nboard__sound, "settings/keyboard/input-feedback", audio) {
                    scope.launch { prefs.inputFeedback.audioEnabled.set(!audio) }
                }
            }
            add {
                Tile(Icons.Outlined.Vibration, R.string.nboard__vibration, "settings/keyboard/input-feedback", haptic) {
                    scope.launch { prefs.inputFeedback.hapticEnabled.set(!haptic) }
                }
            }
            add {
                Tile(Icons.Outlined.Dialpad, R.string.nboard__number_row, "settings/keyboard", numberRow) {
                    scope.launch { prefs.keyboard.numberRow.set(!numberRow) }
                }
            }
            add {
                Tile(Icons.Outlined.VerticalSplit, R.string.nboard__split_landscape, "settings/keyboard", split) {
                    scope.launch { prefs.keyboard.splitLandscape.set(!split) }
                }
            }
            // One-handed mode has no effect in landscape.
            if (!landscape) add {
                Tile(Icons.Outlined.PanTool, R.string.nboard__one_handed, "settings/keyboard", oneHanded) {
                    scope.launch { keyboardManager.toggleOneHandedMode() }
                }
            }
            add {
                Tile(Icons.Outlined.VisibilityOff, R.string.nboard__incognito, "settings/typing", state.isIncognitoMode) {
                    // The app's "always on" and "always off" win over this tile.
                    if (evaluator.evaluateEnabled(TextKeyData.TOGGLE_INCOGNITO_MODE)) {
                        keyboardManager.inputEventDispatcher.sendDownUp(TextKeyData.TOGGLE_INCOGNITO_MODE)
                    } else {
                        openSettings("settings/typing")
                    }
                }
            }
            add { Tile(Icons.Outlined.AspectRatio, R.string.nboard__size, "settings/keyboard") }
            add { Tile(Icons.Outlined.Checkroom, R.string.nboard__theme, "settings/theme") }
            add { Tile(Icons.Outlined.Tune, R.string.nboard__more, null) }
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tiles.chunked(if (landscape) 4 else 3).forEach { row ->
                Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { it() }
                }
            }
        }
    }
}

/** Drawn inside the panel like the clipboard's clear-all dialog, as a keyboard has no window for a real one. */
@Composable
fun NBoardDeleteDialog(message: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center,
    ) {
        SnyggColumn(
            elementName = FlorisImeUi.ClipboardClearAllDialog.elementName,
            modifier = Modifier
                .width(280.dp)
                .pointerInput(Unit) { detectTapGestures { /* Do nothing */ } },
        ) {
            SnyggText(
                elementName = FlorisImeUi.ClipboardClearAllDialogMessage.elementName,
                text = message,
            )
            SnyggRow(FlorisImeUi.ClipboardClearAllDialogButtons.elementName) {
                Spacer(modifier = Modifier.weight(1f))
                SnyggButton(
                    elementName = FlorisImeUi.ClipboardClearAllDialogButton.elementName,
                    attributes = mapOf("action" to "no"),
                    onClick = onDismiss,
                ) {
                    SnyggText(text = stringRes(R.string.action__cancel))
                }
                SnyggButton(
                    elementName = FlorisImeUi.ClipboardClearAllDialogButton.elementName,
                    attributes = mapOf("action" to "yes"),
                    onClick = onConfirm,
                ) {
                    SnyggText(text = stringRes(R.string.action__delete))
                }
            }
        }
    }
}
