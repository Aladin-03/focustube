package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/**
 * The card one video sits in, so its thumbnail, text, reason and actions read as one unit: the
 * theme's surface colour (a step up from the paper background, in light and dark), 18 dp card
 * corners, no shadow and no border. It clips to its corners, so tap ripples stay inside.
 * [PickCard] and [VideoRow] draw themselves in it; nothing else copies the look.
 *
 * The card adds no padding itself: each part pads by [videoCardPadding] (rows:
 * [videoRowCardPadding]), so a clickable part can ripple right up to the card's edge and 48 dp
 * buttons can sit closer to it.
 */
@Composable
fun VideoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(FocusTubeTheme.shapes.card)
                .background(MaterialTheme.colorScheme.surface),
        content = content
    )
}

/** The inner padding of a big [VideoCard] (a pick): 12 dp, between its edge and its content. */
val videoCardPadding: Dp
    @Composable get() = FocusTubeTheme.spacing.md

/**
 * The inner padding of a row's [VideoCard]: 10 dp, a little less than a pick's, so the text beside
 * the 136 dp thumbnail keeps as much width as it can at 200% text.
 */
val videoRowCardPadding: Dp = 10.dp
