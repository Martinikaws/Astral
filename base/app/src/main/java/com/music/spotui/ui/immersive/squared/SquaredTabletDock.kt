/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.immersive.squared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The measured tablet dock clearance, including system navigation and room to scroll past the dock. */
internal val LocalSquaredTabletClearance = compositionLocalOf<Dp?> { null }

private val DockGap = 8.dp
// Allow 80 dp per destination, including room for localized labels and the tab pill's padding.
private val MinSplitTabsWidth = 240.dp

@Composable
internal fun SquaredTabletDock(
    navigationPadding: PaddingValues,
    player: (@Composable (Modifier) -> Unit)?,
    tabs: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(navigationPadding)
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        val tabsWidth = (maxWidth - DockGap) * 0.4f
        if (tabsWidth >= MinSplitTabsWidth) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (player == null) Arrangement.Center else Arrangement.spacedBy(DockGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs(Modifier.width(tabsWidth))
                player?.invoke(Modifier.weight(1f))
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DockGap),
            ) {
                player?.invoke(Modifier.widthIn(max = 640.dp).fillMaxWidth())
                tabs(Modifier.widthIn(max = 320.dp).fillMaxWidth())
            }
        }
    }
}
