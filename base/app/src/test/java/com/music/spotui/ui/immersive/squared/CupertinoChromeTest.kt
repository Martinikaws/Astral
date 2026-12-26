/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.immersive.cupertino

import androidx.compose.ui.unit.dp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CupertinoChromeTest {
    @Test fun portraitRailPreservesContentWidth() {
        assertEquals(180.dp, cupertinoSidebarWidth(600))
        assertEquals(216f, cupertinoSidebarWidth(800).value, 0.01f)
    }

    @Test fun wideLandscapeRailDoesNotStretchAcrossArtwork() {
        assertEquals(272.dp, cupertinoSidebarWidth(1200))
        assertEquals(272.dp, cupertinoSidebarWidth(1440))
    }

    @Test fun CupertinoKeepsSearchReachableOnScroll() {
        assertFalse(shouldMinimizeImmersiveChrome(requested = true, cupertino = true))
        assertTrue(shouldMinimizeImmersiveChrome(requested = true, cupertino = false))
        assertFalse(shouldMinimizeImmersiveChrome(requested = false, cupertino = false))
    }
}
