package com.music.spotui.ui.look

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import app.myspoti.engine.R
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.fill.House
import com.adamglin.phosphoricons.fill.MagnifyingGlass
import com.adamglin.phosphoricons.fill.MusicNotes
import com.adamglin.phosphoricons.fill.Pause
import com.adamglin.phosphoricons.fill.Play
import com.adamglin.phosphoricons.fill.SkipBack
import com.adamglin.phosphoricons.fill.SkipForward
import com.music.spotui.data.preferences.Look
import com.music.spotui.data.preferences.ThemePart
import com.music.spotui.data.preferences.ThemeParts

/** The icons every look draws in its own hand: the tabs and the playback controls. */
internal enum class ThemeGlyph { HOME, SEARCH, LIBRARY, PLAY, PAUSE, PREVIOUS, NEXT }

/*
 * How much of its box each set fills with the playback controls, against the Material glyphs: a glyph
 * borrowed from another set is drawn at the size the place it lands in was made for.
 */
private const val MATERIAL_FILL = 1f
private const val PHOSPHOR_FILL = 1.38f
private const val REVERA_SKIP_FILL = 1.5f

private fun reveraFill(glyph: ThemeGlyph) =
    if (glyph == ThemeGlyph.PREVIOUS || glyph == ThemeGlyph.NEXT) REVERA_SKIP_FILL else MATERIAL_FILL

/**
 * [own], or the same glyph from the set chosen in Settings > Display > Customize theme > Icons.
 * An icon that is not one of the [ThemeGlyph]s is always itself.
 */
@Composable
internal fun themeIcon(own: ImageVector): Painter {
    val phosphor = phosphorGlyph(own)
    val glyph = phosphor ?: materialGlyph(own)
    return glyph?.let { themeGlyph(it, if (phosphor != null) PHOSPHOR_FILL else MATERIAL_FILL) } ?: rememberVectorPainter(own)
}

/** The same for an icon that is a drawable (the tabs', Revera's controls, the Classic player's). */
@Composable
internal fun themeIcon(@DrawableRes own: Int): Painter {
    val glyph = when (own) {
        R.drawable.ic_home_filled -> ThemeGlyph.HOME
        R.drawable.ic_search_big -> ThemeGlyph.SEARCH
        R.drawable.ic_library_big -> ThemeGlyph.LIBRARY
        R.drawable.ic_bc_play -> ThemeGlyph.PLAY
        R.drawable.ic_bc_pause -> ThemeGlyph.PAUSE
        R.drawable.ic_bc_previous, R.drawable.ic_player_back -> ThemeGlyph.PREVIOUS
        R.drawable.ic_bc_next, R.drawable.ic_player_skip -> ThemeGlyph.NEXT
        else -> null
    }
    return glyph?.let {
        val revera = own == R.drawable.ic_bc_previous || own == R.drawable.ic_bc_next
        themeGlyph(it, if (revera) REVERA_SKIP_FILL else MATERIAL_FILL)
    } ?: painterResource(own)
}

/** [glyph] from the chosen icon set, sized for a place whose own icons fill [placeFill]; null while no set is chosen. */
@Composable
internal fun themeGlyph(glyph: ThemeGlyph, placeFill: Float = MATERIAL_FILL): Painter? {
    val look = ThemeParts.chosen(ThemePart.ICONS) ?: return null
    val set = ThemePart.ICONS.styleOf(look).first()
    if (glyph == ThemeGlyph.HOME || glyph == ThemeGlyph.SEARCH || glyph == ThemeGlyph.LIBRARY) {
        return if (set == Look.SQUARED) rememberVectorPainter(phosphorIcon(glyph)) else tabIcon(glyph)
    }
    return when (set) {
        Look.SQUARED -> rememberVectorPainter(phosphorIcon(glyph)).scaled(placeFill / PHOSPHOR_FILL)
        Look.REVERA -> painterResource(
            when (glyph) {
                ThemeGlyph.PLAY -> R.drawable.ic_bc_play
                ThemeGlyph.PAUSE -> R.drawable.ic_bc_pause
                ThemeGlyph.PREVIOUS -> R.drawable.ic_bc_previous
                else -> R.drawable.ic_bc_next
            },
        ).scaled(placeFill / reveraFill(glyph))
        Look.IMMERSIVE -> rememberVectorPainter(
            when (glyph) {
                ThemeGlyph.PLAY -> Icons.Rounded.PlayArrow
                ThemeGlyph.PAUSE -> Icons.Rounded.Pause
                ThemeGlyph.PREVIOUS -> Icons.Rounded.SkipPrevious
                else -> Icons.Rounded.SkipNext
            },
        ).scaled(placeFill)
        else -> painterResource(
            when (glyph) {
                ThemeGlyph.PLAY -> R.drawable.play_svgrepo_com
                ThemeGlyph.PAUSE -> R.drawable.ic_playing
                ThemeGlyph.PREVIOUS -> R.drawable.ic_player_back
                else -> R.drawable.ic_player_skip
            },
        ).scaled(placeFill)
    }
}

private fun phosphorIcon(glyph: ThemeGlyph): ImageVector = when (glyph) {
    ThemeGlyph.HOME -> PhosphorIcons.Fill.House
    ThemeGlyph.SEARCH -> PhosphorIcons.Fill.MagnifyingGlass
    ThemeGlyph.LIBRARY -> PhosphorIcons.Fill.MusicNotes
    ThemeGlyph.PLAY -> PhosphorIcons.Fill.Play
    ThemeGlyph.PAUSE -> PhosphorIcons.Fill.Pause
    ThemeGlyph.PREVIOUS -> PhosphorIcons.Fill.SkipBack
    ThemeGlyph.NEXT -> PhosphorIcons.Fill.SkipForward
}

/** The tabs' icons, shared by every look but Squared. */
@Composable
private fun tabIcon(glyph: ThemeGlyph): Painter = painterResource(
    when (glyph) {
        ThemeGlyph.HOME -> R.drawable.ic_home_filled
        ThemeGlyph.SEARCH -> R.drawable.ic_search_big
        else -> R.drawable.ic_library_big
    },
)

private fun materialGlyph(icon: ImageVector): ThemeGlyph? = when {
    icon === Icons.Rounded.PlayArrow -> ThemeGlyph.PLAY
    icon === Icons.Rounded.Pause -> ThemeGlyph.PAUSE
    icon === Icons.Rounded.SkipPrevious -> ThemeGlyph.PREVIOUS
    icon === Icons.Rounded.SkipNext -> ThemeGlyph.NEXT
    else -> null
}

private fun phosphorGlyph(icon: ImageVector): ThemeGlyph? = when {
    icon === PhosphorIcons.Fill.House -> ThemeGlyph.HOME
    icon === PhosphorIcons.Fill.MagnifyingGlass -> ThemeGlyph.SEARCH
    icon === PhosphorIcons.Fill.MusicNotes -> ThemeGlyph.LIBRARY
    icon === PhosphorIcons.Fill.Play -> ThemeGlyph.PLAY
    icon === PhosphorIcons.Fill.Pause -> ThemeGlyph.PAUSE
    icon === PhosphorIcons.Fill.SkipBack -> ThemeGlyph.PREVIOUS
    icon === PhosphorIcons.Fill.SkipForward -> ThemeGlyph.NEXT
    else -> null
}

@Composable
private fun Painter.scaled(factor: Float): Painter = if (factor == 1f) this else remember(this, factor) { ScaledPainter(this, factor) }

/** [base] drawn [factor] times its size around the middle of its box. */
private class ScaledPainter(private val base: Painter, private val factor: Float) : Painter() {
    private var alpha = 1f
    private var filter: ColorFilter? = null
    override val intrinsicSize: Size get() = base.intrinsicSize

    override fun applyAlpha(alpha: Float): Boolean {
        this.alpha = alpha
        return true
    }

    override fun applyColorFilter(colorFilter: ColorFilter?): Boolean {
        filter = colorFilter
        return true
    }

    override fun DrawScope.onDraw() {
        scale(factor) { with(base) { draw(size, this@ScaledPainter.alpha, filter) } }
    }
}
