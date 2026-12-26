package app.myspoti.host.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.media.MediaBrowserServiceCompat
import androidx.media.VolumeProviderCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media.session.MediaButtonReceiver
import androidx.media.utils.MediaConstants
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** What the notification, lock screen, Bluetooth and Android Auto show. */
data class NowPlayingInfo(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String?,
    val durationMs: Long,
    val positionMs: Long,
    val playing: Boolean,
    val buffering: Boolean = false,
    val liked: Boolean = false,
    val shuffle: Boolean = false,
    /** A podcast episode: the notification offers 15 s skips, the headset next / previous skip 15 s. */
    val episode: Boolean = false,
    /**
     * The audio comes over the network while it plays (the account's page, an extension's stream,
     * a radio); false for a file of the phone or a download. The Wi-Fi lock is for the first only.
     */
    val streamed: Boolean = true,
    /** Repeat as the car shows it: [CarActions.REPEAT_OFF], [CarActions.REPEAT_ALL] (the list) or [CarActions.REPEAT_ONE] (the song). */
    val repeat: Int = 0,
    /** Podcast speed (1 for music): the speed button of an episode. */
    val speed: Float = 1f,
    /** The explicit badge of the song. */
    val explicit: Boolean = false,
    /** The list or album playing ("Playing from ..."); empty when none. */
    val contextName: String = "",
    /** The browse id of the song in the list it plays from (see PlaybackState extras): the car marks that row. */
    val browseId: String? = null,
) {
    /**
     * Audio goes on, or is about to: a song plays or loads, or an ad break runs. An ad is shown
     * "paused" ([playing] false, for the screens) but the page plays it (muted) and the app is busy
     * getting past it: the service keeps the foreground and its locks then, or a break over a
     * minute let Android freeze the app (cached apps freezer, Android 14+) and, on Android 17,
     * silence a player with no foreground service (background audio hardening).
     */
    val makesSound: Boolean get() = playing || buffering || id == AD_ID

    /** Everything but the position: a moving position alone is not a new state. */
    fun sameAs(other: NowPlayingInfo) = sameMetadata(other) && playing == other.playing && buffering == other.buffering &&
        liked == other.liked && shuffle == other.shuffle && episode == other.episode && streamed == other.streamed &&
        repeat == other.repeat && speed == other.speed && browseId == other.browseId

    /** The session's metadata is the same (what it carries with its artwork, sent again only when it changes). */
    fun sameMetadata(other: NowPlayingInfo) = id == other.id && title == other.title && artist == other.artist &&
        album == other.album && coverUrl == other.coverUrl && durationMs == other.durationMs &&
        explicit == other.explicit && contextName == other.contextName

    /** The notification shows the same (its text, its cover, its play / pause, like and 15 s buttons): not posted again. */
    fun sameNotification(other: NowPlayingInfo) = title == other.title && artist == other.artist && album == other.album &&
        coverUrl == other.coverUrl && playing == other.playing && liked == other.liked && episode == other.episode

    /**
     * Where the system's extrapolation of [before] (published [elapsedMs] ago) puts the position
     * now is more than [toleranceMs] away from this state's: a seek, a stall caught up, a song
     * shorter than said. Only then is a state that moved only its position published again.
     */
    fun positionJumpedFrom(before: NowPlayingInfo, elapsedMs: Long, toleranceMs: Long = POSITION_JUMP_MS): Boolean {
        val running = before.playing && !before.buffering
        val expected = before.positionMs + if (running) elapsedMs else 0L
        return kotlin.math.abs(positionMs - expected) > toleranceMs
    }

    companion object {
        /** The [id] the app gives an ad break (the screens then say "Advertisement"). */
        const val AD_ID = "spotify:ad"
        /** See [positionJumpedFrom]. */
        const val POSITION_JUMP_MS = 2_000L
    }
}

/**
 * A row of the queue the car shows (Android Auto, some lock screens). [id] is all the car hands back
 * on a tap ([PlaybackControls.skipToQueueItem]); [iconUri] a content:// URI, the car loads no web image.
 */
data class QueueEntry(val id: Long, val title: String, val artist: String, val iconUri: String?)

/** Commands from the system (notification buttons, headset, car, lock screen). */
interface PlaybackControls {
    fun play()
    fun pause()
    fun next()
    fun previous()
    fun seekTo(ms: Long)
    fun setLiked(liked: Boolean)
    fun playFromMediaId(mediaId: String)
    fun playFromSearch(query: String)
    fun setRemoteVolume(volume: Int)
    fun setShuffle(on: Boolean) {}
    /** The car's repeat button: [CarActions.REPEAT_OFF] / [CarActions.REPEAT_ALL] / [CarActions.REPEAT_ONE]. */
    fun setRepeatMode(mode: Int) {}
    /** A tap on the repeat button: the next mode ([CarActions.nextRepeat]). */
    fun cycleRepeat() {}
    /** "Start radio" from the song playing. */
    fun startRadio() {}
    /** "Add to playlist": the song playing goes to the playlist chosen for the car. */
    fun addToPlaylist() {}
    /** The speed button of an episode: the next speed ([CarActions.nextSpeed]). */
    fun cycleSpeed() {}
    /** A voice search with the structured extras the assistant gave (artist, album, title, focus); defaults to the words. */
    fun playFromSearch(query: String, extras: Bundle?) = playFromSearch(query)
    /** What plays is a podcast episode. */
    val isEpisode: Boolean get() = false
    /** Skips [deltaMs] within the episode; at its end, goes on to the next item. */
    fun skipBy(deltaMs: Long) {}
    /** A row of the car's queue was tapped: [id] is its [QueueEntry.id] (see [PlaybackService.updateQueue]). */
    fun skipToQueueItem(id: Long) {}
    fun ignoreSystemPause(): Boolean = false
}

/** Android Auto / media browser content. */
interface MediaLibrary {
    suspend fun children(context: Context, parentId: String): List<MediaBrowserCompat.MediaItem>
    suspend fun search(query: String): List<MediaBrowserCompat.MediaItem>
    /**
     * The folder as last listed (kept from an earlier browse, even before the player is up): shown
     * at once while [children] reads it again. Null when never listed.
     */
    fun cached(context: Context, parentId: String): List<MediaBrowserCompat.MediaItem>? = null
}

/**
 * Media session + notification + browser service. The app pushes the state with [update]
 * and receives commands through [controls]; the service never talks to Spotify itself.
 */
class PlaybackService : MediaBrowserServiceCompat() {
    private lateinit var session: MediaSessionCompat
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile private var foreground = false
    private var lastCoverUrl: String? = null
    private var cover: Bitmap? = null
    private var coverJob: Job? = null
    /**
     * The last covers: a song heard again, or the one after an ad, shows its artwork at once
     * instead of leaving the notification bare until the download ends. Bitmaps are never
     * recycled by hand: the session, the notification and this cache may all hold one.
     */
    private val covers = object : LruCache<String, Bitmap>(COVER_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        session = MediaSessionCompat(this, "Astral").apply {
            setCallback(callback)
            setSessionActivity(launchIntent())
            // Android Auto binds on a cold start, before the app has pushed any state: a
            // session without a playback state gives the car no play button, and no command
            // is ever sent (issue #41). Paused with the full action set: the car can play.
            setPlaybackState(idleState())
            // Prev / next keep their place whether or not they can be used: the side buttons do not jump.
            setExtras(Bundle().apply {
                putBoolean(MediaConstants.SESSION_EXTRAS_KEY_SLOT_RESERVATION_SKIP_TO_PREV, true)
                putBoolean(MediaConstants.SESSION_EXTRAS_KEY_SLOT_RESERVATION_SKIP_TO_NEXT, true)
            })
            isActive = true
        }
        sessionToken = session.sessionToken
        createChannel()
        // The session is new: what it was given is what [update] compares with from now on.
        published = current
        publishedAt = android.os.SystemClock.elapsedRealtime()
        current?.let { apply(it) }
        applyQueue()
        sessionListener?.invoke()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Every start may be a startForegroundService() (playback, a headset button or the
        // notification's dismissal through MediaButtonReceiver, another app): Android kills the
        // app unless startForeground() follows, paused or not. A paused player then leaves the
        // foreground after PAUSE_GRACE_MS, as after any pause.
        val info = current
        startForegroundSafely(build(info), always = true)
        com.soloist.android.service.SoloistRuntime.serviceStarted(applicationContext)
        MediaButtonReceiver.handleIntent(session, intent)
        if (intent?.action == ACTION_LIKE && info != null && info.id != NowPlayingInfo.AD_ID) {
            val nextLiked = !info.liked
            controls?.setLiked(nextLiked)
            val updated = info.copy(liked = nextLiked)
            current = updated
            applyPlaybackState(updated)
            show(updated)
        } else if (info != null) {
            show(info)
        } else {
            beginPauseGrace()
        }
        // The paused notification was swiped away: leave the foreground with it.
        if (info?.playing != true && isStop(intent)) {
            handler.removeCallbacks(leaveForeground)
            inPauseGrace = false
            releaseLocks()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            foreground = false
        }
        return START_NOT_STICKY
    }

    private fun isStop(intent: Intent?): Boolean =
        intent?.action == Intent.ACTION_MEDIA_BUTTON &&
            androidx.core.content.IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, android.view.KeyEvent::class.java)
                ?.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_STOP

    override fun onDestroy() {
        com.soloist.android.service.SoloistRuntime.serviceDestroyed()
        instance = null
        sessionListener?.invoke()
        handler.removeCallbacksAndMessages(null)
        releaseLocks()
        session.release()
        scope.cancel()
        super.onDestroy()
    }

    /**
     * The app closed from the recent apps. The music stops with it (asked by users: it went on
     * playing with nothing on screen), unless the setting keeps it playing ([keepsPlayingOnClose]);
     * a Spotify Connect device that plays is left playing. The pause fades out, then the
     * notification goes with the service.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val soloistPlays = com.soloist.android.service.SoloistRuntime.playing
        if (playingRemote || soloistPlays || keepsPlayingOnClose(this)) {
            if (current?.makesSound != true && !soloistPlays) stopSelf()
            return
        }
        // An ad or a song loading counts as playing: closing the app then stopped the service under it.
        val sounding = current?.makesSound == true
        // Paused even when it is silent right now (reported: the music went on after the close,
        // the setting off): between two songs, or held by a call or another app's sound, the
        // player started again on its own once the service had gone.
        if (current != null) controls?.pause()
        if (!sounding) { stopSelf(); return }
        handler.postDelayed({
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            foreground = false
            stopSelf()
        }, CLOSE_STOP_MS)
    }

    /** A Spotify Connect device plays (the session's volume is that device's). */
    private var playingRemote = false

    /**
     * The car (Android Auto, Bluetooth) binds to this service without ever starting it. A bound-only
     * service cannot always promote itself to the foreground from the background (Android 12+), and
     * the app is then just a cached process the system freezes a few seconds into a song: playback
     * paused by itself and the car's buttons went dead. Every command that makes sound starts the
     * service for real (the media session's callback is allowed to, and [onStartCommand] goes
     * foreground at once), so it also outlives the car's binding.
     */
    private fun ensureStarted() {
        if (foreground) return
        runCatching { androidx.core.content.ContextCompat.startForegroundService(this, Intent(this, PlaybackService::class.java)) }
            .onFailure { Logbook.log("service not started from a car command: ${it.javaClass.simpleName} ${it.message?.take(80)}") }
    }

    /** Runs a system command on the app's player; a command with nobody to take it is logged, not lost silently. */
    private inline fun command(name: String, wake: Boolean = true, run: PlaybackControls.() -> Unit) {
        Logbook.log("media session: $name")
        if (wake) ensureStarted()
        val c = controls
        if (c == null) android.util.Log.w("Myspoti", "media session: $name dropped, the player is not attached yet") else c.run()
    }

    /** A transport command from the system: on a podcast episode the earbuds skip 15 s (see [HeadsetButtons]). */
    private fun headset(cmd: HeadsetButtons.Command) {
        val episode = controls?.isEpisode == true
        when (val action = HeadsetButtons.map(episode, skipsOnEpisodes(this), cmd)) {
            HeadsetButtons.Action.NEXT -> command("next") { next() }
            HeadsetButtons.Action.PREVIOUS -> command("previous") { previous() }
            HeadsetButtons.Action.SEEK_FORWARD, HeadsetButtons.Action.SEEK_BACK -> {
                val delta = if (action == HeadsetButtons.Action.SEEK_FORWARD) HeadsetButtons.SKIP_MS else -HeadsetButtons.SKIP_MS
                command(HeadsetButtons.logLine(cmd, episode, action)) { skipBy(delta) }
            }
            HeadsetButtons.Action.NONE -> Logbook.log("media session: " + HeadsetButtons.logLine(cmd, episode, action))
        }
    }

    private val callback = object : MediaSessionCompat.Callback() {
        override fun onPlay() = command("play") { play() }
        override fun onPrepare() { Logbook.log("media session: prepare") }
        override fun onPause() {
            val caller = session.currentControllerInfo.packageName
            val explicitController = caller == packageName || caller in ALLOWED_BROWSERS || caller in STORE_BROWSERS
            if (!explicitController && controls?.ignoreSystemPause() == true) {
                Logbook.log("media session: pause ignored, mirrored page took the focus")
                return
            }
            command("pause", wake = false) { pause() }
        }
        override fun onSkipToNext() = headset(HeadsetButtons.Command.NEXT)
        override fun onSkipToPrevious() = headset(HeadsetButtons.Command.PREVIOUS)
        override fun onFastForward() = headset(HeadsetButtons.Command.FAST_FORWARD)
        override fun onRewind() = headset(HeadsetButtons.Command.REWIND)
        override fun onMediaButtonEvent(mediaButtonEvent: Intent): Boolean {
            // Skip forward / backward keys (some earbuds, cars) have no callback of their own.
            val event = androidx.core.content.IntentCompat.getParcelableExtra(mediaButtonEvent, Intent.EXTRA_KEY_EVENT, android.view.KeyEvent::class.java)
            val mapped = event?.let { HeadsetButtons.commandOf(it.keyCode) }
            if (event != null && mapped != null) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) headset(mapped)
                return true
            }
            return super.onMediaButtonEvent(mediaButtonEvent)
        }
        override fun onSeekTo(pos: Long) = command("seek", wake = false) { seekTo(pos) }
        override fun onStop() = command("stop", wake = false) { pause() }
        override fun onPlayFromMediaId(mediaId: String, extras: Bundle?) {
            // The "recent" item of the resumption root (see onGetRoot): play on where the last session stopped.
            if (mediaId == RESUME_ID) command("resume") { play() }
            // Choosing the add-to-playlist target plays nothing: no foreground service for it.
            else command("play $mediaId", wake = !mediaId.startsWith("target|")) { playFromMediaId(mediaId) }
        }
        // The car's own shuffle button (Android Auto greys it out without the action).
        override fun onSetShuffleMode(shuffleMode: Int) = command("shuffle mode $shuffleMode", wake = false) {
            setShuffle(shuffleMode != PlaybackStateCompat.SHUFFLE_MODE_NONE)
        }
        override fun onSetRepeatMode(repeatMode: Int) = command("repeat mode $repeatMode", wake = false) {
            setRepeatMode(when (repeatMode) {
                PlaybackStateCompat.REPEAT_MODE_ONE -> CarActions.REPEAT_ONE
                PlaybackStateCompat.REPEAT_MODE_ALL, PlaybackStateCompat.REPEAT_MODE_GROUP -> CarActions.REPEAT_ALL
                else -> CarActions.REPEAT_OFF
            })
        }
        override fun onSkipToQueueItem(id: Long) = command("queue row $id") { skipToQueueItem(id) }
        override fun onPlayFromSearch(query: String, extras: Bundle?) = command("play from search") {
            // "Play music" with no words (Assistant, the car's voice button) is a plain play, not a search.
            if (query.isBlank()) play() else playFromSearch(query, extras)
        }
        override fun onCustomAction(action: String, extras: Bundle?) {
            when (action) {
                CarActions.LIKE -> command("like", wake = false) { setLiked(!(current?.liked ?: false)) }
                CarActions.SHUFFLE -> command("shuffle", wake = false) { setShuffle(!(current?.shuffle ?: false)) }
                CarActions.REPEAT -> command("repeat", wake = false) { cycleRepeat() }
                // Radio plays a new list: it makes sound, the service must be started for real.
                CarActions.RADIO -> command("radio") { startRadio() }
                CarActions.ADD_TO_PLAYLIST -> command("add to playlist", wake = false) { addToPlaylist() }
                CarActions.SPEED -> command("speed", wake = false) { cycleSpeed() }
            }
        }
    }

    private fun apply(raw: NowPlayingInfo) {
        // Every surface fed from here (notification, lock screen, car, Bluetooth) is large: the queue and
        // the lists hand over the 64/300 px id, whatever the caller did; also the key of the cover cache.
        val info = raw.coverUrl?.let { raw.copy(coverUrl = Covers.large(it)) } ?: raw
        // A bitmap recycled behind our back (issue #77: "cannot use a recycled source in createBitmap"
        // thrown by MediaMetadata.Builder.build) is dropped and fetched again, never handed to the session.
        if (cover?.isRecycled == true) { cover = null; lastCoverUrl = null }
        // Before the metadata: a cached cover is in it at once. A cover that failed (offline, Doze with the screen off, a 5xx) is asked again on the next
        // real state change: it used to stay bare until the next song.
        if (info.coverUrl != lastCoverUrl || (cover == null && !info.coverUrl.isNullOrBlank() && coverJob?.isActive != true)) {
            loadCover(info.coverUrl)
        }
        val metadata = fun(withArt: Boolean) = (MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, info.id)
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, info.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, info.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, info.album)
            // A content:// URI the car can load (stable per cover, see [artworkUri]); the bitmap below serves the rest.
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ART_URI, info.coverUrl?.let { artworkUri?.invoke(it) } ?: info.coverUrl)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, info.title)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, info.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_DESCRIPTION,
                info.contextName.takeIf { it.isNotBlank() }?.let { getString(R.string.msp_playing_from, it) })
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, info.durationMs)
            .apply {
                if (info.explicit) putLong(MediaConstants.METADATA_KEY_IS_EXPLICIT, MediaConstants.METADATA_VALUE_ATTRIBUTE_PRESENT)
                if (info.id == NowPlayingInfo.AD_ID) putLong(MediaConstants.METADATA_KEY_IS_ADVERTISEMENT, MediaConstants.METADATA_VALUE_ATTRIBUTE_PRESENT)
            }
            .apply {
                // Both keys: the lock screen, the shade, Bluetooth and the car do not read the same one.
                val art = cover.takeIf { withArt && info.coverUrl == lastCoverUrl && it?.isRecycled == false }
                putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art)
                putBitmap(MediaMetadataCompat.METADATA_KEY_ART, art)
            }
            .build())
        // The metadata (and its 640 px artwork, copied to the system at each call) only when it
        // changed or its cover came: a play / pause or a liked song is the playback state's alone.
        val art = cover
        if (metadataOf?.sameMetadata(info) != true || metadataArt !== art) {
            metadataOf = info
            metadataArt = art
            runCatching { session.setMetadata(metadata(true)) }.onFailure {
                android.util.Log.w("Astral", "session art rejected, metadata without it: $it")
                session.setMetadata(metadata(false))
            }
        }
        applyPlaybackState(info)
    }

    /** The state the session's metadata was last set from, and its artwork then (see [apply]). */
    private var metadataOf: NowPlayingInfo? = null
    private var metadataArt: Bitmap? = null

    /** The play / pause / buffering state, the position and the buttons; also all a moved position needs ([update]). */
    private fun applyPlaybackState(info: NowPlayingInfo) {
        // Signed out: the car says so and offers the way in, whatever the player last reported.
        // (Never over music that is playing: the controls everywhere keep working.)
        if (signInRequired && !info.playing) { session.setPlaybackState(idleState()); return }
        val state = when {
            info.buffering && info.playing -> PlaybackStateCompat.STATE_BUFFERING
            info.playing -> PlaybackStateCompat.STATE_PLAYING
            else -> PlaybackStateCompat.STATE_PAUSED
        }
        session.setShuffleMode(if (info.shuffle) PlaybackStateCompat.SHUFFLE_MODE_ALL else PlaybackStateCompat.SHUFFLE_MODE_NONE)
        session.setRepeatMode(when (info.repeat) {
            CarActions.REPEAT_ALL -> PlaybackStateCompat.REPEAT_MODE_ALL
            CarActions.REPEAT_ONE -> PlaybackStateCompat.REPEAT_MODE_ONE
            else -> PlaybackStateCompat.REPEAT_MODE_NONE
        })
        val builder = PlaybackStateCompat.Builder()
            .setActions((if (info.episode) ACTIONS or SKIP_ACTIONS else ACTIONS) or PlaybackStateCompat.ACTION_SET_REPEAT_MODE)
        // The side buttons in the order of [CarActions]: Like first (it also sits left of previous /
        // play / next on the lock screen), the car keeps the first ones when short of room.
        CarActions.forState(info).forEach { builder.addCustomAction(it.id, getString(it.label), it.icon) }
        builder.setState(state, info.positionMs, if (info.playing && !info.buffering) 1f else 0f)
            .setActiveQueueItemId(QueueSync.activeRow(queue, activeQueueId, info.title, info.artist))
        // The browse row of the song playing: the car marks it in the list it came from.
        info.browseId?.let { id -> builder.setExtras(Bundle().apply { putString(MediaConstants.PLAYBACK_STATE_EXTRAS_KEY_MEDIA_ID, id) }) }
        // A message that does not stop the music ("added to ...", "nothing found"): the car shows it, playback goes on.
        notice?.let { builder.setErrorMessage(PlaybackStateCompat.ERROR_CODE_APP_ERROR, it) }
        session.setPlaybackState(builder.build())
    }

    /**
     * The state with nothing playing: paused with every transport action (the car can play), or the
     * sign-in error when the account is gone: a message and a button that opens the app on the phone.
     */
    private fun idleState(): PlaybackStateCompat {
        val builder = PlaybackStateCompat.Builder().setActions(ACTIONS)
        if (!signInRequired) {
            // A message with nothing playing (nothing found, choose a playlist first): shown on the paused state.
            notice?.let { builder.setErrorMessage(PlaybackStateCompat.ERROR_CODE_APP_ERROR, it) }
            return builder.setState(PlaybackStateCompat.STATE_PAUSED, 0L, 0f).build()
        }
        val extras = Bundle()
        launchIntent()?.let {
            extras.putParcelable(MediaConstants.PLAYBACK_STATE_EXTRAS_KEY_ERROR_RESOLUTION_ACTION_INTENT, it)
            extras.putString(MediaConstants.PLAYBACK_STATE_EXTRAS_KEY_ERROR_RESOLUTION_ACTION_LABEL, getString(R.string.msp_open_app))
        }
        return builder.setState(PlaybackStateCompat.STATE_ERROR, 0L, 0f)
            .setErrorMessage(PlaybackStateCompat.ERROR_CODE_AUTHENTICATION_EXPIRED, getString(R.string.msp_signin_required))
            .setExtras(extras).build()
    }

    /** The state again (a notice came or went, the sign-in state changed), from what the player last said. */
    private fun refreshState() {
        val info = current
        if (info != null && (!signInRequired || info.playing)) applyPlaybackState(info) else session.setPlaybackState(idleState())
    }

    /** The pushed queue ([updateQueue]) to the session; the row now playing is marked in the playback state. */
    private fun applyQueue() {
        session.setQueueTitle(queueTitle)
        session.setQueue(queue.map { e ->
            MediaSessionCompat.QueueItem(MediaDescriptionCompat.Builder()
                .setTitle(e.title)
                .setSubtitle(e.artist)
                .setIconUri(e.iconUri?.let(Uri::parse))
                .build(), e.id)
        }.takeIf { it.isNotEmpty() })
        // Only the marked row changes: the rest of the state (and its position clock) stays as it was.
        // A row that is not the song shown is not marked (see QueueSync: Bluetooth holds its updates).
        val state = session.controller.playbackState ?: return
        val active = QueueSync.activeRow(queue, activeQueueId, current?.title, current?.artist)
        if (state.activeQueueItemId != active) {
            session.setPlaybackState(PlaybackStateCompat.Builder(state).setActiveQueueItemId(active).build())
        }
    }

    private fun loadCover(url: String?) {
        coverJob?.cancel()
        lastCoverUrl = url
        cover = url?.let { covers.get(it) }?.takeIf { !it.isRecycled }
        if (url.isNullOrBlank() || cover != null) return
        coverJob = scope.launch {
            // Retried with a growing pause: a failed load used to be forgotten.
            var attempt = 0
            while (true) {
                val bitmap = withContext(Dispatchers.IO) { fetchCover(url) }
                if (bitmap != null) {
                    covers.put(url, bitmap)
                    if (url == lastCoverUrl) {
                        cover = bitmap
                        current?.let { apply(it); show(it) }
                        val art = session.controller.metadata?.getBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART)
                        android.util.Log.d("Astral", "cover $url -> ${bitmap.width}x${bitmap.height}, session art ${art?.width}x${art?.height}")
                    }
                    return@launch
                }
                delay(COVER_RETRY_MS.getOrNull(attempt++) ?: break)
            }
            android.util.Log.w("Myspoti", "cover not loaded: $url")
        }
    }

    /** The cover as a bitmap of at most [COVER_MAX_PX], from a Spotify image id, a URL or a local content URI; null on failure. */
    private fun fetchCover(url: String): Bitmap? {
        // The same ids the app resolves for Glide (SpotifyImages.kt): profile and playlist items give them.
        val resolved = when {
            url.startsWith("spotify:image:") -> "https://i.scdn.co/image/" + url.removePrefix("spotify:image:")
            url.startsWith("spotify:mosaic:") -> "https://mosaic.scdn.co/640/" + url.removePrefix("spotify:mosaic:").split(':').joinToString("")
            else -> url
        }
        // An album cover comes in 64, 300 and 640 px under the same id: ask for the 640 one first
        // (the queue and the next song may only carry the small one), the given size is the fallback.
        val candidates = listOfNotNull(
            Covers.large(resolved).takeIf { it != resolved },
            resolved,
        ).distinct()
        for (candidate in candidates) {
            val bytes = runCatching {
                if (candidate.startsWith("http")) {
                    http.newCall(Request.Builder().url(candidate).build()).execute().use { r ->
                        if (r.isSuccessful) r.body.bytes() else null.also { android.util.Log.w("Myspoti", "cover http ${r.code} $candidate") }
                    }
                } else contentResolver.openInputStream(Uri.parse(candidate))?.use { it.readBytes() }
            }.onFailure { android.util.Log.w("Myspoti", "cover $candidate: $it") }.getOrNull() ?: continue
            decode(bytes)?.let { return it }
        }
        return null
    }

    /** Never decodes more pixels than needed, never keeps more than [COVER_MAX_PX] a side. */
    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= COVER_MAX_PX) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= COVER_MAX_PX) return bitmap
        val scale = COVER_MAX_PX.toFloat() / longest
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1), true).also { if (it !== bitmap) bitmap.recycle() }
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    /**
     * Leaves the foreground only after a real pause, never between two songs; the locks go with it
     * (see [show]).
     */
    private val leaveForeground = Runnable {
        inPauseGrace = false
        if (current?.makesSound == true || com.soloist.android.service.SoloistRuntime.active) return@Runnable
        releaseLocks()
        if (foreground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
            foreground = false
        }
    }

    private val power by lazy { getSystemService(android.os.PowerManager::class.java) }
    private var screenRegistered = false
    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // The Wi-Fi lock held for the dark screen is not dropped the instant the screen comes on:
            // the radio would change its power mode just as the lock screen takes the CPU.
            if (intent.action == Intent.ACTION_SCREEN_ON) locks.noteLoad(android.os.SystemClock.elapsedRealtime())
            updateLocks(current)
        }
    }

    private var cpuLock: android.os.PowerManager.WakeLock? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    private val locks = PlaybackLocks()
    /** The pause between two songs keeps the foreground and the CPU lock ([show]): [leaveForeground] is pending. */
    private var inPauseGrace = false
    /**
     * The pause was asked (the user, the sleep timer, a call): no next song is loading, so the
     * minute in the foreground keeps no lock (they were held that minute after every pause).
     */
    @Volatile private var pausedOnPurpose = false
    private val locksRecheck = Runnable { updateLocks(current) }
    private val clearNotice = Runnable { notice = null; refreshState() }

    /** Takes or drops the locks [PlaybackLocks] says the state [info] needs now. */
    private fun updateLocks(info: NowPlayingInfo?) {
        if (info?.makesSound == true) pausedOnPurpose = false
        val sounding = info?.makesSound == true || (inPauseGrace && foreground && !pausedOnPurpose)
        val held = locks.decide(info, sounding, playingRemote, android.os.SystemClock.elapsedRealtime())
        handler.removeCallbacks(locksRecheck)
        holdCpu(held.cpu)
        if (held.cpu && !screenRegistered) {
            androidx.core.content.ContextCompat.registerReceiver(this, screenReceiver, android.content.IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
            screenRegistered = true
        }
        if (!held.cpu) stopWatchingScreen()
        val screenOffStream = held.cpu && info?.streamed == true && !power.isInteractive
        holdWifi(held.wifi || screenOffStream)
        if (!screenOffStream) held.recheckInMs?.let { handler.postDelayed(locksRecheck, it) }
    }

    private fun stopWatchingScreen() {
        if (!screenRegistered) return
        unregisterReceiver(screenReceiver)
        screenRegistered = false
    }

    /** Drops both locks (a real pause, the notification swiped away, the service going). */
    private fun releaseLocks() {
        handler.removeCallbacks(locksRecheck)
        stopWatchingScreen()
        locks.decide(null, sounding = false, remote = false, now = android.os.SystemClock.elapsedRealtime())
        holdCpu(false)
        holdWifi(false)
    }

    private val debuggable by lazy { applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0 }

    /**
     * Keeps the CPU awake while this phone plays: with the screen off the page's timers and the
     * players' loads stalled in doze-like power saving. The timeout is only a safety net against
     * a lock leaked by a missed pause; every state refresh renews it.
     */
    @android.annotation.SuppressLint("WakelockTimeout")
    private fun holdCpu(on: Boolean) {
        runCatching {
            if (on) {
                val cpu = cpuLock ?: getSystemService(android.os.PowerManager::class.java)
                    .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "Myspoti:playback")
                    .apply { setReferenceCounted(false) }.also { cpuLock = it }
                cpu.acquire(LOCK_TIMEOUT_MS)
                // Log only: dev builds.
                if (debuggable) ScreenWatch.start(this)
            } else {
                if (debuggable) ScreenWatch.stop(this)
                cpuLock?.takeIf { it.isHeld }?.release()
            }
        }
    }

    /** Keeps the Wi-Fi out of power save while a network stream loads (see [PlaybackLocks]). */
    private fun holdWifi(on: Boolean) {
        runCatching {
            if (on) {
                val wifi = wifiLock ?: applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
                    .createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Myspoti:playback")
                    .apply { setReferenceCounted(false) }.also { wifiLock = it }
                if (!wifi.isHeld) wifi.acquire()
            } else {
                wifiLock?.takeIf { it.isHeld }?.release()
            }
        }
    }

    private fun show(info: NowPlayingInfo) {
        // A cover recycled behind our back since [apply] (the reported crash: "Can't copy a
        // recycled bitmap" building the notification) is dropped and fetched again.
        if (cover?.isRecycled == true) { cover = null; lastCoverUrl = null; loadCover(info.coverUrl?.let(Covers::large)) }
        // Posted again only when what it shows changed (or its cover came): every post rebuilt the
        // system's media player (shade, lock screen, Now Bar) and copied the artwork once more.
        val renotify = notified?.sameNotification(info) != true || notifiedCover !== cover || !foreground
        val notification = if (renotify) build(info) else null
        if (notification != null) { notified = info; notifiedCover = cover }
        if (info.makesSound) {
            inPauseGrace = false
            handler.removeCallbacks(leaveForeground)
            updateLocks(info)
            if (notification != null) startForegroundSafely(notification)
        } else {
            // The player is briefly "paused" while it loads the next song. Leaving the
            // foreground then let Android freeze the app with the screen off, and playback
            // stopped after one song: the service stays a minute in the foreground. The locks
            // stay for that minute too: in that gap the page has closed its audio stream, and a
            // CPU lock dropped right then left a phone with the screen off free to sleep before
            // the next song had loaded.
            if (foreground) {
                if (notification != null) runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification) }
                beginPauseGrace()
                updateLocks(info)
            } else {
                releaseLocks()
                if (notification != null) runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification) }
            }
        }
    }

    private fun beginPauseGrace() {
        if (inPauseGrace) return
        inPauseGrace = true
        handler.postDelayed(leaveForeground, PAUSE_GRACE_MS)
    }

    /** What the notification last showed, and its cover then (see [show]). */
    private var notified: NowPlayingInfo? = null
    private var notifiedCover: Bitmap? = null

    /** [always]: call startForeground() even when already in the foreground (a new foreground start). */
    private fun startForegroundSafely(notification: Notification, always: Boolean = false) {
        if (foreground && !always) {
            runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification) }
            return
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
            foreground = true
        }.onFailure { Logbook.logEvery("foreground-start", 10_000, "foreground not started: ${it.javaClass.simpleName} ${it.message?.take(80)}") }
    }

    private fun build(info: NowPlayingInfo?): Notification {
        val playing = info?.playing == true
        val episode = info?.episode == true
        val liked = info?.liked == true
        val title = info?.title?.ifBlank { "Astral" } ?: "Astral"
        val subText = info?.album?.takeIf { it.isNotBlank() } ?: "Astral"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.msp_ic_notification)
            .setContentTitle(title)
            .setContentText(info?.artist ?: "")
            .setSubText(subText)
            .setLargeIcon(cover?.takeIf { !it.isRecycled })
            .setContentIntent(launchIntent())
            .setDeleteIntent(MediaButtonReceiver.buildMediaButtonPendingIntent(this, PlaybackStateCompat.ACTION_STOP))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(playing)
            .addAction(if (episode) R.drawable.msp_ic_replay_15 else R.drawable.msp_ic_previous,
                getString(if (episode) R.string.msp_back_15 else R.string.msp_previous),
                MediaButtonReceiver.buildMediaButtonPendingIntent(this,
                    if (episode) PlaybackStateCompat.ACTION_REWIND else PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS))
            .addAction(if (playing) R.drawable.msp_ic_pause else R.drawable.msp_ic_play, getString(if (playing) R.string.msp_pause else R.string.msp_play),
                MediaButtonReceiver.buildMediaButtonPendingIntent(this, PlaybackStateCompat.ACTION_PLAY_PAUSE))
            .addAction(if (episode) R.drawable.msp_ic_forward_15 else R.drawable.msp_ic_next,
                getString(if (episode) R.string.msp_forward_15 else R.string.msp_next),
                MediaButtonReceiver.buildMediaButtonPendingIntent(this,
                    if (episode) PlaybackStateCompat.ACTION_FAST_FORWARD else PlaybackStateCompat.ACTION_SKIP_TO_NEXT))
            .apply {
                if (info != null && info.id != NowPlayingInfo.AD_ID) {
                    addAction(
                        if (liked) R.drawable.msp_ic_liked else R.drawable.msp_ic_like,
                        getString(if (liked) R.string.msp_unlike else R.string.msp_like),
                        likeServiceIntent(),
                    )
                }
            }
            .setStyle(MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun likeServiceIntent(): PendingIntent = PendingIntent.getService(
        this,
        10,
        Intent(this, PlaybackService::class.java).setAction(ACTION_LIKE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun launchIntent(): PendingIntent? {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channelName = "Astral ${getString(R.string.msp_channel_playback)}"
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, channelName, NotificationManager.IMPORTANCE_LOW).apply {
                description = "Astral media playback controls"
                setShowBadge(false)
            })
        } else if (existing.name != channelName) {
            existing.name = channelName
            manager.createNotificationChannel(existing)
        }
    }

    /** Playback on a Connect device: the volume keys drive that device instead of the phone. */
    private fun setRemote(remote: Boolean, volume: Int) {
        val changed = remote != playingRemote
        playingRemote = remote
        // A remote holds no lock; the phone taking playback back takes them again.
        if (changed) updateLocks(current)
        if (!remote) {
            session.setPlaybackToLocal(android.media.AudioManager.STREAM_MUSIC)
            return
        }
        session.setPlaybackToRemote(object : VolumeProviderCompat(VOLUME_CONTROL_ABSOLUTE, 100, volume) {
            override fun onSetVolumeTo(volume: Int) { currentVolume = volume; controls?.setRemoteVolume(volume) }
            override fun onAdjustVolume(direction: Int) {
                val v = (currentVolume + direction * 5).coerceIn(0, 100)
                currentVolume = v
                controls?.setRemoteVolume(v)
            }
        })
    }

    // Media browser (Android Auto).
    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot? {
        // The service is exported (Android Auto requires it), but the library —
        // playlists, Liked Songs, search — is only for Auto, Assistant, Bluetooth,
        // Wear, System UI, Waze from Google Play, other system apps and the app itself. Any other app
        // gets an empty root: it can still connect and use the session's
        // play/pause controls, but browsing and search return nothing.
        val packages = runCatching { packageManager.getPackagesForUid(clientUid)?.toList() }.getOrNull().orEmpty()
        if (clientPackageName != packageName && clientPackageName !in packages) return null
        if (clientPackageName != packageName) Logbook.log("media browser connected: $clientPackageName (browse: ${if (mayBrowse(clientPackageName)) "yes" else "no"})")
        if (!mayBrowse(clientPackageName)) {
            android.util.Log.w("Myspoti", "media browser: empty root for $clientPackageName")
            return BrowserRoot(EMPTY_ROOT_ID, null)
        }
        // Media resumption (Android Auto on a new connection, the system's resume card): the system asks
        // for the "recent" root, whose only item is what played last. Without it a reconnected car has
        // nothing to restart (#142).
        if (rootHints?.getBoolean(BrowserRoot.EXTRA_RECENT) == true) {
            return BrowserRoot(RECENT_ROOT_ID, Bundle().apply { putBoolean(BrowserRoot.EXTRA_RECENT, true) })
        }
        return BrowserRoot(ROOT_ID, Bundle().apply {
            putBoolean(MediaConstants.BROWSER_SERVICE_EXTRAS_KEY_SEARCH_SUPPORTED, true)
            // Without this the car ignores the list / grid hints of the folders (AutoBrowser).
            putBoolean("android.media.browse.CONTENT_STYLE_SUPPORTED", true)
            putInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            putInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
        })
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowserCompat.MediaItem>>) {
        // A client may subscribe to any id, not only the root it was given:
        // check the caller here too.
        if (parentId == EMPTY_ROOT_ID || !callerMayBrowse()) return result.sendResult(mutableListOf())
        if (parentId == RECENT_ROOT_ID) return result.sendResult(recentItems())
        val lib = library ?: return result.sendResult(mutableListOf())
        result.detach()
        // The folder as it was last listed goes out at once (a cold start waits up to 25 s for the player
        // page); it is read again behind, and the car asked to come back only if something changed.
        // Read off the main thread: the kept folder is prefs, JSON and media items.
        scope.launch {
            val shown = withContext(Dispatchers.IO) { runCatching { lib.cached(this@PlaybackService, parentId) }.getOrNull() }
            if (shown != null) {
                result.sendResult(shown.toMutableList())
                val fresh = runCatching { lib.children(this@PlaybackService, parentId) }.getOrNull() ?: return@launch
                if (signature(fresh) != signature(shown)) notifyChildrenChanged(parentId)
                return@launch
            }
            val outcome = runCatching { lib.children(this@PlaybackService, parentId).toMutableList() }
            val items = outcome.getOrNull()
            if (items == null) {
                // The library waits for the player itself; reaching here means it never came
                // up. MediaBrowserCompat has no error reply on API 26+ (sendError throws), so
                // an empty list is the only answer: the log names the cause of a cold start
                // that failed (#41), and the folder loads on the next browse.
                android.util.Log.w("Myspoti", "browse $parentId: ${outcome.exceptionOrNull()?.message}")
            }
            result.sendResult(items ?: mutableListOf())
        }
    }

    override fun onSearch(query: String, extras: Bundle?, result: Result<MutableList<MediaBrowserCompat.MediaItem>>) {
        if (!callerMayBrowse()) return result.sendResult(mutableListOf())
        val lib = library ?: return result.sendResult(mutableListOf())
        result.detach()
        scope.launch {
            val outcome = runCatching { lib.search(query).toMutableList() }
            val items = outcome.getOrNull()
            if (items == null) android.util.Log.w("Myspoti", "search: ${outcome.exceptionOrNull()?.message}")
            result.sendResult(items ?: mutableListOf())
        }
    }

    /** What the car would show of [items]: a folder that reads the same is not announced as changed. */
    private fun signature(items: List<MediaBrowserCompat.MediaItem>) = items.map {
        val d = it.description
        // The extras too: episode progress, explicit, download and group change what a row shows.
        val e = d.extras
        val extra = e?.keySet()?.sorted()?.joinToString(",") { k -> "$k=${e.get(k)}" }.orEmpty()
        "${it.mediaId}|${d.title}|${d.subtitle}|${d.iconUri}|${d.description}|$extra"
    }

    /** The song played last, as the one playable item of the resumption root: a tap plays on ([RESUME_ID]). */
    private fun recentItems(): MutableList<MediaBrowserCompat.MediaItem> {
        val info = current?.takeIf { it.title.isNotBlank() } ?: return mutableListOf()
        val icon = info.coverUrl?.takeIf { it.startsWith("http") }?.let { artworkUri?.invoke(it) ?: it }
        return mutableListOf(MediaBrowserCompat.MediaItem(MediaDescriptionCompat.Builder()
            .setMediaId(RESUME_ID).setTitle(info.title).setSubtitle(info.artist).setIconUri(icon?.let(Uri::parse))
            .build(), MediaBrowserCompat.MediaItem.FLAG_PLAYABLE))
    }

    /**
     * The app itself, the listed browsers, and system apps may browse the library. A listed
     * third-party app ([STORE_BROWSERS]) must come from Google Play: its package name alone is
     * free for any sideloaded app to take when the real one is not installed.
     */
    private fun mayBrowse(clientPackageName: String): Boolean {
        if (clientPackageName == packageName || clientPackageName in ALLOWED_BROWSERS) return true
        if (clientPackageName in STORE_BROWSERS) return installedFromPlay(clientPackageName)
        val flags = runCatching { packageManager.getApplicationInfo(clientPackageName, 0).flags }.getOrDefault(0)
        return (flags and ApplicationInfo.FLAG_SYSTEM) != 0
    }

    private fun installedFromPlay(pkg: String): Boolean = runCatching {
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) packageManager.getInstallSourceInfo(pkg).installingPackageName
            else @Suppress("DEPRECATION") packageManager.getInstallerPackageName(pkg)
        installer == PLAY_STORE
    }.getOrDefault(false)

    /** Whether the client behind the current onLoadChildren/onSearch call may browse. */
    private fun callerMayBrowse(): Boolean {
        val caller = runCatching { currentBrowserInfo }.getOrNull() ?: return false
        val packages = runCatching { packageManager.getPackagesForUid(caller.uid)?.toList() }.getOrNull().orEmpty()
        return caller.packageName in packages && mayBrowse(caller.packageName)
    }

    companion object {
        /** Time left to the pause's fade-out before the notification goes. */
        private const val CLOSE_STOP_MS = 800L
        private const val CLOSE_PREFS = "playback_service"
        private const val LOCK_TIMEOUT_MS = 6 * 60 * 60 * 1000L
        private const val KEEP_PLAYING_KEY = "keep_playing_on_close"

        /** The music goes on when the app is closed from the recent apps (off: it stops). */
        fun keepsPlayingOnClose(context: Context): Boolean =
            context.getSharedPreferences(CLOSE_PREFS, Context.MODE_PRIVATE).getBoolean(KEEP_PLAYING_KEY, false)

        fun setKeepsPlayingOnClose(context: Context, on: Boolean) =
            context.getSharedPreferences(CLOSE_PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEEP_PLAYING_KEY, on).apply()

        private const val SKIP_KEY = "headset_skips_on_episodes"

        /** Earbud next / previous skip 15 s on a podcast episode (default); off: next / previous episode. */
        fun skipsOnEpisodes(context: Context): Boolean =
            context.getSharedPreferences(CLOSE_PREFS, Context.MODE_PRIVATE).getBoolean(SKIP_KEY, true)

        fun setSkipsOnEpisodes(context: Context, on: Boolean) =
            context.getSharedPreferences(CLOSE_PREFS, Context.MODE_PRIVATE).edit().putBoolean(SKIP_KEY, on).apply()

        const val ROOT_ID = "root"
        /** Root for callers that may control playback but not browse (see onGetRoot). */
        private const val EMPTY_ROOT_ID = "empty"
        /** Root asked for with EXTRA_RECENT: the last song, to resume it (see onGetRoot). */
        private const val RECENT_ROOT_ID = "recent"
        private const val RESUME_ID = "resume"
        private const val CHANNEL_ID = "playback"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_LIKE = CarActions.LIKE
        /** How long a message that does not stop the music stays on the car's screen. */
        private const val NOTICE_MS = 4_000L
        /** Everything the car, the lock screen and the notification may ask for. */
        private val ACTIONS = PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_SEEK_TO or PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID or
            PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH or PlaybackStateCompat.ACTION_SKIP_TO_QUEUE_ITEM or
            PlaybackStateCompat.ACTION_SET_SHUFFLE_MODE
        /** Added while an episode plays: the notification's 15 s buttons and the keys of the same name. */
        private val SKIP_ACTIONS = PlaybackStateCompat.ACTION_FAST_FORWARD or PlaybackStateCompat.ACTION_REWIND
        private val http = OkHttpClient()
        /** The largest side kept for artwork: what Android's media controls expect (640 is Spotify's biggest cover). */
        private const val COVER_MAX_PX = 640
        /** About four 640 px covers. */
        private const val COVER_CACHE_BYTES = 8 * 1024 * 1024
        /** Pause before each new try of a failed cover; after the last one the cover waits for the next state change. */
        private val COVER_RETRY_MS = longArrayOf(2_000L, 6_000L, 15_000L)

        @Volatile private var instance: PlaybackService? = null
        internal fun soloistIdle() {
            val service = instance ?: return
            service.handler.post {
                if (instance === service && !service.inPauseGrace && current?.makesSound != true &&
                    !com.soloist.android.service.SoloistRuntime.active) service.leaveForeground.run()
            }
        }
        @Volatile private var current: NowPlayingInfo? = null
        /** The queue the car shows, kept like [current] until the session exists (see [updateQueue]). */
        @Volatile private var queue: List<QueueEntry> = emptyList()
        @Volatile private var queueTitle: String? = null
        @Volatile private var activeQueueId = MediaSessionCompat.QueueItem.UNKNOWN_ID.toLong()

        /** A pause was asked on purpose (not the gap between two songs): the locks go at once ([pausedOnPurpose]). */
        fun pausedOnPurpose() {
            val svc = instance ?: return
            svc.handler.post {
                svc.pausedOnPurpose = true
                if (current?.makesSound != true) svc.updateLocks(current)
            }
        }

        /** True while the service runs (its notification is up): the app may be in the background. */
        val isRunning: Boolean get() = instance != null

        /** True once the service has entered foreground via startForeground(). */
        val isForeground: Boolean get() = instance?.foreground == true

        /** Current now-playing snapshot held by the service, if any. */
        fun currentInfo(): NowPlayingInfo? = current

        /** What the service holds, for the screen off / on lines of the diagnostic ([ScreenWatch]). */
        internal fun statusLine(): String {
            val svc = instance
            val c = current
            val service = when { svc == null -> "none"; svc.foreground -> "foreground"; else -> "background" }
            return "service $service, cpu lock held=${svc?.cpuLock?.isHeld}, wifi lock held=${svc?.wifiLock?.isHeld}, " +
                "playing=${c?.playing} buffering=${c?.buffering}"
        }

        /** The position the notification was last given. */
        internal fun statusPosition(): Long = current?.positionMs ?: 0L

        private const val PAUSE_GRACE_MS = 60_000L
        /** The state last published to the session (see [update]), and when (elapsed realtime). */
        @Volatile private var published: NowPlayingInfo? = null
        @Volatile private var publishedAt = 0L

        /** Packages allowed to browse the library (see onGetRoot). */
        private val ALLOWED_BROWSERS = setOf(
            "com.google.android.projection.gearhead", // Android Auto (phone)
            "com.google.android.apps.automotive.templates.host", // Android Automotive OS
            "com.google.android.googlequicksearchbox", // Google Assistant
            "com.google.android.carassistant",
            "com.android.systemui",
            "com.android.bluetooth", // car stereos browsing over Bluetooth AVRCP
            "com.google.android.wearable.app", // Wear OS
            "com.android.car.media", // Android Automotive media center
        )

        /** Third-party apps allowed to browse when Google Play installed them (see mayBrowse). */
        private val STORE_BROWSERS = setOf(
            "com.waze", // Waze's audio player: its "Show list" lists the playlists (#177)
        )
        private const val PLAY_STORE = "com.android.vending"

        /**
         * The live session's token, for a controller in this process (the watch's remote,
         * com.music.spotui.wear.WatchRemote); null while the service is not running.
         */
        val sessionToken: MediaSessionCompat.Token? get() = runCatching { instance?.session?.sessionToken }.getOrNull()

        /** Told on the main thread when the session comes or goes ([sessionToken] changed). */
        @Volatile var sessionListener: (() -> Unit)? = null

        /** Set once by the app. */
        @Volatile var controls: PlaybackControls? = null
        @Volatile var library: MediaLibrary? = null

        /**
         * Maps a cover url to the content:// URI the car loads (the app's artwork provider); null: the
         * url as it is. Set once by the app, so a cover keeps one stable URI and is not reloaded.
         */
        @Volatile var artworkUri: ((String) -> String?)? = null

        /** A message for the car that does not stop playback; shown by the state's error message for [NOTICE_MS]. */
        @Volatile private var notice: String? = null

        /** Any thread. */
        fun notice(text: String) {
            // No service running: nothing shows it and nothing would clear it, so it is not kept.
            val svc = instance ?: return
            notice = text
            svc.handler.post {
                svc.refreshState()
                svc.handler.removeCallbacks(svc.clearNotice)
                svc.handler.postDelayed(svc.clearNotice, NOTICE_MS)
            }
        }

        /**
         * No account is signed in: the car's player shows an error with a button to open the app
         * (until signed in again). Kept for a service not running yet: it starts in that state.
         */
        @Volatile var signInRequired = false
            set(value) {
                if (field == value) return
                field = value
                instance?.handler?.post { instance?.refreshState() }
            }

        /**
         * Starts the service ahead of a play that is about to make sound: Android gives the audio
         * only to an app in the foreground, and a player that asks for it before the service is
         * up is refused and pauses itself (seen with the engine played from the background).
         */
        fun ensureStarted(context: Context) {
            if (isForeground) return
            runCatching { androidx.core.content.ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java)) }
                .onFailure { Logbook.logEvery("service-start", 10_000, "service not started for playback: ${it.javaClass.simpleName} ${it.message?.take(80)}") }
        }

        /** Pushes the now-playing state; starts the service when playback starts. */
        fun update(context: Context, info: NowPlayingInfo) {
            current = info
            val svc = instance
            if (svc == null) {
                // Loading counts: Android gives the audio only to a player in the foreground, and a
                // song an extension is still resolving starts right after.
                if (info.makesSound) runCatching {
                    androidx.core.content.ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java))
                }.onFailure { Logbook.logEvery("service-start", 10_000, "service not started for playback: ${it.javaClass.simpleName} ${it.message?.take(80)}") }
                return
            }
            // The player reports several times per second (position, buffering): only a real
            // change reaches the session and the notification, the system extrapolates the
            // position in between. A position alone is sent again only when it left that
            // extrapolation (a seek, a stall caught up), and then as the playback state only:
            // it was the whole state, artwork and notification included, every 10 s.
            val now = android.os.SystemClock.elapsedRealtime()
            val shown = published
            if (shown != null && shown.sameAs(info)) {
                if (!info.positionJumpedFrom(shown, now - publishedAt)) return
                published = info; publishedAt = now
                svc.applyPlaybackState(info)
                svc.updateLocks(info)
                return
            }
            published = info; publishedAt = now
            svc.apply(info)
            svc.show(info)
            // Sound with no foreground service (bound by the car only, promotion refused): start it.
            if (info.makesSound && !svc.foreground) svc.ensureStarted()
        }

        /**
         * Pushes the queue the car shows: [items] in order, [activeId] the row now playing (none: null).
         * Call on the main thread and only when the queue changes, never with the position; an
         * unchanged queue is not sent again.
         */
        fun updateQueue(title: String?, items: List<QueueEntry>, activeId: Long?) {
            val active = activeId ?: MediaSessionCompat.QueueItem.UNKNOWN_ID.toLong()
            if (title == queueTitle && items == queue && active == activeQueueId) return
            queue = items
            queueTitle = title
            activeQueueId = active
            instance?.applyQueue()
        }

        /** Signed out: the notification and the media session go, nothing of the account stays. */
        fun end() {
            current = null
            published = null
            queue = emptyList(); queueTitle = null; activeQueueId = MediaSessionCompat.QueueItem.UNKNOWN_ID.toLong()
            instance?.let { svc ->
                svc.applyQueue()
                svc.handler.removeCallbacksAndMessages(null)
                ServiceCompat.stopForeground(svc, ServiceCompat.STOP_FOREGROUND_REMOVE)
                svc.foreground = false
                svc.session.isActive = false
                svc.stopSelf()
            }
        }

        /** [remote] when a Connect device plays; [volume] 0..100. */
        fun setPlaybackDevice(remote: Boolean, volume: Int) { instance?.setRemote(remote, volume) }

        /**
         * The app fetches audio over the network that no state shows (the next song loaded ahead):
         * the Wi-Fi lock covers it as it covers a song's start (see [PlaybackLocks]). Any thread.
         */
        fun noteNetworkLoad() {
            val svc = instance ?: return
            svc.handler.post { svc.locks.noteLoad(android.os.SystemClock.elapsedRealtime()); svc.updateLocks(current) }
        }
    }
}
