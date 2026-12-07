package com.lagradost.cloudstream3.desktop.ui.screens

import com.lagradost.cloudstream3.desktop.profile.ContentPolicy

import com.lagradost.cloudstream3.desktop.ui.NavController
import com.lagradost.cloudstream3.desktop.ui.Screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.MainPageData
import com.lagradost.cloudstream3.fixUrlNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import coil3.compose.AsyncImage

import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Info
import com.lagradost.cloudstream3.desktop.DesktopErrorReporter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.lagradost.cloudstream3.desktop.repo.DesktopRepositoryManager
import com.lagradost.cloudstream3.desktop.ui.components.HorizontalScrollRow
import com.lagradost.cloudstream3.desktop.ui.components.PosterCard
import com.lagradost.cloudstream3.desktop.ui.profile.rememberKidsHistory
import com.lagradost.cloudstream3.desktop.ui.profile.rememberKidsVisible
import com.lagradost.cloudstream3.desktop.ui.components.SectionHeader
import com.lagradost.cloudstream3.desktop.ui.components.WatchHistoryCard
import com.lagradost.cloudstream3.desktop.ui.components.DesktopUi
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings.matchesFilters
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings.passesContentFilters
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

private const val PREF_SELECTED_PROVIDER = DesktopSettings.SELECTED_PROVIDER

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeHomeScreen(
    navController: NavController
) {
    var providers by remember { mutableStateOf<List<MainAPI>>(APIHolder.allProviders.filter { it.matchesFilters() }) }
    var selectedProviderName by rememberSaveable {
        mutableStateOf(DesktopDataStore.getKey<String>(PREF_SELECTED_PROVIDER)?.takeIf { name -> APIHolder.allProviders.any { it.name == name && it.matchesFilters() } })
    }
    val selectedProvider: MainAPI? by derivedStateOf { providers.firstOrNull { it.name == selectedProviderName } }
    val syncGen by DesktopRepositoryManager.syncGeneration.collectAsState()
    var historyList by remember { mutableStateOf(DesktopDataStore.getAllWatchHistory().filter { it.position > 0 }) }

    LaunchedEffect(selectedProvider) {
        historyList = DesktopDataStore.getAllWatchHistory().filter { it.position > 0 }
    }

    LaunchedEffect(selectedProviderName) {
        if (!selectedProviderName.isNullOrBlank()) {
            DesktopDataStore.setKey(PREF_SELECTED_PROVIDER, selectedProviderName)
        } else {
            DesktopDataStore.removeKey(PREF_SELECTED_PROVIDER)
        }
    }

    val coroutineScope = rememberCoroutineScope()

    var localPluginIcons by remember { mutableStateOf(mapOf<String, String>()) }
    val remotePluginIcons by DesktopRepositoryManager.remotePluginIcons.collectAsState(initial = emptyMap())
    val mergedPluginIcons = remember(localPluginIcons, remotePluginIcons) { localPluginIcons + remotePluginIcons }

    fun reloadLocalIcons() {
        coroutineScope.launch(Dispatchers.IO) {
            localPluginIcons = DesktopRepositoryManager.remotePluginIcons.value
        }
    }

    LaunchedEffect(Unit) {
        reloadLocalIcons()
        var elapsed = 0
        while (elapsed < 30) {
            kotlinx.coroutines.delay(1000)
            val currentProviders = APIHolder.allProviders.filter { it.matchesFilters() }
            if (currentProviders.size != providers.size || currentProviders.map { it.name } != providers.map { it.name }) {
                providers = currentProviders
                if (selectedProviderName != null && currentProviders.none { it.name == selectedProviderName }) {
                    selectedProviderName = null
                }
                if (selectedProviderName == null && currentProviders.isNotEmpty()) {
                    val restored = currentProviders.firstOrNull {
                        it.name == DesktopDataStore.getKey<String>(PREF_SELECTED_PROVIDER)
                    } ?: currentProviders.first()
                    selectedProviderName = restored.name
                }
            }
            elapsed++
        }
    }

    LaunchedEffect(syncGen) {
        if (syncGen > 0) {
            providers = APIHolder.allProviders.filter { it.matchesFilters() }
            reloadLocalIcons()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (selectedProvider != null && selectedProvider!!.hasMainPage && selectedProvider!!.mainPage.isNotEmpty()) {
            val currentProvider = selectedProvider!!
            // CloudStream / Enzone home: full-bleed hero → continue watching → horizontal rows
            val visibleHistory = rememberKidsHistory(historyList, providers)
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                item {
                    HomeHeroBanner(
                        pageData = currentProvider.mainPage.first(),
                        provider = currentProvider,
                        onOpen = { item -> navController.navigate(Screen.Details(currentProvider, item.url)) }
                    )
                }

                if (visibleHistory.isNotEmpty()) {
                    item {
                        androidx.compose.foundation.layout.Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black)
                                .padding(horizontal = 20.dp)
                        ) {
                            SectionHeader(
                                title = "Continue Watching",
                                trailing = {
                                    TextButton(onClick = {
                                        DesktopDataStore.clearAllWatchHistory()
                                        historyList = emptyList()
                                    }) {
                                        Text("Clear", color = DesktopUi.TextMuted)
                                    }
                                }
                            )
                            HorizontalScrollRow(itemCount = visibleHistory.size) {
                                items(visibleHistory.size) { index ->
                                    val history = visibleHistory[index]
                                    val provider = providers.find { it.name == history.apiName }
                                    WatchHistoryCard(
                                        history = history,
                                        provider = provider,
                                        onRemove = {
                                            DesktopDataStore.removeWatchHistory(history.parentId)
                                            historyList = DesktopDataStore.getAllWatchHistory().filter { it.position > 0 }
                                        },
                                        onClick = {
                                            if (provider != null) {
                                                navController.navigate(Screen.Details(provider, history.showUrl))
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                items(currentProvider.mainPage.size) { index ->
                    CategorySection(
                        pageData = currentProvider.mainPage[index],
                        provider = currentProvider,
                        navController = navController,
                        // First page's first section already feeds the hero — still show as a row below
                        isFirstPage = false
                    )
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (providers.isEmpty() && ContentPolicy.isKidsActive()) "Ask a parent to enable extensions for this profile."
                    else if (providers.isEmpty()) "Install a plugin to get started."
                    else "Select a plugin to browse.",
                    color = Color(0xFFB3B3B3)
                )
            }
        }

        PluginSelectPill(
            providers = providers,
            selectedProviderName = selectedProviderName,
            pluginIcons = mergedPluginIcons,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            onProviderSelected = { selectedProviderName = it },
            onManageExtensions = { navController.navigate(Screen.Extensions) }
        )
    }
}

@Composable
private fun PluginSelectPill(
    providers: List<MainAPI>,
    selectedProviderName: String?,
    pluginIcons: Map<String, String>,
    modifier: Modifier = Modifier,
    onProviderSelected: (String) -> Unit,
    onManageExtensions: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val label = selectedProviderName ?: "Select plugin"
    val pillMaxWidth = 156.dp

    fun fuzzyMatchIcon(providerName: String): String? {
        val pName = providerName.lowercase().replace(Regex("[^a-z0-9]"), "")
            .replace("provider", "").replace("plugin", "")
        return pluginIcons.entries.firstOrNull { (k, _) ->
            val kName = k.lowercase().replace(Regex("[^a-z0-9]"), "")
                .replace("provider", "").replace("plugin", "")
            if (kName.length < 3) return@firstOrNull false
            pName.isNotEmpty() && (pName.contains(kName) || kName.contains(pName))
        }?.value
    }

    val currentIcon = remember(label, pluginIcons) {
        pluginIcons[label] ?: fuzzyMatchIcon(label)
    }

    var pillWidthPx by remember { mutableStateOf(0) }
    var pillHeightPx by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val menuWidth = with(density) {
        if (pillWidthPx > 0) pillWidthPx.toDp() else pillMaxWidth
    }

    Box(
        modifier = modifier.widthIn(max = pillMaxWidth),
        contentAlignment = Alignment.BottomEnd
    ) {
        Surface(
            onClick = { expanded = !expanded },
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.End)
                .onSizeChanged {
                    pillWidthPx = it.width
                    pillHeightPx = it.height
                },
            shape = RoundedCornerShape(999.dp),
            color = Color.White,
            contentColor = Color.Black,
            shadowElevation = 5.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (!currentIcon.isNullOrEmpty()) {
                    coil3.compose.AsyncImage(
                        model = currentIcon,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp).clip(RoundedCornerShape(3.dp))
                    )
                } else {
                    Icon(
                        Icons.Default.Apps,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Text(
                    text = label,
                    color = Color.Black,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 110.dp)
                )
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(11.dp)
                )
            }
        }

        if (expanded && pillWidthPx > 0) {
            val gapPx = with(density) { 6.dp.roundToPx() }
            Popup(
                alignment = Alignment.BottomEnd,
                offset = androidx.compose.ui.unit.IntOffset(0, -(pillHeightPx + gapPx)),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                Surface(
                    modifier = Modifier
                        .width(menuWidth)
                        .heightIn(max = 280.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0A0A0A),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    shadowElevation = 12.dp
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        if (providers.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "No plugins yet",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                                Text(
                                    "Add a repository from Extensions.",
                                    color = Color(0xFF9CA3AF),
                                    fontSize = 10.sp
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 228.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                providers.forEach { provider ->
                                    val selected = provider.name == selectedProviderName
                                    val iconUrl = pluginIcons[provider.name] ?: fuzzyMatchIcon(provider.name)
                                    Surface(
                                        onClick = {
                                            onProviderSelected(provider.name)
                                            expanded = false
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) Color.White else Color.Transparent,
                                        contentColor = if (selected) Color.Black else Color.White
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (!iconUrl.isNullOrEmpty()) {
                                                coil3.compose.AsyncImage(
                                                    model = iconUrl,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp).clip(RoundedCornerShape(3.dp))
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Default.Apps,
                                                    contentDescription = null,
                                                    tint = if (selected) Color.Black else Color.White,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                            Text(
                                                provider.name,
                                                color = if (selected) Color.Black else Color(0xFFE5E7EB),
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color.White.copy(alpha = 0.14f))
                            )
                        }
                        Button(
                            onClick = {
                                expanded = false
                                onManageExtensions()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .height(28.dp),
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black
                            )
                        ) {
                            Text("Manage", color = Color.Black, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
private val categoryCache = java.util.concurrent.ConcurrentHashMap<String, HomePageResponse>()

private suspend fun loadHomePage(provider: MainAPI, pageData: MainPageData): HomePageResponse? {
    val cacheKey = "${provider.name}_${pageData.name}"
    categoryCache[cacheKey]?.let { return it }
    return try {
        val request = MainPageRequest(pageData.name, pageData.data, pageData.horizontalImages)
        val response = withContext(Dispatchers.IO) { provider.getMainPage(1, request) }
        if (response != null) categoryCache[cacheKey] = response
        response
    } catch (e: Throwable) {
        // Leaving Home cancels in-flight fetches — not a real failure.
        if (e is kotlinx.coroutines.CancellationException) return null
        DesktopErrorReporter.report("getMainPage failed for ${pageData.name}", e)
        null
    }
}

/** Featured preview banner — boxed card, same role as CloudStream's home ViewPager hero. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HomeHeroBanner(
    pageData: MainPageData,
    provider: MainAPI,
    onOpen: (SearchResponse) -> Unit
) {
    var homePage by remember(provider.name, pageData.name) {
        mutableStateOf(categoryCache["${provider.name}_${pageData.name}"])
    }
    var loading by remember(provider.name, pageData.name) { mutableStateOf(homePage == null) }

    LaunchedEffect(provider.name, pageData.name) {
        if (homePage == null) {
            loading = true
            homePage = loadHomePage(provider, pageData)
            loading = false
        }
    }

    val rawHeroItems = remember(homePage) {
        homePage?.items?.firstOrNull()?.list.orEmpty().filter { it.passesContentFilters() }
    }
    val heroItems = rememberKidsVisible(provider, rawHeroItems)

    val outerShape = RoundedCornerShape(16.dp)
    val mediaShape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .clip(outerShape)
            .background(Color.Black)
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp)
                .clip(mediaShape)
                .background(Color.Black)
        ) {
            when {
                loading && heroItems.isEmpty() -> {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                heroItems.isEmpty() -> {
                    Text(
                        "Nothing to preview",
                        color = DesktopUi.TextMuted,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    val pagerState = rememberPagerState(pageCount = { heroItems.size })
                    LaunchedEffect(pagerState, heroItems.size) {
                        while (heroItems.size > 1) {
                            delay(5000)
                            pagerState.animateScrollToPage((pagerState.currentPage + 1) % heroItems.size)
                        }
                    }

                    Box(Modifier.fillMaxSize()) {
                        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                            val item = heroItems[page]
                            val imgUrl = provider.fixUrlNull(item.posterUrl)
                            Box(Modifier.fillMaxSize()) {
                                if (imgUrl != null) {
                                    AsyncImage(
                                        model = imgUrl,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(Modifier.fillMaxSize().background(DesktopUi.SurfaceElevated))
                                }
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color.Black.copy(alpha = 0.25f),
                                                0.45f to Color.Transparent,
                                                1f to Color.Black
                                            )
                                        )
                                )
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                0f to Color.Black.copy(alpha = 0.72f),
                                                0.55f to Color.Transparent
                                            )
                                        )
                                )
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = 28.dp, end = 180.dp, bottom = 40.dp)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 40.sp
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = { onOpen(item) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.White,
                                                contentColor = Color.Black
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.Black,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Play", fontWeight = FontWeight.Bold, color = Color.Black)
                                        }
                                        OutlinedButton(
                                            onClick = { onOpen(item) },
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Info,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Info", fontWeight = FontWeight.SemiBold, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            repeat(heroItems.size.coerceAtMost(12)) { i ->
                                val selected = pagerState.currentPage == i
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 8.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) Color.White else Color.White.copy(alpha = 0.35f)
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CategorySection(
    pageData: MainPageData,
    provider: MainAPI,
    navController: NavController,
    isFirstPage: Boolean = false
) {
    val cacheKey = "${provider.name}_${pageData.name}"
    var homePage by remember(cacheKey) { mutableStateOf<HomePageResponse?>(categoryCache[cacheKey]) }
    var isLoading by remember(cacheKey) { mutableStateOf(homePage == null) }

    LaunchedEffect(pageData, provider) {
        if (homePage == null) {
            isLoading = true
            homePage = loadHomePage(provider, pageData)
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        SectionHeader(title = pageData.name)

        if (isLoading) {
            Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
        } else if (homePage != null && homePage!!.items.isNotEmpty()) {
            homePage!!.items
                .map { row -> row.copy(list = row.list.filter { it.passesContentFilters() }) }
                .filter { it.list.isNotEmpty() }
                .forEach { section ->
                val visible = rememberKidsVisible(provider, section.list)
                if (visible.isNotEmpty()) {
                if (section.name.isNotBlank() && !section.name.equals(pageData.name, ignoreCase = true)) {
                    Text(
                        section.name,
                        color = DesktopUi.TextMuted,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                HorizontalScrollRow(itemCount = visible.size) {
                    items(visible.size) { index ->
                        val posterItem = visible[index]
                        PosterCard(
                            item = posterItem,
                            provider = provider,
                            onClick = { navController.navigate(Screen.Details(provider, posterItem.url)) }
                        )
                    }
                }
                }
                Spacer(Modifier.height(8.dp))
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                Text("Failed to load category.", color = DesktopUi.TextMuted)
            }
        }
    }
}

