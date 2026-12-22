package com.music.spotui.ui.immersive.squared

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import com.music.spotui.ui.immersive.squared.player.LocalMixPulse
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.printToString
import app.myspoti.engine.R
import com.music.spotui.data.entity.ContextPageModel
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.ui.immersive.squared.model.SquaredDetailKind
import com.music.spotui.ui.immersive.squared.screens.SquaredCollectionScreen
import com.music.spotui.ui.immersive.squared.screens.TrackSort
import com.music.spotui.ui.immersive.squared.screens.squaredView
import com.music.spotui.ui.immersive.squared.screens.toCollectionState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h1000dp-port-xhdpi")
class SquaredPlaylistOrderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun recentlyAddedPlayAndRowClicksHandOffTheVisibleSequence() {
        val rows = "CEBAD".map { id ->
            SongsModel(id.code, "Track $id", "", "Artist", "", "spotify:track:$id", id.toString(),
                addedAt = "2026-12-0${5 - (id - 'A')}", rowUid = "row$id")
        }
        val page = ContextPageModel("spotify:playlist:test", "playlist", "Fixture", "", tracks = rows)
        val state = page.toCollectionState(SquaredDetailKind.PLAYLIST, saved = true, mine = false)
        val starts = mutableListOf<List<String>>()
        rule.setContent {
            CompositionLocalProvider(LocalMixPulse provides null) {
                SquaredCollectionScreen(
                    state = state, contentPadding = PaddingValues(), nowPlayingUri = null,
                    storedSort = TrackSort.ORIGINAL.name, mix = true,
                    onPlayInOrder = { list, order -> starts += page.squaredView(list, order).start(0).expected },
                    onPlay = { list, index, order -> starts += page.squaredView(list, order).start(index).expected },
                    onBack = {}, onEnqueue = {}, onTrackMenu = {}, onShuffle = { _, _ -> },
                )
            }
        }
        val play = rule.onNodeWithText(rule.activity.getString(R.string.squared_play))
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.squared_sort))
            .performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText(rule.activity.getString(R.string.squared_recently_added)).performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(600)
        rule.runOnIdle { assertEquals("Sort selection must not start playback", emptyList<List<String>>(), starts) }
        play.performScrollTo()
        play.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(play.printToString(), 1, starts.size)
        rule.onNodeWithText("Track B").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Track E").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        rule.runOnIdle {
            assertEquals(listOf("ABCDE", "BCDE", "E").map { order -> order.map { "spotify:track:$it" } }, starts)
        }
    }
}
