package com.music.spotui.ui.navigation

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import com.music.spotui.data.preferences.LookPref
import com.music.spotui.data.preferences.ThemePart
import com.music.spotui.data.preferences.ThemeParts
import com.music.spotui.ui.theme.AppBackground
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.music.spotui.ui.screens.AlbumByIdScreen
import com.music.spotui.ui.screens.ContextScreen
import com.music.spotui.ui.screens.ArtistReleasesScreen
import com.music.spotui.ui.screens.ArtistScreen
import com.music.spotui.ui.screens.CategoryScreen
import com.music.spotui.ui.screens.HomeScreen
import com.music.spotui.ui.screens.LibraryScreen
import com.music.spotui.ui.screens.ModulesScreen
import com.music.spotui.ui.screens.ShowScreen
import com.music.spotui.ui.screens.QueueScreen
import com.music.spotui.ui.screens.SearchScreen
import com.music.spotui.ui.immersive.motion.ImmersiveMotion.Pages as IPages
import com.music.spotui.ui.immersive.motion.ImmersiveMotion.PageFade as IFade
import com.music.spotui.ui.immersive.shell.LocalImmersiveBackdrop
import com.music.spotui.ui.immersive.shell.LocalImmersiveFrostPage
import com.music.spotui.ui.immersive.shell.LocalImmersiveHaze
import com.music.spotui.ui.immersive.shell.immersiveHazeSource

@Composable
fun MyNavHost(
    navHostController: NavHostController,
    modifier: Modifier = Modifier,
) {

    val context = LocalContext.current
    androidx.compose.runtime.remember(context) { com.music.spotui.data.preferences.TransitionEditorPref.restoreRecorder(); true }
    val startDestination = Routes.Home.route
    // The look (Settings > Display) is read through State objects: the graph builder and the
    // transitions keep the same lambdas, so a switch never rebuilds the graph (or the back stack).
    val immersiveState = androidx.compose.runtime.rememberUpdatedState(LookPref.look.isImmersive())
    val reduceState = androidx.compose.runtime.rememberUpdatedState(com.music.spotui.ui.look.rememberReduceMotion())

    com.music.spotui.ui.components.ArtistChooserHost()
    NavHost(
        navController = navHostController,
        startDestination = startDestination,
        modifier = modifier,
        // Pages: a short shift with a fade-through, tabs fade in, the player and queue rise
        // from the bottom (see navEnter). The fades put a page in an offscreen layer for
        // their 0.1-0.2 s: the owner's call, a page change read as a hard block without them.
        // The Immersive look pushes pages like a navigation stack (ImmersiveMotion.Pages).
        enterTransition = { if (immersiveState.value) IPages.enter(reduceState.value)(this) else if (reduceState.value) EnterTransition.None else navEnter(initialState, targetState) },
        exitTransition = { if (immersiveState.value) IPages.exit(reduceState.value)(this) else if (reduceState.value) ExitTransition.None else navExit(initialState, targetState) },
        popEnterTransition = { if (immersiveState.value) IPages.popEnter(reduceState.value)(this) else if (reduceState.value) EnterTransition.None else navPopEnter(initialState, targetState) },
        popExitTransition = { if (immersiveState.value) IPages.popExit(reduceState.value)(this) else if (reduceState.value) ExitTransition.None else navPopExit(initialState, targetState) },
    ){
        page(Routes.Home.route, part = ThemePart.HOME) {
            if (isSquared()) com.music.spotui.ui.immersive.squared.screens.SquaredHomeHost(navHostController)
            else if (isImmersive()) com.music.spotui.ui.immersive.screens.ImmersiveHomeScreen(navHostController) else HomeScreen(navHostController)
        }
        page(Routes.Search.route, part = ThemePart.SEARCH) {
            if (isSquared()) com.music.spotui.ui.immersive.squared.screens.SquaredSearchHost(navHostController)
            else if (isImmersive()) com.music.spotui.ui.immersive.screens.ImmersiveSearchScreen(navHostController) else SearchScreen(navHostController)
        }
        page(Routes.Library.route, part = ThemePart.LIBRARY) {
            if (isSquared()) com.music.spotui.ui.immersive.squared.screens.SquaredLibraryHost(navHostController)
            else if (isImmersive()) com.music.spotui.ui.immersive.screens.ImmersiveLibraryScreen(navHostController) else LibraryScreen(navHostController)
        }
        page(Routes.Modules.route) {
            ModulesScreen(navHostController)
        }
        // Older links to the player route open the player sheet over the page instead.
        page(Routes.Player.route){
            LaunchedEffect(Unit) {
                navHostController.popBackStack(Routes.Player.route, inclusive = true)
                PlayerSheet.show()
            }
        }

        page(Routes.Queue.route){
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveQueueScreen(navHostController) else QueueScreen(navHostController)
        }

        page(Routes.LocalFiles.route){
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveLocalFilesScreen(navHostController) else com.music.spotui.ui.screens.LocalFilesScreen(navHostController)
        }

        // Live Radio (see com.music.spotui.radio): plays through LocalPlayer, as a Local Files song does.
        page(Routes.LiveRadio.route){
            if (isImmersive()) com.music.spotui.radio.ui.ImmersiveLiveRadioScreen(navHostController) else com.music.spotui.radio.ui.LiveRadioScreen(navHostController)
        }

        page(Routes.Downloads.route){
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveDownloadsScreen(navHostController) else com.music.spotui.ui.screens.DownloadsScreen(navHostController)
        }

        page(Routes.HiddenSongs.route) {
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveHiddenSongsScreen(navHostController) else com.music.spotui.ui.screens.HiddenSongsScreen(navHostController)
        }

        // The local player's equalizer, speed and silence skipping (Settings > Playback, the player's menu).
        page(Routes.Equalizer.route) {
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveEqualizerScreen(navHostController) else com.music.spotui.ui.screens.EqualizerScreen(navHostController)
        }

        page(Routes.TransitionEditor.route) {
            com.music.spotui.ui.screens.TransitionEditorScreen(navHostController)
        }

        page(Routes.NewReleases.route) {
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveNewReleasesScreen(navHostController) else com.music.spotui.ui.screens.NewReleasesScreen(navHostController)
        }

        page(Routes.Episodes.route, part = ThemePart.PODCAST) {
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveEpisodesScreen(navHostController) else com.music.spotui.ui.screens.EpisodesScreen(navHostController)
        }

        page(Routes.NewEpisodes.route, part = ThemePart.PODCAST) {
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveNewEpisodesScreen(navHostController) else com.music.spotui.ui.screens.NewEpisodesScreen(navHostController)
        }

        page(Routes.Recap.route) {
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveRecapScreen(navHostController) else com.music.spotui.ui.screens.RecapScreen(navHostController)
        }

        page(Routes.Friends.route) {
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveFriendsScreen(navHostController) else com.music.spotui.ui.screens.FriendActivityScreen(navHostController)
        }

        // Spotify's own list for the account (every device), not this phone's counter.
        page(Routes.Recent.route) {
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveRecentlyPlayedScreen(navHostController) else com.music.spotui.ui.screens.RecentlyPlayedScreen(navHostController)
        }

        // New releases and episodes of what the account follows (the bell on Home).
        page(Routes.WhatsNew.route) {
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveWhatsNewScreen(navHostController) else com.music.spotui.ui.screens.WhatsNewScreen(navHostController)
        }

        page(Routes.Liked.route, part = ThemePart.COLLECTION) {
            if (isSquared()) com.music.spotui.ui.immersive.squared.screens.SquaredCollectionHost(navHostController, type = "liked", id = "") else
            PageStyleContent(
                part = ThemePart.COLLECTION,
                basic = { ContextScreen(navHostController, type = "liked", id = "") },
                glass = { com.music.spotui.ui.immersive.screens.ImmersiveContextScreen(navHostController, type = "liked", id = "") },
            )
        }

        // Settings: sound quality, downloads, data, display, language.
        page(Routes.Settings.route, part = ThemePart.SETTINGS) {
            if (com.music.spotui.ui.look.LocalLook.current == com.music.spotui.data.preferences.Look.SQUARED) com.music.spotui.ui.immersive.squared.settings.SquaredSettingsScreen(navHostController)
            else if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveSettingsScreen(navHostController) else com.music.spotui.ui.screens.SettingsScreen(navHostController)
        }

        // Settings > Display > Customize theme: the look of each part, one page for every look.
        page(Routes.ThemeParts.route, part = ThemePart.SETTINGS) {
            com.music.spotui.ui.immersive.pages.ThemePartsPage(back = { navHostController.popBackStack() })
        }

        page(Routes.Spotiflac.route) {
            com.music.spotui.ui.screens.SpotiflacScreen(onClose = { navHostController.popBackStack() })
        }

        // Extensions: the Store and Installed tabs; one installed extension's page; a repository's extension before install.
        page(Routes.Extensions.route){
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveExtensionsScreen(navHostController) else com.music.spotui.ui.screens.ExtensionsScreen(navHostController)
        }
        page("${Routes.Extension.route}/{id}", arguments = listOf(navArgument("id") { defaultValue = "" })){ entry ->
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveExtensionScreen(navHostController, entry.arguments?.getString("id").orEmpty()) else com.music.spotui.ui.screens.ExtensionScreen(navHostController, entry.arguments?.getString("id").orEmpty())
        }
        page("${Routes.ExtensionEntry.route}/{id}", arguments = listOf(navArgument("id") { defaultValue = "" })){ entry ->
            if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveExtensionEntryScreen(navHostController, entry.arguments?.getString("id").orEmpty()) else com.music.spotui.ui.screens.ExtensionEntryScreen(navHostController, entry.arguments?.getString("id").orEmpty())
        }
        page("${com.music.spotui.ui.screens.FLAC_SOURCE_ROUTE}/{id}") { entry ->
            com.music.spotui.ui.screens.BundledFlacSourceScreen(navHostController, entry.arguments?.getString("id").orEmpty())
        }
        // An extension's own page (webview.page), sandboxed.
        page("extension-page/{id}", arguments = listOf(navArgument("id") { defaultValue = "" })){ entry ->
            com.music.spotui.ui.screens.ExtensionPageScreen(navHostController, entry.arguments?.getString("id").orEmpty())
        }






        page(
            "${Routes.Category.route}/{genre}?title={title}",
            arguments = listOf(navArgument("title") { defaultValue = "" }),
        ) { navBackStackEntry ->
            val genre = navBackStackEntry.arguments?.getString("genre").orEmpty()
            val title = navBackStackEntry.arguments?.getString("title").orEmpty()
            if (isImmersive()) com.music.spotui.ui.immersive.screens.ImmersiveCategoryScreen(navHostController, genre = genre, title = title.ifBlank { genre }) else CategoryScreen(navHostController, genre = genre, title = title.ifBlank { genre })
        }

        page(
            "${Routes.Album.route}/{uString}?artist={artist}&id={albumId}",
            arguments = listOf(
                navArgument("artist") { defaultValue = "" },
                navArgument("albumId") { defaultValue = "" },
            ),
            part = ThemePart.COLLECTION,
        ) { navBackStackEntry ->

            /* Extracting the id from the route */
            val uId = navBackStackEntry.arguments?.getString("uString")
            val artist = navBackStackEntry.arguments?.getString("artist").orEmpty()
            /* We check if it's not null */
            val albumId = navBackStackEntry.arguments?.getString("albumId").orEmpty()
            uId?.let { name ->
                if (isSquared()) com.music.spotui.ui.immersive.squared.screens.SquaredAlbumHost(navHostController, name = name, artist = artist, id = albumId) else
                PageStyleContent(
                    part = ThemePart.COLLECTION,
                    basic = { AlbumByIdScreen(navHostController, name = name, artist = artist, id = albumId) },
                    glass = { com.music.spotui.ui.immersive.screens.ImmersiveAlbumByIdScreen(navHostController, name = name, artist = artist, id = albumId) },
                )
            }
        }

        page(
            "${Routes.Playlist.route}/{pId}?name={name}",
            arguments = listOf(navArgument("name") { defaultValue = "" }),
            part = ThemePart.COLLECTION,
        ) { navBackStackEntry ->
            val pId = navBackStackEntry.arguments?.getString("pId")
            val name = navBackStackEntry.arguments?.getString("name").orEmpty()
            pId?.let {
                if (isSquared()) com.music.spotui.ui.immersive.squared.screens.SquaredCollectionHost(navHostController, type = "playlist", id = it) else
                PageStyleContent(
                    part = ThemePart.COLLECTION,
                    basic = { ContextScreen(navHostController, type = "playlist", id = it) },
                    glass = { com.music.spotui.ui.immersive.screens.ImmersiveContextScreen(navHostController, type = "playlist", id = it) },
                )
            }
        }

        page(
            "${Routes.Profile.route}/{uId}?name={name}",
            arguments = listOf(navArgument("name") { defaultValue = "" }),
        ) { navBackStackEntry ->
            val uId = navBackStackEntry.arguments?.getString("uId")
            val name = navBackStackEntry.arguments?.getString("name").orEmpty()
            uId?.let {
                val squared = isSquared()
                if (squared || isImmersive()) {
                    com.music.spotui.ui.immersive.people.ImmersiveProfileScreen(navHostController, it, name, squared = squared)
                } else {
                    com.music.spotui.ui.screens.ProfileScreen(navHostController, userId = it, userName = name)
                }
            }
        }

        page("$LIKED_BY_ARTIST_ROUTE/{key}", part = ThemePart.COLLECTION) { navBackStackEntry ->
            navBackStackEntry.arguments?.getString("key")?.let {
                if (isSquared()) com.music.spotui.ui.immersive.squared.screens.SquaredCollectionHost(navHostController, type = "liked-artist", id = it) else
                PageStyleContent(
                    part = ThemePart.COLLECTION,
                    basic = { ContextScreen(navHostController, type = "liked-artist", id = it) },
                    glass = { com.music.spotui.ui.immersive.screens.ImmersiveContextScreen(navHostController, type = "liked-artist", id = it) },
                )
            }
        }

        page(
            "${com.music.spotui.ui.screens.FOLLOW_LIST_ROUTE}/{uId}/{mode}",
        ) { navBackStackEntry ->
            val uId = navBackStackEntry.arguments?.getString("uId")
            val mode = navBackStackEntry.arguments?.getString("mode")
            uId?.let { if (isImmersive()) com.music.spotui.ui.immersive.people.ImmersiveFollowListScreen(navHostController, userId = it, followers = mode == "followers") else com.music.spotui.ui.screens.FollowListScreen(navHostController, userId = it, followers = mode == "followers") }
        }

        page(
            "${Routes.Show.route}/{sId}?name={name}",
            arguments = listOf(navArgument("name") { defaultValue = "" }),
            part = ThemePart.PODCAST,
        ) { navBackStackEntry ->
            val sId = navBackStackEntry.arguments?.getString("sId")
            val name = navBackStackEntry.arguments?.getString("name").orEmpty()
            sId?.let { if (isSquared()) com.music.spotui.ui.immersive.squared.screens.SquaredShowHost(navHostController, showId = it, showName = name) else if (isImmersive()) com.music.spotui.ui.immersive.podcast.ImmersiveShowScreen(navHostController, showId = it, showName = name) else ShowScreen(navHostController, showId = it, showName = name) }
        }

        page(
            "${Routes.Episode.route}/{eId}?name={name}",
            arguments = listOf(navArgument("name") { defaultValue = "" }),
            part = ThemePart.PODCAST,
        ) { navBackStackEntry ->
            val eId = navBackStackEntry.arguments?.getString("eId")
            val name = navBackStackEntry.arguments?.getString("name").orEmpty()
            eId?.let { if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveEpisodeScreen(navHostController, episodeId = it, fallbackName = name) else com.music.spotui.ui.screens.EpisodeScreen(navHostController, episodeId = it, fallbackName = name) }
        }

        page(
            "${Routes.Folder.route}/{uri}?name={name}",
            arguments = listOf(navArgument("name") { defaultValue = "" }),
        ) { navBackStackEntry ->
            val uri = navBackStackEntry.arguments?.getString("uri")
            val name = navBackStackEntry.arguments?.getString("name").orEmpty()
            uri?.let { if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveFolderScreen(navHostController, it, name) else com.music.spotui.ui.screens.FolderScreen(navHostController, it, name) }
        }

        page("${Routes.LocalPlaylist.route}/{id}") { navBackStackEntry ->
            navBackStackEntry.arguments?.getString("id")?.let { if (isImmersive()) com.music.spotui.ui.immersive.pages.ImmersiveLocalPlaylistScreen(navHostController, it) else com.music.spotui.ui.screens.LocalPlaylistScreen(navHostController, it) }
        }

        page(
            "${Routes.ArtistReleases.route}/{aString}?id={artistId}",
            arguments = listOf(navArgument("artistId") { defaultValue = "" }),
            part = ThemePart.ARTIST,
        ) { navBackStackEntry ->
            val aId = navBackStackEntry.arguments?.getString("aString")
            val artistId = navBackStackEntry.arguments?.getString("artistId").orEmpty()
            aId?.let { if (isImmersive()) com.music.spotui.ui.immersive.screens.ImmersiveArtistReleasesScreen(navHostController, it, artistId) else ArtistReleasesScreen(navHostController, it, artistId) }
        }

        page(
            "${Routes.Artist.route}/{aString}?id={artistId}",
            arguments = listOf(navArgument("artistId") { defaultValue = "" }),
            part = ThemePart.ARTIST,
        ) { navBackStackEntry ->

            /* Extracting the id from the route */
            val aId = navBackStackEntry.arguments?.getString("aString")
            val artistId = navBackStackEntry.arguments?.getString("artistId").orEmpty()
            /* We check if it's not null */
            aId?.let { aid->
                if (isSquared()) com.music.spotui.ui.immersive.squared.screens.SquaredArtistHost(navHostController, aid, artistId) else
                PageStyleContent(
                    part = ThemePart.ARTIST,
                    basic = { ArtistScreen(navHostController, aid, artistId) },
                    glass = { com.music.spotui.ui.immersive.screens.ImmersiveArtistScreen(navHostController, aid, artistId) },
                )
            }
        }
    }
}

/**
 * Renders Playlist, Album, and Artist pages according to the page's Look (or explicit
 * [com.music.spotui.data.preferences.PageStylePref] override, which a look chosen for [part] wins over).
 */
@Composable
private fun PageStyleContent(
    part: ThemePart,
    basic: @Composable () -> Unit,
    glass: @Composable () -> Unit,
) {
    when {
        isSpotifusionLook() -> SpotifusionWrapper(basic)
        isImmersive() -> glass()
        ThemeParts.chosen(part) != null -> basic()
        else -> when (com.music.spotui.data.preferences.PageStylePref.style) {
            com.music.spotui.data.preferences.PageStyle.ORPHEON_BASIC -> basic()
            com.music.spotui.data.preferences.PageStyle.ORPHEON_GLASS -> glass()
            com.music.spotui.data.preferences.PageStyle.SPOTIFUSION -> SpotifusionWrapper(basic)
        }
    }
}

/** Sharp Spotify 1:1 dark #121212 surface and #1DB954 play-FAB accent wrapper. */
@Composable
private fun SpotifusionWrapper(content: @Composable () -> Unit) {
    val starryEnabled = com.music.spotui.data.preferences.StarryNightPref.enabled.collectAsState().value
    val oled = app.myspoti.power.EnergySettings.oledBlack
    val extBg = com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.BACKGROUND)
    val starryActive = starryEnabled && !oled && extBg == null
    val surfaceBg = when {
        oled -> androidx.compose.ui.graphics.Color.Black
        extBg != null -> extBg
        starryActive -> androidx.compose.ui.graphics.Color.Transparent
        else -> androidx.compose.ui.graphics.Color(0xFF121212)
    }
    val base = androidx.compose.material3.MaterialTheme.colorScheme
    val spotifusionColors = base.copy(
        primary = androidx.compose.ui.graphics.Color(0xFF1DB954),
        onPrimary = androidx.compose.ui.graphics.Color.Black,
        primaryContainer = androidx.compose.ui.graphics.Color(0xFF1DB954),
        onPrimaryContainer = androidx.compose.ui.graphics.Color.Black,
        background = surfaceBg,
        surface = surfaceBg,
        surfaceDim = surfaceBg,
        surfaceContainerLowest = surfaceBg,
        surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF181818),
        surfaceContainer = androidx.compose.ui.graphics.Color(0xFF1E1E1E),
        surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF282828),
        surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF333333),
    )
    androidx.compose.material3.MaterialTheme(
        colorScheme = spotifusionColors,
        typography = androidx.compose.material3.MaterialTheme.typography,
    ) {
        Box(
            Modifier.fillMaxSize()
                .then(if (surfaceBg == androidx.compose.ui.graphics.Color.Transparent) Modifier else Modifier.background(surfaceBg)),
        ) {
            content()
        }
    }
}

private val tabRoutes = setOf(Routes.Home.route, Routes.Search.route, Routes.Library.route, Routes.Modules.route)
// Full-height sheets over the current page (the official player / queue).
private val sheetRoutes = setOf(Routes.Player.route, Routes.Queue.route)

private fun isTabSwitch(from: NavBackStackEntry, to: NavBackStackEntry) =
    from.destination.route in tabRoutes && to.destination.route in tabRoutes
private fun NavBackStackEntry.isSheet() = destination.route in sheetRoutes

// Material 3 emphasized curves: quick start, long soft landing (and the reverse to leave).
internal val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
internal val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private const val PAGE_MS = 300
private const val TAB_MS = 150
internal const val SHEET_IN_MS = 340
internal const val SHEET_OUT_MS = 240

// Pages: Material's shared axis with a fade-through. The page leaving fades out over the first
// 90 ms while it moves a step aside; the page coming in moves the same short step and fades in
// over the rest. Two opaque pages sliding across the whole screen (as before) read as a heavy
// block with a hard edge running over the content; a short shift and a fade at the hand-over
// read as the official apps' quick page change. Tabs: the new one fades in, nothing moves.
private const val SHIFT = 0.08f
private const val FADE_OUT_MS = 90
private val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private fun pageIn(fromRight: Boolean): EnterTransition =
    slideInHorizontally(tween(PAGE_MS, easing = Standard)) { (it * SHIFT).toInt() * if (fromRight) 1 else -1 } +
        fadeIn(tween(PAGE_MS - FADE_OUT_MS, delayMillis = FADE_OUT_MS, easing = Decelerate))

private fun pageOut(toLeft: Boolean): ExitTransition =
    slideOutHorizontally(tween(PAGE_MS, easing = Standard)) { (it * SHIFT).toInt() * if (toLeft) -1 else 1 } +
        fadeOut(tween(FADE_OUT_MS, easing = Accelerate))

private fun navEnter(from: NavBackStackEntry, to: NavBackStackEntry): EnterTransition = when {
    isTabSwitch(from, to) -> fadeIn(tween(TAB_MS, easing = Decelerate))
    to.isSheet() -> slideInVertically(tween(SHEET_IN_MS, easing = Decelerate)) { it }
    else -> pageIn(fromRight = true)
}

private fun navExit(from: NavBackStackEntry, to: NavBackStackEntry): ExitTransition = when {
    isTabSwitch(from, to) -> ExitTransition.None
    // The page stays still under the rising sheet until it covers it.
    to.isSheet() -> fadeOut(tween(durationMillis = 1, delayMillis = SHEET_IN_MS))
    else -> pageOut(toLeft = true)
}

private fun navPopEnter(from: NavBackStackEntry, to: NavBackStackEntry): EnterTransition = when {
    isTabSwitch(from, to) -> fadeIn(tween(TAB_MS, easing = Decelerate))
    from.isSheet() -> EnterTransition.None
    else -> pageIn(fromRight = false)
}

private fun navPopExit(from: NavBackStackEntry, to: NavBackStackEntry): ExitTransition = when {
    isTabSwitch(from, to) -> ExitTransition.None
    from.isSheet() -> slideOutVertically(tween(SHEET_OUT_MS, easing = Accelerate)) { it }
    else -> pageOut(toLeft = false)
}

/**
 * A destination on an opaque background, so sliding pages never show through each other, drawn in
 * the look of its [part] (Settings > Display > Customize theme).
 */
private fun NavGraphBuilder.page(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    part: ThemePart = ThemePart.OTHER_PAGES,
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) = composable(route, arguments = arguments) { entry ->
    val scope = this
    val settled = androidx.compose.runtime.remember {
        androidx.compose.runtime.derivedStateOf {
            scope.transition.currentState == scope.transition.targetState
        }
    }
    val look = ThemeParts.look(part)
    val immersive = look.isImmersive()
    // The pages move as the app's look moves them, whatever each one is drawn in.
    val pushed = LookPref.look.isImmersive()
    // The glass over the pages (tab bar, mini player) samples what a page records of itself. The
    // interactive pages do; under a tab bar or mini player of theirs the other pages are recorded whole.
    val recordWhole = ThemeParts.chromeReadsPage && (!immersive || (look == com.music.spotui.data.preferences.Look.SQUARED && part.hasSquaredPage))
    val recorded = if (recordWhole) Modifier.immersiveHazeSource() else Modifier
    // Immersive: the page runs its own fade (ImmersiveMotion.PageFade) and hands it to the Liquid
    // Glass recording it, which then fades with it on every frame of the transition.
    val fade = if (!pushed) null else scope.transition.animateFloat(
        transitionSpec = {
            val ms = if (targetState == androidx.compose.animation.EnterExitState.Visible) IFade.enterMs else IFade.exitMs
            tween(ms)
        },
        label = "pageFade",
    ) { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
    val alpha = androidx.compose.runtime.remember(fade) { { fade?.value ?: 1f } }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalPageSettled provides settled,
        com.music.spotui.ui.look.LocalLook provides look,
        // Recorded whole, the page must not record itself again (nor blur its own recording).
        LocalImmersiveHaze provides if (recordWhole) null else LocalImmersiveHaze.current,
        LocalImmersiveBackdrop provides if (recordWhole) null else LocalImmersiveBackdrop.current,
        LocalImmersiveFrostPage provides if (recordWhole) null else LocalImmersiveFrostPage.current,
        com.music.spotui.ui.immersive.shell.backdrop.backdrops.LocalBackdropSourceAlpha provides alpha,
    ) {
        // Large windows: detail pages (album, playlist, artist, settings…) keep a readable width,
        // centred, instead of rows 2000 px wide; the tab pages and grids use the whole width
        // (more columns). The inner box is always there, so a resize never rebuilds the page.
        val route = entry.destination.route?.substringBefore('/')?.substringBefore('?')
        val playlistWidth = if (route == Routes.Playlist.route &&
            com.music.spotui.ui.look.LocalLook.current == com.music.spotui.data.preferences.Look.SQUARED
        ) com.music.spotui.ui.immersive.squared.SquaredTabletContentMaxWidth
        else com.music.spotui.ui.components.WindowSize.MaxPageWidth
        val capped = com.music.spotui.ui.components.windowSize().large &&
            route !in FullWidthRoutes
        val pageBg = pageBackgroundVeil(immersive)
        Box(recorded.fillMaxSize()
            .then(if (fade == null) Modifier else Modifier.graphicsLayer { this.alpha = fade.value })
            .then(if (pageBg == androidx.compose.ui.graphics.Color.Transparent) Modifier else Modifier.background(pageBg))) {
            Box(
                Modifier.fillMaxHeight().then(
                    if (capped) Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
                        .widthIn(max = playlistWidth)
                    else Modifier.fillMaxWidth()
                )
            ) { scope.content(entry) }
        }
    }
}

/**
 * The veil each page draws over the app's backdrop (stars, Glassify's ambient). Shared with the
 * tablet sidebar's column so the area behind it matches the pages instead of showing the bare
 * backdrop as a strip.
 */
@Composable
fun pageBackgroundVeil(immersive: Boolean): androidx.compose.ui.graphics.Color {
        val starryEnabled = com.music.spotui.data.preferences.StarryNightPref.enabled.collectAsState().value
        val starryActive = starryEnabled &&
            !app.myspoti.power.EnergySettings.oledBlack &&
            com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.BACKGROUND) == null
        // A single light translucent veil while the stars are drawn, so transitions don't ghost while stars stay
        // crisp. Only the Starry Night Look has the navy one; the stars extra on another Look is veiled in that
        // Look's own page colour, so each Look keeps its colours.
        val look = ThemeParts.look(ThemePart.COLORS)
        val pageBg: androidx.compose.ui.graphics.Color = if (starryActive) {
            if (look == com.music.spotui.data.preferences.Look.STARRY_NIGHT) androidx.compose.ui.graphics.Color(0xB80A1422)
            else com.music.spotui.ui.immersive.lookTokens(look).page.copy(alpha = 0.72f)
        }
            // Glassify's page is transparent (the cover ambient shows through): a partial veil of its base keeps
            // pages from ghosting through each other during transitions.
            else if (immersive) com.music.spotui.ui.immersive.Immersive.Page.let {
                if (it == androidx.compose.ui.graphics.Color.Transparent && look == com.music.spotui.data.preferences.Look.GLASSIFY)
                    com.music.spotui.ui.theme.GlassifyBackground.copy(alpha = 0.55f)
                else it
            }
            else AppBackground
    return pageBg
}

/** Pages that use a large window's whole width (grids, the tabs' own pages, the player). The queue is a list: capped like the detail pages. */
private val FullWidthRoutes = setOf(
    Routes.Home.route, Routes.Search.route, Routes.Library.route, Routes.Modules.route,
    Routes.Player.route,
    Routes.Category.route, Routes.NewReleases.route,
)

/**
 * false while this page is sliding in or out. Heavy views (video players, surfaces)
 * wait for it: built in the first frame, they stalled it and the motion jumped.
 */
val LocalPageSettled = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<Boolean>> {
    androidx.compose.runtime.mutableStateOf(true)
}

/** True when the Squared look (Square's own screens) is active. */
@Composable
internal fun isSquared(): Boolean =
    com.music.spotui.ui.look.LocalLook.current == com.music.spotui.data.preferences.Look.SQUARED

/** True when any interactive floating glass look is active ([Look.IMMERSIVE], [Look.GLASSIFY], [Look.LIQUID_MUSIC], [Look.CUPERTINO]). */
@Composable
internal fun isImmersive(): Boolean =
    com.music.spotui.ui.look.LocalLook.current.isImmersive()

/** True when the [Look.SPOTIFUSION] (Spotifusion 1:1) look is active. */
@Composable
internal fun isSpotifusionLook(): Boolean =
    com.music.spotui.ui.look.LocalLook.current == com.music.spotui.data.preferences.Look.SPOTIFUSION

/** True when the [Look.GLASSIFY] look is active. */
@Composable
internal fun isGlassifyLook(): Boolean =
    com.music.spotui.ui.look.LocalLook.current == com.music.spotui.data.preferences.Look.GLASSIFY

/** True when the [Look.LIQUID_MUSIC] look is active. */
@Composable
internal fun isLiquidMusicLook(): Boolean =
    com.music.spotui.ui.look.LocalLook.current == com.music.spotui.data.preferences.Look.LIQUID_MUSIC
