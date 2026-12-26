/*
 * Adapted from Revera (https://github.com/caruno-git/Revera, commit 2994f05), GPL-3.0,
 * base/app/src/main/java/com/music/spotui/ui/immersive/player/ImmersivePlayer.kt and FullscreenLyricsHeader.kt. Revera is a fork of
 * Myspoti (https://github.com/kota-zo/myspoti), GPL-3.0; its player follows BitChord
 * (https://github.com/kushagrasinghx/BitChord), GPL-3.0-or-later.
 * Modified for Astral, 2026-12.
 *
 * Changes: Astral's own backgrounds stay (Canvas behind the player and the lyrics, the Spicy
 * lyrics backdrop); the full-screen cover option, animated covers, the A-B loop and the handle and
 * Canvas chrome options are left out; past three seconds a swipe back restarts the song, as
 * Astral's previous does; the portrait and landscape covers are one composable.
 */
package com.music.spotui.ui.immersive.revera

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import com.music.spotui.data.preferences.CanvasPref
import com.music.spotui.data.preferences.PlayerLyricsCardPref
import com.music.spotui.data.preferences.PlayerVolumePref
import com.music.spotui.di.Haptics
import com.music.spotui.di.SongPlayer
import com.music.spotui.spicy.LocalSpicyBackdropSlot
import com.music.spotui.spicy.SpicyBackdropSlot
import com.music.spotui.spicy.SpicyBackdropSlotLayer
import com.music.spotui.ui.components.CanvasPlayer
import com.music.spotui.ui.components.DevicesSheet
import com.music.spotui.ui.components.QualitySheet
import com.music.spotui.ui.components.SongBlend
import com.music.spotui.ui.components.SongBlendCover
import com.music.spotui.ui.components.StatsForNerdsSheet
import com.music.spotui.ui.components.mixSqueeze
import com.music.spotui.ui.components.mixWave
import com.music.spotui.ui.components.rememberArtistCredit
import com.music.spotui.ui.components.rememberArtistLineScrolls
import com.music.spotui.ui.components.rememberSoftBlurredBitmap
import com.music.spotui.ui.components.titleMarquee
import com.music.spotui.ui.components.windowSize
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.lyrics.ImmersiveLyricsPanel
import com.music.spotui.ui.immersive.lyrics.ImmersiveQueuePanel
import com.music.spotui.ui.immersive.motion.ImmersiveMotion
import com.music.spotui.ui.immersive.player.CANVAS_PANEL_DIM
import com.music.spotui.ui.immersive.player.CanvasBackgroundVideo
import com.music.spotui.ui.immersive.player.CanvasMenuRows
import com.music.spotui.ui.immersive.player.CanvasScrimBrush
import com.music.spotui.ui.immersive.player.ImmersivePlayerActions
import com.music.spotui.ui.immersive.player.ImmersivePlayerState
import com.music.spotui.ui.immersive.player.LocalPlayerTint
import com.music.spotui.ui.immersive.player.PLAYER_GUTTER
import com.music.spotui.ui.immersive.player.PLAYER_MAX_WIDTH
import com.music.spotui.ui.immersive.player.PlayerDismissStrip
import com.music.spotui.ui.immersive.player.PlayerVolume
import com.music.spotui.ui.immersive.player.VolumeRow
import com.music.spotui.ui.immersive.player.dragToClose
import com.music.spotui.ui.immersive.player.rememberImmersiveCanvas
import com.music.spotui.ui.immersive.player.rememberPlayerVolume
import com.music.spotui.ui.immersive.sheets.ImmersiveSongOptionsSheet
import com.music.spotui.ui.look.MeshGradientBackground
import com.music.spotui.ui.look.MeshPalette
import com.music.spotui.ui.look.lerp
import com.music.spotui.ui.look.rememberArtworkColors
import com.music.spotui.ui.look.rememberPauseScale
import com.music.spotui.ui.look.rememberReduceMotion
import com.music.spotui.ui.navigation.PlayerSheet
import com.music.spotui.ui.viewmodel.LyricsViewModel
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Sizes and gaps of the portrait layout, as Revera's player has them.
private val THUMB_SIZE = 54.dp
private val HEADER_HEIGHT = 60.dp
/** Covers.large is 640px: the cover is always decoded at that, whatever size the box has right now. */
private const val COVER_DECODE_PX = 640
private val ART_TITLE_GAP = 20.dp
private val ART_BOX_TOP_PAD = 8.dp
/** How long the sleeve takes to travel between the full player and the header. */
private const val PANEL_TRAVEL_MS = ImmersiveMotion.LONG_MS
private val ArtCorner = RoundedCornerShape(8.dp)
/** How much bigger the cover is on an AutoMix beat. */
private const val MIX_BEAT_GROW = 0.025f
/** The cover opening into the Canvas, and the clip's fade in. */
private const val CANVAS_OPEN_MS = 720
/** How much closer the clip starts as it opens. */
private const val CANVAS_OPEN_ZOOM = 0.08f
/** How much the sleeve grows as it opens into the clip. */
private const val CANVAS_COVER_GROW = 0.12f
/** A window at least this wide shows the lyrics and the queue beside the cover and the controls. */
private val SIDE_PANE_MIN_WIDTH = 1100.dp
/** The right-hand column needs about this much height to show the volume bar as well. */
private val LANDSCAPE_VOLUME_MIN_HEIGHT = 400.dp
/** Past this a previous restarts the song (SongPlayer.previous). */
private const val PREVIOUS_RESTARTS_MS = 3_000L

/** What the middle of the player shows. */
private object Panel {
    const val NONE = 0
    const val LYRICS = 1
    const val QUEUE = 2
}

private val TRACK_SWIPE_MIN_THRESHOLD = 96.dp
private val TRACK_SWIPE_CARD_GAP = 20.dp
private val TRACK_SWIPE_FLING_VELOCITY = 900.dp
private val TRACK_SWIPE_FLING_MIN_DRAG = 36.dp

/**
 * The cover being swiped along to another song: it follows the finger (or the step of a button),
 * leaves, and the neighbour's takes its place at once. The song itself changes a moment later:
 * [overrideCoverUrl] holds the neighbour's cover until it does ([onActualCoverChanged]).
 */
@Stable
private class CoverSwipeController(private val scope: CoroutineScope) {
    val offsetX = Animatable(0f)
    val enterAlpha = Animatable(1f)
    val creditsOffsetX = Animatable(0f)
    val creditsAlpha = Animatable(1f)
    var outgoingCoverUrl by mutableStateOf<String?>(null)
    var incomingCoverUrl by mutableStateOf<String?>(null)
    var overrideCoverUrl by mutableStateOf<String?>(null)
    var spanPx: Float = 0f
    private var latestActualCoverUrl: String = ""
    private var lockedOutCovers: Set<String> = emptySet()
    private var settleJob: Job? = null

    fun onActualCoverChanged(actualUrl: String) {
        latestActualCoverUrl = actualUrl
        if (actualUrl.isBlank()) return
        if (outgoingCoverUrl != null && incomingCoverUrl.isNullOrBlank() && actualUrl != outgoingCoverUrl && actualUrl !in lockedOutCovers) {
            incomingCoverUrl = actualUrl
        }
        if (lockedOutCovers.isNotEmpty() && actualUrl !in lockedOutCovers) {
            lockedOutCovers = emptySet()
            if (outgoingCoverUrl == null) {
                overrideCoverUrl = null
            }
        } else if (overrideCoverUrl != null && actualUrl == overrideCoverUrl) {
            overrideCoverUrl = null
        }
    }

    fun dragTo(rawDelta: Float, currentSpanPx: Float) {
        settleJob?.cancel()
        outgoingCoverUrl = null
        incomingCoverUrl = null
        val limit = currentSpanPx.coerceAtLeast(1f)
        spanPx = limit
        val free = limit * 0.55f
        val damped = if (abs(rawDelta) <= free) {
            rawDelta
        } else {
            val extra = abs(rawDelta) - free
            sign(rawDelta) * (free + extra / (1f + extra / (limit * 0.65f)))
        }
        val frac = (abs(damped) / limit).coerceIn(0f, 1f)
        scope.launch {
            enterAlpha.snapTo(1f)
            offsetX.snapTo(damped)
            creditsOffsetX.snapTo(damped * 0.14f)
            creditsAlpha.snapTo(1f - 0.35f * frac)
        }
    }

    fun springBack() {
        settleJob?.cancel()
        outgoingCoverUrl = null
        incomingCoverUrl = null
        settleJob = scope.launch {
            enterAlpha.snapTo(1f)
            launch {
                creditsAlpha.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
            }
            launch {
                creditsOffsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
            }
            offsetX.animateTo(
                0f,
                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    /** Previous past the start of a song only restarts it: the cover leans that way and comes back. */
    fun restart(fallbackSpanPx: Float, trigger: () -> Unit) {
        val span = spanPx.takeIf { it > 1f } ?: fallbackSpanPx.coerceAtLeast(1f)
        settleJob?.cancel()
        outgoingCoverUrl = null
        incomingCoverUrl = null
        trigger()
        settleJob = scope.launch {
            enterAlpha.snapTo(1f)
            launch { creditsAlpha.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing)) }
            launch {
                creditsOffsetX.animateTo(span * 0.04f, tween(85, easing = FastOutSlowInEasing))
                creditsOffsetX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 520f))
            }
            offsetX.animateTo(span * 0.12f, tween(90, easing = FastOutSlowInEasing))
            offsetX.animateTo(0f, spring(dampingRatio = 0.64f, stiffness = 500f))
        }
    }

    /** The same step from the transport's buttons; tapped again while a cover leaves, it goes on from the one arriving. */
    fun stepByButton(direction: Int, fallbackSpanPx: Float, currentCover: String, neighborCover: String?, trigger: () -> Unit) {
        val baseCover = if (outgoingCoverUrl == null) currentCover
        else incomingCoverUrl ?: overrideCoverUrl ?: latestActualCoverUrl.ifBlank { currentCover }
        commit(
            direction = direction,
            currentSpanPx = spanPx.takeIf { it > 1f } ?: fallbackSpanPx,
            currentCover = baseCover,
            neighborCover = neighborCover,
            fromButton = true,
            trigger = trigger,
        )
    }

    fun commit(
        direction: Int,
        currentSpanPx: Float,
        currentCover: String,
        neighborCover: String?,
        fromButton: Boolean = false,
        trigger: () -> Unit,
    ) {
        settleJob?.cancel()
        val effectiveSpan = currentSpanPx.coerceAtLeast(1f)
        spanPx = effectiveSpan
        val cleanNeighbor = neighborCover?.takeIf { it.isNotBlank() && it != currentCover }
        if (currentCover.isNotBlank()) {
            lockedOutCovers = lockedOutCovers + currentCover
        }
        outgoingCoverUrl = currentCover
        incomingCoverUrl = cleanNeighbor
        val targetX = direction * effectiveSpan
        val slideMs = if (fromButton) 265 else 200
        trigger()
        settleJob = scope.launch {
            if (fromButton) {
                offsetX.snapTo(0f)
                enterAlpha.snapTo(1f)
            }
            launch {
                creditsAlpha.animateTo(0.18f, tween(durationMillis = slideMs / 2, easing = FastOutSlowInEasing))
            }
            launch {
                creditsOffsetX.animateTo(direction * effectiveSpan * 0.08f, tween(durationMillis = slideMs / 2, easing = FastOutSlowInEasing))
                creditsOffsetX.snapTo(-direction * effectiveSpan * 0.07f)
                launch {
                    creditsAlpha.animateTo(1f, tween(durationMillis = 190, easing = FastOutSlowInEasing))
                }
                creditsOffsetX.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 480f))
            }
            offsetX.animateTo(
                targetX,
                tween(durationMillis = slideMs, easing = FastOutSlowInEasing),
            )
            val landedCover = incomingCoverUrl
            outgoingCoverUrl = null
            incomingCoverUrl = null
            val actualReady = latestActualCoverUrl.isNotBlank() && latestActualCoverUrl !in lockedOutCovers
            if (actualReady) {
                lockedOutCovers = emptySet()
                overrideCoverUrl = null
                offsetX.snapTo(0f)
                enterAlpha.snapTo(1f)
            } else if (!landedCover.isNullOrBlank()) {
                overrideCoverUrl = landedCover
                offsetX.snapTo(0f)
                enterAlpha.snapTo(1f)
                delay(1_400)
                overrideCoverUrl = null
                lockedOutCovers = emptySet()
            } else {
                enterAlpha.snapTo(0f)
                offsetX.snapTo(-direction * effectiveSpan * 0.50f)
                var waited = 0
                while (lockedOutCovers.isNotEmpty() && waited < 260) {
                    delay(20)
                    waited += 20
                }
                lockedOutCovers = emptySet()
                overrideCoverUrl = null
                launch {
                    enterAlpha.animateTo(1f, tween(durationMillis = 210, easing = FastOutSlowInEasing))
                }
                offsetX.animateTo(
                    0f,
                    spring(dampingRatio = 0.82f, stiffness = 460f),
                )
            }
        }
    }
}

@Composable
private fun rememberCoverSwipeController(actualCoverUrl: String): CoverSwipeController {
    val scope = rememberCoroutineScope()
    val controller = remember(scope) { CoverSwipeController(scope) }
    LaunchedEffect(actualCoverUrl) {
        controller.onActualCoverChanged(actualCoverUrl)
    }
    return controller
}

/** The covers of the songs before and after this one, null when unknown. */
@Composable
private fun rememberNeighborCovers(): Pair<String?, String?> {
    val playing by SongPlayer.nowPlaying
    val queue by SongPlayer.engineQueue
    fun large(url: String?) = url?.takeIf { it.isNotBlank() }?.let(app.myspoti.host.android.Covers::large)
    val next = (queue.queued.firstOrNull() ?: queue.nextUp.firstOrNull())?.song ?: playing.next
    return large(playing.prev?.coverUri) to large(next?.coverUri)
}

/** What a move along the cover does, and the neighbours' covers it shows; [previousRestarts] while a previous only restarts the song. */
@Stable
private class TrackSteps(
    val shownCover: String,
    val prevCover: String?,
    val nextCover: String?,
    val previousRestarts: () -> Boolean,
    val next: () -> Unit,
    val previous: () -> Unit,
) {
    /** [direction]: -1 to the next song, 1 to the previous one. */
    fun byButton(direction: Int, swipe: CoverSwipeController, fallbackSpanPx: Float) = when {
        direction < 0 -> swipe.stepByButton(-1, fallbackSpanPx, shownCover, nextCover, next)
        previousRestarts() -> swipe.restart(fallbackSpanPx, previous)
        else -> swipe.stepByButton(1, fallbackSpanPx, shownCover, prevCover, previous)
    }

    fun bySwipe(direction: Int, swipe: CoverSwipeController, spanPx: Float) = when {
        direction < 0 -> swipe.commit(-1, spanPx, shownCover, nextCover, trigger = next)
        previousRestarts() -> swipe.restart(spanPx, previous)
        else -> swipe.commit(1, spanPx, shownCover, prevCover, trigger = previous)
    }
}

/**
 * The cover follows a sideways drag and changes track past a third of its width, or on a fling;
 * a tick says when letting go will do it. A mostly vertical move is left to [dragToClose].
 */
@Composable
private fun Modifier.swipeToChangeTrack(
    enabled: Boolean,
    swipe: CoverSwipeController,
    steps: TrackSteps,
): Modifier {
    val on by rememberUpdatedState(enabled)
    val current by rememberUpdatedState(steps)
    return pointerInput(swipe) {
        val minThreshold = TRACK_SWIPE_MIN_THRESHOLD.toPx()
        val gapPx = TRACK_SWIPE_CARD_GAP.toPx()
        val flingVel = TRACK_SWIPE_FLING_VELOCITY.toPx()
        val flingMinDrag = TRACK_SWIPE_FLING_MIN_DRAG.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!on) return@awaitEachGesture
            val slopped = awaitTouchSlopOrCancellation(down.id) { change, _ ->
                val moved = change.position - down.position
                if (abs(moved.x) > abs(moved.y)) change.consume()
            } ?: return@awaitEachGesture
            val sidePx = size.width.toFloat().coerceAtLeast(1f)
            val spanPx = sidePx + gapPx
            val threshold = maxOf(minThreshold, sidePx * 0.30f)
            val velocity = VelocityTracker()
            velocity.addPointerInputChange(down)
            velocity.addPointerInputChange(slopped)
            var dragged = (slopped.position - down.position).x
            var armedDir = 0
            swipe.dragTo(dragged, spanPx)
            val finished = drag(slopped.id) { change ->
                velocity.addPointerInputChange(change)
                dragged += change.positionChange().x
                change.consume()
                swipe.dragTo(dragged, spanPx)
                val nowDir = when {
                    dragged <= -threshold -> -1
                    dragged >= threshold -> 1
                    else -> 0
                }
                if (nowDir != armedDir) {
                    armedDir = nowDir
                    Haptics.tick()
                }
            }
            if (!finished) {
                swipe.springBack()
                return@awaitEachGesture
            }
            val vx = velocity.calculateVelocity().x
            val commitDir = when {
                dragged <= -threshold || (vx <= -flingVel && dragged <= -flingMinDrag) -> -1
                dragged >= threshold || (vx >= flingVel && dragged >= flingMinDrag) -> 1
                else -> 0
            }
            if (commitDir == 0) swipe.springBack() else current.bySwipe(commitDir, swipe, spanPx)
        }
    }
}

/**
 * Revera's player: the cover's colours and its blurred reflection behind a card that is swiped
 * from song to song, the line being sung over the title, then the scrubber, the transport, the
 * volume and a row of lyrics, devices and queue.
 *
 * Opening the lyrics or the queue moves the cover up into a small header; the lyrics can then
 * take the whole screen, the controls folding away. [navController] is for the "more" sheet:
 * without it the button is not shown.
 */
@Composable
fun ReveraPlayer(
    state: ImmersivePlayerState,
    actions: ImmersivePlayerActions,
    modifier: Modifier = Modifier,
    navController: NavController? = null,
    onBackdropNeeded: ((Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val palette = rememberArtworkColors(state.coverUrl.takeIf { it.isNotBlank() })
    // A crossfade: the colours of the song going out, as they were when it began.
    val blend = state.blend
    val outgoingPalette = remember(blend) { palette }
    // The tint is the words' colour: it changes with them, half way.
    val tintPalette = if (blend?.outgoingWords == true) outgoingPalette else palette
    val tint by animateColorAsState(reveraTintOf(tintPalette), tween(ImmersiveMotion.TINT_MS), label = "playerTint")

    var panel by rememberSaveable { mutableIntStateOf(Panel.NONE) }
    var lyricsFullscreen by rememberSaveable { mutableStateOf(false) }
    val lyricsOpen = panel == Panel.LYRICS
    val queueOpen = panel == Panel.QUEUE
    val wholeLyrics = lyricsOpen && lyricsFullscreen
    // A panel always opens beside the controls, never straight to the whole screen.
    fun show(next: Int) {
        lyricsFullscreen = false
        panel = next
    }
    val lyricsMotionMs = if (rememberReduceMotion()) 0 else PANEL_TRAVEL_MS
    // One list moved between the layouts: going full screen (or turning the phone) keeps its
    // scroll, translation, selection and playhead.
    val lyricsContent = remember {
        movableContentOf<PaddingValues, Boolean> { insets, sharedBackdrop ->
            ImmersiveLyricsPanel(
                Modifier.fillMaxSize(), insets, sharedBackdrop = sharedBackdrop,
                onExpand = if (lyricsFullscreen) null else ({ lyricsFullscreen = true }),
            )
        }
    }
    var showMenu by remember { mutableStateOf(false) }
    var showDevices by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    var showNerd by remember { mutableStateOf(false) }
    val hasOverlaySheet = showMenu || showDevices || showQuality || showNerd
    LaunchedEffect(hasOverlaySheet, onBackdropNeeded) { onBackdropNeeded?.invoke(hasOverlaySheet) }
    DisposableEffect(onBackdropNeeded) { onDispose { onBackdropNeeded?.invoke(false) } }

    // 0 with the full player, 1 with the cover in the header. Read at measure, placement and draw.
    val collapse = animateFloatAsState(
        targetValue = if (panel == Panel.NONE) 0f else 1f,
        animationSpec = tween(PANEL_TRAVEL_MS, easing = FastOutSlowInEasing),
        label = "playerCollapse",
    )
    val pauseScale = rememberPauseScale(state.playing)
    val volume = rememberPlayerVolume()

    val coverSwipe = rememberCoverSwipeController(state.coverUrl)
    val (prevCover, nextCover) = rememberNeighborCovers()
    val steps = TrackSteps(
        shownCover = coverSwipe.outgoingCoverUrl ?: coverSwipe.overrideCoverUrl ?: state.coverUrl,
        prevCover = prevCover,
        nextCover = nextCover,
        previousRestarts = { state.positionMs() > PREVIOUS_RESTARTS_MS },
        next = actions.next,
        previous = actions.previous,
    )
    val currentSteps by rememberUpdatedState(steps)
    val fallbackSpanPx = with(LocalDensity.current) { 340.dp.toPx() }
    val onStep: (Int) -> Unit = remember(coverSwipe, fallbackSpanPx) {
        { direction -> currentSteps.byButton(direction, coverSwipe, fallbackSpanPx) }
    }

    // The song's Canvas, behind the player once its first frame is drawn: the clip fades in from a
    // little closer while the sleeve grows and fades away. "Canvas behind lyrics" keeps (or brings)
    // it under the lyrics; it lingers while it fades out, rather than vanishing in one frame.
    val lyricsCanvas = lyricsOpen && CanvasPref.behindLyrics
    var canvasLingering by remember { mutableStateOf(false) }
    val canvasUrl = rememberImmersiveCanvas(state, lyricsCanvas || canvasLingering)
    var canvasShown by remember(canvasUrl) { mutableStateOf(canvasUrl != null && CanvasPlayer.isReady(canvasUrl)) }
    val canvasOn = canvasUrl != null && canvasShown && !state.adPlaying && (CanvasPref.background || lyricsCanvas)
    // Opening on a clip already showing starts at the end; every later change animates from where it is.
    val canvasOpen = remember { Animatable(if (canvasOn) 1f else 0f) }
    LaunchedEffect(canvasOn) {
        val target = if (canvasOn) 1f else 0f
        val left = abs(target - canvasOpen.value)
        if (canvasOn) canvasLingering = true
        if (left > 0f) canvasOpen.animateTo(target, tween((CANVAS_OPEN_MS * left).toInt(), easing = FastOutSlowInEasing))
        canvasLingering = canvasOpen.value > 0f
    }
    // Opening the player: the heart of the song shown is checked again if its state is old.
    LaunchedEffect(Unit) { SongPlayer.refreshLikedIfStale() }

    // Back leaves the whole-screen lyrics, then the panel; the sheet (outside) closes on the next one.
    BackHandler(enabled = panel != Panel.NONE) { if (wholeLyrics) lyricsFullscreen = false else show(Panel.NONE) }

    val spicySlot = remember { SpicyBackdropSlot() }
    val spicyFade = animateFloatAsState(if (lyricsOpen) 1f else 0f, tween(250), label = "spicyFade")

    // The wave that leaves the cover when a mix is over: not over an open panel or a Canvas.
    val mixMotion = state.mixPulse.takeIf { panel == Panel.NONE && !canvasOn }
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black).mixWave(mixMotion, Color.White)) {
        val window = windowSize()
        // Never a phone held upright, whatever this box measures for a moment (WindowSize.portraitPhone).
        val landscape = window.playerSideBySide(maxWidth, maxHeight)
        val sidePane = window.large && maxWidth >= SIDE_PANE_MIN_WIDTH
        val playerWidth = maxWidth
        // Under a fully shown clip the backdrop would only be drawn for nothing.
        val clipCovers by remember(canvasUrl) { derivedStateOf { canvasUrl != null && canvasOpen.value >= 1f } }
        if (!clipCovers) PlayerBackdrop(
            palette = palette,
            outgoing = outgoingPalette,
            blend = blend,
            coverUrl = state.coverUrl,
            portrait = !landscape,
            active = PlayerSheet.open.value && panel == Panel.NONE,
        )
        if (canvasUrl != null) {
            CanvasBackgroundVideo(
                url = canvasUrl,
                onFirstFrame = { canvasShown = true },
                playing = PlayerSheet.open.value && state.playing && !state.buffering,
                blurPercent = CanvasPref.blur,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = canvasOpen.value
                    val zoom = 1f + CANVAS_OPEN_ZOOM * (1f - canvasOpen.value)
                    scaleX = zoom
                    scaleY = zoom
                },
            )
            // The words and the controls read over any clip; the panels want a stronger dim.
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = canvasOpen.value }.background(CanvasScrimBrush))
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = canvasOpen.value * collapse.value * CANVAS_PANEL_DIM }
                    .background(Color.Black),
            )
        }
        // The Spicy lyrics background, published by the lyrics panel: full screen, under all content,
        // giving way to a clip shown behind the lyrics.
        val spicyOverCanvas = CanvasPref.behindLyrics && canvasUrl != null
        val spicyHidden by remember(spicyOverCanvas) { derivedStateOf { spicyOverCanvas && canvasOpen.value >= 1f } }
        if (!spicyHidden) SpicyBackdropSlotLayer(
            spicySlot,
            Modifier.fillMaxSize().graphicsLayer {
                alpha = minOf(collapse.value, spicyFade.value) * (if (spicyOverCanvas) 1f - canvasOpen.value else 1f)
            },
        )

        val onMore: (() -> Unit)? = if (navController != null && state.song != null) ({ showMenu = true }) else null
        val controls: @Composable (showVolume: Boolean, compact: Boolean) -> Unit = { showVolume, compact ->
            PlayerControlsBlock(
                state = state, actions = actions, volume = volume, lyricsOpen = lyricsOpen, queueOpen = queueOpen,
                showVolume = showVolume,
                compact = compact,
                onStep = onStep,
                // Lyrics and the queue are two things to show in one place: opening one closes the other.
                onToggleLyrics = { show(if (lyricsOpen) Panel.NONE else Panel.LYRICS) },
                onToggleQueue = { show(if (queueOpen) Panel.NONE else Panel.QUEUE) },
                onOpenDevices = { showDevices = true },
                onSource = { showQuality = true },
                onSourceLong = { showNerd = true },
            )
        }
        Box(Modifier.fillMaxSize().mixSqueeze(mixMotion)) {
        CompositionLocalProvider(LocalPlayerTint provides tint, LocalSpicyBackdropSlot provides spicySlot) {
            if (landscape) LandscapePlayer(
                state = state,
                actions = actions,
                tint = tint,
                panel = panel,
                lyricsContent = { lyricsContent(it, true) },
                lyricsFullscreen = wholeLyrics,
                onCollapseLyrics = { lyricsFullscreen = false },
                lyricsMotionMs = lyricsMotionMs,
                coverSwipe = coverSwipe,
                cover = { size ->
                    SwipeCover(
                        state, coverSwipe, steps, pauseScale, collapse = { 0f }, canvasOpen = { canvasOpen.value },
                        enabled = true, onClick = {}, modifier = size,
                    )
                },
                controls = controls,
                onOpenLyrics = { show(Panel.LYRICS) },
                onMore = onMore,
                sidePane = sidePane,
            ) else Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                PlayerDismissStrip(tint) { actions.close() }

                val lyricPreview = PlayerLyricsCardPref.shown && !state.adPlaying
                val stripHeight = lyricPreviewHeight()
                val titleGap = ART_TITLE_GAP + if (lyricPreview) stripHeight else 0.dp
                // A portrait tablet: no taller than the cover and the credits need, centred with the controls.
                val blockMax = if (window.large) minOf(playerWidth - PLAYER_GUTTER * 2, PLAYER_MAX_WIDTH) +
                    ART_BOX_TOP_PAD + titleGap + HEADER_HEIGHT + 16.dp else Dp.Infinity
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                // Everything that changes between the full player and the panels lives in this one box.
                BoxWithConstraints(Modifier.weight(1f, fill = !window.large).heightIn(max = blockMax).fillMaxWidth()) {
                    val contentWidth = minOf(maxWidth - PLAYER_GUTTER * 2, PLAYER_MAX_WIDTH)
                    val left = (maxWidth - contentWidth) / 2
                    val fullArt = minOf(contentWidth, maxHeight - ART_BOX_TOP_PAD - titleGap - HEADER_HEIGHT - 16.dp)
                        .coerceAtLeast(THUMB_SIZE)
                    // The credits sit just above the scrubber, the cover centred in the room above them.
                    val spare = (maxHeight - ART_BOX_TOP_PAD - fullArt - titleGap - HEADER_HEIGHT - 16.dp)
                        .coerceAtLeast(0.dp)
                    // Functions of the collapse, called at placement and measure: composition never reads them.
                    fun p() = collapse.value
                    fun artSize(): Dp = lerp(fullArt, THUMB_SIZE, p())
                    fun artTop(): Dp = ART_BOX_TOP_PAD + lerp(spare / 2, 0.dp, p())
                    fun artStart(): Dp = left + lerp((contentWidth - fullArt) / 2, 0.dp, p())
                    fun titleTop(): Dp = ART_BOX_TOP_PAD + lerp(spare + fullArt + titleGap, 0.dp, p())
                    fun titleStart(): Dp = lerp(0.dp, THUMB_SIZE + 12.dp, p())
                    // The credits only crawl while they are the screen: over a list they would pull the eye.
                    val whole by remember { derivedStateOf { collapse.value < 0.01f } }

                    // ---- The panel, under the header ----
                    val showPanelHost by remember { derivedStateOf { collapse.value > 0.6f } }
                    if (showPanelHost) Crossfade(
                        targetState = panel,
                        animationSpec = tween(250),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = ART_BOX_TOP_PAD + HEADER_HEIGHT)
                            .graphicsLayer { alpha = ((p() - 0.6f) / 0.4f).coerceIn(0f, 1f) },
                        label = "playerPanel",
                    ) { shown ->
                        val inset = PaddingValues(start = left, end = left, top = 12.dp, bottom = 12.dp)
                        when (shown) {
                            Panel.LYRICS -> lyricsContent(inset, false)
                            Panel.QUEUE -> ImmersiveQueuePanel(Modifier.fillMaxSize(), inset)
                            else -> Box(Modifier.fillMaxSize())
                        }
                    }

                    // ---- The cover: the whole sleeve, then the header's thumbnail ----
                    SwipeCover(
                        state, coverSwipe, steps, pauseScale, collapse = { p() }, canvasOpen = { canvasOpen.value },
                        enabled = panel == Panel.NONE,
                        onClick = { if (panel != Panel.NONE) show(Panel.NONE) },
                        modifier = Modifier
                            .offset { IntOffset(artStart().roundToPx(), artTop().roundToPx()) }
                            .layout { measurable, _ ->
                                val side = artSize().roundToPx()
                                val placeable = measurable.measure(Constraints.fixed(side, side))
                                layout(side, side) { placeable.place(0, 0) }
                            },
                    )

                    // ---- The line being sung, then the title and the round glyphs ----
                    CurrentLyricStrip(
                        state = state,
                        visible = lyricPreview && panel == Panel.NONE && whole,
                        onOpenLyrics = { show(Panel.LYRICS) },
                        modifier = Modifier
                            .offset { IntOffset(left.roundToPx(), (titleTop() - stripHeight).roundToPx()) }
                            .width(contentWidth),
                    )
                    Row(
                        modifier = Modifier
                            .offset {
                                // Collapsed, centred on the thumbnail it shares the header with.
                                IntOffset(
                                    left.roundToPx(),
                                    (titleTop() - lerp(0.dp, (HEADER_HEIGHT - THUMB_SIZE) / 2, p())).roundToPx(),
                                )
                            }
                            .width(contentWidth)
                            .layout { measurable, constraints ->
                                val start = titleStart().roundToPx()
                                val placeable = measurable.measure(constraints.offset(horizontal = -start))
                                layout(
                                    constraints.constrainWidth(placeable.width + start),
                                    constraints.constrainHeight(placeable.height),
                                ) { placeable.placeRelative(start, 0) }
                            }
                            .height(HEADER_HEIGHT)
                            .dragToClose(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayerCredits(
                            state = state, actions = actions, tint = tint, scrolls = whole, collapse = { p() },
                            coverSwipe = coverSwipe,
                            onMore = onMore,
                            onCollapseLyrics = if (wholeLyrics) ({ lyricsFullscreen = false }) else null,
                        )
                    }
                }

                // ---- Scrubber, transport, volume, toggles: folded away under the whole-screen lyrics ----
                AnimatedVisibility(
                    visible = !wholeLyrics,
                    enter = fadeIn(tween(lyricsMotionMs)) +
                        expandVertically(tween(lyricsMotionMs, easing = FastOutSlowInEasing), expandFrom = Alignment.Bottom) +
                        slideInVertically(tween(lyricsMotionMs, easing = FastOutSlowInEasing)) { it / 2 },
                    exit = fadeOut(tween(lyricsMotionMs / 2)) +
                        shrinkVertically(tween(lyricsMotionMs, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Bottom) +
                        slideOutVertically(tween(lyricsMotionMs, easing = FastOutSlowInEasing)) { it / 2 },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Column(
                        Modifier
                            .widthIn(max = PLAYER_MAX_WIDTH + PLAYER_GUTTER * 2)
                            .fillMaxWidth()
                            .padding(horizontal = PLAYER_GUTTER),
                    ) { controls(PlayerVolumePref.on, false) }
                }
                }
            }
        }
        }
    }

    if (showDevices) DevicesSheet { showDevices = false }
    if (showQuality) QualitySheet { showQuality = false }
    if (showNerd) StatsForNerdsSheet { showNerd = false }
    val song = state.song
    if (showMenu && song != null && navController != null) {
        ImmersiveSongOptionsSheet(
            song = song,
            navController = navController,
            context = context,
            onDismiss = { showMenu = false },
            nowPlaying = true,
            onOpenQueue = { show(Panel.QUEUE) },
            lyricsOpen = lyricsOpen,
            extraRows = { CanvasMenuRows() },
        )
    }
}

/**
 * The cover as a card on a strip: swiped along, the next (or the previous) song's cover follows it
 * in from the side. [collapse] is its travel to the header, where it is a still thumbnail.
 */
@Composable
private fun SwipeCover(
    state: ImmersivePlayerState,
    swipe: CoverSwipeController,
    steps: TrackSteps,
    pauseScale: State<Float>,
    collapse: () -> Float,
    canvasOpen: () -> Float,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gapPx = with(LocalDensity.current) { TRACK_SWIPE_CARD_GAP.toPx() }
    val measuring by rememberUpdatedState(enabled)
    val side by remember(swipe) {
        derivedStateOf {
            when {
                swipe.offsetX.value < -0.5f -> -1
                swipe.offsetX.value > 0.5f -> 1
                else -> 0
            }
        }
    }
    val neighbour = when {
        side < 0 -> steps.nextCover
        side > 0 && !steps.previousRestarts() -> steps.prevCover
        else -> null
    }?.takeIf { it != steps.shownCover }
    val peek = swipe.incomingCoverUrl ?: neighbour
    Box(
        modifier
            .onSizeChanged { if (measuring && it.width > 0) swipe.spanPx = it.width + gapPx }
            .dragToClose()
            .swipeToChangeTrack(enabled, swipe, steps)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        if (!peek.isNullOrBlank()) CoverCard(
            peek,
            Modifier.graphicsLayer {
                val rest = 1f - collapse()
                val opened = canvasOpen() * rest
                val dx = swipe.offsetX.value * rest
                val span = (size.width + gapPx).coerceAtLeast(1f)
                val progress = (abs(dx) / span).coerceIn(0f, 1f)
                val scale = (pauseScale.value + (1f - pauseScale.value) * collapse()) * (0.90f + 0.10f * progress)
                translationX = if (dx < 0f) span + dx else -span + dx
                scaleX = scale
                scaleY = scale
                alpha = (0.35f + 0.65f * progress) * (1f - opened) * rest
                shadowElevation = 8.dp.toPx() * progress * rest * (1f - opened)
                shape = ArtCorner
                clip = true
            },
        )
        CoverCard(
            steps.shownCover.takeIf { it.isNotBlank() },
            Modifier.graphicsLayer {
                val rest = 1f - collapse()
                val opened = canvasOpen() * rest
                val beat = 1f + MIX_BEAT_GROW * (state.mixPulse?.level() ?: 0f) * rest
                val dx = swipe.offsetX.value * rest
                val span = (size.width + gapPx).coerceAtLeast(1f)
                val dragged = (abs(dx) / span).coerceIn(0f, 1f)
                val scale = (pauseScale.value + (1f - pauseScale.value) * collapse()) *
                    (1f + CANVAS_COVER_GROW * opened) * beat * (1f - 0.06f * dragged)
                translationX = dx
                rotationZ = (dx / span) * 4.5f
                scaleX = scale
                scaleY = scale
                alpha = (1f - opened) * (1f - 0.18f * dragged) * swipe.enterAlpha.value
                shadowElevation = 10.dp.toPx() * rest * (1f - opened)
                shape = ArtCorner
                clip = true
            },
        ) {
            // The outgoing cover of a crossfade dissolves into this one, unless a swipe is showing its own.
            if (swipe.overrideCoverUrl == null && swipe.outgoingCoverUrl == null) {
                SongBlendCover(state.blend, Modifier.fillMaxSize()) { it.override(COVER_DECODE_PX) }
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun CoverCard(url: String?, modifier: Modifier, over: @Composable () -> Unit = {}) {
    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f))) {
        GlideImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            loading = placeholder(R.drawable.placeholder),
            failure = placeholder(R.drawable.placeholder),
            modifier = Modifier.fillMaxSize(),
            // A fixed size: the box shrinks to the header's thumbnail and grows back.
            requestBuilderTransform = { it.override(COVER_DECODE_PX) },
        )
        over()
    }
}

private val PortraitBackdropShade = Brush.verticalGradient(
    0.00f to Color.Transparent,
    0.42f to Color.Black.copy(alpha = 0.14f),
    0.72f to Color.Black.copy(alpha = 0.22f),
    1.00f to Color.Black.copy(alpha = 0.16f),
)

/**
 * The mesh of the cover's colours and, upright, the cover itself over it, blurred and upside down,
 * so its foot colours the top of the screen. During a crossfade the colours follow the fade, read
 * here so only the backdrop does, not the player.
 */
@Composable
private fun PlayerBackdrop(
    palette: MeshPalette,
    outgoing: MeshPalette,
    blend: SongBlend?,
    coverUrl: String,
    portrait: Boolean,
    active: Boolean,
) {
    MeshGradientBackground(
        palette = if (blend == null) palette else lerp(outgoing, palette, blend.progress()),
        trackKey = coverUrl,
        colorFadeMillis = if (blend == null) 1400 else 250,
        active = active,
    )
    if (!portrait) return
    val blurred by rememberSoftBlurredBitmap(coverUrl)
    Crossfade(blurred, animationSpec = tween(700), label = "reveraReflection") { bitmap ->
        if (bitmap != null) Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.35f
                scaleY = -1.35f
                alpha = 0.44f
            },
        )
    }
    Box(Modifier.fillMaxSize().background(PortraitBackdropShade))
}

/**
 * The credits row: the title after its explicit badge, the artist, then the like and more glyphs.
 * Under the whole-screen lyrics the glyphs give way to sharing lines and closing it
 * ([onCollapseLyrics]). [collapse] is the cover's travel to the header; the credits shrink with it.
 */
@Composable
private fun RowScope.PlayerCredits(
    state: ImmersivePlayerState,
    actions: ImmersivePlayerActions,
    tint: Color,
    scrolls: Boolean,
    collapse: () -> Float,
    coverSwipe: CoverSwipeController,
    onMore: (() -> Unit)?,
    onCollapseLyrics: (() -> Unit)? = null,
) {
    val lineH = if (state.adPlaying) 24.sp else 23.sp
    Column(
        Modifier
            .weight(1f)
            // Measured at its own height and centred on the header's: a larger font is not cut.
            .wrapContentHeight(unbounded = true)
            .graphicsLayer {
                val scale = 1f - 0.2f * collapse()
                translationX = coverSwipe.creditsOffsetX.value
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
                alpha = (state.blend?.wordsAlpha() ?: 1f) * coverSwipe.creditsAlpha.value
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.explicit && !state.adPlaying) {
                Box(
                    Modifier.size(16.dp).clip(RoundedCornerShape(3.dp)).background(tint.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.explicit_badge),
                        style = Immersive.Caption.copy(fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold),
                        color = Color.Black,
                    )
                }
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = if (state.adPlaying) stringResource(R.string.immersive_player_ad) else state.title,
                style = Immersive.Title.copy(fontSize = 20.sp, lineHeight = lineH, fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { actions.openAlbum() }
                    .titleMarquee(enabled = scrolls, iterations = Int.MAX_VALUE),
            )
        }
        if (!state.adPlaying) {
            val color = tint.copy(alpha = 0.78f)
            // One tap per artist while the line holds still; a scrolling line is one target.
            val credit = rememberArtistCredit(state.trackId, state.artist, color) { a -> actions.openArtistRef(a) }
            val lineScrolls = rememberArtistLineScrolls(state.artist)
            Text(
                text = credit?.takeIf { !lineScrolls.value } ?: AnnotatedString(state.artist),
                style = Immersive.Title.copy(fontSize = 20.sp, lineHeight = lineH, fontWeight = FontWeight.W500),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (it.hasVisualOverflow) lineScrolls.value = true },
                modifier = Modifier
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { actions.openArtist() }
                    .titleMarquee(enabled = scrolls && lineScrolls.value, iterations = Int.MAX_VALUE),
            )
        }
    }
    Spacer(Modifier.width(10.dp))
    Crossfade(targetState = onCollapseLyrics != null, label = "lyricsHeaderActions") { whole ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (whole) LyricsFullscreenActions(onCollapse = { onCollapseLyrics?.invoke() })
            else {
                if (state.song?.isYouTube != true) CircleGlyph(
                    icon = if (state.liked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = stringResource(if (state.liked) R.string.immersive_player_unlike else R.string.immersive_player_like),
                    onClick = actions.toggleLike,
                    active = state.liked,
                )
                if (onMore != null) {
                    Spacer(Modifier.width(8.dp))
                    CircleGlyph(
                        icon = Icons.Rounded.MoreHoriz,
                        contentDescription = stringResource(R.string.immersive_player_more),
                        onClick = onMore,
                    )
                }
            }
        }
    }
}

/** Sharing lines of the lyrics, and leaving their whole screen. */
@Composable
private fun LyricsFullscreenActions(onCollapse: () -> Unit) {
    val vm: LyricsViewModel = viewModel()
    CircleGlyph(Icons.Rounded.Share, stringResource(R.string.lyrics_share), onClick = { vm.startSelecting() })
    Spacer(Modifier.width(8.dp))
    CircleGlyph(Icons.Rounded.CloseFullscreen, stringResource(R.string.revera_lyrics_collapse), onClick = onCollapse)
}

/** The controls under the cover: scrubber, transport, volume, the bottom row and the extensions' buttons. */
@Composable
private fun PlayerControlsBlock(
    state: ImmersivePlayerState,
    actions: ImmersivePlayerActions,
    volume: PlayerVolume,
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    showVolume: Boolean,
    compact: Boolean,
    onStep: (Int) -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onOpenDevices: () -> Unit,
    onSource: () -> Unit,
    onSourceLong: () -> Unit,
) {
    PlayerScrubber(state = state, onSeek = actions.seekTo, onSource = onSource, onSourceLong = onSourceLong)
    Spacer(Modifier.height(8.dp))
    TransportRow(
        isPlaying = state.playing,
        isLoading = state.buffering,
        onPrevious = { onStep(1) },
        onPlayPause = actions.playPause,
        onNext = { onStep(-1) },
        compact = compact,
    )
    Spacer(Modifier.height(if (showVolume) 12.dp else 6.dp))
    if (showVolume) {
        VolumeRow(volume)
        Spacer(Modifier.height(6.dp))
    }
    PlayerActionRow(
        lyricsOpen = lyricsOpen,
        queueOpen = queueOpen,
        shuffleEnabled = state.shuffle || state.smart,
        smartEnabled = state.smart,
        repeatMode = state.repeatMode,
        deviceActive = state.deviceName != null,
        onToggleLyrics = onToggleLyrics,
        onToggleQueue = onToggleQueue,
        onToggleShuffle = actions.toggleShuffle,
        onToggleSmartShuffle = actions.toggleSmartShuffle,
        onCycleRepeat = actions.cycleRepeat,
        onOpenDevices = onOpenDevices,
    )
    // Buttons from extensions (player.buttons), under the player's own controls.
    val extTrack = remember(state.title, state.artist) { com.music.spotui.extensions.Extensions.currentTrack() }
    com.music.spotui.extensions.MirrorIndicator()
    com.music.spotui.extensions.ExtensionPlayerButtons(extTrack)
    Spacer(Modifier.height(18.dp))
}

/**
 * The landscape layout: the cover on the left (the lyrics or the queue take its place, or a third
 * pane when there is room), the credits and the controls on the right. The whole-screen lyrics
 * widen their pane until the others are gone.
 */
@Composable
private fun LandscapePlayer(
    state: ImmersivePlayerState,
    actions: ImmersivePlayerActions,
    tint: Color,
    panel: Int,
    lyricsContent: @Composable (PaddingValues) -> Unit,
    lyricsFullscreen: Boolean,
    onCollapseLyrics: () -> Unit,
    lyricsMotionMs: Int,
    coverSwipe: CoverSwipeController,
    cover: @Composable (Modifier) -> Unit,
    controls: @Composable (showVolume: Boolean, compact: Boolean) -> Unit,
    onOpenLyrics: () -> Unit,
    onMore: (() -> Unit)?,
    sidePane: Boolean,
) {
    val expansion by animateFloatAsState(
        if (lyricsFullscreen) 1f else 0f,
        tween(lyricsMotionMs, easing = FastOutSlowInEasing), label = "landscapeLyricsExpansion",
    )
    val panes: @Composable (Int) -> Unit = { shown ->
        when (shown) {
            Panel.LYRICS -> lyricsContent(PaddingValues(vertical = 4.dp))
            Panel.QUEUE -> ImmersiveQueuePanel(Modifier.fillMaxSize(), PaddingValues(vertical = 4.dp))
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        PlayerDismissStrip(tint) { actions.close() }
        AnimatedVisibility(
            visible = lyricsFullscreen,
            enter = fadeIn(tween(lyricsMotionMs)) + expandVertically(tween(lyricsMotionMs, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(lyricsMotionMs / 2)) + shrinkVertically(tween(lyricsMotionMs, easing = FastOutSlowInEasing)),
        ) { FullscreenLyricsHeader(state, onCollapseLyrics) }
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().padding(start = PLAYER_GUTTER, end = PLAYER_GUTTER, bottom = 8.dp),
        ) {
            val progress = expansion
            val third = sidePane && panel != Panel.NONE
            val pane = if (third) (maxWidth - PLAYER_GUTTER * 2) / 3.1f else (maxWidth - PLAYER_GUTTER) / 2
            val fullWidth = maxWidth
            // The panes that leave are gone half way, before they are too narrow to lay out.
            val leaving = Modifier.graphicsLayer { alpha = (1f - progress * 2f).coerceAtLeast(0f) }
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(PLAYER_GUTTER * (1f - progress)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!sidePane || progress < 1f) BoxWithConstraints(
                    Modifier.width(lerp(pane, if (sidePane) 0.dp else fullWidth, progress)).fillMaxHeight()
                        .then(if (sidePane) leaving else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    val side = minOf(maxWidth, maxHeight)
                    Crossfade(
                        targetState = if (sidePane) Panel.NONE else panel,
                        animationSpec = tween(250), modifier = Modifier.fillMaxSize(), label = "playerLandscapePanel",
                    ) { shown ->
                        if (shown == Panel.NONE) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { cover(Modifier.size(side)) }
                        else panes(shown)
                    }
                }
                if (progress < 1f) BoxWithConstraints(
                    Modifier.width(pane * (1f - progress)).fillMaxHeight().then(leaving),
                    contentAlignment = Alignment.Center,
                ) {
                    val showVolume = PlayerVolumePref.on && maxHeight >= LANDSCAPE_VOLUME_MIN_HEIGHT
                    Column(Modifier.widthIn(max = PLAYER_MAX_WIDTH).verticalScroll(rememberScrollState())) {
                        CurrentLyricStrip(
                            state = state,
                            visible = panel == Panel.NONE && !state.adPlaying && PlayerLyricsCardPref.shown,
                            onOpenLyrics = onOpenLyrics,
                        )
                        Row(Modifier.fillMaxWidth().height(HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                            PlayerCredits(state, actions, tint, scrolls = true, collapse = { 0f }, coverSwipe = coverSwipe, onMore = onMore)
                        }
                        Spacer(Modifier.height(4.dp))
                        controls(showVolume, true)
                    }
                }
                if (third) Box(Modifier.width(lerp(pane * 1.1f, fullWidth, progress)).fillMaxHeight()) {
                    Crossfade(targetState = panel, animationSpec = tween(250), modifier = Modifier.fillMaxSize(), label = "playerSidePane") { panes(it) }
                }
            }
        }
    }
}

/** The song over the whole-screen lyrics in landscape, whose own column of credits has folded away. */
@Composable
private fun FullscreenLyricsHeader(state: ImmersivePlayerState, onCollapse: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PLAYER_GUTTER, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoverCard(state.coverUrl.takeIf { it.isNotBlank() }, Modifier.size(THUMB_SIZE).clip(ArtCorner)) {
            SongBlendCover(state.blend, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f).graphicsLayer { alpha = state.blend?.wordsAlpha() ?: 1f }) {
            Text(
                state.title, style = Immersive.Title.copy(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(state.artist, style = Immersive.Body, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row { LyricsFullscreenActions(onCollapse) }
    }
}
