/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.preferences

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.music.spotui.data.api.SupportReminder
import com.music.spotui.di.Graph
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.lookTokens
import com.music.spotui.ui.immersive.themeTokens
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.SpotifusionGreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Settings > Display > Customize theme: the look of each part of the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemePartsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)

    @Before fun setUp() {
        Graph::class.java.getDeclaredField("app").apply { isAccessible = true }.set(null, app)
        SupportReminder.init(app)
        ThemeParts.reset(app)
        LookPref.set(app, Look.CLASSIC)
    }

    @After fun tearDown() {
        ThemeParts.reset(app)
        LookPref.set(app, Look.CLASSIC)
    }

    @Test fun `every look is in exactly one style of each part`() {
        for (part in ThemePart.entries) {
            assertEquals(part.name, Look.entries.sortedBy { it.name }, part.styles.flatten().sortedBy { it.name })
        }
        assertEquals("keys are unique", ThemePart.entries.size, ThemePart.entries.map { it.key }.toSet().size)
    }

    @Test fun `every part but the shared pages offers Revera and Squared apart`() {
        for (part in ThemePart.entries - ThemePart.OTHER_PAGES) {
            assertFalse(part.name, Look.SQUARED in part.styleOf(Look.REVERA))
        }
    }

    @Test fun `a part follows the look until it is chosen`() {
        LookPref.set(app, Look.REVERA)
        for (part in ThemePart.entries) {
            assertNull(ThemeParts.chosen(part))
            assertEquals(Look.REVERA, ThemeParts.look(part))
        }
        ThemeParts.set(app, ThemePart.PLAYER, Look.SQUARED)
        assertEquals(Look.SQUARED, ThemeParts.look(ThemePart.PLAYER))
        assertEquals(Look.REVERA, ThemeParts.look(ThemePart.MINI_PLAYER))
        // Another look for the app leaves the chosen part alone.
        LookPref.set(app, Look.IMMERSIVE)
        assertEquals(Look.SQUARED, ThemeParts.look(ThemePart.PLAYER))
        assertEquals(Look.IMMERSIVE, ThemeParts.look(ThemePart.MINI_PLAYER))
    }

    @Test fun `choices are saved, and an unknown one is ignored`() {
        ThemeParts.set(app, ThemePart.ICONS, Look.SQUARED)
        ThemeParts.set(app, ThemePart.HOME, Look.REVERA)
        assertEquals(mapOf(ThemePart.ICONS to Look.SQUARED, ThemePart.HOME to Look.REVERA), ThemeParts.read(prefs))
        prefs.edit().putString("theme_part_home", "a_look_from_the_future").commit()
        assertEquals(mapOf(ThemePart.ICONS to Look.SQUARED), ThemeParts.read(prefs))
        ThemeParts.set(app, ThemePart.ICONS, null)
        assertNull(ThemeParts.chosen(ThemePart.ICONS))
        ThemeParts.reset(app)
        assertFalse(ThemeParts.anyChosen)
        assertTrue(ThemeParts.read(prefs).isEmpty())
    }

    @Test fun `the pages are recorded only for glass that is not Squared's own`() {
        LookPref.set(app, Look.SPOTIFUSION)
        assertFalse(ThemeParts.chromeReadsPage)
        LookPref.set(app, Look.SQUARED)
        assertFalse(ThemeParts.chromeReadsPage)
        ThemeParts.set(app, ThemePart.MINI_PLAYER, Look.REVERA)
        assertTrue(ThemeParts.chromeReadsPage)
        ThemeParts.reset(app)
        ThemeParts.set(app, ThemePart.TAB_BAR, Look.CLASSIC)
        assertTrue(ThemeParts.chromeReadsPage)
        LookPref.set(app, Look.REVERA)
        ThemeParts.reset(app)
        assertTrue(ThemeParts.chromeReadsPage)
    }

    @Test fun `the tokens of one look are its own, a mix takes each part's`() {
        for (look in Look.entries) assertSame(lookTokens(look), themeTokens(look, look, look, look))
        val mix = themeTokens(Look.CLASSIC, colors = Look.REVERA, cards = Look.CUPERTINO, titles = Look.LIQUID_MUSIC)
        assertEquals(lookTokens(Look.REVERA).page, mix.page)
        assertEquals(lookTokens(Look.REVERA).surface, mix.surface)
        assertEquals(lookTokens(Look.CUPERTINO).cardRadius, mix.cardRadius)
        assertEquals(lookTokens(Look.CUPERTINO).groupStyle, mix.groupStyle)
        assertEquals(lookTokens(Look.LIQUID_MUSIC).titleWeight, mix.titleWeight)
        assertEquals(lookTokens(Look.CLASSIC).gutter, mix.gutter)
    }

    @Test fun `the chosen colours are the app's accent and pages`() {
        LookPref.set(app, Look.REVERA)
        ThemeParts.set(app, ThemePart.COLORS, Look.SPOTIFUSION)
        assertEquals(SpotifusionGreen, AppAccent)
        assertEquals(SpotifusionGreen, Immersive.Accent)
        assertEquals(Color(0xFF121212), Immersive.Page)
        ThemeParts.set(app, ThemePart.COLORS, null)
        assertEquals(lookTokens(Look.REVERA).page, Immersive.Page)
    }
}
