package dev.aladins.focustube.feature.player.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.Chapter
import dev.aladins.focustube.domain.usecase.ParseChaptersUseCase

/**
 * Chapters card (26): "Chapters" with the count, collapsible (the state is remembered app-wide by
 * the caller). Each 48 dp row is a mono time and the chapter title; tapping it jumps there and
 * plays. The playing chapter ([current]) has a pine time, title and a 3 dp bar on the left.
 */
@Composable
fun ChaptersCard(
    chapters: List<Chapter>,
    current: Int,
    isCollapsed: Boolean,
    onToggle: () -> Unit,
    onJump: (Chapter) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = FocusTubeTheme.spacing
    Surface(
        shape = FocusTubeTheme.shapes.card,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(vertical = spacing.xs)) {
            val stateText = stringResource(if (isCollapsed) R.string.section_collapsed else R.string.section_expanded)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.touchTarget)
                        .clickable(role = Role.Button, onClick = onToggle)
                        .semantics {
                            heading()
                            stateDescription = stateText
                        }
                        .padding(horizontal = spacing.lg)
            ) {
                Text(
                    text = stringResource(R.string.chapters_title),
                    style = FocusTubeTheme.typography.section,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = pluralStringResource(R.plurals.chapters_count, chapters.size, chapters.size).uppercase(),
                    style = FocusTubeTheme.typography.mono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(spacing.sm))
                Icon(
                    painter = painterResource(
                        if (isCollapsed) FocusTubeIcons.ChevronDown else FocusTubeIcons.ChevronUp
                    ),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isCollapsed) {
                chapters.forEachIndexed { i, chapter ->
                    ChapterRow(chapter, isCurrent = i == current, onJump = { onJump(chapter) })
                }
            }
        }
    }
}

@Composable
private fun ChapterRow(chapter: Chapter, isCurrent: Boolean, onJump: () -> Unit) {
    val time = ParseChaptersUseCase.format(chapter.startSeconds)
    val label = stringResource(R.string.chapter_jump, chapter.title, time)
    val color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(FocusTubeTheme.spacing.touchTarget)
                .clickable(onClick = onJump)
                .clearAndSetSemantics {
                    contentDescription = label
                    role = Role.Button
                    selected = isCurrent
                    onClick {
                        onJump()
                        true
                    }
                }
    ) {
        Box(
            Modifier
                .width(CURRENT_BAR)
                .fillMaxHeight()
                .background(if (isCurrent) MaterialTheme.colorScheme.primary else Color.Transparent)
        )
        Spacer(Modifier.width(FocusTubeTheme.spacing.lg - CURRENT_BAR))
        Text(
            text = time,
            style = FocusTubeTheme.typography.mono,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(FocusTubeTheme.spacing.md))
        Text(
            text = chapter.title,
            style = FocusTubeTheme.typography.body,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = FocusTubeTheme.spacing.lg)
        )
    }
}

/** The playing chapter's bar on the left. */
private val CURRENT_BAR = 3.dp

@PreviewLightDark
@Composable
private fun ChaptersCardPreview() {
    FocusTubeTheme {
        ChaptersCard(
            chapters = listOf(Chapter(0, "Intro"), Chapter(65, "The G chord"), Chapter(190, "Changing chords")),
            current = 1,
            isCollapsed = false,
            onToggle = {},
            onJump = {}
        )
    }
}
