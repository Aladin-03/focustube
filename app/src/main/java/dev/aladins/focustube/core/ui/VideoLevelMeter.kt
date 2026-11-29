package dev.aladins.focustube.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.LevelMeter
import dev.aladins.focustube.domain.model.Level

/** The [LevelMeter] for a video's level: 1, 2 or 3 bars and the level word. */
@Composable
fun VideoLevelMeter(level: Level, modifier: Modifier = Modifier) {
    val (bars, label) =
        when (level) {
            Level.Beginner -> 1 to R.string.level_beginner
            Level.Intermediate -> 2 to R.string.level_intermediate
            Level.Advanced -> 3 to R.string.level_advanced
        }
    LevelMeter(filled = bars, label = stringResource(label), modifier = modifier)
}
