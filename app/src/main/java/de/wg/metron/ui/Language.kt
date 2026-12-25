// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

private const val ANDROID_XML = "http://schemas.android.com/apk/res/android"

/** The languages of Metron, from `res/xml/locales_config.xml`: the file Android's settings read too. */
fun appLanguages(context: Context): List<Locale> = context.resources.getXml(R.xml.locales_config).use { xml ->
    buildList {
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.START_TAG && xml.name == "locale") {
                add(Locale.forLanguageTag(xml.getAttributeValue(ANDROID_XML, "name")))
            }
        }
    }
}

/**
 * The language chosen for Metron, here or in Android's settings, which may name a region with it. Null when Metron
 * follows the system. Android keeps the choice; Metron keeps no copy.
 */
fun chosenLanguage(context: Context): Locale? =
    context.getSystemService(LocaleManager::class.java).applicationLocales.takeUnless { it.isEmpty }?.get(0)

/** Sets the language of Metron alone, or with null follows the system again. */
fun chooseLanguage(context: Context, language: Locale?) {
    context.getSystemService(LocaleManager::class.java).applicationLocales =
        language?.let { LocaleList(it) } ?: LocaleList.getEmptyLocaleList()
}

/** A language by its own name, such as "Deutsch": whoever looks for it can read it. */
fun ownName(language: Locale): String =
    language.getDisplayLanguage(language).replaceFirstChar { it.uppercase(language) }

/** Choosing applies at once, as in Android's settings; Android then draws Metron anew. */
@Composable
fun LanguageDialog(languages: List<Locale>, chosen: Locale?, onChoose: (Locale?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                (listOf(null) + languages).forEach { language ->
                    val selected = language?.language == chosen?.language
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected = selected, role = Role.RadioButton) { onChoose(language) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Text(
                            language?.let(::ownName) ?: stringResource(R.string.language_system),
                            Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
