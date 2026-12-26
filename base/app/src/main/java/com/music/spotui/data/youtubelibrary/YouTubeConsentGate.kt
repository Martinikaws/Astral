package com.music.spotui.data.youtubelibrary

internal const val YOUTUBE_READONLY_SCOPE = "https://www.googleapis.com/auth/youtube.readonly"

internal fun canOfferOfficialYouTube(
    configuredPackage: String?, actualPackage: String, hasPlayServices: Boolean, hasApprovedBranding: Boolean,
): Boolean = !configuredPackage.isNullOrBlank() && configuredPackage == actualPackage &&
    hasPlayServices && hasApprovedBranding

/** One consent generation and opaque in-memory token. Confine to the host's UI dispatcher. */
internal class YouTubeConsentGate {
    private var generation = 0L
    private var awaiting = false
    private var token: String? = null

    /** Invoked only by the explicit button, never from composition or refresh. */
    fun begin(): Long {
        token = null
        awaiting = true
        return ++generation
    }

    fun isPending(request: Long): Boolean = awaiting && generation == request

    fun accept(request: Long, scopes: List<String>, accessToken: String?): YouTubeLibraryBearer? {
        if (!isPending(request)) return null
        awaiting = false
        if (YOUTUBE_READONLY_SCOPE !in scopes || accessToken.isNullOrBlank()) return null
        token = accessToken
        return YouTubeLibraryBearer { token.takeIf { generation == request } }
    }

    fun deny(request: Long) {
        if (isPending(request)) invalidate()
    }

    /** Takes a token only for an explicitly requested Play Services cache clear. */
    fun invalidateAndTakeToken(): String? = token.also { invalidate() }

    fun invalidate() {
        generation++
        awaiting = false
        token = null
    }
}
