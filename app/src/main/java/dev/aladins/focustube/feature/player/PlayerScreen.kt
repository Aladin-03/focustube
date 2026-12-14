package dev.aladins.focustube.feature.player

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.EmptyState
import dev.aladins.focustube.core.designsystem.components.FtButtonSize
import dev.aladins.focustube.core.designsystem.components.FtTextButton
import dev.aladins.focustube.core.designsystem.components.MetaText
import dev.aladins.focustube.core.designsystem.components.PersonaAvatar
import dev.aladins.focustube.core.designsystem.components.PrimaryButton
import dev.aladins.focustube.core.designsystem.components.SecondaryButton
import dev.aladins.focustube.core.designsystem.components.ThumbButton
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.core.ui.ErrorEmptyState
import dev.aladins.focustube.core.ui.ErrorInfoBox
import dev.aladins.focustube.core.ui.WatchLaterPill
import dev.aladins.focustube.core.ui.errorText
import dev.aladins.focustube.core.ui.videoMetaDetails
import dev.aladins.focustube.domain.model.Chapter
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.feature.player.components.ChaptersCard
import dev.aladins.focustube.feature.player.components.CompleteAction
import dev.aladins.focustube.feature.player.components.EmbeddedYouTubePlayer
import dev.aladins.focustube.feature.player.components.SummarySheet
import kotlin.math.roundToInt
import kotlin.time.Clock

/**
 * Player (14) and Short (15): back, "Watching as [persona]", the embedded player (16:9, or 9:16
 * for a Short), title, meta, description and the end mark. When the video ends, FocusTube's own
 * end state covers the player. Landscape (or the full-screen button) shows only the player;
 * otherwise the page is centred at the content width, as on every other screen.
 *
 * The player view stays in one place in the layout so rotating never restarts the video. A Short's
 * player shrinks (keeping 9:16) so Watch later, Complete and Channel are visible without scrolling.
 */
@Composable
fun PlayerScreen(state: PlayerUiState, actions: PlayerActions, modifier: Modifier = Modifier) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var forcedFullscreen by rememberSaveable { mutableStateOf(false) }
    val fullscreen = (landscape || forcedFullscreen) && !state.isShort && state.video != null

    FullscreenEffects(fullscreen = fullscreen, forceLandscape = forcedFullscreen && !state.isShort)

    // Held here (not in the player box) so a chapter row can seek; rotation keeps it (configChanges).
    var player by remember { mutableStateOf<YouTubePlayer?>(null) }
    val jump: (Chapter) -> Unit = { chapter ->
        val seconds = chapter.startSeconds.toFloat()
        actions.onSeek(seconds)
        player?.seekTo(seconds)
        player?.play()
    }

    val video = state.video
    if (video != null && state.isSummaryOpen && state.summary != null) {
        SummarySheet(
            videoTitle = video.title,
            state = state.summary,
            onRetry = actions.onSummarize,
            onAddKey = actions.onAddKey,
            onHowToGet = actions.onHowToGet,
            onDismiss = actions.onDismissSummary
        )
    }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(if (fullscreen) Color.Black else MaterialTheme.colorScheme.background)
                .then(
                    if (fullscreen) {
                        Modifier
                    } else {
                        // Like every other screen: centred and no wider than a phone on a tablet.
                        Modifier
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .wrapContentWidth(Alignment.CenterHorizontally)
                            .widthIn(max = FocusTubeTheme.spacing.contentMaxWidth)
                    }
                )
    ) {
        if (!fullscreen) PlayerHeader(personaName = state.personaName, onBack = actions.onBack)

        when {
            // Wait for the saved position too, so the player starts where the persona stopped.
            video != null && !state.isLoading && state.isShort ->
                // A Short never goes full screen. Its player shrinks so the actions always fit.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val viewport = maxHeight
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        ShortPlayerLayout(
                            viewport = viewport,
                            player = {
                                PlayerBox(
                                    state = state,
                                    actions = actions,
                                    player = player,
                                    onPlayer = { player = it },
                                    fullscreen = false,
                                    onExitFullscreen = {},
                                    modifier = Modifier.fillMaxSize()
                                )
                            },
                            info = { VideoInfo(video, state, actions, onFullscreen = {}) }
                        )
                        DescriptionAndEnd(video, state, actions, jump)
                    }
                }

            video != null && !state.isLoading ->
                Box(
                    modifier = if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    PlayerBox(
                        state = state,
                        actions = actions,
                        player = player,
                        onPlayer = { player = it },
                        fullscreen = fullscreen,
                        onExitFullscreen = { forcedFullscreen = false },
                        modifier = if (fullscreen) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        }
                    )
                }

            state.isLoading -> Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            state.error != null -> {
                ErrorEmptyState(state.error, actions.onAddKey, Modifier.weight(1f))
            }
        }

        if (!fullscreen && video != null && !state.isShort) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                VideoInfo(video, state, actions, onFullscreen = { forcedFullscreen = true })
                DescriptionAndEnd(video, state, actions, jump)
            }
        }
    }
}

/** The embedded player with FocusTube's end, unplayable and offline states over it, and the exit button in full screen. */
@Composable
private fun PlayerBox(
    state: PlayerUiState,
    actions: PlayerActions,
    player: YouTubePlayer?,
    onPlayer: (YouTubePlayer) -> Unit,
    fullscreen: Boolean,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier) {
        key(state.playerKey) {
            EmbeddedYouTubePlayer(
                videoId = state.videoId,
                startSeconds = state.positionSeconds,
                startPlaying = !state.hasEnded,
                onProgress = actions.onProgress,
                onPaused = actions.onPaused,
                onEnded = actions.onEnded,
                onUnplayable = actions.onUnplayable,
                onPlayer = onPlayer,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (state.hasEnded) {
            EndState(
                onReplay = {
                    actions.onReplay()
                    player?.seekTo(0f)
                    player?.play()
                }
            )
        }
        if (state.isUnplayable) {
            PlayerMessage(stringResource(R.string.player_unplayable))
        } else if (state.isOffline && !state.hasEnded) {
            PlayerMessage(stringResource(R.string.player_offline))
        }
        if (fullscreen) {
            IconButton(
                onClick = onExitFullscreen,
                modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                Icon(
                    painterResource(FocusTubeIcons.FullscreenExit),
                    contentDescription = stringResource(R.string.action_exit_fullscreen),
                    tint = Color.White
                )
            }
        }
    }
}

/**
 * A Short's player above its title, meta and actions. The info is measured first; the player gets
 * the height left in [viewport] (at most [SHORT_MAX_HEIGHT], at least [SHORT_MIN_HEIGHT]) and keeps
 * 9:16, so the actions are always on screen without scrolling.
 */
@Composable
private fun ShortPlayerLayout(viewport: Dp, player: @Composable () -> Unit, info: @Composable () -> Unit) {
    Layout(contents = listOf(player, info)) { (playerMeasurables, infoMeasurables), constraints ->
        val width = constraints.maxWidth
        val infoPlaceable =
            infoMeasurables.single().measure(Constraints(minWidth = width, maxWidth = width))
        val height =
            minOf(width * SHORT_ASPECT_HEIGHT, SHORT_MAX_HEIGHT.toPx(), viewport.toPx() - infoPlaceable.height)
                .coerceAtLeast(SHORT_MIN_HEIGHT.toPx())
                .roundToInt()
        val playerWidth = (height / SHORT_ASPECT_HEIGHT).roundToInt().coerceAtMost(width)
        val playerPlaceable = playerMeasurables.single().measure(Constraints.fixed(playerWidth, height))
        layout(width, height + infoPlaceable.height) {
            playerPlaceable.place((width - playerWidth) / 2, 0)
            infoPlaceable.place(0, height)
        }
    }
}

/** Title, meta (with the full-screen button for a normal video) and the actions. Wraps on narrow phones. */
@Composable
private fun VideoInfo(video: Video, state: PlayerUiState, actions: PlayerActions, onFullscreen: () -> Unit) {
    Column(Modifier.padding(horizontal = FocusTubeTheme.spacing.screenHorizontal)) {
        Spacer(Modifier.height(FocusTubeTheme.spacing.lg))
        Text(
            text = video.title,
            style = FocusTubeTheme.typography.videoTitle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(FocusTubeTheme.spacing.xs))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetaText(
                channel = video.channelTitle,
                details = videoMetaDetails(video, remember(video.id) { Clock.System.now() }),
                maxLines = Int.MAX_VALUE,
                modifier = Modifier.weight(1f)
            )
            if (!state.isShort) {
                IconButton(onClick = onFullscreen) {
                    Icon(
                        painterResource(FocusTubeIcons.Fullscreen),
                        contentDescription = stringResource(R.string.action_fullscreen),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
        if (state.isShort) Spacer(Modifier.height(FocusTubeTheme.spacing.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(FocusTubeTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(FocusTubeTheme.spacing.sm)
        ) {
            if (state.canRate) {
                ThumbButton(
                    icon = FocusTubeIcons.ThumbUp,
                    iconSelected = FocusTubeIcons.ThumbUpFilled,
                    label = stringResource(R.string.pick_helpful),
                    isSelected = state.thumb == Thumb.Up,
                    onClick = { actions.onThumb(Thumb.Up) }
                )
                ThumbButton(
                    icon = FocusTubeIcons.ThumbDown,
                    iconSelected = FocusTubeIcons.ThumbDownFilled,
                    label = stringResource(R.string.pick_not_for_my_goal),
                    isSelected = state.thumb == Thumb.Down,
                    onClick = { actions.onThumb(Thumb.Down) }
                )
            }
            WatchLaterPill(isSaved = state.isInWatchLater, onToggle = actions.onToggleWatchLater)
            CompleteAction(isCompleted = state.isCompleted, onToggle = actions.onToggleComplete)
            SecondaryButton(
                text = stringResource(R.string.action_channel),
                onClick = { actions.onOpenChannel(video.channelId) },
                size = FtButtonSize.Regular
            )
            SecondaryButton(
                text = stringResource(R.string.summary_action),
                onClick = actions.onSummarize,
                size = FtButtonSize.Regular,
                leadingIcon = FocusTubeIcons.Summarize
            )
        }
        Spacer(Modifier.height(FocusTubeTheme.spacing.md))
    }
}

/** The Chapters card (when there are chapters), the description card and the end mark under the actions. */
@Composable
private fun DescriptionAndEnd(video: Video, state: PlayerUiState, actions: PlayerActions, onJump: (Chapter) -> Unit) {
    Column(Modifier.padding(horizontal = FocusTubeTheme.spacing.screenHorizontal)) {
        if (state.chapters.isNotEmpty()) {
            ChaptersCard(
                chapters = state.chapters,
                current = state.currentChapter,
                isCollapsed = state.chaptersCollapsed,
                onToggle = actions.onToggleChapters,
                onJump = onJump
            )
            Spacer(Modifier.height(FocusTubeTheme.spacing.md))
        }
        if (video.description.isNotBlank()) DescriptionCard(video.description)
        Text(
            text = stringResource(R.string.player_end),
            style = FocusTubeTheme.typography.mono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = FocusTubeTheme.spacing.xxl)
        )
    }
}

/** A Short is 9:16: its natural height is this many times its width. */
private const val SHORT_ASPECT_HEIGHT = 16f / 9f

/** A Short's player is never taller than this, so it doesn't fill a tablet. */
private val SHORT_MAX_HEIGHT = 560.dp

/** ...and never shorter than this, even on a very short screen. */
private val SHORT_MIN_HEIGHT = 160.dp

@Composable
private fun PlayerHeader(personaName: String?, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = FocusTubeTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painterResource(FocusTubeIcons.Back),
                contentDescription = stringResource(R.string.action_back),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(Modifier.weight(1f))
        if (personaName != null) {
            Surface(shape = FocusTubeTheme.shapes.pill, color = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PersonaAvatar(name = personaName, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.player_watching_as, personaName),
                        style = FocusTubeTheme.typography.label,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
        Spacer(Modifier.width(FocusTubeTheme.spacing.md))
    }
}

/** Covers YouTube's end screen so its suggestions are never seen. */
@Composable
private fun EndState(onReplay: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.player_end),
            style = FocusTubeTheme.typography.section,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = FocusTubeTheme.spacing.xl)
        )
        Spacer(Modifier.height(FocusTubeTheme.spacing.lg))
        PrimaryButton(text = stringResource(R.string.action_replay), onClick = onReplay)
    }
}

/** A message covering the player: the video can't play here, or the phone is offline. */
@Composable
private fun PlayerMessage(text: String) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = FocusTubeTheme.typography.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(FocusTubeTheme.spacing.xl)
        )
    }
}

@Composable
private fun DescriptionCard(description: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var cutOff by remember { mutableStateOf(false) }
    Surface(
        shape = FocusTubeTheme.shapes.card,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(FocusTubeTheme.spacing.lg)) {
            Text(
                text = stringResource(R.string.player_description).uppercase(),
                style = FocusTubeTheme.typography.mono,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(FocusTubeTheme.spacing.sm))
            Text(
                text = description,
                style = FocusTubeTheme.typography.body,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                onTextLayout = { if (!expanded) cutOff = it.hasVisualOverflow }
            )
            // Only offer "Show more" when the description is actually cut off.
            if (cutOff || expanded) {
                FtTextButton(
                    text = stringResource(if (expanded) R.string.action_show_less else R.string.action_show_more),
                    onClick = { expanded = !expanded }
                )
            }
        }
    }
}

/** Full screen: hides system bars; the button version also locks landscape. Undone on leave. */
@Composable
private fun FullscreenEffects(fullscreen: Boolean, forceLandscape: Boolean) {
    val activity = LocalActivity.current ?: return
    val view = LocalView.current
    DisposableEffect(fullscreen, forceLandscape) {
        val controller = WindowCompat.getInsetsController(activity.window, view)
        if (fullscreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        activity.requestedOrientation =
            if (forceLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}
