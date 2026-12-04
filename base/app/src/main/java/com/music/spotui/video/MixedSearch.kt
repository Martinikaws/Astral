package com.music.spotui.video

import com.music.spotui.data.entity.SongsModel
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

internal object MixedSearch {
    private val marks = Regex("""\p{M}+""")
    private val separators = Regex("""[^\p{L}\p{N}]+""")
    private val topic = Regex("""\s+-\s+(?:topic|vevo)$""")
    private val featuring = Regex("""\s*(?:\(\s*(?:feat\.?|ft\.?|featuring)\s+[^)]*\)|\[\s*(?:feat\.?|ft\.?|featuring)\s+[^]]*])""")
    private val artistSeparator = Regex("""\s*,\s*|\s+(?:feat\.?|ft\.?|featuring)\s+""")
    private val uploadLabel = Regex(
        """\s*(?:\(\s*(?:official (?:music )?(?:video|audio)|lyrics?|visuali[sz]er)\s*\)|\[\s*(?:official (?:music )?(?:video|audio)|lyrics?|visuali[sz]er)\s*\]|\s[-–—]\s+(?:official (?:music )?(?:video|audio)|lyrics?|visuali[sz]er))$""",
    )
    private const val DURATION_TOLERANCE_MS = 2_000L

    private fun fold(text: String) = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
        .replace(marks, "")
        .replace("’", "")
        .replace("'", "")

    private fun words(text: String) = text.replace(separators, " ").trim()

    private fun title(song: SongsModel) = words(fold(song.title).replace(uploadLabel, "").replace(featuring, ""))
    private fun artists(song: SongsModel) = fold(song.singer).split(artistSeparator)
        .map { words(it.trim().replace(topic, "").removeSuffix("vevo")) }
        .filter(String::isNotBlank)

    private fun sameArtists(a: SongsModel, b: SongsModel): Boolean {
        val first = artists(a)
        val second = artists(b)
        // An upload often credits only its lead artist as the channel name.
        return first.isNotEmpty() && first.first() == second.firstOrNull() &&
            (first.size == 1 || second.size == 1 || first.toSet() == second.toSet())
    }

    private fun sameRecording(a: SongsModel, b: SongsModel): Boolean =
        a.durationMs > 0 && b.durationMs > 0 &&
            abs(a.durationMs.toLong() - b.durationMs) <= DURATION_TOLERANCE_MS &&
            title(a).let { it.isNotEmpty() && it == title(b) } &&
            sameArtists(a, b)

    fun exclusiveSongs(spotify: List<SongsModel>, youtube: List<SongsModel>): List<SongsModel> = buildList {
        val seen = HashSet<String>()
        for (song in youtube) {
            if (seen.add(song.url) && spotify.none { sameRecording(it, song) } && none { sameRecording(it, song) }) {
                add(song)
            }
        }
    }
}
