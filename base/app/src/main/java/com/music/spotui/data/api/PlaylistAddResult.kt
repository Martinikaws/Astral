/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.api

internal enum class PlaylistAddResult { ADDED, FAILED, RECONNECT }

// Sonar's playlist-add permission handling, adapted for Astral's Spotify GraphQL client.
internal fun playlistAddPermissionFailure(code: Int?, message: String?): Boolean =
    code == 401 ||
        message?.contains("insufficient_scope", ignoreCase = true) == true ||
        (code == 403 && message?.contains("scope", ignoreCase = true) == true) ||
        message?.contains("insufficient scope", ignoreCase = true) == true ||
        message?.contains("missing scope", ignoreCase = true) == true
