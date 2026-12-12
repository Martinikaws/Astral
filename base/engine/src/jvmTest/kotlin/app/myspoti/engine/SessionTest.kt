package app.myspoti.engine

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The playback session state machine against the sequences measured in the captures: which
 * state PUTs (debug_source) and melody messages go out, in which order, and only when the
 * player reported real playback.
 */
class SessionTest {
    private fun kotlinx.serialization.json.JsonObject.str(vararg path: String): String {
        var e: kotlinx.serialization.json.JsonElement = this
        path.forEach { e = e.jsonObject[it]!! }
        return e.jsonPrimitive.content
    }

    @Test
    fun closed_connection_during_report_keeps_processing_player_events() = runTest {
        val rig = Rig(backgroundScope)
        rig.start()
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = false, seekTo = 0))
        rig.http.gates["started_playing"] = kotlinx.coroutines.CompletableDeferred<Unit>().apply {
            completeExceptionally(java.io.IOException("connection closed"))
        }
        val send = rig.player.onEvent!!
        send(PlayerEvent.Playing(0))
        send(PlayerEvent.Position(1_000))
        send(PlayerEvent.Seeked(3_000))
        runCurrent()
        assertEquals(listOf("before_track_load", "started_playing", "seek"), rig.http.debugSources())
    }

    @Test
    fun play_to_the_end_then_advance() = runTest {
        val rig = Rig(backgroundScope)
        rig.start()
        assertEquals(listOf("apresolve", "devices", "hobs"), rig.http.requests.map {
            when { "apresolve" in it.url -> "apresolve"; it.url.endsWith("/devices") -> "devices"; else -> "hobs" }
        })

        // Server push after our play command: state 2, playing, from 0.
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = false, seekTo = 0))
        assertEquals(listOf("before_track_load"), rig.http.debugSources())
        assertEquals(listOf("load ${rig.trackUriOf(2)} @0 play=true"), rig.player.calls)
        val btl = rig.http.statePuts()[0]
        assertEquals("2", btl.str("seq_num"))
        assertEquals("ChTdealer2false0", btl.str("state_ref", "state_machine_id"))
        assertEquals(rig.stateId(2), btl.str("state_ref", "state_id"))
        assertEquals("0", btl.str("sub_state", "playback_speed"))
        assertEquals(listOf(listOf("jssdk_playback_start")), rig.http.melodyTypes())

        // Nothing more is reported until the player says audio plays.
        rig.env.now += 5_000
        assertEquals(1, rig.http.statePuts().size)

        rig.player.licence!!.licence(Fixtures.bytes("licence-challenge.bin"))
        rig.engine.handlePlayerEvent(PlayerEvent.Loaded(153_889))
        rig.engine.handlePlayerEvent(PlayerEvent.Playing(0))
        rig.playFor(0, 1_000)
        assertEquals(listOf("before_track_load", "started_playing"), rig.http.debugSources())
        val started = rig.http.statePuts()[1]
        assertEquals("1", started.str("sub_state", "playback_speed"))
        assertEquals("1000", started.str("previous_position"))
        assertEquals("153889", started.str("sub_state", "duration"))
        // The answer of the first PUT is the machine the next one refers to.
        assertEquals("ChTresponse1", started.str("state_ref", "state_machine_id"))
        runCurrent()
        // Next track preloaded once playing.
        assertEquals("preload ${rig.trackUriOf(rig.advanceOf(2))}", rig.player.calls[1])

        rig.playFor(1_000, 29_500)
        assertEquals(2, rig.http.statePuts().size)
        rig.playFor(29_500, 30_000)
        assertEquals(listOf("before_track_load", "started_playing", "played_threshold_reached"), rig.http.debugSources())

        rig.playFor(30_000, 153_500)
        val resolvesBefore = rig.http.count("/storage-resolve/")
        rig.engine.handlePlayerEvent(PlayerEvent.Ended(153_889))
        assertEquals(
            listOf("before_track_load", "started_playing", "played_threshold_reached", "track_data_finalized", "before_track_load"),
            rig.http.debugSources(),
        )
        val puts = rig.http.statePuts()
        assertEquals((2..6).map { it.toString() }, puts.map { it.str("seq_num") })
        val fin = puts[3]
        assertEquals(rig.stateId(2), fin.str("state_ref", "state_id"))
        assertEquals("153889", fin.str("playback_stats", "ms_played_per_audio_format", "mp4a.40.2;128000"))
        val next = puts[4]
        assertEquals(rig.stateId(rig.advanceOf(2)), next.str("state_ref", "state_id"))
        assertEquals("false", next.str("state_ref", "paused"))
        assertEquals("0", next.str("sub_state", "position"))
        // previous_position is the last position the player reported, not the end (real1: 153699 of 153889).
        assertEquals("153500", next.str("previous_position"))
        assertEquals(fin.str("state_ref", "state_machine_id"), next.str("state_ref", "state_machine_id"))
        // Melody at the end: verification + stats in one batch (real1 order), then the next start.
        val types = rig.http.melodyTypes()
        assertTrue(types.contains(listOf("track_stream_verification", "jssdk_playback_stats")))
        assertEquals(listOf("jssdk_playback_start"), types.last())
        // 120 s of play flushed one media_playback_event_v2 timeline.
        assertTrue(types.contains(listOf("media_playback_event_v2")))
        // The preloaded file is loaded without resolving it again.
        assertEquals(resolvesBefore, rig.http.count("/storage-resolve/"))
        assertSame(rig.player.preloaded.single(), rig.player.loaded)
    }

    @Test
    fun natural_end_matches_the_firefox_end_of_track_capture() = runTest {
        // end-of-track (Firefox 159, 2026-11-10): paused session restored at 120752, resumed, played
        // to the natural end of a 150.2266 s file (the fixture seektable), then the next state.
        val rig = Rig(backgroundScope)
        rig.start()
        rig.engine.transfer()
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = true, seekTo = 120_752))
        rig.engine.resume()
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = false))
        rig.engine.handlePlayerEvent(PlayerEvent.Loaded(150_274))
        rig.engine.handlePlayerEvent(PlayerEvent.Playing(120_752))
        rig.playFor(120_752, 150_062)
        runCurrent() // Let the independent preload finish before checking report order.
        val before = rig.http.requests.size
        rig.engine.handlePlayerEvent(PlayerEvent.Ended(150_274))

        val fxFin = Fixtures.json("state-track-data-finalized-firefox.json")
        val fxNext = Fixtures.json("state-before-track-load-after-end.json")
        val fxMelody = Fixtures.json("melody-end-of-track-firefox.json")["messages"]!!.jsonArray.map { it.jsonObject }

        // Order as captured: melody verification + stats, finalized PUT, next before_track_load.
        val after = rig.http.requests.drop(before)
        assertTrue("/melody/v1/msg/batch" in after[0].url)
        assertEquals(listOf("track_stream_verification", "jssdk_playback_stats"),
            rig.http.json(after[0])["messages"]!!.jsonArray.map { it.jsonObject.str("type") })
        val fin = rig.http.json(after[1])
        val next = rig.http.json(after[2])
        assertEquals("track_data_finalized", fin.str("debug_source"))
        assertEquals("before_track_load", next.str("debug_source"))
        assertEquals(keyPaths(fxFin), keyPaths(fin))
        assertEquals(keyPaths(fxNext), keyPaths(next))

        // The capture's numbers: last reported position in the PUT, the file's duration, played time to the end.
        for (path in listOf(arrayOf("sub_state", "position"), arrayOf("previous_position"), arrayOf("sub_state", "duration"),
            arrayOf("sub_state", "playback_speed"), arrayOf("state_ref", "paused"),
            arrayOf("playback_stats", "ms_total_est"), arrayOf("playback_stats", "start_offset_ms"),
            arrayOf("playback_stats", "ms_played_per_audio_format", "mp4a.40.2;128000"))) {
            assertEquals(fxFin.str(*path), fin.str(*path), path.joinToString("."))
        }
        // Sent together: same machine as the finalized PUT, not the machine of its answer.
        assertEquals(fin.str("state_ref", "state_machine_id"), next.str("state_ref", "state_machine_id"))
        assertEquals(rig.stateId(rig.advanceOf(2)), next.str("state_ref", "state_id"))
        for (path in listOf(arrayOf("sub_state", "position"), arrayOf("sub_state", "playback_speed"), arrayOf("previous_position"), arrayOf("state_ref", "paused"))) {
            assertEquals(fxNext.str(*path), next.str(*path), path.joinToString("."))
        }

        val melody = rig.http.json(after[0])["messages"]!!.jsonArray.map { it.jsonObject }
        for ((i, keys) in listOf(
            0 to listOf("ms_played", "ms_nominal_played", "sequence_id", "playback_service"),
            1 to listOf("ms_played", "ms_file_duration", "ms_actual_duration", "ms_start_position", "ms_end_position",
                "reason_start", "reason_end", "initially_paused", "audio_format", "key_system"),
        )) {
            assertEquals(keyPaths(fxMelody[i]), keyPaths(melody[i]))
            keys.forEach { k -> assertEquals(fxMelody[i].str("message", k), melody[i].str("message", k), k) }
        }
        assertEquals(rig.stateId(rig.advanceOf(2)), melody[0].str("message", "next_playback_id"))

        // The next track's first audio flushes the timeline (+0.45 s in the capture) ...
        assertFalse(rig.http.melodyTypes().contains(listOf("media_playback_event_v2")))
        rig.engine.handlePlayerEvent(PlayerEvent.Playing(0))
        assertEquals(listOf("media_playback_event_v2"), rig.http.melodyTypes().last())
        // ... and the next report refers to the answer of before_track_load.
        rig.playFor(0, 1_000)
        val started = rig.http.statePuts().last()
        assertEquals("started_playing", started.str("debug_source"))
        assertTrue(started.str("state_ref", "state_machine_id") != next.str("state_ref", "state_machine_id"))
    }

    @Test
    fun loaded_paused_then_resumed_reports_started_playing_not_resume() = runTest {
        // The play-bodies sequence: transfer -> paused load at 60271 -> resume -> started_playing.
        val rig = Rig(backgroundScope)
        rig.start()
        rig.engine.transfer()
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = true, seekTo = 60_271))
        val btl = rig.http.statePuts().single()
        assertEquals("true", btl.str("state_ref", "paused"))
        assertEquals("60271", btl.str("sub_state", "position"))
        assertTrue(rig.http.melodyTypes().contains(listOf("jssdk_connect_command")))
        assertEquals("load ${rig.trackUriOf(2)} @60271 play=false", rig.player.calls.single())

        rig.engine.resume()
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = false))
        assertEquals("resume", rig.player.calls.last())
        rig.engine.handlePlayerEvent(PlayerEvent.Playing(60_271))
        rig.playFor(60_271, 61_337)
        assertEquals(listOf("before_track_load", "started_playing"), rig.http.debugSources())
        rig.playFor(61_337, 90_270)
        assertEquals(listOf("before_track_load", "started_playing"), rig.http.debugSources())
        rig.playFor(90_270, 90_271)
        // 30 s of audio from the start position (90514 in the capture, reported on a 200 ms tick).
        assertEquals(listOf("before_track_load", "started_playing", "played_threshold_reached"), rig.http.debugSources())
        assertEquals("90271", rig.http.statePuts().last().str("sub_state", "position"))
    }

    @Test
    fun pause_and_resume_are_reported_when_the_player_did_them() = runTest {
        val rig = playing(this)
        rig.engine.pause()
        assertTrue(rig.http.requests.last().url.contains("/player/command/from/${rig.engine.deviceId}/to/${rig.engine.deviceId}"))
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = true))
        assertEquals("pause", rig.player.calls.last())
        assertFalse(rig.http.debugSources().contains("pause")) // not before the player confirms
        rig.engine.handlePlayerEvent(PlayerEvent.Paused(10_000))
        val pause = rig.http.statePuts().last()
        assertEquals("pause", pause.str("debug_source"))
        assertEquals("true", pause.str("state_ref", "paused"))
        assertEquals("0", pause.str("sub_state", "playback_speed"))
        assertEquals("10000", pause.str("sub_state", "position"))

        // Time paused is not played time.
        rig.env.now += 60_000
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = false))
        assertEquals("resume", rig.player.calls.last())
        rig.engine.handlePlayerEvent(PlayerEvent.Playing(10_000))
        val resume = rig.http.statePuts().last()
        assertEquals("resume", resume.str("debug_source"))
        assertEquals("1", resume.str("sub_state", "playback_speed"))
        rig.playFor(10_000, 29_500)
        assertFalse(rig.http.debugSources().contains("played_threshold_reached"))
        rig.playFor(29_500, 30_000)
        assertTrue(rig.http.debugSources().contains("played_threshold_reached"))
    }

    @Test
    fun seek_reports_old_and_new_position() = runTest {
        val rig = playing(this)
        rig.engine.seekTo(121_190)
        val cmd = rig.http.json(rig.http.requests.last())["command"]!!.jsonObject
        assertEquals("seek_to", cmd.str("endpoint"))
        assertEquals("121190.0", cmd.str("value"))
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = false, seekTo = 121_190))
        assertEquals("seek 121190", rig.player.calls.last())
        rig.engine.handlePlayerEvent(PlayerEvent.Seeked(121_190))
        val seek = rig.http.statePuts().last()
        assertEquals("seek", seek.str("debug_source"))
        assertEquals("121190", seek.str("sub_state", "position"))
        assertEquals("10000", seek.str("previous_position"))
        // A jump is not listening time: still under the 30 s threshold after the seek.
        rig.playFor(121_190, 125_000)
        assertFalse(rig.http.debugSources().contains("played_threshold_reached"))
    }

    @Test
    fun previous_seeks_to_zero_past_three_seconds() = runTest {
        val rig = playing(this)
        rig.engine.previous()
        val cmd = rig.http.json(rig.http.requests.last())["command"]!!.jsonObject
        assertEquals("seek_to", cmd.str("endpoint"))
        assertEquals("0.0", cmd.str("value"))
    }

    @Test
    fun skip_to_the_preloaded_next_track() = runTest {
        val rig = playing(this)
        val resolves = rig.http.count("/storage-resolve/")
        rig.engine.skipNext()
        val skipTo = rig.states[2].jsonObject["transitions"]!!.jsonObject["skip_next"]!!.jsonObject["state_index"]!!.jsonPrimitive.content.toInt()
        rig.engine.handleDealerFrame(rig.replaceState(skipTo, paused = false))
        assertEquals(listOf("before_track_load", "started_playing", "track_data_finalized", "before_track_load"), rig.http.debugSources())
        val fin = rig.http.statePuts()[2]
        assertEquals(rig.stateId(2), fin.str("state_ref", "state_id"))
        val stats = rig.http.requests.filter { "/melody/v1/msg/batch" in it.url }.map { rig.http.json(it) }
            .flatMap { it["messages"]!!.let { m -> (m as kotlinx.serialization.json.JsonArray).map { x -> x.jsonObject } } }
            .first { it.str("type") == "jssdk_playback_stats" }["message"]!!.jsonObject
        assertEquals("remote", stats.str("reason_end"))
        assertEquals("10000", stats.str("ms_played"))
        val verification = rig.http.requests.filter { "/melody/v1/msg/batch" in it.url }.map { rig.http.json(it) }
            .flatMap { (it["messages"] as kotlinx.serialization.json.JsonArray).map { x -> x.jsonObject } }
            .first { it.str("type") == "track_stream_verification" }["message"]!!.jsonObject
        assertEquals(rig.stateId(skipTo), verification.str("next_playback_id"))
        assertEquals(rig.stateId(skipTo), rig.http.statePuts()[3].str("state_ref", "state_id"))
        // No network round trip for the new track's media: it was preloaded.
        assertEquals(resolves, rig.http.count("/storage-resolve/"))
        assertSame(rig.player.preloaded.single(), rig.player.loaded)
        assertTrue(rig.player.calls.last().startsWith("load ${rig.trackUriOf(skipTo)} @0"))
    }

    @Test
    fun a_401_refreshes_the_token_once_then_surfaces() = runTest {
        val rig = Rig(backgroundScope)
        rig.start()
        rig.http.failNext("/storage-resolve/", 401)
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = false, seekTo = 0))
        assertEquals(1, rig.tokens.refreshes)
        val resolves = rig.http.requests.filter { "/storage-resolve/" in it.url }
        assertEquals(listOf("Bearer test-token-1", "Bearer test-token-2"), resolves.map { it.headers["authorization"] })
        assertEquals(listOf("before_track_load"), rig.http.debugSources())

        // Twice in a row: the session is gone, the caller is told.
        rig.http.failNext("/state", 401, times = 2)
        rig.engine.handlePlayerEvent(PlayerEvent.Playing(0))
        val e = runCatching { rig.playFor(0, 1_000) }.exceptionOrNull()
        assertTrue(e is EngineException.Unauthorized, "$e")
        assertEquals(2, rig.tokens.refreshes) // refreshed once more before giving up
    }

    @Test
    fun a_429_waits_retry_after_then_surfaces() = runTest {
        val rig = Rig(backgroundScope)
        val events = ArrayList<EngineEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { rig.engine.events.collect { events += it } }
        rig.start()
        rig.http.failNext("/storage-resolve/", 429, mapOf("retry-after" to "2"))
        val job = launch { rig.engine.handleDealerFrame(rig.replaceState(2, paused = false, seekTo = 0)) }
        runCurrent()
        assertEquals(1, rig.http.count("/storage-resolve/"))
        assertTrue(rig.http.debugSources().isEmpty())
        advanceTimeBy(1_999); runCurrent()
        assertEquals(1, rig.http.count("/storage-resolve/"))
        advanceTimeBy(2); runCurrent()
        job.join()
        assertEquals(2, rig.http.count("/storage-resolve/"))
        assertEquals(listOf("before_track_load"), rig.http.debugSources())
        assertTrue(events.any { it is EngineEvent.RateLimited && it.retryAfterMs == 2_000L && it.attempt == 1 })

        // Without Retry-After: 1 s, 2 s, 4 s, then the error reaches the caller.
        rig.http.failNext("/melody/v1/msg/batch", 429, times = 4)
        var failure: Throwable? = null
        val failing = launch { failure = runCatching { rig.engine.handlePlayerEvent(PlayerEvent.Ended(0)) }.exceptionOrNull() }
        advanceTimeBy(7_001); runCurrent()
        failing.join()
        assertTrue(failure is EngineException.RateLimited, "$failure")
        assertEquals(listOf(1_000L, 2_000L, 4_000L), events.filterIsInstance<EngineEvent.RateLimited>().drop(1).map { it.retryAfterMs })
    }

    @Test
    fun an_ad_is_neither_fetched_nor_reported() = runTest {
        val rig = Rig(backgroundScope)
        val events = ArrayList<EngineEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { rig.engine.events.collect { events += it } }
        rig.start()
        val before = rig.http.requests.size
        val frame = rig.replaceState(2, paused = false, seekTo = 0).replace("\"content_type\":\"TRACK\"", "\"content_type\":\"AD\"")
        rig.engine.handleDealerFrame(frame)
        runCurrent()
        // Nothing is asked for the ad and nothing reported of it: the one request is the command that passes it.
        assertEquals(before + 1, rig.http.requests.size)
        val sent = rig.http.requests.last()
        assertTrue("/connect-state/v1/player/command/" in sent.url)
        assertTrue("skip_next" in sent.body!!.decodeToString())
        assertEquals(listOf("stop"), rig.player.calls)
        assertTrue(events.any { it is EngineEvent.AdBreak })
    }

    @Test
    fun clear_state_finalizes_and_reports_state_clear() = runTest {
        val rig = playing(this)
        rig.engine.handleDealerFrame(rig.clearState())
        assertEquals(listOf("before_track_load", "started_playing", "track_data_finalized", "state_clear"), rig.http.debugSources())
        assertEquals("stop", rig.player.calls.last())
    }

    @Test
    fun ten_next_steps_send_one_targeted_command_and_load_only_the_final_track() = runTest {
        val rig = playing(this)
        val queue = (1..10).map {
            val uri = if (it == 1) rig.trackUriOf(6) else "spotify:track:test$it"
            NativeEngine.QueueEntry(uri, "queue-$it")
        }
            .toMutableList().also { it[9] = NativeEngine.QueueEntry(rig.trackUriOf(6), "final-uid") }
        val snapshot = NativeEngine.ForwardQueue(NativeEngine.QueueEntry(rig.trackUriOf(2), rig.states[2].jsonObject["track_uid"]?.jsonPrimitive?.content), queue)
        assertTrue(rig.engine.jumpForward(10) { snapshot })
        val command = rig.http.requests.single { "/player/command/" in it.url }.let(rig.http::json)
        assertEquals("skip_next", command.str("command", "endpoint"))
        assertEquals(rig.trackUriOf(6), command.str("command", "track", "uri"))
        assertEquals("final-uid", command.str("command", "track", "uid"))
        rig.engine.handleDealerFrame(rig.replaceState(6, paused = false))
        assertEquals(2, rig.player.calls.count { it.startsWith("load ") })
        assertEquals(rig.trackUriOf(6), rig.player.loaded?.trackUri)
    }

    @Test
    fun burst_counts_from_native_track_when_page_queue_is_one_track_behind() = runTest {
        val rig = playing(this)
        val pageCurrent = NativeEngine.QueueEntry("spotify:track:previous", "previous-uid")
        val nativeCurrent = NativeEngine.QueueEntry(rig.trackUriOf(2), "page-current-uid")
        val next = NativeEngine.QueueEntry(rig.trackUriOf(6), "page-next-uid")
        val target = NativeEngine.QueueEntry("spotify:track:destination", "destination-uid")
        assertTrue(rig.engine.jumpForward(2) { NativeEngine.ForwardQueue(pageCurrent, listOf(nativeCurrent, next, target)) })
        val command = rig.http.requests.single { "/player/command/" in it.url }.let(rig.http::json)
        assertEquals(target.uri, command.str("command", "track", "uri"))
    }

    @Test
    fun burst_accepts_a_different_queue_uid_only_if_native_next_agrees() = runTest {
        val rig = playing(this)
        val current = NativeEngine.QueueEntry(rig.trackUriOf(2), "web-uid")
        val next = NativeEngine.QueueEntry(rig.trackUriOf(6), "next-uid")
        val target = NativeEngine.QueueEntry("spotify:track:destination", "destination-uid")
        assertFalse(rig.engine.jumpForward(2) { NativeEngine.ForwardQueue(current, listOf(target, next)) })
        assertTrue(rig.engine.jumpForward(2) { NativeEngine.ForwardQueue(current, listOf(next, target)) })
        val command = rig.http.requests.single { "/player/command/" in it.url }.let(rig.http::json)
        assertEquals(target.uri, command.str("command", "track", "uri"))
    }

    @Test
    fun burst_does_not_jump_from_a_stale_queue_or_to_an_ambiguous_entry() = runTest {
        val rig = playing(this)
        val current = NativeEngine.QueueEntry(rig.trackUriOf(2), rig.states[2].jsonObject["track_uid"]?.jsonPrimitive?.content)
        val target = NativeEngine.QueueEntry(rig.trackUriOf(6), null)
        assertFalse(rig.engine.jumpForward(2) { NativeEngine.ForwardQueue(target, listOf(current, target)) })
        assertFalse(rig.engine.jumpForward(2) { NativeEngine.ForwardQueue(current, listOf(target, target)) })
        assertFalse(rig.engine.jumpForward(3) { NativeEngine.ForwardQueue(current, listOf(target)) })
        assertEquals(0, rig.http.count("/player/command/"))
    }

    @Test
    fun rotating_ad_ids_do_not_restart_the_recovery_budget() = runTest {
        val rig = Rig(backgroundScope)
        rig.start()
        val raw = rig.replaceState(2, paused = false, seekTo = 0)
            .replace("\"content_type\":\"TRACK\"", "\"content_type\":\"AD\"")
        repeat(12) { i ->
            val frame = raw.replace(rig.trackUriOf(2), "spotify:ad:rotating-$i")
            rig.engine.handleDealerFrame(frame)
            runCurrent()
        }
        assertEquals(1, rig.http.count("/player/command/"))
    }

    @Test
    fun repeated_ad_state_does_not_flood_skip_commands() = runTest {
        val rig = Rig(backgroundScope)
        rig.start()
        val frame = rig.replaceState(2, paused = false, seekTo = 0)
            .replace("\"content_type\":\"TRACK\"", "\"content_type\":\"AD\"")
        repeat(5) {
            rig.engine.handleDealerFrame(frame)
            runCurrent()
        }
        assertEquals(1, rig.http.count("/player/command/"))
    }

    @Test
    fun unacknowledged_skip_command_unlocks_after_timeout() = runTest {
        val rig = playing(this)
        rig.engine.skipNext()
        advanceTimeBy(3_000)
        runCurrent()
        rig.engine.skipNext()
        val skipPosts = rig.http.requests.count { "/player/command/" in it.url }
        assertEquals(2, skipPosts)
    }

    /** A transfer has no dealer ack of its own: it must not eat the skip's ack (reported: rapid
     * Next taps after a takeover stayed on the last song, waiting 2.5 s for each command's guard). */
    @Test
    fun a_transfer_does_not_swallow_the_next_skip_ack() = runTest {
        val rig = playing(this)
        rig.engine.transfer()
        rig.engine.skipNext()
        val next = launch { rig.engine.pause() }
        runCurrent()
        assertFalse(next.isCompleted, "the next command waits for the dealer's echo")
        rig.engine.handleDealerFrame(rig.replaceState(rig.advanceOf(2), paused = false, seekTo = 0))
        runCurrent()
        assertTrue(next.isCompleted, "the echo of the skip releases the command lock at once")
    }

    /** A takeover reports the song and position it stopped at, so the app can pull it back. */
    @Test
    fun another_device_taking_playback_reports_the_song_and_position() = runTest {
        val rig = playing(this)
        val seen = ArrayList<EngineEvent>()
        val collect = launch { rig.engine.events.collect { seen += it } }
        runCurrent()
        rig.playFor(0, 40_000)
        rig.engine.handleDealerFrame(rig.clearState())
        runCurrent()
        val taken = seen.filterIsInstance<EngineEvent.PlaybackTaken>().single()
        assertEquals(rig.trackUriOf(2), taken.uri)
        assertEquals(40_000L, taken.positionMs)
        assertNull(rig.engine.now.value)
        collect.cancel()
    }

    /** The end of a list reports the song it ended on: the caller's autoplay must not depend on
     * "now", which a dealer frame taking playback away clears before the event is handled. */
    @Test
    fun end_of_context_event_names_the_last_song() = runTest {
        val rig = Rig(backgroundScope)
        rig.start()
        val seen = ArrayList<EngineEvent>()
        val collect = launch { rig.engine.events.collect { seen += it } }
        runCurrent()
        val noTransitions = kotlinx.serialization.json.JsonObject(rig.states[2].jsonObject + ("transitions" to kotlinx.serialization.json.JsonObject(emptyMap())))
        val sm = kotlinx.serialization.json.JsonObject(rig.machine + mapOf(
            "state_machine_id" to kotlinx.serialization.json.JsonPrimitive("end-machine"),
            "states" to kotlinx.serialization.json.JsonArray(listOf(noTransitions)),
        ))
        // The PUT answer must not put the fixture's transitions back.
        rig.http.machine = sm
        val p = kotlinx.serialization.json.JsonObject(rig.payload + mapOf(
            "state_machine" to sm,
            "state_ref" to kotlinx.serialization.json.buildJsonObject {
                put("state_index", kotlinx.serialization.json.JsonPrimitive(0))
                put("paused", kotlinx.serialization.json.JsonPrimitive(false))
                put("active_alias", kotlinx.serialization.json.JsonNull)
            },
            "seek_to" to kotlinx.serialization.json.JsonNull,
        ))
        val frame = kotlinx.serialization.json.JsonObject(mapOf(
            "type" to kotlinx.serialization.json.JsonPrimitive("message"),
            "uri" to kotlinx.serialization.json.JsonPrimitive("hm://track-playback/v1/command"),
            "payloads" to kotlinx.serialization.json.JsonArray(listOf(p)),
        )).toString()
        rig.engine.handleDealerFrame(frame)
        rig.engine.handlePlayerEvent(PlayerEvent.Ended(0))
        runCurrent()
        assertTrue(seen.any { it is EngineEvent.ContextEnded }, seen.toString())
        val ended = seen.filterIsInstance<EngineEvent.ContextEnded>().single()
        assertEquals(rig.trackUriOf(2), ended.uri)
        collect.cancel()
    }

    @Test
    fun a_stalled_ad_hands_over_once_without_loading_or_reporting_it() = runTest {
        val rig = Rig(backgroundScope)
        val seen = ArrayList<EngineEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { rig.engine.events.collect { seen += it } }
        rig.start()
        val frame = rig.replaceState(2, paused = false).replace("\"content_type\":\"TRACK\"", "\"content_type\":\"AD\"")
        rig.engine.handleDealerFrame(frame)
        runCurrent()
        advanceTimeBy(3_000)
        runCurrent()
        rig.engine.handleDealerFrame(frame)
        runCurrent()

        assertEquals(1, seen.filterIsInstance<EngineEvent.AdStalled>().size)
        assertEquals(1, rig.http.count("/player/command/"))
        assertTrue(rig.http.debugSources().isEmpty())
        assertEquals(listOf("stop"), rig.player.calls)
    }

    @Test
    fun disabling_ad_blocking_hands_the_break_to_the_page_without_attempting_a_native_skip() = runTest {
        val rig = Rig(backgroundScope)
        val seen = ArrayList<EngineEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { rig.engine.events.collect { seen += it } }
        rig.engine.skipAds = { false }
        rig.start()
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = false).replace("\"content_type\":\"TRACK\"", "\"content_type\":\"AD\""))
        runCurrent()
        assertTrue(seen.any { it is EngineEvent.AdStalled })
        assertEquals(0, rig.http.count("/player/command/"))
        assertTrue(rig.http.debugSources().isEmpty())
    }

    /** A rig playing state 2 from 0, 10 s in (started_playing sent, next track preloaded). */
    @Test
    fun warm_preloads_a_track_and_unwarm_frees_it() = runTest {
        val rig = Rig(backgroundScope)
        rig.start()
        rig.engine.warm("spotify:track:R3tHj8qrkVcHgHXlFFZCOG")
        val media = rig.player.preloaded.single()
        rig.engine.unwarm("spotify:track:R3tHj8qrkVcHgHXlFFZCOG")
        assertEquals("cancelPreload ${media.fileId}", rig.player.calls.last())
        // Freed once: a second unwarm of the same track does nothing.
        val n = rig.player.calls.size
        rig.engine.unwarm("spotify:track:R3tHj8qrkVcHgHXlFFZCOG")
        assertEquals(n, rig.player.calls.size)
    }

    @Test
    fun unwarm_keeps_the_next_track_preload() = runTest {
        val rig = playing(this)
        val next = rig.trackUriOf(rig.advanceOf(2))
        rig.engine.warm(next)
        rig.engine.unwarm(next)
        assertTrue(rig.player.calls.none { it.startsWith("cancelPreload") })
    }

    private suspend fun playing(scope: kotlinx.coroutines.test.TestScope): Rig {
        val rig = Rig(scope.backgroundScope)
        rig.start()
        rig.engine.handleDealerFrame(rig.replaceState(2, paused = false, seekTo = 0))
        rig.engine.handlePlayerEvent(PlayerEvent.Playing(0))
        rig.playFor(0, 10_000)
        scope.runCurrent()
        return rig
    }
}
