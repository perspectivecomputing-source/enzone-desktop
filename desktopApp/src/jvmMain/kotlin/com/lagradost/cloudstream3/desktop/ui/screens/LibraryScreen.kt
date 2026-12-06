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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeLibraryScreen(navController: NavController) {
    val bookmarksState = remember { mutableStateListOf<DesktopBookmark>() }
    var statusFilter by remember { mutableStateOf<LibraryStatus?>(null) }
    var showError by remember { mutableStateOf<String?>(null) }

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
        PillTabs(
            tabs = tabLabels,
            selectedIndex = selectedTab.coerceAtLeast(0),
            onSelected = { index ->
                statusFilter = if (index == 0) null else LibraryStatus.entries[index - 1]
            },
            scrollable = true
        )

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
                                val provider = APIHolder.getApiFromNameNull(bookmark.apiName)
                                if (provider != null) {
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

    if (showError != null) {
        AlertDialog(
            onDismissRequest = { showError = null },
            title = { Text("Provider Missing", color = Color.White) },
            text = { Text(showError!!, color = Color.White) },
            confirmButton = {
                Button(onClick = { showError = null }) { Text("OK", color = Color.White) }
            }
        )
    }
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
                Text(
                    text = bookmark.apiName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
