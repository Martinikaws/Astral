/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.immersive.cupertino

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CupertinoPolishTest {
    @Test fun artworkFooterKeepsBothCaptionLinesReadableEvenOnWhiteArt() {
        for (artwork in listOf(Color.White, Color.Yellow, Color.Cyan, Color.Red, Color.Black)) {
            val background = cupertinoArtworkFooter(artwork)
            val secondary = Color.White.copy(alpha = 0.88f).compositeOver(background)
            fun contrast(ink: Color) = (ink.luminance() + 0.05f) / (background.luminance() + 0.05f)
            assertTrue("primary on " + artwork, contrast(Color.White) >= 4.5f)
            assertTrue("secondary on " + artwork, contrast(secondary) >= 4.5f)
            assertEquals(1f, background.alpha, 0.001f)
        }
    }

    @Test fun compactHomeTitleOnlyAppearsAfterLargeTitleLeaves() {
        assertEquals(0f, cupertinoCompactTitleOpacity(largeTitleBottomPx = 180, contentTopPx = 0, collapse = 0.45f))
        assertEquals(0f, cupertinoCompactTitleOpacity(largeTitleBottomPx = null, contentTopPx = 0, collapse = 0f))
        assertEquals(0.65f, cupertinoCompactTitleOpacity(largeTitleBottomPx = -10, contentTopPx = 0, collapse = 0.65f))
        assertEquals(1f, cupertinoCompactTitleOpacity(largeTitleBottomPx = null, contentTopPx = 0, collapse = 1f))
    }

    @Test fun libraryUsesPostRailWidthForAdaptiveCells() {
        fun columns(wide: Boolean, pagePx: Int): Int = with(cupertinoLibraryGrid(wide)) {
            Density(1f).calculateCrossAxisCellSizes(availableSize = pagePx, spacing = 12).size
        }
        assertEquals(2, columns(wide = false, pagePx = 360))
        assertEquals(3, columns(wide = true, pagePx = 560))
        assertEquals(5, columns(wide = true, pagePx = 900))
    }
}
