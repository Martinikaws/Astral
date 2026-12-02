/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.immersive.squared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The measured tablet dock clearance, including system navigation and room to scroll past the dock. */
internal val LocalSquaredTabletClearance = compositionLocalOf<Dp?> { null }

/**
 * Uses the capped controls column from Sonar's tablet layout as the reference:
 * https://github.com/Martinikaws/Sonar/blob/3a67ca1527585eb17c6018b3ff5c14de924e0054/app/src/main/java/app/sonar/ui/adaptive/TabletChrome.kt
 * Astral keeps its three destinations in a separate pill below it, with no side rail.
 */
@Composable
internal fun SquaredTabletDock(
    bottomInset: Dp,
    player: (@Composable (Modifier) -> Unit)?,
    tabs: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = bottomInset + 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        player?.invoke(Modifier.widthIn(max = 640.dp).fillMaxWidth())
        tabs(Modifier.widthIn(max = 320.dp).fillMaxWidth())
    }
}
