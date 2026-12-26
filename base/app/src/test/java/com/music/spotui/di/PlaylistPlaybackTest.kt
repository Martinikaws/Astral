package com.music.spotui.di

import app.myspoti.api.ItemKind
import app.myspoti.api.NowPlaying
import app.myspoti.api.PlayerRestrictions
import app.myspoti.api.PlayerState
import app.myspoti.api.Queue
import app.myspoti.api.Repeat
import com.music.spotui.data.entity.ContextPageModel
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.ui.screens.TrackOrder
import com.music.spotui.ui.screens.TrackSort
import com.music.spotui.ui.screens.playlistView
import com.music.spotui.ui.immersive.squared.model.SquaredDetailKind
import com.music.spotui.ui.immersive.squared.screens.SquaredTrackOrder
import com.music.spotui.ui.immersive.squared.screens.TrackSort as SquaredSort
import com.music.spotui.ui.immersive.squared.screens.squaredView
import com.music.spotui.ui.immersive.squared.screens.toCollectionState
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class PlaylistPlaybackTest {
    private fun song(id: String, date: Int, row: String = id) =
        SongsModel(id.hashCode(), id, "", "", "", "spotify:track:$id", id, addedAt = "2026-12-0$date", rowUid = row)

    private val saved = listOf(song("C", 3), song("E", 1), song("B", 4), song("A", 5), song("D", 2))
    private val page = ContextPageModel("spotify:playlist:test", "playlist", "Test", "", tracks = saved)
    private val added = TrackOrder(TrackSort.ADDED)
    private val view = playlistView(page, added.apply(saved), added, "")
    private fun uris(names: String) = names.map { "spotify:track:$it" }

    @Test fun squaredRecentlyAddedUsesItsRenderedRowsForBothPlayAndTaps() {
        val state = page.toCollectionState(SquaredDetailKind.PLAYLIST, saved = true, mine = false)
        val order = SquaredTrackOrder(SquaredSort.ADDED, reversed = false, query = "")
        val visible = order.apply(state.tracks)
        val squared = page.squaredView(visible, order)
        assertEquals(uris("ABCDE"), visible.map { it.uri })
        assertEquals(uris("ABCDE"), squared.start(0).order)
        assertEquals(uris("BCDE"), squared.start(1).expected)
        assertEquals(uris("E"), squared.start(4).expected)
        assertEquals(view.identity, squared.identity)
        val reverse = order.copy(reversed = true)
        assertEquals(uris("EDCBA"), page.squaredView(reverse.apply(state.tracks), reverse).start(0).order)
    }

    @Test fun squaredCachedDuplicatesWithoutRowIdsSurviveFilterAndPageCompletion() {
        val a = song("A", 1, "")
        val b = song("A", 5, "")
        val cached = page.copy(tracks = listOf(a, song("B", 3), b), complete = false)
        val state = cached.toCollectionState(SquaredDetailKind.PLAYLIST, saved = true, mine = false)
        val order = SquaredTrackOrder(SquaredSort.ADDED, reversed = false, query = "A")
        val view = cached.squaredView(order.apply(state.tracks), order)
        assertSame(b, view.start(0).song)
        assertSame(a, view.start(1).song)
        assertEquals(1, view.start(1).index)
        val third = song("A", 2)
        assertEquals(listOf(b, third, a), view.rebuild(cached.tracks + third))
    }

    @Test fun regularShuffleKeepsTheSelectedDuplicateAndEveryOccurrence() {
        val a = song("A", 1, "A1")
        val b = song("A", 3, "A2")
        val tracks = listOf(a, song("B", 2), b, song("C", 4))
        val pick = playlistView(page.copy(tracks = tracks), tracks, TrackOrder(), "").start(2)
        val desired = NextShuffle().choose(true)
        val shuffled = desired.prepare(pick) { it.reversed() }
        assertSame(b, shuffled.song)
        assertEquals(2, shuffled.at)
        assertEquals(0, shuffled.index)
        assertEquals(uris("ACBA"), shuffled.order)
        assertEquals(true, shuffled.customShuffle?.enabled)
        val plain = desired.choose(false).prepare(pick) { error("Off must not shuffle") }
        assertSame(b, plain.song)
        assertEquals(2, plain.index)
        assertEquals(uris("ABAC"), plain.order)
        assertEquals(uris("AC"), plain.expected)
        assertSame(pick, NextShuffle().prepare(pick))
    }

    @Test fun anUndispatchedRegularShuffleNeverConfirmsFromExistingQueue() = runTest {
        val pick = NextShuffle().choose(true).prepare(view.start(0)) { it }
        val state = MutableStateFlow<PlayerState?>(state('A'))
        val existing = MutableStateFlow<Queue?>(queue("ABCDE"))
        assertFalse(pick.mayObserve(dispatched = false, returned = false))
        assertFalse(pick.mayObserve(dispatched = true, returned = false))
        assertTrue(pick.mayObserve(dispatched = true, returned = true))
        assertTrue(view.start(0).mayObserve(dispatched = true, returned = false))
        val result = pick.observe(state, existing, null, 0, 10, requestDispatched = pick.mayObserve(true, false)) {
            error("An undispatched start must not read the queue")
        }
        assertEquals(OrderResponse.UNKNOWN, result.result)
        assertFalse(result.leadingVerified)
    }

    @Test fun enteringSmartInvalidatesOldRegularConfirmationWithoutDroppingChoice() {
        val desired = NextShuffle().choose(true)
        val old = desired.prepare(view.start(0)) { it }.customShuffle!!
        val afterSmart = desired.invalidateConfirmation()
        assertFalse(afterSmart.accepts(old))
        assertTrue(afterSmart.accepts(afterSmart.prepare(view.start(0)) { it }.customShuffle!!))
        assertEquals(true, afterSmart.desired)
    }

    @Test fun restoringPlainOrderRequiresTheSameConfirmedDeal() {
        val deal = ConfirmedCustomShuffle(page.uri, uris("ACB"), null)
        assertNull(deal.plainOrderFor(page.uri, uris("ACB")))
        assertEquals(uris("ABC"), deal.plainOrderFor(page.uri, uris("ABC")))
        assertEquals(uris("ACB"), deal.plainOrderFor("spotify:playlist:another", uris("ACB")))
    }

    @Test fun aRefusalRetainsOnlyTheSamePreviouslyPublishedOccurrence() {
        val head = item('A').copy(uid = "a#2")
        val providerState = state('A').copy(item = head)
        val prior = queue("ABC").copy(current = head)
        assertTrue(sameOwnedQueue(page.uri, providerState, prior, prior))
        assertFalse(sameOwnedQueue(page.uri, providerState, prior, prior.copy()))
        assertFalse(sameOwnedQueue(page.uri, providerState.copy(item = head.copy(uid = "a#1")), prior, prior))
        assertFalse(sameOwnedQueue(page.uri, providerState.copy(item = head.copy(uid = null)), prior, prior))
        assertFalse(sameOwnedQueue(page.uri, providerState.copy(contextUri = "spotify:playlist:another"), prior, prior))
    }

    @Test fun rapidLaterToggleCannotChangeAnAlreadyCapturedExplicitStart() {
        val captured = NextShuffle().choose(true)
        val next = captured.choose(false)
        val pick = view.start(1)
        assertEquals(uris("BEDCA"), captured.prepare(pick) { it.reversed() }.order)
        assertEquals(uris("ABCDE"), next.prepare(pick) { error("Off must not shuffle") }.order)
    }

    @Test fun incompleteFallbackKeepsProviderDefaultInsteadOfSendingATruncatedPage() {
        val partial = page.copy(tracks = saved.take(2), complete = false)
        val natural = playlistView(partial, partial.tracks, TrackOrder(), "").start(0)
        assertNull(natural.order)
        assertSame(natural, NextShuffle().choose(false).prepare(natural) { error("Off must not shuffle") })
        assertSame(natural, NextShuffle().choose(true).prepare(natural) { error("Incomplete must not shuffle") })
    }

    @Test fun exactExternalTrackLinkUsesOnlyThePickedSpotifyId() {
        val id = "3n3Ppam7vgaVa1iaRUc9Lp"
        assertEquals("https://open.spotify.com/track/$id", spotifyTrackLink(id))
        assertNull(spotifyTrackLink("$id?si=bad"))
        assertNull(spotifyTrackLink(""))
    }

    @Test fun partialPageCompletionReanchorsThePickWithoutWrapping() {
        val partial = page.copy(tracks = saved.filter { it.title == "B" }, complete = false)
        val view = playlistView(partial, partial.tracks, added, "")
        val full = view.completed(page.copy(tracks = saved.map { it.copy() }), 0)!!
        assertEquals(1, full.index)
        assertEquals(uris("BCDE"), full.expected)
        assertNull(view.completed(page.copy(uri = "other"), 0))
        assertNull(view.completed(page.copy(tracks = saved.filterNot { it.title == "B" }), 0))
    }

    @Test fun lateReverseNeedsBothFreshPushAndIndependentRead() = runTest {
        val pick = view.start(4)
        val states = MutableStateFlow<PlayerState?>(state('E'))
        val queues = MutableStateFlow<Queue?>(queue("E"))
        var reads = 0
        val lone = pick.observe(states, queues, queues.value, 10, 50) { reads++; queue("EDCBA") }
        assertEquals(1, reads)
        assertEquals(OrderResponse.UNKNOWN, lone.result)
        assertEquals(queue("EDCBA"), lone.queue)
        launch { delay(5); queues.value = queue("EDCBA") }
        val confirmed = pick.observe(states, queues, queues.value, 10, 50) { reads++; queue("EDCBA") }
        assertEquals(2, reads)
        assertEquals(OrderResponse.DIFFERENT, confirmed.result)
    }

    @Test fun transientWrongOrderDoesNotOverrideAFreshMatch() = runTest {
        val pick = view.start(1)
        val states = MutableStateFlow<PlayerState?>(state('B'))
        val queues = MutableStateFlow<Queue?>(queue("A"))
        launch {
            delay(15)
            queues.value = queue("BCED")
            delay(10)
            queues.value = queue("BCDE")
        }
        val observed = pick.observe(states, queues, queues.value, 10, 50) { error("match did not settle") }
        assertEquals(OrderResponse.MATCH, observed.result)
        assertEquals(queue("BCDE"), observed.queue)
    }

    @Test fun freshReadMatchOverridesAnUncorroboratedWrongPush() = runTest {
        val pick = view.start(1)
        val states = MutableStateFlow<PlayerState?>(state('B'))
        val queues = MutableStateFlow<Queue?>(queue("A"))
        launch { delay(15); queues.value = queue("BCED") }
        val observed = pick.observe(states, queues, queues.value, 10, 50) { queue("BCDE") }
        assertEquals(OrderResponse.MATCH, observed.result)
        assertEquals(queue("BCDE"), observed.queue)
    }

    @Test fun contradictoryOrUnavailableIndependentReadCannotConfirmWrongOrder() = runTest {
        val pick = view.start(1)
        val states = MutableStateFlow<PlayerState?>(state('B'))
        val queues = MutableStateFlow<Queue?>(queue("A"))
        launch { delay(15); queues.value = queue("BCED") }
        val conflicting = pick.observe(states, queues, queues.value, 10, 50) { queue("BDCE") }
        assertEquals(OrderResponse.UNKNOWN, conflicting.result)
        assertNull(conflicting.detail)
        assertEquals(queue("BDCE"), conflicting.queue)
        val unavailable = pick.observe(states, queues, queue("A"), 10, 50) { null }
        assertEquals(OrderResponse.UNKNOWN, unavailable.result)
        assertEquals(queue("BCED"), unavailable.queue)
    }

    @Test fun equalTitleDifferentIdTailIsNonblockingAndUsesProjectedRowOffset() = runTest {
        val rows = listOf(song("A", 5), song("B", 4), song("X", 3).copy(playable = false),
            song("C", 2), song("D", 1).copy(title = "Daylight"))
        val pick = playlistView(page, rows, added, "").start(1)
        val reported = queue("BCZ").copy(nextUp = listOf(item('C'), item('Z').copy(name = "Daylight")))
        val states = MutableStateFlow<PlayerState?>(state('B'))
        val queues = MutableStateFlow<Queue?>(queue("A"))
        launch { delay(15); queues.value = reported }
        val observed = pick.observe(states, queues, queues.value, 10, 50) { reported.copy() }
        assertEquals(OrderResponse.DIFFERENT, observed.result)
        assertEquals(OrderMismatchDetail(3, "Daylight", "Daylight", false), observed.detail)
        val detail = requireNotNull(observed.detail)
        assertTrue(detail.sameTitle)
    }

    @Test fun corroboratedHeadAndImmediateNextHaveActionableDetail() = runTest {
        val pick = view.start(1)
        suspend fun mismatch(head: Char, reported: Queue): OrderObservation {
            val states = MutableStateFlow<PlayerState?>(state(head))
            val queues = MutableStateFlow<Queue?>(queue("E"))
            launch { delay(15); queues.value = reported }
            return pick.observe(states, queues, queues.value, 10, 50) { reported.copy() }
        }
        val head = mismatch('A', queue("ACDE"))
        val next = mismatch('B', queue("BADE"))
        assertEquals(OrderMismatchDetail(1, "B", "A", false), head.detail)
        assertEquals(OrderMismatchDetail(2, "C", "A", false), next.detail)
        assertFalse(head.detail!!.isTail)
        assertFalse(next.detail!!.isTail)
    }


    @Test fun shortFreshProviderPrefixCanMakeUncertaintyNonblockingAfterRowTap() = runTest {
        val pick = view.start(1)
        val states = MutableStateFlow<PlayerState?>(state('B').copy(next = item('C')))
        val before = queue("ABCDE")
        val queues = MutableStateFlow<Queue?>(before)
        launch { delay(15); queues.value = queue("BC") }
        val observed = pick.observe(states, queues, before, 10, 50) { null }
        assertEquals(1, pick.index)
        assertEquals(OrderResponse.UNKNOWN, observed.result)
        assertEquals(queue("BC"), observed.queue)
        assertTrue(observed.leadingVerified)
    }

    @Test fun uncertaintyStaysActionableWithoutFreshCoherentHeadAndNext() = runTest {
        val pick = view.start(1)
        val baseline = queue("BC")
        suspend fun check(state: PlayerState, actual: Queue?, dispatched: Boolean = true): OrderObservation =
            pick.observe(
                MutableStateFlow(state), MutableStateFlow(baseline), baseline, 10, 50,
                requestDispatched = dispatched,
            ) { actual }
        val leading = state('B').copy(next = item('C'))
        val cases = listOf(
            check(leading, null),
            check(leading, baseline), // Same pre-command object, even though its URIs match.
            check(leading, baseline.copy(), dispatched = false),
            check(leading, queue("B")),
            check(leading, queue("BD")),
            check(leading, queue("AC")),
            check(leading.copy(next = item('D')), baseline.copy()),
            check(leading.copy(isPaused = true), baseline.copy()),
            check(leading.copy(item = item('B').copy(uid = "new")),
                baseline.copy(current = item('B').copy(uid = "old"))),
        )
        cases.forEach {
            assertEquals(OrderResponse.UNKNOWN, it.result)
            assertFalse(it.leadingVerified)
        }
    }

    @Test fun singleRequestedTrackCanUseFreshHeadButNotUnexplainedTail() = runTest {
        val pick = view.start(4)
        val states = MutableStateFlow<PlayerState?>(state('E').copy(contextUri = null))
        val baseline = queue("A")
        suspend fun check(reported: Queue): OrderObservation =
            pick.observe(states, MutableStateFlow(baseline), baseline, 10, 50) { reported }
        val ended = check(queue("E"))
        val autoplay = check(queue("E").copy(nextUp = listOf(item('Z', "autoplay"))))
        val unexpected = check(queue("EZ"))
        listOf(ended, autoplay, unexpected).forEach { assertEquals(OrderResponse.UNKNOWN, it.result) }
        assertTrue(ended.leadingVerified)
        assertTrue(autoplay.leadingVerified)
        assertFalse(unexpected.leadingVerified)
    }


    @Test fun changingOccurrenceDuringReadCannotConfirmAnOldMismatch() = runTest {
        val pick = view.start(1)
        val states = MutableStateFlow<PlayerState?>(state('B'))
        val queues = MutableStateFlow<Queue?>(queue("A"))
        launch { delay(15); queues.value = queue("BCED") }
        val observed = pick.observe(states, queues, queues.value, 10, 50) {
            states.value = state('B').copy(item = item('B').copy(uid = "new"))
            queue("BCED")
        }
        assertEquals(OrderResponse.UNKNOWN, observed.result)
    }


    @Test fun partialQueueCanGrowAndReplacedPicksCannotPublish() = runTest {
        val pick = view.start(1)
        val states = MutableStateFlow<PlayerState?>(state('B'))
        val queues = MutableStateFlow<Queue?>(queue("A"))
        launch { delay(5); queues.value = queue("B"); delay(25); queues.value = queue("BCDE") }
        val observed = pick.observe(states, queues, queues.value, 10, 50) { error("already updated") }
        assertEquals(OrderResponse.MATCH, observed.result)
        val stale = launch {
            pick.observe(states, queues, queues.value, 10, 50) { error("superseded") }
            fail("cancelled pick published")
        }
        delay(15)
        stale.cancel()
    }

    @Test fun playAndTapsUseTheDisplayedDirectionAndOccurrence() {
        assertEquals(uris("ABCDE"), view.start(0).order)
        assertEquals(uris("BCDE"), view.start(1).expected)
        assertEquals(uris("E"), view.start(4).expected)
        val reverse = added.copy(reversed = true)
        val other = playlistView(page, reverse.apply(saved), reverse, "")
        assertEquals(uris("EDCBA"), other.start(0).order)
        assertEquals(uris("DCBA"), other.start(1).expected)
        assertEquals(listOf("C", "E", "B", "A", "D"), saved.map { it.title })
    }

    @Test fun resumeRequiresContextSortDirectionAndRowsEvenWhenTheFirstSongMatches() {
        assertTrue(view.canResume(page.uri, view.identity))
        assertFalse(view.canResume("spotify:playlist:other", view.identity))
        assertFalse(view.canResume(page.uri, null))
        assertFalse(playlistView(page, view.rows, TrackOrder(TrackSort.TITLE), "").canResume(page.uri, view.identity))
        assertFalse(playlistView(page, view.rows, added.copy(reversed = true), "").canResume(page.uri, view.identity))
        assertFalse(playlistView(page, view.rows.dropLast(1), added, "").canResume(page.uri, view.identity))
    }

    @Test fun onlyOriginalUnfilteredOrderCanUseTheSavedMixContext() {
        val original = playlistView(page, saved, TrackOrder(), "")
        assertTrue(original.asContext)
        assertNull(original.start(2).order)
        assertFalse(view.asContext)
        assertFalse(playlistView(page, saved.take(2), TrackOrder(), "query").asContext)
        assertFalse(playlistView(page, saved.reversed(), TrackOrder(reversed = true), "").asContext)
    }

    @Test fun duplicateRowsAndUnplayableGapsKeepTheProjectedIndex() {
        val rows = listOf(song("A", 5, "1"), song("X", 4).copy(playable = false),
            song("B", 3), song("A", 2, "2"), song("C", 1))
        val pick = playlistView(page, rows, added, "").start(3)
        assertEquals(uris("ABAC"), pick.order)
        assertEquals(2, pick.index)
        assertEquals(uris("AC"), pick.expected)
        assertEquals("2", pick.song.rowUid)
    }

    @Test fun cachedPlaylistNeverDeduplicatesOrFallsBackToAStaleHead() {
        val rows = listOf(song("A", 5, "1"), song("B", 4), song("A", 3, "2"), song("C", 2), song("C", 1, "3"))
        val pick = playlistView(page, rows, added, "").start(2)
        assertEquals(listOf("2", "C", "3"), pick.cacheRows(false, false) { true }?.map { it.rowUid })
        assertNull(pick.cacheRows(false, false) { it == "A" })
        assertNull(playlistView(page.copy(complete = false), rows, added, "").start(4).cacheRows(false, false) { true })
        assertEquals(listOf("2"), pick.cacheRows(true, false) { it == "A" }?.map { it.rowUid })
    }

    private fun item(id: Char, provider: String = "context") =
        NowPlaying(ItemKind.TRACK, "spotify:track:$id", null, id.toString(), emptyList(), null, null, 200000, provider = provider)
    private fun state(id: Char) = PlayerState(item(id), page.uri, isPaused = false, isBuffering = false,
        positionMs = 0, timestampMs = 10, speed = 1.0, shuffle = false, repeat = Repeat.OFF, restrictions = PlayerRestrictions())
    private fun queue(ids: String) = Queue(item(ids.first()), emptyList(), ids.drop(1).map { item(it) })

    @Test fun acknowledgementChecksActualNextRowsEvenWhenTheCurrentTrackMatches() {
        val pick = view.start(1)
        assertEquals(OrderResponse.MATCH, pick.response(state('B'), queue("BCDE")))
        assertEquals(OrderResponse.DIFFERENT, pick.response(state('B'), queue("BA")))
        assertEquals(OrderResponse.DIFFERENT, pick.response(state('B'), queue("BCED")))
        assertEquals(OrderResponse.UNKNOWN, pick.response(state('B').copy(shuffle = true), queue("BCDE")))
        assertEquals(OrderResponse.UNKNOWN, pick.response(state('B').copy(contextUri = null), queue("BCDE")))
        assertEquals(OrderResponse.UNKNOWN, pick.response(state('B').copy(contextUri = "spotify:playlist:other"), queue("BCDE")))
        assertEquals(OrderResponse.DIFFERENT, pick.response(state('B').copy(shuffle = true, contextUri = null), queue("BCED")))
        assertEquals(OrderResponse.UNKNOWN, pick.response(state('B'), queue("B")))
        assertEquals(OrderResponse.UNKNOWN, pick.response(state('B').copy(next = item('C')), queue("BC")))
        assertEquals(OrderResponse.UNKNOWN, pick.response(state('B'), null))
        assertEquals(OrderResponse.UNKNOWN, pick.response(state('B'), queue("ABCDE")))
        assertEquals(OrderResponse.UNKNOWN, pick.response(state('B').copy(item = item('B').copy(uid = "1")),
            queue("BCDE").copy(current = item('B').copy(uid = "2"))))
        assertEquals(OrderResponse.DIFFERENT, pick.response(state('A'), queue("ABCDE")))
    }

    @Test fun providerOrderIgnoresExactlyTheRowsAstralDoesNotDisplay() {
        val pick = view.start(1)
        val hidden = item('X').copy(uri = "spotify:local:placeholder")
        val trackLikeAd = item('Y').copy(kind = ItemKind.AD)
        val normal = queue("BCDE")
        val reported = normal.copy(queued = listOf(hidden, trackLikeAd))
        assertEquals(normal.nextUp, (reported.queued + reported.nextUp).filter(::isVisibleSpotifyQueueRow))
        assertEquals(OrderResponse.MATCH, pick.response(state('B').copy(next = hidden), reported))
        assertEquals(OrderResponse.MATCH, pick.response(state('B').copy(next = item('C')), reported))
        assertEquals(OrderResponse.UNKNOWN, pick.response(state('B'), reported.copy(current = hidden)))
    }

    @Test fun visibleQueueProjectionPreservesTrackEpisodeAndOccurrenceIdentity() {
        val track = item('C')
        val episode = track.copy(kind = ItemKind.EPISODE, uri = "spotify:episode:C")
        val laterOccurrence = track.copy(uid = "later")
        assertEquals(listOf(track, episode, laterOccurrence),
            listOf(track, episode, laterOccurrence).filter(::isVisibleSpotifyQueueRow))
        val pick = view.start(1)
        val sameTitleDifferentUri = track.copy(uri = "spotify:track:X")
        assertEquals(OrderResponse.DIFFERENT, pick.response(state('B'), queue("BCDE").copy(
            nextUp = listOf(sameTitleDifferentUri, item('D'), item('E')),
        )))
        assertEquals(OrderResponse.DIFFERENT, pick.response(state('B'), queue("BCDE").copy(
            nextUp = listOf(episode, item('D'), item('E')),
        )))
    }


    @Test fun lastRowHasNoPlaylistTailAndAllowsExplicitRepeatOrAutoplay() {
        val pick = view.start(4)
        assertEquals(OrderResponse.MATCH, pick.response(state('E'), queue("E")))
        assertEquals(OrderResponse.DIFFERENT, pick.response(state('E'), queue("EDCBA")))
        assertEquals(OrderResponse.MATCH, pick.response(state('E').copy(repeat = Repeat.CONTEXT), queue("EABC")))
        assertEquals(OrderResponse.MATCH, pick.response(state('E'), queue("E").copy(nextUp = listOf(item('Z', "autoplay")))))
    }
}
