package com.lagradost.cloudstream3.desktop.ui.screens

import com.lagradost.cloudstream3.desktop.ui.NavController
import com.lagradost.cloudstream3.desktop.ui.Screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.desktop.storage.DesktopBookmark
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.storage.LibraryStatus
import com.lagradost.cloudstream3.desktop.ui.components.PillTabs
import com.lagradost.cloudstream3.desktop.library.LetterboxdImport
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeLibraryScreen(navController: NavController) {
    val bookmarksState = remember { mutableStateListOf<DesktopBookmark>() }
    var statusFilter by remember { mutableStateOf<LibraryStatus?>(null) }
    var showError by remember { mutableStateOf<String?>(null) }
    var importOutcomes by remember { mutableStateOf<List<LetterboxdImport.Outcome>?>(null) }
    // Written from the import coroutine's worker threads, so it must be a thread-safe StateFlow.
    val importProgress = remember { MutableStateFlow<Pair<Int, Int>?>(null) }
    val progress by importProgress.collectAsState()
    val scope = rememberCoroutineScope()

    fun reload() {
        bookmarksState.clear()
        bookmarksState.addAll(DesktopDataStore.getBookmarksByStatus(statusFilter))
    }

    LaunchedEffect(statusFilter) { reload() }

    val tabLabels = listOf("All") + LibraryStatus.entries.map { it.label }
    val selectedTab = if (statusFilter == null) 0 else LibraryStatus.entries.indexOf(statusFilter) + 1

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                PillTabs(
                    tabs = tabLabels,
                    selectedIndex = selectedTab.coerceAtLeast(0),
                    onSelected = { index ->
                        statusFilter = if (index == 0) null else LibraryStatus.entries[index - 1]
                    },
                    scrollable = true
                )
            }
            OutlinedButton(
                onClick = {
                    val file = pickWatchlistCsv() ?: return@OutlinedButton
                    scope.launch {
                        try {
                            val films = withContext(Dispatchers.IO) { LetterboxdImport.parseCsv(file) }
                            if (films.isEmpty()) {
                                showError = "No films were found in that file."
                                return@launch
                            }
                            importProgress.value = 0 to films.size
                            val outcomes = withContext(Dispatchers.IO) {
                                LetterboxdImport.import(films) { done, total -> importProgress.value = done to total }
                            }
                            importOutcomes = outcomes
                            reload()
                        } catch (e: IllegalArgumentException) {
                            showError = e.message ?: "That file couldn't be read."
                        } catch (e: Exception) {
                            showError = "Import failed: ${e.message ?: e::class.simpleName}"
                        } finally {
                            importProgress.value = null
                        }
                    }
                },
                enabled = progress == null,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Color(0xFF3F3F46)),
            ) {
                Text(
                    progress?.let { (done, total) -> "Importing $done/$total…" } ?: "Import Letterboxd watchlist",
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize().weight(1f)) {
            if (bookmarksState.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (statusFilter == null) "Your library is empty."
                        else "No titles in ${statusFilter!!.label}.",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Bookmark shows from Details to build your lists.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFD1D5DB)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { navController.navigate(Screen.Home) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Browse Shows", color = Color.Black)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(bookmarksState, key = { it.id }) { bookmark ->
                        BookmarkCard(
                            bookmark = bookmark,
                            onClick = {
                                // Imported films aren't linked to a source yet, so take the user to search for one.
                                val provider = APIHolder.getApiFromNameNull(bookmark.apiName)
                                if (bookmark.apiName == LetterboxdImport.PROVIDER_NAME) {
                                    navController.navigate(Screen.Search(bookmark.name))
                                } else if (provider != null) {
                                    navController.navigate(Screen.Details(provider, bookmark.url))
                                } else {
                                    showError = "The provider '${bookmark.apiName}' is not loaded. Please install or enable it first."
                                }
                            },
                            onDelete = {
                                DesktopDataStore.removeBookmark(bookmark.id)
                                bookmarksState.remove(bookmark)
                            }
                        )
                    }
                }
            }
        }
    }

    importOutcomes?.let { outcomes ->
        ImportSummaryDialog(outcomes, onDismiss = { importOutcomes = null })
    }

    if (showError != null) {
        AlertDialog(
            onDismissRequest = { showError = null },
            title = { Text("Provider Missing", color = Color.White) },
            text = { Text(showError!!, color = Color.White) },
            confirmButton = {
                Button(onClick = { showError = null }) { Text("OK", color = Color.Black) }
            }
        )
    }
}

/** Native file picker for the Letterboxd export. Call on the UI thread. */
private fun pickWatchlistCsv(): File? {
    val dialog = FileDialog(null as Frame?, "Choose your Letterboxd watchlist.csv", FileDialog.LOAD).apply {
        setFilenameFilter { _, n -> n.lowercase().endsWith(".csv") }
        isVisible = true
    }
    val file = dialog.file ?: return null
    return File(dialog.directory, file)
}

@Composable
private fun ImportSummaryDialog(outcomes: List<LetterboxdImport.Outcome>, onDismiss: () -> Unit) {
    val added = outcomes.count { it.status == LetterboxdImport.Status.ADDED }
    val already = outcomes.count { it.status == LetterboxdImport.Status.ALREADY_IN_LIBRARY }
    val unresolved = outcomes.filter {
        it.status == LetterboxdImport.Status.NOT_FOUND ||
            it.status == LetterboxdImport.Status.AMBIGUOUS ||
            it.status == LetterboxdImport.Status.FAILED
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Watchlist imported", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Added $added · Already in library $already · Need a look ${unresolved.size}",
                    color = Color.White
                )
                if (unresolved.isNotEmpty()) {
                    Text(
                        "These couldn't be matched safely. Search for them and add them by hand.",
                        color = Color(0xFFD1D5DB),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Column(
                        modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        unresolved.forEach { outcome ->
                            val title = outcome.film.year?.let { "${outcome.film.name} ($it)" } ?: outcome.film.name
                            val reason = when (outcome.status) {
                                LetterboxdImport.Status.NOT_FOUND -> "no match"
                                LetterboxdImport.Status.AMBIGUOUS -> "several matches"
                                else -> "search failed"
                            }
                            Text("$title — $reason", color = Color(0xFFD1D5DB), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) { Text("OK", color = Color.Black) }
        }
    )
}

@Composable
private fun BookmarkCard(
    bookmark: DesktopBookmark,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Box(modifier = Modifier.width(150.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF141414))
            ) {
                if (!bookmark.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = bookmark.posterUrl,
                        contentDescription = bookmark.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No Poster", color = Color.White)
                    }
                }

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(bottomEnd = 10.dp),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        LibraryStatus.fromId(bookmark.status).label,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = bookmark.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = Color.White
                )
                // Letterboxd placeholders aren't linked to a source yet, so there's no source to name.
                if (bookmark.apiName != LetterboxdImport.PROVIDER_NAME) {
                    Text(
                        text = bookmark.apiName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        ) {
            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color.White)
        }
    }
}
