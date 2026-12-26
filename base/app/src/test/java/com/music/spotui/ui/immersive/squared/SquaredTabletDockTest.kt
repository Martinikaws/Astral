/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.immersive.squared

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SquaredTabletDockTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "w800dp-h1200dp-port-xhdpi")
    fun portraitDockSharesOneRow() = verifySplitDock()

    @Test
    @Config(qualifiers = "w1200dp-h800dp-land-xhdpi")
    fun landscapeDockSharesOneRow() = verifySplitDock()

    @Test
    @Config(qualifiers = "w800dp-h1200dp-port-xhdpi")
    fun rightToLeftDockMirrorsPanesAndRespectsNavigationInset() =
        verifySplitDock(LayoutDirection.Rtl)

    @Test
    @Config(qualifiers = "w800dp-h1200dp-port-xhdpi")
    fun emptyDockCentersTheSameWidthOfTabs() {
        setDockContent(hasPlayer = false)

        val dock = rule.onNodeWithTag("dock").getUnclippedBoundsInRoot()
        val tabs = rule.onNodeWithTag("tabs").getUnclippedBoundsInRoot()
        rule.onNodeWithTag("player").assertDoesNotExist()

        val available = dock.right - dock.left - 32.dp - 8.dp
        assertEquals((available * 0.4f).value, (tabs.right - tabs.left).value, 1f)
        assertEquals(((dock.left + dock.right) / 2).value, ((tabs.left + tabs.right) / 2).value, 1f)
        assertEquals(32.dp, dock.bottom - tabs.bottom)
        assertClearanceMatchesDock(dock, hasPlayer = false)
    }

    @Test
    @Config(qualifiers = "w600dp-h1000dp-port-xhdpi")
    fun narrowDockKeepsTheCenteredStack() {
        setDockContent()

        val dock = rule.onNodeWithTag("dock").getUnclippedBoundsInRoot()
        val player = rule.onNodeWithTag("player").getUnclippedBoundsInRoot()
        val tabs = rule.onNodeWithTag("tabs").getUnclippedBoundsInRoot()

        assertEquals(320.dp, tabs.right - tabs.left)
        assertEquals(16.dp, player.left - dock.left)
        assertEquals(16.dp, dock.right - player.right)
        assertEquals((dock.left + dock.right) / 2, (tabs.left + tabs.right) / 2)
        assertEquals(8.dp, tabs.top - player.bottom)
        assertEquals(32.dp, dock.bottom - tabs.bottom)
        assertClearanceMatchesDock(dock)
    }

    @Test
    @Config(qualifiers = "w1440dp-h900dp-land-xhdpi")
    fun wideDockStaysInsidePlaylistColumnAndKeepsClearance() {
        setDockContent()
        val dock = rule.onNodeWithTag("dock").getUnclippedBoundsInRoot()
        val tabs = rule.onNodeWithTag("tabs").getUnclippedBoundsInRoot()
        val player = rule.onNodeWithTag("player").getUnclippedBoundsInRoot()
        val inset = (dock.right - dock.left - SquaredTabletContentMaxWidth) / 2 + 16.dp
        assertEquals(inset.value, (tabs.left - dock.left).value, 1f)
        assertEquals(inset.value, (dock.right - player.right).value, 1f)
        assertClearanceMatchesDock(dock)
    }

    private fun verifySplitDock(direction: LayoutDirection = LayoutDirection.Ltr) {
        val startInset = if (direction == LayoutDirection.Rtl) 24.dp else 0.dp
        setDockContent(direction = direction, navigationPadding = PaddingValues(start = startInset, bottom = 24.dp))

        val dock = rule.onNodeWithTag("dock").getUnclippedBoundsInRoot()
        val player = rule.onNodeWithTag("player").getUnclippedBoundsInRoot()
        val tabs = rule.onNodeWithTag("tabs").getUnclippedBoundsInRoot()

        val available = dock.right - dock.left - 32.dp - 8.dp - startInset
        assertEquals((available * 0.4f).value, (tabs.right - tabs.left).value, 1f)
        assertEquals((available * 0.6f).value, (player.right - player.left).value, 1f)
        assertEquals(((tabs.top + tabs.bottom) / 2).value, ((player.top + player.bottom) / 2).value, 1f)
        assertEquals(64.dp + 32.dp, dock.bottom - dock.top)
        assertEquals(32.dp, dock.bottom - player.bottom)
        assertClearanceMatchesDock(dock, direction = direction, startInset = startInset)
        if (direction == LayoutDirection.Ltr) {
            assertEquals(16.dp, tabs.left - dock.left)
            assertEquals(16.dp, dock.right - player.right)
            assertEquals(8.dp, player.left - tabs.right)
        } else {
            assertEquals(16.dp + startInset, dock.right - tabs.right)
            assertEquals(16.dp, player.left - dock.left)
            assertEquals(8.dp, tabs.left - player.right)
        }
    }

    private fun assertClearanceMatchesDock(
        dock: DpRect,
        hasPlayer: Boolean = true,
        direction: LayoutDirection = LayoutDirection.Ltr,
        startInset: Dp = 0.dp,
    ) {
        val clearance = with(rule.density) {
            tabletDockClearance(
                windowWidthPx = (dock.right - dock.left).roundToPx(),
                layoutDirection = direction,
                navigationPadding = PaddingValues(start = startInset, bottom = 24.dp),
                tabsHeight = 61.dp,
                hasPlayer = hasPlayer,
            )
        }
        assertEquals((dock.bottom - dock.top + 16.dp).value, clearance.value, 0.01f)
    }

    private fun setDockContent(
        hasPlayer: Boolean = true,
        direction: LayoutDirection = LayoutDirection.Ltr,
        navigationPadding: PaddingValues = PaddingValues(bottom = 24.dp),
    ) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                SquaredTabletDock(
                    navigationPadding = navigationPadding,
                    player = if (hasPlayer) {
                        { Box(it.height(64.dp).testTag("player")) }
                    } else null,
                    tabs = { Box(it.height(61.dp).testTag("tabs")) },
                    modifier = Modifier.testTag("dock"),
                )
            }
        }
    }
}
