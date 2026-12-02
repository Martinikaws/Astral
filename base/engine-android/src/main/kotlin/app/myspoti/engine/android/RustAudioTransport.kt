package app.myspoti.engine.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

internal object RustAudioTransport {
    val available: Boolean = runCatching {
        System.loadLibrary("orpheon_audio")
        true
    }.getOrDefault(false)

    private external fun fetchNative(url: String, headers: String, start: Long, end: Long): ByteArray

    // JNI may still be blocked when the Kotlin deadline expires. Keep those calls off the
    // fetch's job and bound their concurrency so Chromium can take over immediately.
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(2))

    suspend fun fetch(url: String, headers: Map<String, String>, range: LongRange): ByteArray? {
        val request = worker.async {
            fetchNative(url, JSONObject(headers).toString(), range.first, range.last)
        }
        return try {
            withTimeoutOrNull(4_000L) { request.await() }
        } finally {
            request.cancel()
        }
    }
}
