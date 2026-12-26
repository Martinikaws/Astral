/*
 * Adapted from Revera (https://github.com/caruno-git/Revera, commit 2994f05), GPL-3.0,
 * base/app/src/main/java/com/music/spotui/ui/immersive/player/PlayerControls.kt and PlayerDrawHelpers.kt. Revera is a fork of
 * Myspoti (https://github.com/kota-zo/myspoti), GPL-3.0; its player follows BitChord
 * (https://github.com/kushagrasinghx/BitChord), GPL-3.0-or-later.
 * Modified for Astral, 2026-12.
 *
 * Changes: one line of lyrics over the title, driven by Astral's frame clock and
 * only while the player is open; no A-B loop and no local-file quality lookup; a long press on
 * shuffle turns on Smart Shuffle; the volume bar is the shared one.
 */
package com.music.spotui.ui.immersive.revera

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.viewmodel.compose.viewModel
import app.myspoti.engine.R
import com.music.spotui.di.Haptics
import com.music.spotui.di.SongPlayer
import com.music.spotui.extensions.ExtensionAudio
import com.music.spotui.ui.components.RepeatIcons
import com.music.spotui.ui.components.rememberFrameClock
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.player.ImmersivePlayerState
import com.music.spotui.ui.immersive.player.ImmersiveRepeat
import com.music.spotui.ui.immersive.player.LocalPlayerTint
import com.music.spotui.ui.immersive.player.PlayerScrub
import com.music.spotui.ui.immersive.player.formatSeconds
import com.music.spotui.ui.immersive.player.rememberPlayerScrub
import com.music.spotui.ui.look.MeshPalette
import com.music.spotui.ui.look.SweptLine
import com.music.spotui.ui.look.SweptLyricLine
import com.music.spotui.ui.look.ThinSlider
import com.music.spotui.ui.look.rememberReduceMotion
import com.music.spotui.ui.look.toSwept
import com.music.spotui.ui.navigation.PlayerSheet
import com.music.spotui.ui.viewmodel.LyricsViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val PLAYER_TINT_LIGHTNESS = 0.82f
private const val PLAYER_TINT_MAX_SATURATION = 0.72f
private const val TINT_MIN_CHROMA = 0.06f

internal object ReveraPlayerIcons {
    private const val STROKE = 2.2f
    private val ink = SolidColor(Color.Black)

    val Queue: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_queue",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                for (y in listOf(6f, 12f, 18f)) {
                    moveTo(8f, y)
                    lineTo(21f, y)
                }
            }
            path(fill = ink) {
                for (y in listOf(6f, 12f, 18f)) {
                    moveTo(4.35f, y)
                    arcToRelative(1.25f, 1.25f, 0f, true, true, -2.5f, 0f)
                    arcToRelative(1.25f, 1.25f, 0f, true, true, 2.5f, 0f)
                    close()
                }
            }
        }.build()
    }

    val LyricsQuote: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_lyrics_quote",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = ink,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 3.5f)
                lineTo(18f, 3.5f)
                quadTo(21f, 3.5f, 21f, 6.5f)
                lineTo(21f, 15f)
                quadTo(21f, 18f, 18f, 18f)
                lineTo(10f, 18f)
                lineTo(6f, 21f)
                lineTo(6f, 18f)
                quadTo(3f, 18f, 3f, 15f)
                lineTo(3f, 6.5f)
                quadTo(3f, 3.5f, 6f, 3.5f)
                close()
            }
            path(fill = ink) {
                for (x in listOf(7.6f, 12.8f)) {
                    moveTo(x, 8f)
                    lineTo(x + 3f, 8f)
                    lineTo(x + 3f, 11.1f)
                    quadTo(x + 3f, 13.2f, x + 0.5f, 13.7f)
                    lineTo(x + 0.5f, 12.3f)
                    quadTo(x + 1.7f, 12f, x + 1.7f, 11f)
                    lineTo(x, 11f)
                    close()
                }
            }
        }.build()
    }

    val Shuffle: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_shuffle",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = ink,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.4f, 7.4f); lineTo(7f, 7.4f); lineTo(16.6f, 16.6f); lineTo(20.6f, 16.6f)
                moveTo(18.1f, 14.1f); lineTo(20.6f, 16.6f); lineTo(18.1f, 19.1f)
                moveTo(3.4f, 16.6f); lineTo(7f, 16.6f); lineTo(9.8f, 13.9f)
                moveTo(13.9f, 10.1f); lineTo(16.6f, 7.4f); lineTo(20.6f, 7.4f)
                moveTo(18.1f, 4.9f); lineTo(20.6f, 7.4f); lineTo(18.1f, 9.9f)
            }
        }.build()
    }

    val Repeat: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_repeat",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = ink,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.6f, 7.6f)
                lineTo(15.4f, 7.6f)
                arcToRelative(4.4f, 4.4f, 0f, false, true, 0f, 8.8f)
                lineTo(8.6f, 16.4f)
                arcToRelative(4.4f, 4.4f, 0f, false, true, 0f, -8.8f)
                close()
                moveTo(13.5f, 5.7f); lineTo(15.4f, 7.6f); lineTo(13.5f, 9.5f)
                moveTo(10.5f, 14.5f); lineTo(8.6f, 16.4f); lineTo(10.5f, 18.3f)
            }
        }.build()
    }
}

/** The cover's most colourful swatch, lifted to a light tint the words and the glyphs are set in. */
internal fun reveraTintOf(palette: MeshPalette): Color {
    val source = palette.colors
        .filter { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) >= TINT_MIN_CHROMA }
        .maxByOrNull { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) }
        ?: return Color.White
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(source.toArgb(), hsl)
    hsl[1] = (hsl[1] * 1.25f).coerceIn(0.36f, PLAYER_TINT_MAX_SATURATION)
    hsl[2] = PLAYER_TINT_LIGHTNESS
    return Color(ColorUtils.HSLToColor(hsl))
}

/** The line being sung, over the title. A tap opens the lyrics. Nothing is loaded or drawn while the player is closed. */
@Composable
internal fun CurrentLyricStrip(
    state: ImmersivePlayerState,
    visible: Boolean,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible || !PlayerSheet.open.value) return
    val vm: LyricsViewModel = viewModel()
    val hold = state.blend?.outgoingWords == true
    val lyricsState = com.music.spotui.ui.screens.rememberLyricsState(vm, state.title, state.artist, hold)
    CurrentLyricLine(
        lyricsState = lyricsState,
        playing = state.playing && !state.buffering,
        position = { state.blend?.takeIf { hold }?.positionMs() ?: state.positionMs() },
        onOpenLyrics = onOpenLyrics,
        modifier = modifier,
    )
}

/** The room of the one line of lyrics, larger with a larger font. */
@Composable
internal fun lyricPreviewHeight(): Dp = with(androidx.compose.ui.platform.LocalDensity.current) { maxOf(28.dp, 19.sp.toDp() + 8.dp) }

private class SungLine(val index: Int, val text: String, val swept: SweptLine?)

/** An instrumental break is written as a note or dots: there is no line to show then. */
private fun isBreak(text: String) = text.isBlank() || text == "♪" || text == "•••" || text == "..."

@Composable
private fun CurrentLyricLine(
    lyricsState: LyricsViewModel.State,
    playing: Boolean,
    position: () -> Long,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lyrics = (lyricsState as? LyricsViewModel.State.Loaded)?.lyrics?.takeIf { it.synced && it.lines.isNotEmpty() }
    val wordByWord = remember(lyrics) { lyrics?.lines?.any { !it.words.isNullOrEmpty() } == true }
    val currentPosition by rememberUpdatedState(position)
    // The app's frame clock: it stops off screen and slows down with the energy policy.
    val frame = rememberFrameClock(playing && lyrics != null, fps = if (wordByWord) 60 else 8)
    val clock = remember { mutableLongStateOf(position().coerceAtLeast(0L)) }
    LaunchedEffect(frame, lyrics) {
        snapshotFlow { frame.value }.collect { clock.longValue = currentPosition().coerceAtLeast(0L) }
    }
    val activeIndex by remember(lyrics) {
        derivedStateOf {
            val index = lyrics?.lines?.indexOfLast { it.timeMs <= clock.longValue + LINE_LEAD_MS } ?: -1
            if (index < 0 || isBreak(lyrics!!.lines[index].text.trim())) -1 else index
        }
    }
    val sung = remember(lyrics, activeIndex) {
        lyrics?.lines?.getOrNull(activeIndex)?.let { line ->
            val nextMs = lyrics.lines.getOrNull(activeIndex + 1)?.timeMs
            SungLine(
                index = activeIndex,
                text = line.text.trim(),
                swept = if (line.words.isNullOrEmpty()) null else line.toSwept(nextMs).takeIf { it.words.isNotEmpty() },
            )
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(lyricPreviewHeight())
            .then(
                if (sung == null) Modifier
                else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    Haptics.click()
                    onOpenLyrics()
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        val style = TextStyle(fontFamily = Immersive.Body.fontFamily, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
        AnimatedContent(
            targetState = sung,
            modifier = Modifier.clipToBounds(),
            contentKey = { it?.index },
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 })
                    .togetherWith(fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 3 })
            },
            label = "currentLyricStrip",
        ) { line ->
            if (line == null) Spacer(Modifier.fillMaxWidth().height(19.dp))
            else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (line.swept != null) SweptLyricLine(
                    line = line.swept,
                    clock = clock,
                    style = style,
                    dimAlpha = 0.42f,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    feather = true,
                    rise = false,
                ) else Text(
                    text = line.text,
                    color = Color.White.copy(alpha = 0.92f),
                    style = style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = LocalPlayerTint.current.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** How early a line shows before it is sung. */
private const val LINE_LEAD_MS = 180L

/** The seek bar in the cover's tint, its times, and what plays (lossless, high quality…) under them. */
@Composable
internal fun PlayerScrubber(
    state: ImmersivePlayerState,
    onSeek: (Long) -> Unit,
    onSource: (() -> Unit)? = null,
    onSourceLong: (() -> Unit)? = null,
) {
    val scrub = rememberPlayerScrub(state.title, state.positionMs, state.durationMs)
    val frame = rememberFrameClock(state.playing && !state.buffering, fps = 15)
    val tint = LocalPlayerTint.current
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = state.blend?.let { 0.3f + 0.7f * it.wordsAlpha() } ?: 1f }) {
        ThinSlider(
            value = { frame.value; scrub.shown(state.positionMs(), state.durationMs) },
            onValueChange = scrub::drag,
            onValueChangeFinished = { scrub.release { onSeek((it * (state.seekLengthMs?.invoke() ?: state.durationMs)).toLong()) } },
            loading = state.buffering && !scrub.scrubbing,
            activeColor = androidx.compose.ui.graphics.lerp(Color.White, tint, 0.30f).copy(alpha = 0.95f),
            inactiveColor = tint.copy(alpha = 0.30f),
        )
        ScrubTimes(frame, scrub, state)
        // Under the times, not between them: a long source name or a large font would run into them.
        if (onSource != null) PlaybackQualityBadge(
            state = state,
            onSource = onSource,
            onSourceLong = onSourceLong ?: {},
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        com.music.spotui.ui.components.PlaybackSpeedNote(
            LocalPlayerTint.current.copy(alpha = 0.8f),
            Immersive.Accent,
            Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun ScrubTimes(
    frame: State<Long>,
    scrub: PlayerScrub,
    state: ImmersivePlayerState,
) {
    val duration = state.durationMs.coerceAtLeast(0L)
    // Whole seconds only: the times recompose once a second, not on every tick of the bar.
    val elapsed by remember(frame, scrub, state.positionMs, duration) {
        derivedStateOf {
            frame.value
            (scrub.shown(state.positionMs(), duration) * duration / 1000f).toInt()
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val color = LocalPlayerTint.current.copy(alpha = 0.72f)
        Text(formatSeconds(elapsed), style = Immersive.Caption, color = color)
        Text(formatSeconds(((duration / 1000L).toInt() - elapsed).coerceAtLeast(0), negative = true), style = Immersive.Caption, color = color)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaybackQualityBadge(
    state: ImmersivePlayerState,
    onSource: () -> Unit,
    onSourceLong: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!com.music.spotui.data.preferences.PlayerSourceLinePref.shown || state.adPlaying) return
    val mixing = state.blend != null
    if (mixing) {
        QualityBadgeRow(
            text = stringResource(R.string.player_badge_mixing),
            iconPainter = null,
            animated = false,
            pulsing = true,
            modifier = modifier,
        )
        return
    }
    val routing = SongPlayer.routing
    val sourceLabel = com.music.spotui.ui.components.playingSourceLabel()
    val answers = ExtensionAudio.answers.intValue
    val localTrack = if (com.music.spotui.di.LocalPlayer.active.value) com.music.spotui.di.LocalPlayer.current() else null
    val stream = remember(localTrack, answers) {
        localTrack?.uri?.takeIf { it.scheme == ExtensionAudio.SCHEME }?.lastPathSegment?.let(ExtensionAudio::streamOf)
    }
    val clickableModifier = modifier.combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = { Haptics.click(); onSource() },
        onLongClick = { Haptics.click(); onSourceLong() },
    )
    if (routing) {
        QualityBadgeRow(
            text = stringResource(R.string.player_badge_upgrading),
            iconPainter = painterResource(R.drawable.ic_bc_lossless),
            animated = false,
            pulsing = true,
            modifier = clickableModifier,
        )
        return
    }
    val codec = stream?.codec.orEmpty()
    val mime = stream?.mimeType.orEmpty()
    val isLossless = stream?.manifest != null ||
        codec.contains("flac", true) ||
        codec.contains("alac", true) ||
        codec.contains("wav", true) ||
        mime.contains("flac", true) ||
        mime.contains("alac", true) ||
        sourceLabel.contains("flac", true) ||
        sourceLabel.contains("alac", true) ||
        sourceLabel.contains("lossless", true)
    if (isLossless) {
        val isHiRes = (stream?.bitDepth ?: 0) > 16 ||
            (stream?.sampleRate ?: 0) > 48_000 ||
            sourceLabel.contains("24-bit", true) ||
            sourceLabel.contains("96 kHz", true) ||
            sourceLabel.contains("192 kHz", true) ||
            sourceLabel.contains("88.2 kHz", true)
        QualityBadgeRow(
            text = stringResource(if (isHiRes) R.string.player_badge_hi_res_lossless else R.string.player_badge_lossless),
            iconPainter = painterResource(R.drawable.ic_bc_lossless),
            animated = true,
            shimmering = state.playing,
            modifier = clickableModifier,
        )
        return
    }
    if (sourceLabel.isBlank()) return
    val isHighQuality = sourceLabel.contains("320 kbit/s") || sourceLabel.contains("256 kbit/s")
    if (isHighQuality) {
        QualityBadgeRow(
            text = stringResource(R.string.player_badge_high_quality),
            iconPainter = rememberVectorPainter(Icons.Rounded.Headphones),
            iconSize = 13.dp,
            animated = false,
            modifier = clickableModifier,
        )
    } else {
        QualityBadgeRow(
            text = sourceLabel,
            iconPainter = null,
            animated = false,
            modifier = clickableModifier,
        )
    }
}

@Composable
private fun QualityBadgeRow(
    text: String,
    iconPainter: Painter?,
    animated: Boolean,
    modifier: Modifier = Modifier,
    pulsing: Boolean = false,
    shimmering: Boolean = false,
    iconSize: Dp = Dp.Unspecified,
) {
    // Nothing moves behind a closed player.
    val reduceMotion = rememberReduceMotion() || !PlayerSheet.open.value
    val pulse = if (pulsing && !reduceMotion) {
        rememberInfiniteTransition(label = "badgePulse").animateFloat(
            initialValue = 1f,
            targetValue = 0.42f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "badgePulseAlpha",
        )
    } else {
        null
    }
    val badgeStyle = Immersive.Caption.copy(
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
    )
    Row(
        modifier = modifier.graphicsLayer {
            alpha = pulse?.value ?: 1f
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconPainter != null) {
            Icon(
                painter = iconPainter,
                contentDescription = null,
                tint = LocalPlayerTint.current.copy(alpha = if (animated) 0.88f else 0.68f),
                modifier = if (iconSize.isSpecified) Modifier.size(iconSize) else Modifier,
            )
            Spacer(Modifier.width(5.dp))
        }
        if (shimmering && !reduceMotion) {
            ShimmerText(text = text, style = badgeStyle, baseAlpha = 0.72f)
        } else {
            Text(
                text = text,
                style = badgeStyle,
                color = LocalPlayerTint.current.copy(alpha = if (animated) 0.88f else 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ShimmerText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    baseAlpha: Float = 0.55f,
) {
    val tint = LocalPlayerTint.current
    val baseColor = tint.copy(alpha = baseAlpha)
    val transition = rememberInfiniteTransition(label = "losslessShimmer")
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "losslessShimmerProgress",
    )
    Text(
        text = text,
        style = style,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val width = size.width
                val band = width * 0.6f
                val bandWidth = band * 2f
                val sheenBrush = Brush.linearGradient(
                    colorStops = arrayOf(0f to baseColor, 0.5f to tint, 1f to baseColor),
                    start = Offset.Zero,
                    end = Offset(bandWidth, 0f),
                )
                onDrawWithContent {
                    drawContent()
                    val center = -band + progress.value * (width + bandWidth)
                    drawSweepBand(sheenBrush, baseColor, startX = center - band, bandWidth = bandWidth, blendMode = BlendMode.SrcIn)
                }
            },
    )
}

@Composable
internal fun CircleGlyph(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
) {
    val discAlpha by animateFloatAsState(
        targetValue = if (active) 0.40f else 0.24f,
        label = "glyphDisc",
    )
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(LocalPlayerTint.current.copy(alpha = discAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                Haptics.click()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = icon,
            animationSpec = tween(durationMillis = 180),
            label = "playerMenuGlyph",
        ) { glyph ->
            Icon(
                imageVector = glyph,
                contentDescription = contentDescription,
                tint = LocalPlayerTint.current,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

private val PLAYER_SKIP_ICON_SIZE = 53.dp
private val PLAYER_SKIP_TOUCH_SIZE = 64.dp
private const val PLAYER_SKIP_HEIGHT_SCALE = 0.85f

@Composable
internal fun TransportRow(
    isPlaying: Boolean,
    isLoading: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    compact: Boolean = false,
) {
    val playSize = if (compact) 58.dp else 74.dp
    val playTouch = if (compact) 76.dp else 92.dp
    val skipSize = if (compact) 44.dp else PLAYER_SKIP_ICON_SIZE
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportGlyph(
            iconRes = R.drawable.ic_bc_previous,
            contentDescription = stringResource(R.string.immersive_player_previous),
            size = skipSize,
            touchSize = PLAYER_SKIP_TOUCH_SIZE,
            heightScale = PLAYER_SKIP_HEIGHT_SCALE,
            kickDirection = -1,
            onClick = onPrevious,
        )
        com.music.spotui.ui.components.LoadedFade(isLoading) { loading ->
            if (loading) {
                Box(Modifier.size(playTouch), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(if (compact) 30.dp else 38.dp),
                    )
                }
            } else {
                TransportGlyph(
                    iconRes = if (isPlaying) R.drawable.ic_bc_pause else R.drawable.ic_bc_play,
                    contentDescription = stringResource(if (isPlaying) R.string.immersive_player_pause else R.string.immersive_player_play),
                    size = playSize,
                    touchSize = playTouch,
                    onClick = onPlayPause,
                )
            }
        }
        TransportGlyph(
            iconRes = R.drawable.ic_bc_next,
            contentDescription = stringResource(R.string.immersive_player_next),
            size = skipSize,
            touchSize = PLAYER_SKIP_TOUCH_SIZE,
            heightScale = PLAYER_SKIP_HEIGHT_SCALE,
            kickDirection = 1,
            onClick = onNext,
        )
    }
}

@Composable
private fun TransportGlyph(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    size: Dp,
    touchSize: Dp = size,
    onClick: () -> Unit,
    heightScale: Float = 1f,
    kickDirection: Int = 0,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 700f),
        label = "transportPressScale",
    )
    val scope = rememberCoroutineScope()
    val kickX = remember { Animatable(0f) }
    val kickPop = remember { Animatable(1f) }
    Box(
        modifier = Modifier
            .size(touchSize)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                Haptics.click()
                scope.launch {
                    if (kickDirection != 0) {
                        launch {
                            kickPop.snapTo(1f)
                            kickPop.animateTo(1.10f, tween(85, easing = FastOutSlowInEasing))
                            kickPop.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 500f))
                        }
                        kickX.snapTo(0f)
                        kickX.animateTo(kickDirection * 9f, tween(90, easing = FastOutSlowInEasing))
                        kickX.animateTo(0f, spring(dampingRatio = 0.52f, stiffness = 520f))
                    } else {
                        kickPop.snapTo(0.90f)
                        kickPop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 520f))
                    }
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        com.music.spotui.ui.components.GlyphSwap(iconRes) { res ->
            Icon(
                painter = com.music.spotui.ui.look.themeIcon(res),
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier
                    .size(size)
                    .graphicsLayer {
                        val s = pressScale * kickPop.value
                        translationX = kickX.value.dp.toPx()
                        scaleX = s
                        scaleY = s * heightScale
                    },
            )
        }
    }
}

private val BOTTOM_ACTION_SIZE = 44.dp
private val PILL_SEGMENT_WIDTH = 58.dp
private val PILL_ICON_SIZE = 23.dp
private const val PILL_SLIDE_MS = 320

private fun pillWidth(segments: Int): Dp = PILL_SEGMENT_WIDTH * segments + 1.dp * (segments - 1)

@Composable
private fun Pill(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .height(BOTTOM_ACTION_SIZE)
            .clip(CircleShape)
            .background(LocalPlayerTint.current.copy(alpha = 0.12f))
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun PillDivider() {
    Box(
        Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(LocalPlayerTint.current.copy(alpha = 0.20f)),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PillSegment(
    contentDescription: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    label: String? = null,
    highlighted: Boolean = false,
    width: Dp = PILL_SEGMENT_WIDTH,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(BOTTOM_ACTION_SIZE)
            .background(if (highlighted) LocalPlayerTint.current.copy(alpha = 0.14f) else Color.Transparent)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onLongClickLabel = if (onLongClick != null) stringResource(R.string.smart_shuffle_title) else null,
                onLongClick = onLongClick,
                onClick = { Haptics.click(); onClick() },
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        val tint = LocalPlayerTint.current.copy(alpha = if (highlighted) 1f else 0.72f)
        if (icon != null) {
            Crossfade(
                targetState = icon,
                animationSpec = tween(durationMillis = 200),
                label = "pillSegmentIcon",
            ) { current ->
                Icon(imageVector = current, contentDescription = null, tint = tint, modifier = Modifier.size(PILL_ICON_SIZE))
            }
        } else if (label != null) {
            Text(
                text = label,
                color = tint,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun BottomGlyph(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    /** False: greyed out and not clickable (lyrics and queue while a Live Radio station plays). */
    enabled: Boolean = true,
) {
    Box(
        modifier = Modifier
            .size(BOTTOM_ACTION_SIZE)
            .clip(CircleShape)
            .background(if (highlighted) LocalPlayerTint.current.copy(alpha = 0.20f) else Color.Transparent)
            .then(if (enabled) Modifier else Modifier.alpha(0.3f))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                Haptics.click()
                onClick()
            }
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LocalPlayerTint.current.copy(alpha = if (highlighted) 1f else 0.84f),
            modifier = Modifier.size(25.dp),
        )
    }
}

@Composable
internal fun PlayerActionRow(
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    shuffleEnabled: Boolean,
    smartEnabled: Boolean,
    repeatMode: Int,
    deviceActive: Boolean,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenDevices: () -> Unit,
    onToggleSmartShuffle: (() -> Unit)? = null,
) {
    // A Live Radio station has no lyrics and no queue: both are greyed out (one that is open can still be closed).
    val radio = com.music.spotui.radio.RadioPlayer.current() != null
    val alwaysModes = com.music.spotui.data.preferences.PlayerModesPref.on
    val capsule = com.music.spotui.data.preferences.PlayerCapsulePref.shown
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widestRow = BOTTOM_ACTION_SIZE * 2 + pillWidth(3)
        val edgeInset = ((maxWidth - widestRow) / 4).coerceAtLeast(0.dp)
        val toStart = animateFloatAsState(
            targetValue = if (queueOpen) 1f else 0f,
            animationSpec = tween(PILL_SLIDE_MS, easing = FastOutSlowInEasing),
            label = "playerBottomPillSlide",
        )
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = edgeInset),
            contentAlignment = Alignment.CenterStart,
        ) {
            AnimatedVisibility(
                visible = !queueOpen,
                enter = fadeIn(tween(180, delayMillis = 120)),
                exit = fadeOut(tween(120)),
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                BottomGlyph(
                    icon = ReveraPlayerIcons.LyricsQuote,
                    contentDescription = stringResource(if (lyricsOpen) R.string.immersive_player_lyrics_close else R.string.immersive_player_lyrics),
                    onClick = onToggleLyrics,
                    highlighted = lyricsOpen,
                    enabled = !radio || lyricsOpen,
                )
            }
            if (capsule) {
                val showPill = queueOpen || alwaysModes
                AnimatedContent(
                    modifier = Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0))
                        layout(constraints.maxWidth, placeable.height) {
                            val centred = (constraints.maxWidth - placeable.width) / 2f
                            placeable.place((centred * (1f - toStart.value)).roundToInt(), 0)
                        }
                    },
                    targetState = showPill,
                    transitionSpec = {
                        (fadeIn(tween(180, delayMillis = 80)) togetherWith fadeOut(tween(120)))
                            .using(SizeTransform(clip = false) { _, _ -> tween(220) })
                    },
                    label = "playerBottomCenter",
                ) { pillMode ->
                    if (pillMode) {
                        Pill {
                            PillSegment(
                                icon = if (smartEnabled) Icons.Rounded.AutoAwesome else ReveraPlayerIcons.Shuffle,
                                contentDescription = stringResource(
                                    when {
                                        smartEnabled -> R.string.smart_shuffle_title
                                        shuffleEnabled -> R.string.immersive_player_shuffle_on
                                        else -> R.string.immersive_player_shuffle_off
                                    },
                                ),
                                onClick = onToggleShuffle,
                                onLongClick = onToggleSmartShuffle,
                                highlighted = shuffleEnabled,
                            )
                            PillDivider()
                            PillSegment(
                                icon = when (repeatMode) {
                                    ImmersiveRepeat.ONE -> null
                                    ImmersiveRepeat.ONCE -> RepeatIcons.once
                                    else -> ReveraPlayerIcons.Repeat
                                },
                                label = if (repeatMode == ImmersiveRepeat.ONE) "1" else null,
                                contentDescription = when (repeatMode) {
                                    ImmersiveRepeat.ONE -> stringResource(R.string.immersive_player_repeat_one)
                                    ImmersiveRepeat.ONCE -> stringResource(R.string.immersive_player_repeat_once)
                                    ImmersiveRepeat.ALL -> stringResource(R.string.immersive_player_repeat_all)
                                    else -> stringResource(R.string.immersive_player_repeat_off)
                                },
                                onClick = onCycleRepeat,
                                highlighted = repeatMode != ImmersiveRepeat.OFF,
                            )
                            PillDivider()
                            PillSegment(
                                icon = if (deviceActive) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                                contentDescription = stringResource(R.string.immersive_player_devices),
                                onClick = onOpenDevices,
                                highlighted = deviceActive,
                            )
                        }
                    } else {
                        BottomGlyph(
                            icon = if (deviceActive) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                            contentDescription = stringResource(R.string.immersive_player_devices),
                            onClick = onOpenDevices,
                            highlighted = deviceActive,
                        )
                    }
                }
            }
            Box(Modifier.align(Alignment.CenterEnd)) {
                BottomGlyph(
                    icon = ReveraPlayerIcons.Queue,
                    contentDescription = stringResource(if (queueOpen) R.string.immersive_player_queue_close else R.string.immersive_player_queue),
                    onClick = onToggleQueue,
                    highlighted = queueOpen,
                    enabled = !radio || queueOpen,
                )
            }
        }
    }
}


/**
 * Paints a horizontal sheen band without rebuilding its brush every frame: [brush] spans
 * `0..bandWidth` and is translated to [startX], while the area outside the band is filled flat
 * with [baseColor].
 */
private fun DrawScope.drawSweepBand(
    brush: Brush,
    baseColor: Color,
    startX: Float,
    bandWidth: Float,
    blendMode: BlendMode = DrawScope.DefaultBlendMode,
) {
    val width = size.width
    val endX = startX + bandWidth
    if (startX > 0f) {
        drawRect(baseColor, topLeft = Offset.Zero, size = Size(minOf(startX, width), size.height), blendMode = blendMode)
    }
    if (endX > 0f && startX < width) {
        translate(left = startX) {
            drawRect(brush, topLeft = Offset.Zero, size = Size(bandWidth, size.height), blendMode = blendMode)
        }
    }
    if (endX < width) {
        val rightStart = maxOf(endX, 0f)
        drawRect(baseColor, topLeft = Offset(rightStart, 0f), size = Size(width - rightStart, size.height), blendMode = blendMode)
    }
}
