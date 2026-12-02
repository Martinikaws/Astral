/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.immersive.squared

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
    fun portraitDock() = verifyDock()

    @Test
    @Config(qualifiers = "w1200dp-h800dp-land-xhdpi")
    fun landscapeDock() = verifyDock()

    private fun verifyDock() {
        rule.setContent {
            SquaredTabletDock(
                bottomInset = 24.dp,
                player = { Box(it.height(56.dp).testTag("player")) },
                tabs = { Box(it.height(61.dp).testTag("tabs")) },
                modifier = Modifier.testTag("dock"),
            )
        }
        val dock = rule.onNodeWithTag("dock").getUnclippedBoundsInRoot()
        val player = rule.onNodeWithTag("player").getUnclippedBoundsInRoot()
        val tabs = rule.onNodeWithTag("tabs").getUnclippedBoundsInRoot()

        assertEquals(640.dp, (player.right - player.left))
        assertEquals(320.dp, (tabs.right - tabs.left))
        assertEquals((dock.left + dock.right) / 2, (player.left + player.right) / 2)
        assertEquals((dock.left + dock.right) / 2, (tabs.left + tabs.right) / 2)
        assertEquals(8.dp, tabs.top - player.bottom)
        assertEquals(32.dp, dock.bottom - tabs.bottom)
    }
}
