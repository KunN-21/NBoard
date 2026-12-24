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
package dev.patrickgold.florisboard.lib.util

import android.content.Context
import android.content.res.Configuration
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.lib.FlorisLocale

/** Returns a context whose resources use the app language chosen in the settings. */
fun Context.withSettingsLanguage(): Context {
    val prefs by FlorisPreferenceStore
    val tag = prefs.other.settingsLanguage.get()
    val locale = if (tag == "auto") FlorisLocale.default() else FlorisLocale.fromTag(tag)
    val config = Configuration(resources.configuration)
    config.setLocale(locale.base)
    return createConfigurationContext(config)
}
