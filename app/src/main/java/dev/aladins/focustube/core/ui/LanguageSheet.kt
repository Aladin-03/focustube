package dev.aladins.focustube.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.FtSearchField
import dev.aladins.focustube.core.designsystem.components.FtTextButton
import dev.aladins.focustube.core.designsystem.components.LanguageChip
import dev.aladins.focustube.core.designsystem.components.OptionsSheet
import dev.aladins.focustube.core.designsystem.components.PrimaryButton
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageGroup
import java.util.Locale

/**
 * Language sheet (24), built like the region sheet (13): "Content languages", one line, checkboxes
 * for English, Hindi · Urdu, Spanish and the languages chosen before, "+ Add a language" (a
 * searchable list), Apply. At least one must stay on.
 */
@Composable
fun LanguageSheet(selected: ContentLanguages, onApply: (ContentLanguages) -> Unit, onDismiss: () -> Unit) {
    val ticked = remember { mutableStateListOf<String>().apply { addAll(selected.groups.map { it.key }) } }
    val shown =
        remember {
            mutableStateListOf<String>().apply {
                addAll((STARTERS + selected.groups).map { it.key }.distinct())
            }
        }
    var adding by rememberSaveable { mutableStateOf(false) }
    val spacing = FocusTubeTheme.spacing

    OptionsSheet(onDismiss = onDismiss) {
        if (adding) {
            LanguagePicker(
                exclude = shown.toSet(),
                onPick = { key ->
                    shown.add(key)
                    ticked.add(key)
                    adding = false
                }
            )
            return@OptionsSheet
        }
        Column(Modifier.navigationBarsPadding().padding(bottom = spacing.lg)) {
            Text(
                text = stringResource(R.string.languages_title),
                style = FocusTubeTheme.typography.section,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = spacing.xl).semantics { heading() }
            )
            Text(
                text = stringResource(R.string.languages_line),
                style = FocusTubeTheme.typography.meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = spacing.xl, vertical = spacing.xs)
            )
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(shown, key = { it }) { key ->
                    LanguageRow(
                        name = languageName(LanguageGroup(key)),
                        checked = key in ticked,
                        onToggle = { if (key in ticked) ticked.remove(key) else ticked.add(key) }
                    )
                }
            }
            Row(Modifier.padding(horizontal = spacing.sm)) {
                FtTextButton(text = "+ " + stringResource(R.string.languages_add), onClick = { adding = true })
            }
            if (ticked.isEmpty()) {
                Text(
                    text = stringResource(R.string.languages_need_one),
                    style = FocusTubeTheme.typography.meta,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = spacing.xl)
                )
            }
            PrimaryButton(
                text = stringResource(R.string.action_apply),
                onClick = { onApply(ContentLanguages.of(ticked.map(::LanguageGroup))) },
                enabled = ticked.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xl, vertical = spacing.sm)
            )
        }
    }
}

/** The language chip for [languages], opening the sheet on click (For you, Roadmap and AI search). */
@Composable
fun ContentLanguagesChip(languages: ContentLanguages, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val names = languages.groups.map { spokenName(it) }
    val labels = languages.groups.map { shortLabel(it) }
    LanguageChip(
        summary = labels.joinToString(", "),
        onClick = onClick,
        contentDescription = stringResource(R.string.languages_chip_description, joinNames(names)),
        modifier = modifier
    )
}

/** "English", "Hindi · Urdu", or the language's name in the phone's language. */
@Composable
fun languageName(group: LanguageGroup): String = when (group) {
    LanguageGroup.ENGLISH -> stringResource(R.string.language_english)
    LanguageGroup.HI_UR -> stringResource(R.string.language_hindi_urdu)
    else -> displayName(group.key)
}

/** The chip's short label: "EN", "HI·UR", "ES". */
@Composable
private fun shortLabel(group: LanguageGroup): String =
    if (group == LanguageGroup.HI_UR) stringResource(R.string.language_hindi_urdu_short) else group.key.uppercase()

/** For screen readers: "Hindi and Urdu" instead of "Hindi · Urdu". */
@Composable
private fun spokenName(group: LanguageGroup): String =
    if (group == LanguageGroup.HI_UR) stringResource(R.string.language_hindi_urdu_spoken) else languageName(group)

/** "English, Hindi and Urdu, Spanish". */
private fun joinNames(names: List<String>): String = names.joinToString(", ")

private fun displayName(code: String): String =
    Locale.forLanguageTag(code).let { it.getDisplayLanguage(it).ifBlank { code } }
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }

@Composable
private fun LanguageRow(name: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .heightIn(min = 48.dp)
                .padding(horizontal = FocusTubeTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(FocusTubeTheme.spacing.sm))
        Text(
            text = name,
            style = FocusTubeTheme.typography.body,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Every ISO 639-1 language (Hindi and Urdu as their one group), searchable by name or code. */
@Composable
private fun LanguagePicker(exclude: Set<String>, onPick: (String) -> Unit) {
    val query = rememberTextFieldState()
    val all =
        remember {
            Locale.getISOLanguages().mapNotNull { LanguageGroup.of(it)?.key }.distinct()
                .map { key -> key to if (key == LanguageGroup.HI_UR.key) null else displayName(key) }
        }
    val hindiUrdu = stringResource(R.string.language_hindi_urdu)
    val named = all.map { (key, name) -> key to (name ?: hindiUrdu) }.sortedBy { it.second }
    val needle = query.text.toString().trim()
    val matches =
        named.filter { (key, name) ->
            key !in exclude &&
                (needle.isEmpty() || name.contains(needle, ignoreCase = true) || key.equals(needle, ignoreCase = true))
        }
    Column(Modifier.navigationBarsPadding()) {
        FtSearchField(
            state = query,
            onSearch = {},
            placeholder = stringResource(R.string.languages_search),
            clearDescription = stringResource(R.string.action_clear_search),
            modifier = Modifier.padding(horizontal = FocusTubeTheme.spacing.lg),
            leading = {
                Icon(
                    painter = painterResource(FocusTubeIcons.Translate),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        )
        LazyColumn(contentPadding = PaddingValues(vertical = FocusTubeTheme.spacing.sm)) {
            items(matches, key = { it.first }) { (key, name) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPick(key) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = FocusTubeTheme.spacing.xl),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        name,
                        style = FocusTubeTheme.typography.body,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        key.uppercase(),
                        style = FocusTubeTheme.typography.mono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** Always offered first: English, Hindi · Urdu, Spanish. */
private val STARTERS = listOf(LanguageGroup.ENGLISH, LanguageGroup.HI_UR, LanguageGroup.SPANISH)
