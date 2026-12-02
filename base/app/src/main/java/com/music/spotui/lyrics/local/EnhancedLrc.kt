/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.lyrics.local

import com.music.spotui.data.entity.LyricLine
import com.music.spotui.data.entity.LyricWord

/** Adapted from Sonar's LocalLyrics parser. Repeated line stamps shift the word times together. */
internal object EnhancedLrc {
    private val lineStamp = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val wordStamp = Regex("""(?:<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>|\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?])""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val spaces = Regex("""\s+""")
    private const val LAST_WORD_MAX_MS = 3_000L
    private const val INSTRUMENTAL = "♪"

    fun lines(raw: String): List<LyricLine> {
        val text = raw.removePrefix("\uFEFF")
        val offset = offsetTag.find(text)?.groupValues?.get(1)?.toIntOrNull()?.toLong() ?: 0L
        val timed = text.lineSequence().flatMap { rawLine ->
            val line = rawLine.trimStart()
            val leading = mutableListOf<MatchResult>()
            var start = 0
            while (true) {
                val stamp = lineStamp.matchAt(line, start) ?: break
                leading += stamp
                start = stamp.range.last + 1
            }
            if (leading.isEmpty()) return@flatMap emptySequence()

            val rest = line.substring(start)
            val inline = wordStamp.findAll(rest).toList()
            val words = inline.mapIndexedNotNull { i, stamp ->
                val next = inline.getOrNull(i + 1)
                val part = rest.substring(stamp.range.last + 1, next?.range?.first ?: rest.length).trim()
                if (part.isBlank()) null else LyricWord(msOf(stamp), next?.let(::msOf) ?: -1L, part)
            }
            val sung = if (inline.isEmpty()) rest.trim().ifEmpty { INSTRUMENTAL }
                else rest.replace(wordStamp, "").replace(spaces, " ").trim().ifEmpty { INSTRUMENTAL }
            val first = msOf(leading.first())
            leading.asSequence().map { stamp ->
                val ms = msOf(stamp)
                val shift = ms - first - offset
                LyricLine(
                    timeMs = (ms - offset).coerceAtLeast(0),
                    text = sung,
                    words = words.takeIf { it.isNotEmpty() }?.map { word ->
                        val begin = (word.startMs + shift).coerceAtLeast(0)
                        val end = if (word.endMs < 0) -1L else (word.endMs + shift).coerceAtLeast(begin)
                        word.copy(startMs = begin, endMs = end)
                    },
                )
            }
        }.sortedBy { it.timeMs }.toList()

        return timed.mapIndexedNotNull { i, line ->
            if (line.text == INSTRUMENTAL && timed.getOrNull(i - 1)?.text == INSTRUMENTAL) return@mapIndexedNotNull null
            val nextLine = timed.getOrNull(i + 1)?.timeMs
            line.copy(words = line.words?.map { word ->
                if (word.endMs >= 0) word else {
                    val latest = word.startMs + LAST_WORD_MAX_MS
                    word.copy(endMs = nextLine?.coerceIn(word.startMs, latest) ?: latest)
                }
            })
        }
    }

    private fun msOf(stamp: MatchResult): Long {
        val groups = stamp.groupValues
        val i = if (groups[1].isEmpty()) 4 else 1
        return groups[i].toLong() * 60_000 + groups[i + 1].toLong() * 1_000 +
            groups[i + 2].padEnd(3, '0').toLong()
    }
}
