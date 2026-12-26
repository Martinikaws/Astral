package com.music.spotui.ui.viewmodel

import com.music.spotui.data.entity.PlaybackSource
import com.music.spotui.data.entity.SourceDecision
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchSourceGateTest {
    @Test fun rejectedResultOnlyRequestsTheSourceNotice() {
        var title = "Previous song"
        var queue = listOf(title, "Next song")
        var playing = false
        var radioFetches = 0
        var transportStarts = 0
        var notices = 0
        val key = "spotify:track:3n3Ppam7vgaVa1iaRUc9Lp"
        val decision = PlaybackSource.YOUTUBE_MUSIC.decisionForRequest(key)
        dispatchSearchResult(
            decision = decision,
            request = {
                if (decision == SourceDecision.EXISTING_PLAYBACK) transportStarts++ else notices++
            },
            startRadio = { radioFetches++; queue = listOf("Rejected result") },
            updateNowPlaying = { title = "Rejected result"; playing = true },
        )
        assertEquals(1, notices)
        assertEquals(0, radioFetches)
        assertEquals(0, transportStarts)
        assertEquals("Previous song", title)
        assertEquals(listOf("Previous song", "Next song"), queue)
        assertEquals(false, playing)
    }

    @Test fun acceptedResultKeepsRadioThenTransportThenOptimisticUpdate() {
        val actions = mutableListOf<String>()
        dispatchSearchResult(
            decision = SourceDecision.EXISTING_PLAYBACK,
            request = { actions += "transport" },
            startRadio = { actions += "radio" },
            updateNowPlaying = { actions += "now playing" },
        )
        assertEquals(listOf("radio", "transport", "now playing"), actions)
    }
}