/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.immersive.cupertino

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp

/** Preserve the hue without relying on any particular artwork to make white text legible. */
internal fun cupertinoArtworkFooter(artwork: Color): Color =
    Color.Black.copy(alpha = 0.68f).compositeOver(artwork.convert(ColorSpaces.Srgb).copy(alpha = 1f))

/** Keep the compact title hidden until the large title item has crossed the content’s top edge. */
internal fun cupertinoCompactTitleOpacity(
    largeTitleBottomPx: Int?,
    contentTopPx: Int,
    collapse: Float,
): Float =
    if (largeTitleBottomPx != null && largeTitleBottomPx > contentTopPx) 0f
    else collapse.coerceIn(0f, 1f)

/** Adaptive cells measure the actual page after the tablet sidebar and grid padding are taken out. */
internal fun cupertinoLibraryGrid(wide: Boolean): GridCells =
    if (wide) GridCells.Adaptive(minSize = 170.dp) else GridCells.Fixed(2)
