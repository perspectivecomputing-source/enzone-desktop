package com.lagradost.cloudstream3.desktop.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.desktop.DesktopErrorReporter
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings.matchesFilters
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings.passesContentFilters
import com.lagradost.cloudstream3.desktop.ui.NavController
import com.lagradost.cloudstream3.desktop.ui.Screen
import com.lagradost.cloudstream3.desktop.ui.components.DesktopUi
import com.lagradost.cloudstream3.desktop.ui.components.HorizontalScrollRow
import com.lagradost.cloudstream3.desktop.ui.components.PillTab
import com.lagradost.cloudstream3.desktop.ui.components.PosterCard
import com.lagradost.cloudstream3.desktop.ui.profile.rememberKidsVisible
import com.lagradost.cloudstream3.desktop.ui.components.SectionHeader
import com.lagradost.cloudstream3.desktop.ui.enzoneTextFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ComposeSearchScreen(navController: NavController, initialQuery: String? = null) {
    var searchQuery by remember { mutableStateOf(initialQuery.orEmpty()) }
    var searchHistory by remember { mutableStateOf(DesktopSettings.searchHistory()) }
    var isLoadingSearch by remember { mutableStateOf(false) }
    var searchResultsGrouped by remember { mutableStateOf<List<Pair<MainAPI, List<SearchResponse>>>?>(null) }
    val providers = remember { APIHolder.allProviders.filter { it.matchesFilters() } }
    val scope = rememberCoroutineScope()

    fun runSearch(query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        DesktopSettings.addSearchQuery(q)
        searchHistory = DesktopSettings.searchHistory()
        searchQuery = q
        scope.launch {
            isLoadingSearch = true
            searchResultsGrouped = emptyList()
            try {
                val activeProviders = providers.filter { it.hasMainPage || it.supportedTypes.isNotEmpty() }
                val resultsArray = Array<Pair<MainAPI, List<SearchResponse>>?>(activeProviders.size) { null }
                withContext(Dispatchers.IO) {
                    activeProviders.forEachIndexed { index, p ->
                        launch {
                            try {
                                val res = p.search(q, 1)
                                val visible = res?.items?.filter { it.passesContentFilters() }.orEmpty()
                                if (visible.isNotEmpty()) {
                                    resultsArray[index] = Pair(p, visible)
                                    searchResultsGrouped = resultsArray.filterNotNull()
                                }
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
            } catch (e: Throwable) {
                DesktopErrorReporter.report("Search failed", e)
            } finally {
                isLoadingSearch = false
            }
        }
    }

    LaunchedEffect(initialQuery) {
        initialQuery?.takeIf { it.isNotBlank() }?.let { runSearch(it) }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search shows and movies…", color = Color(0xFF9CA3AF)) },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                imeAction = androidx.compose.ui.text.input.ImeAction.Search
            ),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                onSearch = { runSearch(searchQuery) }
            ),
            colors = enzoneTextFieldColors(),
            trailingIcon = {
                IconButton(onClick = { runSearch(searchQuery) }) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = DesktopUi.Accent)
                }
            }
        )

        if (searchResultsGrouped == null && searchHistory.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent", color = DesktopUi.TextMuted, style = MaterialTheme.typography.labelMedium)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(searchHistory.take(12)) { q ->
                        PillTab(label = q, selected = false, onClick = { runSearch(q) })
                    }
                }
            }
        }

        when {
            isLoadingSearch && searchResultsGrouped.isNullOrEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DesktopUi.Accent)
                }
            }
            searchResultsGrouped != null -> {
                val results = searchResultsGrouped!!
                if (results.isEmpty() && !isLoadingSearch) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No search results.", color = Color.White)
                    }
                } else {
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(results.size) { index ->
                            val (provider, rawItems) = results[index]
                            val items = rememberKidsVisible(provider, rawItems)
                            if (items.isNotEmpty()) {
                                SectionHeader(title = provider.name)
                                HorizontalScrollRow(itemCount = items.size) {
                                    items(items.size) { i ->
                                        val item = items[i]
                                        PosterCard(item, provider) {
                                            navController.navigate(Screen.Details(provider, item.url))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Search across your installed providers.",
                        color = Color(0xFFD1D5DB)
                    )
                }
            }
        }
    }
}
