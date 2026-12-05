package dev.aladins.focustube.core.designsystem.theme

import androidx.compose.ui.unit.dp

/**
 * Spacing and size tokens on the 4 dp grid from docs/DESIGN.md.
 * Read them through [FocusTubeTheme.spacing].
 */
object FocusTubeSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp

    /** Left and right padding of every screen. */
    val screenHorizontal = 16.dp

    /** Content never grows wider than this; on tablets it is centred (phone-like width). */
    val contentMaxWidth = 600.dp

    /** Minimum touch target. */
    val touchTarget = 48.dp

    /**
     * Drawn size of the small icon actions (Watch later and Mark complete stacked at the end of a
     * video row, thumbs, the roadmap's Done check, the player's pills), so a row keeps its height.
     * Their touch area is still 48 dp (DESIGN.md): Compose extends it around the 44 dp drawing,
     * which TouchTargetsAndLabelsTest checks on the phone.
     */
    val compactTouchTarget = 44.dp

    /** Height of the top bar. */
    val topBarHeight = 64.dp

    /** Primary button height on most screens. */
    val buttonHeight = 48.dp

    /** Primary button height on onboarding. */
    val buttonHeightLarge = 56.dp
}
