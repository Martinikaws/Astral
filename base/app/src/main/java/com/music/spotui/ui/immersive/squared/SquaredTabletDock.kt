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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.spotui.ui.immersive.squared.player.tabletMiniPlayerHeightPx

/** Tablet dock clearance, including system navigation and room to scroll past the dock. */
internal val LocalSquaredTabletClearance = compositionLocalOf<Dp?> { null }

private val DockGap = 8.dp
private val DockMargin = 16.dp
// Allow 80 dp per destination, including room for localized labels and the tab pill's padding.
private val MinSplitTabsWidth = 240.dp
internal val StackedTabletPlayerMaxWidth = 640.dp
internal val SquaredTabletContentMaxWidth = 1200.dp

private fun splitTabsWidth(availableWidth: Dp): Dp = (availableWidth - DockGap) * 0.4f

internal fun Density.tabletDockClearance(
    windowWidthPx: Int,
    layoutDirection: LayoutDirection,
    navigationPadding: PaddingValues,
    tabsHeight: Dp,
    hasPlayer: Boolean,
): Dp {
    // Match the dock's padding rounding so both use the same split cutoff.
    val availableWidth = (windowWidthPx.coerceAtMost(SquaredTabletContentMaxWidth.roundToPx()) - 2 * DockMargin.roundToPx() -
        navigationPadding.calculateLeftPadding(layoutDirection).roundToPx() -
        navigationPadding.calculateRightPadding(layoutDirection).roundToPx()).coerceAtLeast(0).toDp()
    val tabsHeightPx = tabsHeight.roundToPx()
    val playerHeightPx = tabletMiniPlayerHeightPx()
    val contentHeightPx = when {
        !hasPlayer -> tabsHeightPx
        splitTabsWidth(availableWidth) >= MinSplitTabsWidth -> maxOf(tabsHeightPx, playerHeightPx)
        else -> tabsHeightPx + DockGap.roundToPx() + playerHeightPx
    }
    val bottomPaddingPx = navigationPadding.calculateBottomPadding().roundToPx() + DockGap.roundToPx()
    return (contentHeightPx + bottomPaddingPx).toDp() + 16.dp
}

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
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = SquaredTabletContentMaxWidth)
            .fillMaxWidth()
            .padding(navigationPadding)
            .padding(start = DockMargin, end = DockMargin, bottom = DockGap),
    ) {
        val tabsWidth = splitTabsWidth(maxWidth)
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
                player?.invoke(Modifier.widthIn(max = StackedTabletPlayerMaxWidth).fillMaxWidth())
                tabs(Modifier.widthIn(max = 320.dp).fillMaxWidth())
            }
        }
    }
}
