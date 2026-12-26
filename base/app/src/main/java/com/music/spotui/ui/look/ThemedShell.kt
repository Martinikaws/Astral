package com.music.spotui.ui.look

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import com.music.spotui.data.preferences.Look
import com.music.spotui.data.preferences.ThemePart
import com.music.spotui.data.preferences.ThemeParts
import com.music.spotui.ui.components.MiniPlayer
import com.music.spotui.ui.immersive.player.ImmersiveMiniPlayer
import com.music.spotui.ui.immersive.player.ImmersivePlayerOverlay
import com.music.spotui.ui.immersive.revera.ReveraMiniPlayer
import com.music.spotui.ui.immersive.squared.SquaredMiniPlayerBar
import com.music.spotui.ui.immersive.squared.SquaredShell
import com.music.spotui.ui.navigation.PlayerOverlay

/** Draws [content] in the look of [part]: what it asks [LocalLook] is answered for that part. */
@Composable
internal fun ProvidePartLook(part: ThemePart, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLook provides ThemeParts.look(part), content = content)
}

/**
 * The mini player of the look chosen for it, in the bar of any look. Squared's bar draws Squared's
 * itself (it folds with the bar); this is that mini player in another bar.
 */
@Composable
internal fun ThemedMiniPlayer(navController: NavController, modifier: Modifier = Modifier) {
    val look = ThemeParts.look(ThemePart.MINI_PLAYER)
    ProvidePartLook(ThemePart.MINI_PLAYER) {
        when {
            look == Look.REVERA -> ReveraMiniPlayer(modifier)
            look == Look.SQUARED -> SquaredMiniPlayerBar(navController, modifier)
            look.isImmersive() -> ImmersiveMiniPlayer(modifier)
            else -> Box(modifier) { MiniPlayer() }
        }
    }
}

/** The full player of the look chosen for it, over the pages and the bars. */
@Composable
internal fun ThemedPlayerOverlay(navController: NavController) {
    val look = ThemeParts.look(ThemePart.PLAYER)
    ProvidePartLook(ThemePart.PLAYER) {
        when {
            // Squared's own bar brings its player along.
            look == Look.SQUARED -> if (ThemeParts.look(ThemePart.TAB_BAR) != Look.SQUARED) SquaredShell(navController, bar = false) {}
            look.isImmersive() -> ImmersivePlayerOverlay(navController)
            else -> PlayerOverlay(navController)
        }
    }
}
