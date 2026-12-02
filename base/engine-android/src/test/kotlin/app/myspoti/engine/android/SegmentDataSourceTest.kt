package app.myspoti.engine.android

import app.myspoti.engine.Http
import app.myspoti.engine.HttpResponse
import app.myspoti.engine.PlayableMedia
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SegmentDataSourceTest {
    private val bytes = ByteArray(16) { it.toByte() }
    private val requests = ConcurrentLinkedQueue<Pair<String, String>>()

    private fun item(vararg hosts: String, serve: (String) -> HttpResponse) = CdnItem(
        PlayableMedia(
            "test:track", "test-file", 10, "mp4a.40.2", 128_000, hosts.map { "https://$it/audio" },
            emptyMap(), 0L..3L, 4L, 1_000,
            listOf(PlayableMedia.Segment(4L..7L, 0L, 1_000L), PlayableMedia.Segment(8L..15L, 1_000L, 2_000L)),
            null, 3_000L, null, Long.MAX_VALUE,
        ),
        object : Http {
            override suspend fun request(request: app.myspoti.engine.HttpRequest): HttpResponse {
                val host = request.url.substringAfter("://").substringBefore('/')
                requests.add(host to request.headers.getValue("range"))
                return serve(host)
            }
        },
        {},
    )

    @Test fun range_fallback_tries_the_next_cdn_and_prefers_it_for_the_next_range() = runBlocking {
        val audio = item("bad.invalid", "good.invalid") { host ->
            if (host == "bad.invalid") HttpResponse(503, emptyMap(), ByteArray(0))
            else HttpResponse(200, emptyMap(), bytes)
        }
        assertArrayEquals(byteArrayOf(4, 5, 6, 7), audio.fetch(4L..7L))
        assertArrayEquals(byteArrayOf(8, 9), audio.fetch(8L..9L))
        assertEquals(
            listOf("bad.invalid" to "bytes=4-7", "good.invalid" to "bytes=4-7", "good.invalid" to "bytes=8-9"),
            requests.toList(),
        )
    }

    @Test fun failing_every_cdn_clears_the_penalties_for_the_next_attempt() = runBlocking {
        var online = false
        val audio = item("first.invalid", "second.invalid") {
            if (online) HttpResponse(200, emptyMap(), bytes) else HttpResponse(503, emptyMap(), ByteArray(0))
        }
        try {
            audio.fetch(0L..3L)
            error("every CDN was expected to fail")
        } catch (_: IOException) {
            assertEquals(2, requests.size)
        }
        online = true
        assertArrayEquals(byteArrayOf(0, 1, 2, 3), audio.fetch(0L..3L))
        assertEquals("first.invalid" to "bytes=0-3", requests.last())
    }

    @Test fun prefetch_keeps_init_and_first_fragment_for_a_repeat_read() = runBlocking {
        val audio = item("prefix.invalid") { HttpResponse(200, emptyMap(), bytes) }
        audio.prefetch()
        assertArrayEquals(byteArrayOf(0, 1, 2, 3), audio.takeReady(0L))
        assertArrayEquals(byteArrayOf(4, 5, 6, 7), audio.takeReady(4L))
        assertArrayEquals(byteArrayOf(4, 5, 6, 7), audio.takeReady(4L))
        assertEquals(setOf("bytes=0-3", "bytes=4-7"), requests.map { it.second }.toSet())
    }
}
