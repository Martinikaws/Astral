package com.music.spotui.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.myspoti.engine.R
import com.music.spotui.data.preferences.Look.CLASSIC
import com.music.spotui.data.preferences.Look.CUPERTINO
import com.music.spotui.data.preferences.Look.GLASSIFY
import com.music.spotui.data.preferences.Look.IMMERSIVE
import com.music.spotui.data.preferences.Look.LIQUID_MUSIC
import com.music.spotui.data.preferences.Look.REVERA
import com.music.spotui.data.preferences.Look.SPOTIFUSION
import com.music.spotui.data.preferences.Look.SQUARED
import com.music.spotui.data.preferences.Look.STARRY_NIGHT

/** Where a [ThemePart] is listed in Settings > Display > Customize theme. */
enum class ThemeSection(@StringRes val title: Int) {
    SHELL(R.string.theme_section_shell),
    PAGES(R.string.theme_section_pages),
    STYLE(R.string.theme_section_style),
}

/**
 * The parts of the app that can each be drawn in another [Look] than the one chosen for the whole.
 *
 * [styles] are the choices of a part. A choice is every look that draws the part the same way (Revera
 * and Astral Interactive share their pages, for one); its first look is the one that is stored.
 */
enum class ThemePart(
    val key: String,
    val section: ThemeSection,
    @StringRes val title: Int,
    @StringRes val detail: Int,
    val styles: List<List<Look>>,
) {
    PLAYER("player", ThemeSection.SHELL, R.string.theme_part_player, R.string.theme_part_player_detail, playerShellStyles),
    MINI_PLAYER("mini_player", ThemeSection.SHELL, R.string.theme_part_mini_player, R.string.theme_part_mini_player_detail, playerShellStyles),
    TAB_BAR(
        "tab_bar", ThemeSection.SHELL, R.string.theme_part_tab_bar, R.string.theme_part_tab_bar_detail,
        listOf(
            listOf(REVERA, IMMERSIVE, STARRY_NIGHT), listOf(SQUARED), listOf(CLASSIC), listOf(SPOTIFUSION),
            listOf(GLASSIFY), listOf(LIQUID_MUSIC), listOf(CUPERTINO),
        ),
    ),
    ICONS("icons", ThemeSection.SHELL, R.string.theme_part_icons, R.string.theme_part_icons_detail, playerStyles),

    HOME("home", ThemeSection.PAGES, R.string.theme_part_home, R.string.theme_part_home_detail, tabPageStyles),
    SEARCH("search", ThemeSection.PAGES, R.string.theme_part_search, R.string.theme_part_search_detail, tabPageStyles),
    LIBRARY("library", ThemeSection.PAGES, R.string.theme_part_library, R.string.theme_part_library_detail, tabPageStyles),
    COLLECTION("collection", ThemeSection.PAGES, R.string.theme_part_collection, R.string.theme_part_collection_detail, detailPageStyles),
    ARTIST("artist", ThemeSection.PAGES, R.string.theme_part_artist, R.string.theme_part_artist_detail, detailPageStyles),
    PODCAST("podcast", ThemeSection.PAGES, R.string.theme_part_podcast, R.string.theme_part_podcast_detail, plainPageStyles),
    SETTINGS("settings", ThemeSection.PAGES, R.string.theme_part_settings, R.string.theme_part_settings_detail, plainPageStyles),
    OTHER_PAGES(
        "other_pages", ThemeSection.PAGES, R.string.theme_part_other_pages, R.string.theme_part_other_pages_detail,
        listOf(listOf(REVERA, IMMERSIVE, GLASSIFY, LIQUID_MUSIC, STARRY_NIGHT, CUPERTINO, SQUARED), listOf(CLASSIC), listOf(SPOTIFUSION)),
    ),

    COLORS(
        "colors", ThemeSection.STYLE, R.string.theme_part_colors, R.string.theme_part_colors_detail,
        listOf(REVERA, SQUARED, IMMERSIVE, CLASSIC, SPOTIFUSION, GLASSIFY, LIQUID_MUSIC, STARRY_NIGHT, CUPERTINO).map { listOf(it) },
    ),
    CARDS(
        "cards", ThemeSection.STYLE, R.string.theme_part_cards, R.string.theme_part_cards_detail,
        listOf(
            listOf(REVERA, IMMERSIVE, CLASSIC), listOf(SQUARED), listOf(CUPERTINO), listOf(SPOTIFUSION),
            listOf(GLASSIFY), listOf(LIQUID_MUSIC), listOf(STARRY_NIGHT),
        ),
    ),
    TITLES(
        "titles", ThemeSection.STYLE, R.string.theme_part_titles, R.string.theme_part_titles_detail,
        listOf(
            listOf(REVERA, IMMERSIVE, CLASSIC, SPOTIFUSION), listOf(SQUARED), listOf(CUPERTINO),
            listOf(GLASSIFY), listOf(LIQUID_MUSIC), listOf(STARRY_NIGHT),
        ),
    );

    /** The choice that draws this part as [look] does. */
    fun styleOf(look: Look): List<Look> = styles.first { look in it }

    /** Squared has a page of its own for this part (elsewhere it uses the interactive looks' pages). */
    val hasSquaredPage: Boolean get() = section == ThemeSection.PAGES && this != OTHER_PAGES
}

private val playerStyles = listOf(
    listOf(REVERA), listOf(SQUARED), listOf(IMMERSIVE, GLASSIFY, LIQUID_MUSIC, STARRY_NIGHT, CUPERTINO), listOf(CLASSIC, SPOTIFUSION),
)

/** The player and mini player: Cupertino's differ from the interactive ones it shares its icons with. */
private val playerShellStyles = listOf(
    listOf(REVERA), listOf(SQUARED), listOf(IMMERSIVE, GLASSIFY, LIQUID_MUSIC, STARRY_NIGHT), listOf(CUPERTINO), listOf(CLASSIC, SPOTIFUSION),
)

private val tabPageStyles = listOf(
    listOf(REVERA, IMMERSIVE), listOf(SQUARED), listOf(CLASSIC), listOf(SPOTIFUSION),
    listOf(GLASSIFY), listOf(LIQUID_MUSIC), listOf(STARRY_NIGHT), listOf(CUPERTINO),
)

private val detailPageStyles = listOf(
    listOf(REVERA, IMMERSIVE, GLASSIFY, LIQUID_MUSIC, STARRY_NIGHT), listOf(SQUARED), listOf(CLASSIC), listOf(SPOTIFUSION), listOf(CUPERTINO),
)

private val plainPageStyles = listOf(
    listOf(REVERA, IMMERSIVE, GLASSIFY, LIQUID_MUSIC, STARRY_NIGHT, CUPERTINO), listOf(SQUARED), listOf(CLASSIC, SPOTIFUSION),
)

/**
 * Settings > Display > Customize theme: the look of each part of the app. A part nobody chose for
 * follows [LookPref.look], so an app with no choice here is exactly the chosen look.
 */
object ThemeParts {
    private const val PREFIX = "theme_part_"

    /** The parts with a look of their own, as Compose state: what reads it redraws when one changes. */
    private var choices by mutableStateOf(read(prefs(com.music.spotui.di.Graph.app)))

    internal fun read(p: SharedPreferences): Map<ThemePart, Look> = buildMap {
        for (part in ThemePart.entries) {
            val key = p.getString(PREFIX + part.key, null) ?: continue
            // A look this version does not know (a restored backup) is no choice, not the default look.
            Look.entries.firstOrNull { it.key == key }?.let { put(part, it) }
        }
    }

    /** The look chosen for [part] alone, or null while it follows the app's. */
    fun chosen(part: ThemePart): Look? = choices[part]

    /** The look [part] is drawn in. */
    fun look(part: ThemePart): Look = choices[part] ?: LookPref.look

    val anyChosen: Boolean get() = choices.isNotEmpty()

    /** One of the parts that draw on screen is one of the interactive looks' (they share the glass and its page recording). */
    val anyImmersive: Boolean get() = drawnParts.any { look(it).isImmersive() }

    /** One of the parts that draw on screen is Squared's. */
    val anySquared: Boolean get() = drawnParts.any { look(it) == SQUARED }

    /**
     * A bar or mini player over the pages is glass that samples them, so every page has to be recorded
     * for it. Squared's own shell records the pages itself.
     */
    val chromeReadsPage: Boolean get() {
        val tabs = look(ThemePart.TAB_BAR)
        val mini = look(ThemePart.MINI_PLAYER)
        return (tabs.isImmersive() && tabs != SQUARED) || (mini.isImmersive() && !(mini == SQUARED && tabs == SQUARED))
    }

    private val drawnParts = ThemePart.entries.filter {
        it == ThemePart.PLAYER || it == ThemePart.MINI_PLAYER || it == ThemePart.TAB_BAR || it.section == ThemeSection.PAGES
    }

    /** Gives [part] a look of its own; null makes it follow the app's again. */
    fun set(c: Context, part: ThemePart, look: Look?) {
        choices = if (look == null) choices - part else choices + (part to look)
        prefs(c).edit().apply { if (look == null) remove(PREFIX + part.key) else putString(PREFIX + part.key, look.key) }.apply()
    }

    /** Every part follows the app's look again. */
    fun reset(c: Context) {
        choices = emptyMap()
        prefs(c).edit().apply { ThemePart.entries.forEach { remove(PREFIX + it.key) } }.apply()
    }

    private fun prefs(c: Context) = c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
}
