package dev.aladins.focustube.core.designsystem.icons

import androidx.annotation.DrawableRes
import dev.aladins.focustube.R

/**
 * Every icon FocusTube uses, in one place. Material Symbols Rounded (outlined), stored as
 * vector drawables. Use with `painterResource(FocusTubeIcons.Search)`.
 */
object FocusTubeIcons {
    @DrawableRes val Picks = R.drawable.ic_auto_awesome

    @DrawableRes val Channels = R.drawable.ic_smart_display

    @DrawableRes val Search = R.drawable.ic_search

    @DrawableRes val Library = R.drawable.ic_bookmark

    @DrawableRes val Settings = R.drawable.ic_settings

    @DrawableRes val Back = R.drawable.ic_arrow_back

    @DrawableRes val ChevronDown = R.drawable.ic_expand_more

    @DrawableRes val Add = R.drawable.ic_add

    @DrawableRes val Globe = R.drawable.ic_language

    /** Content languages chip (v1.1). */
    @DrawableRes val Translate = R.drawable.ic_translate

    /** Summarize in the player (v1.1). */
    @DrawableRes val Summarize = R.drawable.ic_summarize

    @DrawableRes val Edit = R.drawable.ic_edit

    @DrawableRes val Info = R.drawable.ic_info

    /** FocusTube's mark (the launcher icon's foreground: white, on a 108 dp canvas). */
    @DrawableRes val LogoMark = R.drawable.ic_launcher_foreground

    @DrawableRes val Close = R.drawable.ic_close

    @DrawableRes val Refresh = R.drawable.ic_refresh

    @DrawableRes val Clock = R.drawable.ic_schedule

    @DrawableRes val ChevronRight = R.drawable.ic_chevron_right

    @DrawableRes val Replay = R.drawable.ic_replay

    @DrawableRes val Recent = R.drawable.ic_history

    @DrawableRes val Offline = R.drawable.ic_wifi_off

    @DrawableRes val Fullscreen = R.drawable.ic_fullscreen

    @DrawableRes val FullscreenExit = R.drawable.ic_fullscreen_exit

    @DrawableRes val ChevronUp = R.drawable.ic_expand_less

    /** Watch later: saved (the outline is [Library]). */
    @DrawableRes val BookmarkFilled = R.drawable.ic_bookmark_filled

    @DrawableRes val Delete = R.drawable.ic_delete

    /** Mark complete (outlined: not completed). */
    @DrawableRes val CheckCircle = R.drawable.ic_check_circle

    /** Completed (filled). */
    @DrawableRes val CheckCircleFilled = R.drawable.ic_check_circle_filled

    /** Thumbs up, "Helpful" (outlined: not given). */
    @DrawableRes val ThumbUp = R.drawable.ic_thumb_up

    /** Thumbs up given (filled). */
    @DrawableRes val ThumbUpFilled = R.drawable.ic_thumb_up_filled

    /** Thumbs down, "Not for my goal". */
    @DrawableRes val ThumbDown = R.drawable.ic_thumb_down

    @DrawableRes val ThumbDownFilled = R.drawable.ic_thumb_down_filled

    /** More options (⋯). */
    @DrawableRes val More = R.drawable.ic_more_horiz

    /** Never show this channel. */
    @DrawableRes val Block = R.drawable.ic_block
}
