package com.lagradost.cloudstream3.desktop.ui.screens

import com.lagradost.cloudstream3.desktop.ui.NavController
import com.lagradost.cloudstream3.desktop.ui.Screen
import com.lagradost.cloudstream3.desktop.ui.WindowChrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.desktop.library.LetterboxdImport
import com.lagradost.cloudstream3.desktop.storage.WatchStatusSync
import com.lagradost.cloudstream3.desktop.storage.DesktopBookmark
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.player.PlayerLinkHandler
import com.lagradost.cloudstream3.desktop.profile.ContentPolicy
import com.lagradost.cloudstream3.desktop.storage.LibraryStatus
import com.lagradost.cloudstream3.desktop.storage.WatchHistory
import com.lagradost.cloudstream3.desktop.ui.components.PillTabs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComposeDetailsScreen(navController: NavController, provider: MainAPI, url: String) {
    var response by remember { mutableStateOf<LoadResponse?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(url) {
        isLoading = true
        try {
            response = withContext(Dispatchers.IO) {
                val loaded = provider.load(url)

                // --- TMDB Metadata Enrichment ---
                // If the provider didn't return a background poster or plot, try to fetch it from TMDB.
                if (loaded != null && (loaded.backgroundPosterUrl == null || loaded.plot.isNullOrBlank() || loaded.actors.isNullOrEmpty())) {
                    try {
                        val tmdb = object : com.lagradost.cloudstream3.metaproviders.TmdbProvider() {
                            override val useMetaLoadResponse = true
                        }

                        // Search TMDB using the show name and page 1
                        val searchResults = tmdb.search(loaded.name, 1)?.items
                        // Prefer exact match, else fallback to first result
                        val match = searchResults?.firstOrNull {
                            it.name.equals(loaded.name, ignoreCase = true)
                        } ?: searchResults?.firstOrNull()

                        if (match != null) {
                            val enriched = tmdb.load(match.url)
                            if (enriched != null) {
                                // Inject missing data directly into the original response
                                if (loaded.backgroundPosterUrl == null) loaded.backgroundPosterUrl = enriched.backgroundPosterUrl ?: enriched.posterUrl
                                if (loaded.actors.isNullOrEmpty()) loaded.actors = enriched.actors
                                if (loaded.plot.isNullOrBlank()) loaded.plot = enriched.plot
                                if (loaded.tags.isNullOrEmpty()) loaded.tags = enriched.tags
                                if (loaded.duration == null) loaded.duration = enriched.duration
                                if (loaded.score == null) loaded.score = enriched.score
                            }
                        }
                    } catch (t: Throwable) {
                        t.printStackTrace() // Ignore TMDB failures so the original response still loads
                    }
                }

                loaded
            }
        } catch (e: Throwable) {
            e.printStackTrace()
            errorMessage = e.message
        } finally {
            isLoading = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF000000),
        contentColor = Color.White
    ) {
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
        } else if (response != null && !(ContentPolicy.allowsRating(response!!.contentRating) && ContentPolicy.allowsType(response!!.type))) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Not available in the kids profile.",
                        color = Color(0xFFB3B3B3),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { navController.goBack() }) {
                        Text("Go Back", color = Color.Black)
                    }
                }
            }
        } else if (response != null) {
            val data = response!!
            DetailsContent(navController, provider, data)
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (errorMessage != null) "Error: $errorMessage" else "Failed to load details. The provider returned no data.",
                        color = Color(0xFFB3B3B3),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { navController.goBack() }) {
                        Text("Go Back", color = Color.Black)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailsContent(navController: NavController, provider: MainAPI, data: LoadResponse) {
    val scrollState = androidx.compose.foundation.lazy.rememberLazyListState()

    LazyColumn(state = scrollState, modifier = Modifier.fillMaxSize()) {
        item {
            Box(modifier = Modifier.fillMaxWidth().height(320.dp)) {
                // Background Poster
                val bgUrl = provider.fixUrlNull(data.backgroundPosterUrl) ?: provider.fixUrlNull(data.posterUrl)
                if (bgUrl != null) {
                    AsyncImage(
                        model = bgUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .run {
                                // Blur heavily if we fallback to the portrait poster, keeps the backdrop clean
                                if (data.backgroundPosterUrl == null) this.blur(40.dp) else this
                            }
                    )
                }
                // Gradient overlays for a premium blend into the background
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.3f)) // Darken background slightly
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.5f to MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                    1f to MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                )

                val bookmarkId = "${provider.name}_${data.url.hashCode()}"
                var libraryStatus by remember {
                    mutableStateOf(DesktopDataStore.getBookmark(bookmarkId)?.let { LibraryStatus.fromId(it.status) })
                }
                var statusMenuOpen by remember { mutableStateOf(false) }

                // Poster & Title (Bottom Left, bounded max width)
                // Drawn before the top actions so it cannot steal their hits.
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 1000.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        AsyncImage(
                            model = provider.fixUrlNull(data.posterUrl),
                            contentDescription = data.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(160.dp)
                                .height(240.dp)
                                .shadow(8.dp, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.width(24.dp))
                        Column(modifier = Modifier.padding(bottom = 8.dp)) {
                            Text(
                                text = data.name,
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                data.year?.let {
                                    Text(it.toString(), style = MaterialTheme.typography.titleMedium, color = Color.LightGray)
                                    Spacer(modifier = Modifier.width(12.dp))
                                }
                                data.duration?.let {
                                    Text("${it}m", style = MaterialTheme.typography.titleMedium, color = Color.LightGray)
                                    Spacer(modifier = Modifier.width(12.dp))
                                }
                                data.score?.let {
                                    val scoreText = "★ ${it.toString(10)}"
                                    Text(scoreText, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                }

                // Top actions after the hero fill so they stay above it for hit-testing.
                // Clear the app-wide title-bar drag strip (WindowChrome.titleBarDragHeight).
                IconButton(
                    onClick = { navController.goBack() },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(
                            start = 8.dp,
                            top = WindowChrome.titleBarDragHeight,
                            end = 8.dp,
                        )
                        .zIndex(2f)
                ) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(
                            start = 8.dp,
                            top = WindowChrome.titleBarDragHeight,
                            end = 8.dp,
                        )
                        .zIndex(2f)
                ) {
                    IconButton(onClick = { statusMenuOpen = true }) {
                        if (libraryStatus != null) {
                            Icon(Icons.Default.Favorite, contentDescription = "Library", tint = Color.White)
                        } else {
                            Icon(Icons.Default.FavoriteBorder, contentDescription = "Add to library", tint = Color.White)
                        }
                    }
                    DropdownMenu(
                        expanded = statusMenuOpen,
                        onDismissRequest = { statusMenuOpen = false },
                        containerColor = Color(0xFF141414)
                    ) {
                        LibraryStatus.entries.forEach { status ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        status.label,
                                        color = Color.White
                                    )
                                },
                                onClick = {
                                    DesktopDataStore.addBookmark(
                                        DesktopBookmark(
                                            id = bookmarkId,
                                            name = data.name,
                                            url = data.url,
                                            apiName = provider.name,
                                            posterUrl = data.posterUrl,
                                            status = status.id
                                        )
                                    )
                                    if (provider.name != LetterboxdImport.PROVIDER_NAME) {
                                        LetterboxdImport.removePlaceholdersFor(data.name)
                                    }
                                    libraryStatus = status
                                    statusMenuOpen = false
                                }
                            )
                        }
                        if (libraryStatus != null) {
                            HorizontalDivider(color = Color(0xFF2A2A2A))
                            DropdownMenuItem(
                                text = { Text("Remove from library", color = Color(0xFFB3B3B3)) },
                                onClick = {
                                    DesktopDataStore.removeBookmark(bookmarkId)
                                    libraryStatus = null
                                    statusMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(modifier = Modifier.widthIn(max = 1000.dp).padding(horizontal = 20.dp, vertical = 16.dp)) {
                    // Tags
                if (!data.tags.isNullOrEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        data.tags!!.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(tag, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = Color.White)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Plot
                data.plot?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Actors
                if (!data.actors.isNullOrEmpty()) {
                    Text("Cast", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(data.actors!!) { actor ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(80.dp)) {
                                AsyncImage(
                                    model = actor.actor.image ?: "https://via.placeholder.com/150",
                                    contentDescription = actor.actor.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    actor.actor.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = Color.White
                                )
                                actor.roleString?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFD1D5DB),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
                }
            }
        }

        // Episodes Section
        item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier.widthIn(max = 1000.dp).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (data) {
                    is MovieLoadResponse -> {
                        Button(
                            onClick = {
                                val ep = provider.newEpisode(data.dataUrl) { name = data.name; posterUrl = data.posterUrl }
                                navigateToPlay(navController, provider, data, ep)
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.Black)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Play Movie", fontWeight = FontWeight.Bold, color = Color.Black)
                        }
                    }
                    is TorrentLoadResponse -> {
                        Button(
                            onClick = {
                                val ep = provider.newEpisode(data.torrent ?: data.magnet ?: "") { name = data.name; posterUrl = data.posterUrl }
                                navigateToPlay(navController, provider, data, ep)
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.Black)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Play Torrent", fontWeight = FontWeight.Bold, color = Color.Black)
                        }
                    }
                    is LiveStreamLoadResponse -> {
                        Button(
                            onClick = {
                                val ep = provider.newEpisode(data.dataUrl) { name = data.name; posterUrl = data.posterUrl }
                                navigateToPlay(navController, provider, data, ep)
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.Black)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Watch Live", fontWeight = FontWeight.Bold, color = Color.Black)
                        }
                    }
                    is TvSeriesLoadResponse -> {
                        // Lets playback know when every episode of this show has been completed.
                        LaunchedEffect(data.url) {
                            withContext(Dispatchers.IO) {
                                WatchStatusSync.rememberEpisodes(provider.name, data.url, data.episodes)
                            }
                        }
                        val seasons = data.episodes.mapNotNull { it.season }.distinct().sorted()
                        var selectedSeason by remember { mutableStateOf(seasons.firstOrNull() ?: 1) }

                        if (seasons.isNotEmpty()) {
                            PillTabs(
                                tabs = seasons.map { "Season $it" },
                                selectedIndex = seasons.indexOf(selectedSeason).coerceAtLeast(0),
                                onSelected = { selectedSeason = seasons[it] },
                                scrollable = true
                            )
                        }

                        val filteredEpisodes = data.episodes.filter { it.season == selectedSeason || (it.season == null && selectedSeason == 1) }
                        EpisodeList(filteredEpisodes, navController, provider, data)
                    }
                    is AnimeLoadResponse -> {
                        val dubStatuses = data.episodes.keys.toList()
                        var selectedDub by remember { mutableStateOf(dubStatuses.firstOrNull()) }

                        if (dubStatuses.size > 1) {
                            PillTabs(
                                tabs = dubStatuses.map { it.name },
                                selectedIndex = dubStatuses.indexOf(selectedDub).coerceAtLeast(0),
                                onSelected = { selectedDub = dubStatuses[it] }
                            )
                        }

                        val filteredEpisodes = selectedDub?.let { data.episodes[it] } ?: emptyList()
                        EpisodeList(filteredEpisodes, navController, provider, data)
                    }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
fun EpisodeList(episodes: List<Episode>, navController: NavController, provider: MainAPI, data: LoadResponse) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        episodes.forEach { ep ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { navigateToPlay(navController, provider, data, ep) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val epImg = provider.fixUrlNull(ep.posterUrl)
                    if (epImg != null) {
                        AsyncImage(
                            model = epImg,
                            contentDescription = ep.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(120.dp)
                                .height(68.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .width(120.dp)
                                .height(68.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        val epNumber = ep.episode?.let { "E$it " } ?: ""
                        val title = ep.name ?: "Episode ${ep.episode ?: "?"}"
                        Text(
                            text = "$epNumber- $title",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White
                        )
                        ep.description?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD1D5DB),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

fun navigateToPlay(navController: NavController, provider: MainAPI, data: LoadResponse, ep: Episode) {
    val historyId = DesktopDataStore.watchHistoryId(
        apiName = provider.name,
        showUrl = data.url,
        season = ep.season,
        episode = ep.episode,
        episodeData = ep.data
    )
    val saved = DesktopDataStore.getLastWatched(historyId)
    val resumePos = PlayerLinkHandler.resumeStartSeconds(
        saved?.position ?: 0L,
        saved?.duration ?: 0L
    )
    val history = WatchHistory(
        parentId = historyId,
        showName = data.name,
        showUrl = data.url,
        apiName = provider.name,
        posterUrl = data.posterUrl,
        episode = ep.episode,
        season = ep.season,
        episodeId = ep.data,
        position = resumePos,
        duration = saved?.duration ?: 0L
    )
    var patchedData = ep.data
    if (patchedData.startsWith("{") && patchedData.endsWith("}")) {
        if (!patchedData.contains("\"title\"")) {
            val titleStr = data.name.replace("\"", "\\\"")
            patchedData = patchedData.replaceFirst("{", "{\"title\":\"\$titleStr\",")
        }
        if (!patchedData.contains("\"tvtype\"")) {
            patchedData = patchedData.replaceFirst("{", "{\"tvtype\":\"\",")
        }
    }
    navController.navigate(Screen.Player(provider, patchedData, history))
}

