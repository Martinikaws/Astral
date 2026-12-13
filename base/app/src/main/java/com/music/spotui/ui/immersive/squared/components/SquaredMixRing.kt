/*
 * Adapted from Square (https://github.com/Lelonio/Square), GPL-3.0, Copyright (C) Lelonio,
 * app/src/main/java/dev/lelonio/square/ui/components/MixRing.kt at 139441f.
 * Modified for Astral, 2026-11.
 *
 * Changes: package renamed (and its imports); otherwise verbatim.
 *
 * This file is part of Astral. It is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free Software
 * Foundation, version 3 of the License. It is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License (base/licenses/GPL-3.0.txt, or
 * <https://www.gnu.org/licenses/>) for more details.
 */
package com.music.spotui.ui.immersive.squared.components

import com.music.spotui.ui.immersive.squared.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.music.spotui.ui.components.LocalPerformanceTier
import com.music.spotui.ui.look.rememberReduceMotion

/** How far the mix ring and its glow reach outside the button they go round. */
val MIX_RING_ROOM = 8.dp

/**
 * The lit ring Spotify's Mix puts round its Play button: a sweep of the
 * accent turning slowly round the edge. Nothing at all when [on] is false.
 */
@Composable
fun Modifier.mixRing(
    on: Boolean,
    /**
     * The ring's light: the accent of whatever it is on, which is the
     * playlist's on its page and the song's in the player, rather than
     * Spotify's own green, which belongs to neither.
     */
    color: Color = MaterialTheme.colorScheme.primary,
): Modifier {
    if (!on) return this
    val accent = color
    val tier = LocalPerformanceTier.current
    val reduceMotion = rememberReduceMotion()
    val animate = !reduceMotion && tier.allowAnimatedBackdrop
    val angleState: State<Float>? = if (animate) {
        val turn = rememberInfiniteTransition(label = "mixRing")
        turn.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(4_000, easing = LinearEasing)),
            label = "mixRingAngle",
        )
    } else {
        null
    }
    val matrix = remember { android.graphics.Matrix() }
    return this.drawWithCache {
        val stroke = 3.dp.toPx()
        val inset = -stroke * 1.4f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val dim = accent.copy(alpha = 0.15f).toArgb()
        val shader = android.graphics.SweepGradient(
            cx, cy, intArrayOf(dim, accent.toArgb(), dim), null,
        )
        val brush = androidx.compose.ui.graphics.ShaderBrush(shader)
        val ringTopLeft = Offset(inset, inset)
        val ringSize = Size(size.width - 2 * inset, size.height - 2 * inset)
        val cornerRadius = CornerRadius(size.height)
        val strokeStyle = Stroke(stroke)
        val glowInset = 6.dp.toPx()
        val glowTopLeft = Offset(-glowInset, -glowInset)
        val glowSize = Size(size.width + 2 * glowInset, size.height + 2 * glowInset)
        val glowColor = accent.copy(alpha = 0.22f)
        onDrawBehind {
            // The light turns, the shape does not: the gradient is rotated
            // through the shader's own matrix, round the button's centre.
            matrix.setRotate(angleState?.value ?: 0f, cx, cy)
            shader.setLocalMatrix(matrix)
            drawRoundRect(
                brush = brush,
                topLeft = ringTopLeft,
                size = ringSize,
                cornerRadius = cornerRadius,
                style = strokeStyle,
            )
            // A soft glow under the ring, so it reads as light and not a line.
            drawRoundRect(
                color = glowColor,
                topLeft = glowTopLeft,
                size = glowSize,
                cornerRadius = cornerRadius,
            )
        }
    }
}
