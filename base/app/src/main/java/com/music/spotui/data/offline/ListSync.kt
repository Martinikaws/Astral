/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.offline

/**
 * What a new reading of a downloaded list changes: the songs it holds from now on ([kept]) and
 * those that left it ([gone]). Only a [whole] reading can tell that a song left the list.
 */
internal data class ListSync(val kept: Set<String>, val gone: Set<String>, val whole: Boolean) {
    companion object {
        /**
         * [known]: the songs the list held; [read]: those read now, a part missing when [cut].
         * An empty answer for a list that had songs is not trusted either: Spotify's partial
         * answers look like that, and a list really emptied can still be removed by hand.
         */
        fun of(known: Set<String>, read: Set<String>, cut: Boolean): ListSync {
            val whole = !cut && (read.isNotEmpty() || known.isEmpty())
            return if (whole) ListSync(read, known - read, true) else ListSync(known + read, emptySet(), false)
        }
    }
}
